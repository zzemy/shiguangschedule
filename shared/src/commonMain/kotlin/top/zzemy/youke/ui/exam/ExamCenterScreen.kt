package top.zzemy.youke.ui.exam

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import top.zzemy.youke.Destination
import top.zzemy.youke.ui.ai.AiAssistantPendingRequest
import top.zzemy.youke.data.api.exam.ExamDiff
import top.zzemy.youke.data.api.exam.ExamImportItem
import top.zzemy.youke.data.api.exam.ExamMatchState
import top.zzemy.youke.data.api.exam.GradeItem
import top.zzemy.youke.data.api.exam.GradeSemesterResult
import top.zzemy.youke.data.api.exam.JwglxtClassroom
import top.zzemy.youke.data.api.exam.JwglxtClassroomQuery
import top.zzemy.youke.data.api.exam.JwglxtClient
import top.zzemy.youke.data.api.exam.JwglxtScheduleEntry
import top.zzemy.youke.data.api.exam.isClassroomFavorite
import top.zzemy.youke.data.api.exam.semesterSortPair
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.repository.JwglxtSession
import top.zzemy.youke.ui.components.ErrorCard
import top.zzemy.youke.ui.components.LoadingPlaceholder
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.components.YouKeSnackbarHost
import top.zzemy.youke.ui.components.rememberBottomNavPadding
import top.zzemy.youke.ui.schedule.components.WeekSelectorBottomSheet
import top.zzemy.youke.ui.theme.YouKeElevation
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import top.zzemy.youke.ui.theme.YouKeStroke
import top.zzemy.youke.ui.today.AiAvailabilityState
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.arrow_drop_down_24px
import youke.shared.generated.resources.auto_awesome_24px
import youke.shared.generated.resources.award_star_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.close_24px
import youke.shared.generated.resources.content_copy_24px
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.edit_24px
import youke.shared.generated.resources.info_24px
import youke.shared.generated.resources.refresh_24px
import youke.shared.generated.resources.school_24px
import youke.shared.generated.resources.visibility_24px
import youke.shared.generated.resources.visibility_off_24px
import kotlin.math.abs
import kotlin.math.round
import kotlin.time.Instant

/**
 * 教务聚合页顶部分栏。
 */
private enum class JwglxtTab(
    val title: String
) {
    EXAM(title = "考试"),
    GRADE(title = "成绩"),
    SCHEDULE(title = "课表"),
    EMPTY_ROOM(title = "空教室")
}

private const val NJUPT_VPN_GUIDE_URL = "https://xxb.njupt.edu.cn/9076/list.htm"

/**
 * 独立「教务」一级页面（聚合考试、成绩、课表与空教室）。
 */
@OptIn(ExperimentalMaterial3Api::class)
/** 从其它页面跳转到教务页时，请求直接打开「课表」标签。 */
internal object ExamCenterPendingTabRequest {
    var openScheduleTab by mutableStateOf(false)
}

@Composable
fun ExamCenterScreen(
    onNavigate: (Destination) -> Unit = {},
    onBack: () -> Unit = {},
    viewModel: ExamCenterViewModel = koinViewModel()
) {
    val openVpnGuide: () -> Unit = remember(onNavigate) {
        { onNavigate(Destination.WebView(initialUrl = NJUPT_VPN_GUIDE_URL)) }
    }
    val openWebVpnLogin: () -> Unit = remember(onNavigate) {
        { onNavigate(Destination.JwglxtWebVpn) }
    }
    val state by viewModel.syncState.collectAsState()
    val aiAvailability by viewModel.aiAvailability.collectAsState()
    val gradeAnalysisState by viewModel.gradeAnalysisState.collectAsState()
    val savedClassCode by viewModel.njuptExamClassCode.collectAsState()
    val importedExams by viewModel.importedExams.collectAsState()
    val currentTeachingWeek by viewModel.currentTeachingWeek.collectAsState()
    val effectiveTimeSlots by viewModel.effectiveTimeSlots.collectAsState()
    val gridStyle by viewModel.gridStyle.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.syncStatusMessage) {
        val message = state.syncStatusMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearSyncStatusMessage()
        }
    }

    var selectedTabIndex by rememberSaveable { mutableStateOf(0) }
    val selectedTab = JwglxtTab.entries.getOrElse(selectedTabIndex) { JwglxtTab.EXAM }
    LaunchedEffect(ExamCenterPendingTabRequest.openScheduleTab) {
        if (ExamCenterPendingTabRequest.openScheduleTab) {
            ExamCenterPendingTabRequest.openScheduleTab = false
            selectedTabIndex = JwglxtTab.entries.indexOf(JwglxtTab.SCHEDULE)
        }
    }

    var selectedScheduleWeek by rememberSaveable { mutableStateOf(1) }
    var scheduleWeekInitialized by rememberSaveable { mutableStateOf(false) }
    var selectedGradeFilterIndex by rememberSaveable { mutableStateOf(0) }
    var showScheduleWeekPicker by rememberSaveable { mutableStateOf(false) }
    var showScheduleImportConfirm by rememberSaveable { mutableStateOf(false) }
    var selectedScheduleEntryForDetail by remember { mutableStateOf<JwglxtScheduleEntry?>(null) }
    var selectedClassroomForDetail by remember { mutableStateOf<JwglxtClassroom?>(null) }
    var showGradeAnalysisPrivacyDialog by rememberSaveable { mutableStateOf(false) }

    val selectedGradeFilter = GradeCourseTypeFilter.entries
        .getOrElse(selectedGradeFilterIndex) { GradeCourseTypeFilter.ALL }
    val filteredGrades = remember(state.grades, selectedGradeFilter) {
        state.grades.filter { selectedGradeFilter.matches(it.courseType) }
    }

    val classroomBuildingOptions = remember(state.allCampusClassrooms) {
        aggregateClassroomBuildings(state.allCampusClassrooms)
    }
    val classroomCategoryOptions = remember(state.allCampusClassrooms) {
        aggregateClassroomCategories(state.allCampusClassrooms)
    }
    val classroomBorrowableCount = remember(state.classrooms) {
        state.classrooms.count { it.borrowable }
    }

    LaunchedEffect(currentTeachingWeek) {
        if (!scheduleWeekInitialized && currentTeachingWeek != null) {
            selectedScheduleWeek = currentTeachingWeek!!
            scheduleWeekInitialized = true
        }
    }

    val totalScheduleWeeks = remember(state.schedule, currentTeachingWeek) {
        val maxEntryWeek = state.schedule?.entries
            ?.flatMap { it.weeks }
            ?.maxOrNull()
            ?: 0
        maxOf(20, maxEntryWeek, currentTeachingWeek ?: 1)
    }
    val effectiveSelectedWeek = selectedScheduleWeek.coerceIn(1, totalScheduleWeeks)
    val placedScheduleCourses = remember(state.schedule, effectiveSelectedWeek) {
        val entries = state.schedule?.entries ?: emptyList()
        layoutJwglxtScheduleWeek(entries, effectiveSelectedWeek)
    }
    val scheduleCourseColorIndices = remember(state.schedule, gridStyle.courseColorMaps.size) {
        val entries = state.schedule?.entries ?: emptyList()
        val poolSize = gridStyle.courseColorMaps.size.coerceAtLeast(1)
        allocateJwglxtCourseColorIndices(entries, poolSize)
    }
    val maxScheduleSection = remember(placedScheduleCourses) {
        placedScheduleCourses.maxOfOrNull { it.entry.endSection } ?: 12
    }
    var nowDateTime by remember {
        mutableStateOf(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()))
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowDateTime = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        }
    }
    val todayIsoWeekday = nowDateTime.date.dayOfWeek.isoDayNumber
    val nowMinutes = nowDateTime.hour * 60 + nowDateTime.minute
    val currentSemester = remember(nowDateTime.date) {
        JwglxtClient.calculateSemesterParams(nowDateTime.date.year, nowDateTime.date.month.number)
    }
    val isSelectedCurrentSemester = state.selectedScheduleSemester == currentSemester
    val isViewingCurrentWeek = isSelectedCurrentSemester &&
        currentTeachingWeek != null &&
        effectiveSelectedWeek == currentTeachingWeek
    val todayCourseCount = remember(state.schedule, currentTeachingWeek, todayIsoWeekday, isSelectedCurrentSemester) {
        val schedule = state.schedule ?: return@remember null
        if (!isSelectedCurrentSemester || currentTeachingWeek == null) {
            null
        } else {
            countTodayWeekCourses(schedule.entries, currentTeachingWeek, todayIsoWeekday)
        }
    }
    val nextUpcomingCourse = remember(state.schedule, currentTeachingWeek, isViewingCurrentWeek, todayIsoWeekday, nowMinutes) {
        val schedule = state.schedule ?: return@remember null
        val week = currentTeachingWeek ?: return@remember null
        if (!isViewingCurrentWeek) return@remember null
        findNextUpcomingCourse(
            entries = schedule.entries,
            currentWeek = week,
            todayWeekday = todayIsoWeekday,
            nowMinutes = nowMinutes
        )
    }
    val currentSectionPosition = remember(isViewingCurrentWeek, nowMinutes, maxScheduleSection) {
        if (!isViewingCurrentWeek) {
            null
        } else {
            computeCurrentSectionLinePosition(
                nowMinutes = nowMinutes,
                maxSection = maxScheduleSection
            )
        }
    }

    val classroomNowStatus = remember(nowMinutes, todayIsoWeekday, currentTeachingWeek, state.schedule, effectiveTimeSlots) {
        resolveClassroomNowStatus(
            nowMinutes = nowMinutes,
            todayWeekday = todayIsoWeekday,
            currentTeachingWeek = currentTeachingWeek,
            schedule = state.schedule,
            timeSlots = effectiveTimeSlots
        )
    }

    var classCode by remember(savedClassCode) {
        mutableStateOf(savedClassCode.ifBlank { ExamCenterViewModel.DEFAULT_NJUPT_CLASS_CODE })
    }
    var studentId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var selectedIndices by remember(state.examsBatchId, state.tableHasClassColumn) {
        mutableStateOf(
            state.exams.mapIndexedNotNull { index, item ->
                when (item.matchState) {
                    ExamMatchState.Matched -> index
                    // 新表无班级列时，未加载课表前不默认勾选全校考试，避免误导入
                    ExamMatchState.Unknown -> index.takeIf { state.tableHasClassColumn }
                    ExamMatchState.Unmatched -> null
                }
            }.toSet()
        )
    }
    var editingTarget by remember { mutableStateOf<ExamEditTarget?>(null) }
    var editingDraft by remember { mutableStateOf(ExamEditDraft()) }

    LaunchedEffect(Unit) {
        viewModel.refreshSavedWebVpnCredential()
        viewModel.checkUpdates()
    }

    LaunchedEffect(selectedTab, state.jwglxtLoggedIn) {
        if (selectedTab == JwglxtTab.GRADE && state.jwglxtLoggedIn) {
            viewModel.loadGrades()
        }
        if (selectedTab == JwglxtTab.SCHEDULE && state.jwglxtLoggedIn) {
            viewModel.loadSchedule()
        }
        if (selectedTab == JwglxtTab.EMPTY_ROOM && state.jwglxtLoggedIn) {
            viewModel.loadClassrooms()
            if (state.schedule == null) {
                viewModel.loadSchedule(silentErrors = true)
            }
        }
    }

    LaunchedEffect(state.jwglxtLoggedIn) {
        if (state.jwglxtLoggedIn) {
            password = ""
        }
    }

    LaunchedEffect(savedClassCode) {
        if (classCode.isBlank()) {
            classCode = savedClassCode.ifBlank { ExamCenterViewModel.DEFAULT_NJUPT_CLASS_CODE }
        }
    }

    val isPersonalMode = state.dataSourceMode == ExamCenterViewModel.DATA_SOURCE_PERSONAL
    val matchedCount = remember(state.exams) {
        state.exams.count { it.matchState == ExamMatchState.Matched }
    }
    // 个人考试数据源下全部为本人考试，不启用课表筛选；公开新表无班级列且课表已加载时强制只看我的课
    val forceOnlyMyCourses = !isPersonalMode && !state.tableHasClassColumn && state.myCoursesLoaded
    val effectiveOnlyMyCourses = !isPersonalMode && (forceOnlyMyCourses || (state.myCoursesLoaded && state.showOnlyMyCourses))
    val visibleIndexedExams = remember(state.exams, effectiveOnlyMyCourses) {
        state.exams.mapIndexed { index, item -> index to item }
            .filter { (_, item) ->
                !effectiveOnlyMyCourses || item.matchState == ExamMatchState.Matched
            }
    }
    val selectedVisibleIndices = remember(visibleIndexedExams, selectedIndices) {
        visibleIndexedExams.mapNotNull { (index, _) ->
            index.takeIf { it in selectedIndices }
        }
    }
    val visibleIndices = remember(visibleIndexedExams) {
        visibleIndexedExams.map { it.first }
    }
    val allVisibleSelected = visibleIndexedExams.isNotEmpty() &&
        selectedVisibleIndices.size == visibleIndexedExams.size

    val studentProfile = remember(state.jwglxtLoggedIn, state.schedule, state.savedStudentId) {
        resolveStudentProfile(
            loggedIn = state.jwglxtLoggedIn,
            schedule = state.schedule,
            savedStudentId = state.savedStudentId
        )
    }
    val syncedCountdownSource = remember(visibleIndexedExams, isPersonalMode, state.exams) {
        if (isPersonalMode) state.exams else visibleIndexedExams.map { it.second }
    }
    val nextUpcomingExam = remember(syncedCountdownSource, importedExams, nowDateTime) {
        val candidates = mergeCountdownCandidates(syncedCountdownSource, importedExams)
        findNextUpcomingExam(candidates, nowDateTime)
    }
    val todayDate = nowDateTime.date

    val snackbarBottomPadding = rememberBottomNavPadding(extraBottom = 0.dp)
    val listBottomPadding = rememberBottomNavPadding(extraBottom = YouKeSpacing.lg)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "教务",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = {
            YouKeSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = snackbarBottomPadding)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            studentProfile?.let { profile ->
                StudentProfileCard(
                    profile = profile,
                    modifier = Modifier.padding(horizontal = YouKeSpacing.pageHorizontal, vertical = 6.dp)
                )
            }

            SecondaryTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                JwglxtTab.entries.forEachIndexed { index, tab ->
                    val isSelected = selectedTabIndex == index
                    Tab(
                        selected = isSelected,
                        onClick = { selectedTabIndex = index },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        text = {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = YouKeSpacing.pageHorizontal),
                contentPadding = PaddingValues(
                    top = YouKeSpacing.md,
                    bottom = listBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
            ) {
                if (state.silentWebVpnLoggingIn || (!state.jwglxtLoggedIn && !state.silentWebVpnError.isNullOrBlank())) {
                    item(key = "silent_webvpn_status") {
                        SilentWebVpnStatusBanner(
                            loggingIn = state.silentWebVpnLoggingIn,
                            errorMessage = state.silentWebVpnError,
                            onOpenWebVpn = openWebVpnLogin
                        )
                    }
                }

                item(key = "jwglxt_card") {
                    JwglxtAccountCard(
                        loggedIn = state.jwglxtLoggedIn,
                        busy = state.jwglxtBusy,
                        errorMessage = state.jwglxtError,
                        sessionSource = state.jwglxtSessionSource,
                        studentId = studentId,
                        onStudentIdChange = { studentId = it.filterNot { ch -> ch.isWhitespace() } },
                        password = password,
                        onPasswordChange = { password = it },
                        onLogin = { viewModel.loginJwglxt(studentId, password) },
                        onLogout = {
                            password = ""
                            viewModel.logoutJwglxt()
                        },
                        onOpenWebVpn = { onNavigate(Destination.JwglxtWebVpn) },
                        onOpenVpnGuide = openVpnGuide
                    )
                }

                if (selectedTab == JwglxtTab.EXAM) {
                    if (state.pendingExamChanges.isNotEmpty()) {
                        item(key = "exam_arrangement_changes") {
                            ExamArrangementChangeBanner(
                                changes = state.pendingExamChanges,
                                onDismiss = { viewModel.dismissExamChanges() }
                            )
                        }
                    }

                    if (nextUpcomingExam != null) {
                        item(key = "next_exam_countdown") {
                            NextExamCountdownCard(info = nextUpcomingExam)
                        }
                    }

                    item(key = "sync_card") {
                if (state.jwglxtLoggedIn) {
                    PersonalExamSyncCard(
                        onSync = { viewModel.refreshPersonalExams() },
                        isQuerying = state.isQuerying,
                        lastCheckedAt = state.lastCheckedAt,
                        diff = state.diff
                    )
                } else {
                    ExamSyncCard(
                        classCode = classCode,
                        onClassCodeChange = { newValue ->
                            classCode = newValue.uppercase().filterNot { it.isWhitespace() }
                        },
                        onSync = { viewModel.syncExams(classCode) },
                        isQuerying = state.isQuerying,
                        enabled = !state.isQuerying && !state.jwglxtBusy,
                        source = state.source,
                        lastCheckedAt = state.lastCheckedAt,
                        diff = state.diff
                    )
                }
            }

            if (state.isQuerying) {
                item(key = "loading") {
                    LoadingPlaceholder(message = "正在获取考试安排…")
                }
            } else if (state.errorMessage != null) {
                item(key = "error") {
                    val error = state.errorMessage!!
                    val showVpnActions = state.needsWebVpnLoginPrompt ||
                        isVpnRelatedError(error, state.jwglxtLoggedIn)
                    ExamSyncErrorCard(
                        message = error,
                        onRetry = {
                            if (state.jwglxtLoggedIn) {
                                viewModel.refreshPersonalExams()
                            } else {
                                viewModel.syncExams(classCode)
                            }
                        },
                        onOpenWebVpn = openWebVpnLogin.takeIf { showVpnActions },
                        onOpenVpnGuide = openVpnGuide.takeIf { showVpnActions }
                    )
                }
            } else if (state.exams.isNotEmpty() && !isPersonalMode && !state.tableHasClassColumn && !state.myCoursesLoaded) {
                item(key = "empty_new_table_no_courses") {
                    EmptyNewTableNoCoursesCard()
                }
            } else if (state.exams.isNotEmpty()) {
                item(key = "filter_row") {
                    if (isPersonalMode) {
                        Text(
                            text = "数据来源：教务系统 · 个人考试",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (state.myCoursesLoaded) {
                                val hintText = if (!state.tableHasClassColumn) {
                                    "新表按课程代码匹配，如未匹配请先更新课表并重新查询；同一课程可能有多个考场，以教务系统个人考试查询为准"
                                } else {
                                    "按课程代码匹配，如未匹配请先更新课表并重新查询"
                                }
                                Text(
                                    text = hintText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = effectiveOnlyMyCourses,
                                    onClick = { viewModel.setShowOnlyMyCourses(true) },
                                    label = { Text("只看我的课", maxLines = 1, softWrap = false) }
                                )
                                if (!forceOnlyMyCourses) {
                                    FilterChip(
                                        selected = !effectiveOnlyMyCourses,
                                        onClick = { viewModel.setShowOnlyMyCourses(false) },
                                        label = { Text("全部", maxLines = 1, softWrap = false) }
                                    )
                                }
                                StatusBadge(
                                    text = "按课程代码匹配 $matchedCount 门",
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                            }
                            if (!state.myCoursesLoaded) {
                                Text(
                                    text = "当前课表暂无课程，展示本班全部考试",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                }

                if (visibleIndexedExams.isEmpty()) {
                    item(key = "empty_filter") {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val emptyFilterText = if (state.tableHasClassColumn) {
                                "当前课表按课程代码未匹配到考试，如未匹配请先更新课表并重新查询，或切换「全部」查看本班所有 ${state.exams.size} 门考试"
                            } else {
                                "当前课表按课程代码未匹配到考试，如未匹配请先更新课表并重新查询，或以教务系统个人考试查询为准"
                            }
                            Text(
                                text = emptyFilterText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    item(key = "result_header") {
                        val sectionTitle = when {
                            isPersonalMode -> "我的个人考试 ${visibleIndexedExams.size} 门"
                            effectiveOnlyMyCourses -> "我的课表考试 ${visibleIndexedExams.size} 门"
                            else -> "共找到 ${state.exams.size} 门考试"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sectionTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "已选择 ${selectedVisibleIndices.size} 项",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            TextButton(
                                onClick = {
                                    val targetSet = visibleIndices.toSet()
                                    selectedIndices = if (allVisibleSelected) {
                                        selectedIndices - targetSet
                                    } else {
                                        selectedIndices + targetSet
                                    }
                                }
                            ) {
                                Text(if (allVisibleSelected) "取消全选" else "全选")
                            }
                        }
                    }

                    items(
                        items = visibleIndexedExams,
                        key = { (index, _) -> index }
                    ) { (index, exam) ->
                        ExamSyncResultCard(
                            exam = exam,
                            dayBadge = computeExamDayBadge(exam.date, todayDate),
                            selected = index in selectedIndices,
                            onToggle = { checked ->
                                selectedIndices = if (checked) {
                                    selectedIndices + index
                                } else {
                                    selectedIndices - index
                                }
                            },
                            onEdit = {
                                editingTarget = ExamEditTarget.Synced(index = index, original = exam)
                                editingDraft = exam.toEditDraft()
                            }
                        )
                    }
                }

                item(key = "import_action") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.importExamEvents(
                                    selectedVisibleIndices.map { state.exams[it] }
                                )
                            },
                            enabled = selectedVisibleIndices.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text(
                                text = "导入选中的 ${selectedVisibleIndices.size} 门考试",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        state.importMessage?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (state.hasQueried) {
                item(key = "empty_queried") {
                    when {
                        isPersonalMode -> {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "当前学期暂未查询到个人考试安排",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(onClick = { viewModel.refreshPersonalExams() }) {
                                        Text("重新查询")
                                    }
                                }
                            }
                        }
                        !state.tableHasClassColumn && !state.myCoursesLoaded -> EmptyNewTableNoCoursesCard()
                        else -> ExamSyncErrorCard(
                            message = "未查询到该班级的考试安排",
                            onRetry = { viewModel.syncExams(classCode) }
                        )
                    }
                }
            }

            item(key = "imported_divider") {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }

            item(key = "imported_header") {
                SectionHeader(
                    title = "已导入的考试",
                    titleColor = MaterialTheme.colorScheme.onSurface,
                    trailing = {
                        StatusBadge(
                            text = "${importedExams.size} 场",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }

            if (importedExams.isEmpty()) {
                item(key = "imported_empty") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "暂无已导入的考试，可在上方输入班级代码同步并导入。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = importedExams,
                    key = { it.id }
                ) { event ->
                    ImportedExamCard(
                        event = event,
                        dayBadge = computeExamDayBadge(event.date, todayDate),
                        onEdit = {
                            editingTarget = ExamEditTarget.Imported(event)
                            editingDraft = event.toEditDraft()
                        },
                        onDelete = { viewModel.deleteExamEvent(event) }
                    )
                }
            }
                } else if (selectedTab == JwglxtTab.GRADE) {
                    if (!state.jwglxtLoggedIn) {
                        item(key = "grade_login_guide") {
                            GradeLoginGuideCard()
                        }
                        item(key = "grade_ai_entry_unauthenticated") {
                            AiGradeAnalysisEntryCard(
                                isLoggedIn = false,
                                hasAnyGrades = false,
                                filteredGradeCount = 0,
                                filterLabel = selectedGradeFilter.label,
                                aiAvailability = aiAvailability,
                                isAnalyzing = false,
                                hasInMemoryResult = false,
                                onAnalyzeClick = {},
                                onConfigureAiClick = {
                                    AiAssistantPendingRequest.requestOpenSettings()
                                    onNavigate(Destination.AiAssistant)
                                }
                            )
                        }
                    } else {
                        if (state.missingGradeSemesters.isNotEmpty() &&
                            !(state.gradesError != null && state.grades.isEmpty())
                        ) {
                            item(key = "grade_missing_semesters_banner") {
                                MissingGradeSemestersBannerCard(
                                    missingSemesters = state.missingGradeSemesters,
                                    loading = state.gradesLoading,
                                    onRetry = { viewModel.loadGrades(force = true) }
                                )
                            }
                        }

                        if (state.newGradeCount > 0) {
                            item(key = "grade_new_banner") {
                                NewGradeBannerCard(newGradeCount = state.newGradeCount)
                            }
                        }

                        if (state.grades.isNotEmpty()) {
                            item(key = "grade_type_filter") {
                                GradeCourseTypeFilterRow(
                                    selectedFilter = selectedGradeFilter,
                                    onSelectFilter = { selectedGradeFilterIndex = it.ordinal }
                                )
                            }
                        }

                        item(key = "grade_overview") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                GradeOverviewCard(
                                    grades = state.grades,
                                    loading = state.gradesLoading,
                                    fetchedAt = state.gradesFetchedAt,
                                    onRefresh = { viewModel.loadGrades(force = true) }
                                )
                                if (state.grades.isNotEmpty()) {
                                    GpaDistributionCard(grades = state.grades)
                                    Text(
                                        text = "当前筛选：${selectedGradeFilter.label}，共 ${filteredGrades.size} 门",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                                AiGradeAnalysisEntryCard(
                                    isLoggedIn = true,
                                    hasAnyGrades = state.grades.isNotEmpty(),
                                    filteredGradeCount = filteredGrades.size,
                                    filterLabel = selectedGradeFilter.label,
                                    aiAvailability = aiAvailability,
                                    isAnalyzing = gradeAnalysisState.isLoading,
                                    hasInMemoryResult = gradeAnalysisState.resultText != null &&
                                        gradeAnalysisState.filterLabel == selectedGradeFilter.label &&
                                        gradeAnalysisState.analyzedCount == filteredGrades.size,
                                    onAnalyzeClick = {
                                        if (filteredGrades.isEmpty()) return@AiGradeAnalysisEntryCard
                                        if (!aiAvailability.isReady) {
                                            AiAssistantPendingRequest.requestOpenSettings()
                                            onNavigate(Destination.AiAssistant)
                                        } else if (!aiAvailability.privacyAcknowledged) {
                                            showGradeAnalysisPrivacyDialog = true
                                        } else {
                                            viewModel.openGradeAnalysis(
                                                grades = filteredGrades,
                                                filterLabel = selectedGradeFilter.label
                                            )
                                        }
                                    },
                                    onConfigureAiClick = {
                                        AiAssistantPendingRequest.requestOpenSettings()
                                        onNavigate(Destination.AiAssistant)
                                    }
                                )
                            }
                        }

                        if (state.gradesLoading && state.grades.isEmpty()) {
                            item(key = "grade_loading") {
                                LoadingPlaceholder(message = "正在获取课程成绩…")
                            }
                        } else if (state.gradesError != null && state.grades.isEmpty()) {
                            item(key = "grade_error") {
                                val error = state.gradesError!!
                                val showVpnActions = state.needsWebVpnLoginPrompt ||
                                    isVpnRelatedError(error, state.jwglxtLoggedIn)
                                ExamSyncErrorCard(
                                    message = error,
                                    onRetry = { viewModel.loadGrades(force = true) },
                                    onOpenWebVpn = openWebVpnLogin.takeIf { showVpnActions },
                                    onOpenVpnGuide = openVpnGuide.takeIf { showVpnActions }
                                )
                            }
                        } else if (state.grades.isEmpty()) {
                            item(key = "grade_empty") {
                                GradeEmptyCard()
                            }
                        } else {
                            state.gradesError?.let { error ->
                                item(key = "grade_error_with_cache") {
                                    val showVpnActions = state.needsWebVpnLoginPrompt ||
                                        isVpnRelatedError(error, state.jwglxtLoggedIn)
                                    ExamSyncErrorCard(
                                        message = error,
                                        onRetry = { viewModel.loadGrades(force = true) },
                                        onOpenWebVpn = openWebVpnLogin.takeIf { showVpnActions },
                                        onOpenVpnGuide = openVpnGuide.takeIf { showVpnActions }
                                    )
                                }
                            }

                            if (filteredGrades.isEmpty()) {
                                item(key = "grade_filtered_empty") {
                                    GradeFilteredEmptyCard(filterLabel = selectedGradeFilter.label)
                                }
                            } else {
                                item(key = "grade_semester_list") {
                                    GradeSemesterGroupsSection(grades = filteredGrades)
                                }
                            }
                        }
                    }
                } else if (selectedTab == JwglxtTab.SCHEDULE) {
                    if (!state.jwglxtLoggedIn) {
                        item(key = "schedule_login_guide") {
                            ScheduleLoginGuideCard()
                        }
                    } else {
                        item(key = "schedule_overview") {
                            ScheduleOverviewCard(
                                schedule = state.schedule,
                                selectedSemester = state.selectedScheduleSemester,
                                availableSemesters = state.availableScheduleSemesters,
                                isCurrentSemester = isSelectedCurrentSemester,
                                loading = state.scheduleLoading,
                                fetchedAt = state.scheduleFetchedAt,
                                updatedAtText = state.scheduleFetchedAt?.let(::formatExamCheckedTime),
                                todayCourseCount = todayCourseCount,
                                importing = state.scheduleImporting,
                                imported = state.scheduleImported,
                                importMessage = state.scheduleImportMessage,
                                onSelectSemester = { xnm, xqm ->
                                    val target = xnm to xqm
                                    scheduleWeekInitialized = true
                                    selectedScheduleWeek = if (target == currentSemester) {
                                        currentTeachingWeek ?: 1
                                    } else {
                                        1
                                    }
                                    viewModel.setScheduleSemester(xnm, xqm)
                                },
                                onRefresh = { viewModel.loadSchedule(force = true) },
                                onImportClick = { showScheduleImportConfirm = true }
                            )
                        }

                        if (state.scheduleLoading && state.schedule == null) {
                            item(key = "schedule_loading") {
                                val loadingSemesterLabel = JwglxtClient.formatSemesterLabel(
                                    state.selectedScheduleSemester.first,
                                    state.selectedScheduleSemester.second
                                )
                                LoadingPlaceholder(
                                    message = if (loadingSemesterLabel.isNotBlank()) {
                                        "正在获取 $loadingSemesterLabel 课表…"
                                    } else {
                                        "正在获取个人课表…"
                                    }
                                )
                            }
                        } else if (state.scheduleError != null && state.schedule == null) {
                            item(key = "schedule_error") {
                                val error = state.scheduleError!!
                                val showVpnActions = state.needsWebVpnLoginPrompt ||
                                    isVpnRelatedError(error, state.jwglxtLoggedIn)
                                ExamSyncErrorCard(
                                    message = error,
                                    onRetry = { viewModel.loadSchedule(force = true) },
                                    onOpenWebVpn = openWebVpnLogin.takeIf { showVpnActions },
                                    onOpenVpnGuide = openVpnGuide.takeIf { showVpnActions }
                                )
                            }
                        } else if (state.schedule != null) {
                            state.scheduleError?.let { error ->
                                item(key = "schedule_error_with_cache") {
                                    val showVpnActions = state.needsWebVpnLoginPrompt ||
                                        isVpnRelatedError(error, state.jwglxtLoggedIn)
                                    ExamSyncErrorCard(
                                        message = error,
                                        onRetry = { viewModel.loadSchedule(force = true) },
                                        onOpenWebVpn = openWebVpnLogin.takeIf { showVpnActions },
                                        onOpenVpnGuide = openVpnGuide.takeIf { showVpnActions }
                                    )
                                }
                            }

                            item(key = "schedule_week_switcher") {
                                ScheduleWeekSwitcherCard(
                                    selectedWeek = effectiveSelectedWeek,
                                    totalWeeks = totalScheduleWeeks,
                                    currentTeachingWeek = currentTeachingWeek.takeIf { isSelectedCurrentSemester },
                                    onSelectWeek = { week ->
                                        scheduleWeekInitialized = true
                                        selectedScheduleWeek = week.coerceIn(1, totalScheduleWeeks)
                                    },
                                    onOpenWeekPicker = { showScheduleWeekPicker = true }
                                )
                            }

                            if (nextUpcomingCourse != null) {
                                item(key = "schedule_next_course") {
                                    NextCourseReminderCard(
                                        nextCourse = nextUpcomingCourse,
                                        onClick = { selectedScheduleEntryForDetail = nextUpcomingCourse.entry }
                                    )
                                }
                            }

                            if (placedScheduleCourses.isEmpty()) {
                                item(key = "schedule_empty_week") {
                                    ScheduleEmptyWeekCard(selectedWeek = effectiveSelectedWeek)
                                }
                            } else {
                                item(key = "schedule_week_grid") {
                                    val todayWeekday = if (isViewingCurrentWeek) {
                                        todayIsoWeekday
                                    } else {
                                        null
                                    }
                                    JwglxtScheduleWeekGrid(
                                        placedCourses = placedScheduleCourses,
                                        maxSection = maxScheduleSection,
                                        todayWeekday = todayWeekday,
                                        currentSectionPosition = currentSectionPosition,
                                        gridStyle = gridStyle,
                                        courseColorIndices = scheduleCourseColorIndices,
                                        selectedEntry = selectedScheduleEntryForDetail,
                                        onCourseClick = { entry -> selectedScheduleEntryForDetail = entry }
                                    )
                                }
                            }
                        }
                    }
                } else if (selectedTab == JwglxtTab.EMPTY_ROOM) {
                    if (!state.jwglxtLoggedIn) {
                        item(key = "classroom_login_guide") {
                            ClassroomLoginGuideCard()
                        }
                    } else {
                        item(key = "classroom_now_card") {
                            ClassroomNowCard(status = classroomNowStatus)
                        }

                        item(key = "classroom_source_notice") {
                            ClassroomSourceNoticeText()
                        }

                        item(key = "classroom_filter") {
                            ClassroomFilterCard(
                                query = state.classroomQuery,
                                onlyBorrowable = state.classroomOnlyBorrowable,
                                onlyFavorites = state.classroomOnlyFavorites,
                                buildingOptions = classroomBuildingOptions,
                                categoryOptions = classroomCategoryOptions,
                                loading = state.classroomsLoading,
                                fetchedAt = state.classroomsFetchedAt,
                                updatedAtText = state.classroomsFetchedAt?.let(::formatExamCheckedTime),
                                onQueryChange = { newQuery ->
                                    viewModel.loadClassrooms(newQuery, force = false)
                                },
                                onOnlyBorrowableChange = { enabled ->
                                    viewModel.setClassroomOnlyBorrowable(enabled)
                                },
                                onOnlyFavoritesChange = { enabled ->
                                    viewModel.setClassroomOnlyFavorites(enabled)
                                },
                                onRefresh = {
                                    viewModel.loadClassrooms(state.classroomQuery, force = true)
                                },
                                onResetFilters = {
                                    viewModel.setClassroomOnlyBorrowable(false)
                                    viewModel.setClassroomOnlyFavorites(false)
                                    viewModel.loadClassrooms(
                                        JwglxtClassroomQuery(campusId = state.classroomQuery.campusId),
                                        force = false
                                    )
                                }
                            )
                        }

                        if (state.classroomsLoading && state.allCampusClassrooms.isEmpty()) {
                            item(key = "classroom_loading") {
                                LoadingPlaceholder(message = "正在查询场地列表…")
                            }
                        } else if (state.classroomsError != null && state.allCampusClassrooms.isEmpty()) {
                            item(key = "classroom_error") {
                                val error = state.classroomsError!!
                                val showVpnActions = state.needsWebVpnLoginPrompt ||
                                    isVpnRelatedError(error, state.jwglxtLoggedIn)
                                ExamSyncErrorCard(
                                    message = error,
                                    onRetry = {
                                        viewModel.loadClassrooms(state.classroomQuery, force = true)
                                    },
                                    onOpenWebVpn = openWebVpnLogin.takeIf { showVpnActions },
                                    onOpenVpnGuide = openVpnGuide.takeIf { showVpnActions }
                                )
                            }
                        } else if (state.classroomsFetchedAt != null) {
                            state.classroomsError?.let { error ->
                                item(key = "classroom_error_with_cache") {
                                    val showVpnActions = state.needsWebVpnLoginPrompt ||
                                        isVpnRelatedError(error, state.jwglxtLoggedIn)
                                    ExamSyncErrorCard(
                                        message = error,
                                        onRetry = {
                                            viewModel.loadClassrooms(state.classroomQuery, force = true)
                                        },
                                        onOpenWebVpn = openWebVpnLogin.takeIf { showVpnActions },
                                        onOpenVpnGuide = openVpnGuide.takeIf { showVpnActions }
                                    )
                                }
                            }

                            item(key = "classroom_result_count") {
                                ClassroomResultCountBar(
                                    totalFiltered = state.classrooms.size,
                                    borrowableCount = classroomBorrowableCount
                                )
                            }

                            if (state.classrooms.isEmpty()) {
                                item(key = "classroom_empty") {
                                    ClassroomEmptyCard(
                                        hasCachedData = state.allCampusClassrooms.isNotEmpty(),
                                        onResetFilters = {
                                            viewModel.setClassroomOnlyBorrowable(false)
                                            viewModel.setClassroomOnlyFavorites(false)
                                            viewModel.loadClassrooms(
                                                JwglxtClassroomQuery(campusId = state.classroomQuery.campusId),
                                                force = false
                                            )
                                        }
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    items = state.classrooms,
                                    key = { index, room ->
                                        room.id.takeIf { it.isNotBlank() }
                                            ?: "${room.campus}|${room.building}|${room.name}|$index"
                                    }
                                ) { _, room ->
                                    ClassroomItemCard(
                                        classroom = room,
                                        isFavorite = isClassroomFavorite(room, state.favoriteClassroomIds),
                                        onToggleFavorite = { viewModel.toggleClassroomFavorite(room) },
                                        onClick = { selectedClassroomForDetail = room }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScheduleImportConfirm) {
        val targetSchedule = state.schedule
        if (targetSchedule != null && targetSchedule.entries.isNotEmpty()) {
            val summary = remember(targetSchedule) { summarizeScheduleForImport(targetSchedule) }
            val targetSemesterLabel = remember(
                targetSchedule.xnm,
                targetSchedule.xqm,
                state.selectedScheduleSemester
            ) {
                val xnm = targetSchedule.xnm.ifBlank { state.selectedScheduleSemester.first }
                val xqm = targetSchedule.xqm.ifBlank { state.selectedScheduleSemester.second }
                JwglxtClient.formatSemesterLabel(xnm, xqm)
            }
            ScheduleImportConfirmDialog(
                summary = summary,
                semesterLabel = targetSemesterLabel,
                onConfirm = {
                    showScheduleImportConfirm = false
                    viewModel.importScheduleToLocal()
                },
                onDismiss = { showScheduleImportConfirm = false }
            )
        } else {
            showScheduleImportConfirm = false
        }
    }

    if (showScheduleWeekPicker) {
        WeekSelectorBottomSheet(
            totalWeeks = totalScheduleWeeks,
            currentWeek = currentTeachingWeek.takeIf { isSelectedCurrentSemester },
            selectedWeek = effectiveSelectedWeek,
            onWeekSelected = { week ->
                scheduleWeekInitialized = true
                selectedScheduleWeek = week.coerceIn(1, totalScheduleWeeks)
                showScheduleWeekPicker = false
            },
            onDismissRequest = { showScheduleWeekPicker = false }
        )
    }

    selectedScheduleEntryForDetail?.let { entry ->
        JwglxtScheduleDetailBottomSheet(
            entry = entry,
            onDismissRequest = { selectedScheduleEntryForDetail = null }
        )
    }

    selectedClassroomForDetail?.let { classroom ->
        JwglxtClassroomDetailBottomSheet(
            classroom = classroom,
            onDismissRequest = { selectedClassroomForDetail = null }
        )
    }

    if (showGradeAnalysisPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showGradeAnalysisPrivacyDialog = false },
            shape = RoundedCornerShape(YouKeRadius.dialog),
            title = {
                Text(
                    text = "AI 成绩分析数据说明",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "点击确认后，仅将当前筛选范围内的课程名称、学期、学分、成绩/等级、绩点与课程性质发送给您配置的 AI 服务用于只读分析，绝不会上传学号、姓名、账号、密码、Cookie 或 API Key，也不会修改或保存分析结果。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGradeAnalysisPrivacyDialog = false
                        viewModel.acknowledgeAiPrivacy()
                        viewModel.openGradeAnalysis(
                            grades = filteredGrades,
                            filterLabel = selectedGradeFilter.label
                        )
                    }
                ) {
                    Text("同意并分析")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGradeAnalysisPrivacyDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (gradeAnalysisState.isOpen) {
        GradeAnalysisBottomSheet(
            analysisState = gradeAnalysisState,
            onRetry = {
                viewModel.openGradeAnalysis(
                    grades = filteredGrades,
                    filterLabel = selectedGradeFilter.label,
                    forceRefresh = true
                )
            },
            onReanalyze = {
                viewModel.openGradeAnalysis(
                    grades = filteredGrades,
                    filterLabel = selectedGradeFilter.label,
                    forceRefresh = true
                )
            },
            onConfigureAi = {
                viewModel.dismissGradeAnalysis()
                AiAssistantPendingRequest.requestOpenSettings()
                onNavigate(Destination.AiAssistant)
            },
            onDismissRequest = viewModel::dismissGradeAnalysis
        )
    }

    editingTarget?.let { target ->
        ExamEditDialog(
            title = when (target) {
                is ExamEditTarget.Synced -> "编辑考试"
                is ExamEditTarget.Imported -> "编辑已导入考试"
            },
            draft = editingDraft,
            showSeatField = target is ExamEditTarget.Synced,
            defaultDate = todayDate,
            onDraftChange = { editingDraft = it },
            onDismiss = { editingTarget = null },
            onConfirm = { validated ->
                when (target) {
                    is ExamEditTarget.Synced -> {
                        viewModel.updateSyncedExam(
                            index = target.index,
                            updated = applyExamEdit(target.original, validated)
                        )
                    }
                    is ExamEditTarget.Imported -> {
                        viewModel.updateImportedExam(
                            event = target.event,
                            edited = validated
                        )
                    }
                }
                editingTarget = null
            }
        )
    }
}

private sealed interface ExamEditTarget {
    data class Synced(val index: Int, val original: ExamImportItem) : ExamEditTarget
    data class Imported(val event: ScheduleEvent) : ExamEditTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExamEditDialog(
    title: String,
    draft: ExamEditDraft,
    showSeatField: Boolean,
    defaultDate: LocalDate,
    onDraftChange: (ExamEditDraft) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (ValidatedExamEdit) -> Unit
) {
    val validation = remember(draft) { validateExamDraft(draft) }
    var showDatePicker by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(YouKeRadius.dialog),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = YouKeSpacing.lg, vertical = YouKeSpacing.xl)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(
                        start = YouKeSpacing.xl,
                        end = YouKeSpacing.xl,
                        top = YouKeSpacing.xl,
                        bottom = YouKeSpacing.md
                    )
                )

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = YouKeSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                ) {
                    Text(
                        text = "课程信息",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedTextField(
                        value = draft.courseName,
                        onValueChange = { onDraftChange(draft.copy(courseName = it)) },
                        label = { Text("课程名 *") },
                        singleLine = true,
                        isError = draft.courseName.trim().isEmpty(),
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    Text(
                        text = "考试时间",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                    ) {
                        OutlinedTextField(
                            value = draft.date,
                            onValueChange = { onDraftChange(draft.copy(date = it)) },
                            label = { Text("考试日期 *") },
                            placeholder = { Text("YYYY-MM-DD") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(YouKeRadius.control),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { showDatePicker = true },
                            shape = RoundedCornerShape(YouKeRadius.control),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .defaultMinSize(minHeight = 52.dp)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.calendar_today_24px),
                                contentDescription = "选择日期",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("选日期", maxLines = 1, softWrap = false)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                    ) {
                        OutlinedTextField(
                            value = draft.startTime,
                            onValueChange = { onDraftChange(draft.copy(startTime = it)) },
                            label = { Text("开始时间") },
                            placeholder = { Text("HH:mm") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(YouKeRadius.control),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = draft.endTime,
                            onValueChange = { onDraftChange(draft.copy(endTime = it)) },
                            label = { Text("结束时间") },
                            placeholder = { Text("HH:mm") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(YouKeRadius.control),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    Text(
                        text = "考场与备注",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    OutlinedTextField(
                        value = draft.location,
                        onValueChange = { onDraftChange(draft.copy(location = it)) },
                        label = { Text("地点") },
                        placeholder = { Text("可选") },
                        singleLine = true,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (showSeatField) {
                        OutlinedTextField(
                            value = draft.seat,
                            onValueChange = { onDraftChange(draft.copy(seat = it)) },
                            label = { Text("座位号") },
                            placeholder = { Text("可选") },
                            singleLine = true,
                            shape = RoundedCornerShape(YouKeRadius.control),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = draft.note,
                        onValueChange = { onDraftChange(draft.copy(note = it)) },
                        label = { Text(if (showSeatField) "备注" else "座位号 / 备注") },
                        placeholder = { Text("可选") },
                        maxLines = 3,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (validation is ExamDraftValidationResult.Invalid) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(YouKeRadius.control),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = validation.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YouKeSpacing.xl, vertical = YouKeSpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(YouKeRadius.button),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("取消")
                    }
                    Button(
                        onClick = {
                            if (validation is ExamDraftValidationResult.Valid) {
                                onConfirm(validation.value)
                            }
                        },
                        enabled = validation is ExamDraftValidationResult.Valid,
                        shape = RoundedCornerShape(YouKeRadius.button),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("保存", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialDate = remember(draft.date, defaultDate) {
            runCatching { LocalDate.parse(draft.date.trim()) }.getOrNull() ?: defaultDate
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = remember(initialDate) {
                initialDate.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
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
                            onDraftChange(draft.copy(date = pickedDate.toString()))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                showModeToggle = false
            )
        }
    }
}

@Composable
private fun SilentWebVpnStatusBanner(
    loggingIn: Boolean,
    errorMessage: String?,
    onOpenWebVpn: () -> Unit
) {
    if (loggingIn) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "正在后台静默登录教务系统…",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    } else if (!errorMessage.isNullOrBlank()) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenWebVpn) {
                    Text("去 WebVPN 登录")
                }
            }
        }
    }
}

@Composable
private fun JwglxtAccountCard(
    loggedIn: Boolean,
    busy: Boolean,
    errorMessage: String?,
    sessionSource: String,
    studentId: String,
    onStudentIdChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenWebVpn: () -> Unit,
    onOpenVpnGuide: () -> Unit
) {
    OutlinedCard(
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (loggedIn) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "教务系统",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (sessionSource == JwglxtSession.SOURCE_WEBVPN) {
                            "已登录 · WebVPN 会话"
                        } else {
                            "已登录 · 教务系统直连"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(
                    onClick = onLogout,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("退出登录")
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "登录教务系统（推荐）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "用学号登录后直接读取你的个人考试与成绩",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = studentId,
                    onValueChange = onStudentIdChange,
                    label = { Text("学号") },
                    enabled = !busy,
                    trailingIcon = {
                        if (studentId.isNotEmpty() && !busy) {
                            IconButton(onClick = { onStudentIdChange("") }) {
                                Icon(
                                    painter = painterResource(Res.drawable.close_24px),
                                    contentDescription = "清除学号",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                var passwordVisible by rememberSaveable { mutableStateOf(false) }

                OutlinedTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    label = { Text("密码") },
                    enabled = !busy,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            enabled = !busy
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (passwordVisible) {
                                        Res.drawable.visibility_off_24px
                                    } else {
                                        Res.drawable.visibility_24px
                                    }
                                ),
                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (!busy && studentId.isNotBlank() && password.isNotEmpty()) {
                                onLogin()
                            }
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = onLogin,
                    enabled = !busy && studentId.isNotBlank() && password.isNotEmpty(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "登录中…",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = "登录",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onOpenWebVpn,
                    enabled = !busy,
                    shape = RoundedCornerShape(YouKeRadius.button),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("校外？通过 WebVPN 登录", fontWeight = FontWeight.Medium)
                }

                VpnGuideHintRow(onOpenVpnGuide = onOpenVpnGuide)
            }
        }
    }
}

@Composable
private fun VpnGuideHintRow(
    onOpenVpnGuide: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(YouKeRadius.control))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onOpenVpnGuide)
            .defaultMinSize(minHeight = 44.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            painter = painterResource(Res.drawable.info_24px),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "校外需先连接学校 VPN（vpn.njupt.edu.cn:8443）",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "查看说明",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun PersonalExamSyncCard(
    onSync: () -> Unit,
    isQuerying: Boolean,
    lastCheckedAt: Long?,
    diff: ExamDiff?
) {
    val checkedLabel = lastCheckedAt?.let(::formatExamCheckedTime) ?: "尚未检查"

    OutlinedCard(
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "个人考试同步",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadge(
                        text = "个人考试",
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    text = "数据来源：教务系统 · 上次检查：$checkedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onSync,
                enabled = !isQuerying,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (isQuerying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "同步中…",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "同步我的考试",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            diff?.takeIf { it.hasChanges }?.let { validDiff ->
                ExamDiffSummaryCard(diff = validDiff)
            }
        }
    }
}

@Composable
private fun ExamSyncCard(
    classCode: String,
    onClassCodeChange: (String) -> Unit,
    onSync: () -> Unit,
    isQuerying: Boolean,
    enabled: Boolean,
    source: String,
    lastCheckedAt: Long?,
    diff: ExamDiff?
) {
    val sourceLabel = source.ifBlank { "教务处" }
    val checkedLabel = lastCheckedAt?.let(::formatExamCheckedTime) ?: "尚未检查"

    OutlinedCard(
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "公开考试安排",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadge(
                        text = sourceLabel,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "公开表（不含个人考场）· 上次检查：$checkedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedTextField(
                value = classCode,
                onValueChange = onClassCodeChange,
                label = { Text("班级代码") },
                placeholder = { Text("如 B241505") },
                trailingIcon = {
                    if (classCode.isNotEmpty()) {
                        IconButton(onClick = { onClassCodeChange("") }) {
                            Icon(
                                painter = painterResource(Res.drawable.close_24px),
                                contentDescription = "清除班级代码",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                supportingText = { Text("旧表需填班级代码；均按课程代码匹配课表，如未匹配请先更新课表并重新查询") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (enabled) onSync()
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = onSync,
                enabled = enabled,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (isQuerying) "同步中…" else "同步考试",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            diff?.takeIf { it.hasChanges }?.let { validDiff ->
                ExamDiffSummaryCard(diff = validDiff)
            }
        }
    }
}

@Composable
private fun ExamDiffSummaryCard(diff: ExamDiff) {
    val changeLines = buildList {
        diff.added.forEach { add("新增：${it.courseName}") }
        diff.updated.forEach { (newItem, _) -> add("变更：${newItem.courseName}") }
        diff.removed.forEach { add("取消：${it.courseName}") }
    }
    val displayLines = if (changeLines.size <= 5) {
        changeLines
    } else {
        changeLines.take(4) + "…等共 ${changeLines.size} 门课程"
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "检测到 ${diff.added.size} 场新增、${diff.updated.size} 场变更、${diff.removed.size} 场取消",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            displayLines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExamSyncResultCard(
    exam: ExamImportItem,
    dayBadge: ExamDayBadgeInfo?,
    selected: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    var roomsExpanded by remember(exam) { mutableStateOf(false) }
    val hasMergedRooms = exam.note?.startsWith("全部考场：") == true
    val seatLine = exam.seat?.trim()?.takeIf { seat ->
        seat.isNotEmpty() && exam.note?.contains(seat) != true
    }?.let { seat ->
        if (seat.startsWith("座位")) seat else "座位号 $seat"
    }

    OutlinedCard(
        onClick = { onToggle(!selected) },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = onToggle
            )
            if (dayBadge != null) {
                ExamCountdownBadge(badge = dayBadge)
                Spacer(modifier = Modifier.width(8.dp))
            } else {
                Spacer(modifier = Modifier.width(4.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                    Row(
                        modifier = if (hasMergedRooms) {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { roomsExpanded = !roomsExpanded }
                                .padding(vertical = 1.dp)
                        } else {
                            Modifier
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "教室：$locationText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (hasMergedRooms) {
                            Text(
                                text = if (roomsExpanded) "收起" else "展开",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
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
                seatLine?.let { seatText ->
                    Text(
                        text = seatText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                exam.note?.takeIf { it.isNotBlank() }?.let { note ->
                    // 合并多考场时默认收起详情，点开教室行或详情行可查看去重后的全部教室
                    val showDetail = !hasMergedRooms || roomsExpanded
                    if (showDetail) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasMergedRooms) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            maxLines = if (roomsExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (hasMergedRooms) {
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { roomsExpanded = false }
                                    .padding(vertical = 2.dp)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    painter = painterResource(Res.drawable.edit_24px),
                    contentDescription = "编辑考试",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ImportedExamCard(
    event: ScheduleEvent,
    dayBadge: ExamDayBadgeInfo?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val timeText = when {
        event.startTime.isNullOrBlank() -> event.date
        event.endTime.isNullOrBlank() -> "${event.date} · ${event.startTime}"
        else -> "${event.date} · ${event.startTime} - ${event.endTime}"
    }
    val dateLocationLine = listOfNotNull(
        timeText.takeIf { it.isNotBlank() },
        event.location?.trim()?.takeIf { it.isNotEmpty() }
    ).joinToString(" · ")
    val cleanedDetail = event.detail?.trim()?.takeIf { detail ->
        detail.isNotEmpty() && !detail.matches(Regex("^\\d{4}-\\d{4}-\\d.*考试$"))
    }
    val secondaryMeta = listOfNotNull(
        event.teacher?.trim()?.takeIf { it.isNotEmpty() },
        cleanedDetail
    ).joinToString(" · ")

    Card(
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = YouKeElevation.none),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (dayBadge != null) {
                        ExamCountdownBadge(badge = dayBadge)
                    }
                }
                if (dateLocationLine.isNotBlank()) {
                    Text(
                        text = dateLocationLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (secondaryMeta.isNotBlank()) {
                    Text(
                        text = secondaryMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.edit_24px),
                    contentDescription = "编辑考试",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.delete_24px),
                    contentDescription = "删除考试",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyNewTableNoCoursesCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "教务处新表不含班级信息，请先在课表里添加课程后再同步",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "当前课表为空，在「课表」页面添加或导入你的课程后，系统将按课程代码匹配考试。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExamSyncErrorCard(
    message: String,
    onRetry: () -> Unit,
    onOpenWebVpn: (() -> Unit)? = null,
    onOpenVpnGuide: (() -> Unit)? = null
) {
    ErrorCard(
        message = if (onOpenVpnGuide != null || onOpenWebVpn != null) {
            "$message\n请连接校园网，或通过 WebVPN（vpn.njupt.edu.cn:8443）登录后自动同步"
        } else {
            message
        },
        retryLabel = "重试",
        onRetry = onRetry,
        secondaryActions = if (onOpenWebVpn != null || onOpenVpnGuide != null) {
            {
                if (onOpenWebVpn != null) {
                    Button(
                        onClick = onOpenWebVpn,
                        shape = RoundedCornerShape(YouKeRadius.button),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text("WebVPN 登录")
                    }
                }
                if (onOpenVpnGuide != null) {
                    TextButton(
                        onClick = onOpenVpnGuide,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    ) {
                        Text("查看说明")
                    }
                }
            }
        } else {
            null
        }
    )
}

private fun isVpnRelatedError(message: String, jwglxtLoggedIn: Boolean): Boolean =
    message.contains("校园网") ||
        message.contains("VPN", ignoreCase = true) ||
        (jwglxtLoggedIn && message.contains("网络"))

private fun ExamImportItem.scheduleLine(): String {
    val timeRange = when {
        startTime.isNullOrBlank() -> null
        endTime.isNullOrBlank() -> startTime
        else -> "$startTime - $endTime"
    }
    return listOfNotNull(date.takeIf { it.isNotBlank() }, timeRange).joinToString(" · ")
}

private fun ExamImportItem.locationLine(): String? {
    val trimmedCampus = campus?.trim()?.takeIf { it.isNotEmpty() }
    val trimmedLocation = location?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        trimmedLocation != null && trimmedCampus != null && !trimmedLocation.startsWith(trimmedCampus) ->
            "$trimmedCampus $trimmedLocation"
        trimmedLocation != null -> trimmedLocation
        else -> trimmedCampus
    }
}

private fun ExamImportItem.metaLine(): String? =
    listOfNotNull(
        students?.let { "人数 $it" },
        college?.trim()?.takeIf { it.isNotEmpty() },
        courseCode?.trim()?.takeIf { it.isNotEmpty() }
    )
        .joinToString(" · ")
        .ifBlank { null }

private fun formatExamCheckedTime(epochMillis: Long): String {
    val localDateTime = Instant.fromEpochMilliseconds(epochMillis)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    val month = localDateTime.month.number.toString().padStart(2, '0')
    val day = localDateTime.day.toString().padStart(2, '0')
    val hour = localDateTime.hour.toString().padStart(2, '0')
    val minute = localDateTime.minute.toString().padStart(2, '0')
    return "${localDateTime.year}-$month-$day $hour:$minute"
}

@Composable
private fun GradeLoginGuideCard() {
    StatusPlaceholder(
        icon = vectorResource(Res.drawable.award_star_24px),
        title = "登录后查看个人成绩与绩点",
        message = "请在上方输入学号和密码登录教务系统，登录后将自动同步最近学期成绩，并支持出分变更提醒。"
    )
}

@Composable
private fun MissingGradeSemestersBannerCard(
    missingSemesters: List<GradeSemesterResult>,
    loading: Boolean,
    onRetry: () -> Unit
) {
    val previewLabels = if (missingSemesters.size <= 3) {
        missingSemesters.joinToString("、") { it.label }
    } else {
        missingSemesters.take(3).joinToString("、") { it.label } + " 等"
    }
    val firstError = missingSemesters.firstNotNullOfOrNull { it.error?.takeIf(String::isNotBlank) }

    Card(
        onClick = onRetry,
        enabled = !loading,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "${missingSemesters.size} 个学期未获取：$previewLabels（可点重试）",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (firstError != null) {
                Text(
                    text = "失败原因：$firstError",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NewGradeBannerCard(newGradeCount: Int) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "本次新增 $newGradeCount 门成绩",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun GradeOverviewCard(
    grades: List<GradeItem>,
    loading: Boolean,
    fetchedAt: Long?,
    onRefresh: () -> Unit
) {
    val overview = remember(grades) { computeGradeOverview(grades) }
    val updatedText = when {
        loading -> "正在刷新…"
        fetchedAt != null -> "上次更新：${formatExamCheckedTime(fetchedAt)}"
        else -> "尚未更新"
    }

    OutlinedCard(
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "学业概览",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = updatedText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !loading
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            painter = painterResource(Res.drawable.refresh_24px),
                            contentDescription = "刷新成绩",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GradeStatCell(
                    label = "总学分",
                    value = formatCompactFloat(overview.totalCredits),
                    modifier = Modifier.weight(1f)
                )
                GradeStatCell(
                    label = "加权平均绩点",
                    value = overview.weightedGpa?.let { formatDecimal(it.toDouble(), 2) } ?: "--",
                    highlight = true,
                    modifier = Modifier.weight(1f)
                )
                GradeStatCell(
                    label = "已出分门数",
                    value = "${overview.courseCount}",
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "统计 ${overview.semesterCount} 个学期 · ${overview.gpaCourseCount} 门有绩点",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "口径以教务系统为准，加权平均绩点仅统计有绩点课程",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun GradeStatCell(
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (highlight) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.ExtraBold,
            color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 成绩列表课程性质筛选项，按教务系统 `kcxzmc` 关键字匹配。
 */
internal enum class GradeCourseTypeFilter(val label: String) {
    ALL("全部"),
    REQUIRED("必修"),
    ELECTIVE("选修"),
    OPTIONAL("任选"),
    PRACTICE("实践");

    fun matches(courseType: String?): Boolean = when (this) {
        ALL -> true
        else -> courseType?.contains(label) == true
    }
}

/**
 * 绩点分档统计结果，用于极简堆叠分布条展示。
 */
internal data class GpaBucketCount(
    val label: String,
    val count: Int
)

/**
 * 按 4.5-5.0 / 4.0-4.4 / 3.5-3.9 / 3.0-3.4 / 2.0-2.9 / <2.0 分档统计课程门数。
 */
internal fun computeGpaDistribution(grades: List<GradeItem>): List<GpaBucketCount> {
    var tier45 = 0
    var tier40 = 0
    var tier35 = 0
    var tier30 = 0
    var tier20 = 0
    var tierLow = 0
    for (item in grades) {
        val gpa = item.gpa
        when {
            gpa != null -> when {
                gpa >= 4.5f -> tier45++
                gpa >= 4.0f -> tier40++
                gpa >= 3.5f -> tier35++
                gpa >= 3.0f -> tier30++
                gpa >= 2.0f -> tier20++
                else -> tierLow++
            }
            isFailingGrade(item) -> tierLow++
        }
    }
    return listOf(
        GpaBucketCount("4.5-5.0", tier45),
        GpaBucketCount("4.0-4.4", tier40),
        GpaBucketCount("3.5-3.9", tier35),
        GpaBucketCount("3.0-3.4", tier30),
        GpaBucketCount("2.0-2.9", tier20),
        GpaBucketCount("<2.0", tierLow)
    )
}

/**
 * 判断课程成绩是否不及格（百分制 < 60、绩点为 0 或文本为「不及格」）。
 */
internal fun isFailingGrade(item: GradeItem): Boolean {
    val numeric = item.scoreNumeric ?: item.score?.trim()?.toFloatOrNull()
    return (numeric != null && numeric < 60f) ||
        (item.gpa != null && item.gpa == 0f) ||
        item.score?.trim() == "不及格"
}

private val GPA_BUCKET_COLORS = listOf(
    Color(0xFF2E7D32),
    Color(0xFF558B2F),
    Color(0xFF1E88E5),
    Color(0xFFFB8C00),
    Color(0xFFF4511E),
    Color(0xFFD32F2F)
)

@Composable
private fun GradeCourseTypeFilterRow(
    selectedFilter: GradeCourseTypeFilter,
    onSelectFilter: (GradeCourseTypeFilter) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(GradeCourseTypeFilter.entries, key = { it.name }) { filter ->
            FilterChip(
                selected = filter == selectedFilter,
                onClick = { onSelectFilter(filter) },
                label = { Text(filter.label, maxLines = 1, softWrap = false) }
            )
        }
    }
}

@Composable
private fun GpaDistributionCard(grades: List<GradeItem>) {
    val buckets = remember(grades) { computeGpaDistribution(grades) }
    val totalCount = buckets.sumOf { it.count }

    OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "绩点分布",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "共 $totalCount 门",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (totalCount == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    buckets.forEachIndexed { index, bucket ->
                        if (bucket.count > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(bucket.count.toFloat())
                                    .fillMaxHeight()
                                    .background(GPA_BUCKET_COLORS[index])
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                buckets.chunked(3).forEachIndexed { rowIdx, rowBuckets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowBuckets.forEachIndexed { colIdx, bucket ->
                            val color = GPA_BUCKET_COLORS[rowIdx * 3 + colIdx]
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Text(
                                    text = "${bucket.label}: ${bucket.count}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeFilteredEmptyCard(filterLabel: String) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "当前筛选「$filterLabel」下暂无课程",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun GradeEmptyCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "本学期暂无成绩",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun GradeSemesterGroupsSection(grades: List<GradeItem>) {
    val groups = remember(grades) {
        grades
            .groupBy { it.semesterKey }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<GradeItem>>> { entry ->
                    val sample = entry.value.firstOrNull()
                    semesterSortPair(sample?.academicYear, sample?.semester, entry.key).first
                }.thenByDescending { entry ->
                    val sample = entry.value.firstOrNull()
                    semesterSortPair(sample?.academicYear, sample?.semester, entry.key).second
                }.thenByDescending { it.key }
            )
    }
    var collapsedKeys by remember { mutableStateOf(emptySet<String>()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        groups.forEach { (semesterKey, items) ->
            val expanded = semesterKey !in collapsedKeys
            val headerTitle = remember(semesterKey, items) {
                formatSemesterTitle(items.firstOrNull(), semesterKey)
            }
            val semesterGpa = remember(items) {
                computeGradeOverview(items).weightedGpa
            }

            OutlinedCard(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                collapsedKeys = if (expanded) {
                                    collapsedKeys + semesterKey
                                } else {
                                    collapsedKeys - semesterKey
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (semesterGpa != null) {
                            Text(
                                text = "GPA ${formatDecimal(semesterGpa.toDouble(), 2)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = "${items.size} 门",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(Res.drawable.arrow_drop_down_24px),
                            contentDescription = if (expanded) "收起" else "展开",
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(if (expanded) 0f else -90f),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            items.forEach { item ->
                                GradeCourseRowCard(item = item)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeCourseRowCard(item: GradeItem) {
    // 优先展示百分制成绩 bfzcj，其次展示文本/等级成绩 cj
    val displayScore = item.scoreNumeric?.let(::formatCompactFloat)
        ?: item.score?.takeIf { it.isNotBlank() }
        ?: "--"
    val isFailed = isFailingGrade(item)

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = YouKeElevation.none),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        shape = RoundedCornerShape(YouKeRadius.control),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isFailed) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "挂科",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
                Text(
                    text = displayScore,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isFailed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }

            val gpaText = item.gpa?.let { formatDecimal(it.toDouble(), 2) } ?: "—"
            val metricParts = listOfNotNull(
                item.credit?.let { "学分 ${formatCompactFloat(it)}" },
                "绩点 $gpaText",
                item.courseType?.takeIf { it.isNotBlank() }
            )
            if (metricParts.isNotEmpty()) {
                Text(
                    text = metricParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val metaParts = listOfNotNull(
                item.teacher?.takeIf { it.isNotBlank() }?.let { "教师：$it" },
                item.scoreDetail?.trim()?.takeIf { it.isNotEmpty() },
                item.score?.takeIf {
                    it.isNotBlank() && item.scoreNumeric != null && it != formatCompactFloat(item.scoreNumeric)
                }?.let { "原始成绩：$it" }
            )
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun formatSemesterTitle(sample: GradeItem?, fallbackKey: String): String {
    val year = sample?.academicYear?.trim()?.takeIf { it.isNotEmpty() }
    val sem = sample?.semester?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        year != null && sem != null -> {
            if (sem.all { it.isDigit() }) "$year 第${sem}学期" else "$year $sem"
        }
        year != null -> year
        else -> fallbackKey
    }
}

private fun formatCompactFloat(value: Float): String {
    val scaled = round(value * 100f).toInt()
    val sign = if (scaled < 0) "-" else ""
    val absScaled = abs(scaled)
    val intPart = absScaled / 100
    val frac = absScaled % 100
    return when {
        frac == 0 -> "$sign$intPart"
        frac % 10 == 0 -> "$sign$intPart.${frac / 10}"
        else -> "$sign$intPart.${frac.toString().padStart(2, '0')}"
    }
}

private fun formatDecimal(value: Double, decimals: Int = 2): String {
    val factor = when (decimals) {
        0 -> 1.0
        1 -> 10.0
        else -> 100.0
    }
    val rounded = round(value * factor).toLong()
    val sign = if (rounded < 0) "-" else ""
    val absRounded = abs(rounded)
    val factorLong = factor.toLong()
    val intPart = absRounded / factorLong
    val fracPart = absRounded % factorLong
    return if (decimals <= 0) {
        "$sign$intPart"
    } else {
        "$sign$intPart.${fracPart.toString().padStart(decimals, '0')}"
    }
}

@Composable
private fun AiGradeAnalysisEntryCard(
    isLoggedIn: Boolean = true,
    hasAnyGrades: Boolean,
    filteredGradeCount: Int,
    filterLabel: String,
    aiAvailability: AiAvailabilityState,
    isAnalyzing: Boolean,
    hasInMemoryResult: Boolean,
    onAnalyzeClick: () -> Unit,
    onConfigureAiClick: () -> Unit
) {
    val canAnalyze = isLoggedIn && filteredGradeCount > 0
    val canOpenAiSettings = !aiAvailability.isReady
    val cardEnabled = canAnalyze || canOpenAiSettings
    val containerColor = if (canAnalyze) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    }
    val subtitle = when {
        !isLoggedIn -> "请先在上方登录教务系统并同步成绩后使用 AI 分析"
        !hasAnyGrades -> "请先同步至少一门成绩后使用 AI 分析"
        filteredGradeCount == 0 -> "当前筛选「$filterLabel」下暂无课程"
        aiAvailability.decryptionError -> "本地 API Key 解密失败，点击前往 AI 设置重新保存"
        !aiAvailability.isEnabled -> "AI 功能尚未开启，点击前往 AI 设置开启"
        !aiAvailability.isReady -> "AI 接口或密钥未配置完整，点击前往 AI 设置"
        isAnalyzing -> "正在分析「$filterLabel」$filteredGradeCount 门成绩…"
        hasInMemoryResult -> "已生成「$filterLabel」分析报告（$filteredGradeCount 门），点击查看"
        else -> "基于「$filterLabel」$filteredGradeCount 门成绩生成学业概览与改进建议"
    }

    OutlinedCard(
        onClick = {
            if (!isLoggedIn) {
                if (canOpenAiSettings) onConfigureAiClick()
                return@OutlinedCard
            }
            if (!canAnalyze) return@OutlinedCard
            if (!aiAvailability.isReady) {
                onConfigureAiClick()
            } else {
                onAnalyzeClick()
            }
        },
        enabled = cardEnabled,
        colors = CardDefaults.outlinedCardColors(
            containerColor = containerColor,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isAnalyzing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    painter = painterResource(Res.drawable.auto_awesome_24px),
                    contentDescription = null,
                    tint = if (canAnalyze) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "AI 分析成绩",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            when {
                !isLoggedIn -> {
                    if (canOpenAiSettings) {
                        OutlinedButton(
                            onClick = onConfigureAiClick,
                            shape = RoundedCornerShape(YouKeRadius.control),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("去设置", fontWeight = FontWeight.Medium)
                        }
                    } else {
                        Text(
                            text = "需登录",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                !canAnalyze -> {
                    Text(
                        text = "暂无数据",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                !aiAvailability.isReady -> {
                    OutlinedButton(
                        onClick = onConfigureAiClick,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("去设置", fontWeight = FontWeight.Medium)
                    }
                }
                else -> {
                    FilledTonalButton(
                        onClick = onAnalyzeClick,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = if (hasInMemoryResult) "查看" else "分析",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GradeAnalysisBottomSheet(
    analysisState: GradeAnalysisUiState,
    onRetry: () -> Unit,
    onReanalyze: () -> Unit,
    onConfigureAi: () -> Unit,
    onDismissRequest: () -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    var copiedHintVisible by remember(analysisState.resultText) { mutableStateOf(false) }

    LaunchedEffect(copiedHintVisible) {
        if (copiedHintVisible) {
            delay(1800)
            copiedHintVisible = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(topStart = YouKeRadius.sheet, topEnd = YouKeRadius.sheet),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = YouKeSpacing.xl)
                .padding(bottom = YouKeSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.auto_awesome_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI 成绩分析",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "范围：${analysisState.filterLabel} · ${analysisState.analyzedCount} 门课程（只读）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!analysisState.isLoading && !analysisState.resultText.isNullOrBlank()) {
                    IconButton(
                        onClick = {
                            @Suppress("DEPRECATION")
                            clipboardManager.setText(AnnotatedString(analysisState.resultText))
                            copiedHintVisible = true
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.content_copy_24px),
                            contentDescription = "复制分析结果",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (!analysisState.isLoading && analysisState.analyzedCount > 0 && analysisState.resultText != null) {
                    TextButton(
                        onClick = onReanalyze,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("重新分析")
                    }
                }
                IconButton(
                    onClick = onDismissRequest,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.close_24px),
                        contentDescription = "关闭",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (copiedHintVisible) {
                Text(
                    text = "已复制分析内容到剪贴板",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            when {
                analysisState.isLoading -> {
                    LoadingPlaceholder(
                        message = "正在分析当前成绩数据…",
                        minHeight = 180.dp
                    )
                }

                analysisState.errorMessage != null -> {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .heightIn(max = 440.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        ErrorCard(
                            message = analysisState.errorMessage,
                            retryLabel = "重试",
                            onRetry = { if (analysisState.analyzedCount > 0) onRetry() else onConfigureAi() },
                            secondaryActions = if (analysisState.needsAiConfig) {
                                {
                                    TextButton(
                                        onClick = onConfigureAi,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text(
                                            text = "前往 AI 设置",
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } else null
                        )
                    }
                }

                !analysisState.resultText.isNullOrBlank() -> {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .heightIn(max = 440.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(YouKeRadius.card),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer {
                                Text(
                                    text = analysisState.resultText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(YouKeSpacing.cardPadding)
                                )
                            }
                        }
                        Text(
                            text = "以上内容仅基于当前传入成绩生成，仅供学习规划参考，不会修改成绩或写入本地数据库。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}
