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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import top.zzemy.youke.Destination
import top.zzemy.youke.data.api.exam.JwglxtClassroom
import top.zzemy.youke.data.nlp.AiScheduleCandidate
import top.zzemy.youke.data.nlp.CourseChangePreviewItem
import top.zzemy.youke.data.nlp.EmptyClassroomIntentParser
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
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
import youke.shared.generated.resources.arrow_downward_24px
import youke.shared.generated.resources.arrow_forward_24px
import youke.shared.generated.resources.auto_awesome_24px
import youke.shared.generated.resources.check_24px
import youke.shared.generated.resources.close_24px
import youke.shared.generated.resources.content_copy_24px
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.image_24px
import youke.shared.generated.resources.info_24px
import youke.shared.generated.resources.search_24px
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
    val inputFocusRequester = remember { FocusRequester() }
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val uiScope = rememberCoroutineScope()

    var showSettings by rememberSaveable { mutableStateOf(false) }
    var pendingSendOverride by rememberSaveable { mutableStateOf<String?>(null) }
    var hasPendingSendRequest by rememberSaveable { mutableStateOf(false) }
    var pendingActionType by rememberSaveable { mutableStateOf("SEND") }
    var pendingActionMessageId by rememberSaveable { mutableStateOf<String?>(null) }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }
    var showClearConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var editingEventMessageId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingEventCandidateId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingChangeMessageId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingChangeItemId by rememberSaveable { mutableStateOf<String?>(null) }
    var hasInputFocus by remember { mutableStateOf(false) }
    var restoreFocusAfterSend by remember { mutableStateOf(false) }
    var previousMessageCount by remember { mutableIntStateOf(uiState.messages.size) }
    var previousIsSending by remember { mutableStateOf(uiState.isSending) }
    val todayDate = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }

    val editingEventTarget = remember(uiState.messages, editingEventMessageId, editingEventCandidateId) {
        val msgId = editingEventMessageId ?: return@remember null
        val candId = editingEventCandidateId ?: return@remember null
        val msg = uiState.messages.firstOrNull { it.id == msgId } ?: return@remember null
        val cand = msg.events.firstOrNull { it.id == candId } ?: return@remember null
        msgId to cand
    }
    val editingCourseChangeTarget = remember(uiState.messages, editingChangeMessageId, editingChangeItemId) {
        val msgId = editingChangeMessageId ?: return@remember null
        val itemId = editingChangeItemId ?: return@remember null
        val msg = uiState.messages.firstOrNull { it.id == msgId } ?: return@remember null
        val item = msg.courseChanges.firstOrNull { it.id == itemId } ?: return@remember null
        msgId to item
    }

    val openSettings: () -> Unit = {
        focusManager.clearFocus()
        settingsViewModel.resetDraftToSaved()
        showSettings = true
    }

    val closeSettings: () -> Unit = {
        focusManager.clearFocus()
        settingsViewModel.cancelTest()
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

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.cancelSending()
            settingsViewModel.cancelTest()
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
        WindowInsets(bottom = if (isCompact) YouKeSpacing.floatingNavBarClearance else 0.dp)
    )
    val contentBottomInsets = WindowInsets.ime.union(closedBottomInset)
    val horizontalInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)

    val isNearBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val total = layoutInfo.totalItemsCount
            if (total <= 1) return@derivedStateOf true
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf true
            lastVisible.index >= total - 2
        }
    }

    val copyMessageText: (String) -> Unit = { text ->
        if (text.isNotBlank()) {
            @Suppress("DEPRECATION")
            clipboardManager.setText(AnnotatedString(text))
            uiScope.launch {
                snackbarHostState.showSnackbar("已复制文本", duration = SnackbarDuration.Short)
            }
        }
    }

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
        val msgCount = uiState.messages.size
        val startedSending = uiState.isSending && !previousIsSending
        val finishedSending = previousIsSending && !uiState.isSending
        val userSentNew = msgCount > previousMessageCount &&
            uiState.messages.lastOrNull()?.sender == ChatSender.USER
        val assistantAddedNew = msgCount > previousMessageCount &&
            uiState.messages.lastOrNull()?.sender == ChatSender.ASSISTANT

        if (!showSettings) {
            val totalItems = msgCount + 1 + (if (uiState.isSending) 1 else 0)
            if (totalItems > 1) {
                if (startedSending || userSentNew || ((assistantAddedNew || isImeVisible) && isNearBottom)) {
                    listState.animateScrollToItem(totalItems - 1)
                }
            }
            if (finishedSending &&
                restoreFocusAfterSend &&
                !showPrivacyDialog &&
                !showClearConfirmDialog &&
                editingEventTarget == null &&
                editingCourseChangeTarget == null
            ) {
                restoreFocusAfterSend = false
                runCatching { inputFocusRequester.requestFocus() }
            }
        }

        previousMessageCount = msgCount
        previousIsSending = uiState.isSending
    }

    val dispatchSend: (String?) -> Unit = { overrideText ->
        if (!uiState.isSending) {
            val textToSend = (overrideText ?: uiState.inputText).trim()
            val hasImageToSend = overrideText == null && uiState.pendingImage != null
            if (textToSend.isNotEmpty() || hasImageToSend) {
                if (overrideText == null && hasInputFocus) {
                    restoreFocusAfterSend = true
                }
                if (!aiAvailability.privacyAcknowledged) {
                    pendingActionType = "SEND"
                    pendingActionMessageId = null
                    pendingSendOverride = overrideText
                    hasPendingSendRequest = true
                    showPrivacyDialog = true
                } else {
                    viewModel.sendMessage(overrideText)
                }
            }
        }
    }

    val dispatchRetryMessage: (String) -> Unit = { messageId ->
        if (!uiState.isSending) {
            if (!aiAvailability.privacyAcknowledged) {
                pendingActionType = "RETRY"
                pendingActionMessageId = messageId
                pendingSendOverride = null
                hasPendingSendRequest = true
                showPrivacyDialog = true
            } else {
                viewModel.retryMessage(messageId)
            }
        }
    }

    val dispatchReRecognizeMessage: (String) -> Unit = { messageId ->
        if (!uiState.isSending) {
            if (!aiAvailability.privacyAcknowledged) {
                pendingActionType = "RERECOGNIZE"
                pendingActionMessageId = messageId
                pendingSendOverride = null
                hasPendingSendRequest = true
                showPrivacyDialog = true
            } else {
                viewModel.reRecognizeMessage(messageId)
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            YouKeSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(contentBottomInsets.union(horizontalInsets))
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
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.auto_awesome_24px),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = stringResource(Res.string.title_ai_assistant),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    if (showSettings) {
                        IconButton(onClick = closeSettings) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.arrow_back_24px),
                                contentDescription = stringResource(Res.string.a11y_back)
                            )
                        }
                    }
                },
                actions = {
                    if (!showSettings) {
                        if (uiState.messages.isNotEmpty()) {
                            IconButton(onClick = { showClearConfirmDialog = true }) {
                                Icon(
                                    painter = painterResource(Res.drawable.delete_24px),
                                    contentDescription = "清空对话",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(onClick = openSettings) {
                            Icon(
                                painter = painterResource(Res.drawable.tune_24px),
                                contentDescription = "AI 设置",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                )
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
                .windowInsetsPadding(contentBottomInsets.union(horizontalInsets))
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

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            item(key = "welcome_card") {
                                AssistantWelcomeCard(
                                    summary = contextSummary,
                                    modifier = Modifier.padding(
                                        bottom = if (uiState.messages.isNotEmpty()) 4.dp else 0.dp
                                    )
                                )
                            }

                            itemsIndexed(
                                items = uiState.messages,
                                key = { _, msg -> msg.id }
                            ) { index, message ->
                                val isFirstInGroup = index == 0 || uiState.messages[index - 1].sender != message.sender
                                val isLastInGroup = index == uiState.messages.lastIndex || uiState.messages[index + 1].sender != message.sender
                                val topGap = if (isFirstInGroup) 16.dp else 6.dp
                                Box(modifier = Modifier.padding(top = topGap)) {
                                    when (message.sender) {
                                        ChatSender.USER -> UserChatBubble(
                                            message = message,
                                            showTimestampByDefault = isLastInGroup,
                                            onCopyText = copyMessageText
                                        )
                                        ChatSender.ASSISTANT -> AssistantChatBubble(
                                            message = message,
                                            isSending = uiState.isSending,
                                            showTimestampByDefault = isLastInGroup,
                                            onConfigureAi = openSettings,
                                            onGoToExamCenter = { onNavigate(Destination.ExamCenter) },
                                            onRetry = { dispatchRetryMessage(message.id) },
                                            onReRecognize = { dispatchReRecognizeMessage(message.id) },
                                            onCheckNetwork = {
                                                uiScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        "请检查 Wi-Fi 或移动网络连接，若开启仅 Wi-Fi 使用可前往 AI 设置关闭",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                }
                                            },
                                            onCopyText = copyMessageText,
                                            onRetryClassroomQuery = { viewModel.retryClassroomQuery(message.id) },
                                            onToggleCourseChange = { changeId ->
                                                viewModel.toggleCourseChangeSelected(message.id, changeId)
                                            },
                                            onEditCourseChange = { item ->
                                                editingChangeMessageId = message.id
                                                editingChangeItemId = item.id
                                            },
                                            onToggleEvent = { eventId ->
                                                viewModel.toggleEventSelected(message.id, eventId)
                                            },
                                            onEditEvent = { candidate ->
                                                editingEventMessageId = message.id
                                                editingEventCandidateId = candidate.id
                                            },
                                            onToggleSelectAll = { viewModel.toggleSelectAll(message.id) },
                                            onApplySelected = { viewModel.applyMessageSelections(message.id) }
                                        )
                                    }
                                }
                            }

                            if (uiState.isSending) {
                                val typingTopGap = if (uiState.messages.lastOrNull()?.sender == ChatSender.ASSISTANT) {
                                    6.dp
                                } else {
                                    16.dp
                                }
                                item(key = "typing_indicator") {
                                    Box(modifier = Modifier.padding(top = typingTopGap)) {
                                        AssistantTypingBubble(
                                            modelName = aiAvailability.modelName,
                                            onCancelSending = viewModel::cancelSending
                                        )
                                    }
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = !isNearBottom && uiState.messages.isNotEmpty(),
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(140)),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 10.dp)
                        ) {
                            Surface(
                                onClick = {
                                    val totalItems = uiState.messages.size + 1 + (if (uiState.isSending) 1 else 0)
                                    if (totalItems > 0) {
                                        uiScope.launch { listState.animateScrollToItem(totalItems - 1) }
                                    }
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    YouKeStroke.hairline,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                ),
                                shadowElevation = 2.dp,
                                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                                    Icon(
                                        painter = painterResource(Res.drawable.arrow_downward_24px),
                                        contentDescription = "回到底部",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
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
                                runCatching { inputFocusRequester.requestFocus() }
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    ChatInputBar(
                        inputText = uiState.inputText,
                        pendingImage = uiState.pendingImage,
                        isSending = uiState.isSending,
                        focusRequester = inputFocusRequester,
                        onFocusChanged = { hasInputFocus = it },
                        onInputTextChanged = viewModel::onInputTextChanged,
                        onPickImage = {
                            if (aiImagePicker.isSupported) {
                                aiImagePicker.pickImage()
                            } else {
                                viewModel.onImagePickUnsupported()
                            }
                        },
                        onClearPendingImage = viewModel::clearPendingImage,
                        onSendOrCancel = {
                            if (uiState.isSending) {
                                viewModel.cancelSending()
                            } else {
                                dispatchSend(null)
                            }
                        }
                    )
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            shape = RoundedCornerShape(YouKeRadius.dialog),
            title = {
                Text(
                    text = "清空对话",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "确定清空当前对话记录吗？未应用的预览内容也会一并清除。",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        editingEventMessageId = null
                        editingEventCandidateId = null
                        editingChangeMessageId = null
                        editingChangeItemId = null
                        viewModel.clearConversation()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = "清空",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirmDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(Res.string.action_cancel))
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = {
                showPrivacyDialog = false
                pendingSendOverride = null
                pendingActionMessageId = null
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
                        val actionType = pendingActionType
                        val actionMsgId = pendingActionMessageId
                        val shouldSend = hasPendingSendRequest
                        showPrivacyDialog = false
                        pendingSendOverride = null
                        pendingActionMessageId = null
                        hasPendingSendRequest = false
                        viewModel.acknowledgeAiPrivacy()
                        if (shouldSend) {
                            when (actionType) {
                                "RETRY" -> actionMsgId?.let(viewModel::retryMessage)
                                "RERECOGNIZE" -> actionMsgId?.let(viewModel::reRecognizeMessage)
                                else -> viewModel.sendMessage(toSend)
                            }
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("同意并继续")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPrivacyDialog = false
                        pendingSendOverride = null
                        pendingActionMessageId = null
                        hasPendingSendRequest = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(Res.string.action_cancel))
                }
            }
        )
    }

    editingEventTarget?.let { (messageId, candidate) ->
        AiCandidateEditDialog(
            candidate = candidate,
            defaultDate = todayDate,
            onDismiss = {
                editingEventMessageId = null
                editingEventCandidateId = null
            },
            onSave = { draft ->
                viewModel.updateEventCandidate(messageId, candidate.id, draft)
                editingEventMessageId = null
                editingEventCandidateId = null
            }
        )
    }

    editingCourseChangeTarget?.let { (messageId, item) ->
        CourseChangeEditDialog(
            item = item,
            defaultDate = todayDate,
            onDismiss = {
                editingChangeMessageId = null
                editingChangeItemId = null
            },
            onSave = { editedChange ->
                viewModel.updateCourseChange(messageId, item.id, editedChange)
                editingChangeMessageId = null
                editingChangeItemId = null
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
        aiAvailability.decryptionError -> "API Key 解密失败，请重新保存"
        !aiAvailability.isEnabled -> "AI 尚未开启，配置后即可对话与解析通知"
        else -> "AI 接口或密钥未配置完整"
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            YouKeStroke.hairline,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.info_24px),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onConfigureAi,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = "去设置",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantWelcomeCard(
    summary: AssistantContextSummary,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        border = BorderStroke(
            YouKeStroke.hairline,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        modifier = modifier.fillMaxWidth()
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QUICK_PROMPTS.forEach { item ->
            Surface(
                onClick = { onPromptClick(item) },
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    YouKeStroke.hairline,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)
                )
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Normal,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
                    },
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatInputBar(
    inputText: String,
    pendingImage: AiPickedImage?,
    isSending: Boolean,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    onInputTextChanged: (String) -> Unit,
    onPickImage: () -> Unit,
    onClearPendingImage: () -> Unit,
    onSendOrCancel: () -> Unit
) {
    val canSend = inputText.isNotBlank() || pendingImage != null
    val nearCharLimit = inputText.length >= AiAssistantViewModel.MAX_INPUT_CHARS - 400

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(visible = pendingImage != null) {
            pendingImage?.let { picked ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.size(68.dp)) {
                        Image(
                            bitmap = picked.previewBitmap,
                            contentDescription = "待发送图片预览",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(48.dp)
                                .clip(CircleShape)
                                .semantics {
                                    contentDescription = "移除图片"
                                }
                                .clickable(
                                    enabled = !isSending,
                                    role = Role.Button,
                                    onClick = onClearPendingImage
                                ),
                            contentAlignment = Alignment.TopEnd
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                border = BorderStroke(
                                    YouKeStroke.hairline,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                ),
                                tonalElevation = YouKeElevation.none,
                                shadowElevation = YouKeElevation.none,
                                modifier = Modifier
                                    .padding(2.dp)
                                    .size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(Res.drawable.close_24px),
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "已附加图片，将随消息发送",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (nearCharLimit) {
            Text(
                text = "${inputText.length}/${AiAssistantViewModel.MAX_INPUT_CHARS}",
                style = MaterialTheme.typography.labelSmall,
                color = if (inputText.length >= AiAssistantViewModel.MAX_INPUT_CHARS) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(end = 6.dp)
            )
        }

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                width = YouKeStroke.hairline,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                IconButton(
                    onClick = onPickImage,
                    enabled = !isSending,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.image_24px),
                        contentDescription = "添加图片",
                        tint = if (pendingImage != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .align(Alignment.CenterVertically)
                        .heightIn(max = 132.dp)
                        .padding(horizontal = 4.dp, vertical = 11.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = inputText,
                        onValueChange = { if (!isSending) onInputTextChanged(it) },
                        readOnly = isSending,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = if (isSending) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            lineHeight = 20.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        minLines = 1,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { onFocusChanged(it.isFocused) }
                            .onPreviewKeyEvent { event ->
                                val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                                if (isEnter && event.type == KeyEventType.KeyDown) {
                                    if (isSending) {
                                        true
                                    } else if ((event.isCtrlPressed || event.isMetaPressed) && canSend) {
                                        onSendOrCancel()
                                        true
                                    } else {
                                        false
                                    }
                                } else {
                                    false
                                }
                            },
                        decorationBox = { innerTextField ->
                            if (inputText.isEmpty()) {
                                Text(
                                    text = "发消息或粘贴通知…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            innerTextField()
                        }
                    )
                }

                val actionDescription = if (isSending) "停止生成" else "发送消息"
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = actionDescription }
                        .clickable(
                            enabled = isSending || canSend,
                            role = Role.Button,
                            onClickLabel = actionDescription,
                            onClick = onSendOrCancel
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val circleColor = when {
                        isSending -> MaterialTheme.colorScheme.secondaryContainer
                        canSend -> MaterialTheme.colorScheme.primary
                        else -> Color.Transparent
                    }
                    val iconTint = when {
                        isSending -> MaterialTheme.colorScheme.onSecondaryContainer
                        canSend -> MaterialTheme.colorScheme.onPrimary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(circleColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(36.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(iconTint)
                            )
                        } else {
                            Icon(
                                painter = painterResource(Res.drawable.arrow_forward_24px),
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier
                                    .size(17.dp)
                                    .graphicsLayer { rotationZ = -90f }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserChatBubble(
    message: AssistantChatMessage,
    showTimestampByDefault: Boolean,
    onCopyText: (String) -> Unit
) {
    var timestampExpanded by remember(message.id) { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxBubbleWidth = minOf(maxWidth * 0.85f, 540.dp)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 6.dp
                ),
                modifier = Modifier
                    .widthIn(max = maxBubbleWidth)
                    .clickable(
                        enabled = !showTimestampByDefault && message.timestamp.isNotBlank(),
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { timestampExpanded = !timestampExpanded }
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
            if ((showTimestampByDefault || timestampExpanded) && (message.timestamp.isNotBlank() || message.text.isNotBlank())) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (message.timestamp.isNotBlank()) {
                        Text(
                            text = message.timestamp,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.padding(end = 2.dp)
                        )
                    }
                    if (message.text.isNotBlank()) {
                        IconButton(
                            onClick = { onCopyText(message.text) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.content_copy_24px),
                                contentDescription = "复制消息",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantTypingBubble(
    modelName: String,
    onCancelSending: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp
        )
        Text(
            text = "正在思考${modelName.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        TextButton(
            onClick = onCancelSending,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
        ) {
            Text(
                text = "停止",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantChatBubble(
    message: AssistantChatMessage,
    isSending: Boolean,
    showTimestampByDefault: Boolean,
    onConfigureAi: () -> Unit,
    onGoToExamCenter: () -> Unit,
    onRetry: () -> Unit,
    onReRecognize: () -> Unit,
    onCheckNetwork: () -> Unit,
    onCopyText: (String) -> Unit,
    onRetryClassroomQuery: () -> Unit,
    onToggleCourseChange: (String) -> Unit,
    onEditCourseChange: (CourseChangePreviewItem) -> Unit,
    onToggleEvent: (String) -> Unit,
    onEditEvent: (AiScheduleCandidate) -> Unit,
    onToggleSelectAll: () -> Unit,
    onApplySelected: () -> Unit
) {
    val hasProposals = message.courseChanges.isNotEmpty() || message.events.isNotEmpty()
    var timestampExpanded by remember(message.id) { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxContentWidth = minOf(maxWidth * 0.92f, 680.dp)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (message.isError) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f),
                    border = BorderStroke(
                        YouKeStroke.hairline,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.widthIn(max = maxContentWidth)
                ) {
                    Column(
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (message.showConfigureAiAction) {
                                TextButton(
                                    onClick = onConfigureAi,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(
                                        text = "去 AI 设置",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (message.showRetryAction && (message.retryPrompt != null || message.retryImage != null)) {
                                TextButton(
                                    onClick = onRetry,
                                    enabled = !isSending,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(
                                        text = "重试",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (message.showCheckNetworkAction) {
                                TextButton(
                                    onClick = onCheckNetwork,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(
                                        text = "检查网络",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (message.text.isNotBlank()) {
                SelectionContainer(
                    modifier = Modifier
                        .widthIn(max = maxContentWidth)
                        .clickable(
                            enabled = !showTimestampByDefault && message.timestamp.isNotBlank(),
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { timestampExpanded = !timestampExpanded }
                ) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            message.classroomQuery?.let { classroomResult ->
                AssistantClassroomQueryCard(
                    messageId = message.id,
                    result = classroomResult,
                    onRetry = onRetryClassroomQuery,
                    onGoToExamCenter = onGoToExamCenter
                )
            }

            if (hasProposals) {
                AssistantProposalPreviewCard(
                    message = message,
                    isSending = isSending,
                    onToggleCourseChange = onToggleCourseChange,
                    onEditCourseChange = onEditCourseChange,
                    onToggleEvent = onToggleEvent,
                    onEditEvent = onEditEvent,
                    onToggleSelectAll = onToggleSelectAll,
                    onApplySelected = onApplySelected,
                    onReRecognize = onReRecognize
                )
            }

            if ((showTimestampByDefault || timestampExpanded) && (message.timestamp.isNotBlank() || (!message.isError && message.text.isNotBlank()))) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (message.timestamp.isNotBlank()) {
                        Text(
                            text = message.timestamp,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    }
                    if (!message.isError && message.text.isNotBlank()) {
                        IconButton(
                            onClick = { onCopyText(message.text) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.content_copy_24px),
                                contentDescription = "复制回复",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private sealed interface PreviewEntry {
    data class Change(val item: CourseChangePreviewItem) : PreviewEntry
    data class Event(val candidate: AiScheduleCandidate) : PreviewEntry
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantProposalPreviewCard(
    message: AssistantChatMessage,
    isSending: Boolean,
    onToggleCourseChange: (String) -> Unit,
    onEditCourseChange: (CourseChangePreviewItem) -> Unit,
    onToggleEvent: (String) -> Unit,
    onEditEvent: (AiScheduleCandidate) -> Unit,
    onToggleSelectAll: () -> Unit,
    onApplySelected: () -> Unit,
    onReRecognize: () -> Unit
) {
    val totalPendingApplicable = message.courseChanges.count {
        it.canApply && it.id !in message.appliedCourseChangeIds
    } + message.events.count {
        it.canApply && it.id !in message.appliedEventIds
    }
    val selectedPending = message.selectedPendingCount
    val successColor = rememberSuccessAccentColor()
    val allEntries = remember(message.courseChanges, message.events) {
        buildList {
            message.courseChanges.forEach { add(PreviewEntry.Change(it)) }
            message.events.forEach { add(PreviewEntry.Event(it)) }
        }
    }
    val totalItems = allEntries.size
    val collapseThreshold = 4
    var expanded by rememberSaveable(message.id) { mutableStateOf(false) }
    val visibleEntries = if (expanded || totalItems <= collapseThreshold) {
        allEntries
    } else {
        allEntries.take(collapseThreshold)
    }
    val canReRecognize = !isSending && !message.isApplying &&
        (message.sourcePrompt != null || message.sourceImage != null)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(YouKeRadius.card),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    if (totalPendingApplicable > 0) {
                        Text(
                            text = "待确认 · $totalPendingApplicable 项",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "已选 $selectedPending",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        if (message.appliedCount > 0) {
                            Text(
                                text = "已应用 ${message.appliedCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = successColor,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else if (message.appliedCount > 0) {
                        Icon(
                            painter = painterResource(Res.drawable.check_24px),
                            contentDescription = null,
                            tint = successColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "已应用 · ${message.appliedCount} 项",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = successColor
                        )
                    } else if (message.isPreviewStale) {
                        Text(
                            text = "预览已失效",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "需重新识别",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "变更预览",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "当前无可应用项",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        )
                    }
                }

                if (totalPendingApplicable > 1 && !message.isApplying) {
                    TextButton(
                        onClick = onToggleSelectAll,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = if (message.allPendingApplicableSelected) "取消全选" else "全选",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            val itemsContainerModifier = if (expanded && totalItems > collapseThreshold) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier.fillMaxWidth()
            }

            Column(modifier = itemsContainerModifier) {
                visibleEntries.forEachIndexed { idx, entry ->
                    when (entry) {
                        is PreviewEntry.Change -> {
                            val item = entry.item
                            val isApplied = item.id in message.appliedCourseChangeIds
                            val isSelected = !isApplied && item.canApply && item.id in message.selectedCourseChangeIds
                            SharedCourseChangeItemCard(
                                item = item,
                                selected = isSelected,
                                applied = isApplied,
                                checkboxEnabled = item.canApply && !isApplied && !message.isApplying,
                                editEnabled = !isApplied && !message.isApplying,
                                onToggle = { onToggleCourseChange(item.id) },
                                onEdit = { onEditCourseChange(item) },
                                embedded = true
                            )
                        }
                        is PreviewEntry.Event -> {
                            val candidate = entry.candidate
                            val isApplied = candidate.id in message.appliedEventIds
                            val isSelected = !isApplied && candidate.canApply && candidate.id in message.selectedEventIds
                            SharedEventCandidateItemCard(
                                candidate = candidate,
                                selected = isSelected,
                                applied = isApplied,
                                showCheckbox = true,
                                checkboxEnabled = candidate.canApply && !isApplied && !message.isApplying,
                                editEnabled = !isApplied && !message.isApplying,
                                onToggle = { onToggleEvent(candidate.id) },
                                onEdit = { onEditEvent(candidate) },
                                embedded = true
                            )
                        }
                    }
                    if (idx < visibleEntries.lastIndex) {
                        HorizontalDivider(
                            thickness = YouKeStroke.hairline,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }

            if (totalItems > collapseThreshold) {
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(end = 6.dp)
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = if (expanded) "收起列表" else "展开全部 $totalItems 项",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            message.applyStatusMessage?.let { status ->
                if (!(totalPendingApplicable == 0 && !message.isApplyError && message.appliedCount > 0)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (message.isApplyError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                successColor
                            }
                        )
                        if (message.isApplyError && !message.isApplying) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (selectedPending > 0) {
                                    TextButton(
                                        onClick = onApplySelected,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text(
                                            text = "重试应用",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (canReRecognize) {
                                    TextButton(
                                        onClick = onReRecognize,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text(
                                            text = "重新识别",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (totalPendingApplicable > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)
                ) {
                    if (selectedPending > 0 || message.isApplying) {
                        Button(
                            onClick = onApplySelected,
                            enabled = !message.isApplying,
                            shape = RoundedCornerShape(YouKeRadius.button),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            if (message.isApplying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("应用中…", maxLines = 2, textAlign = TextAlign.Center)
                            } else {
                                Text(
                                    text = "应用所选 ($selectedPending)",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {},
                            enabled = false,
                            shape = RoundedCornerShape(YouKeRadius.button),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            border = BorderStroke(
                                YouKeStroke.hairline,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = "应用所选 (0)",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (message.appliedCount == 0 && message.applyStatusMessage == null && canReRecognize) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReRecognize,
                        shape = RoundedCornerShape(YouKeRadius.button),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = "重新识别",
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun AssistantClassroomQueryCard(
    messageId: String,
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

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        shape = RoundedCornerShape(YouKeRadius.card),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadge(
                    text = "空教室查询",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusBadge(
                    text = "${query.campusLabel}校区",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = dateWeekText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = filterSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (query.assumptions.isNotEmpty()) {
                Text(
                    text = query.assumptions.joinToString("；"),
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
                            modifier = Modifier.size(16.dp),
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = status.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onRetry,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("重试", fontWeight = FontWeight.SemiBold)
                            }
                            if (status.needsJwglxtLogin) {
                                TextButton(
                                    onClick = onGoToExamCenter,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("去教务页登录", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                is AssistantClassroomQueryStatus.Success -> {
                    if (status.totalCount == 0) {
                        StatusPlaceholder(
                            icon = vectorResource(Res.drawable.search_24px),
                            title = "未查询到符合条件的场地",
                            message = "可尝试更换校区、调整节次或放宽楼栋与座位数条件"
                        )
                    } else {
                        var expanded by rememberSaveable(messageId) { mutableStateOf(false) }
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
                                .verticalScroll(rememberScrollState())
                        ) {
                            visibleRooms.forEachIndexed { idx, room ->
                                AssistantClassroomItemRow(classroom = room)
                                if (idx < visibleRooms.lastIndex) {
                                    HorizontalDivider(
                                        thickness = YouKeStroke.hairline,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                    )
                                }
                            }
                        }

                        if (status.classrooms.size > defaultLimit) {
                            TextButton(
                                onClick = { expanded = !expanded },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .defaultMinSize(minHeight = 48.dp)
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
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
                fontWeight = FontWeight.SemiBold,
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
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = seatsText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (classroom.borrowable) "可借用" else "不可借用",
                style = MaterialTheme.typography.labelSmall,
                color = if (classroom.borrowable) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                }
            )
        }
    }
}
