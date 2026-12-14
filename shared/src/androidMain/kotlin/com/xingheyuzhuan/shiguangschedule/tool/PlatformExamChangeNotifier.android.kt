package com.xingheyuzhuan.shiguangschedule.tool

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamArrangementChange
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * Android 端考试变更本地通知实现，复用课程提醒通道 `course_notification_channel`。
 */
actual object PlatformExamChangeNotifier : KoinComponent {
    private const val NOTIFICATION_CHANNEL_ID = "course_notification_channel"
    private const val CHANNEL_FALLBACK_NAME = "课程提醒"
    private const val NOTIFICATION_ID_EXAM_CHANGE = 50201

    actual fun notifyExamChanges(changes: List<ExamArrangementChange>) {
        if (changes.isEmpty()) return
        val context: Context = runCatching { get<Context>() }.getOrNull() ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (nm.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                CHANNEL_FALLBACK_NAME,
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(channel)
        }

        val title = "${changes.size} 场考试安排有变更"
        val summaryText = if (changes.size == 1) {
            val first = changes.first()
            val detail = first.fieldChanges.joinToString("，") {
                "${it.fieldLabel}：${it.oldValue} → ${it.newValue}"
            }
            "${first.courseName}（$detail）"
        } else {
            val preview = changes.take(2).joinToString("、") { it.courseName }
            if (changes.size > 2) "$preview 等 ${changes.size} 场考试时间/考场有更新"
            else "$preview 考试安排已更新"
        }

        val detailLines = changes.joinToString("\n") { item ->
            val fields = item.fieldChanges.joinToString("；") {
                "${it.fieldLabel} ${it.oldValue} → ${it.newValue}"
            }
            "${item.courseName}：$fields"
        }

        val smallIconRes = context.resources
            .getIdentifier("ic_notification", "drawable", context.packageName)
            .takeIf { it != 0 }
            ?: context.applicationInfo.icon

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentIntent = launchIntent?.let { intent ->
            PendingIntent.getActivity(
                context,
                NOTIFICATION_ID_EXAM_CHANGE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val builder = Notification.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(smallIconRes)
            .setContentTitle(title)
            .setContentText(summaryText)
            .setStyle(
                Notification.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(detailLines)
            )
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_EVENT)
            .setShowWhen(true)

        if (contentIntent != null) {
            builder.setContentIntent(contentIntent)
        }

        nm.notify(NOTIFICATION_ID_EXAM_CHANGE, builder.build())
    }
}
