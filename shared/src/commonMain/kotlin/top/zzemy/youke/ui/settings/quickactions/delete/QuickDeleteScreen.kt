package top.zzemy.youke.ui.settings.quickactions.delete

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.components.YouKeSnackbarHost
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.action_confirm
import youke.shared.generated.resources.action_deselect_all
import youke.shared.generated.resources.action_select_all
import youke.shared.generated.resources.action_select_date_range
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.close_24px
import youke.shared.generated.resources.confirm_delete
import youke.shared.generated.resources.course_time_day_section_details_tweak
import youke.shared.generated.resources.course_time_day_time_details_tweak
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.dialog_delete_confirm_msg
import youke.shared.generated.resources.filter_list_24px
import youke.shared.generated.resources.hint_affected_count
import youke.shared.generated.resources.hint_no_selection
import youke.shared.generated.resources.item_quick_delete
import youke.shared.generated.resources.label_day_of_week
import youke.shared.generated.resources.label_dimension_dates
import youke.shared.generated.resources.label_dimension_weeks_days
import youke.shared.generated.resources.label_none
import youke.shared.generated.resources.label_weeks_format
import youke.shared.generated.resources.quick_delete_filter_date_range_hint
import youke.shared.generated.resources.quick_delete_filter_weeks_days_hint
import youke.shared.generated.resources.quick_delete_label_days_prefix
import youke.shared.generated.resources.title_current_week
import youke.shared.generated.resources.title_select_weeks
import youke.shared.generated.resources.week_days_full_names
import kotlin.time.Instant

/**
 * 将 UiTextRes 转化为 Composable 的字符串
 */
@Composable
fun UiTextRes.asString(): String {
    return stringResource(resource, *args.toTypedArray())
}

/**
 * 快速删除界面：支持按“周次+星期”或“日期范围”筛选并批量清理课程。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickDeleteScreen(
    onBack: () -> Unit,
    viewModel: QuickDeleteViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val weekDays = stringArrayResource(Res.array.week_days_full_names)
    val snackbarHostState = remember { SnackbarHostState() }

    // 控制侧边栏和日期选择器的显示状态
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    var showFilterSheet by remember { mutableStateOf(false) }
    var showDateRangePicker by remember { mutableStateOf(false) }

    // 控制二次确认弹窗的显示
    var showConfirmDialog by remember { mutableStateOf(false) }

    // 监听 ViewModel 发送的成功或错误消息，并使用 Snackbar 展示
    val successText = uiState.successMessage?.asString()
    val errorText = uiState.errorMessage?.asString()

    LaunchedEffect(successText, errorText) {
        successText?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.resetMessages()
        }
        errorText?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.resetMessages()
        }
    }

    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        snackbarHost = { YouKeSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.item_quick_delete), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(vectorResource(Res.drawable.arrow_back_24px), stringResource(Res.string.a11y_back))
                    }
                }
            )
        },
        bottomBar = {
            // 仅当有选中的课程受到影响时显示删除按钮
            if (uiState.affectedCourses.isNotEmpty()) {
                Surface(
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        )
                        Button(
                            onClick = { showConfirmDialog = true },
                            shape = RoundedCornerShape(YouKeRadius.button),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(YouKeSpacing.pageHorizontal)
                                .defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(vectorResource(Res.drawable.delete_24px), null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(Res.string.confirm_delete), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(
                start = YouKeSpacing.pageHorizontal,
                end = YouKeSpacing.pageHorizontal,
                top = YouKeSpacing.md,
                bottom = YouKeSpacing.xl + navBarsBottom
            ),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
        ) {
            // 维度一：周次和星期筛选卡片
            item {
                SectionHeader(title = stringResource(Res.string.label_dimension_weeks_days))
                Spacer(Modifier.height(YouKeSpacing.sm))
                OutlinedCard(
                    onClick = { showFilterSheet = true },
                    shape = RoundedCornerShape(YouKeRadius.card)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(vectorResource(Res.drawable.filter_list_24px), null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (uiState.selectedWeeks.isEmpty() || uiState.selectedDays.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.quick_delete_filter_weeks_days_hint),
                                    color = MaterialTheme.colorScheme.outline
                                )
                            } else {
                                val weeksContent = uiState.selectedWeeks.sorted().joinToString(", ")
                                Text(
                                    text = stringResource(Res.string.label_weeks_format, weeksContent),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                val daysContent = uiState.selectedDays.sorted().joinToString("、") { weekDays[it - 1] }
                                Text(
                                    text = stringResource(Res.string.quick_delete_label_days_prefix, daysContent),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                        // 如果有选择内容，显示清除图标
                        if (uiState.selectedWeeks.isNotEmpty() || uiState.selectedDays.isNotEmpty()) {
                            IconButton(onClick = { viewModel.clearWeeksAndDays() }, modifier = Modifier.size(24.dp)) {
                                Icon(vectorResource(Res.drawable.close_24px), null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // 维度二：具体日期范围筛选卡片
            item {
                SectionHeader(title = stringResource(Res.string.label_dimension_dates))
                Spacer(Modifier.height(YouKeSpacing.sm))
                OutlinedCard(
                    onClick = { showDateRangePicker = true },
                    shape = RoundedCornerShape(YouKeRadius.card)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(vectorResource(Res.drawable.calendar_today_24px), null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        val dateText = if (uiState.startDate != null && uiState.endDate != null) {
                            "${uiState.startDate} ~ ${uiState.endDate}"
                        } else {
                            stringResource(Res.string.quick_delete_filter_date_range_hint)
                        }
                        Text(
                            text = dateText,
                            modifier = Modifier.weight(1f),
                            color = if (uiState.startDate != null) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.outline
                        )
                        if (uiState.startDate != null) {
                            IconButton(onClick = { viewModel.clearDateRange() }, modifier = Modifier.size(24.dp)) {
                                Icon(vectorResource(Res.drawable.close_24px), null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // 预览状态提示：显示受影响的记录条数
            item {
                val count = uiState.affectedCourses.size
                Text(
                    text = if (count > 0) stringResource(Res.string.hint_affected_count, count)
                    else stringResource(Res.string.hint_no_selection),
                    color = if (count > 0) MaterialTheme.colorScheme.error else Color.Gray,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            // 平铺显示所有待删除的课程实例预览
            items(uiState.affectedCourses) { previewItem ->
                DeletePreviewCard(previewItem.courseWithWeeks, previewItem.targetWeek)
            }

            item { Spacer(Modifier.height(100.dp)) }
        }
    }

    // 二次确认对话框
    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            shape = RoundedCornerShape(YouKeRadius.dialog),
            title = { Text(stringResource(Res.string.confirm_delete), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(Res.string.dialog_delete_confirm_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        viewModel.executeDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(Res.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            }
        )
    }

    // 底部筛选面板：选择周次（1-20）和星期（1-7）
    if (showFilterSheet) {
        FilterBottomSheet(
            sheetState = sheetState,
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showFilterSheet = false }
        )
    }

    // 原生风格的日期范围选择对话框
    if (showDateRangePicker) {
        DateRangePickerModal(
            onDismiss = { showDateRangePicker = false },
            onConfirm = { start, end ->
                viewModel.setDateRange(start, end)
                showDateRangePicker = false
            }
        )
    }
}

/**
 * 底部筛选抽屉，包含周次多选和星期多选。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterBottomSheet(
    sheetState: SheetState,
    uiState: QuickDeleteUiState,
    viewModel: QuickDeleteViewModel,
    onDismiss: () -> Unit
) {
    val weekDays = stringArrayResource(Res.array.week_days_full_names)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = YouKeRadius.sheet, topEnd = YouKeRadius.sheet),
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = YouKeSpacing.xl)
                .padding(bottom = YouKeSpacing.xl)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                stringResource(Res.string.title_select_weeks),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            FlowRow(
                modifier = Modifier.padding(vertical = YouKeSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
            ) {
                (1..20).forEach { week ->
                    FilterChip(
                        selected = uiState.selectedWeeks.contains(week),
                        onClick = { viewModel.toggleWeek(week) },
                        label = {
                            Box(modifier = Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                                Text(week.toString())
                            }
                        }
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = YouKeSpacing.md), thickness = 0.5.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(Res.string.label_day_of_week),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = {
                    if (uiState.selectedDays.size == 7) viewModel.clearAllDays() else viewModel.selectAllDays()
                }) {
                    Text(if (uiState.selectedDays.size == 7) stringResource(Res.string.action_deselect_all) else stringResource(Res.string.action_select_all))
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
            ) {
                (1..7).forEach { day ->
                    FilterChip(
                        selected = uiState.selectedDays.contains(day),
                        onClick = { viewModel.toggleDay(day) },
                        label = {
                            Box(modifier = Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                                Text(weekDays[day - 1], maxLines = 1, softWrap = false)
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(YouKeSpacing.lg))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(YouKeRadius.button),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(Res.string.action_confirm), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Material 3 风格的日期范围选择器。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangePickerModal(
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit
) {
    val state = rememberDateRangePickerState()

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = state.selectedStartDateMillis?.toLocalDate()
                    val end = state.selectedEndDateMillis?.toLocalDate()
                    if (start != null && end != null) {
                        onConfirm(start, end)
                    }
                },
                enabled = state.selectedEndDateMillis != null
            ) { Text(stringResource(Res.string.action_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier.weight(1f),
            title = {
                Text(
                    modifier = Modifier.padding(16.dp),
                    text = stringResource(Res.string.action_select_date_range)
                )
            }
        )
    }
}

/**
 * 待删除课程的预览卡片，显示课程名称、具体周次和节次/时间信息。
 */
@Composable
fun DeletePreviewCard(
    courseWithWeeks: CourseWithWeeks,
    targetWeek: Int
) {
    val weekDays = stringArrayResource(Res.array.week_days_full_names)
    val course = courseWithWeeks.course

    Card(
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = course.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )

                val weekText = stringResource(Res.string.title_current_week, targetWeek.toString())

                val dayString = weekDays[course.day - 1]
                val detailsText = if (course.isCustomTime) {
                    stringResource(
                        Res.string.course_time_day_time_details_tweak,
                        dayString,
                        course.customStartTime ?: stringResource(Res.string.label_none),
                        course.customEndTime ?: stringResource(Res.string.label_none)
                    )
                } else {
                    stringResource(
                        Res.string.course_time_day_section_details_tweak,
                        dayString,
                        (course.startSection ?: 0).toString(),
                        (course.endSection ?: 0).toString()
                    )
                }

                Text(
                    text = "$weekText · $detailsText",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Icon(vectorResource(Res.drawable.delete_24px), null, tint = MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
        }
    }
}

/**
 * 将 DatePicker 的毫秒值转换为 kotlinx.datetime.LocalDate。
 */
private fun Long.toLocalDate(): LocalDate =
    Instant.fromEpochMilliseconds(this)
        .toLocalDateTime(TimeZone.currentSystemDefault())
        .date