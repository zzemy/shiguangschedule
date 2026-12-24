package top.zzemy.youke.ui.schedule

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import top.zzemy.youke.Destination
import top.zzemy.youke.data.db.main.CourseTable
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.model.schedule_style.ScheduleModeProto
import top.zzemy.youke.navigation.AddEditCourseChannel
import top.zzemy.youke.navigation.PresetCourseData
import top.zzemy.youke.ui.components.CourseTablePickerDialog
import top.zzemy.youke.ui.components.StackOrderSheetContent
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.components.rememberBottomNavPadding
import top.zzemy.youke.ui.components.toStackOrderEntry
import top.zzemy.youke.ui.schedule.components.CourseDetailBottomSheet
import top.zzemy.youke.ui.schedule.components.FloatingCourseBar
import top.zzemy.youke.ui.schedule.components.ScheduleGrid
import top.zzemy.youke.ui.schedule.components.ScheduleGridActions
import top.zzemy.youke.ui.schedule.components.ScheduleGridStyleComposed
import top.zzemy.youke.ui.schedule.components.ScheduleGridViewState
import top.zzemy.youke.ui.schedule.components.WeekSelectorBottomSheet
import top.zzemy.youke.ui.schedule.components.rememberScheduleGridState
import top.zzemy.youke.ui.schedule.model.MergedCourseBlock
import top.zzemy.youke.ui.schedule.model.WeeklyScheduleUiState
import top.zzemy.youke.ui.schedule.util.StackEntryClickTarget
import top.zzemy.youke.ui.schedule.util.StackOrderUtils
import top.zzemy.youke.ui.theme.LocalIsDarkTheme
import top.zzemy.youke.ui.today.AddScheduleEventBottomSheet
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.action_confirm
import youke.shared.generated.resources.action_go_to_settings
import youke.shared.generated.resources.action_import_schedule
import youke.shared.generated.resources.action_jump_to_today
import youke.shared.generated.resources.action_next_week
import youke.shared.generated.resources.action_previous_week
import youke.shared.generated.resources.action_select_date
import youke.shared.generated.resources.action_select_table
import youke.shared.generated.resources.action_today
import youke.shared.generated.resources.arrow_drop_down_24px
import youke.shared.generated.resources.calendar_month_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.chevron_right_24px
import youke.shared.generated.resources.empty_weekly_schedule_desc
import youke.shared.generated.resources.empty_weekly_schedule_title
import youke.shared.generated.resources.format_week_display
import youke.shared.generated.resources.ic_launcher
import youke.shared.generated.resources.label_section_range_suffix
import youke.shared.generated.resources.snackbar_add_course_within_semester
import youke.shared.generated.resources.snackbar_stack_entry_edit_in_today
import youke.shared.generated.resources.status_semester_not_set_desc
import youke.shared.generated.resources.swap_horiz_24px
import youke.shared.generated.resources.title_add_course
import youke.shared.generated.resources.title_current_week
import youke.shared.generated.resources.title_semester_not_set
import youke.shared.generated.resources.title_vacation
import youke.shared.generated.resources.title_vacation_until_start
import youke.shared.generated.resources.week_days_full_names
import kotlin.time.Clock
import kotlin.time.Instant

private const val INFINITE_PAGER_CENTER = Int.MAX_VALUE / 2

@Composable
fun WeeklyScheduleScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    onNavHideFractionChanged: (Float) -> Unit = {},
    viewModel: WeeklyScheduleViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val isDataReady = remember(uiState.timeSlots) {
        uiState.timeSlots.isNotEmpty()
    }

    Crossfade(
        targetState = isDataReady,
        animationSpec = tween(durationMillis = 300),
        modifier = Modifier.fillMaxSize()
    ) { ready ->
        if (!ready) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(Res.drawable.ic_launcher),
                        contentDescription = null,
                        modifier = Modifier
                            .size(88.dp)
                            .clip(RoundedCornerShape(20.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        } else {
            WeeklyScheduleContentLoaded(
                uiState = uiState,
                viewModel = viewModel,
                onNavigate = onNavigate,
                onNavHideFractionChanged = onNavHideFractionChanged
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeeklyScheduleContentLoaded(
    uiState: WeeklyScheduleUiState,
    viewModel: WeeklyScheduleViewModel,
    onNavigate: (Destination) -> Unit,
    onNavHideFractionChanged: (Float) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    LaunchedEffect(isDark) {
        viewModel.updateDarkTheme(isDark)
    }
    val today = remember {
        Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    }

    val coroutineScope = rememberCoroutineScope()
    val snackbarMsg = stringResource(Res.string.snackbar_add_course_within_semester)
    val stackEntryEventFallbackMsg = stringResource(Res.string.snackbar_stack_entry_edit_in_today)
    val jumpToTodayLabel = stringResource(Res.string.action_jump_to_today)

    val pagerState = rememberPagerState(
        initialPage = INFINITE_PAGER_CENTER,
        pageCount = { Int.MAX_VALUE }
    )

    fun getPreviousOrSameDay(date: LocalDate, targetDayOfWeek: DayOfWeek): LocalDate {
        var current = date
        while (current.dayOfWeek != targetDayOfWeek) {
            current = current.plus(-1, DateTimeUnit.DAY)
        }
        return current
    }

    LaunchedEffect(pagerState.currentPage, uiState.firstDayOfWeek) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { pageIndex ->
                val offsetWeeks = (pageIndex - INFINITE_PAGER_CENTER).toLong()
                val firstDay = DayOfWeek(uiState.firstDayOfWeek)
                val thisMonday = getPreviousOrSameDay(today, firstDay)
                val targetMonday = thisMonday.plus(offsetWeeks * 7, DateTimeUnit.DAY)
                viewModel.updatePagerDate(targetMonday)
            }
    }

    var showWeekSelector by remember { mutableStateOf(false) }
    var showTableSwitcher by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    /** 按周偏移翻页；第 0 页对应今天所在周。 */
    fun scrollByWeeks(offset: Int) {
        val targetPage = (pagerState.currentPage + offset).coerceIn(0, Int.MAX_VALUE - 1)
        coroutineScope.launch {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    /** 跳转到指定日期所在周的页面。 */
    fun jumpToDate(date: LocalDate) {
        val firstDay = DayOfWeek(uiState.firstDayOfWeek)
        val baseFirstDay = getPreviousOrSameDay(today, firstDay)
        val targetFirstDay = getPreviousOrSameDay(date, firstDay)
        val weekOffset = ((targetFirstDay.toEpochDays() - baseFirstDay.toEpochDays()) / 7)
            .coerceIn(
                -INFINITE_PAGER_CENTER.toLong(),
                (Int.MAX_VALUE - 1 - INFINITE_PAGER_CENTER).toLong()
            )
            .toInt()
        coroutineScope.launch {
            pagerState.animateScrollToPage(INFINITE_PAGER_CENTER + weekOffset)
        }
    }

    var isGridHolding by remember { mutableStateOf(false) }
    var selectedBlockForDetail by remember { mutableStateOf<MergedCourseBlock?>(null) }
    var selectedEventForDetail by remember { mutableStateOf<ScheduleEvent?>(null) }
    var stackOrderBlock by remember { mutableStateOf<MergedCourseBlock?>(null) }

    val composedStyle by remember(uiState.style) {
        derivedStateOf { with(ScheduleGridStyleComposed) { uiState.style.toComposedStyle() } }
    }

    val floatingCourse = uiState.floatingCourse

    val floatingDuration by remember(floatingCourse, composedStyle.scheduleMode) {
        derivedStateOf {
            if (floatingCourse != null) {
                val start = floatingCourse.course.startSection?.toFloat() ?: 1f
                val end = floatingCourse.course.endSection?.toFloat() ?: 1f

                if (composedStyle.scheduleMode == ScheduleModeProto.TIME_24H_MODE) {
                    (end - start).coerceAtLeast(1.0f)
                } else {
                    (end - start + 1f).coerceAtLeast(1.0f)
                }
            } else {
                1.0f
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val gridScrollState = rememberScrollState()

    val customTextColor = composedStyle.pageTextColor ?: MaterialTheme.colorScheme.onSurface

    val (displayTitle, titleTextColor) = when {
        !uiState.isSemesterSet || uiState.semesterStartDate == null -> {
            stringResource(Res.string.title_semester_not_set) to MaterialTheme.colorScheme.error
        }
        uiState.daysUntilStart > 0 -> {
            stringResource(Res.string.title_vacation_until_start, uiState.daysUntilStart.toString()) to customTextColor
        }
        uiState.weekIndexInPager != null && uiState.weekIndexInPager in 1..uiState.totalWeeks -> {
            stringResource(Res.string.title_current_week, uiState.weekIndexInPager.toString()) to customTextColor
        }
        else -> {
            stringResource(Res.string.title_vacation) to customTextColor
        }
    }

    val collapseFraction = scrollBehavior.state.collapsedFraction
    val navHideFraction = if (floatingCourse != null) 1f else collapseFraction

    LaunchedEffect(navHideFraction) {
        onNavHideFractionChanged(navHideFraction)
    }

    val systemNavigationBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val baseBottomNavPadding = rememberBottomNavPadding(extraBottom = 0.dp)
    val dynamicBottomOffset = if (floatingCourse != null) {
        systemNavigationBarInset + 84.dp
    } else {
        (baseBottomNavPadding - 88.dp * navHideFraction).coerceAtLeast(systemNavigationBarInset)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}

        uiState.wallpaperPath?.let { path ->
            AsyncImage(
                model = path,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (!uiState.isSemesterSet || uiState.semesterStartDate == null) {
                                            onNavigate(Destination.Settings)
                                        } else {
                                            showWeekSelector = true
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = titleTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (uiState.isSemesterSet && uiState.semesterStartDate != null) {
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(
                                        imageVector = vectorResource(Res.drawable.arrow_drop_down_24px),
                                        contentDescription = null,
                                        tint = titleTextColor.copy(alpha = 0.72f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { scrollByWeeks(-1) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = vectorResource(Res.drawable.chevron_right_24px),
                                    contentDescription = stringResource(Res.string.action_previous_week),
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer(rotationZ = 180f),
                                    tint = customTextColor
                                )
                            }
                            IconButton(
                                onClick = { scrollByWeeks(1) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = vectorResource(Res.drawable.chevron_right_24px),
                                    contentDescription = stringResource(Res.string.action_next_week),
                                    modifier = Modifier.size(20.dp),
                                    tint = customTextColor
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.calendar_month_24px),
                                contentDescription = stringResource(Res.string.action_select_date),
                                tint = customTextColor
                            )
                        }
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { jumpToDate(today) }
                                .semantics { contentDescription = jumpToTodayLabel },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (uiState.wallpaperPath != null) {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.68f)
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                },
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp
                            ) {
                                Text(
                                    text = stringResource(Res.string.action_today),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (uiState.wallpaperPath != null) {
                                        customTextColor
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        IconButton(onClick = { showTableSwitcher = true }) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.swap_horiz_24px),
                                contentDescription = stringResource(Res.string.action_select_table),
                                tint = customTextColor
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                    scrollBehavior = scrollBehavior
                )
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = dynamicBottomOffset)
                )
            }
        ) { scaffoldInnerPadding ->

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .padding(
                        start = scaffoldInnerPadding.calculateStartPadding(LayoutDirection.Ltr),
                        top = scaffoldInnerPadding.calculateTopPadding(),
                        end = scaffoldInnerPadding.calculateEndPadding(LayoutDirection.Ltr)
                    )
                    .fillMaxSize(),
                beyondViewportPageCount = 1,
                userScrollEnabled = !isGridHolding
            ) { pageIndex ->

                val pageMondayDate = remember(pageIndex, uiState.firstDayOfWeek) {
                    val offsetWeeks = (pageIndex - INFINITE_PAGER_CENTER).toLong()
                    val firstDay = DayOfWeek(uiState.firstDayOfWeek)
                    getPreviousOrSameDay(today, firstDay).plus(offsetWeeks * 7, DateTimeUnit.DAY)
                }

                val pageYearString = remember(pageMondayDate) {
                    pageMondayDate.year.toString()
                }

                val pageDateStrings = remember(pageMondayDate) {
                    (0..6).map { i ->
                        val d = pageMondayDate.plus(i.toLong(), DateTimeUnit.DAY)
                        val month = d.month.number.toString().padStart(2, '0')
                        val day = d.day.toString().padStart(2, '0')
                        "$month-$day"
                    }
                }

                val pageTodayIndex = remember(pageMondayDate) {
                    val weekDates = (0..6).map { pageMondayDate.plus(it.toLong(), DateTimeUnit.DAY) }
                    weekDates.indexOf(today)
                }

                val pageCourses = uiState.courseCache[pageMondayDate.toString()] ?: emptyList()
                val gridState = rememberScheduleGridState(gridScrollState = gridScrollState)

                val weekIndex = uiState.weekIndexInPager
                val totalWeeks = uiState.totalWeeks
                val weekStr = if (weekIndex != null && weekIndex in 1..totalWeeks) {
                    stringResource(Res.string.format_week_display, weekIndex)
                } else {
                    null
                }

                val gridViewState = remember(pageDateStrings, pageYearString, uiState, pageCourses, pageTodayIndex, weekStr) {
                    ScheduleGridViewState(
                        dates = pageDateStrings,
                        currentYear = pageYearString,
                        currentWeek = weekStr,
                        timeSlots = uiState.timeSlots,
                        mergedCourses = pageCourses,
                        showWeekends = uiState.showWeekends,
                        todayIndex = pageTodayIndex,
                        firstDayOfWeek = uiState.firstDayOfWeek,
                        currentSectionIndex = if (pageTodayIndex >= 0) uiState.currentSectionIndex else -1
                    )
                }

                val gridActions = remember(uiState, floatingDuration, snackbarMsg) {
                    object : ScheduleGridActions {
                        override fun onCourseBlockClicked(block: MergedCourseBlock) {
                            val courseId = block.courses.firstOrNull()?.course?.id
                            if (courseId == null) {
                                selectedBlockForDetail = block
                                return
                            }
                            coroutineScope.launch {
                                // 补课/考试在周课表中以伪课程渲染，需要回到日程事件编辑而非课程编辑
                                val event = viewModel.findScheduleEvent(courseId)
                                if (event != null) {
                                    selectedEventForDetail = event
                                } else {
                                    selectedBlockForDetail = block
                                }
                            }
                        }

                        override fun onStackBadgeClicked(block: MergedCourseBlock) {
                            stackOrderBlock = block
                        }

                        override fun onGridCellClicked(day: Int, section: Int) {
                            if (floatingCourse != null) {
                                val targetWeek = uiState.weekIndexInPager ?: uiState.currentWeekNumber ?: return
                                val startSec = section.toFloat()
                                val endSec = if (composedStyle.scheduleMode == ScheduleModeProto.TIME_24H_MODE) {
                                    startSec + floatingDuration
                                } else {
                                    startSec + floatingDuration - 1f
                                }

                                coroutineScope.launch {
                                    viewModel.updateCourseTimeByFloatingGesture(
                                        targetWeek = targetWeek,
                                        targetDay = day,
                                        startSection = startSec,
                                        endSection = endSec
                                    )
                                }
                            } else {
                                val currentWeek = uiState.weekIndexInPager ?: 0
                                val isCurrentPageValid = currentWeek in 1..uiState.totalWeeks

                                if (isCurrentPageValid) {
                                    coroutineScope.launch {
                                        val currentWeekSet = setOf(currentWeek)
                                        val presetData = if (composedStyle.scheduleMode == ScheduleModeProto.TIME_24H_MODE) {
                                            val startHour = section.coerceIn(0, 23)
                                            val endHour = (startHour + 1) % 24

                                            val startTimeStr = "${startHour.toString().padStart(2, '0')}:00"
                                            val endTimeStr = "${endHour.toString().padStart(2, '0')}:00"

                                            PresetCourseData(
                                                day = day,
                                                isCustomTime = true,
                                                customStartTime = startTimeStr,
                                                customEndTime = endTimeStr,
                                                presetWeeks = currentWeekSet
                                            )
                                        } else {
                                            PresetCourseData(
                                                day = day,
                                                startSection = section,
                                                endSection = section,
                                                isCustomTime = false,
                                                presetWeeks = currentWeekSet
                                            )
                                        }

                                        AddEditCourseChannel.sendEvent(presetData)
                                        onNavigate(Destination.AddEditCourse())
                                    }
                                } else {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(snackbarMsg)
                                    }
                                }
                            }
                        }

                        override fun onTimeSlotClicked() {
                            onNavigate(Destination.TimeScheduleManagement)
                        }

                        override fun onHoldStateChanged(isHolding: Boolean) {
                            isGridHolding = isHolding
                        }

                        override fun onCourseMovedWithinGrid(
                            block: MergedCourseBlock,
                            newDay: Int,
                            newStartSection: Float,
                            newEndSection: Float
                        ) {
                            val currentWeek = uiState.weekIndexInPager ?: 0
                            if (currentWeek in 1..uiState.totalWeeks) {
                                block.courses.firstOrNull()?.course?.id?.let { courseId ->
                                    coroutineScope.launch {
                                        viewModel.updateCourseTimeByGesture(
                                            courseId = courseId,
                                            targetDay = newDay,
                                            startSection = newStartSection,
                                            endSection = newEndSection
                                        )
                                    }
                                }
                            } else {
                                coroutineScope.launch { snackbarHostState.showSnackbar(snackbarMsg) }
                            }
                        }

                        override fun onCourseTimeAdjusted(
                            block: MergedCourseBlock,
                            newStart: Float,
                            newEnd: Float
                        ) {
                            val currentWeek = uiState.weekIndexInPager ?: 0
                            if (currentWeek in 1..uiState.totalWeeks) {
                                block.courses.firstOrNull()?.course?.id?.let { courseId ->
                                    coroutineScope.launch {
                                        viewModel.updateCourseTimeByGesture(
                                            courseId = courseId,
                                            targetDay = block.day,
                                            startSection = newStart,
                                            endSection = newEnd
                                        )
                                    }
                                }
                            } else {
                                coroutineScope.launch { snackbarHostState.showSnackbar(snackbarMsg) }
                            }
                        }

                        override fun onInitiateFloatingMode(block: MergedCourseBlock) {
                            val targetCourseWrapper = block.courses.firstOrNull()
                            val currentWeek = uiState.weekIndexInPager ?: uiState.currentWeekNumber
                            if (targetCourseWrapper != null && currentWeek != null) {
                                viewModel.enterFloatingMode(
                                    course = targetCourseWrapper,
                                    sourceWeek = currentWeek
                                )
                            }
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    ScheduleGrid(
                        state = gridState,
                        viewState = gridViewState,
                        actions = gridActions,
                        style = composedStyle,
                        bottomContentPadding = dynamicBottomOffset
                    )

                    if (pageCourses.isEmpty() && floatingCourse == null) {
                        val calendarIcon = vectorResource(Res.drawable.calendar_today_24px)
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp, vertical = 32.dp)
                                .widthIn(max = 310.dp)
                        ) {
                            if (!uiState.isSemesterSet || uiState.semesterStartDate == null) {
                                StatusPlaceholder(
                                    icon = calendarIcon,
                                    title = stringResource(Res.string.title_semester_not_set),
                                    message = stringResource(Res.string.status_semester_not_set_desc),
                                    primaryActionLabel = stringResource(Res.string.action_go_to_settings),
                                    onPrimaryAction = { onNavigate(Destination.Settings) },
                                    secondaryActionLabel = stringResource(Res.string.action_import_schedule),
                                    onSecondaryAction = { onNavigate(Destination.CourseTableConversion) }
                                )
                            } else {
                                StatusPlaceholder(
                                    icon = calendarIcon,
                                    title = stringResource(Res.string.empty_weekly_schedule_title),
                                    message = stringResource(Res.string.empty_weekly_schedule_desc),
                                    primaryActionLabel = stringResource(Res.string.title_add_course),
                                    onPrimaryAction = { onNavigate(Destination.AddEditCourse()) },
                                    secondaryActionLabel = stringResource(Res.string.action_import_schedule),
                                    onSecondaryAction = { onNavigate(Destination.CourseTableConversion) }
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingCourseBar(
            floatingCourse = floatingCourse,
            onCancelClick = { viewModel.exitFloatingMode() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp + systemNavigationBarInset)
        )
    }

    // 周次选择弹窗
    if (showWeekSelector) {
        WeekSelectorBottomSheet(
            totalWeeks = uiState.totalWeeks,
            currentWeek = uiState.currentWeekNumber ?: 1,
            selectedWeek = uiState.weekIndexInPager ?: (uiState.currentWeekNumber ?: 1),
            onWeekSelected = { week ->
                val currentWeekAtPage = uiState.weekIndexInPager ?: 1
                val offset = week - currentWeekAtPage
                coroutineScope.launch {
                    pagerState.animateScrollToPage(pagerState.currentPage + offset)
                }
                showWeekSelector = false
            },
            onDismissRequest = { showWeekSelector = false }
        )
    }

    // 日期选择弹窗：确认后跳转到所选日期所在周
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = datePickerState.selectedDateMillis != null,
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val selectedDate = Instant.fromEpochMilliseconds(millis)
                                .toLocalDateTime(TimeZone.UTC)
                                .date
                            jumpToDate(selectedDate)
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
            DatePicker(state = datePickerState)
        }
    }

    // 课表切换弹窗
    if (showTableSwitcher) {
        CourseTablePickerDialog(
            title = stringResource(Res.string.action_select_table),
            onDismissRequest = { showTableSwitcher = false },
            onTableSelected = { table: CourseTable ->
                viewModel.switchCourseTable(table.id)
                showTableSwitcher = false
            }
        )
    }

    // 课程详情弹窗
    if (selectedBlockForDetail != null) {
        val detailBlock = selectedBlockForDetail!!
        CourseDetailBottomSheet(
            block = detailBlock,
            onDismissRequest = { selectedBlockForDetail = null },
            onEditClick = { courseId ->
                selectedBlockForDetail = null
                coroutineScope.launch {
                    // 混合冲突块切到补课/考试伪课程时，仍需路由到日程编辑抽屉而非课程编辑页
                    val event = viewModel.findScheduleEvent(courseId)
                    if (event != null) {
                        selectedEventForDetail = event
                    } else {
                        onNavigate(Destination.AddEditCourse(courseId = courseId))
                    }
                }
            },
            colorIndex = detailBlock.courses.firstOrNull()?.course?.colorInt ?: 0,
            colorPalette = uiState.style.courseColorMaps,
            onColorChange = { courseId, idx ->
                viewModel.updateCourseColor(courseId, idx)
            }
        )
    }

    // 补课/考试详情弹窗（复用日程事件编辑抽屉，提供保存与删除）
    selectedEventForDetail?.let { event ->
        AddScheduleEventBottomSheet(
            defaultDate = event.date,
            initialEvent = event,
            onDismiss = { selectedEventForDetail = null },
            onImportIcs = {},
            onConfirm = { _, _, _, _, _, _, _, _ -> },
            onUpdate = { updated ->
                viewModel.updateScheduleEvent(updated)
                selectedEventForDetail = null
            },
            onDelete = { target ->
                viewModel.deleteScheduleEvent(target)
                selectedEventForDetail = null
            }
        )
    }

    // 冲突课程堆叠顺序弹窗（点击堆叠角标进入）
    val blockForStackOrder = stackOrderBlock
    if (blockForStackOrder != null) {
        val clusterCourses = blockForStackOrder.clusterCourses.ifEmpty { blockForStackOrder.courses }
        // 只让本周生效的课程参与排序，非本周课程不参与层级竞争
        val displayedWeek = uiState.weekIndexInPager
        val stackableCourses = remember(clusterCourses, displayedWeek) {
            if (displayedWeek == null) {
                clusterCourses
            } else {
                clusterCourses.filter { wrapper ->
                    wrapper.weeks.any { it.weekNumber == displayedWeek }
                }.ifEmpty { clusterCourses }
            }
        }
        val weekDays = stringArrayResource(Res.array.week_days_full_names)
        val sectionSuffix = stringResource(Res.string.label_section_range_suffix)
        val entries = remember(stackableCourses, composedStyle.courseColorMaps, isDark, weekDays, sectionSuffix) {
            stackableCourses.map { wrapper ->
                val course = wrapper.course
                val dayText = weekDays.getOrNull(course.day - 1).orEmpty()
                val entryColor = composedStyle.courseColorMaps
                    .getOrNull(course.colorInt)
                    ?.let { if (isDark) it.dark else it.light }
                    ?: Color.Gray
                course.toStackOrderEntry(
                    dayText = dayText,
                    sectionSuffix = sectionSuffix,
                    color = entryColor
                )
            }
        }
        val clusterIds = remember(clusterCourses) { clusterCourses.map { it.course.id } }
        val clusterKey = remember(blockForStackOrder.day, clusterIds) {
            StackOrderUtils.clusterKey(blockForStackOrder.day, clusterIds)
        }

        ModalBottomSheet(
            onDismissRequest = { stackOrderBlock = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            StackOrderSheetContent(
                entries = entries,
                orderIds = StackOrderUtils.findClusterOrder(
                    orders = uiState.style.stackClusterOrders,
                    clusterKey = clusterKey
                ),
                onOrderChange = { newOrder ->
                    viewModel.updateStackClusterOrder(clusterKey, newOrder)
                },
                onDismiss = { stackOrderBlock = null },
                onEntryClick = { entry ->
                    val targetId = entry.courseId
                    stackOrderBlock = null
                    coroutineScope.launch {
                        when (val target = viewModel.resolveStackEntryTarget(targetId)) {
                            is StackEntryClickTarget.CourseEdit -> {
                                onNavigate(Destination.AddEditCourse(courseId = target.courseId))
                            }
                            is StackEntryClickTarget.EventEdit -> {
                                selectedEventForDetail = target.event
                            }
                            StackEntryClickTarget.ScheduleEventFallback -> {
                                snackbarHostState.showSnackbar(stackEntryEventFallbackMsg)
                            }
                        }
                    }
                }
            )
        }
    }
}