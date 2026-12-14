package com.xingheyuzhuan.shiguangschedule.widget.next_class

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import java.util.concurrent.Executors

/**
 * 桌面「下节课 / 下一场考试」4x2 原生小组件接收器。
 *
 * 刷新时机：
 * 1. 系统周期更新 (onUpdate / updatePeriodMillis = 1800000)；
 * 2. 尺寸变更 (onAppWidgetOptionsChanged)；
 * 3. 分钟级时钟滴答、亮屏唤醒、解锁、时间/时区/日期变更广播；
 * 4. App 内课表或考试数据变更后发送的刷新广播 [ACTION_REFRESH]；
 * 5. WorkManager 周期保底任务 [NextClassWorkManagerHelper]。
 */
class NextClassWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        refreshAsync(context, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        refreshAsync(context, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action !in REFRESH_ACTIONS) return

        val appWidgetManager = AppWidgetManager.getInstance(context)
        val ids = appWidgetManager.getAppWidgetIds(
            ComponentName(context, NextClassWidgetProvider::class.java)
        )
        if (ids.isEmpty()) return

        refreshAsync(context, ids)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        NextClassWorkManagerHelper.schedulePeriodicWork(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        NextClassWorkManagerHelper.cancelPeriodicWork(context)
    }

    private fun refreshAsync(context: Context, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        val pendingResult = runCatching { goAsync() }.getOrNull()
        if (pendingResult == null) {
            ioExecutor.execute {
                updateWidgetsSync(appContext, appWidgetIds)
            }
            return
        }

        ioExecutor.execute {
            try {
                updateWidgetsSync(appContext, appWidgetIds)
            } catch (t: Throwable) {
                Log.e(TAG, "异步刷新下节课小组件失败", t)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        private const val TAG = "NextClassWidget"
        const val ACTION_REFRESH = "com.xingheyuzhuan.shiguangschedule.ACTION_NEXT_CLASS_WIDGET_REFRESH"

        private val REFRESH_ACTIONS = setOf(
            ACTION_REFRESH,
            Intent.ACTION_TIME_TICK,
            Intent.ACTION_SCREEN_ON,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED
        )

        private val ioExecutor = Executors.newSingleThreadExecutor()

        /**
         * 判断桌面是否存在至少一个该小组件实例。
         */
        fun hasActiveWidgets(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, NextClassWidgetProvider::class.java)
            )
            return ids.isNotEmpty()
        }

        /**
         * 向桌面「下节课 / 下一场考试」小组件发送显式刷新广播。
         */
        fun sendRefreshBroadcast(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val componentName = ComponentName(appContext, NextClassWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(componentName)
            if (ids.isEmpty()) return

            val intent = Intent(appContext, NextClassWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            appContext.sendBroadcast(intent)
        }

        /**
         * 必须在后台线程执行：读取本地数据并更新指定小组件实例。
         */
        fun updateWidgetsSync(context: Context, appWidgetIds: IntArray? = null) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val targetIds = appWidgetIds ?: manager.getAppWidgetIds(
                ComponentName(appContext, NextClassWidgetProvider::class.java)
            )
            if (targetIds.isEmpty()) return

            val state = NextClassWidgetDataReader.readBlocking(appContext)
            val remoteViews = NextClassWidgetRenderer.render(appContext, state)

            for (appWidgetId in targetIds) {
                runCatching {
                    manager.updateAppWidget(appWidgetId, remoteViews)
                }.onFailure { error ->
                    Log.e(TAG, "更新小组件实例 $appWidgetId 失败", error)
                    runCatching {
                        manager.updateAppWidget(
                            appWidgetId,
                            NextClassWidgetRenderer.renderFallback(appContext)
                        )
                    }
                }
            }
        }
    }
}
