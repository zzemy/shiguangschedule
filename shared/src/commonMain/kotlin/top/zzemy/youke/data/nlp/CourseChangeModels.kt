package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.ScheduleEvent

/**
 * 课程与考试变更操作类型。
 */
enum class CourseChangeAction {
    RESCHEDULE,
    CANCEL,
    ADD,
    CHANGE_LOCATION,
    ADD_COURSE,
    DELETE_COURSE,
    EXAM_CHANGE
}

/**
 * AI 或确定性解析出的结构化课程/考试变更提案。
 */
data class AiParsedCourseChange(
    val action: CourseChangeAction,
    val courseName: String,
    val fromWeek: Int? = null,
    val fromDay: Int? = null,
    val fromStartSection: Int? = null,
    val fromEndSection: Int? = null,
    val toWeek: Int? = null,
    val toDay: Int? = null,
    val toStartSection: Int? = null,
    val toEndSection: Int? = null,
    val location: String? = null,
    val teacher: String? = null,
    val reason: String? = null,
    val weeks: List<Int>? = null,
    val weeksText: String? = null,
    val customStartTime: String? = null,
    val customEndTime: String? = null,
    val examCancel: Boolean = false,
    val fromDate: String? = null,
    val fromStartTime: String? = null,
    val fromEndTime: String? = null,
    val fromLocation: String? = null,
    val toDate: String? = null,
    val toStartTime: String? = null,
    val toEndTime: String? = null,
    val newTitle: String? = null
)

/**
 * 课程/考试变更预览项（用于 UI 展示、勾选状态与匹配结果反馈）。
 */
data class CourseChangePreviewItem(
    val id: String,
    val change: AiParsedCourseChange,
    val canApply: Boolean,
    val matchedCourseId: String? = null,
    val originalSummary: String? = null,
    val targetSummary: String? = null,
    val mismatchReason: String? = null,
    val warningMessage: String? = null
)

/**
 * 可在 Room 事务中执行的原子课表数据库操作计划。
 */
sealed interface CourseChangeDbOperation {
    data class DeleteCourse(val courseId: String) : CourseChangeDbOperation
    data class UpdateCourse(val course: Course) : CourseChangeDbOperation
    data class UpdateCourseWeeks(val courseId: String, val weekNumbers: List<Int>) : CourseChangeDbOperation
    data class InsertCourse(val course: Course, val weekNumbers: List<Int>) : CourseChangeDbOperation
}

/**
 * 可执行的本地考试持久化操作计划。
 */
sealed interface ExamChangeDbOperation {
    data class UpdateExam(val event: ScheduleEvent) : ExamChangeDbOperation
    data class DeleteExam(val event: ScheduleEvent) : ExamChangeDbOperation
}

/**
 * 课程与考试变更应用计划结果。
 */
data class CourseChangePlan(
    val operations: List<CourseChangeDbOperation>,
    val appliedCount: Int,
    val skippedItems: List<CourseChangePreviewItem>,
    val examOperations: List<ExamChangeDbOperation> = emptyList(),
    val appliedChangeIndices: Set<Int> = emptySet()
)
