package top.zzemy.youke.ui.settings.course

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.DualColor
import top.zzemy.youke.ui.theme.LocalIsDarkTheme
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_delete
import youke.shared.generated.resources.award_star_24px
import youke.shared.generated.resources.credit_error_invalid
import youke.shared.generated.resources.credit_support_format
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.label_advanced_options
import youke.shared.generated.resources.label_course_color
import youke.shared.generated.resources.label_course_time_section
import youke.shared.generated.resources.label_credit
import youke.shared.generated.resources.label_custom_time
import youke.shared.generated.resources.label_day_of_week
import youke.shared.generated.resources.label_position
import youke.shared.generated.resources.label_remark
import youke.shared.generated.resources.label_scheme_title
import youke.shared.generated.resources.label_section_range_suffix
import youke.shared.generated.resources.label_teacher
import youke.shared.generated.resources.location_on_24px
import youke.shared.generated.resources.person_24px
import youke.shared.generated.resources.sticky_note_2_24px
import youke.shared.generated.resources.week_days_full_names

/**
 * 课程方案卡片
 * 负责展示单个课程的时间、地点、老师等具体安排
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseSchemeCard(
    scheme: CourseScheme,
    courseColorMaps: List<DualColor>,
    timeSlots: List<TimeSlot>,
    onTeacherChange: (String) -> Unit,
    onPositionChange: (String) -> Unit,
    onCreditChange: (String) -> Unit,
    onRemarkChange: (String) -> Unit,
    onColorClick: () -> Unit,
    onTimeClick: () -> Unit,
    onWeeksClick: () -> Unit,
    onDayClick: () -> Unit,
    onRemoveClick: () -> Unit,
    onToggleCustomTime: (Boolean) -> Unit,
    showRemoveButton: Boolean,
    schemeNumber: Int = 1
) {
    val isDark = LocalIsDarkTheme.current
    val swatchColor = courseColorMaps.getOrNull(scheme.colorIndex)?.let {
        if (isDark) it.dark else it.light
    } ?: MaterialTheme.colorScheme.outlineVariant

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            ColorIndicatorSection(
                colorIndex = scheme.colorIndex,
                colorMaps = courseColorMaps,
                onClick = onColorClick
            )

            Column(
                modifier = Modifier
                    .padding(YouKeSpacing.cardPadding)
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
            ) {
                // 头部：方案编号 + 颜色选择胶囊 + 删除按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.label_scheme_title, schemeNumber),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.xs)
                    ) {
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(YouKeRadius.chip))
                                .clickable(onClick = onColorClick)
                                .padding(horizontal = YouKeSpacing.sm, vertical = YouKeSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                            )
                            Text(
                                text = stringResource(Res.string.label_course_color),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (showRemoveButton) {
                            IconButton(
                                onClick = onRemoveClick,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    vectorResource(Res.drawable.delete_24px),
                                    contentDescription = stringResource(Res.string.a11y_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // 教师与地点
                OutlinedTextField(
                    value = scheme.teacher,
                    onValueChange = onTeacherChange,
                    label = { Text(stringResource(Res.string.label_teacher)) },
                    leadingIcon = {
                        Icon(
                            vectorResource(Res.drawable.person_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(YouKeRadius.control),
                    singleLine = true
                )

                OutlinedTextField(
                    value = scheme.position,
                    onValueChange = onPositionChange,
                    label = { Text(stringResource(Res.string.label_position)) },
                    leadingIcon = {
                        Icon(
                            vectorResource(Res.drawable.location_on_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(YouKeRadius.control),
                    singleLine = true
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )

                // 上课时间与周次分组
                Column(verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(YouKeRadius.control))
                            .clickable { onToggleCustomTime(!scheme.isCustomTime) }
                            .padding(horizontal = YouKeSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(Res.string.label_course_time_section),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(Res.string.label_custom_time),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = scheme.isCustomTime,
                            onCheckedChange = onToggleCustomTime
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                    ) {
                        if (scheme.isCustomTime) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                            ) {
                                val dayNames = stringArrayResource(Res.array.week_days_full_names)
                                TimeSection(
                                    dayName = stringResource(Res.string.label_day_of_week),
                                    timeDesc = dayNames.getOrNull(scheme.day - 1) ?: "",
                                    onClick = onDayClick,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                TimeSection(
                                    dayName = stringResource(Res.string.label_custom_time),
                                    timeDesc = "${scheme.customStartTime.ifBlank { "00:00" }}-${scheme.customEndTime.ifBlank { "00:00" }}",
                                    onClick = onTimeClick,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            val dayNames = stringArrayResource(Res.array.week_days_full_names)
                            val startAlias = timeSlots.find { it.number == scheme.startSection }?.alias
                            val endAlias = timeSlots.find { it.number == scheme.endSection }?.alias
                            val startDisplay = startAlias ?: scheme.startSection.toString()
                            val endDisplay = endAlias ?: scheme.endSection.toString()

                            val sectionRangeSuffix = stringResource(Res.string.label_section_range_suffix)
                            val timeDesc = if (startDisplay == endDisplay) {
                                "$startDisplay $sectionRangeSuffix"
                            } else {
                                "$startDisplay-$endDisplay $sectionRangeSuffix"
                            }

                            TimeSection(
                                dayName = dayNames.getOrNull(scheme.day - 1) ?: "",
                                timeDesc = timeDesc,
                                onClick = onTimeClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }

                        WeekSection(
                            selectedWeeks = scheme.weeks,
                            onClick = onWeeksClick,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )

                // 高级信息：学分与备注
                Text(
                    text = stringResource(Res.string.label_advanced_options),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = scheme.credit,
                    onValueChange = { newValue ->
                        if (newValue.isEmpty() || (newValue.all { it.isDigit() || it == '.' } && newValue.count { it == '.' } <= 1)) {
                            onCreditChange(newValue)
                        }
                    },
                    label = { Text(stringResource(Res.string.label_credit)) },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = {
                        Icon(
                            vectorResource(Res.drawable.award_star_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    ),
                    shape = RoundedCornerShape(YouKeRadius.control),
                    singleLine = true,
                    isError = scheme.credit.endsWith("."),
                    supportingText = {
                        if (scheme.credit.endsWith(".")) {
                            Text(stringResource(Res.string.credit_error_invalid))
                        } else {
                            Text(stringResource(Res.string.credit_support_format))
                        }
                    }
                )

                OutlinedTextField(
                    value = scheme.remark,
                    onValueChange = onRemarkChange,
                    label = { Text(stringResource(Res.string.label_remark)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp, max = 140.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = vectorResource(Res.drawable.sticky_note_2_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    minLines = 1,
                    maxLines = 5,
                    supportingText = {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "${scheme.remark.length} / 300",
                                modifier = Modifier.align(Alignment.CenterEnd),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    },
                    shape = RoundedCornerShape(YouKeRadius.control),
                    textStyle = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}