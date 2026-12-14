package com.xingheyuzhuan.shiguangschedule.widget.next_class

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.xingheyuzhuan.shiguangschedule.MainActivity
import com.xingheyuzhuan.shiguangschedule.R

/**
 * 「下节课 / 下一场考试」4x2 原生 RemoteViews 渲染器。
 * 浅色/深色主题通过系统资源限定符（values / values-night、drawable / drawable-night）自动跟随系统。
 */
internal object NextClassWidgetRenderer {

    private val BADGE_IDS = intArrayOf(
        R.id.tv_badge_class,
        R.id.tv_badge_ongoing,
        R.id.tv_badge_exam
    )

    private val COUNTDOWN_IDS = intArrayOf(
        R.id.tv_countdown_class,
        R.id.tv_countdown_ongoing,
        R.id.tv_countdown_exam
    )

    fun render(context: Context, state: NextClassWidgetState): RemoteViews {
        return try {
            val rv = RemoteViews(context.packageName, R.layout.widget_next_class_native)
            bindRootClick(context, rv)

            when (state) {
                is NextClassWidgetState.NextClass -> renderNextClass(context, rv, state)
                is NextClassWidgetState.NextExam -> renderNextExam(context, rv, state)
                NextClassWidgetState.Empty -> renderEmpty(
                    rv = rv,
                    title = context.getString(R.string.widget_next_class_empty_title),
                    hint = context.getString(R.string.widget_next_class_empty_hint)
                )
                is NextClassWidgetState.Error -> renderEmpty(
                    rv = rv,
                    title = context.getString(R.string.widget_next_class_fallback_title),
                    hint = context.getString(R.string.widget_next_class_fallback_hint)
                )
            }
            rv
        } catch (_: Throwable) {
            renderFallback(context)
        }
    }

    fun renderFallback(context: Context): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_next_class_native)
        runCatching { bindRootClick(context, rv) }
        renderEmpty(
            rv = rv,
            title = context.getString(R.string.widget_next_class_fallback_title),
            hint = context.getString(R.string.widget_next_class_fallback_hint)
        )
        return rv
    }

    private fun renderNextClass(
        context: Context,
        rv: RemoteViews,
        state: NextClassWidgetState.NextClass
    ) {
        rv.setViewVisibility(R.id.container_content, View.VISIBLE)
        rv.setViewVisibility(R.id.container_empty, View.GONE)

        if (state.isOngoing) {
            selectVisibleView(rv, R.id.tv_badge_ongoing, BADGE_IDS)
            selectVisibleView(rv, R.id.tv_countdown_ongoing, COUNTDOWN_IDS)
            rv.setTextViewText(
                R.id.tv_countdown_ongoing,
                context.getString(R.string.widget_next_class_ongoing)
            )
        } else {
            selectVisibleView(rv, R.id.tv_badge_class, BADGE_IDS)
            selectVisibleView(rv, R.id.tv_countdown_class, COUNTDOWN_IDS)
            rv.setTextViewText(
                R.id.tv_countdown_class,
                context.getString(R.string.widget_next_class_minutes_left, state.minutesUntilStart)
            )
        }

        rv.setTextViewText(R.id.tv_course_title, state.courseName)
        rv.setTextViewText(R.id.tv_time_range, "${state.startTime}-${state.endTime}")
        rv.setViewVisibility(R.id.tv_meta_separator, View.VISIBLE)
        rv.setTextViewText(
            R.id.tv_location,
            state.location.ifBlank { context.getString(R.string.widget_next_class_unknown_location) }
        )
    }

    private fun renderNextExam(
        context: Context,
        rv: RemoteViews,
        state: NextClassWidgetState.NextExam
    ) {
        rv.setViewVisibility(R.id.container_content, View.VISIBLE)
        rv.setViewVisibility(R.id.container_empty, View.GONE)

        selectVisibleView(rv, R.id.tv_badge_exam, BADGE_IDS)
        selectVisibleView(rv, R.id.tv_countdown_exam, COUNTDOWN_IDS)

        val countdownText = if (state.daysLeft <= 0L) {
            context.getString(R.string.widget_next_class_exam_today)
        } else {
            context.getString(R.string.widget_next_class_exam_days_left, state.daysLeft)
        }
        rv.setTextViewText(R.id.tv_countdown_exam, countdownText)

        rv.setTextViewText(R.id.tv_course_title, state.courseName)

        val datePart = "${state.date.monthValue}月${state.date.dayOfMonth}日"
        val timePart = when {
            state.startTime.isNotBlank() && state.endTime.isNotBlank() ->
                " ${state.startTime}-${state.endTime}"
            state.startTime.isNotBlank() ->
                " ${state.startTime}"
            else -> ""
        }
        rv.setTextViewText(R.id.tv_time_range, "$datePart$timePart")
        rv.setViewVisibility(R.id.tv_meta_separator, View.VISIBLE)
        rv.setTextViewText(
            R.id.tv_location,
            state.location.ifBlank { context.getString(R.string.widget_next_class_unknown_exam_location) }
        )
    }

    private fun renderEmpty(rv: RemoteViews, title: String, hint: String) {
        rv.setViewVisibility(R.id.container_content, View.GONE)
        rv.setViewVisibility(R.id.container_empty, View.VISIBLE)
        rv.setTextViewText(R.id.tv_empty_title, title)
        rv.setTextViewText(R.id.tv_empty_hint, hint)
    }

    private fun selectVisibleView(rv: RemoteViews, targetId: Int, groupIds: IntArray) {
        for (id in groupIds) {
            rv.setViewVisibility(id, if (id == targetId) View.VISIBLE else View.GONE)
        }
    }

    private fun bindRootClick(context: Context, rv: RemoteViews) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        rv.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
    }

    private const val REQUEST_CODE_OPEN_APP = 40201
}
