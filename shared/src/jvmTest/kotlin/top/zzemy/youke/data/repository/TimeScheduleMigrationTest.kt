package top.zzemy.youke.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import top.zzemy.youke.data.db.main.CourseTable
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.db.main.TimeTable
import top.zzemy.youke.data.db.main.createMainDatabase
import top.zzemy.youke.data.di.AppStorage
import top.zzemy.youke.data.model.NjuptTimeSlots
import top.zzemy.youke.data.model.schedule_style.ScheduleGridStyleProto
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TimeScheduleMigrationTest {

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            state.updateAndGet { current -> transform(current) }
    }

    private class InMemoryStyleDataStore : DataStore<ScheduleGridStyleProto> {
        private val state = MutableStateFlow(ScheduleGridStyleProto())
        override val data: Flow<ScheduleGridStyleProto> = state
        override suspend fun updateData(transform: suspend (t: ScheduleGridStyleProto) -> ScheduleGridStyleProto): ScheduleGridStyleProto =
            state.updateAndGet { current -> transform(current) }
    }

    private fun withTempDatabase(block: suspend (
        db: top.zzemy.youke.data.db.main.MainAppDatabase,
        timeScheduleRepo: TimeScheduleRepository,
        appSettingsRepo: AppSettingsRepository
    ) -> Unit) = runBlocking {
        val tempRoot = Files.createTempDirectory("youke-timeslot-migration-test").toFile()
        val storage = object : AppStorage {
            override val filesDir: Path = tempRoot.toOkioPath()
            override val cacheDir: Path = tempRoot.toOkioPath()
            override fun getDatabasePath(dbName: String): String =
                tempRoot.resolve(dbName).absolutePath
        }
        startKoin {
            modules(module { single<AppStorage> { storage } })
        }
        val db = createMainDatabase(storage)
        try {
            val appSettingsRepo = AppSettingsRepository(
                dataStore = InMemoryPreferencesDataStore(),
                styleDataStore = InMemoryStyleDataStore(),
                courseTableDao = db.courseTableDao(),
                courseTableConfigDao = db.courseTableConfigDao(),
                filesDir = storage.filesDir,
                fileSystem = FileSystem.SYSTEM
            )
            val timeScheduleRepo = TimeScheduleRepository(
                database = db,
                timeTableDao = db.timeTableDao(),
                timeSlotDao = db.timeSlotDao(),
                courseTimeBindingDao = db.courseTimeBindingDao(),
                timeTableComboDao = db.timeTableComboDao()
            )
            block(db, timeScheduleRepo, appSettingsRepo)
        } finally {
            db.close()
            stopKoin()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun migratesLegacy13AndLegacy12TablesWhilePreservingCustomizedTablesAndIdempotency() =
        withTempDatabase { db, timeScheduleRepo, _ ->
            // 1. 旧版 13 节专属作息表
            val legacy13Table = TimeTable(
                id = "table-legacy-13",
                name = null,
                createdAt = 1001L,
                defaultClassDuration = 45,
                defaultBreakDuration = 10
            )
            val legacy13Slots = NjuptTimeSlots.LEGACY_13_SECTION_SIGNATURE.map {
                TimeSlot(legacy13Table.id, it.number, it.startTime, it.endTime)
            }
            timeScheduleRepo.saveExclusiveTimeTable(legacy13Table, legacy13Slots)

            // 2. 旧版 12 节公共作息表（保留名称、时长与时间戳）
            val legacy12PublicTable = TimeTable(
                id = "table-legacy-12-pub",
                name = "旧公共作息",
                createdAt = 2002L,
                defaultClassDuration = 40,
                defaultBreakDuration = 5
            )
            val legacy12Slots = NjuptTimeSlots.LEGACY_12_SECTION_SIGNATURE.map {
                TimeSlot(legacy12PublicTable.id, it.number, it.startTime, it.endTime)
            }
            timeScheduleRepo.savePublicTimeTable(legacy12PublicTable, legacy12Slots)

            // 3. 用户自定义过的作息表（仅第 6 节开始时间改为 14:05），绝不可被迁移
            val customTable = TimeTable(
                id = "table-custom",
                name = "自定义作息",
                createdAt = 3003L,
                defaultClassDuration = 45,
                defaultBreakDuration = 10
            )
            val customSlots = legacy13Slots.map { slot ->
                val base = slot.copy(timeTableId = customTable.id)
                if (base.number == 6) base.copy(startTime = "14:05") else base
            }
            timeScheduleRepo.saveExclusiveTimeTable(customTable, customSlots)

            val migratedCount = timeScheduleRepo.migrateLegacyNjuptDefaultTimeSlots()
            assertEquals(2, migratedCount)

            // 验证旧 13 节已迁移为正确 12 节且第 13 节被删除
            val migrated13Table = db.timeTableDao().getTimeTableById("table-legacy-13")
            assertEquals(legacy13Table, migrated13Table)
            val migrated13Slots = db.timeSlotDao().getTimeSlotsOnceByTimeTableId("table-legacy-13")
            assertEquals(12, migrated13Slots.size)
            assertNull(migrated13Slots.find { it.number == 13 })
            assertEquals("13:45", migrated13Slots[5].startTime)
            assertEquals("14:30", migrated13Slots[5].endTime)
            assertEquals("19:25", migrated13Slots[10].startTime)
            assertEquals("20:10", migrated13Slots[10].endTime)
            assertEquals("20:20", migrated13Slots[11].startTime)
            assertEquals("21:05", migrated13Slots[11].endTime)

            // 验证旧 12 节公共表元数据保留、时间已修正
            val migrated12Table = db.timeTableDao().getTimeTableById("table-legacy-12-pub")
            assertEquals(legacy12PublicTable, migrated12Table)
            val migrated12Slots = db.timeSlotDao().getTimeSlotsOnceByTimeTableId("table-legacy-12-pub")
            assertEquals(NjuptTimeSlots.defaultTimeSlots("table-legacy-12-pub"), migrated12Slots)

            // 验证自定义作息表原封不动（仍保留 13 节与 14:05）
            val afterCustomSlots = db.timeSlotDao().getTimeSlotsOnceByTimeTableId("table-custom")
            assertEquals(13, afterCustomSlots.size)
            assertEquals("14:05", afterCustomSlots[5].startTime)
            assertEquals("21:10", afterCustomSlots[12].startTime)

            // 幂等性验证：再次执行迁移不再命中任何作息表
            assertEquals(0, timeScheduleRepo.migrateLegacyNjuptDefaultTimeSlots())
        }

    @Test
    fun courseTableRepositoryInitMigratesExistingLegacyTableAndSeedsCorrect12SlotsForNewDb() =
        withTempDatabase { db, timeScheduleRepo, appSettingsRepo ->
            // 预先写入一张旧课表及旧 13 节默认作息，模拟老版本升级启动
            val existingCourseTable = CourseTable(id = "existing-1", name = "老课表", createdAt = 500L)
            db.courseTableDao().insert(existingCourseTable)
            val legacyTable = TimeTable(id = "existing-1", name = null, createdAt = 500L)
            val legacySlots = NjuptTimeSlots.LEGACY_13_SECTION_SIGNATURE.map {
                TimeSlot(legacyTable.id, it.number, it.startTime, it.endTime)
            }
            timeScheduleRepo.saveExclusiveTimeTable(legacyTable, legacySlots)

            // 创建 CourseTableRepository 触发 init -> seedDefaultData() + migrateLegacyNjuptDefaultTimeSlots()
            val courseTableRepo = CourseTableRepository(
                database = db,
                courseTableDao = db.courseTableDao(),
                courseDao = db.courseDao(),
                courseWeekDao = db.courseWeekDao(),
                timeScheduleRepository = timeScheduleRepo,
                appSettingsRepository = appSettingsRepo
            )

            // 等待异步 init 协程完成迁移
            var slots = emptyList<TimeSlot>()
            repeat(100) {
                slots = db.timeSlotDao().getTimeSlotsOnceByTimeTableId("existing-1")
                if (slots.size == 12 && slots.getOrNull(5)?.startTime == "13:45") return@repeat
                delay(20)
            }
            assertEquals(12, slots.size)
            assertEquals("13:45", slots[5].startTime)
            assertEquals("20:20", slots[11].startTime)

            // 新建课表也应直接生成 12 节正确标准作息
            courseTableRepo.createNewCourseTable("新学期课表")
            val newTable = courseTableRepo.getAllCourseTables().first().first { it.name == "新学期课表" }
            val newSlots = db.timeSlotDao().getTimeSlotsOnceByTimeTableId(newTable.id)
            assertNotNull(newSlots)
            assertEquals(12, newSlots.size)
            assertEquals(NjuptTimeSlots.defaultTimeSlots(newTable.id), newSlots)
        }
}
