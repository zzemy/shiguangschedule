package top.zzemy.youke.ui.settings.backup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import top.zzemy.youke.tool.FileManagerCallbacks
import top.zzemy.youke.tool.rememberFileManager
import top.zzemy.youke.ui.components.InfoCard
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.components.YouKeSnackbarHost
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import okio.Buffer
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.action_confirm
import youke.shared.generated.resources.action_reset
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.backup_target_local_zip
import youke.shared.generated.resources.backup_target_webdav
import youke.shared.generated.resources.chevron_right_24px
import youke.shared.generated.resources.cloud_24px
import youke.shared.generated.resources.desc_backup_data
import youke.shared.generated.resources.desc_restore_data
import youke.shared.generated.resources.desc_webdav_connected
import youke.shared.generated.resources.desc_webdav_path_hint
import youke.shared.generated.resources.desc_webdav_unconfigured
import youke.shared.generated.resources.dialog_title_backup_target
import youke.shared.generated.resources.dialog_title_config_webdav
import youke.shared.generated.resources.dialog_title_restore_source
import youke.shared.generated.resources.download_24px
import youke.shared.generated.resources.error_stream_open_failed
import youke.shared.generated.resources.error_webdav_unconfigured
import youke.shared.generated.resources.item_backup_data
import youke.shared.generated.resources.item_backup_restore
import youke.shared.generated.resources.item_restore_data
import youke.shared.generated.resources.item_webdav_config
import youke.shared.generated.resources.label_webdav_account
import youke.shared.generated.resources.label_webdav_path
import youke.shared.generated.resources.label_webdav_pwd_empty
import youke.shared.generated.resources.label_webdav_pwd_saved
import youke.shared.generated.resources.label_webdav_url
import youke.shared.generated.resources.section_data_maintenance
import youke.shared.generated.resources.section_service_config
import youke.shared.generated.resources.title_loading
import youke.shared.generated.resources.toast_operation_failed
import youke.shared.generated.resources.toast_operation_success
import youke.shared.generated.resources.upload_24px
import youke.shared.generated.resources.visibility_24px
import youke.shared.generated.resources.visibility_off_24px
import kotlin.time.Clock

/**
 * 备份/恢复的目标媒介枚举
 */
enum class BackupTarget(val stringRes: StringResource) {
    WEBDAV(Res.string.backup_target_webdav),
    LOCAL_ZIP(Res.string.backup_target_local_zip)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    viewModel: BackupViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showConfigDialog by remember { mutableStateOf(false) }
    var showBackupTargetDialog by remember { mutableStateOf(false) }
    var showRestoreTargetDialog by remember { mutableStateOf(false) }

    val streamOpenFailedMsg = stringResource(Res.string.error_stream_open_failed)
    val webdavUnconfiguredMsg = stringResource(Res.string.error_webdav_unconfigured)
    val opSuccessMsg = stringResource(Res.string.toast_operation_success)
    val opFailedPrefix = stringResource(Res.string.toast_operation_failed, "")

    val fileManager = rememberFileManager(
        FileManagerCallbacks(
            onFileImported = { bytes, _ ->
                if (bytes != null) {
                    scope.launch {
                        try {
                            val buffer = Buffer().write(bytes)
                            viewModel.importFromLocalZip(buffer)
                        } catch (_: Exception) {
                            snackbarHostState.showSnackbar(streamOpenFailedMsg)
                        }
                    }
                }
            },
            onFileExported = { success ->
                if (!success) {
                    scope.launch { snackbarHostState.showSnackbar(streamOpenFailedMsg) }
                }
            }
        )
    )

    LaunchedEffect(state.testResult) {
        when (val result = state.testResult) {
            is TestResult.Error -> {
                snackbarHostState.showSnackbar(
                    message = opFailedPrefix + result.message,
                    duration = SnackbarDuration.Short
                )
            }
            is TestResult.Success -> {
                snackbarHostState.showSnackbar(
                    message = opSuccessMsg,
                    duration = SnackbarDuration.Short
                )
            }
            TestResult.Idle -> {}
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(Res.string.item_backup_restore),
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.arrow_back_24px),
                                contentDescription = stringResource(Res.string.a11y_back)
                            )
                        }
                    }
                )
                AnimatedVisibility(visible = state.isBusy || state.isTesting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        snackbarHost = { YouKeSnackbarHost(hostState = snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = YouKeSpacing.pageHorizontal, vertical = YouKeSpacing.md),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sectionGap)
        ) {
            CardGroup(title = stringResource(Res.string.section_data_maintenance)) {
                MenuActionItem(
                    title = stringResource(Res.string.item_backup_data),
                    subtitle = stringResource(Res.string.desc_backup_data),
                    icon = vectorResource(Res.drawable.upload_24px),
                    enabled = !state.isBusy,
                    onClick = { showBackupTargetDialog = true }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                MenuActionItem(
                    title = stringResource(Res.string.item_restore_data),
                    subtitle = stringResource(Res.string.desc_restore_data),
                    icon = vectorResource(Res.drawable.download_24px),
                    enabled = !state.isBusy,
                    onClick = { showRestoreTargetDialog = true }
                )
            }

            CardGroup(title = stringResource(Res.string.section_service_config)) {
                MenuActionItem(
                    title = stringResource(Res.string.item_webdav_config),
                    subtitle = if (state.baseUrl.isBlank()) {
                        stringResource(Res.string.desc_webdav_unconfigured)
                    } else {
                        stringResource(Res.string.desc_webdav_connected, state.baseUrl)
                    },
                    icon = vectorResource(Res.drawable.cloud_24px),
                    onClick = { showConfigDialog = true }
                )
            }
        }
    }

    if (showConfigDialog) {
        WebDavConfigDialog(
            state = state,
            onDismiss = { showConfigDialog = false },
            onSave = { u, n, p, r ->
                viewModel.testWebDavConnection(u, n, p, r)
                showConfigDialog = false
            },
            onDisconnect = {
                viewModel.disconnectWebDav()
                showConfigDialog = false
            }
        )
    }

    if (showBackupTargetDialog) {
        TargetSelectionDialog(
            title = stringResource(Res.string.dialog_title_backup_target),
            onDismiss = { showBackupTargetDialog = false },
            onTargetSelected = { target ->
                showBackupTargetDialog = false
                when (target) {
                    BackupTarget.WEBDAV -> {
                        if (state.baseUrl.isNotBlank()) {
                            viewModel.backupToWebDav()
                        } else {
                            scope.launch { snackbarHostState.showSnackbar(webdavUnconfiguredMsg) }
                        }
                    }
                    BackupTarget.LOCAL_ZIP -> {
                        scope.launch {
                            val buffer = Buffer()
                            val isSuccess = viewModel.exportToLocalZip(buffer)

                            if (isSuccess) {
                                val bytes = buffer.readByteArray()

                                if (bytes.isNotEmpty()) {
                                    val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
                                    val year = now.year
                                    val month = now.month.number.toString().padStart(2, '0')
                                    val day = now.day.toString().padStart(2, '0')
                                    val defaultFileName = "YouKe_Backup_${year}${month}${day}.zip"
                                    fileManager.exportFile(defaultFileName, bytes)
                                } else {
                                    snackbarHostState.showSnackbar(streamOpenFailedMsg)
                                }
                            }
                        }
                    }
                }
            }
        )
    }

    if (showRestoreTargetDialog) {
        TargetSelectionDialog(
            title = stringResource(Res.string.dialog_title_restore_source),
            onDismiss = { showRestoreTargetDialog = false },
            onTargetSelected = { target ->
                showRestoreTargetDialog = false
                when (target) {
                    BackupTarget.WEBDAV -> {
                        if (state.baseUrl.isNotBlank()) {
                            viewModel.restoreFromWebDav()
                        } else {
                            scope.launch { snackbarHostState.showSnackbar(webdavUnconfiguredMsg) }
                        }
                    }
                    BackupTarget.LOCAL_ZIP -> {
                        fileManager.importFile(listOf("zip"))
                    }
                }
            }
        )
    }
}

@Composable
fun CardGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)) {
        SectionHeader(title = title)
        InfoCard(
            contentPadding = PaddingValues(vertical = YouKeSpacing.xs),
            content = content
        )
    }
}

@Composable
fun MenuActionItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
        },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(YouKeRadius.chip))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        trailingContent = {
            Icon(
                imageVector = vectorResource(Res.drawable.chevron_right_24px),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 2.dp)
    )
}

@Composable
fun TargetSelectionDialog(
    title: String,
    onDismiss: () -> Unit,
    onTargetSelected: (BackupTarget) -> Unit
) {
    var selectedTarget by remember { mutableStateOf(BackupTarget.entries.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(YouKeRadius.dialog),
        title = { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                BackupTarget.entries.forEach { target ->
                    val isSelected = target == selectedTarget

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(YouKeRadius.control))
                            .clickable { selectedTarget = target }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { selectedTarget = target }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(target.stringRes),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = { onTargetSelected(selectedTarget) },
                shape = RoundedCornerShape(YouKeRadius.button),
                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
            ) {
                Text(stringResource(Res.string.action_confirm))
            }
        }
    )
}

@Composable
fun WebDavConfigDialog(
    state: BackupUiState,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit,
    onDisconnect: () -> Unit
) {
    var inputUrl by remember { mutableStateOf(state.baseUrl) }
    var inputUsername by remember { mutableStateOf(state.username) }
    var inputPassword by remember { mutableStateOf("") }
    var inputRootPath by remember { mutableStateOf(state.rootPath) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(YouKeRadius.dialog),
        title = {
            Text(
                text = stringResource(Res.string.dialog_title_config_webdav),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = inputUrl,
                    onValueChange = { inputUrl = it },
                    label = { Text(stringResource(Res.string.label_webdav_url)) },
                    singleLine = true,
                    shape = RoundedCornerShape(YouKeRadius.control),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = inputUsername,
                    onValueChange = { inputUsername = it },
                    label = { Text(stringResource(Res.string.label_webdav_account)) },
                    singleLine = true,
                    shape = RoundedCornerShape(YouKeRadius.control),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = inputPassword,
                    onValueChange = { inputPassword = it },
                    label = {
                        Text(
                            if (state.hasSavedPassword) stringResource(Res.string.label_webdav_pwd_saved)
                            else stringResource(Res.string.label_webdav_pwd_empty)
                        )
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                painter = painterResource(
                                    if (passwordVisible) Res.drawable.visibility_off_24px else Res.drawable.visibility_24px
                                ),
                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(YouKeRadius.control),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = inputRootPath,
                    onValueChange = { inputRootPath = it },
                    label = { Text(stringResource(Res.string.label_webdav_path)) },
                    supportingText = { Text(stringResource(Res.string.desc_webdav_path_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(YouKeRadius.control),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(inputUrl, inputUsername, inputPassword, inputRootPath) },
                enabled = !state.isTesting,
                shape = RoundedCornerShape(YouKeRadius.button)
            ) {
                Text(
                    if (state.isTesting) stringResource(Res.string.title_loading)
                    else stringResource(Res.string.action_confirm)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onDisconnect()
                onDismiss()
            }) {
                Text(
                    text = stringResource(Res.string.action_reset),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    )
}