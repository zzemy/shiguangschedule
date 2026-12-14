package com.xingheyuzhuan.shiguangschedule.widget.next_class

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.xingheyuzhuan.shiguangschedule.data.db.main.ALL_MIGRATIONS
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseTimeBinding.TargetType
import com.xingheyuzhuan.shiguangschedule.data.db.main.MainAppDatabase
import com.xingheyuzhuan.shiguangschedule.data.db.main.MainAppDatabaseConstructor
import com.xingheyuzhuan.shiguangschedule.data.db.main.ScheduleEvent
import com.xingheyuzhuan.shiguangschedule.data.db.main.TimeSlot
import com.xingheyuzhuan.shiguangschedule.data.model.AppSettingsModel
import com.xingheyuzhuan.shiguangschedule.data.model.Holiday
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.number
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.named
import org.koin.mp.KoinPlatform
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

internal sealed interface NextClassWidgetState {
    data class NextClass(
        val courseName: String,
        val startTime: String,
        val endTime: String,
        val location: String,
        val isOngoing: Boolean,
        val minutesUntilStart: Long
    ) : NextClassWidgetState

    data class NextExam(
        val courseName: String,
        val date: LocalDate,
        val startTime: String,
        val endTime: String,
        val location: String,
        val daysLeft: Long
    ) : NextClassWidgetState

    data object Empty : NextClassWidgetState

    data class Error(val reason: String? = null) : NextClassWidgetState
}

/**
 * 桌面「下节课 / 下一场考试」小组件的轻量级只读数据读取器。
 *
 * - 不依赖 Compose / ViewModel；
 * - 通过 Room.databaseBuilder 与 DataStore 读取本地课表与考试数据（仅读不写）；
 * - 任何异常均捕获并返回兜底状态，确保小组件不崩溃。
 */
internal object NextClassWidgetDataReader {

    private const val TAG = "NextClassWidgetReader"
    private const val MAIN_DB_NAME = "main_app_database"
    private const val DATASTORE_RELATIVE_PATH = "datastore/app_settings.preferences_pb"
    private const val QUERY_TIMEOUT_MS = 3000L

    private val TIME_FORMATTER_FLEXIBLE = DateTimeFormatter.ofPattern("H:mm")
    private val TIME_FORMATTER_DISPLAY = DateTimeFormatter.ofPattern("HH:mm")
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedDb: MainAppDatabase? = null

    @Volatile
    private var cachedFallbackDataStore: DataStore<Preferences>? = null

    private data class SettingsSnapshot(
        val currentCourseTableId: String?,
        val holidayDates: Set<LocalDate>
    )

    private data class TodayCourseCandidate(
        val name: String,
        val startTime: LocalTime,
        val endTime: LocalTime,
        val startText: String,
        val endText: String,
        val location: String
    )

    /**
     * 必须在后台线程调用（如 BroadcastReceiver.goAsync + 后台线程或 WorkManager）。
     */
    fun readBlocking(context: Context): NextClassWidgetState {
        return try {
            val appContext = context.applicationContext
            val dbFile = appContext.getDatabasePath(MAIN_DB_NAME)
            if (!dbFile.exists()) {
                return NextClassWidgetState.Empty
            }

            val settings = readSettingsSnapshot(appContext)
            val db = getOrCreateReadOnlyDatabase(appContext, dbFile.absolutePath)

            val today = LocalDate.now()
            val now = LocalTime.now()

            runBlocking {
                withTimeoutOrNull(QUERY_TIMEOUT_MS) {
                    queryWidgetState(db, settings, today, now)
                } ?: NextClassWidgetState.Error("查询超时")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "读取下节课/考试数据失败", t)
            NextClassWidgetState.Error(t.message)
        }
    }

    private fun readSettingsSnapshot(appContext: Context): SettingsSnapshot {
        val dataStoreFile = File(appContext.filesDir, DATASTORE_RELATIVE_PATH)
        if (!dataStoreFile.exists()) {
            return SettingsSnapshot(currentCourseTableId = null, holidayDates = emptySet())
        }

        val dataStore = getOrCreateDataStore(appContext, dataStoreFile)
        val prefs = runCatching {
            runBlocking {
                withTimeoutOrNull(1500L) {
                    dataStore.data.first()
                }
            }
        }.onFailure {
            Log.w(TAG, "读取 DataStore 设置失败，使用默认值", it)
        }.getOrNull()

        if (prefs == null) {
            return SettingsSnapshot(currentCourseTableId = null, holidayDates = emptySet())
        }

        val tableId = prefs[AppSettingsModel.KEY_CURRENT_COURSE_TABLE_ID]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val rawHolidays = prefs[AppSettingsModel.KEY_HOLIDAYS_JSON]
        val holidayDates = if (!rawHolidays.isNullOrBlank()) {
            runCatching {
                json.decodeFromString<List<Holiday>>(rawHolidays)
                    .asSequence()
                    .filter { it.isHoliday }
                    .flatMap { it.dates.asSequence() }
                    .map { LocalDate.of(it.year, it.month.number, it.day) }
                    .toSet()
            }.getOrDefault(emptySet())
        } else {
            emptySet()
        }

        return SettingsSnapshot(currentCourseTableId = tableId, holidayDates = holidayDates)
    }

    private fun getOrCreateDataStore(
        appContext: Context,
        dataStoreFile: File
    ): DataStore<Preferences> {
        // 若同进程内 Koin 已持有同一文件的单例 DataStore，优先复用以避免 DataStore 多实例冲突
        val koinDataStore = runCatching {
            KoinPlatform.getKoinOrNull()?.get<DataStore<Preferences>>(named("AppSettings"))
        }.getOrNull()
        if (koinDataStore != null) {
            return koinDataStore
        }

        return cachedFallbackDataStore ?: synchronized(this) {
            cachedFallbackDataStore ?: PreferenceDataStoreFactory.create(
                produceFile = { File(appContext.filesDir, DATASTORE_RELATIVE_PATH).also { it.parentFile?.mkdirs() } }
            ).also { cachedFallbackDataStore = it }
        }
    }

    private fun getOrCreateReadOnlyDatabase(
        appContext: Context,
        dbPath: String
    ): MainAppDatabase {
        return cachedDb ?: synchronized(this) {
            cachedDb ?: Room.databaseBuilder<MainAppDatabase>(
                context = appContext,
                name = dbPath,
                factory = { MainAppDatabaseConstructor.initialize() }
            )
                .addMigrations(*ALL_MIGRATIONS)
                .setDriver(AndroidSQLiteDriver())
                .build()
                .also { cachedDb = it }
        }
    }

    private suspend fun queryWidgetState(
        db: MainAppDatabase,
        settings: SettingsSnapshot,
        today: LocalDate,
        now: LocalTime
    ): NextClassWidgetState {
        val tableId = settings.currentCourseTableId
            ?: db.courseTableDao().getFirstTableOnce()?.id
            ?: return NextClassWidgetState.Empty

        val todayStr = today.toString()

        // 1. 优先查询「今天剩余时间」里的最近一节课
        val nextClass = findNextClassToday(db, tableId, settings.holidayDates, today, todayStr, now)
        if (nextClass != null) {
            return nextClass
        }

        // 2. 今天没有剩余课程时，查询下一场考试
        val nextExam = findNextExam(db, tableId, today, todayStr, now)
        if (nextExam != null) {
            return nextExam
        }

        // 3. 两者都没有
        return NextClassWidgetState.Empty
    }

    private suspend fun findNextClassToday(
        db: MainAppDatabase,
        tableId: String,
        holidayDates: Set<LocalDate>,
        today: LocalDate,
        todayStr: String,
        now: LocalTime
    ): NextClassWidgetState.NextClass? {
        val candidates = mutableListOf<TodayCourseCandidate>()

        val config = db.courseTableConfigDao().getConfigOnce(tableId)
        val currentWeek = computeWeekNumber(
            targetDate = today,
            startDateStr = config?.semesterStartDate,
            totalWeeks = config?.semesterTotalWeeks ?: 0,
            firstDayOfWeekInt = config?.firstDayOfWeek ?: 1
        )

        val isHolidayToday = today in holidayDates
        if (currentWeek != null && !isHolidayToday) {
            val courses = db.courseDao()
                .getCoursesWithWeeksByDayAndWeek(tableId, today.dayOfWeek.value, currentWeek)
                .first()

            if (courses.isNotEmpty()) {
                val effectiveSlots = getEffectiveTimeSlotsOnce(db, tableId, today, todayStr)
                val slotMap = effectiveSlots.associateBy { it.number }

                for (item in courses) {
                    val course = item.course
                    val rawStart: String?
                    val rawEnd: String?
                    if (course.isCustomTime) {
                        rawStart = course.customStartTime
                        rawEnd = course.customEndTime
                    } else {
                        rawStart = course.startSection?.let { slotMap[it]?.startTime }
                        rawEnd = course.endSection?.let { slotMap[it]?.endTime }
                    }

                    val startLocal = parseLocalTime(rawStart) ?: continue
                    val endLocal = parseLocalTime(rawEnd) ?: continue
                    if (!endLocal.isAfter(now)) continue

                    candidates.add(
                        TodayCourseCandidate(
                            name = course.name.trim(),
                            startTime = startLocal,
                            endTime = endLocal,
                            startText = startLocal.format(TIME_FORMATTER_DISPLAY),
                            endText = endLocal.format(TIME_FORMATTER_DISPLAY),
                            location = course.position.trim()
                        )
                    )
                }
            }
        }

        // 同时纳入今日补课事件（MAKEUP），与周课表/今日课表一致
        val todayEvents = db.scheduleEventDao().getEventsForDateFlow(tableId, todayStr).first()
        for (event in todayEvents) {
            if (!event.type.equals("MAKEUP", ignoreCase = true)) continue
            val startLocal = parseLocalTime(event.startTime) ?: continue
            val endLocal = parseLocalTime(event.endTime) ?: continue
            if (!endLocal.isAfter(now)) continue

            candidates.add(
                TodayCourseCandidate(
                    name = event.title.trim(),
                    startTime = startLocal,
                    endTime = endLocal,
                    startText = startLocal.format(TIME_FORMATTER_DISPLAY),
                    endText = endLocal.format(TIME_FORMATTER_DISPLAY),
                    location = event.location?.trim().orEmpty()
                )
            )
        }

        val nearest = candidates
            .filter { it.name.isNotBlank() }
            .minWithOrNull(compareBy<TodayCourseCandidate>({ it.startTime }, { it.endTime }, { it.name }))
            ?: return null

        val isOngoing = !now.isBefore(nearest.startTime) && now.isBefore(nearest.endTime)
        val minutesUntilStart = if (isOngoing) {
            0L
        } else {
            val seconds = Duration.between(now, nearest.startTime).seconds
            ((seconds + 59L) / 60L).coerceAtLeast(1L)
        }

        return NextClassWidgetState.NextClass(
            courseName = nearest.name,
            startTime = nearest.startText,
            endTime = nearest.endText,
            location = nearest.location,
            isOngoing = isOngoing,
            minutesUntilStart = minutesUntilStart
        )
    }

    private suspend fun findNextExam(
        db: MainAppDatabase,
        tableId: String,
        today: LocalDate,
        todayStr: String,
        now: LocalTime
    ): NextClassWidgetState.NextExam? {
        val upcomingExams = db.scheduleEventDao()
            .getUpcomingExamsFlow(tableId, todayStr)
            .first()

        val validExam = upcomingExams
            .asSequence()
            .mapNotNull { event ->
                val date = runCatching { LocalDate.parse(event.date.trim()) }.getOrNull() ?: return@mapNotNull null
                val title = event.title.trim()
                if (title.isBlank()) return@mapNotNull null

                if (date.isBefore(today)) return@mapNotNull null
                if (date == today) {
                    val endLocal = parseLocalTime(event.endTime)
                    val startLocal = parseLocalTime(event.startTime)
                    val stillRemaining = when {
                        endLocal != null -> endLocal.isAfter(now)
                        startLocal != null -> !startLocal.isBefore(now)
                        else -> true
                    }
                    if (!stillRemaining) return@mapNotNull null
                }

                Triple(event, date, parseLocalTime(event.startTime))
            }
            .minWithOrNull(
                compareBy<Triple<ScheduleEvent, LocalDate, LocalTime?>>(
                    { it.second },
                    { it.third ?: LocalTime.MAX },
                    { it.first.title }
                )
            ) ?: return null

        val (event, examDate, _) = validExam
        val daysLeft = ChronoUnit.DAYS.between(today, examDate).coerceAtLeast(0L)
        val startFormatted = parseLocalTime(event.startTime)?.format(TIME_FORMATTER_DISPLAY)
            ?: event.startTime?.trim().orEmpty()
        val endFormatted = parseLocalTime(event.endTime)?.format(TIME_FORMATTER_DISPLAY)
            ?: event.endTime?.trim().orEmpty()

        return NextClassWidgetState.NextExam(
            courseName = event.title.trim(),
            date = examDate,
            startTime = startFormatted,
            endTime = endFormatted,
            location = event.location?.trim().orEmpty(),
            daysLeft = daysLeft
        )
    }

    private suspend fun getEffectiveTimeSlotsOnce(
        db: MainAppDatabase,
        tableId: String,
        today: LocalDate,
        todayStr: String
    ): List<TimeSlot> {
        val binding = db.courseTimeBindingDao().getBindingByCourseTableId(tableId)
            ?: return db.timeSlotDao().getTimeSlotsOnceByTimeTableId(tableId)

        if (binding.targetType == TargetType.SINGLE) {
            return db.timeSlotDao().getTimeSlotsOnceByTimeTableId(binding.targetId)
        }

        val combo = db.timeTableComboDao().getComboById(binding.targetId)
        val rules = db.timeTableComboDao().getRuleListByComboId(binding.targetId)
        val comboBaseTableId = combo?.baseTimeTableId ?: tableId
        val baseSlots = db.timeSlotDao().getTimeSlotsOnceByTimeTableId(comboBaseTableId)

        val matchedTargetId = rules
            .firstOrNull { todayStr in it.startDate..it.endDate }
            ?.targetTimeTableId

        if (matchedTargetId == null || matchedTargetId == comboBaseTableId) {
            return baseSlots
        }

        val targetSlots = db.timeSlotDao().getTimeSlotsOnceByTimeTableId(matchedTargetId)
        if (baseSlots.isEmpty()) return targetSlots
        if (targetSlots.isEmpty()) return baseSlots

        val targetMap = targetSlots.associateBy { it.number }
        return baseSlots.map { base ->
            val target = targetMap[base.number]
            if (target != null) {
                base.copy(
                    startTime = target.startTime,
                    endTime = target.endTime,
                    alias = target.alias,
                    timeTableId = matchedTargetId
                )
            } else {
                base
            }
        }
    }

    private fun computeWeekNumber(
        targetDate: LocalDate,
        startDateStr: String?,
        totalWeeks: Int,
        firstDayOfWeekInt: Int
    ): Int? {
        if (startDateStr.isNullOrBlank() || totalWeeks <= 0) return null
        val parsedStart = runCatching { LocalDate.parse(startDateStr.trim()) }.getOrNull() ?: return null
        val firstDayOfWeek = DayOfWeek.of(firstDayOfWeekInt.coerceIn(1, 7))

        val alignedStart = previousOrSame(parsedStart, firstDayOfWeek)
        val alignedTarget = previousOrSame(targetDate, firstDayOfWeek)

        val diffDays = ChronoUnit.DAYS.between(alignedStart, alignedTarget)
        if (diffDays < 0L) return null
        val week = (diffDays / 7L).toInt() + 1
        return if (week in 1..totalWeeks) week else null
    }

    private fun previousOrSame(date: LocalDate, targetDay: DayOfWeek): LocalDate {
        val diff = (date.dayOfWeek.value - targetDay.value + 7) % 7
        return date.minusDays(diff.toLong())
    }

    private fun parseLocalTime(raw: String?): LocalTime? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { LocalTime.parse(cleaned, TIME_FORMATTER_FLEXIBLE) }.getOrNull()
    }
}
