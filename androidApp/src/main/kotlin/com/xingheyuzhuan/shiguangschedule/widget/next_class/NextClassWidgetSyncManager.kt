package com.xingheyuzhuan.shiguangschedule.widget.next_class

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import org.koin.core.annotation.Single

/**
 * 负责在应用进程存活期间动态监听息屏唤醒（ACTION_SCREEN_ON / ACTION_USER_PRESENT）
 * 与分钟级时钟滴答（ACTION_TIME_TICK），并主动通知「下节课 / 下一场考试」小组件刷新。
 */
@Single(createdAtStart = true)
class NextClassWidgetSyncManager(
    appContext: Context
) {
    private val appContext = appContext.applicationContext

    private val systemEventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val ctx = context ?: return
            if (!NextClassWidgetProvider.hasActiveWidgets(ctx)) return
            NextClassWidgetProvider.sendRefreshBroadcast(ctx)
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this.appContext,
            systemEventReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }
}
