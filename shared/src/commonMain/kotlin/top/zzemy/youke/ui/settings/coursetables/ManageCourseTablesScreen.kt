package top.zzemy.youke.ui.settings.coursetables

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.zzemy.youke.data.db.main.CourseTable
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.components.ToastManager
import top.zzemy.youke.ui.components.YouKeSnackbarHost
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_add_new_table
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.a11y_delete
import youke.shared.generated.resources.a11y_edit
import youke.shared.generated.resources.a11y_save
import youke.shared.generated.resources.action_add
import youke.shared.generated.resources.action_auto_assign_distinct_colors
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.add_24px
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.calendar_month_24px
import youke.shared.generated.resources.confirm_delete
import youke.shared.generated.resources.course_table_created_at_prefix
import youke.shared.generated.resources.course_table_id_prefix
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.dialog_text_confirm_delete
import youke.shared.generated.resources.dialog_title_add_table
import youke.shared.generated.resources.dialog_title_edit_table
import youke.shared.generated.resources.edit_24px
import youke.shared.generated.resources.label_current_table
import youke.shared.generated.resources.label_table_name
import youke.shared.generated.resources.palette_24px
import youke.shared.generated.resources.snackbar_auto_assign_colors_unchanged
import youke.shared.generated.resources.snackbar_auto_assign_colors_updated
import youke.shared.generated.resources.text_no_tables_hint
import youke.shared.generated.resources.title_manage_course_tables
import youke.shared.generated.resources.toast_add_table_success
import youke.shared.generated.resources.toast_delete_last_table_failed
import youke.shared.generated.resources.toast_delete_table_success
import youke.shared.generated.resources.toast_edit_table_success
import youke.shared.generated.resources.toast_name_empty
import youke.shared.generated.resources.toast_switch_table_success
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageCourseTablesScreen(
    onBack: () -> Unit,
    viewModel: ManageCourseTablesViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    var showAddTableDialog by remember { mutableStateOf(false) }
    var newTableName by remember { mutableStateOf("") }

    var showEditTableDialog by remember { mutableStateOf(false) }
    var editingTableInfo by remember { mutableStateOf<CourseTable?>(null) }
    var editedTableName by remember { mutableStateOf("") }

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var tableToDelete by remember { mutableStateOf<CourseTable?>(null) }

    val titleManageTables = stringResource(Res.string.title_manage_course_tables)
    val a11yBack = stringResource(Res.string.a11y_back)
    val a11yAddNewTable = stringResource(Res.string.a11y_add_new_table)
    val textNoTablesHint = stringResource(Res.string.text_no_tables_hint)
    val dialogTitleAddTable = stringResource(Res.string.dialog_title_add_table)
    val labelTableName = stringResource(Res.string.label_table_name)
    val actionAdd = stringResource(Res.string.action_add)
    val actionCancel = stringResource(Res.string.action_cancel)
    val toastNameEmpty = stringResource(Res.string.toast_name_empty)
    val toastEditSuccess = stringResource(Res.string.toast_edit_table_success)
    val dialogTitleEditTable = stringResource(Res.string.dialog_title_edit_table)
    val a11ySave = stringResource(Res.string.a11y_save)
    val dialogTitleConfirmDelete = stringResource(Res.string.confirm_delete)
    val actionDelete = stringResource(Res.string.a11y_delete)
    val toastDeleteLastFailed = stringResource(Res.string.toast_delete_last_table_failed)
    val autoAssignButtonText = stringResource(Res.string.action_auto_assign_distinct_colors)
    val snackbarHostState = remember { SnackbarHostState() }
    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LaunchedEffect(viewModel) {
        viewModel.autoAssignResultFlow.collect { updatedCount ->
            val msg = if (updatedCount > 0) {
                getString(Res.string.snackbar_auto_assign_colors_updated, updatedCount)
            } else {
                getString(Res.string.snackbar_auto_assign_colors_unchanged)
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = titleManageTables,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(vectorResource(Res.drawable.arrow_back_24px), contentDescription = a11yBack)
                    }
                }
            )
        },
        snackbarHost = {
            YouKeSnackbarHost(hostState = snackbarHostState)
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddTableDialog = true }) {
                Icon(vectorResource(Res.drawable.add_24px), contentDescription = a11yAddNewTable)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = YouKeSpacing.pageHorizontal),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (uiState.courseTables.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    StatusPlaceholder(
                        title = textNoTablesHint,
                        icon = vectorResource(Res.drawable.calendar_month_24px),
                        primaryActionLabel = actionAdd,
                        onPrimaryAction = { showAddTableDialog = true }
                    )
                }
            } else {
                if (!uiState.currentActiveTableId.isNullOrBlank()) {
                    FilledTonalButton(
                        onClick = { viewModel.autoAssignDistinctColorsForCurrentTable() },
                        enabled = !uiState.isAutoAssigningColors,
                        shape = RoundedCornerShape(YouKeRadius.button),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .padding(top = YouKeSpacing.md)
                    ) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.palette_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = autoAssignButtonText, fontWeight = FontWeight.SemiBold)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        top = YouKeSpacing.md,
                        bottom = 88.dp + navBarsBottom
                    ),
                    verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                ) {
                    items(uiState.courseTables, key = { it.id }) { tableInfo ->
                        val isSelected = tableInfo.id == uiState.currentActiveTableId
                        val switchSuccessMsg = stringResource(Res.string.toast_switch_table_success, tableInfo.name)

                        CourseTableCard(
                            tableInfo = tableInfo,
                            isSelected = isSelected,
                            onDeleteClick = {
                                tableToDelete = it
                                showDeleteConfirmDialog = true
                            },
                            onEditClick = {
                                editingTableInfo = it
                                editedTableName = it.name
                                showEditTableDialog = true
                            },
                            onCardClick = {
                                viewModel.switchCourseTable(it.id)
                                ToastManager.show(switchSuccessMsg)
                            }
                        )
                    }
                }
            }
        }

        if (showAddTableDialog) {
            val addSuccessMsg = stringResource(Res.string.toast_add_table_success, newTableName)
            AlertDialog(
                onDismissRequest = {
                    showAddTableDialog = false
                    newTableName = ""
                },
                shape = RoundedCornerShape(YouKeRadius.dialog),
                title = { Text(dialogTitleAddTable, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = newTableName,
                        onValueChange = { newTableName = it },
                        label = { Text(labelTableName) },
                        singleLine = true,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newTableName.isNotBlank()) {
                                viewModel.createNewCourseTable(newTableName)
                                ToastManager.show(addSuccessMsg)
                                showAddTableDialog = false
                                newTableName = ""
                            } else {
                                ToastManager.show(toastNameEmpty)
                            }
                        }
                    ) { Text(actionAdd) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showAddTableDialog = false
                        newTableName = ""
                    }) { Text(actionCancel) }
                }
            )
        }

        if (showEditTableDialog && editingTableInfo != null) {
            AlertDialog(
                onDismissRequest = {
                    showEditTableDialog = false
                    editingTableInfo = null
                    editedTableName = ""
                },
                shape = RoundedCornerShape(YouKeRadius.dialog),
                title = { Text(dialogTitleEditTable, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = editedTableName,
                        onValueChange = { editedTableName = it },
                        label = { Text(labelTableName) },
                        singleLine = true,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (editedTableName.isNotBlank()) {
                                editingTableInfo?.let { tableToEdit ->
                                    viewModel.updateCourseTable(tableToEdit.copy(name = editedTableName))
                                    ToastManager.show(toastEditSuccess)
                                    showEditTableDialog = false
                                    editingTableInfo = null
                                    editedTableName = ""
                                }
                            } else {
                                ToastManager.show(toastNameEmpty)
                            }
                        }
                    ) { Text(a11ySave) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showEditTableDialog = false
                        editingTableInfo = null
                        editedTableName = ""
                    }) { Text(actionCancel) }
                }
            )
        }

        if (showDeleteConfirmDialog && tableToDelete != null) {
            val confirmDeleteText = stringResource(Res.string.dialog_text_confirm_delete, tableToDelete?.name ?: "")
            val deleteSuccessMsg = stringResource(Res.string.toast_delete_table_success, tableToDelete?.name ?: "")

            AlertDialog(
                onDismissRequest = {
                    showDeleteConfirmDialog = false
                    tableToDelete = null
                },
                shape = RoundedCornerShape(YouKeRadius.dialog),
                title = { Text(dialogTitleConfirmDelete, fontWeight = FontWeight.Bold) },
                text = { Text(confirmDeleteText) },
                confirmButton = {
                    Button(
                        onClick = {
                            if (uiState.courseTables.size > 1) {
                                tableToDelete?.let {
                                    viewModel.deleteCourseTable(it)
                                    ToastManager.show(deleteSuccessMsg)
                                }
                                showDeleteConfirmDialog = false
                                tableToDelete = null
                            } else {
                                ToastManager.show(toastDeleteLastFailed)
                                showDeleteConfirmDialog = false
                                tableToDelete = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text(actionDelete)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showDeleteConfirmDialog = false
                        tableToDelete = null
                    }) { Text(actionCancel) }
                }
            )
        }
    }
}

@Composable
fun CourseTableCard(
    tableInfo: CourseTable,
    isSelected: Boolean,
    onDeleteClick: (CourseTable) -> Unit,
    onEditClick: (CourseTable) -> Unit,
    onCardClick: (CourseTable) -> Unit
) {
    val a11yEdit = stringResource(Res.string.a11y_edit)
    val a11yDelete = stringResource(Res.string.a11y_delete)
    val currentTableLabel = stringResource(Res.string.label_current_table)

    val formattedId = tableInfo.id.take(8) + "..."
    val formattedDate = formatTimestamp(tableInfo.createdAt)

    val idText = stringResource(Res.string.course_table_id_prefix, formattedId)
    val createdAtText = stringResource(Res.string.course_table_created_at_prefix, formattedDate)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick(tableInfo) },
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = if (isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = YouKeSpacing.cardPadding, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                ) {
                    Text(
                        text = tableInfo.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isSelected) {
                        StatusBadge(
                            text = currentTableLabel,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                Text(
                    text = idText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = createdAtText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onEditClick(tableInfo) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        vectorResource(Res.drawable.edit_24px),
                        contentDescription = a11yEdit,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = { onDeleteClick(tableInfo) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        vectorResource(Res.drawable.delete_24px),
                        contentDescription = a11yDelete,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/**
 * 跨平台时间戳格式化 (yyyy-MM-dd HH:mm)
 */
private fun formatTimestamp(timestamp: Long): String {
    val localDateTime = Instant.fromEpochMilliseconds(timestamp)
        .toLocalDateTime(TimeZone.currentSystemDefault())

    val year = localDateTime.year
    val month = localDateTime.month.number.toString().padStart(2, '0')
    val day = localDateTime.day.toString().padStart(2, '0')
    val hour = localDateTime.hour.toString().padStart(2, '0')
    val minute = localDateTime.minute.toString().padStart(2, '0')

    return "$year-$month-$day $hour:$minute"
}