package com.xingheyuzhuan.shiguangschedule.tool

import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamArrangementChange

/**
 * 考试安排变更本地通知分发器（跨平台抽象）。
 */
expect object PlatformExamChangeNotifier {
    /**
     * 当检测到考试时间、考场或座位号发生变更时发送本地通知。
     */
    fun notifyExamChanges(changes: List<ExamArrangementChange>)
}
