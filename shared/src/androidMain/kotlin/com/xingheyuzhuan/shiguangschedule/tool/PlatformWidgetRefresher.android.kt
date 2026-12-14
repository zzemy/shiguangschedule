package com.xingheyuzhuan.shiguangschedule.tool

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

actual object PlatformWidgetRefresher : KoinComponent {
    private const val NEXT_CLASS_PROVIDER_CLASS =
        "com.xingheyuzhuan.shiguangschedule.widget.next_class.NextClassWidgetProvider"
    private const val ACTION_NEXT_CLASS_WIDGET_REFRESH =
        "com.xingheyuzhuan.shiguangschedule.ACTION_NEXT_CLASS_WIDGET_REFRESH"

    actual fun refreshNextClassWidget() {
        runCatching {
            val context: Context = get()
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, NEXT_CLASS_PROVIDER_CLASS)
            val ids = appWidgetManager.getAppWidgetIds(componentName)
            if (ids.isEmpty()) return

            val intent = Intent(ACTION_NEXT_CLASS_WIDGET_REFRESH).apply {
                component = componentName
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }
    }
}
