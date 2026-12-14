package com.xingheyuzhuan.shiguangschedule.widget.next_class

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.android.annotation.KoinWorker

/**
 * 定时刷新「下节课 / 下一场考试」小组件的保底 Worker。
 */
@KoinWorker
class NextClassWidgetUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            withContext(Dispatchers.IO) {
                NextClassWidgetProvider.updateWidgetsSync(applicationContext)
            }
            Result.success()
        } catch (e: Exception) {
            Log.e("NextClassWidgetWorker", "定时刷新失败", e)
            Result.retry()
        }
    }
}
