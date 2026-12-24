package top.zzemy.youke.ui.settings.notification

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import top.zzemy.youke.data.model.AutoControlMode
import top.zzemy.youke.ui.components.InfoCard
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.theme.YouKeSpacing
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_decrease
import youke.shared.generated.resources.a11y_increase
import youke.shared.generated.resources.add_24px
import youke.shared.generated.resources.desc_auto_mode_end_offset
import youke.shared.generated.resources.desc_auto_mode_start_offset
import youke.shared.generated.resources.desc_compat_wearable_sync
import youke.shared.generated.resources.item_auto_mode
import youke.shared.generated.resources.item_auto_mode_end_offset
import youke.shared.generated.resources.item_auto_mode_start_offset
import youke.shared.generated.resources.item_background_and_autostart
import youke.shared.generated.resources.item_compat_wearable_sync
import youke.shared.generated.resources.item_course_reminder
import youke.shared.generated.resources.item_dnd_permission
import youke.shared.generated.resources.item_exact_alarm_permission
import youke.shared.generated.resources.item_ignore_battery_optimization
import youke.shared.generated.resources.item_remind_time_before
import youke.shared.generated.resources.remind_time_minutes_format
import youke.shared.generated.resources.remove_24px
import youke.shared.generated.resources.section_title_general
import youke.shared.generated.resources.status_authorized
import youke.shared.generated.resources.status_disabled
import youke.shared.generated.resources.status_enabled
import youke.shared.generated.resources.status_unauthorized
import youke.shared.generated.resources.text_auto_mode_dependency
import youke.shared.generated.resources.text_permission_importance_detail
import youke.shared.generated.resources.text_permission_importance_title

/**
 * 常规设置卡片 UI 组件 (Android 专属)
 */
@Composable
fun GeneralSettingsCard(
    uiState: NotificationSettingsUiState,
    currentModeText: String?,
    onReminderToggle: (Boolean) -> Unit,
    onCompatWearableToggle: (Boolean) -> Unit,
    onAutoModeClick: () -> Unit,
    onAutoModeStartOffsetChange: (Int) -> Unit,
    onAutoModeEndOffsetChange: (Int) -> Unit,
    onRemindTimeClick: () -> Unit,
    onNotificationPermissionClick: () -> Unit = {},
    onAppSettingsClick: () -> Unit,
    onBatteryOptimizationClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // 仅在开启提醒开关但无权限时弹窗引导
    var showExactAlarmDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
    ) {
        SectionHeader(title = stringResource(Res.string.section_title_general))
        InfoCard(
            contentPadding = PaddingValues(vertical = YouKeSpacing.cardPadding)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 权限说明头部
                Column(modifier = Modifier.padding(horizontal = YouKeSpacing.cardPadding)) {
                    Text(
                        text = stringResource(Res.string.text_permission_importance_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(Res.string.text_permission_importance_detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = YouKeSpacing.md, horizontal = YouKeSpacing.cardPadding),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                // 1. 上课提醒主开关
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .padding(horizontal = YouKeSpacing.cardPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.item_course_reminder),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f).padding(end = YouKeSpacing.md)
                    )
                    Switch(
                        checked = uiState.reminderEnabled,
                        onCheckedChange = { targetState ->
                            if (targetState) {
                                if (hasExactAlarmPermission(context)) {
                                    onReminderToggle(true)
                                } else {
                                    showExactAlarmDialog = true
                                }
                            } else {
                                onReminderToggle(false)
                            }
                        }
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = YouKeSpacing.sm, horizontal = YouKeSpacing.cardPadding),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                // 2. 兼容穿戴设备同步通知开关
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YouKeSpacing.cardPadding)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(Res.string.item_compat_wearable_sync),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f).padding(end = YouKeSpacing.md)
                        )
                        Switch(
                            checked = uiState.compatWearableSync,
                            onCheckedChange = onCompatWearableToggle
                        )
                    }
                    Text(
                        text = stringResource(Res.string.desc_compat_wearable_sync),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // 3. 上课自动模式
                SettingItemRow(
                    title = stringResource(Res.string.item_auto_mode),
                    currentValue = currentModeText,
                    onClick = onAutoModeClick
                )
                if (!uiState.reminderEnabled) {
                    Text(
                        text = stringResource(Res.string.text_auto_mode_dependency),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp)
                    )
                }

                // 3.1 自动模式时间偏移（仅在开启且模式为勿扰时可用）
                if (uiState.autoModeEnabled && uiState.autoControlMode == AutoControlMode.DND) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = YouKeSpacing.cardPadding),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    AutoModeOffsetStepper(
                        title = stringResource(Res.string.item_auto_mode_start_offset),
                        subtitle = stringResource(Res.string.desc_auto_mode_start_offset),
                        value = uiState.autoModeStartOffsetMinutes,
                        onValueChange = onAutoModeStartOffsetChange,
                        modifier = Modifier.padding(horizontal = YouKeSpacing.cardPadding)
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = YouKeSpacing.cardPadding),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    AutoModeOffsetStepper(
                        title = stringResource(Res.string.item_auto_mode_end_offset),
                        subtitle = stringResource(Res.string.desc_auto_mode_end_offset),
                        value = uiState.autoModeEndOffsetMinutes,
                        onValueChange = onAutoModeEndOffsetChange,
                        modifier = Modifier.padding(horizontal = YouKeSpacing.cardPadding)
                    )
                }

                HorizontalDivider()

                // 4. 提前提醒时间
                SettingItemRow(
                    title = stringResource(Res.string.item_remind_time_before),
                    currentValue = stringResource(Res.string.remind_time_minutes_format, uiState.remindBeforeMinutes),
                    onClick = onRemindTimeClick
                )

                // 5. 通知发送权限 (Android 13+)：未授权时提示前往开启
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    HorizontalDivider()
                    val notifyStatusText = if (uiState.notificationPermissionStatus) {
                        stringResource(Res.string.status_authorized)
                    } else {
                        "未开启（去开启）"
                    }
                    SettingItemRow(
                        title = "通知权限",
                        currentValue = notifyStatusText,
                        onClick = onNotificationPermissionClick
                    )
                    if (!uiState.notificationPermissionStatus) {
                        Text(
                            text = "未开启通知权限时，课程提醒与考试安排变更通知将无法弹出，请点击上方前往系统设置开启。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                        )
                    }
                }

                // 6. 精确闹钟权限 (Android 12+)：直接跳转页面
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider()
                    val statusText = if (uiState.exactAlarmStatus)
                        stringResource(Res.string.status_enabled)
                    else
                        stringResource(Res.string.status_disabled)

                    SettingItemRow(
                        title = stringResource(Res.string.item_exact_alarm_permission),
                        currentValue = statusText,
                        onClick = { openExactAlarmSettings(context) }
                    )
                }

                HorizontalDivider()

                // 6. 勿扰模式权限：直接跳转页面
                val dndStatusText = if (uiState.dndPermissionStatus)
                    stringResource(Res.string.status_authorized)
                else
                    stringResource(Res.string.status_unauthorized)

                SettingItemRow(
                    title = stringResource(Res.string.item_dnd_permission),
                    currentValue = dndStatusText,
                    onClick = { openDndSettings(context) }
                )

                HorizontalDivider()

                // 7. 后台与自启动
                SettingItemRow(
                    title = stringResource(Res.string.item_background_and_autostart),
                    onClick = onAppSettingsClick
                )

                HorizontalDivider()

                // 8. 忽略电池优化
                SettingItemRow(
                    title = stringResource(Res.string.item_ignore_battery_optimization),
                    onClick = onBatteryOptimizationClick
                )
            }
        }
    }

    // 点击开启上课提醒无权限时显示的弹窗
    if (showExactAlarmDialog) {
        ExactAlarmPermissionGuideDialog(
            onDismiss = { showExactAlarmDialog = false }
        )
    }
}

/**
 * 自动模式时间偏移的数字步进器（仅 Android 端使用）。
 *
 * @param value 当前分钟数
 * @param onValueChange 值变更回调，已自动夹紧到 [minValue]..[maxValue]
 */
@Composable
private fun AutoModeOffsetStepper(
    title: String,
    subtitle: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minValue: Int = 0,
    maxValue: Int = 60,
    step: Int = 5
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(
                    onClick = { onValueChange((value - step).coerceIn(minValue, maxValue)) },
                    enabled = value > minValue
                ) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.remove_24px),
                        contentDescription = stringResource(Res.string.a11y_decrease)
                    )
                }
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(min = 40.dp)
                        .padding(horizontal = 4.dp)
                )
                FilledTonalIconButton(
                    onClick = { onValueChange((value + step).coerceIn(minValue, maxValue)) },
                    enabled = value < maxValue
                ) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.add_24px),
                        contentDescription = stringResource(Res.string.a11y_increase)
                    )
                }
            }
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}