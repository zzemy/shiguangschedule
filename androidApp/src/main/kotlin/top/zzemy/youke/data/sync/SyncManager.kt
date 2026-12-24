package top.zzemy.youke.data.sync

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import top.zzemy.youke.data.repository.StyleSettingsRepository
import top.zzemy.youke.service.CourseNotificationWorker
import top.zzemy.youke.service.DndSchedulerWorker
import top.zzemy.youke.widget.WidgetMidnightScheduler
import top.zzemy.youke.widget.WorkManagerHelper
import top.zzemy.youke.widget.updateAllWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import org.koin.core.annotation.Single
import kotlin.time.Duration.Companion.milliseconds

/**
 * 平台层同步管理器（Android 端）。
 * 仅负责响应共享层 (KMP) 的同步完成信号与 Android 本地样式更新，执行系统 Widget 刷新及 WorkManager 调度。
 */
@OptIn(FlowPreview::class)
@Single(createdAtStart = true)
class SyncManager(
    private val appContext: Context,
    private val widgetDataSynchronizer: WidgetDataSynchronizer,
    private val styleSettingsRepository: StyleSettingsRepository
) {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    init {
        // 1. 监听 KMP 共享层的同步完成信号（包含了课表变更与通知/自动化设置变更）
        widgetDataSynchronizer.syncCompletedFlow
            .debounce(300L.milliseconds)
            .onEach {
                Log.d("SyncManager", "收到共享层同步完成通知，正在调度 Worker 任务及刷新小组件...")
                triggerNotificationWorker()
                DndSchedulerWorker.enqueueWork(appContext)
                updateAllWidgets(appContext)
            }
            .launchIn(scope)

        // 2. 监听 Android 端专属的样式更新事件
        styleSettingsRepository.styleUpdatedFlow
            .debounce(300L.milliseconds)
            .onEach {
                Log.d("SyncManager", "收到样式更改通知，正在刷新小组件...")
                updateAllWidgets(appContext)
            }
            .launchIn(scope)

        Log.d("SyncManager", "Android 平台同步调度器初始化完毕。")
    }

    private fun triggerNotificationWorker() {
        enqueueCourseNotificationWorker(appContext)
    }
}

/** 重新入队课程提醒 Worker，供 SyncManager 与开机恢复共用。 */
internal fun enqueueCourseNotificationWorker(context: Context) {
    val workRequest = OneTimeWorkRequestBuilder<CourseNotificationWorker>().build()
    WorkManager.getInstance(context).enqueueUniqueWork(
        "CourseNotificationWorker_Sync_Update",
        ExistingWorkPolicy.REPLACE,
        workRequest
    )
}

/**
 * 开机/系统时间变更/应用更新/精确闹钟权限变更广播接收器：
 * 重新调度课程提醒、恢复自动模式闹钟并校准当前自动模式状态。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isExactAlarmPermissionChanged =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        val isSupported = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            isExactAlarmPermissionChanged
        if (!isSupported) return

        Log.i("BootReceiver", "收到系统事件 $action，正在恢复闹钟调度与自动模式状态校准。")
        enqueueCourseNotificationWorker(context)
        DndSchedulerWorker.enqueueWork(context, expedited = true)
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            WidgetMidnightScheduler.scheduleNextMidnightRefresh(context)
            WorkManagerHelper.enqueueWidgetRefreshNow(context)
        }
    }
}