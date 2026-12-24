package top.zzemy.youke.ui.ai

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import top.zzemy.youke.data.api.ai.AiChatMessage
import top.zzemy.youke.data.api.ai.AiClientException
import top.zzemy.youke.data.api.ai.AiScheduleRecognizer
import top.zzemy.youke.data.api.exam.JwglxtClassroom
import top.zzemy.youke.data.api.exam.classroomFavoriteKey
import top.zzemy.youke.data.api.exam.isClassroomFavorite
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.nlp.AiAssistantIntent
import top.zzemy.youke.data.nlp.AiEventEditDraft
import top.zzemy.youke.data.nlp.AiParsedCourseChange
import top.zzemy.youke.data.nlp.AiPreviewEditor
import top.zzemy.youke.data.nlp.AiScheduleApplier
import top.zzemy.youke.data.nlp.AiScheduleCandidate
import top.zzemy.youke.data.nlp.AiScheduleEventConverter
import top.zzemy.youke.data.nlp.AiSchedulePromptBuilder
import top.zzemy.youke.data.nlp.CourseChangePlanner
import top.zzemy.youke.data.nlp.CourseChangePreviewItem
import top.zzemy.youke.data.nlp.EmptyClassroomIntentParser
import top.zzemy.youke.data.nlp.ResolvedEmptyClassroomQuery
import top.zzemy.youke.data.nlp.SmartScheduleParser
import top.zzemy.youke.data.repository.AiConfigRepository
import top.zzemy.youke.data.repository.AppSettingsRepository
import top.zzemy.youke.data.repository.CourseTableRepository
import top.zzemy.youke.data.repository.JwglxtClassroomRepository
import top.zzemy.youke.data.repository.ScheduleEventRepository
import top.zzemy.youke.data.repository.TimeScheduleRepository
import top.zzemy.youke.ui.today.AiAvailabilityState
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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import org.koin.core.annotation.KoinViewModel
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

enum class ChatSender {
    USER,
    ASSISTANT
}

sealed interface AssistantClassroomQueryStatus {
    data object Loading : AssistantClassroomQueryStatus
    data class Success(
        val classrooms: List<JwglxtClassroom>,
        val totalCount: Int,
        val borrowableCount: Int
    ) : AssistantClassroomQueryStatus

    data class Error(
        val message: String,
        val needsJwglxtLogin: Boolean
    ) : AssistantClassroomQueryStatus
}

data class AssistantClassroomQueryResult(
    val resolvedQuery: ResolvedEmptyClassroomQuery,
    val status: AssistantClassroomQueryStatus
)

data class AssistantChatMessage(
    val id: String,
    val sender: ChatSender,
    val text: String,
    val timestamp: String = "",
    val imageBitmap: ImageBitmap? = null,
    val isError: Boolean = false,
    val showConfigureAiAction: Boolean = false,
    val retryPrompt: String? = null,
    val classroomQuery: AssistantClassroomQueryResult? = null,
    val courseChanges: List<CourseChangePreviewItem> = emptyList(),
    val selectedCourseChangeIds: Set<String> = emptySet(),
    val appliedCourseChangeIds: Set<String> = emptySet(),
    val events: List<AiScheduleCandidate> = emptyList(),
    val selectedEventIds: Set<String> = emptySet(),
    val appliedEventIds: Set<String> = emptySet(),
    val appliedCount: Int = 0,
    val isApplying: Boolean = false,
    val applyStatusMessage: String? = null,
    val isApplyError: Boolean = false
) {
    val hasUnappliedApplicableItems: Boolean
        get() = courseChanges.any { it.canApply && it.id !in appliedCourseChangeIds } ||
            events.any { it.canApply && it.id !in appliedEventIds }

    val selectedPendingCount: Int
        get() = courseChanges.count {
            it.canApply && it.id in selectedCourseChangeIds && it.id !in appliedCourseChangeIds
        } + events.count {
            it.canApply && it.id in selectedEventIds && it.id !in appliedEventIds
        }

    val allPendingApplicableSelected: Boolean
        get() {
            val pendingChangeIds = courseChanges
                .filter { it.canApply && it.id !in appliedCourseChangeIds }
                .map { it.id }
            val pendingEventIds = events
                .filter { it.canApply && it.id !in appliedEventIds }
                .map { it.id }
            val totalPending = pendingChangeIds.size + pendingEventIds.size
            if (totalPending == 0) return false
            return selectedCourseChangeIds.containsAll(pendingChangeIds) &&
                selectedEventIds.containsAll(pendingEventIds)
        }
}

data class AssistantContextSummary(
    val tableName: String = "",
    val currentWeek: Int? = null,
    val todayCourseCount: Int = 0,
    val todayMakeupCount: Int = 0,
    val todayOtherEventCount: Int = 0,
    val upcomingExamCount: Int = 0
)

internal fun buildAssistantContextSummary(
    tableName: String,
    currentWeek: Int?,
    todayCourses: List<CourseWithWeeks>,
    todayEvents: List<ScheduleEvent>,
    timeSlots: List<TimeSlot> = emptyList(),
    upcomingExamsCount: Int = 0
): AssistantContextSummary {
    val dedupEvents = AiSchedulePromptBuilder.deduplicateTodayEvents(
        todayCourses = todayCourses,
        todayEvents = todayEvents,
        timeSlots = timeSlots
    )
    val makeupCount = dedupEvents.count {
        it.type.equals(SmartScheduleParser.TYPE_MAKEUP, ignoreCase = true)
    }
    val otherEventCount = dedupEvents.count {
        !it.type.equals(SmartScheduleParser.TYPE_MAKEUP, ignoreCase = true)
    }
    return AssistantContextSummary(
        tableName = tableName,
        currentWeek = currentWeek,
        todayCourseCount = todayCourses.size + makeupCount,
        todayMakeupCount = makeupCount,
        todayOtherEventCount = otherEventCount,
        upcomingExamCount = upcomingExamsCount
    )
}

internal fun formatTodaySummaryText(summary: AssistantContextSummary): String {
    val base = if (summary.todayMakeupCount > 0) {
        "今日 ${summary.todayCourseCount} 节课（含 ${summary.todayMakeupCount} 节补课）"
    } else {
        "今日 ${summary.todayCourseCount} 节课"
    }
    return if (summary.todayOtherEventCount > 0) {
        "$base · ${summary.todayOtherEventCount} 项日程/考试"
    } else {
        base
    }
}

data class AiAssistantUiState(
    val messages: List<AssistantChatMessage> = emptyList(),
    val inputText: String = "",
    val pendingImage: AiPickedImage? = null,
    val isSending: Boolean = false,
    val feedbackMessage: String? = null
)

internal fun top.zzemy.youke.data.repository.AiConfigSnapshot.toAvailabilityState(): AiAvailabilityState =
    AiAvailabilityState(
        isEnabled = config.enabled,
        isConfigured = config.isConfigured && !decryptionError,
        isReady = config.isReady && !decryptionError,
        decryptionError = decryptionError,
        privacyAcknowledged = privacyAcknowledged,
        modelName = config.model
    )

@OptIn(ExperimentalUuidApi::class, ExperimentalCoroutinesApi::class)
@KoinViewModel
class AiAssistantViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository,
    private val scheduleEventRepository: ScheduleEventRepository,
    private val timeScheduleRepository: TimeScheduleRepository,
    private val aiConfigRepository: AiConfigRepository,
    private val aiScheduleRecognizer: AiScheduleRecognizer,
    private val aiScheduleApplier: AiScheduleApplier,
    private val jwglxtClassroomRepository: JwglxtClassroomRepository
) : ViewModel() {

    companion object {
        private const val HISTORY_MESSAGE_LIMIT = 8
        private const val EXAM_LOOKAHEAD_DAYS = 30
    }

    val aiAvailability: StateFlow<AiAvailabilityState> = aiConfigRepository.snapshotFlow
        .map { it.toAvailabilityState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiAvailabilityState())

    val contextSummary: StateFlow<AssistantContextSummary> = appSettingsRepository.getAppSettings()
        .flatMapLatest { settings ->
            val tableId = settings.currentCourseTableId
            if (tableId.isBlank()) {
                return@flatMapLatest flowOf(AssistantContextSummary())
            }
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val endDateStr = LocalDate.fromEpochDays(today.toEpochDays() + EXAM_LOOKAHEAD_DAYS).toString()
            val isHoliday = settings.holidays.any { it.isHoliday && it.dates.contains(today) }

            combine(
                courseTableRepository.getAllCourseTables(),
                appSettingsRepository.calculateCurrentWeekFromDb(),
                scheduleEventRepository.getUpcomingExamsFlow(tableId, today.toString()),
                scheduleEventRepository.getEventsForDateFlow(tableId, today.toString()),
                timeScheduleRepository.observeEffectiveTimeSlots(tableId, today)
            ) { tables, week, exams, todayEvents, timeSlots ->
                SummarySnapshot(tables, week, exams, todayEvents, timeSlots)
            }.flatMapLatest { snapshot ->
                val coursesFlow = if (snapshot.week != null && !isHoliday) {
                    courseTableRepository.getCoursesForDay(tableId, snapshot.week, today.dayOfWeek.isoDayNumber)
                } else {
                    flowOf(emptyList())
                }
                coursesFlow.map { todayCourses ->
                    val tableName = snapshot.tables.firstOrNull { it.id == tableId }?.name.orEmpty()
                    val upcomingExamsCount = snapshot.exams.count { it.date <= endDateStr }
                    buildAssistantContextSummary(
                        tableName = tableName,
                        currentWeek = snapshot.week,
                        todayCourses = todayCourses,
                        todayEvents = snapshot.todayEvents,
                        timeSlots = snapshot.timeSlots,
                        upcomingExamsCount = upcomingExamsCount
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AssistantContextSummary())

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    private var sendJob: Job? = null
    private val classroomQueryJobs = mutableMapOf<String, Job>()

    fun onInputTextChanged(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun fillPrompt(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun onImageSelected(image: AiPickedImage) {
        _uiState.update { it.copy(pendingImage = image) }
    }

    fun clearPendingImage() {
        _uiState.update { it.copy(pendingImage = null) }
    }

    fun onImagePickUnsupported() {
        _uiState.update {
            it.copy(feedbackMessage = "当前平台暂不支持从相册选择图片，请在 Android 端使用")
        }
    }

    fun onImagePickError(message: String) {
        _uiState.update {
            it.copy(feedbackMessage = message)
        }
    }

    fun acknowledgeAiPrivacy() {
        viewModelScope.launch {
            aiConfigRepository.acknowledgePrivacy()
        }
    }

    fun consumeFeedbackMessage() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    fun clearConversation() {
        sendJob?.cancel()
        sendJob = null
        classroomQueryJobs.values.forEach { it.cancel() }
        classroomQueryJobs.clear()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                isSending = false
            )
        }
    }

    fun sendMessage(overrideText: String? = null) {
        if (_uiState.value.isSending) return
        val rawText = overrideText ?: _uiState.value.inputText
        val trimmed = rawText.trim()
        val attachedImage = if (overrideText == null) _uiState.value.pendingImage else null
        if (trimmed.isEmpty() && attachedImage == null) return

        val historySnapshot = _uiState.value.messages
            .filter { !it.isError && (it.text.isNotBlank() || it.imageBitmap != null) }
            .takeLast(HISTORY_MESSAGE_LIMIT)
            .map { msg ->
                val msgText = msg.text.ifBlank { "[用户发送了一张图片]" }
                when (msg.sender) {
                    ChatSender.USER -> AiChatMessage.user(msgText)
                    ChatSender.ASSISTANT -> AiChatMessage.assistant(msgText)
                }
            }

        val userMessage = AssistantChatMessage(
            id = Uuid.random().toString(),
            sender = ChatSender.USER,
            text = trimmed,
            timestamp = currentTimeHHmm(),
            imageBitmap = attachedImage?.previewBitmap
        )

        _uiState.update { state ->
            state.copy(
                messages = state.messages + userMessage,
                inputText = if (overrideText == null) "" else state.inputText,
                pendingImage = if (overrideText == null) null else state.pendingImage,
                isSending = true
            )
        }

        sendJob?.cancel()
        sendJob = viewModelScope.launch {
            try {
                val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                val settings = appSettingsRepository.getAppSettingsOnce()
                val tableId = settings.currentCourseTableId
                val config = if (tableId.isNotBlank()) appSettingsRepository.getCourseConfigOnce(tableId) else null
                val semesterStartDate = config?.semesterStartDate?.let {
                    runCatching { LocalDate.parse(it) }.getOrNull()
                }
                val currentWeek = appSettingsRepository.calculateCurrentWeekFromDb().first()
                val tableName = if (tableId.isNotBlank()) {
                    courseTableRepository.getCourseTableById(tableId)?.name
                } else {
                    null
                }
                val allCourses = if (tableId.isNotBlank()) {
                    courseTableRepository.getCoursesWithWeeksByTableId(tableId).first()
                } else {
                    emptyList()
                }
                val isHoliday = settings.holidays.any { it.isHoliday && it.dates.contains(today) }
                val todayCourses = if (tableId.isNotBlank() && currentWeek != null && !isHoliday) {
                    courseTableRepository.getCoursesForDay(tableId, currentWeek, today.dayOfWeek.isoDayNumber).first()
                } else {
                    emptyList()
                }
                val timeSlots = if (tableId.isNotBlank()) {
                    timeScheduleRepository.observeEffectiveTimeSlots(tableId, today).first()
                } else {
                    emptyList()
                }
                val allExams = if (tableId.isNotBlank()) {
                    scheduleEventRepository.getAllExams(tableId)
                } else {
                    emptyList()
                }
                val todayStr = today.toString()
                val todayEvents = if (tableId.isNotBlank()) {
                    scheduleEventRepository.getEventsForDateFlow(tableId, todayStr).first()
                } else {
                    emptyList()
                }
                val endDateStr = LocalDate.fromEpochDays(today.toEpochDays() + EXAM_LOOKAHEAD_DAYS).toString()
                val upcomingExams = allExams
                    .filter { it.date >= todayStr && it.date <= endDateStr }
                    .sortedWith(compareBy({ it.date }, { it.startTime.orEmpty() }))

                val parsed = aiScheduleRecognizer.chatWithAssistant(
                    userMessage = trimmed,
                    conversationHistory = historySnapshot,
                    semesterStartDate = semesterStartDate,
                    currentWeek = currentWeek,
                    today = today,
                    courseTableName = tableName,
                    todayCourses = todayCourses,
                    upcomingExams = upcomingExams,
                    allCourses = allCourses,
                    timeSlots = timeSlots,
                    userImageUrls = listOfNotNull(attachedImage?.dataUrl),
                    allExams = allExams,
                    todayEvents = todayEvents
                )

                if (parsed.intent == AiAssistantIntent.EMPTY_CLASSROOM) {
                    val resolvedQuery = EmptyClassroomIntentParser.mergeAndResolve(
                        aiParams = parsed.emptyClassroomParams,
                        inputText = trimmed,
                        today = today,
                        currentWeek = currentWeek,
                        semesterStartDate = semesterStartDate
                    )
                    val replyText = if (parsed.reply.contains("无法") || parsed.reply.contains("不支持")) {
                        "已为你按以下条件查询教务空教室："
                    } else {
                        parsed.reply
                    }
                    val messageId = Uuid.random().toString()
                    val assistantMessage = AssistantChatMessage(
                        id = messageId,
                        sender = ChatSender.ASSISTANT,
                        text = replyText,
                        timestamp = currentTimeHHmm(),
                        classroomQuery = AssistantClassroomQueryResult(
                            resolvedQuery = resolvedQuery,
                            status = AssistantClassroomQueryStatus.Loading
                        )
                    )
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages + assistantMessage,
                            isSending = false
                        )
                    }
                    launchClassroomQuery(
                        messageId = messageId,
                        resolvedQuery = resolvedQuery,
                        force = false
                    )
                    return@launch
                }

                val candidates = AiScheduleEventConverter.expandEvents(
                    parsedEvents = parsed.events,
                    semesterStartDate = semesterStartDate,
                    currentWeek = currentWeek,
                    today = today
                )
                val courseChanges = CourseChangePlanner.previewChanges(
                    coursesWithWeeks = allCourses,
                    changes = parsed.courseChanges,
                    courseTableId = tableId,
                    existingExams = allExams,
                    today = today,
                    currentWeek = currentWeek,
                    semesterStartDate = semesterStartDate
                )

                val assistantMessage = AssistantChatMessage(
                    id = Uuid.random().toString(),
                    sender = ChatSender.ASSISTANT,
                    text = parsed.reply,
                    timestamp = currentTimeHHmm(),
                    courseChanges = courseChanges,
                    selectedCourseChangeIds = courseChanges.filter { it.canApply }.map { it.id }.toSet(),
                    events = candidates,
                    selectedEventIds = candidates.map { it.id }.toSet()
                )

                _uiState.update { state ->
                    state.copy(
                        messages = state.messages + assistantMessage,
                        isSending = false
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isSending = false) }
                throw e
            } catch (e: Throwable) {
                val errorText = aiScheduleRecognizer.toUserMessage(
                    error = e,
                    forAssistant = true,
                    hasImage = attachedImage != null
                )
                val needsConfig = e is AiClientException.InvalidConfig ||
                    e is AiClientException.AuthError ||
                    !aiAvailability.value.isReady
                val errorMessage = AssistantChatMessage(
                    id = Uuid.random().toString(),
                    sender = ChatSender.ASSISTANT,
                    text = errorText,
                    timestamp = currentTimeHHmm(),
                    isError = true,
                    showConfigureAiAction = needsConfig,
                    retryPrompt = if (!needsConfig && attachedImage == null) trimmed else null
                )
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages + errorMessage,
                        isSending = false
                    )
                }
            }
        }
    }

    fun toggleCourseChangeSelected(messageId: String, previewId: String) {
        updateMessage(messageId) { msg ->
            if (msg.isApplying || previewId in msg.appliedCourseChangeIds) return@updateMessage msg
            val target = msg.courseChanges.firstOrNull { it.id == previewId } ?: return@updateMessage msg
            if (!target.canApply) return@updateMessage msg
            val next = if (previewId in msg.selectedCourseChangeIds) {
                msg.selectedCourseChangeIds - previewId
            } else {
                msg.selectedCourseChangeIds + previewId
            }
            msg.copy(selectedCourseChangeIds = next)
        }
    }

    fun toggleEventSelected(messageId: String, eventId: String) {
        updateMessage(messageId) { msg ->
            if (msg.isApplying || eventId in msg.appliedEventIds) return@updateMessage msg
            val target = msg.events.firstOrNull { it.id == eventId } ?: return@updateMessage msg
            if (!target.canApply) return@updateMessage msg
            val next = if (eventId in msg.selectedEventIds) {
                msg.selectedEventIds - eventId
            } else {
                msg.selectedEventIds + eventId
            }
            msg.copy(selectedEventIds = next)
        }
    }

    fun toggleSelectAll(messageId: String) {
        updateMessage(messageId) { msg ->
            if (msg.isApplying) return@updateMessage msg
            val pendingChangeIds = msg.courseChanges
                .filter { it.canApply && it.id !in msg.appliedCourseChangeIds }
                .map { it.id }
                .toSet()
            val pendingEventIds = msg.events
                .filter { it.canApply && it.id !in msg.appliedEventIds }
                .map { it.id }
                .toSet()
            if (msg.allPendingApplicableSelected) {
                msg.copy(
                    selectedCourseChangeIds = emptySet(),
                    selectedEventIds = emptySet()
                )
            } else {
                msg.copy(
                    selectedCourseChangeIds = pendingChangeIds,
                    selectedEventIds = pendingEventIds
                )
            }
        }
    }

    fun updateEventCandidate(messageId: String, candidateId: String, draft: AiEventEditDraft) {
        val message = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        if (message.isApplying || candidateId in message.appliedEventIds) return
        val target = message.events.firstOrNull { it.id == candidateId } ?: return

        viewModelScope.launch {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val settings = appSettingsRepository.getAppSettingsOnce()
            val tableId = settings.currentCourseTableId
            val config = if (tableId.isNotBlank()) appSettingsRepository.getCourseConfigOnce(tableId) else null
            val semesterStartDate = config?.semesterStartDate?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            }
            val currentWeek = appSettingsRepository.calculateCurrentWeekFromDb().first()

            val edited = AiPreviewEditor.applyEditToCandidate(
                original = target,
                draft = draft,
                semesterStartDate = semesterStartDate,
                currentWeek = currentWeek,
                today = today
            ) ?: return@launch

            val replaced = message.events.map { if (it.id == candidateId) edited else it }
            val existingEvents = if (tableId.isNotBlank()) {
                replaced.map { it.date.toString() }.distinct().flatMap { dateStr ->
                    scheduleEventRepository.getEventsForDateFlow(tableId, dateStr).first()
                }
            } else {
                emptyList()
            }

            var feedback: String? = null
            updateMessage(messageId) { current ->
                if (current.isApplying || candidateId in current.appliedEventIds) return@updateMessage current
                val currentReplaced = current.events.map { if (it.id == candidateId) edited else it }
                val revalidated = AiPreviewEditor.revalidateEventCandidates(
                    candidates = currentReplaced,
                    selectedIds = current.selectedEventIds,
                    appliedIds = current.appliedEventIds,
                    existingEvents = existingEvents,
                    editedId = candidateId
                )
                if (revalidated.becameUnapplicable) {
                    val reason = revalidated.editedCandidate?.invalidReason ?: "请检查日程字段"
                    feedback = "已更新，但该日程暂不可应用：$reason"
                }
                current.copy(
                    events = revalidated.candidates,
                    selectedEventIds = revalidated.selectedIds
                )
            }
            feedback?.let { msg ->
                _uiState.update { it.copy(feedbackMessage = msg) }
            }
        }
    }

    fun updateCourseChange(messageId: String, previewId: String, editedChange: AiParsedCourseChange) {
        val message = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        if (message.isApplying || previewId in message.appliedCourseChangeIds) return
        if (message.courseChanges.none { it.id == previewId }) return

        viewModelScope.launch {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val settings = appSettingsRepository.getAppSettingsOnce()
            val tableId = settings.currentCourseTableId
            val config = if (tableId.isNotBlank()) appSettingsRepository.getCourseConfigOnce(tableId) else null
            val semesterStartDate = config?.semesterStartDate?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            }
            val currentWeek = appSettingsRepository.calculateCurrentWeekFromDb().first()
            val allCourses = if (tableId.isNotBlank()) {
                courseTableRepository.getCoursesWithWeeksByTableId(tableId).first()
            } else {
                emptyList()
            }
            val allExams = if (tableId.isNotBlank()) {
                scheduleEventRepository.getAllExams(tableId)
            } else {
                emptyList()
            }

            var feedback: String? = null
            updateMessage(messageId) { current ->
                if (current.isApplying || previewId in current.appliedCourseChangeIds) return@updateMessage current
                val updated = AiPreviewEditor.repreviewCourseChanges(
                    existingPreviews = current.courseChanges,
                    selectedIds = current.selectedCourseChangeIds,
                    appliedIds = current.appliedCourseChangeIds,
                    previewId = previewId,
                    editedChange = editedChange,
                    coursesWithWeeks = allCourses,
                    courseTableId = tableId,
                    existingExams = allExams,
                    today = today,
                    currentWeek = currentWeek,
                    semesterStartDate = semesterStartDate
                )
                if (updated.becameUnapplicable) {
                    val reason = updated.editedItem?.mismatchReason ?: "未匹配到本地课程"
                    feedback = "已更新，但变更暂不可应用：$reason"
                }
                current.copy(
                    courseChanges = updated.courseChanges,
                    selectedCourseChangeIds = updated.selectedIds
                )
            }
            feedback?.let { msg ->
                _uiState.update { it.copy(feedbackMessage = msg) }
            }
        }
    }

    fun applyMessageSelections(messageId: String) {
        val message = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        if (message.isApplying) return

        val selectedChanges = message.courseChanges.filter {
            it.canApply && it.id in message.selectedCourseChangeIds && it.id !in message.appliedCourseChangeIds
        }
        val selectedEvents = message.events.filter {
            it.canApply && it.id in message.selectedEventIds && it.id !in message.appliedEventIds
        }
        if (selectedChanges.isEmpty() && selectedEvents.isEmpty()) return

        updateMessage(messageId) {
            it.copy(isApplying = true, applyStatusMessage = null, isApplyError = false)
        }

        viewModelScope.launch {
            try {
                val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                val settings = appSettingsRepository.getAppSettingsOnce()
                val tableId = settings.currentCourseTableId
                val config = if (tableId.isNotBlank()) appSettingsRepository.getCourseConfigOnce(tableId) else null
                val semesterStartDate = config?.semesterStartDate?.let {
                    runCatching { LocalDate.parse(it) }.getOrNull()
                }
                val currentWeek = appSettingsRepository.calculateCurrentWeekFromDb().first()

                val result = aiScheduleApplier.applySelections(
                    selectedCandidates = selectedEvents,
                    selectedCourseChanges = selectedChanges.map { it.change },
                    allCourseChanges = message.courseChanges.map { it.change },
                    today = today,
                    currentWeek = currentWeek,
                    semesterStartDate = semesterStartDate
                )

                updateMessage(messageId) { current ->
                    val newAppliedEvents = if (result.appliedEventsCount > 0) {
                        current.appliedEventIds + selectedEvents.map { it.id }
                    } else {
                        current.appliedEventIds
                    }
                    val newAppliedChanges = if (result.appliedChangesCount > 0) {
                        current.appliedCourseChangeIds + selectedChanges.map { it.id }
                    } else {
                        current.appliedCourseChangeIds
                    }
                    val nextTotalApplied = current.appliedCount + result.totalAppliedCount

                    val refreshed = result.refreshedCourseChanges
                    val nextCourseChanges = refreshed ?: current.courseChanges
                    val nextSelectedChanges = if (refreshed != null) {
                        refreshed.filter { it.canApply }.map { it.id }.toSet()
                    } else {
                        current.selectedCourseChangeIds - newAppliedChanges
                    }

                    val statusText = when {
                        result.errorMessage != null && result.appliedEventsCount > 0 ->
                            "已应用 ${result.appliedEventsCount} 项日程；${result.errorMessage}"
                        result.errorMessage != null ->
                            result.errorMessage
                        nextTotalApplied > 0 ->
                            "已应用 $nextTotalApplied 项"
                        else -> current.applyStatusMessage
                    }

                    current.copy(
                        courseChanges = nextCourseChanges,
                        selectedCourseChangeIds = nextSelectedChanges,
                        appliedCourseChangeIds = newAppliedChanges,
                        selectedEventIds = current.selectedEventIds - newAppliedEvents,
                        appliedEventIds = newAppliedEvents,
                        appliedCount = nextTotalApplied,
                        isApplying = false,
                        applyStatusMessage = statusText,
                        isApplyError = result.errorMessage != null
                    )
                }

                if (result.totalAppliedCount > 0) {
                    _uiState.update {
                        it.copy(feedbackMessage = "已应用 ${result.totalAppliedCount} 项更改")
                    }
                }
            } catch (e: CancellationException) {
                updateMessage(messageId) { it.copy(isApplying = false) }
                throw e
            } catch (e: Throwable) {
                updateMessage(messageId) { current ->
                    current.copy(
                        isApplying = false,
                        applyStatusMessage = "应用失败：${e.message?.takeIf { m -> m.isNotBlank() } ?: "请稍后重试"}",
                        isApplyError = true
                    )
                }
            }
        }
    }

    fun retryClassroomQuery(messageId: String) {
        val target = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val query = target.classroomQuery?.resolvedQuery ?: return
        launchClassroomQuery(
            messageId = messageId,
            resolvedQuery = query,
            force = true
        )
    }

    private fun launchClassroomQuery(
        messageId: String,
        resolvedQuery: ResolvedEmptyClassroomQuery,
        force: Boolean
    ) {
        classroomQueryJobs[messageId]?.cancel()
        updateMessage(messageId) { msg ->
            msg.copy(
                classroomQuery = AssistantClassroomQueryResult(
                    resolvedQuery = resolvedQuery,
                    status = AssistantClassroomQueryStatus.Loading
                )
            )
        }
        val job = viewModelScope.launch {
            try {
                val favoriteIds = runCatching {
                    appSettingsRepository.getFavoriteClassroomIds().first()
                }.getOrDefault(emptySet())
                val fetched = jwglxtClassroomRepository.queryClassrooms(
                    query = resolvedQuery.classroomQuery,
                    onlyBorrowable = resolvedQuery.onlyBorrowable,
                    favoriteIds = favoriteIds,
                    force = force
                )
                val sorted = fetched.classrooms.sortedWith(
                    compareByDescending<JwglxtClassroom> { isClassroomFavorite(it, favoriteIds) }
                        .thenByDescending { it.borrowable }
                        .thenBy { it.building }
                        .thenBy { it.name }
                )
                updateMessage(messageId) { msg ->
                    msg.copy(
                        classroomQuery = AssistantClassroomQueryResult(
                            resolvedQuery = resolvedQuery,
                            status = AssistantClassroomQueryStatus.Success(
                                classrooms = sorted,
                                totalCount = sorted.size,
                                borrowableCount = sorted.count { it.borrowable }
                            )
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val needsLogin = jwglxtClassroomRepository.isAuthRequiredError(e)
                val message = if (needsLogin) {
                    "教务系统未登录或 WebVPN 会话已失效，请前往「教务」页登录后重试。"
                } else {
                    e.message?.takeIf { it.isNotBlank() } ?: "查询空教室失败，请检查网络后重试"
                }
                updateMessage(messageId) { msg ->
                    msg.copy(
                        classroomQuery = AssistantClassroomQueryResult(
                            resolvedQuery = resolvedQuery,
                            status = AssistantClassroomQueryStatus.Error(
                                message = message,
                                needsJwglxtLogin = needsLogin
                            )
                        )
                    )
                }
            } finally {
                classroomQueryJobs.remove(messageId)
            }
        }
        classroomQueryJobs[messageId] = job
    }

    private fun updateMessage(
        messageId: String,
        transform: (AssistantChatMessage) -> AssistantChatMessage
    ) {
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { msg ->
                    if (msg.id == messageId) transform(msg) else msg
                }
            )
        }
    }

    private fun currentTimeHHmm(): String {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time
        return "${now.hour.toString().padStart(2, '0')}:${now.minute.toString().padStart(2, '0')}"
    }

    private data class SummarySnapshot(
        val tables: List<top.zzemy.youke.data.db.main.CourseTable>,
        val week: Int?,
        val exams: List<ScheduleEvent>,
        val todayEvents: List<ScheduleEvent>,
        val timeSlots: List<TimeSlot>
    )
}
