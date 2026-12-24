package top.zzemy.youke.ui.ai

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import top.zzemy.youke.data.api.ai.AiChatMessage
import top.zzemy.youke.data.api.ai.AiClientException
import top.zzemy.youke.data.api.ai.AiScheduleRecognizer
import top.zzemy.youke.data.api.ai.OpenAiCompatibleClient
import top.zzemy.youke.data.api.exam.JwglxtClassroom
import top.zzemy.youke.data.api.exam.classroomFavoriteKey
import top.zzemy.youke.data.api.exam.isClassroomFavorite
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.nlp.AiAssistantIntent
import top.zzemy.youke.data.nlp.AiEventEditDraft
import top.zzemy.youke.data.nlp.AiLocalScheduleResponder
import top.zzemy.youke.data.nlp.AiParsedCourseChange
import top.zzemy.youke.data.nlp.AiPreviewEditor
import top.zzemy.youke.data.nlp.AiScheduleApplier
import top.zzemy.youke.data.nlp.AiScheduleCandidate
import top.zzemy.youke.data.nlp.AiScheduleEventConverter
import top.zzemy.youke.data.nlp.AiScheduleParseException
import top.zzemy.youke.data.nlp.AiSchedulePromptBuilder
import top.zzemy.youke.data.nlp.CourseChangePlanner
import top.zzemy.youke.data.nlp.CourseChangePreviewItem
import top.zzemy.youke.data.nlp.DayScheduleContext
import top.zzemy.youke.data.nlp.EmptyClassroomIntentParser
import top.zzemy.youke.data.nlp.LocalScheduleQueryType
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
import kotlinx.coroutines.CoroutineScope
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
    val showRetryAction: Boolean = false,
    val showCheckNetworkAction: Boolean = false,
    val retryPrompt: String? = null,
    val retryImage: AiPickedImage? = null,
    val sourcePrompt: String? = null,
    val sourceImage: AiPickedImage? = null,
    val isPreviewStale: Boolean = false,
    val classroomQuery: AssistantClassroomQueryResult? = null,
    val previewCourseTableId: String? = null,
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
    override fun toString(): String {
        return "AssistantChatMessage(id='$id', sender=$sender, textLength=${text.length}, " +
            "hasImage=${imageBitmap != null}, isError=$isError, appliedCount=$appliedCount)"
    }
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
    val upcomingExamCount: Int = 0,
    val hasCourseTable: Boolean = false,
    val hasSemesterConfig: Boolean = false,
    val isHoliday: Boolean = false,
    val semesterTotalWeeks: Int? = null
)

internal fun buildAssistantContextSummary(
    tableName: String,
    currentWeek: Int?,
    todayCourses: List<CourseWithWeeks>,
    todayEvents: List<ScheduleEvent>,
    timeSlots: List<TimeSlot> = emptyList(),
    upcomingExamsCount: Int = 0,
    hasCourseTable: Boolean = tableName.isNotBlank(),
    hasSemesterConfig: Boolean = currentWeek != null,
    isHoliday: Boolean = false,
    semesterTotalWeeks: Int? = null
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
        upcomingExamCount = upcomingExamsCount,
        hasCourseTable = hasCourseTable,
        hasSemesterConfig = hasSemesterConfig,
        isHoliday = isHoliday,
        semesterTotalWeeks = semesterTotalWeeks
    )
}

internal fun formatTodaySummaryText(summary: AssistantContextSummary): String {
    if (!summary.hasCourseTable) {
        return "尚未配置课表"
    }
    val base = when {
        summary.isHoliday && summary.todayMakeupCount > 0 ->
            "今日假期 · 含 ${summary.todayMakeupCount} 节补课"
        summary.isHoliday ->
            "今日假期"
        !summary.hasSemesterConfig ->
            "未设置开学日期"
        summary.todayMakeupCount > 0 ->
            "今日 ${summary.todayCourseCount} 节课（含 ${summary.todayMakeupCount} 节补课）"
        else ->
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

    internal companion object {
        const val MAX_INPUT_CHARS = 4_000
        private const val HISTORY_MESSAGE_LIMIT = 8
        private const val EXAM_LOOKAHEAD_DAYS = 30
        internal var testScopeProvider: (() -> CoroutineScope)? = null
    }

    private val activeScope: CoroutineScope = testScopeProvider?.invoke() ?: viewModelScope

    val aiAvailability: StateFlow<AiAvailabilityState> = aiConfigRepository.snapshotFlow
        .map { it.toAvailabilityState() }
        .stateIn(activeScope, SharingStarted.WhileSubscribed(5000), AiAvailabilityState())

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
                appSettingsRepository.getCourseTableConfigFlow(tableId),
                scheduleEventRepository.getUpcomingExamsFlow(tableId, today.toString()),
                scheduleEventRepository.getEventsForDateFlow(tableId, today.toString()),
                timeScheduleRepository.observeEffectiveTimeSlots(tableId, today)
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                SummarySnapshot(
                    tables = values[0] as List<top.zzemy.youke.data.db.main.CourseTable>,
                    week = values[1] as Int?,
                    totalWeeks = (values[2] as? top.zzemy.youke.data.db.main.CourseTableConfig)?.semesterTotalWeeks,
                    hasSemesterStart = (values[2] as? top.zzemy.youke.data.db.main.CourseTableConfig)?.semesterStartDate != null,
                    exams = values[3] as List<ScheduleEvent>,
                    todayEvents = values[4] as List<ScheduleEvent>,
                    timeSlots = values[5] as List<TimeSlot>
                )
            }.flatMapLatest { snapshot ->
                val coursesFlow = if (snapshot.week != null && !isHoliday) {
                    courseTableRepository.getCoursesForDay(tableId, snapshot.week, today.dayOfWeek.isoDayNumber)
                } else {
                    flowOf(emptyList())
                }
                coursesFlow.map { todayCourses ->
                    val table = snapshot.tables.firstOrNull { it.id == tableId }
                    val tableName = table?.name.orEmpty()
                    val upcomingExamsCount = snapshot.exams.count { it.date <= endDateStr }
                    buildAssistantContextSummary(
                        tableName = tableName,
                        currentWeek = snapshot.week,
                        todayCourses = todayCourses,
                        todayEvents = snapshot.todayEvents,
                        timeSlots = snapshot.timeSlots,
                        upcomingExamsCount = upcomingExamsCount,
                        hasCourseTable = table != null,
                        hasSemesterConfig = snapshot.hasSemesterStart && snapshot.week != null,
                        isHoliday = isHoliday,
                        semesterTotalWeeks = snapshot.totalWeeks
                    )
                }
            }
        }
        .stateIn(activeScope, SharingStarted.WhileSubscribed(5000), AssistantContextSummary())

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    private var sendJob: Job? = null
    private var sendSeq: Long = 0L
    private var activeSendToken: Long = 0L
    private var conversationEpoch: Long = 0L
    private val inFlightApplyMessageIds = mutableSetOf<String>()
    private val classroomQueryJobs = mutableMapOf<String, Job>()

    fun onInputTextChanged(text: String) {
        if (text.length > MAX_INPUT_CHARS) {
            val clipped = truncateSafely(text, MAX_INPUT_CHARS)
            val previousLen = _uiState.value.inputText.length
            _uiState.update { state ->
                state.copy(
                    inputText = clipped,
                    feedbackMessage = if (text.length > previousLen) {
                        "单次输入最多 $MAX_INPUT_CHARS 字，超出部分已自动截断"
                    } else {
                        state.feedbackMessage
                    }
                )
            }
        } else {
            _uiState.update { it.copy(inputText = text) }
        }
    }

    fun fillPrompt(text: String) {
        val clipped = if (text.length > MAX_INPUT_CHARS) truncateSafely(text, MAX_INPUT_CHARS) else text
        _uiState.update { it.copy(inputText = clipped) }
    }

    private fun truncateSafely(text: String, maxLength: Int): String {
        if (text.length <= maxLength) return text
        var end = maxLength
        if (end > 0 && text[end - 1].isHighSurrogate()) {
            end--
        }
        return text.substring(0, end)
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
        activeScope.launch {
            aiConfigRepository.acknowledgePrivacy()
        }
    }

    fun consumeFeedbackMessage() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    /**
     * 取消正在进行中的 AI 对话请求并立即复位发送状态，避免产生幽灵消息。
     */
    fun cancelSending() {
        activeSendToken = 0L
        sendJob?.cancel()
        sendJob = null
        _uiState.update { it.copy(isSending = false) }
    }

    fun clearConversation() {
        conversationEpoch++
        activeSendToken = 0L
        sendJob?.cancel()
        sendJob = null
        classroomQueryJobs.values.forEach { it.cancel() }
        classroomQueryJobs.clear()
        inFlightApplyMessageIds.clear()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                isSending = false
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeSendToken = 0L
        sendJob?.cancel()
        sendJob = null
        classroomQueryJobs.values.forEach { it.cancel() }
        classroomQueryJobs.clear()
    }

    fun sendMessage(overrideText: String? = null) {
        if (_uiState.value.isSending || sendJob?.isActive == true) return
        val rawText = overrideText ?: _uiState.value.inputText
        val trimmed = rawText.trim()
        val attachedImage = if (overrideText == null) _uiState.value.pendingImage else null
        if (trimmed.isEmpty() && attachedImage == null) return
        dispatchRequest(
            trimmed = trimmed,
            attachedImage = attachedImage,
            clearInput = overrideText == null
        )
    }

    /**
     * 基于失败消息记录重试原请求（保留原文本与原图片）。
     */
    fun retryMessage(messageId: String) {
        if (_uiState.value.isSending || sendJob?.isActive == true) return
        val target = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val trimmed = target.retryPrompt?.trim().orEmpty()
        val attachedImage = target.retryImage
        if (trimmed.isEmpty() && attachedImage == null) return
        dispatchRequest(
            trimmed = trimmed,
            attachedImage = attachedImage,
            clearInput = false
        )
    }

    /**
     * 重新识别当前预览消息所对应的原始请求。
     */
    fun reRecognizeMessage(messageId: String) {
        if (_uiState.value.isSending || sendJob?.isActive == true) return
        val target = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val trimmed = target.sourcePrompt?.trim().orEmpty()
        val attachedImage = target.sourceImage
        if (trimmed.isEmpty() && attachedImage == null) return
        dispatchRequest(
            trimmed = trimmed,
            attachedImage = attachedImage,
            clearInput = false
        )
    }

    private fun dispatchRequest(
        trimmed: String,
        attachedImage: AiPickedImage?,
        clearInput: Boolean
    ) {
        val rawHistory = buildHistoryMessages(_uiState.value.messages)
        val historySnapshot = AiScheduleRecognizer.trimConversationHistory(
            history = rawHistory,
            maxMessages = HISTORY_MESSAGE_LIMIT
        )

        val userMessage = AssistantChatMessage(
            id = Uuid.random().toString(),
            sender = ChatSender.USER,
            text = trimmed,
            timestamp = currentTimeHHmm(),
            imageBitmap = attachedImage?.previewBitmap
        )

        val requestToken = ++sendSeq
        activeSendToken = requestToken
        val capturedEpoch = conversationEpoch

        _uiState.update { state ->
            state.copy(
                messages = state.messages + userMessage,
                inputText = if (clearInput) "" else state.inputText,
                pendingImage = if (clearInput) null else state.pendingImage,
                isSending = true
            )
        }

        sendJob?.cancel()
        sendJob = activeScope.launch {
            try {
                val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                val settings = appSettingsRepository.getAppSettingsOnce()
                val tableId = settings.currentCourseTableId
                val config = if (tableId.isNotBlank()) appSettingsRepository.getCourseConfigOnce(tableId) else null
                val semesterStartDate = config?.semesterStartDate?.let {
                    runCatching { LocalDate.parse(it) }.getOrNull()
                }
                val currentWeek = appSettingsRepository.calculateCurrentWeekFromDb().first()
                val table = if (tableId.isNotBlank()) {
                    courseTableRepository.getCourseTableById(tableId)
                } else {
                    null
                }
                val tableName = table?.name
                val hasCourseTable = tableId.isNotBlank() && table != null
                val isHoliday = settings.holidays.any { it.isHoliday && it.dates.contains(today) }
                val todayCourses = if (hasCourseTable && currentWeek != null && !isHoliday) {
                    courseTableRepository.getCoursesForDay(tableId, currentWeek, today.dayOfWeek.isoDayNumber).first()
                } else {
                    emptyList()
                }
                val timeSlots = if (hasCourseTable) {
                    timeScheduleRepository.observeEffectiveTimeSlots(tableId, today).first()
                } else {
                    emptyList()
                }
                val todayStr = today.toString()
                val todayEvents = if (hasCourseTable) {
                    scheduleEventRepository.getEventsForDateFlow(tableId, todayStr).first()
                } else {
                    emptyList()
                }

                val localQueryType = if (attachedImage == null) {
                    AiLocalScheduleResponder.classifyQuery(trimmed)
                } else {
                    null
                }
                if (localQueryType != null) {
                    val aiSnapshot = aiConfigRepository.getSnapshot()
                    if (aiSnapshot.decryptionError) {
                        throw AiClientException.InvalidConfig("本地保存的 API Key 解密失败，请前往 AI 设置重新保存")
                    }
                    if (!aiSnapshot.config.enabled) {
                        throw AiClientException.InvalidConfig("AI 智能识别未开启，请先前往 AI 设置启用")
                    }
                    val todayContext = DayScheduleContext(
                        date = today,
                        week = currentWeek,
                        courses = todayCourses,
                        events = todayEvents,
                        timeSlots = timeSlots,
                        hasCourseTable = hasCourseTable,
                        isHoliday = isHoliday,
                        semesterStartDate = semesterStartDate
                    )
                    val tomorrowContext = if (localQueryType == LocalScheduleQueryType.TOMORROW_SCHEDULE ||
                        localQueryType == LocalScheduleQueryType.TOMORROW_CONFLICT
                    ) {
                        val tomorrow = LocalDate.fromEpochDays(today.toEpochDays() + 1)
                        val totalWeeks = config?.semesterTotalWeeks ?: 20
                        val firstDayOfWeek = config?.firstDayOfWeek ?: DayOfWeek.MONDAY.isoDayNumber
                        val tomorrowWeek = appSettingsRepository.getWeekIndexAtDate(
                            targetDate = tomorrow,
                            startDateStr = config?.semesterStartDate,
                            firstDayOfWeekInt = firstDayOfWeek
                        )?.takeIf { it in 1..totalWeeks }
                        val isTomorrowHoliday = settings.holidays.any { it.isHoliday && it.dates.contains(tomorrow) }
                        val tomorrowCourses = if (hasCourseTable && tomorrowWeek != null && !isTomorrowHoliday) {
                            courseTableRepository.getCoursesForDay(tableId, tomorrowWeek, tomorrow.dayOfWeek.isoDayNumber).first()
                        } else {
                            emptyList()
                        }
                        val tomorrowEvents = if (hasCourseTable) {
                            scheduleEventRepository.getEventsForDateFlow(tableId, tomorrow.toString()).first()
                        } else {
                            emptyList()
                        }
                        val tomorrowSlots = if (hasCourseTable) {
                            timeScheduleRepository.observeEffectiveTimeSlots(tableId, tomorrow).first()
                        } else {
                            emptyList()
                        }
                        DayScheduleContext(
                            date = tomorrow,
                            week = tomorrowWeek,
                            courses = tomorrowCourses,
                            events = tomorrowEvents,
                            timeSlots = tomorrowSlots,
                            hasCourseTable = hasCourseTable,
                            isHoliday = isTomorrowHoliday,
                            semesterStartDate = semesterStartDate
                        )
                    } else {
                        null
                    }
                    val localReply = AiLocalScheduleResponder.tryAnswer(
                        input = trimmed,
                        todayContext = todayContext,
                        tomorrowContext = tomorrowContext
                    )
                    if (localReply != null) {
                        if (activeSendToken != requestToken || conversationEpoch != capturedEpoch) {
                            return@launch
                        }
                        val assistantMessage = AssistantChatMessage(
                            id = Uuid.random().toString(),
                            sender = ChatSender.ASSISTANT,
                            text = localReply,
                            timestamp = currentTimeHHmm()
                        )
                        _uiState.update { state ->
                            state.copy(
                                messages = state.messages + assistantMessage,
                                isSending = false
                            )
                        }
                        return@launch
                    }
                }

                val allCourses = if (hasCourseTable) {
                    courseTableRepository.getCoursesWithWeeksByTableId(tableId).first()
                } else {
                    emptyList()
                }
                val allExams = if (hasCourseTable) {
                    scheduleEventRepository.getAllExams(tableId)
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
                    todayEvents = todayEvents,
                    hasCourseTable = hasCourseTable,
                    isHoliday = isHoliday,
                    semesterTotalWeeks = config?.semesterTotalWeeks
                )

                if (activeSendToken != requestToken || conversationEpoch != capturedEpoch) {
                    return@launch
                }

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
                    sourcePrompt = trimmed,
                    sourceImage = attachedImage,
                    previewCourseTableId = tableId.takeIf { it.isNotBlank() },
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
                if (activeSendToken == requestToken) {
                    _uiState.update { it.copy(isSending = false) }
                }
                throw e
            } catch (e: Throwable) {
                if (activeSendToken != requestToken || conversationEpoch != capturedEpoch) {
                    return@launch
                }
                val errorText = aiScheduleRecognizer.toUserMessage(
                    error = e,
                    forAssistant = true,
                    hasImage = attachedImage != null
                )
                val isConfigOrAuthError = e is AiClientException.InvalidConfig ||
                    e is AiClientException.AuthError ||
                    e is AiClientException.ModelOrEndpointError ||
                    !aiAvailability.value.isReady
                val isWifiBlocked = e is AiClientException.WifiRequired
                val isTimeout = e is AiClientException.NetworkError && e.isTimeout
                val isNetworkDisconnected = e is AiClientException.NetworkError && !e.isTimeout
                val isVisionFormatIssue = attachedImage != null &&
                    (e is AiClientException.ResponseFormatError || e is AiScheduleParseException)

                val showConfigureAiAction = isConfigOrAuthError || isWifiBlocked || isTimeout || isVisionFormatIssue
                val showCheckNetworkAction = isWifiBlocked || isNetworkDisconnected || isTimeout
                val hasRetryPayload = trimmed.isNotEmpty() || attachedImage != null
                val showRetryAction = hasRetryPayload && (
                    !isConfigOrAuthError || isWifiBlocked || isTimeout || isNetworkDisconnected
                )
                val errorMessage = AssistantChatMessage(
                    id = Uuid.random().toString(),
                    sender = ChatSender.ASSISTANT,
                    text = errorText,
                    timestamp = currentTimeHHmm(),
                    isError = true,
                    showConfigureAiAction = showConfigureAiAction,
                    showRetryAction = showRetryAction || (!isConfigOrAuthError && hasRetryPayload),
                    showCheckNetworkAction = showCheckNetworkAction,
                    retryPrompt = trimmed.takeIf { hasRetryPayload },
                    retryImage = attachedImage
                )
                _uiState.update { state ->
                    state.copy(
                        messages = state.messages + errorMessage,
                        isSending = false
                    )
                }
            } finally {
                if (activeSendToken == requestToken) {
                    activeSendToken = 0L
                    sendJob = null
                    _uiState.update { it.copy(isSending = false) }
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
        val capturedEpoch = conversationEpoch

        activeScope.launch {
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

            if (conversationEpoch != capturedEpoch) return@launch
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
        val capturedEpoch = conversationEpoch

        activeScope.launch {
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

            if (conversationEpoch != capturedEpoch) return@launch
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
        if (message.isApplying || messageId in inFlightApplyMessageIds) return

        val selectedChanges = message.courseChanges.filter {
            it.canApply && it.id in message.selectedCourseChangeIds && it.id !in message.appliedCourseChangeIds
        }
        val selectedEvents = message.events.filter {
            it.canApply && it.id in message.selectedEventIds && it.id !in message.appliedEventIds
        }
        if (selectedChanges.isEmpty() && selectedEvents.isEmpty()) return

        inFlightApplyMessageIds.add(messageId)
        val capturedEpoch = conversationEpoch
        updateMessage(messageId) {
            it.copy(isApplying = true, applyStatusMessage = null, isApplyError = false)
        }

        activeScope.launch {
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
                    semesterStartDate = semesterStartDate,
                    expectedCourseTableId = message.previewCourseTableId
                )

                if (conversationEpoch != capturedEpoch) return@launch

                updateMessage(messageId) { current ->
                    val newlyAppliedChangeIds = result.appliedCourseChangeIndices
                        .mapNotNull { idx -> selectedChanges.getOrNull(idx)?.id }
                        .toSet()
                    val newlyAppliedEventIds = result.appliedCandidateIds

                    val newAppliedEvents = current.appliedEventIds + newlyAppliedEventIds
                    val newAppliedChanges = current.appliedCourseChangeIds + newlyAppliedChangeIds
                    val nextTotalApplied = current.appliedCount + result.totalAppliedCount

                    val isTableSwitchedOrMissing = result.isPreviewStale &&
                        result.totalAppliedCount == 0 &&
                        result.refreshedCourseChanges == null &&
                        result.skippedCandidateReasons.isEmpty()

                    val nextCourseChanges = when {
                        isTableSwitchedOrMissing -> current.courseChanges.map { item ->
                            if (item.id in newAppliedChanges) {
                                item
                            } else {
                                item.copy(
                                    canApply = false,
                                    mismatchReason = result.errorMessage ?: "预览已失效，请重新识别"
                                )
                            }
                        }
                        result.refreshedCourseChanges != null -> current.courseChanges.mapIndexed { idx, oldItem ->
                            if (oldItem.id in newAppliedChanges) {
                                oldItem
                            } else {
                                result.refreshedCourseChanges.getOrNull(idx)?.copy(id = oldItem.id) ?: oldItem
                            }
                        }
                        else -> current.courseChanges
                    }

                    val nextEvents = when {
                        isTableSwitchedOrMissing -> current.events.map { cand ->
                            if (cand.id in newAppliedEvents) {
                                cand
                            } else {
                                cand.copy(
                                    canApply = false,
                                    invalidReason = result.errorMessage ?: "预览已失效，请重新识别"
                                )
                            }
                        }
                        result.skippedCandidateReasons.isNotEmpty() -> current.events.map { cand ->
                            val skipReason = result.skippedCandidateReasons[cand.id]
                            if (skipReason != null && cand.id !in newAppliedEvents) {
                                cand.copy(canApply = false, invalidReason = skipReason)
                            } else {
                                cand
                            }
                        }
                        else -> current.events
                    }

                    val applicableChangeIds = nextCourseChanges
                        .filter { it.canApply && it.id !in newAppliedChanges }
                        .map { it.id }
                        .toSet()
                    val nextSelectedChanges = (current.selectedCourseChangeIds - newAppliedChanges)
                        .filterTo(mutableSetOf()) { it in applicableChangeIds }

                    val applicableEventIds = nextEvents
                        .filter { it.canApply && it.id !in newAppliedEvents }
                        .map { it.id }
                        .toSet()
                    val nextSelectedEvents = (current.selectedEventIds - newAppliedEvents)
                        .filterTo(mutableSetOf()) { it in applicableEventIds }

                    val statusText = when {
                        result.errorMessage != null && result.totalAppliedCount > 0 ->
                            "已应用 ${result.totalAppliedCount} 项（日程 ${result.appliedEventsCount} / 变更 ${result.appliedChangesCount}）；${result.errorMessage}"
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
                        events = nextEvents,
                        selectedEventIds = nextSelectedEvents,
                        appliedEventIds = newAppliedEvents,
                        appliedCount = nextTotalApplied,
                        isPreviewStale = current.isPreviewStale || isTableSwitchedOrMissing,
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
                val safeMsg = e.message?.let { OpenAiCompatibleClient.sanitizeSecrets(it) }
                    ?.takeIf { m -> m.isNotBlank() } ?: "请稍后重试"
                updateMessage(messageId) { current ->
                    current.copy(
                        isApplying = false,
                        applyStatusMessage = "应用失败：$safeMsg",
                        isApplyError = true
                    )
                }
            } finally {
                inFlightApplyMessageIds.remove(messageId)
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
        val capturedEpoch = conversationEpoch
        classroomQueryJobs[messageId]?.cancel()
        updateMessage(messageId) { msg ->
            msg.copy(
                classroomQuery = AssistantClassroomQueryResult(
                    resolvedQuery = resolvedQuery,
                    status = AssistantClassroomQueryStatus.Loading
                )
            )
        }
        val job = activeScope.launch {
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
                if (conversationEpoch != capturedEpoch) return@launch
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
                if (conversationEpoch != capturedEpoch) return@launch
                val needsLogin = jwglxtClassroomRepository.isAuthRequiredError(e)
                val safeMsg = e.message?.let { OpenAiCompatibleClient.sanitizeSecrets(it) }
                    ?.takeIf { it.isNotBlank() }
                val message = if (needsLogin) {
                    "教务系统未登录或 WebVPN 会话已失效，请前往「教务」页登录后重试。"
                } else {
                    safeMsg ?: "查询空教室失败，请检查网络后重试"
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

    internal fun buildHistoryMessages(messages: List<AssistantChatMessage>): List<AiChatMessage> {
        val pairs = mutableListOf<AiChatMessage>()
        var pendingUser: AssistantChatMessage? = null
        for (msg in messages) {
            if (msg.isError) {
                pendingUser = null
                continue
            }
            when (msg.sender) {
                ChatSender.USER -> {
                    if (msg.text.isNotBlank() || msg.imageBitmap != null) {
                        pendingUser = msg
                    } else {
                        pendingUser = null
                    }
                }
                ChatSender.ASSISTANT -> {
                    val user = pendingUser
                    pendingUser = null
                    val replyText = msg.text.trim()
                    if (user != null && replyText.isNotEmpty()) {
                        val userText = user.text.trim().ifBlank { "[用户发送了一张图片]" }
                        val intent = when {
                            msg.classroomQuery != null -> "EMPTY_CLASSROOM"
                            msg.events.isNotEmpty() || msg.courseChanges.isNotEmpty() -> "SCHEDULE_OR_CHANGE"
                            else -> "CHAT"
                        }
                        pairs += AiChatMessage.user(userText)
                        pairs += AiChatMessage.assistant(
                            AiScheduleRecognizer.formatAssistantHistoryJson(
                                reply = replyText,
                                intent = intent
                            )
                        )
                    }
                }
            }
        }
        return pairs
    }

    private data class SummarySnapshot(
        val tables: List<top.zzemy.youke.data.db.main.CourseTable>,
        val week: Int?,
        val totalWeeks: Int?,
        val hasSemesterStart: Boolean,
        val exams: List<ScheduleEvent>,
        val todayEvents: List<ScheduleEvent>,
        val timeSlots: List<TimeSlot>
    )
}
