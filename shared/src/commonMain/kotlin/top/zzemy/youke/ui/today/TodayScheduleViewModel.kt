package top.zzemy.youke.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import top.zzemy.youke.data.api.ai.AiScheduleRecognizer
import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseTableConfig
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.ScheduleGridStyle
import top.zzemy.youke.data.nlp.AiEventEditDraft
import top.zzemy.youke.data.nlp.AiParsedCourseChange
import top.zzemy.youke.data.nlp.AiPreviewEditor
import top.zzemy.youke.data.nlp.AiScheduleApplier
import top.zzemy.youke.data.nlp.AiScheduleCandidate
import top.zzemy.youke.data.nlp.AiScheduleEventConverter
import top.zzemy.youke.data.nlp.CourseChangePlanner
import top.zzemy.youke.data.nlp.CourseChangePreviewItem
import top.zzemy.youke.data.repository.AiConfigRepository
import top.zzemy.youke.data.repository.AppSettingsRepository
import top.zzemy.youke.data.repository.CourseTableRepository
import top.zzemy.youke.data.repository.ScheduleEventRepository
import top.zzemy.youke.data.repository.StyleSettingsRepository
import top.zzemy.youke.data.repository.TimeScheduleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import org.koin.core.annotation.KoinViewModel
import kotlin.time.Clock
import kotlin.uuid.Uuid

@KoinViewModel
class TodayScheduleViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository,
    private val styleSettingsRepository: StyleSettingsRepository,
    private val timeScheduleRepository: TimeScheduleRepository,
    private val scheduleEventRepository: ScheduleEventRepository,
    private val aiConfigRepository: AiConfigRepository,
    private val aiScheduleRecognizer: AiScheduleRecognizer,
    private val aiScheduleApplier: AiScheduleApplier
) : ViewModel() {

    companion object {
        private const val DEFAULT_SEMESTER_TOTAL_WEEKS = 20
        private const val MAX_TIME_SORT_KEY = "99:99"
    }

    val gridStyle: StateFlow<ScheduleGridStyle> = styleSettingsRepository.styleFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScheduleGridStyle())

    val aiAvailability: StateFlow<AiAvailabilityState> = aiConfigRepository.snapshotFlow
        .map { snapshot ->
            AiAvailabilityState(
                isEnabled = snapshot.config.enabled,
                isConfigured = snapshot.config.isConfigured && !snapshot.decryptionError,
                isReady = snapshot.config.isReady && !snapshot.decryptionError,
                decryptionError = snapshot.decryptionError,
                privacyAcknowledged = snapshot.privacyAcknowledged,
                modelName = snapshot.config.model
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiAvailabilityState())

    private val _aiRecognitionState = MutableStateFlow<AiRecognitionState>(AiRecognitionState.Idle)
    val aiRecognitionState: StateFlow<AiRecognitionState> = _aiRecognitionState.asStateFlow()

    private val _addDraft = MutableStateFlow<DraftState?>(null)
    val addDraft: StateFlow<DraftState?> = _addDraft.asStateFlow()

    private var aiRecognitionJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TodayUiState> = appSettingsRepository.getAppSettings()
        .flatMapLatest { settings ->
            val tableId = settings.currentCourseTableId
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val dayOfWeek = today.dayOfWeek.isoDayNumber

            combine(
                appSettingsRepository.calculateCurrentWeekFromDb(),
                appSettingsRepository.getCourseTableConfigFlow(tableId),
                timeScheduleRepository.observeEffectiveTimeSlots(tableId, today)
            ) { weekIndex: Int?, config: CourseTableConfig?, timeSlots: List<TimeSlot> ->

                val startDate = config?.semesterStartDate?.let {
                    try { LocalDate.parse(it) } catch (e: Exception) { null }
                }

                val totalWeeks = config?.semesterTotalWeeks ?: DEFAULT_SEMESTER_TOTAL_WEEKS
                val firstDayOfWeek = config?.firstDayOfWeek ?: DayOfWeek.MONDAY.isoDayNumber

                // 判定今天是否处于生效的假期中
                val isSkippedDay = settings.holidays.any { holiday ->
                    holiday.isHoliday && holiday.dates.contains(today)
                }

                val status = when {
                    config?.semesterStartDate == null -> TodayStatus.NoSemesterConfig
                    startDate != null && today < startDate -> TodayStatus.Vacation
                    weekIndex == null -> TodayStatus.SemesterEnded
                    else -> TodayStatus.Normal
                }

                // 记录状态与精准计算所需的物理配置
                DataSnapshot(
                    status = status,
                    weekIndex = weekIndex,
                    timeSlots = timeSlots,
                    startDate = startDate,
                    totalWeeks = totalWeeks,
                    firstDayOfWeek = firstDayOfWeek,
                    isSkippedDay = isSkippedDay
                )
            }.flatMapLatest { snapshot ->
                val coursesFlow = if (snapshot.status == TodayStatus.Normal && snapshot.weekIndex != null && !snapshot.isSkippedDay) {
                    courseTableRepository.getCoursesForDay(tableId, snapshot.weekIndex, dayOfWeek)
                } else {
                    flowOf(emptyList())
                }
                val eventsFlow = scheduleEventRepository.getEventsForDateFlow(tableId, today.toString())
                val upcomingExamsFlow = scheduleEventRepository.getUpcomingExamsFlow(tableId, today.toString())
                val upcomingMakeupsFlow = scheduleEventRepository.getUpcomingMakeupsFlow(tableId, today.toString())
                val upcomingTodosFlow = scheduleEventRepository.getUpcomingTodosFlow(tableId, today.toString())

                combine(
                    coursesFlow,
                    eventsFlow,
                    upcomingExamsFlow,
                    upcomingMakeupsFlow,
                    upcomingTodosFlow
                ) { courses, events, exams, makeups, todos ->
                    createSuccessState(courses, snapshot, today, events, exams, makeups, todos)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState.Loading)

    /**
     * 添加日程事件（每日日程、考试、补课）
     */
    fun addEvent(
        title: String,
        type: String,
        date: String,
        startTime: String? = null,
        endTime: String? = null,
        location: String? = null,
        detail: String? = null,
        teacher: String? = null
    ) {
        viewModelScope.launch {
            val settings = appSettingsRepository.getAppSettings().first()
            val event = ScheduleEvent(
                id = Uuid.random().toString(),
                courseTableId = settings.currentCourseTableId,
                title = title.trim(),
                type = type,
                date = date.trim(),
                startTime = startTime?.trim()?.takeIf { it.isNotBlank() },
                endTime = endTime?.trim()?.takeIf { it.isNotBlank() },
                location = location?.trim()?.takeIf { it.isNotBlank() },
                detail = detail?.trim()?.takeIf { it.isNotBlank() },
                teacher = teacher?.trim()?.takeIf { it.isNotBlank() }
            )
            scheduleEventRepository.insertEvent(event)
        }
    }

    /**
     * 更新一个已有的日程事件。
     */
    fun updateEvent(event: ScheduleEvent) {
        viewModelScope.launch {
            scheduleEventRepository.updateEvent(event)
        }
    }

    /**
     * 批量添加日程事件，自动补全当前课表 ID。
     */
    fun batchAddEvents(events: List<ScheduleEvent>) {
        if (events.isEmpty()) return
        viewModelScope.launch {
            val settings = appSettingsRepository.getAppSettings().first()
            val preparedEvents = events.map { event ->
                event.copy(
                    id = event.id.ifBlank { Uuid.random().toString() },
                    courseTableId = settings.currentCourseTableId
                )
            }
            scheduleEventRepository.insertEvents(preparedEvents)
        }
    }

    /**
     * 更新添加日程抽屉草稿，保证跨页面前往 AI 设置后不丢失编辑进度。
     */
    fun updateAddDraft(draft: DraftState?) {
        _addDraft.value = draft
    }

    /**
     * 清空添加日程抽屉草稿。
     */
    fun clearAddDraft() {
        _addDraft.value = null
    }

    /**
     * 记录用户已确认 AI 隐私与数据边界说明。
     */
    fun acknowledgeAiPrivacy() {
        viewModelScope.launch {
            aiConfigRepository.acknowledgePrivacy()
        }
    }

    /**
     * 调用 AI 识别自然语言输入，按当前学期基准展开多周并生成可勾选候选项。
     */
    fun recognizeWithAi(inputText: String) {
        if (_aiRecognitionState.value is AiRecognitionState.Loading) return
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) {
            _aiRecognitionState.value = AiRecognitionState.Error("请输入需要识别的日程描述")
            return
        }

        val currentSnapshot = uiState.value as? TodayUiState.Success
        val today = currentSnapshot?.today
            ?: Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val semesterStartDate = currentSnapshot?.startDate
        val currentWeek = currentSnapshot?.weekIndex?.takeIf { it > 0 }

        aiRecognitionJob?.cancel()
        aiRecognitionJob = viewModelScope.launch {
            _aiRecognitionState.value = AiRecognitionState.Loading
            try {
                val tableId = appSettingsRepository.getAppSettings().first().currentCourseTableId
                val coursesWithWeeks = if (tableId.isNotBlank()) {
                    courseTableRepository.getCoursesWithWeeksByTableId(tableId).first()
                } else {
                    emptyList()
                }
                val allExams = if (tableId.isNotBlank()) {
                    scheduleEventRepository.getAllExams(tableId)
                } else {
                    emptyList()
                }
                val recognized = aiScheduleRecognizer.recognizeSchedule(
                    inputText = trimmed,
                    semesterStartDate = semesterStartDate,
                    currentWeek = currentWeek,
                    today = today,
                    coursesWithWeeks = coursesWithWeeks,
                    upcomingExams = allExams
                )
                val candidates = AiScheduleEventConverter.expandEvents(
                    parsedEvents = recognized.events,
                    semesterStartDate = semesterStartDate,
                    currentWeek = currentWeek,
                    today = today
                )
                val courseChanges = CourseChangePlanner.previewChanges(
                    coursesWithWeeks = coursesWithWeeks,
                    changes = recognized.courseChanges,
                    courseTableId = tableId,
                    existingExams = allExams,
                    today = today,
                    currentWeek = currentWeek,
                    semesterStartDate = semesterStartDate
                )
                if (candidates.isEmpty() && courseChanges.isEmpty()) {
                    _aiRecognitionState.value = AiRecognitionState.Error("未从输入中识别出有效日程或课程变更")
                } else {
                    _aiRecognitionState.value = AiRecognitionState.Success(
                        candidates = candidates,
                        selectedIds = candidates.map { it.id }.toSet(),
                        courseChanges = courseChanges,
                        selectedCourseChangeIds = courseChanges.filter { it.canApply }.map { it.id }.toSet()
                    )
                }
            } catch (e: CancellationException) {
                if (_aiRecognitionState.value is AiRecognitionState.Loading) {
                    _aiRecognitionState.value = AiRecognitionState.Idle
                }
                throw e
            } catch (e: Throwable) {
                _aiRecognitionState.value = AiRecognitionState.Error(
                    aiScheduleRecognizer.toUserMessage(e)
                )
            }
        }
    }

    /**
     * 取消进行中的 AI 识别请求并恢复空闲状态。
     */
    fun cancelAiRecognition() {
        aiRecognitionJob?.cancel()
        aiRecognitionJob = null
        if (_aiRecognitionState.value is AiRecognitionState.Loading) {
            _aiRecognitionState.value = AiRecognitionState.Idle
        }
    }

    /**
     * 清除 AI 识别结果或错误状态。
     */
    fun clearAiRecognition() {
        aiRecognitionJob?.cancel()
        aiRecognitionJob = null
        _aiRecognitionState.value = AiRecognitionState.Idle
    }

    /**
     * 切换单条 AI 识别候选项的勾选状态（不可应用项禁止勾选）。
     */
    fun toggleAiCandidateSelected(candidateId: String) {
        _aiRecognitionState.update { state ->
            if (state !is AiRecognitionState.Success) return@update state
            val target = state.candidates.firstOrNull { it.id == candidateId } ?: return@update state
            if (!target.canApply) return@update state
            val nextSelected = if (candidateId in state.selectedIds) {
                state.selectedIds - candidateId
            } else {
                state.selectedIds + candidateId
            }
            state.copy(selectedIds = nextSelected)
        }
    }

    /**
     * 全选或取消全选所有可应用的 AI 识别候选项。
     */
    fun toggleSelectAllAiCandidates() {
        _aiRecognitionState.update { state ->
            if (state !is AiRecognitionState.Success) return@update state
            val applicableIds = state.candidates.filter { it.canApply }.map { it.id }.toSet()
            val allSelected = applicableIds.isNotEmpty() && state.selectedIds.containsAll(applicableIds)
            state.copy(selectedIds = if (allSelected) emptySet() else applicableIds)
        }
    }

    /**
     * 编辑单条 AI 日程候选项并重新校验（重复/有效性），保留有效条目的原勾选状态。
     */
    fun updateAiCandidate(
        candidateId: String,
        draft: AiEventEditDraft,
        onFeedback: (String) -> Unit = {}
    ) {
        val current = _aiRecognitionState.value as? AiRecognitionState.Success ?: return
        val target = current.candidates.firstOrNull { it.id == candidateId } ?: return
        val currentSnapshot = uiState.value as? TodayUiState.Success
        val today = currentSnapshot?.today
            ?: Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val semesterStartDate = currentSnapshot?.startDate
        val currentWeek = currentSnapshot?.weekIndex?.takeIf { it > 0 }

        val edited = AiPreviewEditor.applyEditToCandidate(
            original = target,
            draft = draft,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek,
            today = today
        ) ?: return

        viewModelScope.launch {
            val tableId = appSettingsRepository.getAppSettings().first().currentCourseTableId
            val replaced = current.candidates.map { if (it.id == candidateId) edited else it }
            val existingEvents = if (tableId.isNotBlank()) {
                replaced.map { it.date.toString() }.distinct().flatMap { dateStr ->
                    scheduleEventRepository.getEventsForDateFlow(tableId, dateStr).first()
                }
            } else {
                emptyList()
            }

            var feedbackMsg: String? = null
            _aiRecognitionState.update { state ->
                if (state !is AiRecognitionState.Success) return@update state
                val latestReplaced = state.candidates.map { if (it.id == candidateId) edited else it }
                val revalidated = AiPreviewEditor.revalidateEventCandidates(
                    candidates = latestReplaced,
                    selectedIds = state.selectedIds,
                    existingEvents = existingEvents,
                    editedId = candidateId
                )
                if (revalidated.becameUnapplicable) {
                    val reason = revalidated.editedCandidate?.invalidReason ?: "请检查日程字段"
                    feedbackMsg = "已更新，但该日程暂不可应用：$reason"
                }
                state.copy(
                    candidates = revalidated.candidates,
                    selectedIds = revalidated.selectedIds
                )
            }
            feedbackMsg?.let(onFeedback)
        }
    }

    /**
     * 将 AI 候选项列表转换为未绑定课表的 [ScheduleEvent] 列表。
     */
    fun createEventsFromCandidates(candidates: List<AiScheduleCandidate>): List<ScheduleEvent> {
        return AiScheduleEventConverter.toScheduleEvents(candidates)
    }

    /**
     * 批量保存当前已勾选的 AI 识别日程候选项；不影响未应用的课程变更。
     */
    fun applySelectedAiCandidates(onApplied: (appliedCount: Int, hasRemainingCourseChanges: Boolean) -> Unit = { _, _ -> }) {
        val current = _aiRecognitionState.value as? AiRecognitionState.Success ?: return
        val selectedCandidates = current.candidates.filter { it.canApply && it.id in current.selectedIds }
        if (selectedCandidates.isEmpty()) return

        viewModelScope.launch {
            val appliedCount = aiScheduleApplier.applyEvents(selectedCandidates)
            val hasRemainingChanges = current.courseChanges.isNotEmpty()
            if (hasRemainingChanges) {
                _aiRecognitionState.value = current.copy(
                    candidates = emptyList(),
                    selectedIds = emptySet()
                )
            } else {
                _aiRecognitionState.value = AiRecognitionState.Idle
                _addDraft.value = null
            }
            onApplied(appliedCount, hasRemainingChanges)
        }
    }

    /**
     * 编辑单条课程变更提案并重新运行 [CourseChangePlanner] 匹配/冲突预览，同步更新可应用与勾选状态。
     */
    fun updateCourseChange(
        previewId: String,
        editedChange: AiParsedCourseChange,
        onFeedback: (String) -> Unit = {}
    ) {
        val current = _aiRecognitionState.value as? AiRecognitionState.Success ?: return
        if (current.courseChanges.none { it.id == previewId }) return

        val currentSnapshot = uiState.value as? TodayUiState.Success
        val today = currentSnapshot?.today
            ?: Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val semesterStartDate = currentSnapshot?.startDate
        val currentWeek = currentSnapshot?.weekIndex?.takeIf { it > 0 }

        viewModelScope.launch {
            val tableId = appSettingsRepository.getAppSettings().first().currentCourseTableId
            val coursesWithWeeks = if (tableId.isNotBlank()) {
                courseTableRepository.getCoursesWithWeeksByTableId(tableId).first()
            } else {
                emptyList()
            }
            val allExams = if (tableId.isNotBlank()) {
                scheduleEventRepository.getAllExams(tableId)
            } else {
                emptyList()
            }

            var feedbackMsg: String? = null
            _aiRecognitionState.update { state ->
                if (state !is AiRecognitionState.Success) return@update state
                val updated = AiPreviewEditor.repreviewCourseChanges(
                    existingPreviews = state.courseChanges,
                    selectedIds = state.selectedCourseChangeIds,
                    previewId = previewId,
                    editedChange = editedChange,
                    coursesWithWeeks = coursesWithWeeks,
                    courseTableId = tableId,
                    existingExams = allExams,
                    today = today,
                    currentWeek = currentWeek,
                    semesterStartDate = semesterStartDate
                )
                if (updated.becameUnapplicable) {
                    val reason = updated.editedItem?.mismatchReason ?: "未匹配到本地课程"
                    feedbackMsg = "已更新，但变更暂不可应用：$reason"
                }
                state.copy(
                    courseChanges = updated.courseChanges,
                    selectedCourseChangeIds = updated.selectedIds
                )
            }
            feedbackMsg?.let(onFeedback)
        }
    }

    /**
     * 切换单条课程变更提案的勾选状态（未匹配本地课程的提案不可勾选）。
     */
    fun toggleCourseChangeSelected(previewId: String) {
        _aiRecognitionState.update { state ->
            if (state !is AiRecognitionState.Success) return@update state
            val target = state.courseChanges.firstOrNull { it.id == previewId } ?: return@update state
            if (!target.canApply) return@update state
            val nextSelected = if (previewId in state.selectedCourseChangeIds) {
                state.selectedCourseChangeIds - previewId
            } else {
                state.selectedCourseChangeIds + previewId
            }
            state.copy(selectedCourseChangeIds = nextSelected)
        }
    }

    /**
     * 全选或取消全选所有可应用的课程变更提案。
     */
    fun toggleSelectAllCourseChanges() {
        _aiRecognitionState.update { state ->
            if (state !is AiRecognitionState.Success) return@update state
            val applicableIds = state.courseChanges.filter { it.canApply }.map { it.id }.toSet()
            val allSelected = applicableIds.isNotEmpty() && state.selectedCourseChangeIds.containsAll(applicableIds)
            state.copy(selectedCourseChangeIds = if (allSelected) emptySet() else applicableIds)
        }
    }

    /**
     * 仅关闭课程变更预览区；若同时没有日程候选项，则恢复空闲状态。
     */
    fun dismissCourseChanges() {
        _aiRecognitionState.update { state ->
            if (state !is AiRecognitionState.Success) return@update state
            if (state.candidates.isEmpty()) {
                AiRecognitionState.Idle
            } else {
                state.copy(courseChanges = emptyList(), selectedCourseChangeIds = emptySet())
            }
        }
    }

    /**
     * 仅关闭日程候选项预览区；若同时没有课程变更，则恢复空闲状态。
     */
    fun dismissEventCandidates() {
        _aiRecognitionState.update { state ->
            if (state !is AiRecognitionState.Success) return@update state
            if (state.courseChanges.isEmpty()) {
                AiRecognitionState.Idle
            } else {
                state.copy(candidates = emptyList(), selectedIds = emptySet())
            }
        }
    }

    /**
     * 在事务中将用户确认勾选的课程变更应用到本地课表，不影响未勾选或普通日程候选项。
     */
    fun applySelectedCourseChanges(
        onApplied: (appliedCount: Int, hasRemainingCandidates: Boolean) -> Unit = { _, _ -> }
    ) {
        val current = _aiRecognitionState.value as? AiRecognitionState.Success ?: return
        val selectedItems = current.courseChanges.filter { it.canApply && it.id in current.selectedCourseChangeIds }
        if (selectedItems.isEmpty()) return

        val currentSnapshot = uiState.value as? TodayUiState.Success
        val today = currentSnapshot?.today
            ?: Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val semesterStartDate = currentSnapshot?.startDate
        val currentWeek = currentSnapshot?.weekIndex?.takeIf { it > 0 }

        viewModelScope.launch {
            val result = aiScheduleApplier.applyCourseChanges(
                selectedChanges = selectedItems.map { it.change },
                allPreviewChanges = current.courseChanges.map { it.change },
                today = today,
                currentWeek = currentWeek,
                semesterStartDate = semesterStartDate
            )
            val refreshed = result.refreshedCourseChanges
            if (refreshed != null) {
                _aiRecognitionState.value = current.copy(
                    courseChanges = refreshed,
                    selectedCourseChangeIds = refreshed.filter { it.canApply }.map { it.id }.toSet()
                )
                onApplied(0, current.candidates.isNotEmpty())
                return@launch
            }

            val hasRemainingCandidates = current.candidates.isNotEmpty()
            if (hasRemainingCandidates) {
                _aiRecognitionState.value = current.copy(
                    courseChanges = emptyList(),
                    selectedCourseChangeIds = emptySet()
                )
            } else {
                _aiRecognitionState.value = AiRecognitionState.Idle
                _addDraft.value = null
            }
            onApplied(result.appliedChangesCount, hasRemainingCandidates)
        }
    }

    /**
     * 切换每日待办的完成状态
     */
    fun toggleEventCompleted(event: ScheduleEvent) {
        viewModelScope.launch {
            scheduleEventRepository.updateEvent(event.copy(isCompleted = !event.isCompleted))
        }
    }

    /**
     * 删除指定事件
     */
    fun deleteEvent(event: ScheduleEvent) {
        viewModelScope.launch {
            scheduleEventRepository.deleteEvent(event)
        }
    }

    /**
     * 内部辅助快照类
     */
    private data class DataSnapshot(
        val status: TodayStatus,
        val weekIndex: Int?,
        val timeSlots: List<TimeSlot>,
        val startDate: LocalDate?,
        val totalWeeks: Int,
        val firstDayOfWeek: Int,
        val isSkippedDay: Boolean
    )

    private fun createSuccessState(
        courses: List<CourseWithWeeks>,
        snapshot: DataSnapshot,
        today: LocalDate,
        events: List<ScheduleEvent> = emptyList(),
        upcomingExams: List<ScheduleEvent> = emptyList(),
        upcomingMakeups: List<ScheduleEvent> = emptyList(),
        upcomingTodos: List<ScheduleEvent> = emptyList()
    ): TodayUiState.Success {
        val slotMap = snapshot.timeSlots.associateBy { it.number }

        val displayModels = courses.map { item ->
            val startSlot = slotMap[item.course.startSection]
            val endSlot = slotMap[item.course.endSection]
            CourseDisplayModel(
                course = item.course,
                startTime = item.course.customStartTime ?: startSlot?.startTime,
                endTime = item.course.customEndTime ?: endSlot?.endTime
            )
        }.sortedWith(
            compareBy<CourseDisplayModel> { it.startTime ?: MAX_TIME_SORT_KEY }
                .thenBy { it.endTime ?: MAX_TIME_SORT_KEY }
        )

        return TodayUiState.Success(
            courses = displayModels,
            weekIndex = snapshot.weekIndex ?: 0,
            today = today,
            status = snapshot.status,
            startDate = snapshot.startDate,
            totalWeeks = snapshot.totalWeeks,
            firstDayOfWeek = snapshot.firstDayOfWeek,
            events = events,
            upcomingExams = upcomingExams,
            upcomingMakeups = upcomingMakeups,
            upcomingTodos = upcomingTodos
        )
    }
}

data class CourseDisplayModel(
    val course: Course,
    val startTime: String?,
    val endTime: String?
)

enum class TodayStatus { Normal, NoSemesterConfig, SemesterEnded, Vacation }

sealed class TodayUiState {
    data object Loading : TodayUiState()
    data class Success(
        val courses: List<CourseDisplayModel>,
        val weekIndex: Int,
        val today: LocalDate,
        val status: TodayStatus,
        val startDate: LocalDate?,
        val totalWeeks: Int,
        val firstDayOfWeek: Int,
        val events: List<ScheduleEvent> = emptyList(),
        val upcomingExams: List<ScheduleEvent> = emptyList(),
        val upcomingMakeups: List<ScheduleEvent> = emptyList(),
        val upcomingTodos: List<ScheduleEvent> = emptyList()
    ) : TodayUiState()
}

data class AiAvailabilityState(
    val isEnabled: Boolean = false,
    val isConfigured: Boolean = false,
    val isReady: Boolean = false,
    val decryptionError: Boolean = false,
    val privacyAcknowledged: Boolean = false,
    val modelName: String = ""
)

sealed interface AiRecognitionState {
    data object Idle : AiRecognitionState
    data object Loading : AiRecognitionState
    data class Success(
        val candidates: List<AiScheduleCandidate> = emptyList(),
        val selectedIds: Set<String> = emptySet(),
        val courseChanges: List<CourseChangePreviewItem> = emptyList(),
        val selectedCourseChangeIds: Set<String> = emptySet()
    ) : AiRecognitionState

    data class Error(val message: String) : AiRecognitionState
}