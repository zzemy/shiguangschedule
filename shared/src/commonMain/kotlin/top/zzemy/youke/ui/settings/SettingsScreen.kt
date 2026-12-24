package top.zzemy.youke.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.zzemy.youke.Destination
import top.zzemy.youke.data.model.AiConfig
import top.zzemy.youke.ui.components.NativeNumberPicker
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.components.rememberBottomNavPadding
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.action_confirm
import youke.shared.generated.resources.archive_24px
import youke.shared.generated.resources.auto_awesome_24px
import youke.shared.generated.resources.calendar_month_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.chevron_right_24px
import youke.shared.generated.resources.date_format_year_month_day
import youke.shared.generated.resources.day_of_week_monday
import youke.shared.generated.resources.day_of_week_sunday
import youke.shared.generated.resources.desc_course_conversion
import youke.shared.generated.resources.desc_course_management
import youke.shared.generated.resources.desc_current_week_manual
import youke.shared.generated.resources.desc_first_day_of_week
import youke.shared.generated.resources.desc_manage_course_tables
import youke.shared.generated.resources.desc_more_options
import youke.shared.generated.resources.desc_notification_settings
import youke.shared.generated.resources.desc_personalization
import youke.shared.generated.resources.desc_quick_actions
import youke.shared.generated.resources.desc_schedule_management
import youke.shared.generated.resources.desc_set_start_date
import youke.shared.generated.resources.desc_show_non_current_week
import youke.shared.generated.resources.desc_show_weekends
import youke.shared.generated.resources.desc_total_weeks
import youke.shared.generated.resources.desktop_windows_24px
import youke.shared.generated.resources.dialog_title_manual_set_week
import youke.shared.generated.resources.dialog_title_select_total_weeks
import youke.shared.generated.resources.dialog_title_set_first_day_of_week
import youke.shared.generated.resources.holiday_management_desc
import youke.shared.generated.resources.holiday_management_title
import youke.shared.generated.resources.item_course_conversion
import youke.shared.generated.resources.item_course_management
import youke.shared.generated.resources.item_current_week
import youke.shared.generated.resources.item_first_day_of_week
import youke.shared.generated.resources.item_more_options
import youke.shared.generated.resources.item_personalization
import youke.shared.generated.resources.item_quick_actions
import youke.shared.generated.resources.item_set_start_date
import youke.shared.generated.resources.item_show_non_current_week
import youke.shared.generated.resources.item_show_weekends
import youke.shared.generated.resources.item_total_weeks
import youke.shared.generated.resources.list_alt_24px
import youke.shared.generated.resources.more_horiz_24px
import youke.shared.generated.resources.palette_24px
import youke.shared.generated.resources.phone_android_24px
import youke.shared.generated.resources.schedule_24px
import youke.shared.generated.resources.section_title_advanced_features
import youke.shared.generated.resources.section_title_general_settings
import youke.shared.generated.resources.status_current_week_format
import youke.shared.generated.resources.status_not_set
import youke.shared.generated.resources.status_set_start_date_first
import youke.shared.generated.resources.status_total_weeks_format
import youke.shared.generated.resources.swap_horiz_24px
import youke.shared.generated.resources.sync_alt_24px
import youke.shared.generated.resources.title_course_notification_settings
import youke.shared.generated.resources.title_manage_course_tables
import youke.shared.generated.resources.title_schedule_management
import youke.shared.generated.resources.title_schedule_settings
import youke.shared.generated.resources.title_vacation
import youke.shared.generated.resources.tune_24px
import youke.shared.generated.resources.update_24px
import youke.shared.generated.resources.visibility_24px

private val SETTING_PADDING = 16.dp
private val SECTION_SPACING = 16.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    val bottomPadding = rememberBottomNavPadding(extraBottom = YouKeSpacing.lg)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.title_schedule_settings),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        if (!uiState.isReady) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding))
        } else {
            val appSettings = uiState.appSettings
            val courseTableConfig = uiState.courseConfig
            val displayCurrentWeek = uiState.currentWeek

            val showWeekends = courseTableConfig?.showWeekends ?: false
            val semesterStartDateString = courseTableConfig?.semesterStartDate
            val semesterTotalWeeks = courseTableConfig?.semesterTotalWeeks ?: 20
            val firstDayOfWeekInt = courseTableConfig?.firstDayOfWeek ?: DayOfWeek.MONDAY.isoDayNumber

            val semesterStartDate: LocalDate? = remember(semesterStartDateString) {
                semesterStartDateString?.let {
                    try {
                        LocalDate.parse(it)
                    } catch (e: Exception) {
                        null
                    }
                }
            }

            var showTotalWeeksDialog by remember { mutableStateOf(false) }
            var showManualWeekDialog by remember { mutableStateOf(false) }
            var showDatePickerModal by remember { mutableStateOf(false) }
            var showFirstDayOfWeekDialog by remember { mutableStateOf(false) }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = SETTING_PADDING),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SECTION_SPACING),
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = bottomPadding
                )
            ) {
                item {
                    GeneralSettingsSection(
                        showNonCurrentWeek = appSettings.showNonCurrentWeekCourses,
                        onShowNonCurrentWeekChanged = { isChecked -> viewModel.onShowNonCurrentWeekChanged(isChecked) },
                        showWeekends = showWeekends,
                        onShowWeekendsChanged = { isChecked -> viewModel.onShowWeekendsChanged(isChecked) },
                        semesterStartDate = semesterStartDate,
                        semesterTotalWeeks = semesterTotalWeeks,
                        firstDayOfWeekInt = firstDayOfWeekInt,
                        displayCurrentWeek = displayCurrentWeek,
                        onSemesterStartDateClick = { showDatePickerModal = true },
                        onSemesterTotalWeeksClick = { showTotalWeeksDialog = true },
                        onManualWeekClick = { showManualWeekDialog = true },
                        onFirstDayOfWeekClick = { showFirstDayOfWeekDialog = true },
                        onQuickActionsClick = { onNavigate(Destination.QuickActions) }
                    )
                }
                item {
                    AdvancedSettingsSection(
                        aiConfig = uiState.aiConfig,
                        onNavigate = onNavigate
                    )
                }
            }

            if (showDatePickerModal) {
                val datePickerState = rememberDatePickerState(
                    initialSelectedDateMillis = remember(semesterStartDate) {
                        semesterStartDate?.let {
                            LocalDate(it.year, it.month.number, it.day)
                                .atStartOfDayIn(TimeZone.UTC)
                                .toEpochMilliseconds()
                        }
                    }
                )

                DatePickerDialog(
                    onDismissRequest = { showDatePickerModal = false },
                    confirmButton = {
                        TextButton(onClick = {
                            datePickerState.selectedDateMillis?.let { viewModel.onSemesterStartDateSelected(it) }
                            showDatePickerModal = false
                        }) {
                            Text(stringResource(Res.string.action_confirm))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDatePickerModal = false }) {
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

            if (showTotalWeeksDialog) {
                NumberPickerDialog(
                    title = stringResource(Res.string.dialog_title_select_total_weeks),
                    range = 1..30,
                    initialValue = semesterTotalWeeks,
                    onDismiss = { showTotalWeeksDialog = false },
                    onConfirm = { selectedWeeks ->
                        viewModel.onSemesterTotalWeeksSelected(selectedWeeks)
                        showTotalWeeksDialog = false
                    }
                )
            }

            if (showManualWeekDialog) {
                ManualWeekPickerDialog(
                    totalWeeks = semesterTotalWeeks,
                    currentWeek = displayCurrentWeek,
                    onDismiss = { showManualWeekDialog = false },
                    onConfirm = { weekNumber ->
                        viewModel.onCurrentWeekManuallySet(weekNumber)
                        showManualWeekDialog = false
                    }
                )
            }

            if (showFirstDayOfWeekDialog) {
                DayOfWeekPickerDialog(
                    initialDayOfWeekInt = firstDayOfWeekInt,
                    onDismiss = { showFirstDayOfWeekDialog = false },
                    onConfirm = { selectedDayInt ->
                        viewModel.onFirstDayOfWeekSelected(selectedDayInt)
                        showFirstDayOfWeekDialog = false
                    }
                )
            }
        }
    }
}

/**
 * 通用设置卡片
 */
@Composable
private fun GeneralSettingsSection(
    showNonCurrentWeek: Boolean,
    onShowNonCurrentWeekChanged: (Boolean) -> Unit,
    showWeekends: Boolean,
    onShowWeekendsChanged: (Boolean) -> Unit,
    semesterStartDate: LocalDate?,
    semesterTotalWeeks: Int,
    firstDayOfWeekInt: Int,
    displayCurrentWeek: Int?,
    onSemesterStartDateClick: () -> Unit,
    onSemesterTotalWeeksClick: () -> Unit,
    onManualWeekClick: () -> Unit,
    onFirstDayOfWeekClick: () -> Unit,
    onQuickActionsClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = stringResource(Res.string.section_title_general_settings),
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(YouKeRadius.cardLarge),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            border = BorderStroke(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.visibility_24px),
                    title = stringResource(Res.string.item_show_non_current_week),
                    subtitle = stringResource(Res.string.desc_show_non_current_week),
                    onClick = { onShowNonCurrentWeekChanged(!showNonCurrentWeek) }
                ) {
                    Switch(checked = showNonCurrentWeek, onCheckedChange = onShowNonCurrentWeekChanged)
                }
                SettingGroupDivider()

                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.calendar_month_24px),
                    title = stringResource(Res.string.item_show_weekends),
                    subtitle = stringResource(Res.string.desc_show_weekends),
                    onClick = { onShowWeekendsChanged(!showWeekends) }
                ) {
                    Switch(checked = showWeekends, onCheckedChange = onShowWeekendsChanged)
                }
                SettingGroupDivider()

                val formattedDate = semesterStartDate?.let {
                    stringResource(
                        Res.string.date_format_year_month_day,
                        it.year.toString(),
                        it.month.number.toString(),
                        it.day.toString()
                    )
                } ?: stringResource(Res.string.status_not_set)

                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.calendar_today_24px),
                    title = stringResource(Res.string.item_set_start_date),
                    subtitle = stringResource(Res.string.desc_set_start_date),
                    valueText = formattedDate,
                    onClick = onSemesterStartDateClick
                )
                SettingGroupDivider()

                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.schedule_24px),
                    title = stringResource(Res.string.item_total_weeks),
                    subtitle = stringResource(Res.string.desc_total_weeks),
                    valueText = stringResource(Res.string.status_total_weeks_format, semesterTotalWeeks),
                    onClick = onSemesterTotalWeeksClick
                )
                SettingGroupDivider()

                val weekStatusText = when {
                    semesterStartDate == null -> stringResource(Res.string.status_set_start_date_first)
                    displayCurrentWeek == null -> stringResource(Res.string.title_vacation)
                    else -> stringResource(Res.string.status_current_week_format, displayCurrentWeek)
                }

                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.update_24px),
                    title = stringResource(Res.string.item_current_week),
                    subtitle = stringResource(Res.string.desc_current_week_manual),
                    valueText = weekStatusText,
                    onClick = onManualWeekClick
                )
                SettingGroupDivider()

                val dayText = when (firstDayOfWeekInt) {
                    DayOfWeek.MONDAY.isoDayNumber -> stringResource(Res.string.day_of_week_monday)
                    DayOfWeek.SUNDAY.isoDayNumber -> stringResource(Res.string.day_of_week_sunday)
                    else -> stringResource(Res.string.day_of_week_monday)
                }

                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.tune_24px),
                    title = stringResource(Res.string.item_first_day_of_week),
                    subtitle = stringResource(Res.string.desc_first_day_of_week),
                    valueText = dayText,
                    onClick = onFirstDayOfWeekClick
                )
                SettingGroupDivider()

                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.swap_horiz_24px),
                    title = stringResource(Res.string.item_quick_actions),
                    subtitle = stringResource(Res.string.desc_quick_actions),
                    onClick = onQuickActionsClick
                )
            }
        }
    }
}

/**
 * 高级功能卡片
 */
@Composable
private fun AdvancedSettingsSection(
    aiConfig: AiConfig,
    onNavigate: (Destination) -> Unit
) {
    var showWidgetGuideDialog by remember { mutableStateOf(false) }
    val aiStatusText = when {
        !aiConfig.enabled -> "未开启"
        !aiConfig.isConfigured -> "未配置密钥"
        else -> "已启用 · ${aiConfig.model}"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionHeader(
            title = stringResource(Res.string.section_title_advanced_features),
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(YouKeRadius.cardLarge),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            border = BorderStroke(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.sync_alt_24px),
                    title = stringResource(Res.string.item_course_conversion),
                    subtitle = stringResource(Res.string.desc_course_conversion),
                    onClick = { onNavigate(Destination.CourseTableConversion) }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.schedule_24px),
                    title = stringResource(Res.string.title_course_notification_settings),
                    subtitle = stringResource(Res.string.desc_notification_settings),
                    onClick = { onNavigate(Destination.NotificationSettings) }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.archive_24px),
                    title = stringResource(Res.string.title_manage_course_tables),
                    subtitle = stringResource(Res.string.desc_manage_course_tables),
                    onClick = { onNavigate(Destination.ManageCourseTables) }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.list_alt_24px),
                    title = stringResource(Res.string.item_course_management),
                    subtitle = stringResource(Res.string.desc_course_management),
                    onClick = { onNavigate(Destination.CourseManagementList) }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.calendar_month_24px),
                    title = stringResource(Res.string.title_schedule_management),
                    subtitle = stringResource(Res.string.desc_schedule_management),
                    onClick = { onNavigate(Destination.TimeScheduleManagement) }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.palette_24px),
                    title = stringResource(Res.string.item_personalization),
                    subtitle = stringResource(Res.string.desc_personalization),
                    onClick = { onNavigate(Destination.StyleSettings) }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.desktop_windows_24px),
                    title = "桌面小组件外观",
                    subtitle = "自定义小组件背景色、透明度、深色模式与字体缩放",
                    onClick = { onNavigate(Destination.WidgetStyleSettings) }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.phone_android_24px),
                    title = "添加桌面小组件",
                    subtitle = "查看如何长按桌面添加「下节课 / 下一场考试」等小组件",
                    onClick = { showWidgetGuideDialog = true }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.calendar_today_24px),
                    title = stringResource(Res.string.holiday_management_title),
                    subtitle = stringResource(Res.string.holiday_management_desc),
                    onClick = { onNavigate(Destination.HolidayManagement) }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.auto_awesome_24px),
                    title = "AI 智能识别",
                    subtitle = aiStatusText,
                    onClick = { onNavigate(Destination.AiSettings) }
                )
                SettingGroupDivider()
                SettingItem(
                    leadingIcon = vectorResource(Res.drawable.more_horiz_24px),
                    title = stringResource(Res.string.item_more_options),
                    subtitle = stringResource(Res.string.desc_more_options),
                    onClick = { onNavigate(Destination.MoreOptions) }
                )
            }
        }
    }

    if (showWidgetGuideDialog) {
        AlertDialog(
            onDismissRequest = { showWidgetGuideDialog = false },
            title = { Text("添加桌面小组件") },
            text = {
                Text(
                    text = "请按以下步骤将小组件添加到手机桌面：\n\n" +
                        "1. 返回手机桌面，在空白处长按（或双指捏合）进入桌面编辑模式；\n" +
                        "2. 点击底部的「添加工具」「小组件」或「微件」入口；\n" +
                        "3. 找到「邮课」，选择「下节课 / 下一场考试 (4x2)」或其他课表小组件；\n" +
                        "4. 长按并拖动到桌面空位松手即可完成添加。\n\n" +
                        "提示：若长时间未自动刷新，可在系统设置中允许应用自启动或取消电池优化限制。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showWidgetGuideDialog = false }) {
                    Text(stringResource(Res.string.action_confirm))
                }
            }
        )
    }
}

@Composable
private fun SettingGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    )
}

/**
 * 封装单个设置项的可组合函数，统一图标容器、标题副标题层级与右侧对齐。
 */
@Composable
private fun SettingItem(
    leadingIcon: ImageVector,
    title: String,
    subtitle: String,
    valueText: String? = null,
    trailingIcon: ImageVector = vectorResource(Res.drawable.chevron_right_24px),
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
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
        if (trailingContent != null) {
            trailingContent()
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!valueText.isNullOrBlank()) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * 手动周数选择器对话框
 */
@Composable
fun ManualWeekPickerDialog(
    totalWeeks: Int,
    currentWeek: Int?,
    onDismiss: () -> Unit,
    onConfirm: (Int?) -> Unit
) {
    val optionOnVacationText = stringResource(Res.string.title_vacation)

    val weekOptions = listOf(optionOnVacationText) + (1..totalWeeks).map {
        stringResource(Res.string.status_current_week_format, it)
    }

    val initialSelectedValue = when (currentWeek) {
        null -> optionOnVacationText
        else -> stringResource(Res.string.status_current_week_format, currentWeek)
    }

    var dialogSelectedValue by remember { mutableStateOf(initialSelectedValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.dialog_title_manual_set_week)) },
        text = {
            NativeNumberPicker(
                values = weekOptions,
                selectedValue = dialogSelectedValue,
                onValueChange = { newValue ->
                    dialogSelectedValue = newValue
                },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                val weekNumber = if (dialogSelectedValue == optionOnVacationText) {
                    null
                } else {
                    dialogSelectedValue.filter { it.isDigit() }.toIntOrNull()
                }
                onConfirm(weekNumber)
            }) {
                Text(stringResource(Res.string.action_confirm))
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        }
    )
}

/**
 * 每周起始日选择器对话框
 */
@Composable
fun DayOfWeekPickerDialog(
    initialDayOfWeekInt: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val dayOfWeekMondayText = stringResource(Res.string.day_of_week_monday)
    val dayOfWeekSundayText = stringResource(Res.string.day_of_week_sunday)

    val dayOptionsMap = mapOf(
        dayOfWeekMondayText to DayOfWeek.MONDAY.isoDayNumber,
        dayOfWeekSundayText to DayOfWeek.SUNDAY.isoDayNumber
    )
    val dayOptions = dayOptionsMap.keys.toList()

    val initialSelectedDayText = dayOptionsMap.entries.firstOrNull { it.value == initialDayOfWeekInt }?.key
        ?: dayOfWeekMondayText

    var dialogSelectedText by remember { mutableStateOf(initialSelectedDayText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.dialog_title_set_first_day_of_week)) },
        text = {
            NativeNumberPicker(
                values = dayOptions,
                selectedValue = dialogSelectedText,
                onValueChange = { newValue ->
                    dialogSelectedText = newValue
                },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                val selectedDayInt = dayOptionsMap[dialogSelectedText] ?: DayOfWeek.MONDAY.isoDayNumber
                onConfirm(selectedDayInt)
            }) {
                Text(stringResource(Res.string.action_confirm))
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        }
    )
}

/**
 * 数字选择器对话框
 */
@Composable
private fun NumberPickerDialog(
    title: String,
    range: IntRange,
    initialValue: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var dialogSelectedValue by remember { mutableIntStateOf(initialValue.coerceIn(range)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            NativeNumberPicker(
                values = range.toList(),
                selectedValue = initialValue.coerceIn(range),
                onValueChange = { newValue ->
                    dialogSelectedValue = newValue
                },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(dialogSelectedValue) }) {
                Text(stringResource(Res.string.action_confirm))
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        }
    )
}