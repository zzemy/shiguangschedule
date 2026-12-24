package top.zzemy.youke.data.db.main

import androidx.room3.AutoMigration
import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.DeleteTable
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.AutoMigrationSpec
import top.zzemy.youke.data.di.AppStorage

@Database(
    entities = [
        CourseTable::class,
        Course::class,
        CourseWeek::class,
        TimeSlot::class,
        CourseTableConfig::class,
        TimeTable::class,
        CourseTimeBinding::class,
        TimeTableCombo::class,
        TimeTableComboRule::class,
        ScheduleEvent::class
    ],
    version = 10,
    autoMigrations = [
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5, spec = MainAppDatabase.RemoveAppSettingsSpec::class),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10)
    ],
    exportSchema = true
)
@ConstructedBy(MainAppDatabaseConstructor::class)
abstract class MainAppDatabase : RoomDatabase() {

    @DeleteTable(tableName = "app_settings")
    class RemoveAppSettingsSpec : AutoMigrationSpec

    abstract fun courseTableDao(): CourseTableDao
    abstract fun courseDao(): CourseDao
    abstract fun courseWeekDao(): CourseWeekDao
    abstract fun timeSlotDao(): TimeSlotDao
    abstract fun courseTableConfigDao(): CourseTableConfigDao
    abstract fun timeTableDao(): TimeTableDao
    abstract fun courseTimeBindingDao(): CourseTimeBindingDao
    abstract fun timeTableComboDao(): TimeTableComboDao
    abstract fun scheduleEventDao(): ScheduleEventDao

    companion object {
        fun getDatabase(appStorage: AppStorage): MainAppDatabase {
            return createMainDatabase(appStorage)
        }
    }
}

expect fun createMainDatabase(appStorage: AppStorage): MainAppDatabase

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object MainAppDatabaseConstructor : RoomDatabaseConstructor<MainAppDatabase>