package top.zzemy.youke.ui.settings.contribution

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import top.zzemy.youke.data.model.ContributionList
import top.zzemy.youke.ui.components.LoadingPlaceholder
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back_to_previous
import youke.shared.generated.resources.a11y_contributor_avatar
import youke.shared.generated.resources.action_retry
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.label_github
import youke.shared.generated.resources.label_loading
import youke.shared.generated.resources.people_alt_24px
import youke.shared.generated.resources.tab_adapter_development
import youke.shared.generated.resources.tab_app_development
import youke.shared.generated.resources.text_loading_failed
import youke.shared.generated.resources.text_no_contributors
import youke.shared.generated.resources.title_contribution_list

/**
 * 贡献者列表主界面
 *
 * @param onBack 返回上一页回调
 * @param viewModel 状态管理 ViewModel
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContributionScreen(
    onBack: () -> Unit,
    viewModel: ContributionViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val selectedTabIndex by viewModel.selectedTabIndex.collectAsState()
    val uriHandler = LocalUriHandler.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.title_contribution_list),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.arrow_back_24px),
                            contentDescription = stringResource(Res.string.a11y_back_to_previous)
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            ContributionTabs(
                selectedTabIndex = selectedTabIndex,
                onTabSelected = viewModel::selectTab
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = YouKeSpacing.pageHorizontal),
                contentAlignment = Alignment.Center
            ) {
                when (val state = uiState) {
                    ContributionUiState.Loading -> {
                        LoadingPlaceholder(
                            message = stringResource(Res.string.label_loading),
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    is ContributionUiState.Error -> {
                        ErrorMessage(
                            message = state.message,
                            onRetry = viewModel::loadContributions
                        )
                    }

                    is ContributionUiState.Success -> {
                        val listToShow = when (selectedTabIndex) {
                            0 -> state.data.jiaowuadapter
                            1 -> state.data.appDev
                            else -> emptyList()
                        }
                        ContributorListContent(
                            list = listToShow,
                            onContributorClick = { url ->
                                uriHandler.openUri(url)
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 分类选项卡栏
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContributionTabs(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit
) {
    val tabs = listOf(
        stringResource(Res.string.tab_adapter_development),
        stringResource(Res.string.tab_app_development)
    )

    PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
        tabs.forEachIndexed { index, title ->
            Tab(
                selected = selectedTabIndex == index,
                onClick = { onTabSelected(index) },
                text = {
                    Text(
                        text = title,
                        fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Medium,
                        style = if (selectedTabIndex == index) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.bodyMedium
                        }
                    )
                }
            )
        }
    }
}

/**
 * 贡献者列表内容
 */
@Composable
fun ContributorListContent(
    list: List<ContributionList.Contributor>,
    onContributorClick: (String) -> Unit
) {
    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    if (list.isEmpty()) {
        StatusPlaceholder(
            title = stringResource(Res.string.text_no_contributors),
            icon = vectorResource(Res.drawable.people_alt_24px)
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = YouKeSpacing.md, bottom = YouKeSpacing.xl + navBarsBottom),
        verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
    ) {
        items(list, key = { it.url }) { contributor ->
            ContributorCard(
                contributor = contributor,
                onContributorClick = onContributorClick
            )
        }
    }
}

/**
 * 单个贡献者卡片组件
 */
@OptIn(ExperimentalResourceApi::class)
@Composable
fun ContributorCard(
    contributor: ContributionList.Contributor,
    onContributorClick: (String) -> Unit
) {
    val a11yAvatar = stringResource(Res.string.a11y_contributor_avatar, contributor.name)
    val labelGithub = stringResource(Res.string.label_github)

    val avatarBytes by produceState<ByteArray?>(initialValue = null, contributor.avatar) {
        value = try {
            Res.readBytes("files/contributors_data/${contributor.avatar}")
        } catch (_: Exception) {
            null
        }
    }

    Card(
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(YouKeRadius.card))
            .clickable { onContributorClick(contributor.url) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .padding(horizontal = YouKeSpacing.cardPadding, vertical = YouKeSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = avatarBytes,
                contentDescription = a11yAvatar,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
            )
            Spacer(modifier = Modifier.width(YouKeSpacing.md))
            Text(
                text = contributor.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            StatusBadge(
                text = labelGithub,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 加载失败的错误提示页面
 */
@Composable
fun ErrorMessage(
    message: String,
    onRetry: () -> Unit
) {
    StatusPlaceholder(
        title = stringResource(Res.string.title_contribution_list),
        message = stringResource(Res.string.text_loading_failed, message),
        icon = vectorResource(Res.drawable.people_alt_24px),
        isError = true,
        primaryActionLabel = stringResource(Res.string.action_retry),
        onPrimaryAction = onRetry
    )
}