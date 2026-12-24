package top.zzemy.youke.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.zzemy.youke.Destination
import top.zzemy.youke.ui.ai.AiAssistantPendingRequest
import top.zzemy.youke.ui.ai.AiCandidateEditDialog
import top.zzemy.youke.ui.ai.CourseChangeEditDialog
import top.zzemy.youke.ui.ai.SharedCourseChangeItemCard
import top.zzemy.youke.ui.ai.SharedEventCandidateItemCard
import top.zzemy.youke.data.api.exam.ExamImportItem
import top.zzemy.youke.data.api.exam.ExamMatchState
import top.zzemy.youke.data.api.exam.IcsExamParser
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.model.ScheduleGridStyle
import top.zzemy.youke.data.nlp.AiEventEditDraft
import top.zzemy.youke.data.nlp.AiParsedCourseChange
import top.zzemy.youke.data.nlp.AiScheduleCandidate
import top.zzemy.youke.data.nlp.CourseChangeAction
import top.zzemy.youke.data.nlp.CourseChangePreviewItem
import top.zzemy.youke.data.nlp.SmartScheduleParser
import top.zzemy.youke.tool.FileManagerCallbacks
import top.zzemy.youke.tool.rememberFileManager
import top.zzemy.youke.ui.components.LoadingPlaceholder
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.components.ToastManager
import top.zzemy.youke.ui.components.rememberBottomNavPadding
import top.zzemy.youke.ui.theme.LocalIsDarkTheme
import top.zzemy.youke.ui.theme.YouKeElevation
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import top.zzemy.youke.ui.theme.YouKeStroke
import top.zzemy.youke.ui.theme.rememberCourseTextColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_delete
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.action_confirm
import youke.shared.generated.resources.action_go_to_settings
import youke.shared.generated.resources.action_import_schedule
import youke.shared.generated.resources.add_24px
import youke.shared.generated.resources.auto_awesome_24px
import youke.shared.generated.resources.award_star_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.check_24px
import youke.shared.generated.resources.close_24px
import youke.shared.generated.resources.confirm_delete
import youke.shared.generated.resources.course_position_prefix
import youke.shared.generated.resources.course_teacher_prefix
import youke.shared.generated.resources.date_format_year_month_day
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.label_credit
import youke.shared.generated.resources.label_remark
import youke.shared.generated.resources.location_on_24px
import youke.shared.generated.resources.person_24px
import youke.shared.generated.resources.status_semester_ended
import youke.shared.generated.resources.status_semester_not_set_desc
import youke.shared.generated.resources.text_no_courses_today
import youke.shared.generated.resources.title_current_week
import youke.shared.generated.resources.title_loading
import youke.shared.generated.resources.title_semester_not_set
import youke.shared.generated.resources.title_today_schedule
import youke.shared.generated.resources.title_vacation_until_start
import youke.shared.generated.resources.update_24px
import youke.shared.generated.resources.upload_24px
import youke.shared.generated.resources.week_days_full_names
import kotlin.time.Clock
import kotlin.time.Instant

private const val DEFAULT_TIME_ZERO = "00:00"
private const val EMPTY_TIME_PLACEHOLDER = "--:--"
private const val DEFAULT_DAYS_ZERO = "0"
private const val DEFAULT_OVERDUE_DAYS = 1
private const val TIMELINE_TIME_SORT_KEY = "99:99"

/** 考试 / 补课的轻量标签色调。 */
private val ExamAccent = Color(0xFFE0523F)
private val MakeupAccent = Color(0xFF3B78E7)

@Composable
private fun eventAccentColor(type: String): Color = when (type) {
    "EXAM" -> ExamAccent
    "MAKEUP" -> MakeupAccent
    else -> MaterialTheme.colorScheme.primary
}

private fun eventTypeBadgeLabel(type: String): String = when (type) {
    "EXAM" -> "考试"
    "MAKEUP" -> "补课"
    else -> "日程"
}

@Composable
private fun CountdownChip(text: String, accent: Color) {
    StatusBadge(
        text = text,
        containerColor = accent.copy(alpha = 0.10f),
        contentColor = accent,
        shape = RoundedCornerShape(6.dp)
    )
}

@Composable
private fun DeleteAction(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp)
    ) {
        Icon(
            painter = painterResource(Res.drawable.delete_24px),
            contentDescription = "删除",
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun CompactCheckbox(checked: Boolean, onCheckedChange: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onCheckedChange),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .then(
                    if (checked) {
                        Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                    } else {
                        Modifier.border(
                            width = 1.25.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape
                        )
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    painter = painterResource(Res.drawable.check_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

/** 统一的通透卡片：18dp 圆角 + surfaceContainerLow + 极细描边，无左竖条与重投影。 */
@Composable
private fun EventCardShell(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = YouKeElevation.none,
            pressedElevation = YouKeElevation.none
        ),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

private fun countdownLabel(days: Int): String = when {
    days <= 0 -> "今天"
    days == 1 -> "明天"
    else -> "还有 $days 天"
}

/** 统一短日期格式：11.21 08:00 - 09:50 · 教2-302 */
private fun ScheduleEvent.shortDateMeta(): String {
    val dateText = formatShortDate(date)
    val timeText = when {
        !startTime.isNullOrBlank() && !endTime.isNullOrBlank() ->
            "${startTime.take(5)} - ${endTime.take(5)}"
        !startTime.isNullOrBlank() -> startTime.take(5)
        else -> ""
    }
    val dateTimeText = listOfNotNull(
        dateText.takeIf { it.isNotBlank() },
        timeText.takeIf { it.isNotBlank() }
    ).joinToString(" ")
    val placeText = listOfNotNull(
        location?.takeIf { it.isNotBlank() },
        teacher?.takeIf { it.isNotBlank() }?.let { "教师：$it" },
        detail?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
    return listOfNotNull(
        dateTimeText.takeIf { it.isNotBlank() },
        placeText.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
}

/**
 * 添加日程抽屉的表单草稿。
 *
 * 抽屉被下滑关闭时不会销毁草稿，再次打开可继续编辑；仅在保存成功后清空。
 */
public data class DraftState(
    val smartInput: String = "",
    val type: String = "DAILY",
    val title: String = "",
    val date: String = "",
    val isAllDay: Boolean = false,
    val startTime: String = "",
    val endTime: String = "",
    val location: String = "",
    val detail: String = "",
    val teacher: String = ""
) {
    val hasInput: Boolean
        get() = smartInput.isNotBlank() ||
            title.isNotBlank() ||
            startTime.isNotBlank() ||
            endTime.isNotBlank() ||
            location.isNotBlank() ||
            detail.isNotBlank() ||
            teacher.isNotBlank() ||
            type != "DAILY"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScheduleScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: TodayScheduleViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val gridStyle by viewModel.gridStyle.collectAsState()
    val aiAvailability by viewModel.aiAvailability.collectAsState()
    val aiRecognitionState by viewModel.aiRecognitionState.collectAsState()
    val addDraft by viewModel.addDraft.collectAsState()
    val isDark = LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddSheet by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<ScheduleEvent?>(null) }
    var icsPreviewExams by remember { mutableStateOf<List<ExamImportItem>?>(null) }

    val fileManager = rememberFileManager(
        FileManagerCallbacks(
            onFileImported = { bytes, _ ->
                if (bytes != null) {
                    scope.launch {
                        val parsedExams = withContext(Dispatchers.Default) {
                            IcsExamParser.parse(bytes.decodeToString())
                        }
                        if (parsedExams.isEmpty()) {
                            ToastManager.show("未在该 .ics 文件中找到日程事件")
                        } else {
                            icsPreviewExams = parsedExams
                        }
                    }
                }
            }
        )
    )

    val todayFromState = (uiState as? TodayUiState.Success)?.today
    val semesterStartDate = (uiState as? TodayUiState.Success)?.startDate
    val currentWeek = (uiState as? TodayUiState.Success)?.weekIndex?.takeIf { it > 0 }
    val fallbackToday = remember {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    }
    val defaultDate = (todayFromState ?: fallbackToday).toString()

    val bottomBarClearance = rememberBottomNavPadding(extraBottom = 0.dp)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = bottomBarClearance)
            )
        },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.title_today_schedule),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (addDraft == null) viewModel.updateAddDraft(DraftState(date = defaultDate))
                            showAddSheet = true
                        }
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.add_24px),
                            contentDescription = "添加日程",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val state = uiState) {
                is TodayUiState.Loading -> {
                    LoadingPlaceholder(
                        message = stringResource(Res.string.title_loading),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                is TodayUiState.Success -> {
                    TodayContent(
                        state = state,
                        gridStyle = gridStyle,
                        isDark = isDark,
                        onToggleEvent = { viewModel.toggleEventCompleted(it) },
                        onDeleteEvent = { viewModel.deleteEvent(it) },
                        onEditEvent = { editingEvent = it },
                        onOpenAddSheet = {
                            if (addDraft == null) viewModel.updateAddDraft(DraftState(date = defaultDate))
                            showAddSheet = true
                        },
                        onNavigate = onNavigate
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        AddScheduleEventBottomSheet(
            defaultDate = defaultDate,
            draft = addDraft ?: DraftState(date = defaultDate),
            onDraftChange = { viewModel.updateAddDraft(it) },
            onDismiss = {
                viewModel.cancelAiRecognition()
                showAddSheet = false
            },
            onImportIcs = {
                viewModel.cancelAiRecognition()
                showAddSheet = false
                fileManager.importFile(listOf("ics"))
            },
            onConfirm = { title, type, date, startTime, endTime, location, detail, teacher ->
                viewModel.addEvent(title, type, date, startTime, endTime, location, detail, teacher)
                viewModel.clearAddDraft()
                viewModel.clearAiRecognition()
                showAddSheet = false
            },
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek,
            aiAvailability = aiAvailability,
            aiRecognitionState = aiRecognitionState,
            onRecognizeWithAi = { text -> viewModel.recognizeWithAi(text) },
            onCancelAiRecognition = { viewModel.cancelAiRecognition() },
            onClearAiRecognition = { viewModel.clearAiRecognition() },
            onAcknowledgeAiPrivacy = { viewModel.acknowledgeAiPrivacy() },
            onToggleAiCandidate = { id -> viewModel.toggleAiCandidateSelected(id) },
            onToggleSelectAllAiCandidates = { viewModel.toggleSelectAllAiCandidates() },
            onEditAiCandidate = { id, draft ->
                viewModel.updateAiCandidate(id, draft) { msg -> ToastManager.show(msg) }
            },
            onApplySelectedAiCandidates = {
                viewModel.applySelectedAiCandidates { count, hasRemainingChanges ->
                    if (!hasRemainingChanges) {
                        showAddSheet = false
                        scope.launch {
                            snackbarHostState.showSnackbar("已添加 $count 项日程")
                        }
                    } else {
                        ToastManager.show("已添加 $count 项日程")
                    }
                }
            },
            onDismissEventCandidates = { viewModel.dismissEventCandidates() },
            onToggleCourseChange = { id -> viewModel.toggleCourseChangeSelected(id) },
            onToggleSelectAllCourseChanges = { viewModel.toggleSelectAllCourseChanges() },
            onEditCourseChange = { id, editedChange ->
                viewModel.updateCourseChange(id, editedChange) { msg -> ToastManager.show(msg) }
            },
            onApplySelectedCourseChanges = {
                viewModel.applySelectedCourseChanges { count, hasRemainingCandidates ->
                    if (count <= 0) {
                        ToastManager.show("所选课程变更已失效，请确认课表后重试")
                    } else if (!hasRemainingCandidates) {
                        showAddSheet = false
                        scope.launch {
                            snackbarHostState.showSnackbar("已应用 $count 项课程变更")
                        }
                    } else {
                        ToastManager.show("已应用 $count 项课程变更")
                    }
                }
            },
            onDismissCourseChanges = { viewModel.dismissCourseChanges() },
            onNavigateToAiSettings = { currentDraft ->
                viewModel.updateAddDraft(currentDraft)
                viewModel.clearAiRecognition()
                showAddSheet = false
                AiAssistantPendingRequest.requestOpenSettings()
                onNavigate(Destination.AiAssistant)
            }
        )
    }

    editingEvent?.let { event ->
        AddScheduleEventBottomSheet(
            defaultDate = defaultDate,
            initialEvent = event,
            onDismiss = {
                viewModel.cancelAiRecognition()
                editingEvent = null
            },
            onImportIcs = {},
            onConfirm = { _, _, _, _, _, _, _, _ -> },
            onUpdate = { updated ->
                viewModel.updateEvent(updated)
                viewModel.clearAiRecognition()
                editingEvent = null
            },
            onDelete = { target ->
                viewModel.deleteEvent(target)
                viewModel.clearAiRecognition()
                editingEvent = null
            },
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek,
            aiAvailability = aiAvailability,
            aiRecognitionState = aiRecognitionState,
            onRecognizeWithAi = { text -> viewModel.recognizeWithAi(text) },
            onCancelAiRecognition = { viewModel.cancelAiRecognition() },
            onClearAiRecognition = { viewModel.clearAiRecognition() },
            onAcknowledgeAiPrivacy = { viewModel.acknowledgeAiPrivacy() },
            onToggleAiCandidate = { id -> viewModel.toggleAiCandidateSelected(id) },
            onToggleSelectAllAiCandidates = { viewModel.toggleSelectAllAiCandidates() },
            onEditAiCandidate = { id, draft ->
                viewModel.updateAiCandidate(id, draft) { msg -> ToastManager.show(msg) }
            },
            onApplySelectedAiCandidates = {},
            onNavigateToAiSettings = {
                viewModel.clearAiRecognition()
                editingEvent = null
                AiAssistantPendingRequest.requestOpenSettings()
                onNavigate(Destination.AiAssistant)
            }
        )
    }

    icsPreviewExams?.let { exams ->
        IcsExamPreviewBottomSheet(
            exams = exams,
            onDismiss = { icsPreviewExams = null },
            onImport = { selectedExams ->
                viewModel.batchAddEvents(selectedExams.map { it.toScheduleEvent() })
                ToastManager.show("成功导入 ${selectedExams.size} 项日程")
                icsPreviewExams = null
            }
        )
    }
}

private sealed interface TodayTimelineEntry {
    val startTime: String?
    val endTime: String?

    data class CourseEntry(val model: CourseDisplayModel) : TodayTimelineEntry {
        override val startTime: String? get() = model.startTime
        override val endTime: String? get() = model.endTime
    }

    data class EventEntry(val event: ScheduleEvent) : TodayTimelineEntry {
        override val startTime: String? get() = event.startTime
        override val endTime: String? get() = event.endTime
    }
}

@Composable
fun TodayContent(
    state: TodayUiState.Success,
    gridStyle: ScheduleGridStyle,
    isDark: Boolean,
    onToggleEvent: (ScheduleEvent) -> Unit,
    onDeleteEvent: (ScheduleEvent) -> Unit,
    onEditEvent: (ScheduleEvent) -> Unit,
    onOpenAddSheet: () -> Unit = {},
    onNavigate: (Destination) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentTime = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time }
    val bottomPadding = rememberBottomNavPadding(extraBottom = YouKeSpacing.lg)

    val todayIso = state.today.toString()
    val futureExams = remember(state.upcomingExams, todayIso) {
        state.upcomingExams.filter { it.type == "EXAM" && it.date > todayIso }
    }
    val futureMakeups = remember(state.upcomingMakeups) {
        state.upcomingMakeups.filter { it.type == "MAKEUP" }
    }
    val futureTodos = remember(state.upcomingTodos, todayIso) {
        state.upcomingTodos.filter {
            it.type == "DAILY" && it.date > todayIso && !it.isCompleted
        }
    }
    val allDayEvents = remember(state.events) {
        state.events.filter { it.startTime.isNullOrBlank() }
    }
    val timelineEntries = remember(state.courses, state.events) {
        buildList<TodayTimelineEntry> {
            state.courses.forEach { add(TodayTimelineEntry.CourseEntry(it)) }
            state.events.forEach { event ->
                if (!event.startTime.isNullOrBlank()) {
                    add(TodayTimelineEntry.EventEntry(event))
                }
            }
        }.sortedWith(
            compareBy<TodayTimelineEntry> { it.startTime ?: TIMELINE_TIME_SORT_KEY }
                .thenBy { it.endTime ?: TIMELINE_TIME_SORT_KEY }
        )
    }

    val targetTimelineIndex = remember(timelineEntries, currentTime) {
        val firstActiveIndex = timelineEntries.indexOfFirst { entry ->
            try {
                LocalTime.parse(entry.endTime ?: DEFAULT_TIME_ZERO) >= currentTime
            } catch (e: Exception) {
                true
            }
        }

        if (firstActiveIndex == -1) {
            (timelineEntries.size - 1).coerceAtLeast(0)
        } else {
            firstActiveIndex
        }
    }

    val nextUnfinishedIndex = remember(timelineEntries, currentTime) {
        timelineEntries.indexOfFirst { entry ->
            val endParsed = runCatching { LocalTime.parse(entry.endTime ?: DEFAULT_TIME_ZERO) }.getOrNull()
            val startParsed = runCatching { LocalTime.parse(entry.startTime ?: DEFAULT_TIME_ZERO) }.getOrNull()
            val isOngoing = startParsed != null && endParsed != null && currentTime >= startParsed && currentTime <= endParsed
            val isFinished = endParsed != null && endParsed < currentTime
            !isOngoing && !isFinished
        }
    }

    val initialFirstVisibleItemIndex = remember(
        targetTimelineIndex,
        timelineEntries.size,
        futureExams.size,
        futureMakeups.size,
        futureTodos.size,
        allDayEvents.size
    ) {
        if (timelineEntries.isEmpty()) {
            0
        } else {
            val examItemCount = if (futureExams.isNotEmpty()) 1 else 0
            val makeupItemCount = if (futureMakeups.isNotEmpty()) 1 else 0
            val todoItemCount = if (futureTodos.isNotEmpty()) 1 else 0
            val allDayItemCount = if (allDayEvents.isNotEmpty()) 1 else 0
            val headerCount = 1
            examItemCount + makeupItemCount + todoItemCount + allDayItemCount +
                headerCount + targetTimelineIndex
        }
    }

    val scrollState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialFirstVisibleItemIndex
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = YouKeSpacing.pageHorizontal)
    ) {
        val weekDays = stringArrayResource(Res.array.week_days_full_names)

        val year = state.today.year.toString()
        val month = state.today.month.number.toString()
        val day = state.today.day.toString()

        val formattedDate = stringResource(Res.string.date_format_year_month_day, year, month, day)

        val dateStr = remember(state.today, weekDays, formattedDate) {
            val weekDayName = weekDays.getOrNull(state.today.dayOfWeek.isoDayNumber - 1).orEmpty()
            "$formattedDate $weekDayName"
        }

        val subTitle = when (state.status) {
            TodayStatus.NoSemesterConfig -> stringResource(Res.string.title_semester_not_set)

            TodayStatus.Vacation -> {
                val days = if (state.startDate != null) {
                    state.today.daysUntil(state.startDate).toString()
                } else DEFAULT_DAYS_ZERO
                stringResource(Res.string.title_vacation_until_start, days)
            }

            TodayStatus.SemesterEnded -> {
                val overdueDays = if (state.startDate != null) {
                    val targetDayOfWeek = DayOfWeek(state.firstDayOfWeek)
                    val daysShift = (state.startDate.dayOfWeek.ordinal - targetDayOfWeek.ordinal + 7) % 7
                    val firstWeekStart = LocalDate.fromEpochDays(state.startDate.toEpochDays() - daysShift)

                    val semesterEndDate = LocalDate.fromEpochDays(
                        firstWeekStart.toEpochDays() + (state.totalWeeks * 7) - 1
                    )
                    semesterEndDate.daysUntil(state.today).coerceAtLeast(DEFAULT_OVERDUE_DAYS)
                } else {
                    DEFAULT_OVERDUE_DAYS
                }
                stringResource(Res.string.status_semester_ended, overdueDays)
            }

            TodayStatus.Normal -> stringResource(Res.string.title_current_week, state.weekIndex.toString())
        }

        val summaryLine = remember(state.courses.size, state.events.size, allDayEvents.size) {
            val courseCount = state.courses.size
            val eventCount = state.events.size
            when {
                courseCount > 0 && eventCount > 0 -> "今日 $courseCount 节课 · $eventCount 项日程"
                courseCount > 0 -> "今日共有 $courseCount 节课程"
                eventCount > 0 -> "今日共有 $eventCount 项日程安排"
                else -> "今日暂无课程与日程"
            }
        }

        val statusBadgeBg = if (state.status == TodayStatus.NoSemesterConfig) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        }
        val statusBadgeFg = if (state.status == TodayStatus.NoSemesterConfig) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.primary
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(YouKeRadius.cardLarge),
            tonalElevation = YouKeElevation.none,
            shadowElevation = YouKeElevation.none,
            border = BorderStroke(
                width = YouKeStroke.hairline,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = YouKeSpacing.xs, bottom = YouKeSpacing.md)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = YouKeSpacing.lg, vertical = YouKeSpacing.md),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                ) {
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusBadge(
                        text = subTitle,
                        containerColor = statusBadgeBg,
                        contentColor = statusBadgeFg
                    )
                }
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val hasContent = futureExams.isNotEmpty() ||
            futureMakeups.isNotEmpty() ||
            futureTodos.isNotEmpty() ||
            allDayEvents.isNotEmpty() ||
            timelineEntries.isNotEmpty()

        if (!hasContent) {
            EmptyStateView(
                status = state.status,
                subTitle = subTitle,
                onOpenAddSheet = onOpenAddSheet,
                onNavigateToSettings = { onNavigate(Destination.Settings) },
                onNavigateToImport = { onNavigate(Destination.CourseTableConversion) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = bottomPadding)
            )
        } else {
            LazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
            ) {
                if (futureExams.isNotEmpty()) {
                    item {
                        UpcomingExamsSection(
                            today = state.today,
                            exams = futureExams,
                            onEdit = onEditEvent,
                            onDelete = onDeleteEvent
                        )
                    }
                }

                if (futureMakeups.isNotEmpty()) {
                    item {
                        UpcomingMakeupsSection(
                            today = state.today,
                            makeups = futureMakeups,
                            onEdit = onEditEvent,
                            onDelete = onDeleteEvent
                        )
                    }
                }

                if (futureTodos.isNotEmpty()) {
                    item {
                        UpcomingTodosSection(
                            today = state.today,
                            todos = futureTodos,
                            onToggle = onToggleEvent,
                            onEdit = onEditEvent,
                            onDelete = onDeleteEvent
                        )
                    }
                }

                if (allDayEvents.isNotEmpty()) {
                    item {
                        AllDayEventsSection(
                            events = allDayEvents,
                            onToggle = onToggleEvent,
                            onEdit = onEditEvent
                        )
                    }
                }

                if (timelineEntries.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "今日时间线",
                            trailing = {
                                Text(
                                    text = "${timelineEntries.size} 项",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
                    itemsIndexed(timelineEntries) { index, entry ->
                        val isFirst = index == 0
                        val isLast = index == timelineEntries.lastIndex
                        val isNextUpcoming = index == nextUnfinishedIndex
                        when (entry) {
                            is TodayTimelineEntry.CourseEntry -> {
                                CourseTimelineItem(
                                    model = entry.model,
                                    gridStyle = gridStyle,
                                    isDark = isDark,
                                    currentTime = currentTime,
                                    isNextUpcoming = isNextUpcoming,
                                    isFirst = isFirst,
                                    isLast = isLast
                                )
                            }

                            is TodayTimelineEntry.EventEntry -> {
                                ScheduleEventTimelineItem(
                                    event = entry.event,
                                    currentTime = currentTime,
                                    isNextUpcoming = isNextUpcoming,
                                    isFirst = isFirst,
                                    isLast = isLast,
                                    onToggle = { onToggleEvent(entry.event) },
                                    onEdit = { onEditEvent(entry.event) }
                                )
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AllDayEventsSection(
    events: List<ScheduleEvent>,
    onToggle: (ScheduleEvent) -> Unit,
    onEdit: (ScheduleEvent) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = "全天事项",
            trailing = {
                Text(
                    text = "${events.size} 项",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
        events.forEach { event ->
            ScheduleEventItem(
                event = event,
                onToggle = { onToggle(event) },
                onEdit = { onEdit(event) }
            )
        }
    }
}

private enum class TimelineNodeState {
    FINISHED,
    ONGOING,
    NEXT_UPCOMING,
    UPCOMING
}

@Composable
private fun TimelineRowShell(
    startTime: String?,
    endTime: String?,
    nodeState: TimelineNodeState,
    isDimmed: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    content: @Composable RowScope.() -> Unit
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .graphicsLayer(alpha = if (isDimmed) 0.52f else 1f)
    ) {
        Column(
            modifier = Modifier
                .width(52.dp)
                .padding(top = 10.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = startTime ?: EMPTY_TIME_PLACEHOLDER,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontFeatureSettings = "tnum",
                    textDecoration = if (nodeState == TimelineNodeState.FINISHED) TextDecoration.LineThrough else null
                ),
                fontWeight = FontWeight.SemiBold,
                color = if (nodeState == TimelineNodeState.ONGOING) {
                    primaryColor
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            if (!endTime.isNullOrBlank()) {
                Text(
                    text = endTime,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box(
            modifier = Modifier
                .width(22.dp)
                .fillMaxHeight()
                .drawBehind {
                    val centerX = size.width / 2f
                    val dotCenterY = 20.dp.toPx().coerceAtMost(size.height / 2f)
                    val strokeW = 1.dp.toPx()
                    val gap = 6.dp.toPx()

                    if (!isFirst) {
                        drawLine(
                            color = lineColor,
                            start = Offset(centerX, 0f),
                            end = Offset(centerX, (dotCenterY - gap).coerceAtLeast(0f)),
                            strokeWidth = strokeW
                        )
                    }
                    if (!isLast) {
                        drawLine(
                            color = lineColor,
                            start = Offset(centerX, (dotCenterY + gap).coerceAtMost(size.height)),
                            end = Offset(centerX, size.height),
                            strokeWidth = strokeW
                        )
                    }

                    when (nodeState) {
                        TimelineNodeState.ONGOING -> {
                            drawCircle(
                                color = primaryColor,
                                radius = 4.5.dp.toPx(),
                                center = Offset(centerX, dotCenterY)
                            )
                        }
                        TimelineNodeState.NEXT_UPCOMING -> {
                            drawCircle(
                                color = primaryColor.copy(alpha = 0.78f),
                                radius = 3.5.dp.toPx(),
                                center = Offset(centerX, dotCenterY)
                            )
                        }
                        TimelineNodeState.FINISHED -> {
                            drawCircle(
                                color = lineColor,
                                radius = 3.dp.toPx(),
                                center = Offset(centerX, dotCenterY)
                            )
                        }
                        TimelineNodeState.UPCOMING -> {
                            drawCircle(
                                color = surfaceColor,
                                radius = 3.5.dp.toPx(),
                                center = Offset(centerX, dotCenterY)
                            )
                            drawCircle(
                                color = outlineColor,
                                radius = 3.5.dp.toPx(),
                                center = Offset(centerX, dotCenterY),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                }
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 2.dp),
            content = content
        )
    }
}

@Composable
fun CourseTimelineItem(
    model: CourseDisplayModel,
    gridStyle: ScheduleGridStyle,
    isDark: Boolean,
    currentTime: LocalTime = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time },
    isNextUpcoming: Boolean = false,
    isFirst: Boolean = false,
    isLast: Boolean = false
) {
    val startParsed = remember(model.startTime) {
        runCatching { LocalTime.parse(model.startTime ?: "") }.getOrNull()
    }
    val endParsed = remember(model.endTime) {
        runCatching { LocalTime.parse(model.endTime ?: "") }.getOrNull()
    }
    val isFinished = endParsed != null && endParsed < currentTime
    val isOngoing = startParsed != null && endParsed != null &&
        currentTime >= startParsed && currentTime <= endParsed

    val nodeState = when {
        isOngoing -> TimelineNodeState.ONGOING
        isFinished -> TimelineNodeState.FINISHED
        isNextUpcoming -> TimelineNodeState.NEXT_UPCOMING
        else -> TimelineNodeState.UPCOMING
    }

    val colorPair = gridStyle.courseColorMaps.getOrElse(model.course.colorInt) {
        ScheduleGridStyle.DEFAULT_COLOR_MAPS[0]
    }
    val themeColor = if (isDark) colorPair.dark else colorPair.light
    val cardBackground = themeColor
        .copy(alpha = if (isDark) 0.13f else 0.09f)
        .compositeOver(MaterialTheme.colorScheme.surfaceContainerLow)

    val metaText = remember(model.course.position, model.course.teacher, model.course.credit) {
        buildList {
            if (model.course.position.isNotBlank()) add(model.course.position)
            if (model.course.teacher.isNotBlank()) add(model.course.teacher)
            val credit = model.course.credit
            if (credit != null && credit > 0f) {
                val creditValStr = if (credit % 1f == 0f) credit.toInt().toString() else credit.toString()
                add("${creditValStr}学分")
            }
        }.joinToString(" · ")
    }

    TimelineRowShell(
        startTime = model.startTime,
        endTime = model.endTime,
        nodeState = nodeState,
        isDimmed = isFinished,
        isFirst = isFirst,
        isLast = isLast
    ) {
        Column(modifier = Modifier.weight(1f)) {
            val cardShape = RoundedCornerShape(YouKeRadius.cardLarge)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = cardShape,
                colors = CardDefaults.cardColors(
                    containerColor = cardBackground,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = YouKeElevation.none),
                border = if (isOngoing) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                } else {
                    BorderStroke(
                        YouKeStroke.hairline,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
                    )
                }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(themeColor)
                        )
                        Text(
                            text = model.course.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                textDecoration = if (isFinished) TextDecoration.LineThrough else null
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isOngoing) {
                            StatusBadge(
                                text = "上课中",
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        } else if (isNextUpcoming) {
                            StatusBadge(
                                text = "下一节",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (metaText.isNotBlank()) {
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            model.course.remark?.takeIf { it.isNotBlank() }?.let { remark ->
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp, start = 4.dp)
                        .fillMaxWidth()
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(YouKeRadius.control)
                        )
                        .padding(10.dp)
                ) {
                    Column {
                        Text(
                            text = stringResource(Res.string.label_remark),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = remark,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStateView(
    status: TodayStatus,
    subTitle: String,
    onOpenAddSheet: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToImport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val calendarIcon = vectorResource(Res.drawable.calendar_today_24px)
    val sparkleIcon = vectorResource(Res.drawable.auto_awesome_24px)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when (status) {
            TodayStatus.NoSemesterConfig -> {
                StatusPlaceholder(
                    icon = calendarIcon,
                    title = stringResource(Res.string.title_semester_not_set),
                    message = stringResource(Res.string.status_semester_not_set_desc),
                    primaryActionLabel = stringResource(Res.string.action_go_to_settings),
                    onPrimaryAction = onNavigateToSettings,
                    secondaryActionLabel = stringResource(Res.string.action_import_schedule),
                    onSecondaryAction = onNavigateToImport
                )
            }
            TodayStatus.Vacation,
            TodayStatus.SemesterEnded -> {
                StatusPlaceholder(
                    icon = calendarIcon,
                    title = subTitle,
                    message = stringResource(Res.string.text_no_courses_today),
                    primaryActionLabel = "添加日程",
                    onPrimaryAction = onOpenAddSheet,
                    secondaryActionLabel = stringResource(Res.string.action_go_to_settings),
                    onSecondaryAction = onNavigateToSettings
                )
            }
            TodayStatus.Normal -> {
                StatusPlaceholder(
                    icon = sparkleIcon,
                    title = stringResource(Res.string.text_no_courses_today),
                    message = "今天暂无课程与待办，适合自主安排学习或添加一条日程",
                    primaryActionLabel = "添加日程",
                    onPrimaryAction = onOpenAddSheet,
                    secondaryActionLabel = stringResource(Res.string.action_import_schedule),
                    onSecondaryAction = onNavigateToImport
                )
            }
        }
    }
}

@Composable
private fun UpcomingTodosSection(
    today: LocalDate,
    todos: List<ScheduleEvent>,
    onToggle: (ScheduleEvent) -> Unit,
    onEdit: (ScheduleEvent) -> Unit,
    onDelete: (ScheduleEvent) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = "近期待办",
            trailing = {
                Text(
                    text = "${todos.size} 项",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )

        todos.forEach { todo ->
            val days = try {
                today.daysUntil(LocalDate.parse(todo.date))
            } catch (e: Exception) { 0 }

            EventCardShell(
                onClick = { onEdit(todo) }
            ) {
                CompactCheckbox(
                    checked = todo.isCompleted,
                    onCheckedChange = { onToggle(todo) }
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = todo.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                textDecoration = if (todo.isCompleted) TextDecoration.LineThrough else null
                            ),
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = countdownLabel(days),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (days <= 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val meta = todo.shortDateMeta()
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                DeleteAction { onDelete(todo) }
            }
        }
    }
}

private fun formatShortDate(dateIso: String): String = runCatching {
    val date = LocalDate.parse(dateIso)
    val month = date.month.number.toString().padStart(2, '0')
    val day = date.day.toString().padStart(2, '0')
    "$month.$day"
}.getOrDefault(dateIso)

@Composable
private fun UpcomingMakeupsSection(
    today: LocalDate,
    makeups: List<ScheduleEvent>,
    onEdit: (ScheduleEvent) -> Unit,
    onDelete: (ScheduleEvent) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = "待上补课",
            trailing = {
                Text(
                    text = "${makeups.size} 节",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )

        makeups.forEach { makeup ->
            val days = try {
                today.daysUntil(LocalDate.parse(makeup.date))
            } catch (e: Exception) { 0 }
            val accent = eventAccentColor("MAKEUP")

            EventCardShell(
                onClick = { onEdit(makeup) }
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = makeup.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StatusBadge(
                            text = countdownLabel(days),
                            containerColor = accent.copy(alpha = 0.09f),
                            contentColor = accent
                        )
                    }
                    val metaText = listOfNotNull("补课", makeup.shortDateMeta().takeIf { it.isNotBlank() })
                        .joinToString(" · ")
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                DeleteAction { onDelete(makeup) }
            }
        }
    }
}

@Composable
fun UpcomingExamsSection(
    today: LocalDate,
    exams: List<ScheduleEvent>,
    onEdit: (ScheduleEvent) -> Unit,
    onDelete: (ScheduleEvent) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = "考试倒计时",
            trailing = {
                Text(
                    text = "${exams.size} 场",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )

        exams.forEach { exam ->
            val days = try {
                today.daysUntil(LocalDate.parse(exam.date))
            } catch (e: Exception) { 0 }
            val accent = eventAccentColor("EXAM")

            EventCardShell(
                onClick = { onEdit(exam) }
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = exam.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StatusBadge(
                            text = countdownLabel(days),
                            containerColor = accent.copy(alpha = 0.09f),
                            contentColor = accent
                        )
                    }
                    val metaText = listOfNotNull("考试", exam.shortDateMeta().takeIf { it.isNotBlank() })
                        .joinToString(" · ")
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                DeleteAction { onDelete(exam) }
            }
        }
    }
}

@Composable
fun ScheduleEventItem(
    event: ScheduleEvent,
    onToggle: () -> Unit,
    onEdit: () -> Unit
) {
    val isDaily = event.type == "DAILY"
    val meta = event.shortDateMeta()
    val accent = eventAccentColor(event.type)

    EventCardShell(
        onClick = onEdit,
        modifier = Modifier.graphicsLayer(alpha = if (event.isCompleted) 0.52f else 1f)
    ) {
        if (isDaily) {
            CompactCheckbox(
                checked = event.isCompleted,
                onCheckedChange = onToggle
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        textDecoration = if (event.isCompleted) TextDecoration.LineThrough else null
                    ),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(
                    text = eventTypeBadgeLabel(event.type),
                    containerColor = accent.copy(alpha = 0.09f),
                    contentColor = accent
                )
            }

            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ScheduleEventTimelineItem(
    event: ScheduleEvent,
    currentTime: LocalTime = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time },
    isNextUpcoming: Boolean = false,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    onToggle: () -> Unit,
    onEdit: () -> Unit
) {
    val isDaily = event.type == "DAILY"
    val accent = eventAccentColor(event.type)
    val startParsed = remember(event.startTime) {
        runCatching { LocalTime.parse(event.startTime ?: "") }.getOrNull()
    }
    val endParsed = remember(event.endTime) {
        runCatching { LocalTime.parse(event.endTime ?: "") }.getOrNull()
    }
    val isTimePassed = endParsed != null && endParsed < currentTime
    val isOngoing = !event.isCompleted && startParsed != null && endParsed != null &&
        currentTime >= startParsed && currentTime <= endParsed
    val isFinished = event.isCompleted || isTimePassed

    val nodeState = when {
        isOngoing -> TimelineNodeState.ONGOING
        isFinished -> TimelineNodeState.FINISHED
        isNextUpcoming -> TimelineNodeState.NEXT_UPCOMING
        else -> TimelineNodeState.UPCOMING
    }

    val meta = listOfNotNull(
        event.location?.takeIf { it.isNotBlank() },
        event.teacher?.takeIf { it.isNotBlank() },
        event.detail?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    TimelineRowShell(
        startTime = event.startTime,
        endTime = event.endTime,
        nodeState = nodeState,
        isDimmed = isFinished,
        isFirst = isFirst,
        isLast = isLast
    ) {
        EventCardShell(
            onClick = onEdit,
            modifier = Modifier.weight(1f)
        ) {
            if (isDaily) {
                CompactCheckbox(
                    checked = event.isCompleted,
                    onCheckedChange = onToggle
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            textDecoration = if (isFinished) TextDecoration.LineThrough else null
                        ),
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadge(
                        text = eventTypeBadgeLabel(event.type),
                        containerColor = accent.copy(alpha = 0.09f),
                        contentColor = accent
                    )
                }

                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private enum class EventTimeField { START, END }

private fun formatTimeOfDay(hour: Int, minute: Int): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

private fun parseTimeOfDay(value: String): Pair<Int, Int>? {
    val parts = value.split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour to minute
}

/**
 * 将考试导入数据转换为日程事件；课表 ID 与主键由 ViewModel 批量写入时补全。
 */
fun ExamImportItem.toScheduleEvent(courseTableId: String = ""): ScheduleEvent = ScheduleEvent(
    id = "",
    courseTableId = courseTableId,
    title = courseName,
    type = "EXAM",
    date = date,
    startTime = startTime,
    endTime = endTime,
    location = listOfNotNull(campus, location)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { null },
    detail = note?.takeIf { it.isNotBlank() },
    teacher = teacher?.takeIf { it.isNotBlank() }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddScheduleEventBottomSheet(
    defaultDate: String,
    initialEvent: ScheduleEvent? = null,
    draft: DraftState? = null,
    onDraftChange: (DraftState) -> Unit = {},
    onDismiss: () -> Unit,
    onImportIcs: () -> Unit,
    onConfirm: (title: String, type: String, date: String, startTime: String?, endTime: String?, location: String?, detail: String?, teacher: String?) -> Unit,
    onUpdate: (ScheduleEvent) -> Unit = {},
    onDelete: (ScheduleEvent) -> Unit = {},
    semesterStartDate: LocalDate? = null,
    currentWeek: Int? = null,
    aiAvailability: AiAvailabilityState = AiAvailabilityState(),
    aiRecognitionState: AiRecognitionState = AiRecognitionState.Idle,
    onRecognizeWithAi: (String) -> Unit = {},
    onCancelAiRecognition: () -> Unit = {},
    onClearAiRecognition: () -> Unit = {},
    onAcknowledgeAiPrivacy: () -> Unit = {},
    onToggleAiCandidate: (String) -> Unit = {},
    onToggleSelectAllAiCandidates: () -> Unit = {},
    onEditAiCandidate: (String, AiEventEditDraft) -> Unit = { _, _ -> },
    onApplySelectedAiCandidates: () -> Unit = {},
    onDismissEventCandidates: () -> Unit = {},
    onToggleCourseChange: (String) -> Unit = {},
    onToggleSelectAllCourseChanges: () -> Unit = {},
    onEditCourseChange: (String, AiParsedCourseChange) -> Unit = { _, _ -> },
    onApplySelectedCourseChanges: () -> Unit = {},
    onDismissCourseChanges: () -> Unit = {},
    onNavigateToAiSettings: (DraftState) -> Unit = {}
) {
    val sheetConfig = remember(initialEvent) {
        resolveScheduleEventSheetConfig(initialEvent)
    }
    val isEditing = sheetConfig.isEditing
    val initialDate = remember(defaultDate, initialEvent) {
        runCatching {
            LocalDate.parse(initialEvent?.date?.takeIf { it.isNotBlank() } ?: defaultDate)
        }.getOrElse {
            Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        }
    }
    var workingDraft by remember(initialEvent) {
        mutableStateOf(
            initialEvent?.toDraftState(fallbackDate = initialDate.toString())
                ?: draft
                ?: DraftState(date = initialDate.toString())
        )
    }
    val selectedDate = remember(workingDraft.date) {
        runCatching { LocalDate.parse(workingDraft.date) }.getOrElse { initialDate }
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var timePickerTarget by remember { mutableStateOf<EventTimeField?>(null) }
    var showAiPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember(initialEvent) { mutableStateOf(false) }
    var editingAiCandidate by remember { mutableStateOf<AiScheduleCandidate?>(null) }
    var editingCourseChange by remember { mutableStateOf<CourseChangePreviewItem?>(null) }
    val smartSource = workingDraft.smartInput.ifBlank { workingDraft.title }
    val smartResult = remember(smartSource, semesterStartDate, currentWeek, sheetConfig.showSmartSuggestion) {
        if (!sheetConfig.showSmartSuggestion) {
            null
        } else {
            smartSource.takeIf { it.isNotBlank() }?.let {
                SmartScheduleParser.parse(
                    it,
                    semesterStartDate = semesterStartDate,
                    currentWeek = currentWeek
                )
            }
        }
    }

    DisposableEffect(isEditing) {
        onDispose {
            if (!isEditing) {
                onCancelAiRecognition()
            }
        }
    }

    fun updateDraft(transform: (DraftState) -> DraftState) {
        val updated = transform(workingDraft)
        workingDraft = updated
        if (!isEditing) onDraftChange(updated)
    }

    val weekDays = stringArrayResource(Res.array.week_days_full_names)
    val formattedDate = stringResource(
        Res.string.date_format_year_month_day,
        selectedDate.year.toString(),
        selectedDate.month.number.toString(),
        selectedDate.day.toString()
    )
    val weekDayName = weekDays.getOrNull(selectedDate.dayOfWeek.isoDayNumber - 1).orEmpty()
    val dateDisplay = "$formattedDate $weekDayName"

    val timeRangeInvalid = !workingDraft.isAllDay &&
        workingDraft.startTime.isNotBlank() &&
        workingDraft.endTime.isNotBlank() &&
        workingDraft.endTime <= workingDraft.startTime

    val typeOptions = remember {
        listOf(
            "DAILY" to "每日日程",
            "EXAM" to "考试日程",
            "MAKEUP" to "自定义补课"
        )
    }

    val submitEvent: () -> Unit = {
        val base = initialEvent
        if (base != null) {
            onUpdate(
                buildUpdatedScheduleEvent(
                    baseEvent = base,
                    draft = workingDraft,
                    resolvedDate = selectedDate.toString()
                )
            )
        } else {
            val formStartTime = if (workingDraft.isAllDay) null else workingDraft.startTime.takeIf { it.isNotBlank() }
            val formEndTime = if (workingDraft.isAllDay) null else workingDraft.endTime.takeIf { it.isNotBlank() }
            val formLocation = workingDraft.location.takeIf { it.isNotBlank() }
            val formDetail = workingDraft.detail.takeIf { it.isNotBlank() }
            val formTeacher = workingDraft.teacher.takeIf { it.isNotBlank() }
            onConfirm(
                workingDraft.title.trim(),
                workingDraft.type,
                selectedDate.toString(),
                formStartTime,
                formEndTime,
                formLocation,
                formDetail,
                formTeacher
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp, bottom = if (isEditing) 12.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (isEditing) 14.dp else 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = sheetConfig.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (sheetConfig.showTypeBadge) {
                            val badgeAccent = eventAccentColor(workingDraft.type)
                            StatusBadge(
                                text = sheetConfig.typeBadgeLabel,
                                containerColor = badgeAccent.copy(alpha = 0.10f),
                                contentColor = badgeAccent
                            )
                        }
                    }
                    if (sheetConfig.showClearDraftAction) {
                        TextButton(
                            onClick = {
                                onClearAiRecognition()
                                updateDraft { DraftState(date = initialDate.toString()) }
                            },
                            enabled = workingDraft.hasInput || aiRecognitionState !is AiRecognitionState.Idle
                        ) {
                            Text("清空重填")
                        }
                    }
                    if (sheetConfig.showCloseButton) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                painter = painterResource(Res.drawable.close_24px),
                                contentDescription = "关闭"
                            )
                        }
                    }
                }

                if (sheetConfig.showAiInputSection) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(YouKeRadius.card),
                        border = BorderStroke(
                            width = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = workingDraft.smartInput,
                                onValueChange = { value -> updateDraft { it.copy(smartInput = value) } },
                                placeholder = { Text("试试：明天下午五点去教三 206 上课") },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(Res.drawable.auto_awesome_24px),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (workingDraft.smartInput.isNotEmpty()) {
                                        IconButton(onClick = { updateDraft { it.copy(smartInput = "") } }) {
                                            Icon(
                                                painter = painterResource(Res.drawable.close_24px),
                                                contentDescription = "清除智能输入",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                singleLine = false,
                                maxLines = 3,
                                shape = RoundedCornerShape(YouKeRadius.control),
                                modifier = Modifier.fillMaxWidth()
                            )

                            AiInputActionRow(
                                aiAvailability = aiAvailability,
                                aiRecognitionState = aiRecognitionState,
                                hasInputText = smartSource.isNotBlank(),
                                onRecognizeClick = {
                                    if (!aiAvailability.privacyAcknowledged) {
                                        showAiPrivacyDialog = true
                                    } else {
                                        onRecognizeWithAi(smartSource)
                                    }
                                },
                                onCancelClick = onCancelAiRecognition,
                                onConfigureAiClick = { onNavigateToAiSettings(workingDraft) }
                            )
                        }
                    }

                    when (val aiState = aiRecognitionState) {
                        is AiRecognitionState.Error -> {
                            AiRecognitionErrorCard(
                                message = aiState.message,
                                showConfigureAction = !aiAvailability.isReady,
                                onRetry = {
                                    if (smartSource.isNotBlank()) {
                                        onRecognizeWithAi(smartSource)
                                    }
                                },
                                onConfigureAi = { onNavigateToAiSettings(workingDraft) },
                                onDismiss = onClearAiRecognition
                            )
                        }

                        is AiRecognitionState.Success -> {
                            val hasApplicableChanges = aiState.courseChanges.any { it.canApply }
                            val renderCourseChangesCard: @Composable () -> Unit = {
                                AiCourseChangeResultSection(
                                    courseChanges = aiState.courseChanges,
                                    selectedIds = aiState.selectedCourseChangeIds,
                                    onToggleChange = onToggleCourseChange,
                                    onEditChange = { item -> editingCourseChange = item },
                                    onToggleSelectAll = onToggleSelectAllCourseChanges,
                                    onApplySelected = onApplySelectedCourseChanges,
                                    onDismiss = onDismissCourseChanges
                                )
                            }
                            val renderEventsCard: @Composable () -> Unit = {
                                AiRecognitionResultSection(
                                    candidates = aiState.candidates,
                                    selectedIds = aiState.selectedIds,
                                    allowBatchSave = true,
                                    onToggleCandidate = onToggleAiCandidate,
                                    onEditCandidate = { cand -> editingAiCandidate = cand },
                                    onToggleSelectAll = onToggleSelectAllAiCandidates,
                                    onFillToForm = { candidate ->
                                        updateDraft { current ->
                                            current.copy(
                                                type = candidate.type,
                                                title = candidate.title,
                                                date = candidate.date.toString(),
                                                isAllDay = candidate.isAllDay,
                                                startTime = if (candidate.isAllDay) "" else candidate.startTime.orEmpty(),
                                                endTime = if (candidate.isAllDay) "" else candidate.endTime.orEmpty(),
                                                location = candidate.location.orEmpty(),
                                                teacher = candidate.teacher.orEmpty(),
                                                detail = candidate.detail.orEmpty(),
                                                smartInput = ""
                                            )
                                        }
                                        onDismissEventCandidates()
                                    },
                                    onApplySelected = onApplySelectedAiCandidates,
                                    onDismiss = onDismissEventCandidates
                                )
                            }
                            if (aiState.courseChanges.isNotEmpty() && hasApplicableChanges) {
                                renderCourseChangesCard()
                            }
                            if (aiState.candidates.isNotEmpty()) {
                                renderEventsCard()
                            }
                            if (aiState.courseChanges.isNotEmpty() && !hasApplicableChanges) {
                                renderCourseChangesCard()
                            }
                        }

                        AiRecognitionState.Idle,
                        AiRecognitionState.Loading -> Unit
                    }
                }

                smartResult?.takeIf { result ->
                    result.hasExplicitDate || result.startTime != null || result.location != null
                }?.let { result ->
                    SmartScheduleSuggestionCard(
                        result = result,
                        onApply = {
                            val parsedStart = result.startTime
                            updateDraft { current ->
                                // 用户已手动切换到“自定义补课”时，解析出的普通日程不得覆盖其选择。
                                val nextType = if (
                                    current.type == SmartScheduleParser.TYPE_MAKEUP &&
                                    result.type == SmartScheduleParser.TYPE_DAILY
                                ) {
                                    current.type
                                } else {
                                    result.type
                                }
                                current.copy(
                                    type = nextType,
                                    title = result.title,
                                    date = result.date.toString(),
                                    isAllDay = parsedStart.isNullOrBlank(),
                                    startTime = parsedStart.orEmpty(),
                                    endTime = if (parsedStart.isNullOrBlank()) "" else result.endTime.orEmpty(),
                                    location = result.location?.takeIf { it.isNotBlank() } ?: current.location,
                                    teacher = result.teacher?.takeIf { it.isNotBlank() } ?: current.teacher,
                                    detail = result.detail?.takeIf { it.isNotBlank() } ?: current.detail,
                                    smartInput = ""
                                )
                            }
                        }
                    )
                }

                if (sheetConfig.showQuickImportIcs) {
                    QuickImportCard(
                        title = "导入 .ics 日历文件",
                        subtitle = "离线日历导入兜底",
                        onClick = onImportIcs,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (sheetConfig.showTypeSelector) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        typeOptions.forEach { (type, label) ->
                            FilterChip(
                                selected = workingDraft.type == type,
                                onClick = { updateDraft { it.copy(type = type) } },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        textAlign = TextAlign.Center
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = workingDraft.title,
                    onValueChange = { value -> updateDraft { it.copy(title = value) } },
                    label = {
                        Text(
                            if (isEditing) {
                                when (workingDraft.type) {
                                    "EXAM" -> "考试科目"
                                    "MAKEUP" -> "补课名称"
                                    else -> "日程标题"
                                }
                            } else {
                                when (workingDraft.type) {
                                    "EXAM" -> "考试科目（如：高等数学期末）"
                                    "MAKEUP" -> "补课名称（如：物理实验）"
                                    else -> "日程标题（如：交作业/班会）"
                                }
                            }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedCard(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.calendar_today_24px),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "日期",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dateDisplay,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = if (isEditing) "修改" else "选择",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "全天事项",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        if (!isEditing) {
                            Text(
                                text = "开启后不设置具体时间",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                    Switch(
                        checked = workingDraft.isAllDay,
                        onCheckedChange = { checked -> updateDraft { it.copy(isAllDay = checked) } }
                    )
                }

                if (!workingDraft.isAllDay) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TimeFieldCard(
                            label = "开始时间",
                            value = workingDraft.startTime,
                            onClick = { timePickerTarget = EventTimeField.START },
                            onClear = { updateDraft { it.copy(startTime = "") } },
                            modifier = Modifier.weight(1f)
                        )
                        TimeFieldCard(
                            label = "结束时间",
                            value = workingDraft.endTime,
                            onClick = { timePickerTarget = EventTimeField.END },
                            onClear = { updateDraft { it.copy(endTime = "") } },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (timeRangeInvalid) {
                        Text(
                            text = "结束时间需晚于开始时间",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                OutlinedTextField(
                    value = workingDraft.location,
                    onValueChange = { value -> updateDraft { it.copy(location = value) } },
                    label = {
                        Text(
                            if (isEditing) {
                                if (workingDraft.type == "EXAM") "考场" else "地点/教室"
                            } else {
                                if (workingDraft.type == "EXAM") "考场（如：主楼A101）" else "地点/教室"
                            }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (workingDraft.type == "MAKEUP" || workingDraft.type == "EXAM" || workingDraft.teacher.isNotBlank()) {
                    OutlinedTextField(
                        value = workingDraft.teacher,
                        onValueChange = { value -> updateDraft { it.copy(teacher = value) } },
                        label = {
                            Text(
                                if (isEditing) {
                                    if (workingDraft.type == "EXAM") "任课 / 监考教师" else "任课教师"
                                } else {
                                    if (workingDraft.type == "EXAM") "任课 / 监考教师" else "任课教师（如：张老师）"
                                }
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = workingDraft.detail,
                    onValueChange = { value -> updateDraft { it.copy(detail = value) } },
                    label = { Text(if (workingDraft.type == "EXAM") "座位号 / 注意事项" else "备注 / 详情") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isEditing) {
                    Button(
                        onClick = submitEvent,
                        enabled = workingDraft.title.isNotBlank() && !timeRangeInvalid,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(
                            text = sheetConfig.primaryButtonText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (isEditing) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = submitEvent,
                        enabled = workingDraft.title.isNotBlank() && !timeRangeInvalid,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = sheetConfig.primaryButtonText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (sheetConfig.showCancelButton) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.action_cancel),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (sheetConfig.showDeleteButton) {
                            OutlinedButton(
                                onClick = { showDeleteConfirmDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.a11y_delete),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirmDialog && initialEvent != null) {
        val displayTitle = workingDraft.title.trim().ifBlank { initialEvent.title }
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            shape = RoundedCornerShape(YouKeRadius.dialog),
            title = {
                Text(
                    text = stringResource(Res.string.confirm_delete),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "确定要删除${sheetConfig.typeBadgeLabel}「$displayTitle」吗？删除后将无法恢复。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDelete(initialEvent)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(text = stringResource(Res.string.a11y_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(text = stringResource(Res.string.action_cancel))
                }
            }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = remember(selectedDate) {
                selectedDate.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val pickedDate = Instant.fromEpochMilliseconds(millis)
                                .toLocalDateTime(TimeZone.UTC)
                                .date
                            updateDraft { it.copy(date = pickedDate.toString()) }
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(Res.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                showModeToggle = false
            )
        }
    }

    val pickerTarget = timePickerTarget
    if (pickerTarget != null) {
        val currentValue = when (pickerTarget) {
            EventTimeField.START -> workingDraft.startTime
            EventTimeField.END -> workingDraft.endTime
        }
        val (initialHour, initialMinute) = remember(pickerTarget, currentValue) {
            parseTimeOfDay(currentValue) ?: when (pickerTarget) {
                EventTimeField.START -> 8 to 0
                EventTimeField.END -> 9 to 0
            }
        }
        val timePickerState = rememberTimePickerState(
            initialHour = initialHour,
            initialMinute = initialMinute,
            is24Hour = true
        )
        TimePickerDialog(
            onDismissRequest = { timePickerTarget = null },
            title = {
                Text(
                    text = if (pickerTarget == EventTimeField.START) "选择开始时间" else "选择结束时间",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = formatTimeOfDay(timePickerState.hour, timePickerState.minute)
                        when (pickerTarget) {
                            EventTimeField.START -> updateDraft { it.copy(startTime = picked) }
                            EventTimeField.END -> updateDraft { it.copy(endTime = picked) }
                        }
                        timePickerTarget = null
                    }
                ) {
                    Text(stringResource(Res.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { timePickerTarget = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            }
        ) {
            TimePicker(state = timePickerState)
        }
    }

    if (sheetConfig.showAiInputSection && showAiPrivacyDialog) {
        AiPrivacyNoticeDialog(
            onConfirm = {
                showAiPrivacyDialog = false
                onAcknowledgeAiPrivacy()
                if (smartSource.isNotBlank()) {
                    onRecognizeWithAi(smartSource)
                }
            },
            onDismiss = { showAiPrivacyDialog = false }
        )
    }

    if (sheetConfig.showAiInputSection) {
        editingAiCandidate?.let { candidate ->
            AiCandidateEditDialog(
                candidate = candidate,
                defaultDate = initialDate,
                onDismiss = { editingAiCandidate = null },
                onSave = { editedDraft ->
                    onEditAiCandidate(candidate.id, editedDraft)
                    editingAiCandidate = null
                }
            )
        }

        editingCourseChange?.let { item ->
            CourseChangeEditDialog(
                item = item,
                defaultDate = initialDate,
                onDismiss = { editingCourseChange = null },
                onSave = { editedChange ->
                    onEditCourseChange(item.id, editedChange)
                    editingCourseChange = null
                }
            )
        }
    }
}

@Composable
private fun AiInputActionRow(
    aiAvailability: AiAvailabilityState,
    aiRecognitionState: AiRecognitionState,
    hasInputText: Boolean,
    onRecognizeClick: () -> Unit,
    onCancelClick: () -> Unit,
    onConfigureAiClick: () -> Unit
) {
    val isLoading = aiRecognitionState is AiRecognitionState.Loading

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (aiAvailability.isReady) {
            val hintText = when {
                isLoading -> "正在调用 ${aiAvailability.modelName.ifBlank { "AI" }} 解析…"
                !hasInputText -> "输入或粘贴多条通知，可一次拆出多条日程"
                else -> "支持同时识别多条事项与跨周补课"
            }
            Text(
                text = hintText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isLoading) {
                TextButton(
                    onClick = onCancelClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("取消")
                }
            }
            FilledTonalButton(
                onClick = onRecognizeClick,
                enabled = hasInputText && !isLoading,
                shape = RoundedCornerShape(YouKeRadius.control),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("识别中…")
                } else {
                    Icon(
                        painter = painterResource(Res.drawable.auto_awesome_24px),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI 识别", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            val statusHint = when {
                aiAvailability.decryptionError -> "AI 密钥解密失败，需前往设置重新保存"
                !aiAvailability.isEnabled -> "未启用 AI，开启后可一次识别多条日程"
                else -> "AI 尚未配置密钥或接口，配置后即可使用"
            }
            Text(
                text = statusHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onConfigureAiClick,
                shape = RoundedCornerShape(YouKeRadius.control),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text("去配置 AI", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun AiPrivacyNoticeDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "AI 日程识别数据说明",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "点击确认后，会把当前输入的待识别文本、今天日期、学期周次基准、南邮标准节次作息以及当前课表的课程摘要（名称、教师、时间与地点，用于匹配调课/停课）发送给您配置的 AI 服务，绝不会上传学号、密码、成绩或已存个人日程。",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("同意并继续")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        }
    )
}

@Composable
private fun AiRecognitionErrorCard(
    message: String,
    showConfigureAction: Boolean,
    onRetry: () -> Unit,
    onConfigureAi: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "AI 识别未成功",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("关闭", color = MaterialTheme.colorScheme.onErrorContainer)
                }
                if (showConfigureAction) {
                    TextButton(onClick = onConfigureAi) {
                        Text("去配置 AI", color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                } else {
                    TextButton(onClick = onRetry) {
                        Text("重试", color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun AiCourseChangeResultSection(
    courseChanges: List<CourseChangePreviewItem>,
    selectedIds: Set<String>,
    onToggleChange: (String) -> Unit,
    onEditChange: (CourseChangePreviewItem) -> Unit,
    onToggleSelectAll: () -> Unit,
    onApplySelected: () -> Unit,
    onDismiss: () -> Unit
) {
    val applicableItems = courseChanges.filter { it.canApply }
    val hasApplicable = applicableItems.isNotEmpty()
    val selectedCount = applicableItems.count { it.id in selectedIds }
    val allSelected = applicableItems.isNotEmpty() && selectedCount == applicableItems.size
    var unapplicableExpanded by remember(courseChanges) { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasApplicable) {
                            "✨ 检测到 ${courseChanges.size} 项课程变更"
                        } else {
                            "有 ${courseChanges.size} 项变更暂未匹配到本地记录"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            hasApplicable -> "已勾选 $selectedCount / ${applicableItems.size} 项可应用变更，确认后更新本地课表"
                            courseChanges.all { it.change.action == CourseChangeAction.EXAM_CHANGE } ->
                                "未匹配到已导入考试；可点击编辑调整匹配条件，或直接填写下方日程表单"
                            else -> "未匹配到本地课表课程或已导入考试，可点击编辑调整或去课表确认"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!hasApplicable) {
                    TextButton(onClick = { unapplicableExpanded = !unapplicableExpanded }) {
                        Text(if (unapplicableExpanded) "收起" else "查看详情")
                    }
                } else if (applicableItems.size > 1) {
                    TextButton(onClick = onToggleSelectAll) {
                        Text(if (allSelected) "取消全选" else "全选")
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.close_24px),
                        contentDescription = "关闭课程变更识别结果",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (hasApplicable || unapplicableExpanded) {
                courseChanges.forEach { item ->
                    SharedCourseChangeItemCard(
                        item = item,
                        selected = item.canApply && item.id in selectedIds,
                        applied = false,
                        checkboxEnabled = item.canApply,
                        editEnabled = true,
                        onToggle = { onToggleChange(item.id) },
                        onEdit = { onEditChange(item) }
                    )
                }
            }

            if (hasApplicable) {
                Button(
                    onClick = onApplySelected,
                    enabled = selectedCount > 0,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = "确认应用变更 ($selectedCount)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun AiRecognitionResultSection(
    candidates: List<AiScheduleCandidate>,
    selectedIds: Set<String>,
    allowBatchSave: Boolean,
    onToggleCandidate: (String) -> Unit,
    onEditCandidate: (AiScheduleCandidate) -> Unit,
    onToggleSelectAll: () -> Unit,
    onFillToForm: (AiScheduleCandidate) -> Unit,
    onApplySelected: () -> Unit,
    onDismiss: () -> Unit
) {
    val applicableCandidates = candidates.filter { it.canApply }
    val selectedCount = applicableCandidates.count { it.id in selectedIds }
    val allSelected = applicableCandidates.isNotEmpty() && selectedCount == applicableCandidates.size

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "✨ AI 识别到 ${candidates.size} 条日程",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (allowBatchSave) {
                        Text(
                            text = "已勾选 $selectedCount / ${applicableCandidates.size} 条，可点编辑微调或直接批量填入",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "可点编辑调整预览项，或点击“填入表单”回填到当前编辑表单",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (allowBatchSave && applicableCandidates.size > 1) {
                    TextButton(onClick = onToggleSelectAll) {
                        Text(if (allSelected) "取消全选" else "全选")
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.close_24px),
                        contentDescription = "关闭 AI 识别结果",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            candidates.forEach { candidate ->
                SharedEventCandidateItemCard(
                    candidate = candidate,
                    selected = candidate.canApply && candidate.id in selectedIds,
                    applied = false,
                    showCheckbox = allowBatchSave,
                    checkboxEnabled = candidate.canApply,
                    editEnabled = true,
                    onToggle = { onToggleCandidate(candidate.id) },
                    onEdit = { onEditCandidate(candidate) },
                    onFillToForm = { onFillToForm(candidate) }
                )
            }

            if (allowBatchSave) {
                Button(
                    onClick = onApplySelected,
                    enabled = selectedCount > 0,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = "填入选中项（$selectedCount 条）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartScheduleSuggestionCard(
    result: SmartScheduleParser.ParseResult,
    onApply: () -> Unit
) {
    val typeLabel = when (result.type) {
        SmartScheduleParser.TYPE_EXAM -> "考试"
        SmartScheduleParser.TYPE_MAKEUP -> "补课"
        else -> "日程"
    }
    val dateLabel = buildString {
        append(result.date.month.number.toString().padStart(2, '0'))
        append("月")
        append(result.date.day.toString().padStart(2, '0'))
        append("日")
    }
    val parsedStart = result.startTime
    val timeLabel = when {
        parsedStart.isNullOrBlank() -> "全天"
        result.endTime.isNullOrBlank() -> parsedStart
        else -> "$parsedStart-${result.endTime}"
    }
    val detailLine = buildString {
        append(dateLabel)
        append(' ')
        append(timeLabel)
        result.location?.takeIf { it.isNotBlank() }?.let { location ->
            append(" · ")
            append(location)
        }
        result.teacher?.takeIf { it.isNotBlank() }?.let { teacher ->
            append(" · ")
            append(teacher)
        }
        result.detail?.takeIf { it.isNotBlank() }?.let { detail ->
            append(" · ")
            append(detail)
        }
        append(" · ")
        append(typeLabel)
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "💡 识别结果: ${result.title}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = detailLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onApply) {
                Text("一键填入")
            }
        }
    }
}

@Composable
private fun TimeFieldCard(
    label: String,
    value: String,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 10.dp, end = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value.ifBlank { "未设置" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.Medium,
                    color = if (value.isBlank()) {
                        MaterialTheme.colorScheme.outline
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1
                )
            }

            if (value.isNotBlank()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.close_24px),
                        contentDescription = "清除时间",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                }
            } else {
                Icon(
                    painter = painterResource(Res.drawable.update_24px),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(16.dp),
                    tint = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun QuickImportCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(YouKeRadius.button),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(Res.drawable.upload_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IcsExamPreviewBottomSheet(
    exams: List<ExamImportItem>,
    onDismiss: () -> Unit,
    onImport: (List<ExamImportItem>) -> Unit
) {
    var selectedIndices by remember(exams) {
        mutableStateOf(exams.indices.toSet())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "📄 导入 .ics 日历文件",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "已解析 ${exams.size} 项日程，确认后作为考试导入",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }

            ExamSelectionSection(
                exams = exams,
                selectedIndices = selectedIndices,
                onSelectionChange = { selectedIndices = it },
                title = "已解析 ${exams.size} 项日程"
            )

            Button(
                onClick = {
                    onImport(exams.filterIndexed { index, _ -> index in selectedIndices })
                },
                enabled = selectedIndices.isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = "导入选中的 ${selectedIndices.size} 项日程",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ExamSelectionSection(
    exams: List<ExamImportItem>,
    selectedIndices: Set<Int>,
    onSelectionChange: (Set<Int>) -> Unit,
    title: String,
    modifier: Modifier = Modifier
) {
    IndexedExamSelectionSection(
        indexedExams = exams.mapIndexed { index, exam -> index to exam },
        selectedIndices = selectedIndices,
        onSelectionChange = onSelectionChange,
        title = title,
        modifier = modifier
    )
}

@Composable
private fun IndexedExamSelectionSection(
    indexedExams: List<Pair<Int, ExamImportItem>>,
    selectedIndices: Set<Int>,
    onSelectionChange: (Set<Int>) -> Unit,
    title: String,
    modifier: Modifier = Modifier
) {
    val visibleIndices = remember(indexedExams) { indexedExams.map { it.first } }
    val visibleSelectedCount = visibleIndices.count { it in selectedIndices }
    val allSelected = indexedExams.isNotEmpty() && visibleSelectedCount == indexedExams.size

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "已选择 $visibleSelectedCount 项",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(
                onClick = {
                    val targetSet = visibleIndices.toSet()
                    onSelectionChange(
                        if (allSelected) selectedIndices - targetSet else selectedIndices + targetSet
                    )
                }
            ) {
                Text(if (allSelected) "取消全选" else "全选")
            }
        }

        indexedExams.forEach { (index, exam) ->
            ExamImportCard(
                exam = exam,
                selected = index in selectedIndices,
                onToggle = { checked ->
                    onSelectionChange(
                        if (checked) selectedIndices + index else selectedIndices - index
                    )
                }
            )
        }
    }
}

@Composable
private fun ExamImportCard(
    exam: ExamImportItem,
    selected: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    OutlinedCard(
        onClick = { onToggle(!selected) },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = onToggle
            )
            Spacer(modifier = Modifier.width(4.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = exam.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (exam.matchState == ExamMatchState.Unmatched) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "未在课表",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = exam.scheduleLine(),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
                exam.locationLine()?.let { locationText ->
                    Text(
                        text = locationText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                exam.teacher?.takeIf { it.isNotBlank() }?.let { teacher ->
                    Text(
                        text = "教师：$teacher",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                exam.metaLine()?.let { metaText ->
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                exam.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun ExamImportItem.scheduleLine(): String {
    val timeRange = when {
        startTime.isNullOrBlank() -> null
        endTime.isNullOrBlank() -> startTime
        else -> "$startTime - $endTime"
    }
    return listOfNotNull(date.takeIf { it.isNotBlank() }, timeRange).joinToString(" · ")
}

private fun ExamImportItem.locationLine(): String? =
    listOfNotNull(campus, location)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { null }

private fun ExamImportItem.metaLine(): String? =
    listOfNotNull(
        students?.let { "人数 $it" },
        college?.trim()?.takeIf { it.isNotEmpty() },
        courseCode?.trim()?.takeIf { it.isNotEmpty() }
    )
        .joinToString(" · ")
        .ifBlank { null }