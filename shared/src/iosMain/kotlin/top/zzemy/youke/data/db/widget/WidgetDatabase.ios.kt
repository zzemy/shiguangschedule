package top.zzemy.youke.data.db.widget

import androidx.room3.Room
import androidx.sqlite.driver.NativeSQLiteDriver
import top.zzemy.youke.data.di.AppStorage

actual fun createWidgetDatabase(appStorage: AppStorage): WidgetDatabase {
    val dbPath = appStorage.getDatabasePath("widget_database")
    return Room.databaseBuilder<WidgetDatabase>(
        name = dbPath,
        factory = { WidgetDatabaseConstructor.initialize() }
    )
        .fallbackToDestructiveMigration(true)
        .setDriver(NativeSQLiteDriver())
        .build()
}