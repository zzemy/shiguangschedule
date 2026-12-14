package com.xingheyuzhuan.shiguangschedule.widget.next_class

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * 「下节课 / 下一场考试」小组件周期刷新调度器。
 */
internal object NextClassWorkManagerHelper {

    private const val WORK_NAME = "NextClassWidgetUpdateWorker_Periodic"

    fun schedulePeriodicWork(context: Context) {
        val request = PeriodicWorkRequestBuilder<NextClassWidgetUpdateWorker>(
            15,
            TimeUnit.MINUTES
        ).build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelPeriodicWork(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
