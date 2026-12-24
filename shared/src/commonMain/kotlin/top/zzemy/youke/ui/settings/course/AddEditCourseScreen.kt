package top.zzemy.youke.ui.settings.course

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import top.zzemy.youke.ui.components.InfoCard
import top.zzemy.youke.ui.components.LoadingPlaceholder
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.components.ToastManager
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.a11y_delete
import youke.shared.generated.resources.a11y_save
import youke.shared.generated.resources.action_add
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.add_24px
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.code_24px
import youke.shared.generated.resources.common_action_continue_editing
import youke.shared.generated.resources.common_action_exit_without_save
import youke.shared.generated.resources.common_dialog_msg_unsaved_changes
import youke.shared.generated.resources.common_dialog_title_abandon_changes
import youke.shared.generated.resources.confirm_delete
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.dialog_msg_confirm_delete_course
import youke.shared.generated.resources.error_course_name_empty
import youke.shared.generated.resources.label_basic_info
import youke.shared.generated.resources.label_course_code_value
import youke.shared.generated.resources.label_course_name
import youke.shared.generated.resources.label_course_schedule_schemes
import youke.shared.generated.resources.label_loading
import youke.shared.generated.resources.title_add_course
import youke.shared.generated.resources.title_edit_course
import youke.shared.generated.resources.toast_delete_success
import youke.shared.generated.resources.toast_name_empty
import youke.shared.generated.resources.toast_save_success
import youke.shared.generated.resources.toast_time_invalid

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditCourseScreen(
    onBack: () -> Unit,
    courseId: String? = null,
    viewModel: AddEditCourseViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(courseId) {
        viewModel.initWithId(courseId)
    }

    var activeSchemeId by remember { mutableStateOf<String?>(null) }

    var showWeekSelectorDialog by remember { mutableStateOf(false) }
    var showColorSelectorDialog by remember { mutableStateOf(false) }
    var showTimePickerSelector by remember { mutableStateOf(false) }
    var showDayPickerDialog by remember { mutableStateOf(false) }

    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var nameValidationTriggered by remember { mutableStateOf(false) }

    val saveSuccessText = stringResource(Res.string.toast_save_success)
    val deleteSuccessText = stringResource(Res.string.toast_delete_success)
    val nameEmptyText = stringResource(Res.string.toast_name_empty)
    val toastTimeInvalid = stringResource(Res.string.toast_time_invalid)

    val handleBackPress = {
        if (viewModel.hasUnsavedChanges()) {
            showExitConfirmDialog = true
        } else {
            onBack()
        }
    }

    val handleSaveClick: () -> Unit = {
        if (uiState.name.isBlank()) {
            nameValidationTriggered = true
            ToastManager.show(nameEmptyText)
        } else {
            val allValid = uiState.schemes.all { s ->
                val creditValid = !s.credit.endsWith(".")
                val timeValid = if (s.isCustomTime) {
                    s.customStartTime.isNotBlank() && s.customEndTime.isNotBlank() && s.customStartTime < s.customEndTime
                } else {
                    s.startSection <= s.endSection
                }
                creditValid && timeValid
            }
            if (allValid) viewModel.onSave()
            else ToastManager.show(toastTimeInvalid)
        }
    }

    val navEventState = rememberNavigationEventState(
        currentInfo = NavigationEventInfo.None
    )

    NavigationBackHandler(
        state = navEventState,
        isBackEnabled = true,
        onBackCompleted = {
            handleBackPress()
        }
    )

    LaunchedEffect(Unit) {
        viewModel.uiEvent.collect { event ->
            when (event) {
                UiEvent.SaveSuccess -> {
                    ToastManager.show(saveSuccessText)
                    onBack()
                }
                UiEvent.DeleteSuccess -> {
                    ToastManager.show(deleteSuccessText)
                    onBack()
                }
                UiEvent.Cancel -> onBack()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (uiState.isEditing) stringResource(Res.string.title_edit_course)
                        else stringResource(Res.string.title_add_course),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = handleBackPress) {
                        Icon(
                            vectorResource(Res.drawable.arrow_back_24px),
                            contentDescription = stringResource(Res.string.a11y_back)
                        )
                    }
                },
                actions = {
                    if (uiState.isEditing) {
                        IconButton(onClick = { showDeleteConfirmDialog = true }) {
                            Icon(
                                vectorResource(Res.drawable.delete_24px),
                                contentDescription = stringResource(Res.string.a11y_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (uiState.isDataLoaded) {
                Surface(
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding()
                            .navigationBarsPadding()
                    ) {
                        HorizontalDivider(
                            thickness = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = YouKeSpacing.pageHorizontal, vertical = YouKeSpacing.md),
                            horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                        ) {
                            OutlinedButton(
                                onClick = handleBackPress,
                                shape = RoundedCornerShape(YouKeRadius.button),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.action_cancel),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Button(
                                onClick = handleSaveClick,
                                shape = RoundedCornerShape(YouKeRadius.button),
                                modifier = Modifier
                                    .weight(1.5f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(
                                    text = stringResource(Res.string.a11y_save),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (!uiState.isDataLoaded) {
            LoadingPlaceholder(
                message = stringResource(Res.string.label_loading),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
            return@Scaffold
        }

        val showNameError = nameValidationTriggered && uiState.name.isBlank()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = YouKeSpacing.pageHorizontal),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md),
            contentPadding = PaddingValues(top = YouKeSpacing.md, bottom = YouKeSpacing.xl)
        ) {
            item(key = "basic_info_header") {
                SectionHeader(title = stringResource(Res.string.label_basic_info))
            }

            item(key = "course_name_card") {
                val displayCourseCodes = uiState.schemes
                    .mapNotNull { it.courseCode?.trim()?.takeIf { code -> code.isNotEmpty() } }
                    .distinct()
                InfoCard {
                    OutlinedTextField(
                        value = uiState.name,
                        onValueChange = {
                            if (nameValidationTriggered && it.isNotBlank()) {
                                nameValidationTriggered = false
                            }
                            viewModel.onNameChange(it)
                        },
                        label = { Text(stringResource(Res.string.label_course_name)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = showNameError,
                        supportingText = if (showNameError) {
                            { Text(stringResource(Res.string.error_course_name_empty)) }
                        } else {
                            null
                        },
                        shape = RoundedCornerShape(YouKeRadius.control)
                    )
                    if (displayCourseCodes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(YouKeSpacing.sm))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.xs)
                        ) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.code_24px),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(
                                    Res.string.label_course_code_value,
                                    displayCourseCodes.joinToString(" / ")
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "schemes_header") {
                Spacer(modifier = Modifier.height(YouKeSpacing.xs))
                SectionHeader(title = stringResource(Res.string.label_course_schedule_schemes))
            }

            itemsIndexed(uiState.schemes, key = { _, scheme -> scheme.id }) { index, scheme ->
                CourseSchemeCard(
                    scheme = scheme,
                    schemeNumber = index + 1,
                    courseColorMaps = uiState.courseColorMaps,
                    timeSlots = uiState.timeSlots,
                    onTeacherChange = { newTeacher ->
                        viewModel.updateScheme(scheme.id) { it.copy(teacher = newTeacher) }
                    },
                    onPositionChange = { newPos ->
                        viewModel.updateScheme(scheme.id) { it.copy(position = newPos) }
                    },
                    onCreditChange = { newCredit ->
                        viewModel.updateScheme(scheme.id) { it.copy(credit = newCredit) }
                    },
                    onRemarkChange = { newRemark ->
                        viewModel.onSchemeRemarkChange(scheme.id, newRemark)
                    },
                    onColorClick = {
                        activeSchemeId = scheme.id
                        showColorSelectorDialog = true
                    },
                    onTimeClick = {
                        activeSchemeId = scheme.id
                        showTimePickerSelector = true
                    },
                    onWeeksClick = {
                        activeSchemeId = scheme.id
                        showWeekSelectorDialog = true
                    },
                    onDayClick = {
                        activeSchemeId = scheme.id
                        showDayPickerDialog = true
                    },
                    onRemoveClick = { viewModel.removeScheme(scheme.id) },
                    onToggleCustomTime = { isCustom ->
                        viewModel.toggleCustomTime(scheme.id, isCustom)
                    },
                    showRemoveButton = uiState.schemes.size > 1
                )
            }

            item(key = "add_scheme_btn") {
                FilledTonalButton(
                    onClick = viewModel::addScheme,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(vertical = YouKeSpacing.xs),
                    shape = RoundedCornerShape(YouKeRadius.button)
                ) {
                    Icon(vectorResource(Res.drawable.add_24px), contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(Res.string.action_add),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    val activeScheme = uiState.schemes.find { it.id == activeSchemeId }

    if (activeScheme != null) {
        if (showWeekSelectorDialog) {
            WeekSelectorBottomSheet(
                totalWeeks = uiState.semesterTotalWeeks,
                selectedWeeks = activeScheme.weeks,
                onDismissRequest = { showWeekSelectorDialog = false },
                onConfirm = { weeks: Set<Int> ->
                    viewModel.updateScheme(activeScheme.id) { it.copy(weeks = weeks) }
                    showWeekSelectorDialog = false
                }
            )
        }

        if (showColorSelectorDialog) {
            ColorPickerBottomSheet(
                colorMaps = uiState.courseColorMaps,
                selectedIndex = activeScheme.colorIndex,
                showApplyToAllOption = uiState.schemes.size > 1,
                onDismissRequest = { showColorSelectorDialog = false },
                onConfirm = { index: Int, applyToAll: Boolean ->
                    if (applyToAll) {
                        viewModel.updateAllSchemesColor(index)
                    } else {
                        viewModel.updateScheme(activeScheme.id) { it.copy(colorIndex = index) }
                    }
                    showColorSelectorDialog = false
                }
            )
        }

        if (showTimePickerSelector) {
            if (activeScheme.isCustomTime) {
                CustomTimeRangePickerBottomSheet(
                    initialStartTime = activeScheme.customStartTime.ifBlank { "08:00" },
                    initialEndTime = activeScheme.customEndTime.ifBlank { "09:45" },
                    onDismissRequest = { showTimePickerSelector = false },
                    onTimeRangeSelected = { start, end ->
                        viewModel.updateScheme(activeScheme.id) { it.copy(customStartTime = start, customEndTime = end) }
                        showTimePickerSelector = false
                    }
                )
            } else {
                CourseTimePickerBottomSheet(
                    selectedDay = activeScheme.day,
                    onDaySelected = { d -> viewModel.updateScheme(activeScheme.id) { it.copy(day = d) } },
                    startSection = activeScheme.startSection,
                    onStartSectionChange = { s -> viewModel.updateScheme(activeScheme.id) { it.copy(startSection = s) } },
                    endSection = activeScheme.endSection,
                    onEndSectionChange = { e -> viewModel.updateScheme(activeScheme.id) { it.copy(endSection = e) } },
                    timeSlots = uiState.timeSlots,
                    onDismissRequest = { showTimePickerSelector = false }
                )
            }
        }

        if (showDayPickerDialog) {
            DayPickerDialog(
                selectedDay = activeScheme.day,
                onDismissRequest = { showDayPickerDialog = false },
                onDaySelected = { newDay ->
                    viewModel.updateScheme(activeScheme.id) { it.copy(day = newDay) }
                    showDayPickerDialog = false
                }
            )
        }
    }

    if (showDeleteConfirmDialog) {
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
                    text = stringResource(
                        Res.string.dialog_msg_confirm_delete_course,
                        uiState.name.ifBlank { stringResource(Res.string.label_course_name) }
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        viewModel.onDelete()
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

    if (showExitConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showExitConfirmDialog = false },
            shape = RoundedCornerShape(YouKeRadius.dialog),
            title = {
                Text(
                    text = stringResource(Res.string.common_dialog_title_abandon_changes),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(Res.string.common_dialog_msg_unsaved_changes),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirmDialog = false
                        onBack()
                    }
                ) {
                    Text(text = stringResource(Res.string.common_action_exit_without_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmDialog = false }) {
                    Text(text = stringResource(Res.string.common_action_continue_editing))
                }
            }
        )
    }
}