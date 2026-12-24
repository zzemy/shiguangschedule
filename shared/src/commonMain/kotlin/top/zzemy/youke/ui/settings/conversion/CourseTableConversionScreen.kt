package top.zzemy.youke.ui.settings.conversion

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.zzemy.youke.Destination
import top.zzemy.youke.data.di.AppStorage
import top.zzemy.youke.tool.ExternalFileManager
import top.zzemy.youke.tool.FileManagerCallbacks
import top.zzemy.youke.tool.rememberFileManager
import top.zzemy.youke.ui.components.InfoCard
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.components.ShareDialog
import top.zzemy.youke.ui.components.YouKeSnackbarHost
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import kotlinx.coroutines.launch
import okio.Buffer
import okio.FileSystem
import okio.SYSTEM
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.a11y_details
import youke.shared.generated.resources.archive_24px
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.calendar_month_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.chevron_right_24px
import youke.shared.generated.resources.desc_backup_restore
import youke.shared.generated.resources.desc_export_ics_with_alarm
import youke.shared.generated.resources.desc_export_json_with_config
import youke.shared.generated.resources.desc_import_json
import youke.shared.generated.resources.desc_school_import_quick
import youke.shared.generated.resources.desc_sync_to_system_calendar
import youke.shared.generated.resources.download_24px
import youke.shared.generated.resources.item_backup_restore
import youke.shared.generated.resources.item_export_course_file
import youke.shared.generated.resources.item_export_ics_file
import youke.shared.generated.resources.item_import_course_file
import youke.shared.generated.resources.item_school_system_import
import youke.shared.generated.resources.item_sync_to_system_calendar
import youke.shared.generated.resources.school_24px
import youke.shared.generated.resources.section_file_conversion
import youke.shared.generated.resources.section_school_import
import youke.shared.generated.resources.section_sync
import youke.shared.generated.resources.snackbar_file_save_canceled
import youke.shared.generated.resources.snackbar_file_selection_canceled
import youke.shared.generated.resources.title_conversion
import youke.shared.generated.resources.upload_24px
import kotlin.time.Clock

/**
 * 课表导入导出与转换设置主界面。
 * 整合了跨平台文件导入导出、教务系统导入、系统日历同步等功能。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseTableConversionScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: CourseTableConversionViewModel = koinViewModel(),
    appStorage: AppStorage = koinInject()
) {
    val uiState by viewModel.uiState.collectAsState()
    val pendingFile by ExternalFileManager.pendingFile.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val snackbarFileSelectionCanceled = stringResource(Res.string.snackbar_file_selection_canceled)
    val snackbarFileSaveCanceled = stringResource(Res.string.snackbar_file_save_canceled)

    var pendingImportTableId by remember { mutableStateOf<String?>(null) }

    var pendingShareFilePath by remember { mutableStateOf<String?>(null) }
    var shareFilePath by remember { mutableStateOf<String?>(null) }
    var shareFileMimeType by remember { mutableStateOf("application/json") }

    LaunchedEffect(pendingFile) {
        if (pendingFile?.targetDestination == Destination.CourseTableConversion) {
            viewModel.onImportClick()
        }
    }

    val fileManager = rememberFileManager(
        callbacks = FileManagerCallbacks(
            onFileImported = { bytes, _ ->
                val tableId = pendingImportTableId
                if (bytes != null && tableId != null) {
                    val source = Buffer().write(bytes)
                    viewModel.handleFileImport(tableId, source)
                } else if (bytes == null) {
                    coroutineScope.launch { snackbarHostState.showSnackbar(snackbarFileSelectionCanceled) }
                }
                pendingImportTableId = null
            },
            onFileExported = { success ->
                if (success) {
                    shareFilePath = pendingShareFilePath
                } else {
                    pendingShareFilePath = null
                    coroutineScope.launch { snackbarHostState.showSnackbar(snackbarFileSaveCanceled) }
                }
            }
        )
    )

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ConversionEvent.LaunchImportFilePicker -> {
                    pendingImportTableId = event.tableId
                    fileManager.importFile(listOf("json"))
                }
                is ConversionEvent.LaunchExportFileCreator -> {
                    val timestamp = Clock.System.now().toEpochMilliseconds()
                    val fileName = "youke_$timestamp.json"
                    val bytes = event.jsonContent.encodeToByteArray()

                    val shareTempDir = appStorage.cacheDir / "share_temp"
                    val tempFilePath = shareTempDir / fileName
                    FileSystem.SYSTEM.createDirectories(shareTempDir)
                    FileSystem.SYSTEM.write(tempFilePath) {
                        write(bytes)
                    }
                    pendingShareFilePath = tempFilePath.toString()
                    shareFileMimeType = "application/json"
                    fileManager.exportFile(fileName, bytes)
                }
                is ConversionEvent.LaunchExportIcsFileCreator -> {
                    val timestamp = Clock.System.now().toEpochMilliseconds()
                    val fileName = "youke_$timestamp.ics"
                    val bytes = event.icsContent.encodeToByteArray()
                    val shareTempDir = appStorage.cacheDir / "share_temp"
                    val tempFilePath = shareTempDir / fileName
                    FileSystem.SYSTEM.createDirectories(shareTempDir)
                    FileSystem.SYSTEM.write(tempFilePath) {
                        write(bytes)
                    }
                    pendingShareFilePath = tempFilePath.toString()
                    shareFileMimeType = "text/calendar"

                    fileManager.exportFile(fileName, bytes)
                }
                is ConversionEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(Res.string.title_conversion),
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
                if (uiState.isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        },
        snackbarHost = { YouKeSnackbarHost(hostState = snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = YouKeSpacing.pageHorizontal, vertical = YouKeSpacing.md),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sectionGap)
        ) {
            SectionHeader(title = stringResource(Res.string.section_file_conversion))
            InfoCard(contentPadding = PaddingValues(vertical = YouKeSpacing.xs)) {
                ConversionRow(
                    icon = vectorResource(Res.drawable.download_24px),
                    title = stringResource(Res.string.item_import_course_file),
                    desc = stringResource(Res.string.desc_import_json),
                    onClick = { viewModel.onImportClick() }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                ConversionRow(
                    icon = vectorResource(Res.drawable.upload_24px),
                    title = stringResource(Res.string.item_export_course_file),
                    desc = stringResource(Res.string.desc_export_json_with_config),
                    onClick = { viewModel.onExportClick() }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                ConversionRow(
                    icon = vectorResource(Res.drawable.calendar_month_24px),
                    title = stringResource(Res.string.item_export_ics_file),
                    desc = stringResource(Res.string.desc_export_ics_with_alarm),
                    onClick = { viewModel.onExportIcsClick() }
                )
            }

            SectionHeader(title = stringResource(Res.string.section_school_import))
            InfoCard(contentPadding = PaddingValues(vertical = YouKeSpacing.xs)) {
                ConversionRow(
                    icon = vectorResource(Res.drawable.school_24px),
                    title = stringResource(Res.string.item_school_system_import),
                    desc = stringResource(Res.string.desc_school_import_quick),
                    onClick = {
                        top.zzemy.youke.ui.exam.ExamCenterPendingTabRequest.openScheduleTab = true
                        onNavigate(Destination.ExamCenter)
                    }
                )
            }

            SectionHeader(title = stringResource(Res.string.section_sync))
            InfoCard(contentPadding = PaddingValues(vertical = YouKeSpacing.xs)) {
                ConversionRow(
                    icon = vectorResource(Res.drawable.calendar_today_24px),
                    title = stringResource(Res.string.item_sync_to_system_calendar),
                    desc = stringResource(Res.string.desc_sync_to_system_calendar),
                    onClick = { viewModel.onSyncToCalendarClick() }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
                ConversionRow(
                    icon = vectorResource(Res.drawable.archive_24px),
                    title = stringResource(Res.string.item_backup_restore),
                    desc = stringResource(Res.string.desc_backup_restore),
                    onClick = { onNavigate(Destination.BackupAndRestore) }
                )
            }

            Spacer(Modifier.height(YouKeSpacing.md))
        }
    }

    ConversionDialogOverlay(
        uiState = uiState,
        onDismiss = {
            viewModel.dismissDialog()
            ExternalFileManager.consumeFile()
        },
        onConfirmImport = { tableId ->
            val externalFile = ExternalFileManager.consumeFile()
            if (externalFile?.targetDestination == Destination.CourseTableConversion) {
                val source = Buffer().write(externalFile.bytes)
                viewModel.handleFileImport(tableId, source)
                viewModel.dismissDialog()
            } else {
                viewModel.onImportTableSelected(tableId)
            }
        },
        onConfirmExport = { id, mins -> viewModel.onExportTableSelected(id, mins) }
    )

    shareFilePath?.let { path ->
        ShareDialog(
            filePath = path,
            mimeType = shareFileMimeType,
            onDismiss = {
                shareFilePath = null
                pendingShareFilePath = null
            }
        )
    }
}

/**
 * 转换页面的列表行子组件。
 */
@Composable
private fun ConversionRow(
    icon: ImageVector,
    title: String,
    desc: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = YouKeSpacing.cardPadding, vertical = YouKeSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
    ) {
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
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = vectorResource(Res.drawable.chevron_right_24px),
            contentDescription = stringResource(Res.string.a11y_details),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}