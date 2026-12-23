package com.xingheyuzhuan.shiguangschedule.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 负责调度小组件每日午夜（00:00:05）自动刷新闹钟。
 *
 * 使用固定 requestCode 与 [PendingIntent.FLAG_UPDATE_CURRENT] 保证幂等覆盖，
 * 避免重复调用叠加多个闹钟；无精确闹钟权限时自动回退至非精确省电兼容闹钟。
 */
object WidgetMidnightScheduler {

    private const val TAG = "WidgetMidnightScheduler"
    const val ACTION_MIDNIGHT_REFRESH =
        "com.xingheyuzhuan.shiguangschedule.ACTION_WIDGET_MIDNIGHT_REFRESH"
    private const val REQUEST_CODE_MIDNIGHT_REFRESH = 20001
    private val MIDNIGHT_TARGET_TIME: LocalTime = LocalTime.of(0, 0, 5)

    fun scheduleNextMidnightRefresh(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val zoneId = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zoneId)
        val todayTarget = now.toLocalDate().atTime(MIDNIGHT_TARGET_TIME).atZone(zoneId)
        val nextTrigger = if (todayTarget.isAfter(now.plusSeconds(1))) {
            todayTarget
        } else {
            now.toLocalDate().plusDays(1).atTime(MIDNIGHT_TARGET_TIME).atZone(zoneId)
        }
        val triggerAtMillis = nextTrigger.toInstant().toEpochMilli()

        val intent = Intent(appContext, WidgetDateChangeReceiver::class.java).apply {
            action = ACTION_MIDNIGHT_REFRESH
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE_MIDNIGHT_REFRESH,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        try {
            if (canScheduleExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
            Log.d(TAG, "已调度下一次午夜小组件刷新: $nextTrigger (exact=$canScheduleExact)")
        } catch (e: SecurityException) {
            Log.w(TAG, "精确闹钟权限受限，回退为非精确闹钟", e)
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }
}
