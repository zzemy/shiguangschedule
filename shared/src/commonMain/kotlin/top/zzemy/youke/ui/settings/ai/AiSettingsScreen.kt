package top.zzemy.youke.ui.settings.ai

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import top.zzemy.youke.data.di.TargetPlatform
import top.zzemy.youke.data.di.isPlatformSupported
import top.zzemy.youke.ui.components.InfoCard
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.components.YouKeSnackbarHost
import top.zzemy.youke.ui.theme.YouKeElevation
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import top.zzemy.youke.ui.theme.YouKeStroke
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.auto_awesome_24px
import youke.shared.generated.resources.check_circle_24px
import youke.shared.generated.resources.chevron_right_24px
import youke.shared.generated.resources.info_24px
import youke.shared.generated.resources.visibility_24px
import youke.shared.generated.resources.visibility_off_24px

private val TIMEOUT_OPTIONS = listOf(15, 25, 40, 60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(
    onBack: () -> Unit,
    onOpenAssistant: (() -> Unit)? = null,
    viewModel: AiSettingsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val bottomInsets = WindowInsets.ime.union(WindowInsets.navigationBars)
    val horizontalInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.cancelTest()
        }
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = msg,
            duration = SnackbarDuration.Short
        )
        viewModel.consumeFeedbackMessage()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "AI 设置",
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
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = {
            YouKeSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(bottomInsets)
            )
        }
    ) { padding ->
        AiSettingsContent(
            state = state,
            onEnabledChanged = viewModel::onEnabledChanged,
            onWifiOnlyChanged = viewModel::onWifiOnlyChanged,
            onPresetSelected = viewModel::onPresetSelected,
            onBaseUrlChanged = viewModel::onBaseUrlChanged,
            onModelChanged = viewModel::onModelChanged,
            onApiKeyInputChanged = viewModel::onApiKeyInputChanged,
            onClearApiKey = viewModel::clearApiKey,
            onTimeoutSecondsChanged = viewModel::onTimeoutSecondsChanged,
            onTestConnection = viewModel::testConnection,
            onSaveConfig = viewModel::saveConfig,
            onOpenAssistant = onOpenAssistant,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .windowInsetsPadding(bottomInsets.union(horizontalInsets))
        )
    }
}

/**
 * 可复用的 AI 配置表单与底部操作栏内容（不含外层 Scaffold 顶栏），
 * 供 AI 助手页内切换视图与兼容独立设置路由共同复用。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSettingsContent(
    state: AiSettingsUiState,
    onEnabledChanged: (Boolean) -> Unit,
    onWifiOnlyChanged: (Boolean) -> Unit,
    onPresetSelected: (AiProviderPreset) -> Unit,
    onBaseUrlChanged: (String) -> Unit,
    onModelChanged: (String) -> Unit,
    onApiKeyInputChanged: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTimeoutSecondsChanged: (Int) -> Unit,
    onTestConnection: () -> Unit,
    onSaveConfig: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAssistant: (() -> Unit)? = null
) {
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = YouKeSpacing.pageHorizontal)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.sectionGap)
        ) {
            Spacer(modifier = Modifier.height(YouKeSpacing.xs))

            if (onOpenAssistant != null) {
                InfoCard(
                    onClick = onOpenAssistant,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentPadding = PaddingValues(horizontal = YouKeSpacing.cardPadding, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.auto_awesome_24px),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "打开 AI 助手",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "在聊天窗口中直接提问课表/考试或解析调课通知",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            painter = painterResource(Res.drawable.chevron_right_24px),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 解密失败提示（轻量描边提示条）
            AnimatedVisibility(visible = state.decryptionError) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(YouKeRadius.control),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.24f),
                    border = BorderStroke(
                        YouKeStroke.hairline,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.25f)
                    )
                ) {
                    Text(
                        text = "本地保存的 API Key 解密失败（可能由于系统密钥变更或设备迁移），请重新输入并保存。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // 2. 开关控制
            SectionHeader(title = "功能与网络控制")
            InfoCard(
                contentPadding = PaddingValues(horizontal = YouKeSpacing.cardPadding, vertical = YouKeSpacing.sm)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(YouKeRadius.control))
                        .clickable { onEnabledChanged(!state.enabled) }
                        .padding(vertical = YouKeSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = YouKeSpacing.md)
                    ) {
                        Text(
                            text = "启用 AI 智能识别",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "开启后可在支持 AI 的功能中调用所配置的模型",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = onEnabledChanged
                    )
                }

                if (isPlatformSupported(TargetPlatform.ANDROID)) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(YouKeRadius.control))
                            .clickable { onWifiOnlyChanged(!state.wifiOnly) }
                            .padding(vertical = YouKeSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = YouKeSpacing.md)
                        ) {
                            Text(
                                text = "仅在 Wi-Fi 下使用",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "开启后在使用移动流量时阻止发起 AI 网络请求",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.wifiOnly,
                            onCheckedChange = onWifiOnlyChanged
                        )
                    }
                }
            }

            // 3. 服务商与接口配置卡
            SectionHeader(title = "服务商与接口配置")
            InfoCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "快速预设",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AiProviderPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = state.selectedPreset == preset,
                                    onClick = { onPresetSelected(preset) },
                                    shape = RoundedCornerShape(10.dp),
                                    label = { Text(preset.displayName, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.baseUrl,
                        onValueChange = onBaseUrlChanged,
                        label = { Text("Base URL") },
                        placeholder = { Text("https://api.openai.com/v1") },
                        singleLine = true,
                        isError = state.baseUrlError != null,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        supportingText = {
                            Text(
                                text = state.baseUrlError
                                    ?: "支持完整 /chat/completions、/v1 或根域名，将自动规范化路径"
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = state.model,
                        onValueChange = onModelChanged,
                        label = { Text("模型名称") },
                        placeholder = { Text("gpt-4o-mini") },
                        singleLine = true,
                        isError = state.modelError != null,
                        supportingText = state.modelError?.let { err ->
                            { Text(err) }
                        },
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        var apiKeyVisible by rememberSaveable { mutableStateOf(false) }

                        OutlinedTextField(
                            value = state.apiKeyInput,
                            onValueChange = onApiKeyInputChanged,
                            label = { Text("API Key") },
                            isError = state.apiKeyError != null,
                            placeholder = {
                                Text(
                                    if (state.hasSavedApiKey && !state.decryptionError) {
                                        "已保存（${state.apiKeyHint ?: "••••"}），留空保持不变"
                                    } else {
                                        "输入 sk-... 或兼容密钥"
                                    }
                                )
                            },
                            visualTransformation = if (apiKeyVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { apiKeyVisible = !apiKeyVisible }) {
                                    Icon(
                                        painter = painterResource(
                                            if (apiKeyVisible) {
                                                Res.drawable.visibility_off_24px
                                            } else {
                                                Res.drawable.visibility_24px
                                            }
                                        ),
                                        contentDescription = if (apiKeyVisible) "隐藏密钥" else "显示密钥",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(YouKeRadius.control),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            supportingText = {
                                val hintText = state.apiKeyError ?: when {
                                    state.hasSavedApiKey && !state.decryptionError ->
                                        "已加密保存（${state.apiKeyHint ?: "••••"}），留空保存将保留原密钥"
                                    state.selectedPreset == AiProviderPreset.OLLAMA ->
                                        "本地 Ollama 若未校验鉴权可填任意占位符（如 ollama）"
                                    else ->
                                        "使用本地硬件/密钥库加密存储，不回填明文"
                                }
                                Text(hintText)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (state.hasSavedApiKey) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = onClearApiKey,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("清除已保存密钥", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "请求超时时间（当前 ${state.timeoutSeconds} 秒）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TIMEOUT_OPTIONS.forEach { seconds ->
                                FilterChip(
                                    selected = state.timeoutSeconds == seconds,
                                    onClick = { onTimeoutSecondsChanged(seconds) },
                                    shape = RoundedCornerShape(10.dp),
                                    label = { Text("${seconds}s", maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                        state.timeoutError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = YouKeStroke.hairline,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
                    )

                    // 连接测试状态内联展示（不额外堆卡片）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                    ) {
                        AnimatedContent(
                            targetState = Triple(state.isTesting, state.testResult, state.hasSavedApiKey),
                            label = "ai_test_status"
                        ) { (isTesting, result, hasSavedKey) ->
                            when {
                                isTesting -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = "正在向接口发送测试请求…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                result is AiTestResult.Success -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
                                    ) {
                                        Icon(
                                            painter = painterResource(Res.drawable.check_circle_24px),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "连接测试成功，模型响应正常",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        StatusBadge(
                                            text = "${result.latencyMs} ms",
                                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                            contentColor = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                result is AiTestResult.Error -> {
                                    Text(
                                        text = result.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                else -> {
                                    Text(
                                        text = if (hasSavedKey) {
                                            "配置就绪后可点击下方“测试连接”验证模型连通性。"
                                        } else {
                                            "请填写 Base URL、模型名称与 API Key 后测试连接或保存设置。"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 隐私与数据边界说明（克制轻量脚注，不堆卡片）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.sm)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.info_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp)
                )
                Text(
                    text = "隐私与数据边界：AI 能力默认关闭，采用自备 OpenAI 兼容接口（BYOK）。" +
                        "启用后仅发送当前识别所需文本、今日日期、学校作息规则以及当前课表课程名称/时间/地点摘要（用于匹配调课），绝不上传您的成绩、学号、密码或已存个人日程；" +
                        "API Key 仅在本地加密存储并已排除系统备份与导出。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
            }

            Spacer(modifier = Modifier.height(YouKeSpacing.md))
        }

        Surface(
            tonalElevation = YouKeElevation.none,
            shadowElevation = YouKeElevation.none,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    thickness = YouKeStroke.hairline,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = YouKeSpacing.pageHorizontal, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                ) {
                    OutlinedButton(
                        onClick = onTestConnection,
                        enabled = !state.isTesting && !state.isSaving,
                        shape = RoundedCornerShape(YouKeRadius.button),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        border = BorderStroke(
                            YouKeStroke.hairline,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        if (state.isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("测试中…", maxLines = 2, textAlign = TextAlign.Center)
                        } else {
                            Text("测试连接", fontWeight = FontWeight.Medium, maxLines = 2, textAlign = TextAlign.Center)
                        }
                    }

                    Button(
                        onClick = onSaveConfig,
                        enabled = !state.isSaving && !state.isTesting,
                        shape = RoundedCornerShape(YouKeRadius.button),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.35f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("保存中…", maxLines = 2, textAlign = TextAlign.Center)
                        } else {
                            Text("保存设置", fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
