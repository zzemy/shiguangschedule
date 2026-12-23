package com.xingheyuzhuan.shiguangschedule.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 监听日期变更、时间/时区修改、应用覆盖安装及午夜闹钟广播，
 * 在后台快速入队一次性小组件刷新与数据同步任务，并重新安排下一次午夜闹钟。
 */
class WidgetDateChangeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val appContext = context.applicationContext
        val pendingResult = runCatching { goAsync() }.getOrNull()
        receiverScope.launch {
            try {
                Log.d(TAG, "收到日期/午夜刷新广播: $action")
                WidgetMidnightScheduler.scheduleNextMidnightRefresh(appContext)
                WorkManagerHelper.enqueueWidgetRefreshNow(appContext)
            } catch (e: Exception) {
                Log.e(TAG, "处理小组件日期刷新广播失败: $action", e)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        private const val TAG = "WidgetDateChangeReceiver"
        private val receiverScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            WidgetMidnightScheduler.ACTION_MIDNIGHT_REFRESH
        )
    }
}
