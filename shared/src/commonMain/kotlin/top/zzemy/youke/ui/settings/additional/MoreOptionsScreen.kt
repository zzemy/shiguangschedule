package top.zzemy.youke.ui.settings.additional

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.qualifier.named
import top.zzemy.youke.Destination
import top.zzemy.youke.tool.UpdateChecker
import top.zzemy.youke.tool.UpdatePlatform
import top.zzemy.youke.tool.UpdateStatus
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.settings.SettingsViewModel
import top.zzemy.youke.ui.theme.YouKeElevation
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeStroke
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.app_name
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.code_24px
import youke.shared.generated.resources.home_24px
import youke.shared.generated.resources.item_check_software_update
import youke.shared.generated.resources.item_developer_options
import youke.shared.generated.resources.item_github_repo
import youke.shared.generated.resources.item_language_settings
import youke.shared.generated.resources.item_open_source_licenses
import youke.shared.generated.resources.item_start_screen_settings
import youke.shared.generated.resources.item_update_repo
import youke.shared.generated.resources.label_version_prefix
import youke.shared.generated.resources.language_24px
import youke.shared.generated.resources.list_alt_24px
import youke.shared.generated.resources.palette_24px
import youke.shared.generated.resources.theme_settings_title
import youke.shared.generated.resources.title_more_options
import youke.shared.generated.resources.update_24px

private const val GITHUB_REPO_URL = "https://github.com/zzemy/shiguangschedule"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreOptionsScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel(),
    updateChecker: UpdateChecker = koinInject()
) {
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val uriHandler = LocalUriHandler.current

    val appVersionName: String = koinInject(named("AppVersionName"))

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isDeveloperModeEnabled = uiState.appSettings.developerModeEnabled

    var updateStatus by remember { mutableStateOf<UpdateStatus>(UpdateStatus.Idle) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showStartScreenDialog by remember { mutableStateOf(false) }

    val startUpdateCheck: () -> Unit = {
        updateStatus = UpdateStatus.Checking
        showUpdateDialog = true
        coroutineScope.launch {
            updateStatus = updateChecker.checkUpdate(UpdatePlatform.GITHUB, appVersionName)
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.title_more_options),
                        style = MaterialTheme.typography.titleLarge,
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
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 应用信息头部
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DynamicAppIconHeader(
                    isDeveloperModeEnabled = isDeveloperModeEnabled,
                    onTriggerDeveloperMode = { viewModel.onDeveloperModeChanged(true) }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = stringResource(Res.string.label_version_prefix, appVersionName),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    if (isDeveloperModeEnabled) {
                        StatusBadge(
                            text = stringResource(Res.string.item_developer_options),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = CircleShape
                        )
                    }
                }
            }

            // 设置列表卡片
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = YouKeElevation.none),
                border = BorderStroke(
                    width = YouKeStroke.hairline,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
                ),
                shape = RoundedCornerShape(YouKeRadius.cardLarge)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    SettingListItem(
                        icon = vectorResource(Res.drawable.update_24px),
                        title = stringResource(Res.string.item_check_software_update),
                        onClick = startUpdateCheck
                    )

                    SettingListItem(
                        icon = vectorResource(Res.drawable.language_24px),
                        title = stringResource(Res.string.item_language_settings),
                        onClick = { onNavigate(Destination.LanguageSettings) }
                    )

                    SettingListItem(
                        icon = vectorResource(Res.drawable.palette_24px),
                        title = stringResource(Res.string.theme_settings_title),
                        onClick = { onNavigate(Destination.ThemeSettings) }
                    )

                    SettingListItem(
                        icon = vectorResource(Res.drawable.home_24px),
                        title = stringResource(Res.string.item_start_screen_settings),
                        onClick = { showStartScreenDialog = true },
                        trailingContent = {
                            Text(
                                text = stringResource(uiState.appSettings.startScreen.labelRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )

                    SettingListItem(
                        icon = vectorResource(Res.drawable.code_24px),
                        title = stringResource(Res.string.item_github_repo),
                        onClick = { uriHandler.openUri(GITHUB_REPO_URL) }
                    )

                    SettingListItem(
                        icon = vectorResource(Res.drawable.list_alt_24px),
                        title = stringResource(Res.string.item_open_source_licenses),
                        onClick = { onNavigate(Destination.OpenSourceLicenses) }
                    )

                    SettingListItem(
                        icon = vectorResource(Res.drawable.update_24px),
                        title = stringResource(Res.string.item_update_repo),
                        onClick = { onNavigate(Destination.UpdateRepo) },
                        showDivider = false
                    )

                    // 开发者模式收拢在次要区域
                    DeveloperModeSettingItem(
                        isDeveloperModeEnabled = isDeveloperModeEnabled,
                        onDeveloperModeChanged = { viewModel.onDeveloperModeChanged(it) }
                    )

                    AcknowledgmentContent()
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    StartScreenSelectionDialog(
        showDialog = showStartScreenDialog,
        currentSelected = uiState.appSettings.startScreen,
        onDismiss = { showStartScreenDialog = false },
        onConfirm = {
            viewModel.onStartScreenChanged(it)
            showStartScreenDialog = false
        }
    )

    UpdateResultDialog(
        showDialog = showUpdateDialog,
        updateStatus = updateStatus,
        onDismiss = {
            showUpdateDialog = false
            if (updateStatus !is UpdateStatus.Found) updateStatus = UpdateStatus.Idle
        },
        onDownloadClick = { targetUrl ->
            updateChecker.launchUpdate(targetUrl)
        }
    )
}
