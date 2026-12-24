package top.zzemy.youke.ui.settings.holiday

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.zzemy.youke.data.model.Holiday
import top.zzemy.youke.ui.components.LoadingPlaceholder
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.components.YouKeSnackbarHost
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.a11y_delete
import youke.shared.generated.resources.a11y_enter_selection_mode
import youke.shared.generated.resources.a11y_exit_selection_mode
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.action_clear_selected
import youke.shared.generated.resources.action_confirm
import youke.shared.generated.resources.action_select_all
import youke.shared.generated.resources.action_select_date_range
import youke.shared.generated.resources.add_24px
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.close_24px
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.done_all_24px
import youke.shared.generated.resources.holiday_dialog_title_add
import youke.shared.generated.resources.holiday_dialog_title_edit
import youke.shared.generated.resources.holiday_empty_hint
import youke.shared.generated.resources.holiday_field_name
import youke.shared.generated.resources.holiday_included_dates_count_format
import youke.shared.generated.resources.holiday_management_title
import youke.shared.generated.resources.holiday_no_selected_dates
import youke.shared.generated.resources.holiday_picker_hint_range_selected
import youke.shared.generated.resources.holiday_picker_hint_select_end
import youke.shared.generated.resources.holiday_picker_hint_select_start
import youke.shared.generated.resources.holiday_picker_title
import youke.shared.generated.resources.holiday_sync_online
import youke.shared.generated.resources.holiday_type_off
import youke.shared.generated.resources.holiday_type_work
import youke.shared.generated.resources.label_loading
import youke.shared.generated.resources.menu_open_24px
import youke.shared.generated.resources.refresh_24px
import youke.shared.generated.resources.title_selected_items_count
import kotlin.time.Instant

/**
 * 节假日管理主界面
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HolidayManagementScreen(
    onBack: () -> Unit,
    viewModel: HolidayViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    // 弹窗与选择模式状态
    var showEditDialog by remember { mutableStateOf(false) }
    var editingHoliday by remember { mutableStateOf<Holiday?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    val selectedHolidays = remember { mutableStateListOf<Holiday>() }

    // 退出选择模式并清空已选项
    val exitSelection = { isSelectionMode = false; selectedHolidays.clear() }

    // 监听 ViewModel 消息并展示 Snackbar
    LaunchedEffect(uiState.message) {
        uiState.message?.let { snackbarHostState.showSnackbar(it); viewModel.clearMessage() }
    }

    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isSelectionMode) {
                            stringResource(Res.string.title_selected_items_count, selectedHolidays.size)
                        } else {
                            stringResource(Res.string.holiday_management_title)
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (isSelectionMode) exitSelection() else onBack() }) {
                        Icon(
                            imageVector = vectorResource(if (isSelectionMode) Res.drawable.close_24px else Res.drawable.arrow_back_24px),
                            contentDescription = stringResource(if (isSelectionMode) Res.string.action_cancel else Res.string.a11y_back)
                        )
                    }
                },
                actions = {
                    if (isSelectionMode) {
                        // 全选 / 取消全选
                        val isAllSelected = uiState.holidays.isNotEmpty() && selectedHolidays.size == uiState.holidays.size
                        IconButton(onClick = {
                            selectedHolidays.clear()
                            if (!isAllSelected) selectedHolidays.addAll(uiState.holidays)
                        }) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.done_all_24px),
                                contentDescription = stringResource(Res.string.action_select_all)
                            )
                        }
                        // 批量删除
                        IconButton(
                            onClick = { viewModel.deleteHolidays(selectedHolidays.toList()); exitSelection() },
                            enabled = selectedHolidays.isNotEmpty()
                        ) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.delete_24px),
                                contentDescription = stringResource(Res.string.a11y_delete)
                            )
                        }
                    } else {
                        // 在线同步
                        IconButton(onClick = { viewModel.syncFromApi() }, enabled = !uiState.isLoading) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.refresh_24px),
                                contentDescription = stringResource(Res.string.holiday_sync_online)
                            )
                        }
                    }
                    // 切换选择模式
                    IconButton(
                        onClick = { if (isSelectionMode) exitSelection() else isSelectionMode = true },
                        enabled = uiState.holidays.isNotEmpty() || isSelectionMode
                    ) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.menu_open_24px),
                            contentDescription = stringResource(
                                if (isSelectionMode) Res.string.a11y_exit_selection_mode
                                else Res.string.a11y_enter_selection_mode
                            )
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            // 新增按钮（仅在非选择模式显示）
            if (!isSelectionMode) {
                FloatingActionButton(onClick = { editingHoliday = null; showEditDialog = true }) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.add_24px),
                        contentDescription = stringResource(Res.string.holiday_dialog_title_add)
                    )
                }
            }
        },
        snackbarHost = { YouKeSnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (uiState.isLoading && uiState.holidays.isEmpty()) {
                LoadingPlaceholder(
                    message = stringResource(Res.string.label_loading),
                    modifier = Modifier.fillMaxSize()
                )
            } else if (uiState.holidays.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = YouKeSpacing.pageHorizontal),
                    contentAlignment = Alignment.Center
                ) {
                    StatusPlaceholder(
                        title = stringResource(Res.string.holiday_empty_hint),
                        icon = vectorResource(Res.drawable.calendar_today_24px),
                        primaryActionLabel = stringResource(Res.string.holiday_sync_online),
                        onPrimaryAction = { viewModel.syncFromApi() },
                        secondaryActionLabel = stringResource(Res.string.holiday_dialog_title_add),
                        onSecondaryAction = { editingHoliday = null; showEditDialog = true }
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = YouKeSpacing.pageHorizontal,
                        end = YouKeSpacing.pageHorizontal,
                        top = YouKeSpacing.md,
                        bottom = 88.dp + navBarsBottom
                    ),
                    horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                ) {
                    items(uiState.holidays, key = { "${it.name}_${it.isHoliday}_${it.dates.hashCode()}" }) { holiday ->
                        HolidayGridCard(
                            holiday = holiday,
                            isSelected = selectedHolidays.contains(holiday),
                            onClick = {
                                if (isSelectionMode) {
                                    if (!selectedHolidays.remove(holiday)) selectedHolidays.add(holiday)
                                } else {
                                    editingHoliday = holiday
                                    showEditDialog = true
                                }
                            },
                            onLongClick = { if (!isSelectionMode) { isSelectionMode = true; selectedHolidays.add(holiday) } }
                        )
                    }
                }
            }
            if (uiState.isLoading && uiState.holidays.isNotEmpty()) {
                LoadingPlaceholder(
                    message = stringResource(Res.string.label_loading),
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }

    // 编辑/添加对话框
    if (showEditDialog) {
        HolidayEditDialog(
            initialHoliday = editingHoliday,
            onDismiss = { showEditDialog = false },
            onConfirm = { name, isHoliday, dates ->
                viewModel.saveHoliday(name, isHoliday, dates, oldHoliday = editingHoliday)
                showEditDialog = false
            }
        )
    }
}

/**
 * 网格列表中的节假日卡片
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HolidayGridCard(
    holiday: Holiday,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val cardShape = RoundedCornerShape(YouKeRadius.card)
    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = if (isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 112.dp)
            .clip(cardShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(YouKeSpacing.cardCompactPadding),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = holiday.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                StatusBadge(
                    text = stringResource(if (holiday.isHoliday) Res.string.holiday_type_off else Res.string.holiday_type_work),
                    containerColor = if (holiday.isHoliday) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    contentColor = if (holiday.isHoliday) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            // 日期列表预览
            Text(
                text = holiday.dates.sorted().joinToString(", ").ifEmpty { stringResource(Res.string.holiday_no_selected_dates) },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 节假日添加/编辑弹窗（含日期选择）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HolidayEditDialog(
    initialHoliday: Holiday?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, isHoliday: Boolean, dates: Set<LocalDate>) -> Unit
) {
    var name by remember { mutableStateOf(initialHoliday?.name ?: "") }
    var isHoliday by remember { mutableStateOf(initialHoliday?.isHoliday ?: true) }
    val selectedDates = remember { mutableStateListOf<LocalDate>().apply { addAll(initialHoliday?.dates ?: emptySet()) } }
    var showDateRangePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(YouKeRadius.dialog),
        title = {
            Text(
                text = stringResource(if (initialHoliday == null) Res.string.holiday_dialog_title_add else Res.string.holiday_dialog_title_edit),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(Res.string.holiday_field_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(YouKeRadius.control),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)) {
                    FilterChip(
                        selected = isHoliday,
                        onClick = { isHoliday = true },
                        label = { Text(stringResource(Res.string.holiday_type_off), maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = !isHoliday,
                        onClick = { isHoliday = false },
                        label = { Text(stringResource(Res.string.holiday_type_work), maxLines = 1, softWrap = false) }
                    )
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(Res.string.holiday_included_dates_count_format, selectedDates.size),
                            style = MaterialTheme.typography.labelLarge
                        )
                        TextButton(
                            onClick = { showDateRangePicker = true },
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        ) {
                            Text(stringResource(Res.string.action_select_date_range))
                        }
                    }
                    DateChipFlow(dates = selectedDates, onRemove = { selectedDates.remove(it) })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim(), isHoliday, selectedDates.toSet()) },
                enabled = name.isNotBlank() && selectedDates.isNotEmpty()
            ) { Text(stringResource(Res.string.action_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        }
    )

    // 日期范围选择器弹窗
    if (showDateRangePicker) {
        val pickerState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    // 解析选中的日期范围并批量加入已选列表
                    val startMillis = pickerState.selectedStartDateMillis
                    val endMillis = pickerState.selectedEndDateMillis ?: startMillis
                    if (startMillis != null && endMillis != null) {
                        val startDate = Instant.fromEpochMilliseconds(startMillis).toLocalDateTime(TimeZone.UTC).date
                        val endDate = Instant.fromEpochMilliseconds(endMillis).toLocalDateTime(TimeZone.UTC).date
                        var curr = startDate
                        while (curr <= endDate) {
                            if (!selectedDates.contains(curr)) selectedDates.add(curr)
                            curr = LocalDate.fromEpochDays(curr.toEpochDays() + 1)
                        }
                    }
                    showDateRangePicker = false
                }) { Text(stringResource(Res.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 已选日期预览及快速清空区
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(Res.string.holiday_included_dates_count_format, selectedDates.size),
                                style = MaterialTheme.typography.labelMedium
                            )
                            if (selectedDates.isNotEmpty()) {
                                TextButton(onClick = { selectedDates.clear() }, modifier = Modifier.height(28.dp), contentPadding = PaddingValues(0.dp)) {
                                    Text(
                                        text = stringResource(Res.string.action_clear_selected),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        DateChipFlow(dates = selectedDates, onRemove = { selectedDates.remove(it) }, maxHeight = 90.dp)
                    }
                }
                // 原生日期范围选择组件
                DateRangePicker(
                    state = pickerState,
                    title = { Text(stringResource(Res.string.holiday_picker_title), modifier = Modifier.padding(16.dp)) },
                    headline = {
                        val text = when {
                            pickerState.selectedStartDateMillis != null && pickerState.selectedEndDateMillis != null ->
                                stringResource(Res.string.holiday_picker_hint_range_selected)
                            pickerState.selectedStartDateMillis != null ->
                                stringResource(Res.string.holiday_picker_hint_select_end)
                            else ->
                                stringResource(Res.string.holiday_picker_hint_select_start)
                        }
                        Text(text, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * 可复用的流式日期标签展示组件
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun DateChipFlow(
    dates: List<LocalDate>,
    onRemove: (LocalDate) -> Unit,
    maxHeight: Dp? = null
) {
    val sortedDates = remember(dates.toList()) { dates.sorted() }
    if (sortedDates.isEmpty()) {
        Text(
            text = stringResource(Res.string.holiday_no_selected_dates),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
    } else {
        val shouldScroll = maxHeight != null && sortedDates.size > 8
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (shouldScroll) {
                        Modifier
                            .height(maxHeight)
                            .verticalScroll(rememberScrollState())
                    } else Modifier
                )
        ) {
            sortedDates.forEach { date ->
                InputChip(
                    selected = true,
                    onClick = { onRemove(date) },
                    label = { Text(date.toString(), style = MaterialTheme.typography.labelSmall) },
                    trailingIcon = {
                        Icon(
                            imageVector = vectorResource(Res.drawable.close_24px),
                            contentDescription = stringResource(Res.string.a11y_delete),
                            modifier = Modifier.height(12.dp)
                        )
                    }
                )
            }
        }
    }
}