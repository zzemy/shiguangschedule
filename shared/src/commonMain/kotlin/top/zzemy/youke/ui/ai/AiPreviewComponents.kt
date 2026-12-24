package top.zzemy.youke.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import top.zzemy.youke.data.nlp.AiEventEditDraft
import top.zzemy.youke.data.nlp.AiParsedCourseChange
import top.zzemy.youke.data.nlp.AiPreviewEditor
import top.zzemy.youke.data.nlp.AiPreviewEditor.toEditDraft
import top.zzemy.youke.data.nlp.AiScheduleCandidate
import top.zzemy.youke.data.nlp.CourseChangeAction
import top.zzemy.youke.data.nlp.CourseChangeEditDraft
import top.zzemy.youke.data.nlp.CourseChangePlanner
import top.zzemy.youke.data.nlp.CourseChangePreviewItem
import top.zzemy.youke.ui.theme.LocalIsDarkTheme
import top.zzemy.youke.ui.theme.YouKeElevation
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import top.zzemy.youke.ui.theme.YouKeStroke
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.action_confirm
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.check_24px
import youke.shared.generated.resources.edit_24px
import youke.shared.generated.resources.update_24px
import kotlin.time.Instant

private val WEEKDAY_OPTIONS = listOf(
    1 to "周一",
    2 to "周二",
    3 to "周三",
    4 to "周四",
    5 to "周五",
    6 to "周六",
    7 to "周日"
)

@Composable
internal fun rememberSuccessAccentColor(): Color =
    if (LocalIsDarkTheme.current) Color(0xFF66D19E) else Color(0xFF1F8456)

@Composable
internal fun rememberWarningAccentColor(): Color =
    if (LocalIsDarkTheme.current) Color(0xFFFFB74D) else Color(0xFFC27200)

@Composable
internal fun PreviewBadgeChip(
    text: String,
    accent: Color
) {
    Surface(
        color = accent.copy(alpha = 0.08f),
        shape = RoundedCornerShape(5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = accent,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun LowKeyTypeLabel(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        shape = RoundedCornerShape(5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun PreviewCircleCheckbox(
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val a11yLabel = when {
        !enabled -> "不可选"
        checked -> "已勾选"
        else -> "未勾选"
    }
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics { contentDescription = a11yLabel }
            .clickable(
                enabled = enabled,
                role = Role.Checkbox,
                onClickLabel = if (checked) "取消勾选" else "勾选",
                onClick = onToggle
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .then(
                    when {
                        checked -> Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                        enabled -> Modifier.border(
                            width = 1.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                            shape = CircleShape
                        )
                        else -> Modifier
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                                CircleShape
                            )
                            .border(
                                width = 1.25.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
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
                    modifier = Modifier.size(13.dp)
                )
            } else if (!enabled) {
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .height(1.5.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                )
            }
        }
    }
}

@Composable
private fun AppliedInlineTag() {
    val successColor = rememberSuccessAccentColor()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            painter = painterResource(Res.drawable.check_24px),
            contentDescription = null,
            tint = successColor,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = "已应用",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = successColor
        )
    }
}

@Composable
internal fun PreviewEditIconButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(48.dp)
    ) {
        Icon(
            painter = painterResource(Res.drawable.edit_24px),
            contentDescription = "编辑",
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f)
            },
            modifier = Modifier.size(18.dp)
        )
    }
}

internal fun deduplicateCandidateDetail(detail: String?, weekLabel: String?): String? {
    val trimmed = detail?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val week = weekLabel?.trim()?.takeIf { it.isNotBlank() } ?: return trimmed
    val parts = trimmed.split("·")
        .map { it.trim() }
        .filter { it.isNotBlank() && it != week }
    return parts.joinToString(" · ").takeIf { it.isNotBlank() }
}

/**
 * AI 助手与今日页共用的课程/考试变更预览条目。
 */
@Composable
internal fun SharedCourseChangeItemCard(
    item: CourseChangePreviewItem,
    selected: Boolean,
    applied: Boolean,
    checkboxEnabled: Boolean,
    editEnabled: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    embedded: Boolean = false
) {
    val (actionLabel, _) = courseChangeActionMeta(item.change)
    val warningColor = rememberWarningAccentColor()

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!applied && editEnabled) {
                        Modifier.clickable(onClick = onEdit)
                    } else {
                        Modifier
                    }
                )
                .padding(
                    start = if (applied) 12.dp else 0.dp,
                    end = if (applied) 12.dp else 2.dp,
                    top = 10.dp,
                    bottom = 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!applied) {
                PreviewCircleCheckbox(
                    checked = selected,
                    enabled = checkboxEnabled,
                    onToggle = onToggle
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    LowKeyTypeLabel(text = actionLabel)
                    if (applied) {
                        AppliedInlineTag()
                    } else if (!item.canApply) {
                        Text(
                            text = when (item.change.action) {
                                CourseChangeAction.ADD_COURSE -> "未解析 · 不可选"
                                CourseChangeAction.EXAM_CHANGE -> "未匹配到已导入考试 · 不可选"
                                else -> "未匹配 · 不可选"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (!item.warningMessage.isNullOrBlank()) {
                        Text(
                            text = "时间冲突",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = warningColor
                        )
                    }
                }
                Text(
                    text = item.change.courseName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (applied) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val arrangementText = when {
                    item.originalSummary != null && item.targetSummary != null ->
                        "${item.originalSummary} → ${item.targetSummary}"
                    item.targetSummary != null -> item.targetSummary
                    item.originalSummary != null -> "原 ${item.originalSummary}"
                    else -> null
                }
                arrangementText?.let { summary ->
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.canApply && !applied) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        }
                    )
                }
                item.warningMessage?.takeIf { it.isNotBlank() && item.canApply && !applied }?.let { warning ->
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.labelSmall,
                        color = warningColor
                    )
                }
                item.change.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!item.canApply && !applied) {
                    Text(
                        text = item.mismatchReason ?: "未匹配到本地课程，点此编辑调整",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (!applied) {
                PreviewEditIconButton(
                    enabled = editEnabled,
                    onClick = onEdit
                )
            }
        }
    }

    if (embedded) {
        rowContent()
    } else {
        Surface(
            shape = RoundedCornerShape(YouKeRadius.control),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = YouKeStroke.hairline,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            rowContent()
        }
    }
}

/**
 * AI 助手与今日页共用的日程/考试候选项预览条目。
 */
@Composable
internal fun SharedEventCandidateItemCard(
    candidate: AiScheduleCandidate,
    selected: Boolean,
    applied: Boolean,
    showCheckbox: Boolean,
    checkboxEnabled: Boolean,
    editEnabled: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onFillToForm: (() -> Unit)? = null,
    embedded: Boolean = false
) {
    val typeLabel = when (candidate.type) {
        "EXAM" -> "考试"
        "MAKEUP" -> "补课"
        else -> "日程"
    }
    val timeLabel = when {
        candidate.isAllDay || candidate.startTime.isNullOrBlank() -> "全天"
        candidate.endTime.isNullOrBlank() -> candidate.startTime
        else -> "${candidate.startTime}-${candidate.endTime}"
    }
    val cleanDetail = remember(candidate.detail, candidate.weekLabel) {
        deduplicateCandidateDetail(candidate.detail, candidate.weekLabel)
    }
    val secondaryLine = remember(
        candidate.weekLabel,
        candidate.date,
        timeLabel,
        candidate.location,
        candidate.teacher
    ) {
        listOfNotNull(
            candidate.weekLabel?.takeIf { it.isNotBlank() },
            "${candidate.date} $timeLabel",
            candidate.location?.takeIf { it.isNotBlank() },
            candidate.teacher?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
    }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    when {
                        !showCheckbox && onFillToForm != null ->
                            Modifier.clickable(onClick = onFillToForm)
                        !applied && editEnabled ->
                            Modifier.clickable(onClick = onEdit)
                        else -> Modifier
                    }
                )
                .padding(
                    start = if (showCheckbox && !applied) 0.dp else 12.dp,
                    end = if (applied && onFillToForm == null) 12.dp else 2.dp,
                    top = 10.dp,
                    bottom = 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showCheckbox && !applied) {
                PreviewCircleCheckbox(
                    checked = selected,
                    enabled = checkboxEnabled,
                    onToggle = onToggle
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    LowKeyTypeLabel(text = typeLabel)
                    if (applied) {
                        AppliedInlineTag()
                    } else if (!candidate.canApply) {
                        Text(
                            text = "不可应用 · 不可选",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (applied) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = secondaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (candidate.canApply && !applied) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                cleanDetail?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!candidate.canApply && !applied) {
                    Text(
                        text = candidate.invalidReason ?: "该日程当前不可应用，点此编辑",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (!applied || onFillToForm != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!applied) {
                        PreviewEditIconButton(
                            enabled = editEnabled,
                            onClick = onEdit
                        )
                    }
                    if (onFillToForm != null) {
                        OutlinedButton(
                            onClick = onFillToForm,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .height(32.dp)
                        ) {
                            Text(
                                text = "填入表单",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }

    if (embedded) {
        rowContent()
    } else {
        Surface(
            shape = RoundedCornerShape(YouKeRadius.control),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = YouKeStroke.hairline,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            rowContent()
        }
    }
}

private fun courseChangeActionMeta(change: AiParsedCourseChange): Pair<String, Color> =
    when (change.action) {
        CourseChangeAction.RESCHEDULE -> "调课" to Color(0xFF3B78E7)
        CourseChangeAction.CANCEL -> "停课" to Color(0xFFE0523F)
        CourseChangeAction.ADD -> "补课" to Color(0xFF2E9E6B)
        CourseChangeAction.CHANGE_LOCATION -> "改教室" to Color(0xFFE68A00)
        CourseChangeAction.ADD_COURSE -> "新增课程" to Color(0xFF00897B)
        CourseChangeAction.DELETE_COURSE -> "删除课程" to Color(0xFFD32F2F)
        CourseChangeAction.EXAM_CHANGE -> if (change.examCancel) {
            "取消考试" to Color(0xFFD32F2F)
        } else {
            "改考试" to Color(0xFF7B5EA7)
        }
    }

private enum class DialogTimePickerField {
    EVENT_START,
    EVENT_END,
    COURSE_CUSTOM_START,
    COURSE_CUSTOM_END,
    EXAM_FROM_START,
    EXAM_TO_START,
    EXAM_TO_END
}

private enum class DialogDatePickerField {
    EVENT_DATE,
    EXAM_FROM_DATE,
    EXAM_TO_DATE
}

/**
 * 日程/考试候选项预览编辑弹窗。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiCandidateEditDialog(
    candidate: AiScheduleCandidate,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (AiEventEditDraft) -> Unit
) {
    var draft by remember(candidate.id) { mutableStateOf(candidate.toEditDraft()) }
    val validation = remember(draft) { AiPreviewEditor.validateEventDraft(draft) }
    var activeDatePicker by remember { mutableStateOf<DialogDatePickerField?>(null) }
    var activeTimePicker by remember { mutableStateOf<DialogTimePickerField?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(YouKeRadius.dialog),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = YouKeElevation.dialog,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = YouKeSpacing.lg, vertical = YouKeSpacing.xl)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = YouKeSpacing.xl,
                            end = YouKeSpacing.xl,
                            top = YouKeSpacing.xl,
                            bottom = YouKeSpacing.md
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "编辑日程预览",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    val (badgeText, badgeColor) = when (candidate.type) {
                        "EXAM" -> "考试" to Color(0xFFE0523F)
                        "MAKEUP" -> "补课" to Color(0xFF2E9E6B)
                        else -> "日程" to Color(0xFF3B78E7)
                    }
                    PreviewBadgeChip(text = badgeText, accent = badgeColor)
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = YouKeSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                ) {
                    SectionGroupLabel("基本信息")

                    OutlinedTextField(
                        value = draft.title,
                        onValueChange = { draft = draft.copy(title = it) },
                        label = { Text("标题 *") },
                        singleLine = true,
                        isError = validation.titleError != null,
                        supportingText = validation.titleError?.let { err -> { Text(err) } },
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    SectionGroupLabel("日期与时间")

                    DateInputWithPickerRow(
                        label = "日期 *",
                        value = draft.date,
                        error = validation.dateError,
                        onValueChange = { draft = draft.copy(date = it) },
                        onPickClick = { activeDatePicker = DialogDatePickerField.EVENT_DATE }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "全天事项",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "开启后忽略具体起止时间",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = draft.isAllDay,
                            onCheckedChange = { draft = draft.copy(isAllDay = it) }
                        )
                    }

                    if (!draft.isAllDay) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                        ) {
                            TimeInputWithPickerField(
                                label = "开始时间",
                                value = draft.startTime,
                                isError = validation.startTimeError != null,
                                onValueChange = { draft = draft.copy(startTime = it) },
                                onPickClick = { activeTimePicker = DialogTimePickerField.EVENT_START },
                                modifier = Modifier.weight(1f)
                            )
                            TimeInputWithPickerField(
                                label = "结束时间",
                                value = draft.endTime,
                                isError = validation.endTimeError != null,
                                onValueChange = { draft = draft.copy(endTime = it) },
                                onPickClick = { activeTimePicker = DialogTimePickerField.EVENT_END },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                    SectionGroupLabel("地点与备注")

                    OutlinedTextField(
                        value = draft.location,
                        onValueChange = { draft = draft.copy(location = it) },
                        label = { Text("地点") },
                        placeholder = { Text("可选") },
                        singleLine = true,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = draft.teacher,
                        onValueChange = { draft = draft.copy(teacher = it) },
                        label = { Text("教师") },
                        placeholder = { Text("可选") },
                        singleLine = true,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = draft.detail,
                        onValueChange = { draft = draft.copy(detail = it) },
                        label = { Text("备注") },
                        placeholder = { Text("可选") },
                        maxLines = 3,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    validation.summaryError?.let { errorMsg ->
                        InlineValidationErrorBanner(errorMsg)
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                }

                DialogActionFooter(
                    saveEnabled = validation.isValid,
                    onDismiss = onDismiss,
                    onSave = {
                        if (validation.isValid) {
                            onSave(draft)
                        }
                    }
                )
            }
        }
    }

    if (activeDatePicker == DialogDatePickerField.EVENT_DATE) {
        SharedDatePickerDialog(
            initialDateText = draft.date,
            fallbackDate = defaultDate,
            onDismiss = { activeDatePicker = null },
            onPicked = { picked ->
                draft = draft.copy(date = picked)
                activeDatePicker = null
            }
        )
    }

    activeTimePicker?.let { target ->
        val current = when (target) {
            DialogTimePickerField.EVENT_START -> draft.startTime
            DialogTimePickerField.EVENT_END -> draft.endTime
            else -> ""
        }
        SharedTimePickerDialog(
            title = if (target == DialogTimePickerField.EVENT_START) "选择开始时间" else "选择结束时间",
            initialTimeText = current,
            defaultHour = if (target == DialogTimePickerField.EVENT_START) 8 else 9,
            onDismiss = { activeTimePicker = null },
            onPicked = { picked ->
                draft = when (target) {
                    DialogTimePickerField.EVENT_START -> draft.copy(startTime = picked)
                    DialogTimePickerField.EVENT_END -> draft.copy(endTime = picked)
                    else -> draft
                }
                activeTimePicker = null
            }
        )
    }
}

/**
 * 课程/考试变更预览编辑弹窗（覆盖全部 7 种 action）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CourseChangeEditDialog(
    item: CourseChangePreviewItem,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (AiParsedCourseChange) -> Unit
) {
    var draft by remember(item.id) { mutableStateOf(item.toEditDraft()) }
    val validation = remember(draft) { AiPreviewEditor.validateCourseChangeDraft(draft) }
    var activeDatePicker by remember { mutableStateOf<DialogDatePickerField?>(null) }
    var activeTimePicker by remember { mutableStateOf<DialogTimePickerField?>(null) }
    val (actionLabel, accentColor) = courseChangeActionMeta(item.change)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(YouKeRadius.dialog),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = YouKeElevation.dialog,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = YouKeSpacing.lg, vertical = YouKeSpacing.xl)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 660.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = YouKeSpacing.xl,
                            end = YouKeSpacing.xl,
                            top = YouKeSpacing.xl,
                            bottom = YouKeSpacing.md
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "编辑${actionLabel}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    PreviewBadgeChip(text = actionLabel, accent = accentColor)
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = YouKeSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                ) {
                    SectionGroupLabel(
                        if (draft.action == CourseChangeAction.EXAM_CHANGE) "匹配原考试" else "课程信息"
                    )

                    OutlinedTextField(
                        value = draft.courseName,
                        onValueChange = { draft = draft.copy(courseName = it) },
                        label = {
                            Text(
                                if (draft.action == CourseChangeAction.EXAM_CHANGE) {
                                    "原考试 / 课程名 *"
                                } else {
                                    "课程名称 *"
                                }
                            )
                        },
                        singleLine = true,
                        isError = validation.courseNameError != null,
                        supportingText = validation.courseNameError?.let { err -> { Text(err) } },
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    when (draft.action) {
                        CourseChangeAction.RESCHEDULE -> {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("原上课时间")

                            NumericIntField(
                                label = "原周次 *",
                                value = draft.fromWeek,
                                error = validation.fromWeekError,
                                onValueChange = { draft = draft.copy(fromWeek = it) }
                            )
                            WeekdaySelectorGroup(
                                label = "原星期（可选）",
                                selectedDay = draft.fromDay,
                                allowClear = true,
                                error = validation.fromDayError,
                                onSelectDay = { draft = draft.copy(fromDay = it) }
                            )
                            SectionRangeFields(
                                startLabel = "原开始节次",
                                endLabel = "原结束节次",
                                startValue = draft.fromStartSection,
                                endValue = draft.fromEndSection,
                                error = validation.fromSectionError,
                                onStartChange = { draft = draft.copy(fromStartSection = it) },
                                onEndChange = { draft = draft.copy(fromEndSection = it) }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("调整后时间与地点")

                            NumericIntField(
                                label = "新周次 *",
                                value = draft.toWeek,
                                error = validation.toWeekError,
                                onValueChange = { draft = draft.copy(toWeek = it) }
                            )
                            WeekdaySelectorGroup(
                                label = "新星期（留空沿用原星期）",
                                selectedDay = draft.toDay,
                                allowClear = true,
                                error = validation.toDayError,
                                onSelectDay = { draft = draft.copy(toDay = it) }
                            )
                            SectionRangeFields(
                                startLabel = "新开始节次",
                                endLabel = "新结束节次",
                                startValue = draft.toStartSection,
                                endValue = draft.toEndSection,
                                error = validation.toSectionError,
                                onStartChange = { draft = draft.copy(toStartSection = it) },
                                onEndChange = { draft = draft.copy(toEndSection = it) }
                            )
                            OutlinedTextField(
                                value = draft.location,
                                onValueChange = { draft = draft.copy(location = it) },
                                label = { Text("新地点（留空沿用原地点）") },
                                singleLine = true,
                                shape = RoundedCornerShape(YouKeRadius.control),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        CourseChangeAction.CANCEL -> {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("停课时间")

                            NumericIntField(
                                label = "停课周次 *",
                                value = draft.fromWeek,
                                error = validation.fromWeekError,
                                onValueChange = { draft = draft.copy(fromWeek = it) }
                            )
                            WeekdaySelectorGroup(
                                label = "星期（可选）",
                                selectedDay = draft.fromDay,
                                allowClear = true,
                                error = validation.fromDayError,
                                onSelectDay = { draft = draft.copy(fromDay = it) }
                            )
                            SectionRangeFields(
                                startLabel = "开始节次",
                                endLabel = "结束节次",
                                startValue = draft.fromStartSection,
                                endValue = draft.fromEndSection,
                                error = validation.fromSectionError,
                                onStartChange = { draft = draft.copy(fromStartSection = it) },
                                onEndChange = { draft = draft.copy(fromEndSection = it) }
                            )
                        }

                        CourseChangeAction.ADD -> {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("补课时间与地点")

                            NumericIntField(
                                label = "补课周次 *",
                                value = draft.toWeek,
                                error = validation.toWeekError,
                                onValueChange = { draft = draft.copy(toWeek = it) }
                            )
                            WeekdaySelectorGroup(
                                label = "补课星期 *",
                                selectedDay = draft.toDay,
                                allowClear = false,
                                error = validation.toDayError,
                                onSelectDay = { draft = draft.copy(toDay = it) }
                            )
                            SectionRangeFields(
                                startLabel = "开始节次 *",
                                endLabel = "结束节次 *",
                                startValue = draft.toStartSection,
                                endValue = draft.toEndSection,
                                error = validation.toSectionError,
                                onStartChange = { draft = draft.copy(toStartSection = it) },
                                onEndChange = { draft = draft.copy(toEndSection = it) }
                            )
                            OutlinedTextField(
                                value = draft.location,
                                onValueChange = { draft = draft.copy(location = it) },
                                label = { Text("补课地点") },
                                placeholder = { Text("可选") },
                                singleLine = true,
                                shape = RoundedCornerShape(YouKeRadius.control),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = draft.teacher,
                                onValueChange = { draft = draft.copy(teacher = it) },
                                label = { Text("任课教师") },
                                placeholder = { Text("可选") },
                                singleLine = true,
                                shape = RoundedCornerShape(YouKeRadius.control),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        CourseChangeAction.CHANGE_LOCATION -> {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("原上课时间")

                            NumericIntField(
                                label = "周次 *",
                                value = draft.fromWeek,
                                error = validation.fromWeekError,
                                onValueChange = { draft = draft.copy(fromWeek = it) }
                            )
                            WeekdaySelectorGroup(
                                label = "星期（可选）",
                                selectedDay = draft.fromDay,
                                allowClear = true,
                                error = validation.fromDayError,
                                onSelectDay = { draft = draft.copy(fromDay = it) }
                            )
                            SectionRangeFields(
                                startLabel = "开始节次",
                                endLabel = "结束节次",
                                startValue = draft.fromStartSection,
                                endValue = draft.fromEndSection,
                                error = validation.fromSectionError,
                                onStartChange = { draft = draft.copy(fromStartSection = it) },
                                onEndChange = { draft = draft.copy(fromEndSection = it) }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("新教室 / 地点")

                            OutlinedTextField(
                                value = draft.location,
                                onValueChange = { draft = draft.copy(location = it) },
                                label = { Text("新地点 *") },
                                singleLine = true,
                                isError = validation.locationError != null,
                                supportingText = validation.locationError?.let { err -> { Text(err) } },
                                shape = RoundedCornerShape(YouKeRadius.control),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        CourseChangeAction.ADD_COURSE -> {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("周次与星期")

                            val parsedPreviewWeeks = remember(draft.weeksText) {
                                CourseChangePlanner.parseWeeksText(draft.weeksText)
                            }
                            OutlinedTextField(
                                value = draft.weeksText,
                                onValueChange = { draft = draft.copy(weeksText = it) },
                                label = { Text("上课周次 *") },
                                placeholder = { Text("如 1-16、1-16单、1,3,5") },
                                singleLine = true,
                                isError = validation.weeksTextError != null,
                                supportingText = {
                                    when {
                                        validation.weeksTextError != null -> Text(validation.weeksTextError)
                                        parsedPreviewWeeks.isNotEmpty() -> {
                                            Text("已解析 ${parsedPreviewWeeks.size} 周：${AiPreviewEditor.formatWeeksInput(parsedPreviewWeeks)}")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(YouKeRadius.control),
                                modifier = Modifier.fillMaxWidth()
                            )
                            WeekdaySelectorGroup(
                                label = "上课星期 *",
                                selectedDay = draft.toDay,
                                allowClear = false,
                                error = validation.toDayError,
                                onSelectDay = { draft = draft.copy(toDay = it) }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("上课时间")

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !draft.useCustomTime,
                                    onClick = { draft = draft.copy(useCustomTime = false) },
                                    label = { Text("按节次 (1-12)") }
                                )
                                FilterChip(
                                    selected = draft.useCustomTime,
                                    onClick = { draft = draft.copy(useCustomTime = true) },
                                    label = { Text("自定义时间") }
                                )
                            }

                            if (!draft.useCustomTime) {
                                SectionRangeFields(
                                    startLabel = "开始节次 *",
                                    endLabel = "结束节次 *",
                                    startValue = draft.toStartSection,
                                    endValue = draft.toEndSection,
                                    error = validation.toSectionError,
                                    onStartChange = { draft = draft.copy(toStartSection = it) },
                                    onEndChange = { draft = draft.copy(toEndSection = it) }
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                                ) {
                                    TimeInputWithPickerField(
                                        label = "开始时间 *",
                                        value = draft.customStartTime,
                                        isError = validation.customTimeError != null,
                                        onValueChange = { draft = draft.copy(customStartTime = it) },
                                        onPickClick = { activeTimePicker = DialogTimePickerField.COURSE_CUSTOM_START },
                                        modifier = Modifier.weight(1f)
                                    )
                                    TimeInputWithPickerField(
                                        label = "结束时间 *",
                                        value = draft.customEndTime,
                                        isError = validation.customTimeError != null,
                                        onValueChange = { draft = draft.copy(customEndTime = it) },
                                        onPickClick = { activeTimePicker = DialogTimePickerField.COURSE_CUSTOM_END },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                validation.customTimeError?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("地点与教师")

                            OutlinedTextField(
                                value = draft.location,
                                onValueChange = { draft = draft.copy(location = it) },
                                label = { Text("上课地点") },
                                placeholder = { Text("可选") },
                                singleLine = true,
                                shape = RoundedCornerShape(YouKeRadius.control),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = draft.teacher,
                                onValueChange = { draft = draft.copy(teacher = it) },
                                label = { Text("任课教师") },
                                placeholder = { Text("可选") },
                                singleLine = true,
                                shape = RoundedCornerShape(YouKeRadius.control),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        CourseChangeAction.DELETE_COURSE -> Unit

                        CourseChangeAction.EXAM_CHANGE -> {
                            DateInputWithPickerRow(
                                label = "原日期（可选，用于区分多场）",
                                value = draft.fromDate,
                                error = validation.fromDateError,
                                onValueChange = { draft = draft.copy(fromDate = it) },
                                onPickClick = { activeDatePicker = DialogDatePickerField.EXAM_FROM_DATE }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                            ) {
                                TimeInputWithPickerField(
                                    label = "原开始时间",
                                    value = draft.fromStartTime,
                                    isError = validation.fromStartTimeError != null,
                                    onValueChange = { draft = draft.copy(fromStartTime = it) },
                                    onPickClick = { activeTimePicker = DialogTimePickerField.EXAM_FROM_START },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = draft.fromLocation,
                                    onValueChange = { draft = draft.copy(fromLocation = it) },
                                    label = { Text("原地点") },
                                    placeholder = { Text("可选") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(YouKeRadius.control),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            SectionGroupLabel("变更内容")

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "取消该场考试",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "开启后将从本地考试日程移除",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = draft.examCancel,
                                    onCheckedChange = { draft = draft.copy(examCancel = it) }
                                )
                            }

                            if (!draft.examCancel) {
                                OutlinedTextField(
                                    value = draft.newTitle,
                                    onValueChange = { draft = draft.copy(newTitle = it) },
                                    label = { Text("新考试名称（留空沿用原名）") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(YouKeRadius.control),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                DateInputWithPickerRow(
                                    label = "新日期（可选）",
                                    value = draft.toDate,
                                    error = validation.toDateError,
                                    onValueChange = { draft = draft.copy(toDate = it) },
                                    onPickClick = { activeDatePicker = DialogDatePickerField.EXAM_TO_DATE }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                                ) {
                                    TimeInputWithPickerField(
                                        label = "新开始时间",
                                        value = draft.toStartTime,
                                        isError = validation.toTimeError != null,
                                        onValueChange = { draft = draft.copy(toStartTime = it) },
                                        onPickClick = { activeTimePicker = DialogTimePickerField.EXAM_TO_START },
                                        modifier = Modifier.weight(1f)
                                    )
                                    TimeInputWithPickerField(
                                        label = "新结束时间",
                                        value = draft.toEndTime,
                                        isError = validation.toTimeError != null,
                                        onValueChange = { draft = draft.copy(toEndTime = it) },
                                        onPickClick = { activeTimePicker = DialogTimePickerField.EXAM_TO_END },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                OutlinedTextField(
                                    value = draft.location,
                                    onValueChange = { draft = draft.copy(location = it) },
                                    label = { Text("新考场 / 地点") },
                                    placeholder = { Text("可选") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(YouKeRadius.control),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    SectionGroupLabel("备注说明")

                    OutlinedTextField(
                        value = draft.reason,
                        onValueChange = { draft = draft.copy(reason = it) },
                        label = { Text("原因 / 备注") },
                        placeholder = { Text("可选") },
                        maxLines = 2,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    validation.summaryError?.let { errorMsg ->
                        InlineValidationErrorBanner(errorMsg)
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                }

                DialogActionFooter(
                    saveEnabled = validation.isValid,
                    onDismiss = onDismiss,
                    onSave = {
                        val updated = AiPreviewEditor.applyDraftToCourseChange(item.change, draft)
                        if (updated != null) {
                            onSave(updated)
                        }
                    }
                )
            }
        }
    }

    activeDatePicker?.let { field ->
        val currentText = when (field) {
            DialogDatePickerField.EXAM_FROM_DATE -> draft.fromDate
            DialogDatePickerField.EXAM_TO_DATE -> draft.toDate
            else -> ""
        }
        SharedDatePickerDialog(
            initialDateText = currentText,
            fallbackDate = defaultDate,
            onDismiss = { activeDatePicker = null },
            onPicked = { picked ->
                draft = when (field) {
                    DialogDatePickerField.EXAM_FROM_DATE -> draft.copy(fromDate = picked)
                    DialogDatePickerField.EXAM_TO_DATE -> draft.copy(toDate = picked)
                    else -> draft
                }
                activeDatePicker = null
            }
        )
    }

    activeTimePicker?.let { field ->
        val (title, currentText, defaultHour) = when (field) {
            DialogTimePickerField.COURSE_CUSTOM_START -> Triple("选择开始时间", draft.customStartTime, 8)
            DialogTimePickerField.COURSE_CUSTOM_END -> Triple("选择结束时间", draft.customEndTime, 9)
            DialogTimePickerField.EXAM_FROM_START -> Triple("选择原开始时间", draft.fromStartTime, 9)
            DialogTimePickerField.EXAM_TO_START -> Triple("选择新开始时间", draft.toStartTime, 9)
            DialogTimePickerField.EXAM_TO_END -> Triple("选择新结束时间", draft.toEndTime, 11)
            else -> Triple("选择时间", "", 8)
        }
        SharedTimePickerDialog(
            title = title,
            initialTimeText = currentText,
            defaultHour = defaultHour,
            onDismiss = { activeTimePicker = null },
            onPicked = { picked ->
                draft = when (field) {
                    DialogTimePickerField.COURSE_CUSTOM_START -> draft.copy(customStartTime = picked)
                    DialogTimePickerField.COURSE_CUSTOM_END -> draft.copy(customEndTime = picked)
                    DialogTimePickerField.EXAM_FROM_START -> draft.copy(fromStartTime = picked)
                    DialogTimePickerField.EXAM_TO_START -> draft.copy(toStartTime = picked)
                    DialogTimePickerField.EXAM_TO_END -> draft.copy(toEndTime = picked)
                    else -> draft
                }
                activeTimePicker = null
            }
        )
    }
}

@Composable
private fun SectionGroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun NumericIntField(
    label: String,
    value: String,
    error: String?,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { err -> { Text(err) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Next
        ),
        shape = RoundedCornerShape(YouKeRadius.control),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun SectionRangeFields(
    startLabel: String,
    endLabel: String,
    startValue: String,
    endValue: String,
    error: String?,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
        ) {
            OutlinedTextField(
                value = startValue,
                onValueChange = onStartChange,
                label = { Text(startLabel) },
                placeholder = { Text("1-12") },
                singleLine = true,
                isError = error != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(YouKeRadius.control),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = endValue,
                onValueChange = onEndChange,
                label = { Text(endLabel) },
                placeholder = { Text("1-12") },
                singleLine = true,
                isError = error != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(YouKeRadius.control),
                modifier = Modifier.weight(1f)
            )
        }
        error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekdaySelectorGroup(
    label: String,
    selectedDay: Int?,
    allowClear: Boolean,
    error: String?,
    onSelectDay: (Int?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            WEEKDAY_OPTIONS.forEach { (dayNum, dayLabel) ->
                val isSelected = selectedDay == dayNum
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (isSelected && allowClear) {
                            onSelectDay(null)
                        } else {
                            onSelectDay(dayNum)
                        }
                    },
                    label = {
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        }
        error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun DateInputWithPickerRow(
    label: String,
    value: String,
    error: String?,
    onValueChange: (String) -> Unit,
    onPickClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = { Text("YYYY-MM-DD") },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { err -> { Text(err) } },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Next
            ),
            shape = RoundedCornerShape(YouKeRadius.control),
            modifier = Modifier.weight(1f)
        )
        FilledTonalButton(
            onClick = onPickClick,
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
}

@Composable
private fun TimeInputWithPickerField(
    label: String,
    value: String,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    onPickClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text("HH:mm") },
        singleLine = true,
        isError = isError,
        trailingIcon = {
            IconButton(onClick = onPickClick) {
                Icon(
                    painter = painterResource(Res.drawable.update_24px),
                    contentDescription = "选择时间",
                    modifier = Modifier.size(18.dp)
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Next
        ),
        shape = RoundedCornerShape(YouKeRadius.control),
        modifier = modifier
    )
}

@Composable
private fun InlineValidationErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
        shape = RoundedCornerShape(YouKeRadius.control),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun DialogActionFooter(
    saveEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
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
            Text(stringResource(Res.string.action_cancel))
        }
        Button(
            onClick = onSave,
            enabled = saveEnabled,
            shape = RoundedCornerShape(YouKeRadius.button),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
        ) {
            Text("保存", fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharedDatePickerDialog(
    initialDateText: String,
    fallbackDate: LocalDate,
    onDismiss: () -> Unit,
    onPicked: (String) -> Unit
) {
    val initialDate = remember(initialDateText, fallbackDate) {
        AiPreviewEditor.parseStrictIsoDate(initialDateText) ?: fallbackDate
    }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = remember(initialDate) {
            initialDate.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        val pickedDate = Instant.fromEpochMilliseconds(millis)
                            .toLocalDateTime(TimeZone.UTC)
                            .date
                        onPicked(pickedDate.toString())
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text(stringResource(Res.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharedTimePickerDialog(
    title: String,
    initialTimeText: String,
    defaultHour: Int,
    onDismiss: () -> Unit,
    onPicked: (String) -> Unit
) {
    val (initialHour, initialMinute) = remember(initialTimeText, defaultHour) {
        val norm = AiPreviewEditor.parseNormalizedTime(initialTimeText)
        if (norm != null) {
            val parts = norm.split(':')
            parts[0].toInt() to parts[1].toInt()
        } else {
            defaultHour to 0
        }
    }
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val hh = timePickerState.hour.toString().padStart(2, '0')
                    val mm = timePickerState.minute.toString().padStart(2, '0')
                    onPicked("$hh:$mm")
                }
            ) {
                Text(stringResource(Res.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        }
    ) {
        TimePicker(state = timePickerState)
    }
}
