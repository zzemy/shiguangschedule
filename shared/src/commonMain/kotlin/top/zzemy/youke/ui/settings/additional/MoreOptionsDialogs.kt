package top.zzemy.youke.ui.settings.additional

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.zzemy.youke.data.model.StartScreen
import top.zzemy.youke.tool.UpdateStatus
import top.zzemy.youke.ui.theme.YouKeRadius
import org.jetbrains.compose.resources.stringResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.action_confirm
import youke.shared.generated.resources.btn_download_update
import youke.shared.generated.resources.dialog_checking_update
import youke.shared.generated.resources.dialog_current_version_latest
import youke.shared.generated.resources.dialog_new_version_found
import youke.shared.generated.resources.dialog_select_start_screen
import youke.shared.generated.resources.dialog_update_check_failed
import youke.shared.generated.resources.label_error_message
import youke.shared.generated.resources.label_version_prefix
import youke.shared.generated.resources.tip_please_wait

/**
 * 启动页面选择弹窗
 */
@Composable
fun StartScreenSelectionDialog(
    showDialog: Boolean,
    currentSelected: StartScreen,
    onDismiss: () -> Unit,
    onConfirm: (StartScreen) -> Unit
) {
    if (!showDialog) return

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(YouKeRadius.dialog),
        title = { Text(stringResource(Res.string.dialog_select_start_screen), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                StartScreen.entries.forEach { screen ->
                    ListItem(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onConfirm(screen) },
                        headlineContent = { Text(stringResource(screen.labelRes)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            RadioButton(
                                selected = screen == currentSelected,
                                onClick = { onConfirm(screen) }
                            )
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text(stringResource(Res.string.action_cancel))
            }
        }
    )
}

/**
 * 更新检查结果弹窗
 */
@Composable
fun UpdateResultDialog(
    showDialog: Boolean,
    updateStatus: UpdateStatus,
    onDismiss: () -> Unit,
    onDownloadClick: (String) -> Unit
) {
    if (!showDialog || updateStatus is UpdateStatus.Idle || updateStatus is UpdateStatus.NotSupported) return

    if (updateStatus is UpdateStatus.Checking) {
        AlertDialog(
            onDismissRequest = { },
            shape = RoundedCornerShape(YouKeRadius.dialog),
            title = { Text(stringResource(Res.string.dialog_checking_update), fontWeight = FontWeight.Bold) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(Res.string.tip_please_wait))
                }
            },
            confirmButton = {}
        )
        return
    }

    val (title, text, confirmBtn) = when (updateStatus) {
        is UpdateStatus.Found -> Triple(
            stringResource(Res.string.dialog_new_version_found, updateStatus.versionName),
            updateStatus.changelog,
            @Composable {
                Button(onClick = { onDownloadClick(updateStatus.targetUrl) }) {
                    Text(stringResource(Res.string.btn_download_update))
                }
            }
        )
        is UpdateStatus.Latest -> Triple(
            stringResource(Res.string.dialog_current_version_latest),
            stringResource(Res.string.label_version_prefix, updateStatus.currentVersion),
            null
        )
        is UpdateStatus.Error -> Triple(
            stringResource(Res.string.dialog_update_check_failed),
            stringResource(Res.string.label_error_message, updateStatus.message),
            null
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(YouKeRadius.dialog),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 350.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = { confirmBtn?.invoke() },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (updateStatus is UpdateStatus.Found) Res.string.action_cancel else Res.string.action_confirm))
            }
        }
    )
}