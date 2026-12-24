package top.zzemy.youke.ui.settings.update

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.zzemy.youke.data.model.RepoType
import top.zzemy.youke.data.model.RepositoryInfo
import top.zzemy.youke.ui.components.InfoCard
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.action_update
import youke.shared.generated.resources.action_updating
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.label_password_or_token_value
import youke.shared.generated.resources.label_private_repo_credentials
import youke.shared.generated.resources.label_repo_branch
import youke.shared.generated.resources.label_repo_url
import youke.shared.generated.resources.label_select_repo
import youke.shared.generated.resources.label_username_or_token_key
import youke.shared.generated.resources.text_select_repo_hint
import youke.shared.generated.resources.title_update_log
import youke.shared.generated.resources.title_update_repo_screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateRepoScreen(
    onBack: () -> Unit,
    viewModel: UpdateRepoViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.title_update_repo_screen),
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
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = YouKeSpacing.pageHorizontal, vertical = YouKeSpacing.md),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sectionGap)
        ) {
            SectionHeader(title = stringResource(Res.string.label_select_repo))
            RepoSelectionCard(
                repoList = uiState.repoList,
                selectedRepo = uiState.selectedRepo,
                currentUrl = uiState.currentEditableUrl,
                currentBranch = uiState.currentEditableBranch,
                currentUsername = uiState.currentEditableUsername,
                currentPassword = uiState.currentEditablePassword,
                isUpdating = uiState.isUpdating,
                isDeveloperModeEnabled = uiState.isDeveloperModeEnabled,
                onRepoSelected = { repo -> viewModel.selectRepository(repo) },
                onUrlChanged = { url -> viewModel.updateCurrentUrl(url) },
                onBranchChanged = { branch -> viewModel.updateCurrentBranch(branch) },
                onUsernameChanged = { username -> viewModel.updateCurrentUsername(username) },
                onPasswordChanged = { password -> viewModel.updateCurrentPassword(password) },
                onUpdateClicked = { viewModel.startUpdate() }
            )

            SectionHeader(title = stringResource(Res.string.title_update_log))
            LogDisplayCard(logs = uiState.logs)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoSelectionCard(
    repoList: List<RepositoryInfo>,
    selectedRepo: RepositoryInfo?,
    currentUrl: String,
    currentBranch: String,
    currentUsername: String,
    currentPassword: String,
    isUpdating: Boolean,
    isDeveloperModeEnabled: Boolean,
    onRepoSelected: (RepositoryInfo) -> Unit,
    onUrlChanged: (String) -> Unit,
    onBranchChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onUpdateClicked: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    InfoCard {
        Column(verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)) {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded }
            ) {
                OutlinedTextField(
                    value = selectedRepo?.name ?: stringResource(Res.string.text_select_repo_hint),
                    onValueChange = {},
                    readOnly = true,
                    shape = RoundedCornerShape(YouKeRadius.control),
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true)
                        .fillMaxWidth(),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) }
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    val displayRepos = repoList.filter { repo ->
                        if (!isDeveloperModeEnabled) {
                            repo.repoType != RepoType.CUSTOM && repo.repoType != RepoType.PRIVATE_REPO
                        } else {
                            true
                        }
                    }

                    displayRepos.forEach { repo ->
                        DropdownMenuItem(
                            text = { Text(repo.name) },
                            onClick = {
                                onRepoSelected(repo)
                                expanded = false
                            }
                        )
                    }
                }
            }

            RepoEditOptions(
                selectedRepo = selectedRepo,
                currentUrl = currentUrl,
                currentBranch = currentBranch,
                onUrlChanged = onUrlChanged,
                onBranchChanged = onBranchChanged,
                currentUsername = currentUsername,
                currentPassword = currentPassword,
                onUsernameChanged = onUsernameChanged,
                onPasswordChanged = onPasswordChanged
            )

            Button(
                onClick = onUpdateClicked,
                enabled = !isUpdating,
                shape = RoundedCornerShape(YouKeRadius.button),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = if (isUpdating) {
                        stringResource(Res.string.action_updating)
                    } else {
                        stringResource(Res.string.action_update)
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }

            AnimatedVisibility(visible = isUpdating) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = YouKeSpacing.xs),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }
        }
    }
}

/**
 * 根据仓库类型和可编辑性显示编辑选项
 */
@Composable
fun RepoEditOptions(
    selectedRepo: RepositoryInfo?,
    currentUrl: String,
    currentBranch: String,
    onUrlChanged: (String) -> Unit,
    onBranchChanged: (String) -> Unit,
    currentUsername: String,
    currentPassword: String,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit
) {
    if (selectedRepo?.editable == true) {
        Column(verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)) {
            OutlinedTextField(
                value = currentUrl,
                onValueChange = onUrlChanged,
                label = { Text(stringResource(Res.string.label_repo_url)) },
                singleLine = true,
                shape = RoundedCornerShape(YouKeRadius.control),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = currentBranch,
                onValueChange = onBranchChanged,
                label = { Text(stringResource(Res.string.label_repo_branch)) },
                singleLine = true,
                shape = RoundedCornerShape(YouKeRadius.control),
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedRepo.repoType == RepoType.PRIVATE_REPO) {
                Spacer(modifier = Modifier.height(YouKeSpacing.xs))
                Text(
                    text = stringResource(Res.string.label_private_repo_credentials),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = currentUsername,
                    onValueChange = onUsernameChanged,
                    label = { Text(stringResource(Res.string.label_username_or_token_key)) },
                    singleLine = true,
                    shape = RoundedCornerShape(YouKeRadius.control),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = onPasswordChanged,
                    label = { Text(stringResource(Res.string.label_password_or_token_value)) },
                    singleLine = true,
                    shape = RoundedCornerShape(YouKeRadius.control),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun LogDisplayCard(logs: String) {
    val scrollState = rememberScrollState()

    LaunchedEffect(logs) {
        if (logs.isNotEmpty()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    InfoCard {
        SelectionContainer {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(YouKeRadius.control)),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
            ) {
                Text(
                    text = logs,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(YouKeSpacing.cardCompactPadding)
                        .verticalScroll(scrollState),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}