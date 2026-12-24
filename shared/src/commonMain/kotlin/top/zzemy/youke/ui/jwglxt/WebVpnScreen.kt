package top.zzemy.youke.ui.jwglxt

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.zzemy.youke.data.api.exam.JwglxtClient
import top.zzemy.youke.data.api.exam.WebVpnSessionExpiredException
import top.zzemy.youke.data.repository.JwglxtSessionRepository
import top.zzemy.youke.data.repository.WebVpnCredentialRepository
import top.zzemy.youke.ui.components.ErrorCard
import top.zzemy.youke.ui.components.InfoCard
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.koinInject
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.arrow_drop_down_24px
import youke.shared.generated.resources.visibility_24px
import youke.shared.generated.resources.visibility_off_24px

private const val NJUPT_WEBVPN_ENTRY_URL = "https://vpn.njupt.edu.cn:8443/"
private const val AUTO_LOGIN_STAGE_TIMEOUT_MILLIS = 20_000L
private val JWGLXT_PATH_MARKERS = listOf("kscx", "cjcx", "xtgl", "kbcx")

private sealed interface WebVpnBridgeEvent {
    data object ResetBuffer : WebVpnBridgeEvent
    data class JsPayload(val raw: String) : WebVpnBridgeEvent
}

/**
 * 校外通过 WebVPN 登录教务系统的浏览页。
 *
 * 顶部提供可折叠的「自动登录」卡片，用户输入学号密码后自动驱动 WebView 完成
 * WebVPN SSO、统一身份认证与教务系统入口跳转；进入教务系统后直接在页面会话中
 * 抓取考试与最近 4 个学期成绩回传原生解析展示，同时保留下方 WebView 的随时手动操作能力。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebVpnScreen(
    onBack: () -> Unit,
    onSyncCompleted: () -> Unit,
    onApplyWebVpnSync: suspend (
        examMessage: WebVpnBridgeMessage?,
        gradeMessages: List<WebVpnBridgeMessage>,
        currentUrl: String,
        cookies: String?,
        studentId: String
    ) -> Result<Unit>,
    sessionRepository: JwglxtSessionRepository = koinInject(),
    credentialRepository: WebVpnCredentialRepository = koinInject()
) {
    val controller = remember { WebVpnController() }
    val scope = rememberCoroutineScope()
    val bridgeEvents = remember { Channel<WebVpnBridgeEvent>(Channel.UNLIMITED) }

    var currentUrl by remember { mutableStateOf(NJUPT_WEBVPN_ENTRY_URL) }
    var webVpnBasePrefix by remember { mutableStateOf<String?>(null) }
    var capturedCookies by remember { mutableStateOf<String?>(null) }
    var hasEnteredJwglxt by remember { mutableStateOf(false) }
    var isPageFinishedOnJwglxt by remember { mutableStateOf(false) }
    var hasDispatchedSyncScript by remember { mutableStateOf(false) }
    var syncStatus by remember { mutableStateOf<WebVpnSyncStatus>(WebVpnSyncStatus.Idle) }
    var syncAttemptId by remember { mutableIntStateOf(0) }

    var studentId by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var rememberPassword by rememberSaveable { mutableStateOf(false) }
    var credentialInitialized by rememberSaveable { mutableStateOf(false) }
    var cardExpanded by rememberSaveable { mutableStateOf(true) }
    var hasAutoStartedSilentLogin by rememberSaveable { mutableStateOf(false) }
    var silentMode by rememberSaveable { mutableStateOf(false) }
    var userDismissedSilentMode by rememberSaveable { mutableStateOf(false) }

    var stage by rememberSaveable(stateSaver = AutoLoginStage.Saver) {
        mutableStateOf(AutoLoginStage.Idle)
    }
    var attemptId by rememberSaveable { mutableIntStateOf(0) }
    var hasSubmittedCredentialsInAttempt by rememberSaveable { mutableStateOf(false) }

    val dispatchDataFetchScript: () -> Unit = remember(controller) {
        {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val (examXnm, examXqm) = JwglxtClient.calculateSemesterParams(today.year, today.month.number)
            val gradeSemesters = JwglxtClient.recentSemesters(
                today.year,
                today.month.number,
                JwglxtClient.DEFAULT_GRADE_SEMESTER_COUNT
            )
            bridgeEvents.trySend(WebVpnBridgeEvent.ResetBuffer)
            controller.evaluate(
                buildFetchExamAndGradeScript(
                    examXnm = examXnm,
                    examXqm = examXqm,
                    gradeSemesters = gradeSemesters
                )
            )
        }
    }

    val retryDataSync: () -> Unit = {
        syncStatus = WebVpnSyncStatus.Syncing
        syncAttemptId += 1
        hasDispatchedSyncScript = true
        dispatchDataFetchScript()
    }

    val completeJwglxtEntry: (String) -> Unit = remember(
        sessionRepository,
        credentialRepository
    ) {
        { _ ->
            if (!hasEnteredJwglxt) {
                hasEnteredJwglxt = true
                stage = AutoLoginStage.Done
                cardExpanded = false
                syncStatus = WebVpnSyncStatus.Syncing
                syncAttemptId += 1
                val trimmedId = studentId.trim()
                val currentPassword = password
                val shouldRemember = rememberPassword
                scope.launch {
                    withContext(NonCancellable) {
                        if (trimmedId.isNotEmpty()) {
                            runCatching { sessionRepository.saveStudentId(trimmedId) }
                        }
                        if (shouldRemember && trimmedId.isNotEmpty() && currentPassword.isNotEmpty()) {
                            runCatching { credentialRepository.save(trimmedId, currentPassword) }
                        } else if (!shouldRemember) {
                            runCatching { credentialRepository.clear() }
                        }
                    }
                }
            }
        }
    }

    val dispatchAutoLoginForUrl: (String, Boolean) -> Unit = { url, fromPageFinished ->
        when {
            isEnlinkSsoLoginUrl(url) -> if (stage.isRunning) {
                stage = AutoLoginStage.SendingSso
                controller.evaluate(buildClickEnlinkSsoScript())
            }

            isUserLoginUrl(url) -> if (stage.isRunning) {
                // 同一轮尝试已在登录页提交过一次表单且页面再次完成加载，说明可能账号密码有误或需人工确认，避免死循环重复提交
                if (!(stage == AutoLoginStage.FillingCredentials && hasSubmittedCredentialsInAttempt && fromPageFinished)) {
                    stage = AutoLoginStage.FillingCredentials
                    hasSubmittedCredentialsInAttempt = true
                    controller.evaluate(buildFillCredentialsScript(studentId.trim(), password))
                }
            }

            isEnlinkAppListUrl(url) -> if (stage.isRunning) {
                stage = AutoLoginStage.EnteringPortal
                controller.evaluate(buildClickPortalEntryScript())
            }

            isPortalUrl(url) -> if (stage.isRunning) {
                stage = AutoLoginStage.EnteringJwglxt
                controller.evaluate(buildClickJwglxtEntryScript())
            }

            isJwglxtWebVpnUrl(url) -> {
                completeJwglxtEntry(url)
            }

            stage.isRunning && fromPageFinished -> {
                stage = AutoLoginStage.EnteringJwglxt
                controller.evaluate(buildClickGenericSsoScript())
            }
        }
    }

    val startAutoLogin: () -> Unit = {
        val trimmedId = studentId.trim()
        if (trimmedId.isNotEmpty() && password.isNotEmpty()) {
            studentId = trimmedId
            hasSubmittedCredentialsInAttempt = false
            attemptId += 1
            stage = AutoLoginStage.SendingSso
            if (!rememberPassword) {
                scope.launch {
                    runCatching { credentialRepository.clear() }
                }
            }
            dispatchAutoLoginForUrl(currentUrl, true)
        }
    }

    // 首次进入页面时预填已保存学号（以及用户曾勾选记住的加密密码），
    // 若存在完整已保存凭据且尚未触发过静默登录，则自动在后台启动登录
    LaunchedEffect(Unit) {
        if (credentialInitialized) return@LaunchedEffect
        val savedCredential = runCatching { credentialRepository.load() }.getOrNull()
        val savedStudentId = runCatching { sessionRepository.loadStudentId() }.getOrNull()
        if (studentId.isBlank()) {
            studentId = savedStudentId?.takeIf { it.isNotBlank() }
                ?: savedCredential?.studentId.orEmpty()
        }
        if (password.isEmpty() && savedCredential != null) {
            password = savedCredential.password
            rememberPassword = true
        }
        credentialInitialized = true
        val hasSavedCredential = savedCredential != null &&
            savedCredential.studentId.isNotBlank() &&
            savedCredential.password.isNotEmpty()
        if (hasSavedCredential &&
            !hasAutoStartedSilentLogin &&
            !userDismissedSilentMode &&
            !hasEnteredJwglxt &&
            stage == AutoLoginStage.Idle
        ) {
            hasAutoStartedSilentLogin = true
            silentMode = true
            startAutoLogin()
        }
    }

    // 自动登录或数据同步失败时自动退出静默模式，展开表单露出页面供用户查看错误与手动操作
    LaunchedEffect(stage, syncStatus) {
        if (stage is AutoLoginStage.Failed || syncStatus is WebVpnSyncStatus.Failed) {
            if (silentMode) {
                silentMode = false
                cardExpanded = true
            }
        }
    }

    // 20 秒内若仍停留在同一自动登录阶段，则切为 Failed 并提示手动操作
    LaunchedEffect(stage, attemptId) {
        if (stage.isRunning) {
            delay(AUTO_LOGIN_STAGE_TIMEOUT_MILLIS)
            if (stage.isRunning) {
                stage = AutoLoginStage.Failed(DEFAULT_AUTO_LOGIN_FAILURE_MESSAGE)
            }
        }
    }

    // 若进入教务系统后长时间未收到页面完成或 JS 回传，兜底超时提示手动操作
    LaunchedEffect(syncStatus, syncAttemptId) {
        if (syncStatus == WebVpnSyncStatus.Syncing) {
            delay(WEBVPN_DATA_FETCH_TIMEOUT_MILLIS + 3_000L)
            if (syncStatus == WebVpnSyncStatus.Syncing) {
                syncStatus = WebVpnSyncStatus.Failed("读取考试与成绩超时，请在下方页面确认后重试或手动操作")
            }
        }
    }

    // 串行消费来自 SGJwglxt.onMessage 的桥接消息，避免竞态
    LaunchedEffect(Unit) {
        var pendingExam: WebVpnBridgeMessage? = null
        val pendingGrades = mutableListOf<WebVpnBridgeMessage>()

        for (event in bridgeEvents) {
            when (event) {
                WebVpnBridgeEvent.ResetBuffer -> {
                    pendingExam = null
                    pendingGrades.clear()
                }
                is WebVpnBridgeEvent.JsPayload -> {
                    val msg = WebVpnBridgeMessage.parseOrNull(event.raw) ?: continue
                    when (msg.type) {
                        "exam" -> if (syncStatus == WebVpnSyncStatus.Syncing) {
                            pendingExam = msg
                        }
                        "grade" -> if (syncStatus == WebVpnSyncStatus.Syncing) {
                            pendingGrades += msg
                        }
                        "timeout" -> if (syncStatus == WebVpnSyncStatus.Syncing) {
                            pendingExam = null
                            pendingGrades.clear()
                            syncStatus = WebVpnSyncStatus.Failed("读取考试与成绩超时（20 秒未响应），请检查网络或重试")
                        }
                        "done" -> if (syncStatus == WebVpnSyncStatus.Syncing) {
                            val examSnapshot = pendingExam
                            val gradesSnapshot = pendingGrades.toList()
                            pendingExam = null
                            pendingGrades.clear()

                            val cookies = controller.readCookies(currentUrl)
                                ?.takeIf { it.isNotBlank() }
                                ?: capturedCookies
                            val resolvedUrl = if (extractWebVpnBasePath(currentUrl) != null) {
                                currentUrl
                            } else {
                                webVpnBasePrefix?.let { prefix ->
                                    "https://vpn.njupt.edu.cn:8443$prefix/xtgl/index_initMenu.html"
                                } ?: currentUrl
                            }

                            try {
                                val result = onApplyWebVpnSync(
                                    examSnapshot,
                                    gradesSnapshot,
                                    resolvedUrl,
                                    cookies,
                                    studentId.trim()
                                )
                                if (result.isSuccess) {
                                    syncStatus = WebVpnSyncStatus.Idle
                                    onSyncCompleted()
                                } else {
                                    val error = result.exceptionOrNull()
                                    if (error is WebVpnSessionExpiredException) {
                                        withContext(NonCancellable) {
                                            runCatching { sessionRepository.clearWebVpnSession() }
                                        }
                                        hasEnteredJwglxt = false
                                        hasDispatchedSyncScript = false
                                        cardExpanded = true
                                        stage = AutoLoginStage.Failed("WebVPN 会话已失效，请重新登录")
                                        syncStatus = WebVpnSyncStatus.Failed(
                                            error.message?.takeIf { it.isNotBlank() }
                                                ?: "WebVPN 会话已失效，请重新登录"
                                        )
                                    } else {
                                        val reason = error?.message
                                            ?.takeIf { it.isNotBlank() }
                                            ?: "同步考试与成绩失败，请在下方页面确认后重试"
                                        syncStatus = WebVpnSyncStatus.Failed(reason)
                                    }
                                }
                            } catch (e: WebVpnSessionExpiredException) {
                                withContext(NonCancellable) {
                                    runCatching { sessionRepository.clearWebVpnSession() }
                                }
                                hasEnteredJwglxt = false
                                hasDispatchedSyncScript = false
                                cardExpanded = true
                                stage = AutoLoginStage.Failed("WebVPN 会话已失效，请重新登录")
                                syncStatus = WebVpnSyncStatus.Failed(
                                    e.message?.takeIf { it.isNotBlank() }
                                        ?: "WebVPN 会话已失效，请重新登录"
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val handleUrlChanged: (String) -> Unit = { url ->
        currentUrl = url
        extractWebVpnBasePath(url)?.let { prefix ->
            webVpnBasePrefix = prefix
        }
        if (!isEnlinkSsoLoginUrl(url) &&
            !isUserLoginUrl(url) &&
            !isEnlinkAppListUrl(url) &&
            isJwglxtWebVpnUrl(url)
        ) {
            isPageFinishedOnJwglxt = false
            if (!hasEnteredJwglxt) {
                completeJwglxtEntry(url)
            }
        } else if (
            stage.isRunning &&
            url.contains("#/") &&
            ((isEnlinkAppListUrl(url) && stage != AutoLoginStage.EnteringPortal) ||
                (isPortalUrl(url) && stage != AutoLoginStage.EnteringJwglxt))
        ) {
            // 兼容 enlink/#/client/app 等单页路由切换（可能不触发 onPageFinished）
            dispatchAutoLoginForUrl(url, false)
        }
    }

    val handlePageFinished: (String) -> Unit = { url ->
        currentUrl = url
        if (isJwglxtWebVpnUrl(url)) {
            isPageFinishedOnJwglxt = true
            if (!hasEnteredJwglxt) {
                completeJwglxtEntry(url)
            }
            if (!hasDispatchedSyncScript) {
                hasDispatchedSyncScript = true
                if (syncStatus != WebVpnSyncStatus.Syncing) {
                    syncStatus = WebVpnSyncStatus.Syncing
                    syncAttemptId += 1
                }
                dispatchDataFetchScript()
            }
        } else {
            dispatchAutoLoginForUrl(url, true)
        }
    }

    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bannerContainerColor = when {
        syncStatus is WebVpnSyncStatus.Failed -> MaterialTheme.colorScheme.errorContainer
        hasEnteredJwglxt -> if (isDarkTheme) Color(0xFF1E3A2A) else Color(0xFFE6F4EA)
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val bannerContentColor = when {
        syncStatus is WebVpnSyncStatus.Failed -> MaterialTheme.colorScheme.onErrorContainer
        hasEnteredJwglxt -> if (isDarkTheme) Color(0xFF81C995) else Color(0xFF137333)
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "WebVPN · 校外访问",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                actions = {
                    TextButton(onClick = onBack) {
                        Text("返回教务页")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bannerContainerColor)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (syncStatus == WebVpnSyncStatus.Syncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = bannerContentColor
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stageBannerText(stage, hasEnteredJwglxt, syncStatus),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (hasEnteredJwglxt) FontWeight.SemiBold else FontWeight.Medium,
                            color = bannerContentColor
                        )
                        Text(
                            text = formatShortWebVpnPath(currentUrl),
                            style = MaterialTheme.typography.labelSmall,
                            color = bannerContentColor.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (syncStatus is WebVpnSyncStatus.Failed && isPageFinishedOnJwglxt) {
                        OutlinedButton(onClick = retryDataSync) {
                            Text("重新读取")
                        }
                    }
                }

                AutoLoginCard(
                    expanded = cardExpanded,
                    onToggleExpanded = { cardExpanded = !cardExpanded },
                    studentId = studentId,
                    onStudentIdChange = { studentId = it },
                    password = password,
                    onPasswordChange = { password = it },
                    rememberPassword = rememberPassword,
                    onRememberPasswordChange = { checked ->
                        rememberPassword = checked
                        if (!checked) {
                            scope.launch { runCatching { credentialRepository.clear() } }
                        }
                    },
                    stage = stage,
                    onStartAutoLogin = startAutoLogin
                )

                HorizontalDivider()

                JwglxtWebVpnView(
                    url = NJUPT_WEBVPN_ENTRY_URL,
                    controller = controller,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    onUrlChanged = handleUrlChanged,
                    onPageFinished = handlePageFinished,
                    onMessage = { payload ->
                        bridgeEvents.trySend(WebVpnBridgeEvent.JsPayload(payload))
                    },
                    onCookiesCaptured = { cookies ->
                        if (cookies.isNotBlank()) {
                            capturedCookies = cookies
                        }
                    }
                )
            }

            if (silentMode) {
                SilentWebVpnLoginOverlay(
                    stageText = stageBannerText(stage, hasEnteredJwglxt, syncStatus),
                    onShowLoginPage = {
                        silentMode = false
                        userDismissedSilentMode = true
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SilentWebVpnLoginOverlay(
    stageText: String,
    onShowLoginPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        color = MaterialTheme.colorScheme.surface
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = YouKeSpacing.xl),
            contentAlignment = Alignment.Center
        ) {
            InfoCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = YouKeSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(36.dp),
                        strokeWidth = 3.dp
                    )
                    Text(
                        text = "正在后台静默登录教务系统…",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stageText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(YouKeSpacing.xs))
                    OutlinedButton(
                        onClick = onShowLoginPage,
                        shape = RoundedCornerShape(YouKeRadius.button),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("显示登录页面", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoLoginCard(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    studentId: String,
    onStudentIdChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    rememberPassword: Boolean,
    onRememberPasswordChange: (Boolean) -> Unit,
    stage: AutoLoginStage,
    onStartAutoLogin: () -> Unit
) {
    val isRunning = stage.isRunning
    val canSubmit = !isRunning && studentId.isNotBlank() && password.isNotEmpty()

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = YouKeSpacing.md, vertical = YouKeSpacing.sm),
        shape = RoundedCornerShape(YouKeRadius.card)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "自动登录",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    stageBadgeText(stage)?.let { badge ->
                        StatusBadge(
                            text = badge,
                            containerColor = if (stage is AutoLoginStage.Failed) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (stage is AutoLoginStage.Failed) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }
                }

                Icon(
                    painter = painterResource(Res.drawable.arrow_drop_down_24px),
                    contentDescription = if (expanded) "收起" else "展开",
                    modifier = Modifier.rotate(if (expanded) 180f else 0f)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = studentId,
                        onValueChange = onStudentIdChange,
                        label = { Text("学号") },
                        placeholder = { Text("请输入学号 / 统一身份认证账号") },
                        singleLine = true,
                        enabled = !isRunning,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    var passwordVisible by rememberSaveable { mutableStateOf(false) }

                    OutlinedTextField(
                        value = password,
                        onValueChange = onPasswordChange,
                        label = { Text("密码") },
                        placeholder = { Text("请输入统一身份认证密码") },
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                enabled = !isRunning
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (passwordVisible) {
                                            Res.drawable.visibility_off_24px
                                        } else {
                                            Res.drawable.visibility_24px
                                        }
                                    ),
                                    contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        singleLine = true,
                        enabled = !isRunning,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (canSubmit) {
                                    onStartAutoLogin()
                                }
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(enabled = !isRunning) {
                                onRememberPasswordChange(!rememberPassword)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = rememberPassword,
                            onCheckedChange = onRememberPasswordChange,
                            enabled = !isRunning
                        )
                        Text(
                            text = "记住密码（加密保存在本地）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (stage is AutoLoginStage.Failed) {
                        ErrorCard(
                            message = stage.message,
                            retryLabel = "重试自动登录",
                            onRetry = {
                                if (canSubmit) onStartAutoLogin()
                            }
                        )
                    }

                    Button(
                        onClick = onStartAutoLogin,
                        enabled = canSubmit,
                        shape = RoundedCornerShape(YouKeRadius.button),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stageProgressButtonText(stage),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Text(
                                text = "一键登录教务系统",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = "密码仅用于本次登录，不会上传",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun stageBannerText(
    stage: AutoLoginStage,
    hasEnteredJwglxt: Boolean,
    syncStatus: WebVpnSyncStatus
): String {
    when (syncStatus) {
        WebVpnSyncStatus.Syncing -> return "正在读取考试与成绩…"
        is WebVpnSyncStatus.Failed -> return syncStatus.message
        WebVpnSyncStatus.Idle -> Unit
    }
    if (hasEnteredJwglxt || stage == AutoLoginStage.Done) {
        return "已进入教务系统"
    }
    return when (stage) {
        AutoLoginStage.Idle -> "可输入学号密码一键登录，或在下方页面手动完成 SSO 登录"
        AutoLoginStage.SendingSso -> "正在跳转统一身份认证…"
        AutoLoginStage.FillingCredentials -> "正在填写学号与密码并登录…"
        AutoLoginStage.EnteringPortal -> "正在进入智慧校园门户…"
        AutoLoginStage.EnteringJwglxt -> "正在进入本科教务系统…"
        AutoLoginStage.Done -> "已进入教务系统"
        is AutoLoginStage.Failed -> stage.message
    }
}

private fun stageBadgeText(stage: AutoLoginStage): String? = when (stage) {
    AutoLoginStage.Idle -> null
    AutoLoginStage.SendingSso -> "跳转认证中"
    AutoLoginStage.FillingCredentials -> "填写凭据中"
    AutoLoginStage.EnteringPortal -> "进入门户中"
    AutoLoginStage.EnteringJwglxt -> "进入教务中"
    AutoLoginStage.Done -> "已进入教务系统"
    is AutoLoginStage.Failed -> "未完成"
}

private fun stageProgressButtonText(stage: AutoLoginStage): String = when (stage) {
    AutoLoginStage.SendingSso -> "正在跳转认证…"
    AutoLoginStage.FillingCredentials -> "正在提交登录…"
    AutoLoginStage.EnteringPortal -> "正在打开智慧校园门户…"
    AutoLoginStage.EnteringJwglxt -> "正在进入本科教务系统…"
    else -> "自动登录中…"
}

/**
 * 判断 URL 是否为经过 WebVPN 反向代理的校内地址（支持 /http/webvpn 与 /https/webvpn）。
 */
internal fun isWebVpnProxiedUrl(url: String): Boolean =
    url.contains("webvpn", ignoreCase = true) &&
        (url.contains("/http/webvpn", ignoreCase = true) ||
            url.contains("/https/webvpn", ignoreCase = true))

/**
 * 判断 URL 是否已经通过 WebVPN 进入教务系统核心路径。
 */
internal fun isJwglxtWebVpnUrl(url: String): Boolean {
    if (!isWebVpnProxiedUrl(url)) return false
    val pathWithoutQuery = url
        .substringAfter("://", url)
        .substringAfter("/", "")
        .substringBefore("?")
        .substringBefore("#")
    return JWGLXT_PATH_MARKERS.any { marker ->
        pathWithoutQuery.contains(marker, ignoreCase = true)
    }
}

/**
 * 提取并折叠 WebVPN URL 中的超长编码主机段，便于状态栏展示简短路径。
 */
internal fun formatShortWebVpnPath(url: String): String {
    if (url.isBlank()) return "/"
    val withoutScheme = url.substringAfter("://", url)
    val slashIndex = withoutScheme.indexOf('/')
    val rawPath = if (slashIndex >= 0) {
        withoutScheme.substring(slashIndex).substringBefore("#")
    } else {
        "/"
    }
    val prefix = listOf("/https/webvpn", "/http/webvpn").firstOrNull {
        rawPath.contains(it, ignoreCase = true)
    }
    if (prefix != null) {
        val webVpnIdx = rawPath.indexOf(prefix, ignoreCase = true)
        val afterPrefix = rawPath.substring(webVpnIdx + prefix.length)
        val nextSlash = afterPrefix.indexOf('/')
        if (nextSlash >= 0) {
            return rawPath.substring(webVpnIdx, webVpnIdx + prefix.length) + "…" + afterPrefix.substring(nextSlash)
        }
    }
    return rawPath.ifBlank { "/" }
}
