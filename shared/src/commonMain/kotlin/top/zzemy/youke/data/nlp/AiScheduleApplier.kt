package top.zzemy.youke.data.nlp

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import org.koin.core.annotation.Single
import top.zzemy.youke.data.api.ai.OpenAiCompatibleClient
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.repository.AppSettingsRepository
import top.zzemy.youke.data.repository.CourseTableRepository
import top.zzemy.youke.data.repository.ScheduleEventRepository

/**
 * 批量应用 AI 日程候选项与课程/考试变更提案的执行结果。
 */
data class AiApplyResult(
    val appliedEventsCount: Int = 0,
    val appliedChangesCount: Int = 0,
    val refreshedCourseChanges: List<CourseChangePreviewItem>? = null,
    val errorMessage: String? = null,
    val appliedCourseChangeIndices: Set<Int> = emptySet(),
    val appliedCandidateIds: Set<String> = emptySet(),
    val skippedCandidateReasons: Map<String, String> = emptyMap(),
    val skippedChangesCount: Int = 0,
    val isPreviewStale: Boolean = false
) {
    val totalAppliedCount: Int get() = appliedEventsCount + appliedChangesCount
}

/**
 * 纯函数规划出的待落库操作与预览刷新状态。
 */
data class AiApplyPlan(
    val eventsToInsert: List<ScheduleEvent> = emptyList(),
    val courseOperations: List<CourseChangeDbOperation> = emptyList(),
    val examOperations: List<ExamChangeDbOperation> = emptyList(),
    val appliedChangesCount: Int = 0,
    val refreshedCourseChanges: List<CourseChangePreviewItem>? = null,
    val errorMessage: String? = null,
    val appliedCourseChangeIndices: Set<Int> = emptySet(),
    val skippedCourseChangeItems: List<CourseChangePreviewItem> = emptyList(),
    val appliedCandidateIds: Set<String> = emptySet(),
    val skippedCandidateReasons: Map<String, String> = emptyMap(),
    val isPreviewStale: Boolean = false
)

/**
 * 可复用的 AI 识别结果与课程/考试变更应用协调器。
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
     * 在事务中应用已勾选的课程/考试变更提案；若提案已失效则重新生成最新预览。
     */
    suspend fun applyCourseChanges(
        selectedChanges: List<AiParsedCourseChange>,
        allPreviewChanges: List<AiParsedCourseChange>,
        today: LocalDate? = null,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null
    ): AiApplyResult {
        return applySelections(
            selectedCandidates = emptyList(),
            selectedCourseChanges = selectedChanges,
            allCourseChanges = allPreviewChanges,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStartDate
        )
    }

    /**
     * 同时应用勾选的日程候选项与课程/考试变更提案。
     */
    suspend fun applySelections(
        selectedCandidates: List<AiScheduleCandidate>,
        selectedCourseChanges: List<AiParsedCourseChange>,
        allCourseChanges: List<AiParsedCourseChange>,
        today: LocalDate? = null,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null,
        expectedCourseTableId: String? = null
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
        val latestExams = if (selectedCourseChanges.isNotEmpty() && tableId.isNotBlank()) {
            scheduleEventRepository.getAllExams(tableId)
        } else {
            emptyList()
        }
        val existingEvents = if (selectedCandidates.isNotEmpty() && tableId.isNotBlank()) {
            selectedCandidates.map { it.date.toString() }.distinct().flatMap { dateStr ->
                scheduleEventRepository.getEventsForDateFlow(tableId, dateStr).first()
            }
        } else {
            emptyList()
        }

        val plan = planApply(
            tableId = tableId,
            selectedCandidates = selectedCandidates,
            selectedCourseChanges = selectedCourseChanges,
            allCourseChanges = allCourseChanges,
            latestCourses = latestCourses,
            latestExams = latestExams,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStartDate,
            expectedCourseTableId = expectedCourseTableId,
            existingEvents = existingEvents
        )

        val nonExamAppliedIndices = plan.appliedCourseChangeIndices
            .filter { selectedCourseChanges[it].action != CourseChangeAction.EXAM_CHANGE }
            .toSet()
        val examAppliedIndices = plan.appliedCourseChangeIndices
            .filter { selectedCourseChanges[it].action == CourseChangeAction.EXAM_CHANGE }
            .sorted()

        val succeededChangeIndices = mutableSetOf<Int>()
        val succeededCandidateIds = mutableSetOf<String>()
        val runtimeErrors = mutableListOf<String>()

        if (plan.courseOperations.isNotEmpty()) {
            try {
                courseTableRepository.applyCourseChangeOperations(plan.courseOperations)
                succeededChangeIndices.addAll(nonExamAppliedIndices)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val safeMsg = e.message?.let { OpenAiCompatibleClient.sanitizeSecrets(it) }
                    ?.takeIf { it.isNotBlank() } ?: "数据库写入失败"
                runtimeErrors.add("课表变更应用失败（$safeMsg）")
            }
        }

        if (plan.examOperations.isNotEmpty()) {
            var examFailCount = 0
            plan.examOperations.forEachIndexed { opIndex, examOp ->
                try {
                    when (examOp) {
                        is ExamChangeDbOperation.UpdateExam -> scheduleEventRepository.updateEvent(examOp.event)
                        is ExamChangeDbOperation.DeleteExam -> scheduleEventRepository.deleteEvent(examOp.event)
                    }
                    examAppliedIndices.getOrNull(opIndex)?.let { succeededChangeIndices.add(it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    examFailCount++
                }
            }
            if (examFailCount > 0) {
                runtimeErrors.add("${examFailCount} 项考试变更写入失败")
            }
        }

        var appliedEventsCount = 0
        if (plan.eventsToInsert.isNotEmpty()) {
            try {
                scheduleEventRepository.insertEvents(plan.eventsToInsert)
                appliedEventsCount = plan.eventsToInsert.size
                succeededCandidateIds.addAll(plan.appliedCandidateIds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val safeMsg = e.message?.let { OpenAiCompatibleClient.sanitizeSecrets(it) }
                    ?.takeIf { it.isNotBlank() } ?: "数据库写入失败"
                runtimeErrors.add("日程写入失败（$safeMsg）")
            }
        }

        val combinedError = listOfNotNull(
            plan.errorMessage,
            runtimeErrors.takeIf { it.isNotEmpty() }?.joinToString("；")
        ).joinToString("；").ifBlank { null }

        return AiApplyResult(
            appliedEventsCount = appliedEventsCount,
            appliedChangesCount = succeededChangeIndices.size,
            refreshedCourseChanges = plan.refreshedCourseChanges,
            errorMessage = combinedError,
            appliedCourseChangeIndices = succeededChangeIndices,
            appliedCandidateIds = succeededCandidateIds,
            skippedCandidateReasons = plan.skippedCandidateReasons,
            skippedChangesCount = plan.skippedCourseChangeItems.size,
            isPreviewStale = plan.isPreviewStale
        )
    }

    companion object {
        /**
         * 纯规划逻辑：校验并生成本次勾选需要写入的日程事件、课表原子操作与本地考试操作，便于无数据库依赖单测。
         */
        fun planApply(
            tableId: String,
            selectedCandidates: List<AiScheduleCandidate>,
            selectedCourseChanges: List<AiParsedCourseChange>,
            allCourseChanges: List<AiParsedCourseChange>,
            latestCourses: List<CourseWithWeeks>,
            latestExams: List<ScheduleEvent> = emptyList(),
            today: LocalDate? = null,
            currentWeek: Int? = null,
            semesterStartDate: LocalDate? = null,
            expectedCourseTableId: String? = null,
            existingEvents: List<ScheduleEvent> = emptyList()
        ): AiApplyPlan {
            if (selectedCandidates.isEmpty() && selectedCourseChanges.isEmpty()) {
                return AiApplyPlan()
            }

            if (tableId.isBlank()) {
                return AiApplyPlan(
                    errorMessage = "当前未选择有效课表，预览已失效，请先配置课表后重新识别",
                    isPreviewStale = true
                )
            }

            if (!expectedCourseTableId.isNullOrBlank() && expectedCourseTableId != tableId) {
                return AiApplyPlan(
                    errorMessage = "预览已失效（当前课表已切换），请重新识别",
                    isPreviewStale = true
                )
            }

            var courseOperations: List<CourseChangeDbOperation> = emptyList()
            var examOperations: List<ExamChangeDbOperation> = emptyList()
            var appliedChangesCount = 0
            var appliedCourseChangeIndices: Set<Int> = emptySet()
            var skippedCourseChangeItems: List<CourseChangePreviewItem> = emptyList()
            var refreshedPreviews: List<CourseChangePreviewItem>? = null
            val errorParts = mutableListOf<String>()
            var isPreviewStale = false

            if (selectedCourseChanges.isNotEmpty()) {
                val plan = CourseChangePlanner.planCourseChanges(
                    coursesWithWeeks = latestCourses,
                    changes = selectedCourseChanges,
                    courseTableId = tableId,
                    existingExams = latestExams,
                    today = today,
                    currentWeek = currentWeek,
                    semesterStartDate = semesterStartDate
                )
                courseOperations = plan.operations
                examOperations = plan.examOperations
                appliedChangesCount = plan.appliedCount
                appliedCourseChangeIndices = plan.appliedChangeIndices
                skippedCourseChangeItems = plan.skippedItems

                if (plan.skippedItems.isNotEmpty()) {
                    isPreviewStale = true
                    refreshedPreviews = CourseChangePlanner.previewChanges(
                        coursesWithWeeks = latestCourses,
                        changes = allCourseChanges,
                        courseTableId = tableId,
                        existingExams = latestExams,
                        today = today,
                        currentWeek = currentWeek,
                        semesterStartDate = semesterStartDate
                    )
                    val firstReason = plan.skippedItems.first().mismatchReason
                        ?: "本地数据已变更或冲突"
                    if (plan.operations.isEmpty() && plan.examOperations.isEmpty()) {
                        errorParts.add("预览已失效，请重新识别（$firstReason）")
                    } else {
                        errorParts.add("${plan.skippedItems.size} 项变更预览已失效，请重新识别（$firstReason）")
                    }
                }
            }

            val eventsToInsert = mutableListOf<ScheduleEvent>()
            val appliedCandidateIds = mutableSetOf<String>()
            val skippedCandidateReasons = mutableMapOf<String, String>()

            if (selectedCandidates.isNotEmpty()) {
                val revalidated = AiPreviewEditor.revalidateEventCandidates(
                    candidates = selectedCandidates,
                    selectedIds = selectedCandidates.map { it.id }.toSet(),
                    existingEvents = existingEvents
                )
                for (cand in revalidated.candidates) {
                    if (cand.canApply) {
                        eventsToInsert.add(cand.toScheduleEvent(courseTableId = tableId))
                        appliedCandidateIds.add(cand.id)
                    } else {
                        skippedCandidateReasons[cand.id] = cand.invalidReason ?: "日程已存在或字段无效"
                    }
                }
                if (skippedCandidateReasons.isNotEmpty()) {
                    isPreviewStale = true
                    val firstReason = skippedCandidateReasons.values.first()
                    errorParts.add("${skippedCandidateReasons.size} 项日程预览已失效或已存在（$firstReason），请重新识别")
                }
            }

            return AiApplyPlan(
                eventsToInsert = eventsToInsert,
                courseOperations = courseOperations,
                examOperations = examOperations,
                appliedChangesCount = appliedChangesCount,
                refreshedCourseChanges = refreshedPreviews,
                errorMessage = errorParts.takeIf { it.isNotEmpty() }?.joinToString("；"),
                appliedCourseChangeIndices = appliedCourseChangeIndices,
                skippedCourseChangeItems = skippedCourseChangeItems,
                appliedCandidateIds = appliedCandidateIds,
                skippedCandidateReasons = skippedCandidateReasons,
                isPreviewStale = isPreviewStale
            )
        }
    }
}
