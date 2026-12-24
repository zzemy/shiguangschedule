package top.zzemy.youke.ui.ai

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import top.zzemy.youke.Destination
import top.zzemy.youke.data.api.exam.JwglxtClassroom
import top.zzemy.youke.data.nlp.AiScheduleCandidate
import top.zzemy.youke.data.nlp.CourseChangeAction
import top.zzemy.youke.data.nlp.CourseChangePreviewItem
import top.zzemy.youke.data.nlp.EmptyClassroomIntentParser
import top.zzemy.youke.ui.components.ErrorCard
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.components.YouKeSnackbarHost
import top.zzemy.youke.ui.settings.ai.AiSettingsContent
import top.zzemy.youke.ui.settings.ai.AiSettingsViewModel
import top.zzemy.youke.ui.theme.YouKeElevation
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import top.zzemy.youke.ui.theme.YouKeStroke
import top.zzemy.youke.ui.today.AiAvailabilityState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.action_cancel
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.auto_awesome_24px
import youke.shared.generated.resources.close_24px
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.image_24px
import youke.shared.generated.resources.search_24px
import youke.shared.generated.resources.send_24px
import youke.shared.generated.resources.title_ai_assistant
import youke.shared.generated.resources.tune_24px

private data class QuickPromptItem(
    val label: String,
    val prompt: String,
    val sendImmediately: Boolean
)

private val QUICK_PROMPTS = listOf(
    QuickPromptItem(
        label = "今天有什么课",
        prompt = "今天有什么课？",
        sendImmediately = true
    ),
    QuickPromptItem(
        label = "近期考试",
        prompt = "下周以及近期有什么考试安排？",
        sendImmediately = true
    ),
    QuickPromptItem(
        label = "查空教室",
        prompt = "明天 3-4 节仙林有空教室吗？",
        sendImmediately = true
    ),
    QuickPromptItem(
        label = "解析调课通知",
        prompt = "请帮我解析这段通知：\n",
        sendImmediately = false
    )
)

/** 从其它页面跳转到 AI 页时，请求直接打开页内「AI 设置」视图。 */
internal object AiAssistantPendingRequest {
    var openSettings by mutableStateOf(false)

    fun requestOpenSettings() {
        openSettings = true
    }

    fun consumeOpenSettings(): Boolean {
        if (!openSettings) return false
        openSettings = false
        return true
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: AiAssistantViewModel = koinViewModel(),
    settingsViewModel: AiSettingsViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val aiAvailability by viewModel.aiAvailability.collectAsState()
    val contextSummary by viewModel.contextSummary.collectAsState()
    val settingsState by settingsViewModel.uiState.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var pendingSendOverride by remember { mutableStateOf<String?>(null) }
    var hasPendingSendRequest by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    val openSettings: () -> Unit = {
        focusManager.clearFocus()
        settingsViewModel.resetDraftToSaved()
        showSettings = true
    }

    val closeSettings: () -> Unit = {
        focusManager.clearFocus()
        settingsViewModel.consumeFeedbackMessage()
        showSettings = false
    }

    val navEventState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = navEventState,
        isBackEnabled = showSettings,
        onBackCompleted = { closeSettings() }
    )

    LaunchedEffect(AiAssistantPendingRequest.openSettings) {
        if (AiAssistantPendingRequest.consumeOpenSettings()) {
            openSettings()
        }
    }

    val aiImagePicker = rememberAiImagePicker(
        onImagePicked = viewModel::onImageSelected,
        onError = viewModel::onImagePickError,
        onUnsupported = viewModel::onImagePickUnsupported
    )

    val layoutType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfoV2())
    val isCompact = layoutType == NavigationSuiteType.NavigationBar
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val closedBottomInset = WindowInsets.navigationBars.add(
        WindowInsets(bottom = if (isCompact) 84.dp else 0.dp)
    )
    val contentBottomInsets = WindowInsets.ime.union(closedBottomInset)

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        viewModel.consumeFeedbackMessage()
    }

    LaunchedEffect(settingsState.feedbackMessage) {
        val msg = settingsState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        settingsViewModel.consumeFeedbackMessage()
    }

    LaunchedEffect(uiState.messages.size, uiState.isSending, isImeVisible, showSettings) {
        if (!showSettings) {
            val totalItems = uiState.messages.size + 1 + (if (uiState.isSending) 1 else 0)
            if (totalItems > 1) {
                listState.animateScrollToItem(totalItems - 1)
            }
        }
    }

    val dispatchSend: (String?) -> Unit = { overrideText ->
        val textToSend = (overrideText ?: uiState.inputText).trim()
        val hasImageToSend = overrideText == null && uiState.pendingImage != null
        if (textToSend.isNotEmpty() || hasImageToSend) {
            if (!aiAvailability.privacyAcknowledged) {
                pendingSendOverride = overrideText
                hasPendingSendRequest = true
                showPrivacyDialog = true
            } else {
                viewModel.sendMessage(overrideText)
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            YouKeSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(contentBottomInsets)
            )
        },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    AnimatedContent(
                        targetState = showSettings,
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        },
                        label = "ai_topbar_title"
                    ) { inSettings ->
                        if (inSettings) {
                            Text(
                                text = "AI 设置",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.auto_awesome_24px),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(Res.string.title_ai_assistant),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (showSettings) closeSettings() else onBack() }) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.arrow_back_24px),
                            contentDescription = stringResource(Res.string.a11y_back)
                        )
                    }
                },
                actions = {
                    if (!showSettings) {
                        if (uiState.messages.isNotEmpty()) {
                            IconButton(onClick = viewModel::clearConversation) {
                                Icon(
                                    painter = painterResource(Res.drawable.delete_24px),
                                    contentDescription = "清空对话",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = openSettings) {
                            Icon(
                                painter = painterResource(Res.drawable.tune_24px),
                                contentDescription = "AI 设置",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors()
            )
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = showSettings,
            transitionSpec = {
                if (targetState) {
                    (slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it / 6 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(tween(240)) { -it / 6 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(180)))
                }
            },
            label = "ai_tab_content",
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .windowInsetsPadding(contentBottomInsets)
        ) { inSettings ->
            if (inSettings) {
                AiSettingsContent(
                    state = settingsState,
                    onEnabledChanged = settingsViewModel::onEnabledChanged,
                    onWifiOnlyChanged = settingsViewModel::onWifiOnlyChanged,
                    onPresetSelected = settingsViewModel::onPresetSelected,
                    onBaseUrlChanged = settingsViewModel::onBaseUrlChanged,
                    onModelChanged = settingsViewModel::onModelChanged,
                    onApiKeyInputChanged = settingsViewModel::onApiKeyInputChanged,
                    onClearApiKey = settingsViewModel::clearApiKey,
                    onTimeoutSecondsChanged = settingsViewModel::onTimeoutSecondsChanged,
                    onTestConnection = settingsViewModel::testConnection,
                    onSaveConfig = settingsViewModel::saveConfig,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(visible = !aiAvailability.isReady) {
                        AiUnavailableBanner(
                            aiAvailability = aiAvailability,
                            onConfigureAi = openSettings,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item(key = "welcome_card") {
                            AssistantWelcomeCard(summary = contextSummary)
                        }

                        items(
                            items = uiState.messages,
                            key = { it.id }
                        ) { message ->
                            when (message.sender) {
                                ChatSender.USER -> UserChatBubble(message = message)
                                ChatSender.ASSISTANT -> AssistantChatBubble(
                                    message = message,
                                    onConfigureAi = openSettings,
                                    onGoToExamCenter = { onNavigate(Destination.ExamCenter) },
                                    onRetry = { prompt -> dispatchSend(prompt) },
                                    onRetryClassroomQuery = { viewModel.retryClassroomQuery(message.id) },
                                    onToggleCourseChange = { changeId ->
                                        viewModel.toggleCourseChangeSelected(message.id, changeId)
                                    },
                                    onToggleEvent = { eventId ->
                                        viewModel.toggleEventSelected(message.id, eventId)
                                    },
                                    onToggleSelectAll = { viewModel.toggleSelectAll(message.id) },
                                    onApplySelected = { viewModel.applyMessageSelections(message.id) }
                                )
                            }
                        }

                        if (uiState.isSending) {
                            item(key = "typing_indicator") {
                                AssistantTypingBubble(modelName = aiAvailability.modelName)
                            }
                        }
                    }

            QuickPromptChipsRow(
                enabled = !uiState.isSending,
                onPromptClick = { item ->
                    if (item.sendImmediately) {
                        dispatchSend(item.prompt)
                    } else {
                        viewModel.fillPrompt(item.prompt)
                    }
                }
            )

            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedVisibility(visible = uiState.pendingImage != null) {
                            uiState.pendingImage?.let { picked ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(modifier = Modifier.size(64.dp)) {
                                        Image(
                                            bitmap = picked.previewBitmap,
                                            contentDescription = "待发送图片预览",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        Surface(
                                            onClick = viewModel::clearPendingImage,
                                            enabled = !uiState.isSending,
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                            tonalElevation = YouKeElevation.none,
                                            shadowElevation = YouKeElevation.none,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(20.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(Res.drawable.close_24px),
                                                    contentDescription = "移除图片",
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "已添加截图，发送后将随文本一起识别",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (aiImagePicker.isSupported) {
                                        aiImagePicker.pickImage()
                                    } else {
                                        viewModel.onImagePickUnsupported()
                                    }
                                },
                                enabled = !uiState.isSending,
                                modifier = Modifier
                                    .padding(bottom = 2.dp)
                                    .size(42.dp)
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.image_24px),
                                    contentDescription = "添加图片",
                                    tint = if (uiState.pendingImage != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            OutlinedTextField(
                                value = uiState.inputText,
                                onValueChange = viewModel::onInputTextChanged,
                                enabled = !uiState.isSending,
                                placeholder = {
                                    Text(
                                        text = "输入问题、粘贴通知，或添加截图…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = RoundedCornerShape(22.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                    focusedBorderColor = MaterialTheme.colorScheme.primary
                                ),
                                minLines = 1,
                                maxLines = 4,
                                modifier = Modifier.weight(1f)
                            )

                            val canSend = (uiState.inputText.isNotBlank() || uiState.pendingImage != null) && !uiState.isSending
                            FilledIconButton(
                                onClick = { dispatchSend(null) },
                                enabled = canSend,
                                shape = CircleShape,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    disabledContentColor = MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .padding(bottom = 4.dp)
                                    .size(44.dp)
                            ) {
                                if (uiState.isSending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(Res.drawable.send_24px),
                                        contentDescription = "发送",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = {
                showPrivacyDialog = false
                pendingSendOverride = null
                hasPendingSendRequest = false
            },
            shape = RoundedCornerShape(YouKeRadius.dialog),
            title = {
                Text(
                    text = "AI 助手数据说明",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "点击确认后，会把当前对话内容（含您主动添加的图片）、今天日期、教学周基准、南邮标准作息以及当前课表课程与未来30天已导入考试摘要发送给您配置的 AI 服务，绝不会上传学号、密码、Cookie 或 API Key。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toSend = pendingSendOverride
                        val shouldSend = hasPendingSendRequest
                        showPrivacyDialog = false
                        pendingSendOverride = null
                        hasPendingSendRequest = false
                        viewModel.acknowledgeAiPrivacy()
                        if (shouldSend) {
                            viewModel.sendMessage(toSend)
                        }
                    }
                ) {
                    Text("同意并继续")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPrivacyDialog = false
                        pendingSendOverride = null
                        hasPendingSendRequest = false
                    }
                ) {
                    Text(stringResource(Res.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun AiUnavailableBanner(
    aiAvailability: AiAvailabilityState,
    onConfigureAi: () -> Unit,
    modifier: Modifier = Modifier
) {
    val message = when {
        aiAvailability.decryptionError -> "本地 API Key 解密失败，请前往 AI 设置重新保存"
        !aiAvailability.isEnabled -> "AI 功能尚未开启，开启并配置后即可对话与解析通知"
        else -> "AI 接口或密钥尚未配置完整，配置后即可使用"
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onConfigureAi) {
                Text("去设置", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantWelcomeCard(summary: AssistantContextSummary) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        border = BorderStroke(
            YouKeStroke.hairline,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.auto_awesome_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "你好，我是邮课 AI 助手",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "南邮课表咨询 · 通知解析 · 空教室查询",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WelcomeCapabilityLine("粘贴调/停/补课、改教室、加删课通知或发送截图，确认预览后生效")
                WelcomeCapabilityLine("直接提问今日课程（含补课与日程）、近期考试或学业安排")
                WelcomeCapabilityLine("支持自然语言查询教务空教室，如“明天 3-4 节仙林有空教室吗”")
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (summary.tableName.isNotBlank()) {
                    ContextSummaryChip(text = summary.tableName)
                }
                summary.currentWeek?.let { week ->
                    ContextSummaryChip(text = "第${week}周")
                }
                ContextSummaryChip(
                    text = formatTodaySummaryText(summary),
                    highlighted = true
                )
                ContextSummaryChip(text = "近期 ${summary.upcomingExamCount} 场考试")
            }
        }
    }
}

@Composable
private fun WelcomeCapabilityLine(text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ContextSummaryChip(
    text: String,
    highlighted: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = if (highlighted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun QuickPromptChipsRow(
    enabled: Boolean,
    onPromptClick: (QuickPromptItem) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(
            items = QUICK_PROMPTS,
            key = { it.label }
        ) { item ->
            Surface(
                onClick = { onPromptClick(item) },
                enabled = enabled,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                    },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun UserChatBubble(message: AssistantChatMessage) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxBubbleWidth = maxWidth * 0.85f
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 4.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 18.dp
                ),
                modifier = Modifier.widthIn(max = maxBubbleWidth)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    message.imageBitmap?.let { bitmap ->
                        Image(
                            bitmap = bitmap,
                            contentDescription = "用户发送的图片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .widthIn(max = 220.dp)
                                .heightIn(max = 180.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    if (message.text.isNotBlank()) {
                        SelectionContainer {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp)
                            )
                        }
                    }
                }
            }
            if (message.timestamp.isNotBlank()) {
                Text(
                    text = message.timestamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun AssistantTypingBubble(modelName: String) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxBubbleWidth = maxWidth * 0.85f
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(
                topStart = 4.dp,
                topEnd = 18.dp,
                bottomStart = 18.dp,
                bottomEnd = 18.dp
            ),
            modifier = Modifier.widthIn(max = maxBubbleWidth)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp
                )
                Text(
                    text = "正在思考${modelName.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AssistantChatBubble(
    message: AssistantChatMessage,
    onConfigureAi: () -> Unit,
    onGoToExamCenter: () -> Unit,
    onRetry: (String) -> Unit,
    onRetryClassroomQuery: () -> Unit,
    onToggleCourseChange: (String) -> Unit,
    onToggleEvent: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onApplySelected: () -> Unit
) {
    val hasProposals = message.courseChanges.isNotEmpty() || message.events.isNotEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxBubbleWidth = maxWidth * 0.85f
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (message.isError) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.widthIn(max = maxBubbleWidth)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SelectionContainer(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (message.showConfigureAiAction) {
                            TextButton(
                                onClick = onConfigureAi,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "去设置",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else if (message.retryPrompt != null) {
                            TextButton(
                                onClick = { onRetry(message.retryPrompt) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "重试",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(
                        topStart = 4.dp,
                        topEnd = 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 18.dp
                    ),
                    modifier = Modifier.widthIn(max = maxBubbleWidth)
                ) {
                    SelectionContainer {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            if (message.timestamp.isNotBlank()) {
                Text(
                    text = message.timestamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            message.classroomQuery?.let { classroomResult ->
                AssistantClassroomQueryCard(
                    result = classroomResult,
                    onRetry = onRetryClassroomQuery,
                    onGoToExamCenter = onGoToExamCenter
                )
            }

            if (hasProposals) {
                AssistantProposalPreviewCard(
                    message = message,
                    onToggleCourseChange = onToggleCourseChange,
                    onToggleEvent = onToggleEvent,
                    onToggleSelectAll = onToggleSelectAll,
                    onApplySelected = onApplySelected
                )
            }
        }
    }
}

@Composable
private fun AssistantProposalPreviewCard(
    message: AssistantChatMessage,
    onToggleCourseChange: (String) -> Unit,
    onToggleEvent: (String) -> Unit,
    onToggleSelectAll: () -> Unit,
    onApplySelected: () -> Unit
) {
    val totalPendingApplicable = message.courseChanges.count {
        it.canApply && it.id !in message.appliedCourseChangeIds
    } + message.events.count {
        it.id !in message.appliedEventIds
    }
    val selectedPending = message.selectedPendingCount

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "待确认变更与日程预览",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val subtitle = when {
                        message.appliedCount > 0 && totalPendingApplicable == 0 ->
                            "已应用 ${message.appliedCount} 项"
                        totalPendingApplicable > 0 ->
                            "已勾选 $selectedPending / $totalPendingApplicable 项，确认后生效"
                        else ->
                            "当前无可应用条目"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.appliedCount > 0 && totalPendingApplicable == 0) {
                            Color(0xFF2E9E6B)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                if (totalPendingApplicable > 1 && !message.isApplying) {
                    TextButton(onClick = onToggleSelectAll) {
                        Text(if (message.allPendingApplicableSelected) "取消全选" else "全选")
                    }
                }
            }

            message.courseChanges.forEach { item ->
                val isApplied = item.id in message.appliedCourseChangeIds
                val isSelected = !isApplied && item.canApply && item.id in message.selectedCourseChangeIds
                AssistantCourseChangeItemCard(
                    item = item,
                    selected = isSelected,
                    applied = isApplied,
                    enabled = item.canApply && !isApplied && !message.isApplying,
                    onToggle = { onToggleCourseChange(item.id) }
                )
            }

            message.events.forEach { candidate ->
                val isApplied = candidate.id in message.appliedEventIds
                val isSelected = !isApplied && candidate.id in message.selectedEventIds
                AssistantEventItemCard(
                    candidate = candidate,
                    selected = isSelected,
                    applied = isApplied,
                    enabled = !isApplied && !message.isApplying,
                    onToggle = { onToggleEvent(candidate.id) }
                )
            }

            message.applyStatusMessage?.let { status ->
                Surface(
                    color = if (message.isApplyError) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                    } else {
                        Color(0xFF2E9E6B).copy(alpha = 0.14f)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (message.isApplyError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            Color(0xFF2E9E6B)
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            if (totalPendingApplicable > 0) {
                Button(
                    onClick = onApplySelected,
                    enabled = selectedPending > 0 && !message.isApplying,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    if (message.isApplying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("应用中…")
                    } else {
                        Text(
                            text = "应用所选 ($selectedPending)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else if (message.appliedCount > 0) {
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Text("✓ 已应用 ${message.appliedCount} 项")
                }
            }
        }
    }
}

@Composable
private fun AssistantCourseChangeItemCard(
    item: CourseChangePreviewItem,
    selected: Boolean,
    applied: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val (actionLabel, accentColor) = when (item.change.action) {
        CourseChangeAction.RESCHEDULE -> "调课" to Color(0xFF3B78E7)
        CourseChangeAction.CANCEL -> "停课" to Color(0xFFE0523F)
        CourseChangeAction.ADD -> "补课" to Color(0xFF2E9E6B)
        CourseChangeAction.CHANGE_LOCATION -> "改教室" to Color(0xFFE68A00)
        CourseChangeAction.ADD_COURSE -> "新增课程" to Color(0xFF00897B)
        CourseChangeAction.DELETE_COURSE -> "删除课程" to Color(0xFFD32F2F)
        CourseChangeAction.EXAM_CHANGE -> if (item.change.examCancel) {
            "取消考试" to Color(0xFFD32F2F)
        } else {
            "改考试" to Color(0xFF7B5EA7)
        }
    }

    val containerColor = when {
        applied -> Color(0xFF2E9E6B).copy(alpha = 0.08f)
        !item.canApply -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surface
    }

    OutlinedCard(
        onClick = onToggle,
        enabled = enabled,
        shape = RoundedCornerShape(YouKeRadius.control),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        colors = CardDefaults.outlinedCardColors(
            containerColor = containerColor,
            disabledContainerColor = containerColor
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = applied || selected,
                enabled = enabled,
                onCheckedChange = { if (enabled) onToggle() }
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BadgeChip(text = actionLabel, accent = accentColor)
                    if (applied) {
                        BadgeChip(text = "已应用", accent = Color(0xFF2E9E6B))
                    } else if (!item.canApply) {
                        BadgeChip(
                            text = if (item.change.action == CourseChangeAction.ADD_COURSE) "未解析" else "未匹配",
                            accent = MaterialTheme.colorScheme.error
                        )
                    } else if (!item.warningMessage.isNullOrBlank()) {
                        BadgeChip(text = "冲突提醒", accent = Color(0xFFE68A00))
                    }
                }
                Text(
                    text = item.change.courseName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val arrangementText = when {
                    item.originalSummary != null && item.targetSummary != null ->
                        "${item.originalSummary} → ${item.targetSummary}"
                    item.targetSummary != null ->
                        if (item.change.action == CourseChangeAction.ADD_COURSE) {
                            "新增课程：${item.targetSummary}"
                        } else {
                            "新安排：${item.targetSummary}"
                        }
                    item.originalSummary != null -> "原安排：${item.originalSummary}"
                    else -> null
                }
                arrangementText?.let { summary ->
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (item.canApply) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                item.warningMessage?.takeIf { it.isNotBlank() && item.canApply }?.let { warning ->
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE68A00)
                    )
                }
                item.change.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                    Text(
                        text = "说明：$reason",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!item.canApply) {
                    Text(
                        text = item.mismatchReason ?: "未匹配到本地课程，无法勾选应用",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantEventItemCard(
    candidate: AiScheduleCandidate,
    selected: Boolean,
    applied: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val (typeLabel, accentColor) = when (candidate.type) {
        "EXAM" -> "考试" to Color(0xFFE0523F)
        "MAKEUP" -> "补课" to Color(0xFF2E9E6B)
        else -> "日程" to Color(0xFF3B78E7)
    }
    val timeLabel = when {
        candidate.isAllDay || candidate.startTime.isNullOrBlank() -> "全天"
        candidate.endTime.isNullOrBlank() -> candidate.startTime
        else -> "${candidate.startTime} - ${candidate.endTime}"
    }
    val containerColor = when {
        applied -> Color(0xFF2E9E6B).copy(alpha = 0.08f)
        selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surface
    }

    OutlinedCard(
        onClick = onToggle,
        enabled = enabled,
        shape = RoundedCornerShape(YouKeRadius.control),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        colors = CardDefaults.outlinedCardColors(
            containerColor = containerColor,
            disabledContainerColor = containerColor
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = applied || selected,
                enabled = enabled,
                onCheckedChange = { if (enabled) onToggle() }
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BadgeChip(text = typeLabel, accent = accentColor)
                    candidate.weekLabel?.takeIf { it.isNotBlank() }?.let { weekBadge ->
                        BadgeChip(text = weekBadge, accent = MaterialTheme.colorScheme.secondary)
                    }
                    if (applied) {
                        BadgeChip(text = "已应用", accent = Color(0xFF2E9E6B))
                    }
                }
                Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${candidate.date} · $timeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
                candidate.location?.takeIf { it.isNotBlank() }?.let { location ->
                    Text(
                        text = "地点：$location",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                candidate.teacher?.takeIf { it.isNotBlank() }?.let { teacher ->
                    Text(
                        text = "教师：$teacher",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                candidate.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                    Text(
                        text = "备注：$detail",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
private fun BadgeChip(
    text: String,
    accent: Color
) {
    Surface(
        color = accent.copy(alpha = 0.09f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = accent,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun AssistantClassroomQueryCard(
    result: AssistantClassroomQueryResult,
    onRetry: () -> Unit,
    onGoToExamCenter: () -> Unit
) {
    val query = result.resolvedQuery
    val dateWeekText = buildString {
        append(query.date)
        append("（")
        query.week?.let { append("第${it}周 ") }
        append(EmptyClassroomIntentParser.weekdayLabel(query.weekday))
        append("）· ")
        append(query.periodSummary)
    }
    val filterSummary = buildList {
        add("${query.campusLabel}校区")
        query.classroomQuery.building?.let { add("楼栋:$it") }
        query.classroomQuery.keyword?.let { add("关键词:$it") }
        query.classroomQuery.minSeats?.let { add("≥${it}座") }
        if (query.onlyBorrowable) add("仅可借用")
    }.joinToString(" · ")

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(YouKeRadius.card),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(YouKeSpacing.cardCompactPadding),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadge(
                    text = "空教室查询",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                StatusBadge(
                    text = "${query.campusLabel}校区",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Text(
                text = dateWeekText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "条件：$filterSummary",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (query.assumptions.isNotEmpty()) {
                Text(
                    text = "说明：${query.assumptions.joinToString("；")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            when (val status = result.status) {
                is AssistantClassroomQueryStatus.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "正在查询教务场地库，可继续发送其他问题…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is AssistantClassroomQueryStatus.Error -> {
                    ErrorCard(
                        message = status.message,
                        retryLabel = "重试",
                        onRetry = onRetry,
                        secondaryActions = if (status.needsJwglxtLogin) {
                            {
                                TextButton(
                                    onClick = onGoToExamCenter,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(
                                        text = "去教务页登录",
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else null
                    )
                }

                is AssistantClassroomQueryStatus.Success -> {
                    if (status.totalCount == 0) {
                        StatusPlaceholder(
                            icon = vectorResource(Res.drawable.search_24px),
                            title = "未查询到符合条件的场地",
                            message = "可尝试更换校区、调整节次或放宽楼栋与座位数条件"
                        )
                    } else {
                        var expanded by remember(result) { mutableStateOf(false) }
                        val defaultLimit = 6
                        val visibleRooms = if (expanded || status.classrooms.size <= defaultLimit) {
                            status.classrooms
                        } else {
                            status.classrooms.take(defaultLimit)
                        }

                        Text(
                            text = "共找到 ${status.totalCount} 个场地，其中 ${status.borrowableCount} 个可借用",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                        ) {
                            visibleRooms.forEach { room ->
                                AssistantClassroomItemRow(classroom = room)
                            }
                        }

                        if (status.classrooms.size > defaultLimit) {
                            TextButton(
                                onClick = { expanded = !expanded },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .defaultMinSize(minHeight = 44.dp)
                            ) {
                                Text(
                                    if (expanded) "收起列表" else "展开其余 ${status.classrooms.size - defaultLimit} 个场地"
                                )
                            }
                        }

                        Text(
                            text = "数据来自教务场地库（只读），具体时段是否空闲请以借用申请为准。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantClassroomItemRow(classroom: JwglxtClassroom) {
    val meta = listOfNotNull(
        classroom.campus.takeIf { it.isNotBlank() },
        classroom.building.takeIf { it.isNotBlank() },
        classroom.category.takeIf { it.isNotBlank() }
    ).joinToString(" · ").ifBlank { "—" }
    val seatsText = classroom.seats?.let { "${it} 座" } ?: "座位数未知"

    OutlinedCard(
        shape = RoundedCornerShape(YouKeRadius.control),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = classroom.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = seatsText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium
                )
                StatusBadge(
                    text = if (classroom.borrowable) "可借用" else "不可借用",
                    containerColor = if (classroom.borrowable) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (classroom.borrowable) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
