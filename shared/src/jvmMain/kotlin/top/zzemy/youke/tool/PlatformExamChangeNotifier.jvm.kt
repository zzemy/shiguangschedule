package top.zzemy.youke.tool

import top.zzemy.youke.data.api.exam.ExamArrangementChange

/**
 * JVM 端考试变更通知空实现（界面内提示条负责展示变更）。
 */
actual object PlatformExamChangeNotifier {
    actual fun notifyExamChanges(changes: List<ExamArrangementChange>) = Unit
}
