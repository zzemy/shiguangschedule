package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.repository.AppSettingsRepository
import top.zzemy.youke.data.repository.CourseTableRepository
import top.zzemy.youke.data.repository.ScheduleEventRepository
import kotlinx.coroutines.flow.first
import org.koin.core.annotation.Single

/**
 * 批量应用 AI 日程候选项与课程变更提案的执行结果。
 */
data class AiApplyResult(
    val appliedEventsCount: Int = 0,
    val appliedChangesCount: Int = 0,
    val refreshedCourseChanges: List<CourseChangePreviewItem>? = null,
    val errorMessage: String? = null
) {
    val totalAppliedCount: Int get() = appliedEventsCount + appliedChangesCount
}

/**
 * 纯函数规划出的待落库操作与预览刷新状态。
 */
data class AiApplyPlan(
    val eventsToInsert: List<ScheduleEvent> = emptyList(),
    val courseOperations: List<CourseChangeDbOperation> = emptyList(),
    val appliedChangesCount: Int = 0,
    val refreshedCourseChanges: List<CourseChangePreviewItem>? = null,
    val errorMessage: String? = null
)

/**
 * 可复用的 AI 识别结果与课程变更应用协调器。
 *
 * 供今日页与 AI 助手共享，确保所有修改均在用户勾选确认后原子写入本地数据库并刷新小组件。
 */
@Single
class AiScheduleApplier(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository,
    private val scheduleEventRepository: ScheduleEventRepository
) {

    /**
     * 批量保存已勾选的 AI 日程候选项。
     */
    suspend fun applyEvents(candidates: List<AiScheduleCandidate>): Int {
        if (candidates.isEmpty()) return 0
        val tableId = appSettingsRepository.getAppSettings().first().currentCourseTableId
        val events = AiScheduleEventConverter.toScheduleEvents(
            candidates = candidates,
            courseTableId = tableId
        )
        scheduleEventRepository.insertEvents(events)
        return events.size
    }

    /**
     * 在事务中应用已勾选的课程变更提案；若提案已失效则重新生成最新预览。
     */
    suspend fun applyCourseChanges(
        selectedChanges: List<AiParsedCourseChange>,
        allPreviewChanges: List<AiParsedCourseChange>
    ): AiApplyResult {
        return applySelections(
            selectedCandidates = emptyList(),
            selectedCourseChanges = selectedChanges,
            allCourseChanges = allPreviewChanges
        )
    }

    /**
     * 同时应用勾选的日程候选项与课程变更提案。
     */
    suspend fun applySelections(
        selectedCandidates: List<AiScheduleCandidate>,
        selectedCourseChanges: List<AiParsedCourseChange>,
        allCourseChanges: List<AiParsedCourseChange>
    ): AiApplyResult {
        if (selectedCandidates.isEmpty() && selectedCourseChanges.isEmpty()) {
            return AiApplyResult()
        }
        val tableId = appSettingsRepository.getAppSettings().first().currentCourseTableId
        val latestCourses = if (selectedCourseChanges.isNotEmpty() && tableId.isNotBlank()) {
            courseTableRepository.getCoursesWithWeeksByTableId(tableId).first()
        } else {
            emptyList()
        }

        val plan = planApply(
            tableId = tableId,
            selectedCandidates = selectedCandidates,
            selectedCourseChanges = selectedCourseChanges,
            allCourseChanges = allCourseChanges,
            latestCourses = latestCourses
        )

        if (plan.courseOperations.isNotEmpty()) {
            courseTableRepository.applyCourseChangeOperations(plan.courseOperations)
        }
        if (plan.eventsToInsert.isNotEmpty()) {
            scheduleEventRepository.insertEvents(plan.eventsToInsert)
        }

        return AiApplyResult(
            appliedEventsCount = plan.eventsToInsert.size,
            appliedChangesCount = plan.appliedChangesCount,
            refreshedCourseChanges = plan.refreshedCourseChanges,
            errorMessage = plan.errorMessage
        )
    }

    companion object {
        /**
         * 纯规划逻辑：校验并生成本次勾选需要写入的日程事件与课表原子操作，便于无数据库依赖单测。
         */
        fun planApply(
            tableId: String,
            selectedCandidates: List<AiScheduleCandidate>,
            selectedCourseChanges: List<AiParsedCourseChange>,
            allCourseChanges: List<AiParsedCourseChange>,
            latestCourses: List<CourseWithWeeks>
        ): AiApplyPlan {
            if (selectedCandidates.isEmpty() && selectedCourseChanges.isEmpty()) {
                return AiApplyPlan()
            }

            var courseOperations: List<CourseChangeDbOperation> = emptyList()
            var appliedChangesCount = 0
            var refreshedPreviews: List<CourseChangePreviewItem>? = null
            var errorMessage: String? = null

            if (selectedCourseChanges.isNotEmpty()) {
                val plan = CourseChangePlanner.planCourseChanges(
                    coursesWithWeeks = latestCourses,
                    changes = selectedCourseChanges,
                    courseTableId = tableId
                )
                if (plan.operations.isEmpty()) {
                    refreshedPreviews = CourseChangePlanner.previewChanges(
                        coursesWithWeeks = latestCourses,
                        changes = allCourseChanges,
                        courseTableId = tableId
                    )
                    errorMessage = "所选课程变更与当前课表冲突或已失效，请确认课表后重试"
                } else {
                    courseOperations = plan.operations
                    appliedChangesCount = plan.appliedCount
                }
            }

            val eventsToInsert = if (selectedCandidates.isNotEmpty()) {
                AiScheduleEventConverter.toScheduleEvents(
                    candidates = selectedCandidates,
                    courseTableId = tableId
                )
            } else {
                emptyList()
            }

            return AiApplyPlan(
                eventsToInsert = eventsToInsert,
                courseOperations = courseOperations,
                appliedChangesCount = appliedChangesCount,
                refreshedCourseChanges = refreshedPreviews,
                errorMessage = errorMessage
            )
        }
    }
}
