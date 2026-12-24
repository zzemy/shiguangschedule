package top.zzemy.youke.ui.exam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import top.zzemy.youke.data.api.ai.AiClientException
import top.zzemy.youke.data.api.ai.AiGradeAnalysisService
import top.zzemy.youke.data.api.exam.ExamArrangementChange
import top.zzemy.youke.data.api.exam.ExamDiff
import top.zzemy.youke.data.api.exam.ExamImportItem
import top.zzemy.youke.data.api.exam.ExamMatchState
import top.zzemy.youke.data.api.exam.ExamMatcher
import top.zzemy.youke.data.api.exam.ExamSyncException
import top.zzemy.youke.data.api.exam.GradeItem
import top.zzemy.youke.data.api.exam.GradeSemesterResult
import top.zzemy.youke.data.api.exam.JwglxtClassroom
import top.zzemy.youke.data.api.exam.JwglxtClassroomQuery
import top.zzemy.youke.data.api.exam.JwglxtClient
import top.zzemy.youke.data.api.exam.JwglxtSchedule
import top.zzemy.youke.data.api.exam.NjuptJwcExamClient
import top.zzemy.youke.data.api.exam.WebVpnSessionExpiredException
import top.zzemy.youke.data.api.exam.classroomFavoriteKey
import top.zzemy.youke.data.api.exam.computeExamDiff
import top.zzemy.youke.data.api.exam.computeGradeDiff
import top.zzemy.youke.data.api.exam.detectExamArrangementChanges
import top.zzemy.youke.data.api.exam.filterClassrooms
import top.zzemy.youke.data.api.exam.semesterSortPair
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.ScheduleGridStyle
import top.zzemy.youke.data.nlp.AiGradeAnalysisPromptBuilder
import top.zzemy.youke.data.repository.AiConfigRepository
import top.zzemy.youke.data.repository.AppSettingsRepository
import top.zzemy.youke.data.repository.CourseTableRepository
import top.zzemy.youke.data.repository.ExamChangeSnapshotRepository
import top.zzemy.youke.data.repository.GradeCacheSnapshot
import top.zzemy.youke.data.repository.JwglxtClassroomRepository
import top.zzemy.youke.data.repository.JwglxtFallbackResult
import top.zzemy.youke.data.repository.JwglxtGradeRepository
import top.zzemy.youke.data.repository.JwglxtSession
import top.zzemy.youke.data.repository.JwglxtSessionRepository
import top.zzemy.youke.data.repository.ScheduleEventRepository
import top.zzemy.youke.data.repository.StyleSettingsRepository
import top.zzemy.youke.data.repository.TimeScheduleRepository
import top.zzemy.youke.data.repository.WebVpnCredentialRepository
import top.zzemy.youke.data.repository.WebVpnSession
import top.zzemy.youke.tool.PlatformExamChangeNotifier
import top.zzemy.youke.ui.today.AiAvailabilityState
import top.zzemy.youke.ui.jwglxt.SilentWebVpnLoginResult
import top.zzemy.youke.ui.jwglxt.WebVpnBridgeMessage
import top.zzemy.youke.ui.jwglxt.extractWebVpnBasePath
import top.zzemy.youke.ui.jwglxt.extractWebVpnBaseUrl
import top.zzemy.youke.ui.jwglxt.performSilentWebVpnLogin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.koin.core.annotation.KoinViewModel
import kotlin.time.Clock
import kotlin.uuid.Uuid

/**
 * 独立「考试」一级页面的 ViewModel。
 *
 * 负责班级代码读写、南邮教务处直连考试同步、6 小时节流增量检查、
 * 课表课程匹配、去重导入以及已导入考试列表的管理与删除。
 */
@KoinViewModel
class ExamCenterViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository,
    private val scheduleEventRepository: ScheduleEventRepository,
    private val timeScheduleRepository: TimeScheduleRepository,
    private val njuptJwcExamClient: NjuptJwcExamClient,
    private val jwglxtClient: JwglxtClient,
    private val jwglxtClassroomRepository: JwglxtClassroomRepository,
    private val jwglxtGradeRepository: JwglxtGradeRepository,
    private val jwglxtSessionRepository: JwglxtSessionRepository,
    private val examChangeSnapshotRepository: ExamChangeSnapshotRepository,
    private val webVpnCredentialRepository: WebVpnCredentialRepository,
    private val styleSettingsRepository: StyleSettingsRepository,
    private val aiConfigRepository: AiConfigRepository,
    private val aiGradeAnalysisService: AiGradeAnalysisService
) : ViewModel() {

    companion object {
        const val DEFAULT_NJUPT_CLASS_CODE = "B000000"
        const val DATA_SOURCE_PERSONAL = "personal"
        const val DATA_SOURCE_PUBLIC = "public"
        private const val ALL_EXAMS_SNAPSHOT_KEY = "__ALL__"
        private const val PERSONAL_EXAMS_SNAPSHOT_KEY = "__JWGLXT_PERSONAL__"
        private const val EXAM_SOURCE_JWC = "教务处"
        private const val EXAM_SOURCE_JWGLXT = "教务系统"
        private const val EXAM_CHECK_INTERVAL_MILLIS = 6L * 60L * 60L * 1000L
        private const val SCHEDULE_CACHE_TTL_MILLIS = 30L * 60L * 1000L
        const val SCHEDULE_SEMESTER_COUNT = 8
    }

    /** 上次使用的南邮考试同步班级代码；未保存过时留空，不默认填入。 */
    val njuptExamClassCode: StateFlow<String> = appSettingsRepository.getNjuptExamClassCode()
        .map { savedCode -> savedCode.trim().takeUnless { it == DEFAULT_NJUPT_CLASS_CODE } ?: "" }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            ""
        )

    private val _syncState = MutableStateFlow(
        ExamCenterSyncUiState(
            jwglxtLoggedIn = jwglxtClient.isLoggedIn(),
            jwglxtSessionSource = jwglxtClient.getSessionSource(),
            dataSourceMode = if (jwglxtClient.isLoggedIn()) DATA_SOURCE_PERSONAL else DATA_SOURCE_PUBLIC,
            source = if (jwglxtClient.isLoggedIn()) EXAM_SOURCE_JWGLXT else EXAM_SOURCE_JWC,
            tableHasClassColumn = !jwglxtClient.isLoggedIn()
        )
    )
    val syncState: StateFlow<ExamCenterSyncUiState> = _syncState.asStateFlow()

    /** 当前课表今天及之后已导入的考试列表。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    val importedExams: StateFlow<List<ScheduleEvent>> = appSettingsRepository.getAppSettings()
        .flatMapLatest { settings ->
            val tableId = settings.currentCourseTableId
            if (tableId.isBlank()) {
                flowOf(emptyList())
            } else {
                val today = Clock.System.now()
                    .toLocalDateTime(TimeZone.currentSystemDefault())
                    .date
                    .toString()
                scheduleEventRepository.getUpcomingExamsFlow(tableId, today)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 当前本地课表对应的教学周次；无法确定时为 null。 */
    val currentTeachingWeek: StateFlow<Int?> = appSettingsRepository.calculateCurrentWeekFromDb()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 全局课表样式配置，随「设置 → 课表样式」实时更新。 */
    val gridStyle: StateFlow<ScheduleGridStyle> = styleSettingsRepository.styleFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScheduleGridStyle())

    /** 当前本地课表今天生效的节次作息列表。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    val effectiveTimeSlots: StateFlow<List<TimeSlot>> = appSettingsRepository.getAppSettings()
        .flatMapLatest { settings ->
            val tableId = settings.currentCourseTableId
            if (tableId.isBlank()) {
                flowOf(emptyList())
            } else {
                val today = Clock.System.now()
                    .toLocalDateTime(TimeZone.currentSystemDefault())
                    .date
                timeScheduleRepository.observeEffectiveTimeSlots(tableId, today)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** AI 服务可用性与隐私确认状态。 */
    val aiAvailability: StateFlow<AiAvailabilityState> = aiConfigRepository.snapshotFlow
        .map { snapshot ->
            AiAvailabilityState(
                isEnabled = snapshot.config.enabled,
                isConfigured = snapshot.config.isConfigured && !snapshot.decryptionError,
                isReady = snapshot.config.isReady && !snapshot.decryptionError,
                decryptionError = snapshot.decryptionError,
                privacyAcknowledged = snapshot.privacyAcknowledged,
                modelName = snapshot.config.model
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiAvailabilityState())

    private val _gradeAnalysisState = MutableStateFlow(GradeAnalysisUiState())
    val gradeAnalysisState: StateFlow<GradeAnalysisUiState> = _gradeAnalysisState.asStateFlow()

    private var syncJob: Job? = null
    private var gradeJob: Job? = null
    private var gradeAnalysisJob: Job? = null
    private var scheduleJob: Job? = null
    private var classroomJob: Job? = null
    private var silentWebVpnJob: Job? = null
    private var loadedClassroomCampusId: String? = null
    private val scheduleCacheBySemester = mutableMapOf<Pair<String, String>, Pair<JwglxtSchedule, Long>>()

    // 启动初始化时从持久化存储恢复教务会话与待展示变更，使重启 App 后保持登录态
    private val initialRestoreJob: Job = viewModelScope.launch {
        val restored = runCatching { jwglxtClient.restoreSession() }.getOrDefault(false)
        val validWebVpn = runCatching { jwglxtSessionRepository.loadValidWebVpnSession() }.getOrNull()
        val savedStudentId = runCatching { jwglxtSessionRepository.loadStudentId() }.getOrNull()
        val hasSavedWebVpnCredential = runCatching {
            webVpnCredentialRepository.load() != null
        }.getOrDefault(false)
        val pendingChanges = runCatching { examChangeSnapshotRepository.loadPendingChanges() }
            .getOrDefault(emptyList())

        val isDirect = jwglxtClient.hasDirectSession()
        val effectiveLoggedIn = restored || validWebVpn != null
        val effectiveSource = when {
            isDirect -> JwglxtSession.SOURCE_DIRECT
            validWebVpn != null -> JwglxtSession.SOURCE_WEBVPN
            else -> jwglxtClient.getSessionSource()
        }

        _syncState.value = _syncState.value.copy(
            jwglxtLoggedIn = effectiveLoggedIn,
            jwglxtSessionSource = effectiveSource,
            dataSourceMode = if (effectiveLoggedIn) DATA_SOURCE_PERSONAL else DATA_SOURCE_PUBLIC,
            source = if (effectiveLoggedIn) EXAM_SOURCE_JWGLXT else EXAM_SOURCE_JWC,
            tableHasClassColumn = !effectiveLoggedIn,
            savedStudentId = savedStudentId,
            pendingExamChanges = pendingChanges,
            hasSavedWebVpnCredential = hasSavedWebVpnCredential,
            silentWebVpnAutoAttempted = if (effectiveLoggedIn) false else _syncState.value.silentWebVpnAutoAttempted
        )
        maybeStartSilentWebVpnLogin()
    }

    init {
        viewModelScope.launch {
            refreshSavedWebVpnCredential()
        }
        viewModelScope.launch {
            appSettingsRepository.getFavoriteClassroomIds().collect { favoriteIds ->
                val current = _syncState.value
                val filtered = if (current.allCampusClassrooms.isNotEmpty()) {
                    filterClassrooms(
                        classrooms = current.allCampusClassrooms,
                        query = current.classroomQuery,
                        onlyBorrowable = current.classroomOnlyBorrowable,
                        onlyFavorites = current.classroomOnlyFavorites,
                        favoriteIds = favoriteIds
                    )
                } else {
                    current.classrooms
                }
                _syncState.value = current.copy(
                    favoriteClassroomIds = favoriteIds,
                    classrooms = filtered
                )
            }
        }
    }

    /**
     * 切换考试列表是否只显示当前课表匹配到的课程。
     *
     * 新表无班级列且课表已加载时，强制保持「只看我的课」，避免渲染全校上千条无关考试。
     */
    fun setShowOnlyMyCourses(enabled: Boolean) {
        val currentState = _syncState.value
        val effective = if (!currentState.tableHasClassColumn && currentState.myCoursesLoaded) {
            true
        } else {
            enabled
        }
        _syncState.value = currentState.copy(showOnlyMyCourses = effective)
    }

    /**
     * 登录正方教务系统，成功后自动同步个人考试安排。
     *
     * 注意：密码仅在内存参数中用于当次 RSA 加密提交，禁止落盘或输出日志。
     */
    fun loginJwglxt(studentId: String, password: String) {
        initialRestoreJob.cancel()
        silentWebVpnJob?.cancel()
        syncJob?.cancel()
        gradeJob?.cancel()
        scheduleJob?.cancel()
        classroomJob?.cancel()
        syncJob = viewModelScope.launch {
            _syncState.value = _syncState.value.copy(
                jwglxtBusy = true,
                jwglxtError = null,
                errorMessage = null,
                importMessage = null,
                syncStatusMessage = null,
                silentWebVpnLoggingIn = false,
                silentWebVpnError = null,
                silentWebVpnAutoAttempted = false
            )
            try {
                jwglxtClient.login(studentId, password)
                val trimmedId = studentId.trim()
                _syncState.value = _syncState.value.copy(
                    jwglxtLoggedIn = true,
                    jwglxtBusy = false,
                    jwglxtError = null,
                    jwglxtSessionSource = JwglxtSession.SOURCE_DIRECT,
                    dataSourceMode = DATA_SOURCE_PERSONAL,
                    savedStudentId = trimmedId.takeIf { it.isNotEmpty() } ?: _syncState.value.savedStudentId,
                    needsWebVpnLoginPrompt = false,
                    silentWebVpnLoggingIn = false,
                    silentWebVpnError = null,
                    silentWebVpnAutoAttempted = false
                )
                syncPersonalExams()
                loadSchedule(silentErrors = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = (e as? ExamSyncException)?.message
                    ?: e.message?.takeIf { it.isNotBlank() }
                    ?: "登录失败，请检查账号密码或网络连接后重试"
                _syncState.value = _syncState.value.copy(
                    jwglxtLoggedIn = false,
                    jwglxtBusy = false,
                    jwglxtError = msg,
                    jwglxtSessionSource = JwglxtSession.SOURCE_DIRECT,
                    dataSourceMode = DATA_SOURCE_PUBLIC,
                    needsWebVpnLoginPrompt = isVpnOrNetworkFailure(msg)
                )
                maybeStartSilentWebVpnLogin()
            }
        }
    }

    /**
     * 退出教务系统登录，清空当前考试列表与登录状态。
     */
    fun logoutJwglxt() {
        initialRestoreJob.cancel()
        silentWebVpnJob?.cancel()
        syncJob?.cancel()
        gradeJob?.cancel()
        gradeAnalysisJob?.cancel()
        _gradeAnalysisState.value = GradeAnalysisUiState()
        scheduleJob?.cancel()
        classroomJob?.cancel()
        _syncState.value = _syncState.value.copy(
            isQuerying = false,
            hasQueried = false,
            exams = emptyList(),
            examsBatchId = _syncState.value.examsBatchId + 1L,
            errorMessage = null,
            source = EXAM_SOURCE_JWC,
            lastCheckedAt = null,
            diff = null,
            importMessage = null,
            showOnlyMyCourses = true,
            myCoursesLoaded = false,
            tableHasClassColumn = true,
            jwglxtLoggedIn = false,
            jwglxtBusy = false,
            jwglxtError = null,
            jwglxtSessionSource = JwglxtSession.SOURCE_DIRECT,
            dataSourceMode = DATA_SOURCE_PUBLIC,
            grades = emptyList(),
            gradesLoading = false,
            gradesError = null,
            gradesFetchedAt = null,
            gradeSemesterResults = emptyList(),
            missingGradeSemesters = emptyList(),
            newGradeCount = 0,
            schedule = null,
            scheduleLoading = false,
            scheduleError = null,
            scheduleFetchedAt = null,
            scheduleImporting = false,
            scheduleImported = false,
            scheduleImportMessage = null,
            selectedScheduleSemester = defaultCurrentScheduleSemester(),
            availableScheduleSemesters = defaultAvailableScheduleSemesters(),
            classrooms = emptyList(),
            allCampusClassrooms = emptyList(),
            classroomsLoading = false,
            classroomsError = null,
            classroomQuery = JwglxtClassroomQuery(),
            classroomOnlyBorrowable = false,
            classroomOnlyFavorites = false,
            classroomsFetchedAt = null,
            syncStatusMessage = null,
            savedStudentId = null,
            pendingExamChanges = emptyList(),
            needsWebVpnLoginPrompt = false,
            silentWebVpnAutoAttempted = false,
            silentWebVpnLoggingIn = false,
            silentWebVpnError = null
        )
        loadedClassroomCampusId = null
        scheduleCacheBySemester.clear()
        syncJob = viewModelScope.launch {
            jwglxtClient.logout()
            jwglxtClassroomRepository.clearCache()
            jwglxtGradeRepository.clear()
            examChangeSnapshotRepository.clear()
            val hasSaved = runCatching { webVpnCredentialRepository.load() != null }
                .getOrDefault(false)
            _syncState.value = _syncState.value.copy(hasSavedWebVpnCredential = hasSaved)
        }
    }

    /**
     * 刷新本地是否已保存 WebVPN 自动登录凭据的状态。
     */
    fun refreshSavedWebVpnCredential() {
        viewModelScope.launch {
            val hasSaved = runCatching { webVpnCredentialRepository.load() != null }
                .getOrDefault(false)
            if (_syncState.value.hasSavedWebVpnCredential != hasSaved) {
                _syncState.value = _syncState.value.copy(hasSavedWebVpnCredential = hasSaved)
            }
            if (hasSaved) {
                maybeStartSilentWebVpnLogin()
            }
        }
    }

    /**
     * 当需要 WebVPN 登录且本地已保存加密凭据时，在后台静默完成一次 WebVPN 登录，
     * 成功后直接写入会话并刷新个人考试、成绩与课表，不跳转占用前台页面。
     */
    fun maybeStartSilentWebVpnLogin() {
        val current = _syncState.value
        if (!current.needsWebVpnLoginPrompt ||
            current.jwglxtLoggedIn ||
            current.jwglxtBusy ||
            !current.hasSavedWebVpnCredential ||
            current.silentWebVpnAutoAttempted ||
            current.silentWebVpnLoggingIn ||
            silentWebVpnJob?.isActive == true
        ) {
            return
        }

        _syncState.value = current.copy(
            silentWebVpnLoggingIn = true,
            silentWebVpnError = null,
            silentWebVpnAutoAttempted = true
        )

        silentWebVpnJob = viewModelScope.launch {
            try {
                val credential = runCatching { webVpnCredentialRepository.load() }.getOrNull()
                if (credential == null || credential.studentId.isBlank() || credential.password.isEmpty()) {
                    _syncState.value = _syncState.value.copy(
                        hasSavedWebVpnCredential = false,
                        silentWebVpnLoggingIn = false,
                        silentWebVpnError = null
                    )
                    return@launch
                }

                when (val result = performSilentWebVpnLogin(credential.studentId, credential.password)) {
                    is SilentWebVpnLoginResult.Success -> {
                        val nowMillis = Clock.System.now().toEpochMilliseconds()
                        val basePath = extractWebVpnBasePath(result.baseUrl)
                            ?: result.baseUrl.trim().trimEnd('/')
                        val fullBaseUrl = extractWebVpnBaseUrl(result.baseUrl)
                            ?: JwglxtClient.buildWebVpnUrl(basePath, "").trimEnd('/')

                        withContext(NonCancellable) {
                            runCatching {
                                jwglxtSessionRepository.saveWebVpnSession(
                                    WebVpnSession(
                                        baseUrl = basePath,
                                        cookie = result.cookies.trim(),
                                        savedAt = nowMillis
                                    )
                                )
                            }
                            runCatching {
                                jwglxtClient.applyWebVpnSession(
                                    rawCookies = result.cookies,
                                    webVpnBaseUrl = fullBaseUrl,
                                    studentId = credential.studentId
                                )
                            }
                            runCatching {
                                jwglxtSessionRepository.saveStudentId(credential.studentId)
                            }
                        }

                        val trimmedId = credential.studentId.trim()
                        _syncState.value = _syncState.value.copy(
                            jwglxtLoggedIn = true,
                            jwglxtBusy = false,
                            jwglxtError = null,
                            jwglxtSessionSource = JwglxtSession.SOURCE_WEBVPN,
                            dataSourceMode = DATA_SOURCE_PERSONAL,
                            source = EXAM_SOURCE_JWGLXT,
                            tableHasClassColumn = false,
                            savedStudentId = trimmedId.takeIf { it.isNotEmpty() }
                                ?: _syncState.value.savedStudentId,
                            needsWebVpnLoginPrompt = false,
                            silentWebVpnLoggingIn = false,
                            silentWebVpnError = null,
                            silentWebVpnAutoAttempted = true
                        )

                        refreshPersonalExams(resetSilentRetry = false)
                        loadGrades(force = true, resetSilentRetry = false)
                        loadSchedule(force = true, silentErrors = true, resetSilentRetry = false)
                    }

                    is SilentWebVpnLoginResult.Failure -> {
                        _syncState.value = _syncState.value.copy(
                            silentWebVpnLoggingIn = false,
                            silentWebVpnError = result.message,
                            silentWebVpnAutoAttempted = true,
                            needsWebVpnLoginPrompt = true
                        )
                    }
                }
            } catch (e: CancellationException) {
                _syncState.value = _syncState.value.copy(silentWebVpnLoggingIn = false)
                throw e
            } catch (e: Exception) {
                val msg = extractErrorMessage(e, "后台静默登录失败，请手动通过 WebVPN 登录")
                _syncState.value = _syncState.value.copy(
                    silentWebVpnLoggingIn = false,
                    silentWebVpnError = msg,
                    silentWebVpnAutoAttempted = true,
                    needsWebVpnLoginPrompt = true
                )
            }
        }
    }

    /**
     * 标记本轮未登录周期已自动发起过静默 WebVPN 登录。
     */
    fun markSilentWebVpnAutoAttempted() {
        if (!_syncState.value.silentWebVpnAutoAttempted) {
            _syncState.value = _syncState.value.copy(silentWebVpnAutoAttempted = true)
        }
    }

    /**
     * 重置静默 WebVPN 自动登录标记，允许下次需要时再次自动发起。
     */
    fun resetSilentWebVpnAutoAttempt() {
        if (_syncState.value.silentWebVpnAutoAttempted) {
            _syncState.value = _syncState.value.copy(silentWebVpnAutoAttempted = false)
        }
    }

    /**
     * 关闭考试安排变更提示条，并清除未读变更记录。
     */
    fun dismissExamChanges() {
        _syncState.value = _syncState.value.copy(pendingExamChanges = emptyList())
        viewModelScope.launch {
            examChangeSnapshotRepository.dismissPendingChanges()
        }
    }

    /**
     * 清除一次性同步状态提示（如 Snackbar 消费后）。
     */
    fun clearSyncStatusMessage() {
        if (_syncState.value.syncStatusMessage != null) {
            _syncState.value = _syncState.value.copy(syncStatusMessage = null)
        }
    }

    /**
     * 解析并应用从 WebVPN 内嵌 WebView 会话抓取回传的个人考试与成绩数据，同时保存 WebVPN 会话 Cookie。
     */
    suspend fun applyWebVpnSync(
        examMessage: WebVpnBridgeMessage?,
        gradeMessages: List<WebVpnBridgeMessage>,
        currentUrl: String,
        cookies: String?,
        studentId: String
    ): Result<Unit> {
        initialRestoreJob.cancel()
        silentWebVpnJob?.cancel()
        syncJob?.cancel()
        gradeJob?.cancel()
        scheduleJob?.cancel()
        classroomJob?.cancel()

        var sessionInvalid = false
        var examError: String? = null
        var examParsed: List<ExamImportItem>? = null

        if (examMessage == null) {
            examError = "未收到考试数据响应"
        } else if (!examMessage.ok) {
            examError = examMessage.body
                .takeIf { it.isNotBlank() && !it.trimStart().startsWith("<") }
                ?: "读取个人考试失败，请确认已在页面登录教务系统"
        } else if (jwglxtClient.isSessionInvalidBody(examMessage.body)) {
            sessionInvalid = true
            examError = "教务系统会话已失效或尚未登录，请在页面确认后重试"
        } else {
            try {
                examParsed = withContext(Dispatchers.Default) {
                    jwglxtClient.parseExamsJson(examMessage.body)
                }
            } catch (e: ExamSyncException) {
                examError = e.message ?: "考试数据格式异常"
            }
        }

        val parsedGrades = mutableListOf<GradeItem>()
        val gradeErrors = mutableListOf<String>()
        val gradeSemesterResults = mutableListOf<GradeSemesterResult>()
        var gradeSuccessCount = 0

        for (msg in gradeMessages) {
            val semesterLabel = JwglxtClient.formatSemesterLabel(msg.xnm, msg.xqm)
            if (!msg.ok) {
                val err = msg.body
                    .takeIf { it.isNotBlank() && !it.trimStart().startsWith("<") }
                    ?: "读取成绩失败（${msg.xnm}-${msg.xqm}）"
                gradeErrors += err
                gradeSemesterResults += GradeSemesterResult(
                    xnm = msg.xnm,
                    xqm = msg.xqm,
                    label = semesterLabel,
                    count = 0,
                    error = err
                )
            } else if (jwglxtClient.isSessionInvalidBody(msg.body)) {
                sessionInvalid = true
                val err = "教务系统会话已失效或尚未登录"
                gradeErrors += err
                gradeSemesterResults += GradeSemesterResult(
                    xnm = msg.xnm,
                    xqm = msg.xqm,
                    label = semesterLabel,
                    count = 0,
                    error = err
                )
            } else {
                try {
                    val items = withContext(Dispatchers.Default) {
                        jwglxtClient.parseGradesJson(msg.body, queryXnm = msg.xnm, queryXqm = msg.xqm)
                    }
                    parsedGrades += items
                    gradeSuccessCount++
                    gradeSemesterResults += GradeSemesterResult(
                        xnm = msg.xnm,
                        xqm = msg.xqm,
                        label = semesterLabel,
                        count = items.size,
                        error = null
                    )
                } catch (e: ExamSyncException) {
                    val err = e.message ?: "成绩数据格式异常"
                    gradeErrors += err
                    gradeSemesterResults += GradeSemesterResult(
                        xnm = msg.xnm,
                        xqm = msg.xqm,
                        label = semesterLabel,
                        count = 0,
                        error = err
                    )
                }
            }
        }

        if (sessionInvalid && (examParsed == null || gradeSuccessCount == 0)) {
            return Result.failure(
                WebVpnSessionExpiredException(
                    examError ?: gradeErrors.firstOrNull() ?: "WebVPN 会话已失效，请重新登录"
                )
            )
        }
        if (examParsed == null) {
            return Result.failure(
                ExamSyncException(examError ?: "未能读取到个人考试安排")
            )
        }
        if (gradeMessages.isNotEmpty() && gradeSuccessCount == 0) {
            return Result.failure(
                ExamSyncException(gradeErrors.firstOrNull() ?: "未能读取到个人成绩")
            )
        }

        val nowMillis = Clock.System.now().toEpochMilliseconds()
        val mergedExams = withContext(Dispatchers.Default) {
            mergeSameSlot(examParsed)
        }
        val mergedGrades = if (gradeSuccessCount > 0) {
            withContext(Dispatchers.Default) {
                parsedGrades
                    .distinctBy { item ->
                        val code = item.courseCode?.trim()?.takeIf { it.isNotEmpty() } ?: item.courseName.trim()
                        "${item.semesterKey}|$code|${item.score.orEmpty()}"
                    }
                    .sortedWith(
                        compareByDescending<GradeItem> {
                            semesterSortPair(it.academicYear, it.semester, it.semesterKey).first
                        }.thenByDescending {
                            semesterSortPair(it.academicYear, it.semester, it.semesterKey).second
                        }.thenByDescending { it.semesterKey }
                            .thenBy { it.courseName }
                    )
            }
        } else {
            null
        }

        val (examDiff, gradeDiff, detectedChanges) = withContext(NonCancellable) {
            val webVpnBasePath = extractWebVpnBasePath(currentUrl)
            val webVpnBaseUrl = extractWebVpnBaseUrl(currentUrl).orEmpty()
            if (!cookies.isNullOrBlank() && webVpnBaseUrl.isNotBlank()) {
                runCatching {
                    jwglxtClient.applyWebVpnSession(
                        rawCookies = cookies,
                        webVpnBaseUrl = webVpnBaseUrl,
                        studentId = studentId
                    )
                }
            }
            if (!cookies.isNullOrBlank() && !webVpnBasePath.isNullOrBlank()) {
                runCatching {
                    jwglxtSessionRepository.saveWebVpnSession(
                        WebVpnSession(
                            baseUrl = webVpnBasePath,
                            cookie = cookies.trim(),
                            savedAt = nowMillis
                        )
                    )
                }
            }

            val previousExamSnapshot = appSettingsRepository.getNjuptExamSnapshot(PERSONAL_EXAMS_SNAPSHOT_KEY)
            val computedExamDiff = withContext(Dispatchers.Default) {
                previousExamSnapshot?.let { computeExamDiff(it, mergedExams) }
            }
            appSettingsRepository.saveNjuptExamSnapshot(PERSONAL_EXAMS_SNAPSHOT_KEY, mergedExams)
            appSettingsRepository.saveNjuptExamLastCheckedAt(nowMillis)
            appSettingsRepository.saveNjuptExamSource(EXAM_SOURCE_JWGLXT)

            val prevChangeSnapshot = examChangeSnapshotRepository.loadSnapshot(PERSONAL_EXAMS_SNAPSHOT_KEY)
            val arrangementChanges = if (prevChangeSnapshot != null) {
                withContext(Dispatchers.Default) {
                    detectExamArrangementChanges(prevChangeSnapshot, mergedExams)
                }
            } else {
                emptyList()
            }
            examChangeSnapshotRepository.saveSnapshot(PERSONAL_EXAMS_SNAPSHOT_KEY, mergedExams)
            if (arrangementChanges.isNotEmpty()) {
                examChangeSnapshotRepository.savePendingChanges(arrangementChanges)
            }

            val computedGradeDiff = if (mergedGrades != null) {
                val previousGradeCache = jwglxtGradeRepository.load()
                val diff = previousGradeCache?.let {
                    withContext(Dispatchers.Default) {
                        computeGradeDiff(it.grades, mergedGrades)
                    }
                }
                jwglxtGradeRepository.save(mergedGrades, nowMillis, gradeSemesterResults)
                diff
            } else {
                null
            }
            Triple(computedExamDiff, computedGradeDiff, arrangementChanges)
        }

        if (detectedChanges.isNotEmpty()) {
            PlatformExamChangeNotifier.notifyExamChanges(detectedChanges)
        }

        val resolvedStudentId = studentId.trim().takeIf { it.isNotEmpty() }
            ?: runCatching { jwglxtSessionRepository.loadStudentId() }.getOrNull()
            ?: _syncState.value.savedStudentId
        val hasSavedCredential = runCatching { webVpnCredentialRepository.load() != null }
            .getOrDefault(_syncState.value.hasSavedWebVpnCredential)

        _syncState.value = _syncState.value.copy(
            isQuerying = false,
            hasQueried = true,
            exams = mergedExams,
            examsBatchId = _syncState.value.examsBatchId + 1L,
            errorMessage = null,
            source = EXAM_SOURCE_JWGLXT,
            lastCheckedAt = nowMillis,
            diff = examDiff,
            importMessage = null,
            tableHasClassColumn = false,
            jwglxtLoggedIn = true,
            jwglxtBusy = false,
            jwglxtError = null,
            jwglxtSessionSource = JwglxtSession.SOURCE_WEBVPN,
            dataSourceMode = DATA_SOURCE_PERSONAL,
            grades = mergedGrades ?: _syncState.value.grades,
            gradesLoading = false,
            gradesError = null,
            gradesFetchedAt = if (mergedGrades != null) nowMillis else _syncState.value.gradesFetchedAt,
            gradeSemesterResults = if (gradeMessages.isNotEmpty()) gradeSemesterResults else _syncState.value.gradeSemesterResults,
            missingGradeSemesters = if (gradeMessages.isNotEmpty()) {
                gradeSemesterResults.filter { it.error != null }
            } else {
                _syncState.value.missingGradeSemesters
            },
            newGradeCount = gradeDiff?.added?.size ?: _syncState.value.newGradeCount,
            syncStatusMessage = "已通过 WebVPN 同步",
            savedStudentId = resolvedStudentId,
            pendingExamChanges = if (detectedChanges.isNotEmpty()) detectedChanges else _syncState.value.pendingExamChanges,
            needsWebVpnLoginPrompt = false,
            hasSavedWebVpnCredential = hasSavedCredential,
            silentWebVpnAutoAttempted = false,
            silentWebVpnLoggingIn = false,
            silentWebVpnError = null
        )
        if (_syncState.value.schedule == null) {
            loadSchedule(silentErrors = true)
        }
        return Result.success(Unit)
    }

    /**
     * 加载教务系统最近学期的个人成绩并计算学业概览与出分增量。
     *
     * 仅在已登录状态下执行；默认 4 小时内命中本地缓存则不发起网络请求，
     * 传入 `force = true` 时强制刷新最新成绩并写入缓存。
     */
    fun loadGrades(force: Boolean = false, resetSilentRetry: Boolean = true) {
        if (!force && gradeJob?.isActive == true) return
        if (force) {
            gradeJob?.cancel()
            if (resetSilentRetry) {
                resetSilentWebVpnAutoAttempt()
            }
        }

        gradeJob = viewModelScope.launch {
            initialRestoreJob.join()
            if (!hasAnyJwglxtSession()) return@launch

            val cached = jwglxtGradeRepository.load()
            val nowMillis = Clock.System.now().toEpochMilliseconds()

            if (cached != null && _syncState.value.grades.isEmpty()) {
                _syncState.value = _syncState.value.copy(
                    grades = cached.grades,
                    gradesFetchedAt = cached.fetchedAt,
                    gradeSemesterResults = cached.semesterResults,
                    missingGradeSemesters = cached.semesterResults.filter { it.error != null }
                )
            }

            if (!force &&
                cached != null &&
                cached.isFresh(nowMillis) &&
                cached.version >= GradeCacheSnapshot.CURRENT_VERSION
            ) {
                _syncState.value = _syncState.value.copy(
                    grades = cached.grades,
                    gradesLoading = false,
                    gradesError = null,
                    gradesFetchedAt = cached.fetchedAt,
                    gradeSemesterResults = cached.semesterResults,
                    missingGradeSemesters = cached.semesterResults.filter { it.error != null }
                )
                return@launch
            }

            _syncState.value = _syncState.value.copy(
                gradesLoading = true,
                gradesError = null
            )

            try {
                val fetched = executeWithWebVpnFallback(
                    directCall = {
                        jwglxtClient.fetchRecentGradesDetailed(
                            semesterCount = JwglxtClient.DEFAULT_GRADE_SEMESTER_COUNT
                        )
                    },
                    webVpnCall = { vpnSession ->
                        jwglxtClient.fetchRecentGradesDetailed(
                            semesterCount = JwglxtClient.DEFAULT_GRADE_SEMESTER_COUNT,
                            webVpnSession = vpnSession
                        )
                    }
                )
                val (freshGrades, semesterResults) = fetched.value
                val missingSemesters = semesterResults.filter { it.error != null }
                if (semesterResults.isNotEmpty() && missingSemesters.size == semesterResults.size) {
                    val message = missingSemesters.firstNotNullOfOrNull { it.error }
                        ?: "获取成绩失败，请检查网络连接后重试"
                    _syncState.value = _syncState.value.copy(
                        gradesLoading = false,
                        gradesError = message,
                        gradeSemesterResults = semesterResults,
                        missingGradeSemesters = missingSemesters,
                        needsWebVpnLoginPrompt = isVpnOrNetworkFailure(message)
                    )
                    maybeStartSilentWebVpnLogin()
                    return@launch
                }

                val fetchedAt = Clock.System.now().toEpochMilliseconds()
                val diff = cached?.let {
                    withContext(Dispatchers.Default) {
                        computeGradeDiff(it.grades, freshGrades)
                    }
                }
                jwglxtGradeRepository.save(freshGrades, fetchedAt, semesterResults)

                _syncState.value = _syncState.value.copy(
                    grades = freshGrades,
                    gradesLoading = false,
                    gradesError = null,
                    gradesFetchedAt = fetchedAt,
                    gradeSemesterResults = semesterResults,
                    missingGradeSemesters = missingSemesters,
                    newGradeCount = diff?.added?.size ?: 0,
                    jwglxtLoggedIn = true,
                    jwglxtError = null,
                    jwglxtSessionSource = if (fetched.usedWebVpn) JwglxtSession.SOURCE_WEBVPN else jwglxtClient.getSessionSource(),
                    needsWebVpnLoginPrompt = false,
                    silentWebVpnAutoAttempted = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val stillLoggedIn = hasAnyJwglxtSession() && e !is WebVpnSessionExpiredException
                val message = extractErrorMessage(e, "获取成绩失败，请检查网络连接后重试")

                if (!stillLoggedIn) {
                    _syncState.value = _syncState.value.copy(
                        gradesLoading = false,
                        gradesError = null,
                        jwglxtLoggedIn = false,
                        jwglxtBusy = false,
                        jwglxtError = message,
                        jwglxtSessionSource = JwglxtSession.SOURCE_DIRECT,
                        dataSourceMode = DATA_SOURCE_PUBLIC,
                        needsWebVpnLoginPrompt = true
                    )
                } else {
                    _syncState.value = _syncState.value.copy(
                        gradesLoading = false,
                        gradesError = message,
                        needsWebVpnLoginPrompt = isVpnOrNetworkFailure(message)
                    )
                }
                maybeStartSilentWebVpnLogin()
            }
        }
    }

    /**
     * 记录用户已确认成绩/AI 数据发送说明。
     */
    fun acknowledgeAiPrivacy() {
        viewModelScope.launch {
            aiConfigRepository.acknowledgePrivacy()
        }
    }

    /**
     * 触发 AI 只读成绩分析（仅基于当前传入列表在内存分析，不修改成绩、不落库）。
     */
    fun openGradeAnalysis(
        grades: List<GradeItem>,
        filterLabel: String,
        forceRefresh: Boolean = false
    ) {
        val normalizedFilter = filterLabel.trim().ifEmpty { "全部" }
        if (grades.isEmpty()) {
            gradeAnalysisJob?.cancel()
            _gradeAnalysisState.value = GradeAnalysisUiState(
                isOpen = true,
                filterLabel = normalizedFilter,
                analyzedCount = 0,
                isLoading = false,
                resultText = null,
                errorMessage = AiGradeAnalysisPromptBuilder.EMPTY_DATA_FALLBACK,
                needsAiConfig = false
            )
            return
        }

        val signature = buildGradeAnalysisSignature(grades, normalizedFilter)
        val current = _gradeAnalysisState.value
        if (!forceRefresh &&
            current.resultText != null &&
            current.lastAnalyzedSignature == signature
        ) {
            _gradeAnalysisState.value = current.copy(isOpen = true, errorMessage = null)
            return
        }

        gradeAnalysisJob?.cancel()
        _gradeAnalysisState.value = GradeAnalysisUiState(
            isOpen = true,
            filterLabel = normalizedFilter,
            analyzedCount = grades.size,
            isLoading = true,
            resultText = null,
            errorMessage = null,
            needsAiConfig = false,
            lastAnalyzedSignature = signature
        )

        gradeAnalysisJob = viewModelScope.launch {
            try {
                val missingLabels = _syncState.value.missingGradeSemesters.map { it.label }
                val result = aiGradeAnalysisService.analyzeGrades(
                    grades = grades,
                    filterLabel = normalizedFilter,
                    missingSemesterLabels = missingLabels
                )
                _gradeAnalysisState.value = _gradeAnalysisState.value.copy(
                    isLoading = false,
                    resultText = result.content,
                    errorMessage = null,
                    needsAiConfig = false,
                    lastAnalyzedSignature = signature
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val needsConfig = e is AiClientException.InvalidConfig ||
                    e is AiClientException.AuthError ||
                    e is AiClientException.ModelOrEndpointError ||
                    !aiAvailability.value.isReady
                _gradeAnalysisState.value = _gradeAnalysisState.value.copy(
                    isLoading = false,
                    errorMessage = aiGradeAnalysisService.toUserMessage(e),
                    needsAiConfig = needsConfig
                )
            }
        }
    }

    /**
     * 关闭 AI 成绩分析弹窗；若仍在加载中则取消当前请求，已完成结果保留在内存中。
     */
    fun dismissGradeAnalysis() {
        if (_gradeAnalysisState.value.isLoading) {
            gradeAnalysisJob?.cancel()
            _gradeAnalysisState.value = _gradeAnalysisState.value.copy(
                isOpen = false,
                isLoading = false
            )
        } else {
            _gradeAnalysisState.value = _gradeAnalysisState.value.copy(isOpen = false)
        }
    }

    private fun buildGradeAnalysisSignature(
        grades: List<GradeItem>,
        filterLabel: String
    ): String = buildString {
        append(filterLabel)
        for (item in grades) {
            append('|')
            append(item.semesterKey)
            append(':')
            append(item.courseName)
            append(':')
            append(item.score.orEmpty())
            append(':')
            append(item.scoreNumeric?.toString().orEmpty())
            append(':')
            append(item.gpa?.toString().orEmpty())
            append(':')
            append(item.credit?.toString().orEmpty())
            append(':')
            append(item.courseType.orEmpty())
        }
    }

    /**
     * 切换教务课表查看的学期，清空旧课表状态并重新按该学期拉取。
     */
    fun setScheduleSemester(xnm: String, xqm: String) {
        val normalizedXnm = xnm.trim()
        val normalizedXqm = xqm.trim()
        if (normalizedXnm.isEmpty() || normalizedXqm.isEmpty()) return

        val targetSemester = normalizedXnm to normalizedXqm
        scheduleJob?.cancel()
        scheduleCacheBySemester.remove(targetSemester)
        _syncState.value = _syncState.value.copy(
            selectedScheduleSemester = targetSemester,
            schedule = null,
            scheduleLoading = true,
            scheduleError = null,
            scheduleFetchedAt = null,
            scheduleImported = false,
            scheduleImportMessage = null
        )
        loadSchedule(force = true)
    }

    /**
     * 加载教务系统所选学期的个人课表。
     *
     * 仅在已登录状态下执行；默认 30 分钟内已拉取过且学期一致则直接复用内存结果，
     * 传入 `force = true` 时强制向教务系统重新拉取最新课表。
     */
    fun loadSchedule(
        force: Boolean = false,
        silentErrors: Boolean = false,
        resetSilentRetry: Boolean = true
    ) {
        if (!force && scheduleJob?.isActive == true) return
        if (force) {
            scheduleJob?.cancel()
            if (resetSilentRetry) {
                resetSilentWebVpnAutoAttempt()
            }
        }

        scheduleJob = viewModelScope.launch {
            initialRestoreJob.join()
            if (!hasAnyJwglxtSession()) return@launch

            val targetSemester = _syncState.value.selectedScheduleSemester
            val (xnm, xqm) = targetSemester
            val currentState = _syncState.value
            val currentSchedule = currentState.schedule
            val currentMatches = currentSchedule != null &&
                currentSchedule.xnm == xnm &&
                currentSchedule.xqm == xqm
            val cachedEntry = if (currentMatches) {
                currentSchedule to currentState.scheduleFetchedAt
            } else {
                scheduleCacheBySemester[targetSemester]?.let { it.first to it.second }
            }
            val nowMillis = Clock.System.now().toEpochMilliseconds()
            if (!force &&
                cachedEntry != null &&
                cachedEntry.second != null &&
                nowMillis - cachedEntry.second!! <= SCHEDULE_CACHE_TTL_MILLIS
            ) {
                _syncState.value = currentState.copy(
                    schedule = cachedEntry.first,
                    scheduleLoading = false,
                    scheduleError = null,
                    scheduleFetchedAt = cachedEntry.second
                )
                return@launch
            }

            if (!silentErrors) {
                _syncState.value = _syncState.value.copy(
                    scheduleLoading = true,
                    scheduleError = null
                )
            }

            try {
                val fetched = executeWithWebVpnFallback(
                    directCall = { jwglxtClient.fetchSchedule(xnm = xnm, xqm = xqm) },
                    webVpnCall = { vpnSession ->
                        jwglxtClient.fetchSchedule(xnm = xnm, xqm = xqm, webVpnSession = vpnSession)
                    }
                )
                val rawSchedule = fetched.value
                val resolvedXnm = rawSchedule.xnm.ifBlank { xnm }
                val resolvedXqm = rawSchedule.xqm.ifBlank { xqm }
                val schedule = if (resolvedXnm != rawSchedule.xnm || resolvedXqm != rawSchedule.xqm) {
                    rawSchedule.copy(xnm = resolvedXnm, xqm = resolvedXqm)
                } else {
                    rawSchedule
                }
                val fetchedAt = Clock.System.now().toEpochMilliseconds()
                val resolvedSemester = schedule.xnm to schedule.xqm
                scheduleCacheBySemester[targetSemester] = schedule to fetchedAt
                scheduleCacheBySemester[resolvedSemester] = schedule to fetchedAt

                if (_syncState.value.selectedScheduleSemester != targetSemester) return@launch

                _syncState.value = _syncState.value.copy(
                    schedule = schedule,
                    selectedScheduleSemester = resolvedSemester,
                    scheduleLoading = false,
                    scheduleError = null,
                    scheduleFetchedAt = fetchedAt,
                    jwglxtLoggedIn = true,
                    jwglxtError = null,
                    jwglxtSessionSource = if (fetched.usedWebVpn) JwglxtSession.SOURCE_WEBVPN else jwglxtClient.getSessionSource(),
                    savedStudentId = schedule.studentId?.takeIf { it.isNotBlank() }
                        ?: _syncState.value.savedStudentId,
                    needsWebVpnLoginPrompt = false,
                    silentWebVpnAutoAttempted = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_syncState.value.selectedScheduleSemester != targetSemester) return@launch
                val stillLoggedIn = hasAnyJwglxtSession() && e !is WebVpnSessionExpiredException
                val message = extractErrorMessage(e, "获取个人课表失败，请检查网络连接后重试")

                if (!stillLoggedIn) {
                    _syncState.value = _syncState.value.copy(
                        scheduleLoading = false,
                        scheduleError = null,
                        jwglxtLoggedIn = false,
                        jwglxtBusy = false,
                        jwglxtError = if (silentErrors && e !is WebVpnSessionExpiredException) null else message,
                        jwglxtSessionSource = JwglxtSession.SOURCE_DIRECT,
                        dataSourceMode = DATA_SOURCE_PUBLIC,
                        needsWebVpnLoginPrompt = true
                    )
                    maybeStartSilentWebVpnLogin()
                } else if (silentErrors) {
                    _syncState.value = _syncState.value.copy(scheduleLoading = false)
                } else {
                    _syncState.value = _syncState.value.copy(
                        scheduleLoading = false,
                        scheduleError = message,
                        needsWebVpnLoginPrompt = isVpnOrNetworkFailure(message)
                    )
                    maybeStartSilentWebVpnLogin()
                }
            }
        }
    }

    /**
     * 加载教务系统指定校区的场地/教室列表并应用本地筛选条件。
     *
     * 切换校区或传入 `force = true` 时立即向教务系统重新查询（无时间节流）；
     * 同校区下切换教学楼、类别、座位数或关键词时直接基于已拉取的全量结果本地过滤。
     */
    fun loadClassrooms(
        query: JwglxtClassroomQuery = _syncState.value.classroomQuery,
        force: Boolean = false
    ) {
        val normalizedCampusId = query.campusId.trim().ifEmpty { JwglxtClient.DEFAULT_CAMPUS_ID }
        val normalizedQuery = query.copy(campusId = normalizedCampusId)
        val currentState = _syncState.value

        if (!force &&
            loadedClassroomCampusId == normalizedCampusId &&
            currentState.classroomsFetchedAt != null &&
            currentState.classroomsError == null
        ) {
            val filtered = filterClassrooms(
                classrooms = currentState.allCampusClassrooms,
                query = normalizedQuery,
                onlyBorrowable = currentState.classroomOnlyBorrowable,
                onlyFavorites = currentState.classroomOnlyFavorites,
                favoriteIds = currentState.favoriteClassroomIds
            )
            _syncState.value = currentState.copy(
                classroomQuery = normalizedQuery,
                classrooms = filtered
            )
            return
        }

        if (!force &&
            classroomJob?.isActive == true &&
            currentState.classroomQuery.campusId == normalizedCampusId
        ) {
            _syncState.value = currentState.copy(classroomQuery = normalizedQuery)
            return
        }

        classroomJob?.cancel()
        if (force) {
            resetSilentWebVpnAutoAttempt()
        }
        val isSwitchingCampus = loadedClassroomCampusId != normalizedCampusId
        _syncState.value = currentState.copy(
            classroomQuery = normalizedQuery,
            classroomsLoading = true,
            classroomsError = null,
            classrooms = if (isSwitchingCampus) emptyList() else currentState.classrooms,
            allCampusClassrooms = if (isSwitchingCampus) emptyList() else currentState.allCampusClassrooms,
            classroomsFetchedAt = if (isSwitchingCampus) null else currentState.classroomsFetchedAt
        )

        classroomJob = viewModelScope.launch {
            initialRestoreJob.join()
            if (!hasAnyJwglxtSession()) {
                _syncState.value = _syncState.value.copy(classroomsLoading = false)
                return@launch
            }

            try {
                val latestBefore = _syncState.value
                val effectiveBefore = if (latestBefore.classroomQuery.campusId == normalizedCampusId) {
                    latestBefore.classroomQuery
                } else {
                    normalizedQuery
                }
                val result = jwglxtClassroomRepository.queryClassrooms(
                    query = effectiveBefore,
                    onlyBorrowable = latestBefore.classroomOnlyBorrowable,
                    onlyFavorites = latestBefore.classroomOnlyFavorites,
                    favoriteIds = latestBefore.favoriteClassroomIds,
                    force = force
                )
                val allCampusItems = result.allCampusClassrooms
                val fetchedAt = result.fetchedAt
                loadedClassroomCampusId = normalizedCampusId

                val latestState = _syncState.value
                val effectiveQuery = if (latestState.classroomQuery.campusId == normalizedCampusId) {
                    latestState.classroomQuery
                } else {
                    normalizedQuery
                }
                val filtered = if (effectiveQuery == effectiveBefore &&
                    latestState.classroomOnlyBorrowable == latestBefore.classroomOnlyBorrowable &&
                    latestState.classroomOnlyFavorites == latestBefore.classroomOnlyFavorites &&
                    latestState.favoriteClassroomIds == latestBefore.favoriteClassroomIds
                ) {
                    result.classrooms
                } else {
                    filterClassrooms(
                        classrooms = allCampusItems,
                        query = effectiveQuery,
                        onlyBorrowable = latestState.classroomOnlyBorrowable,
                        onlyFavorites = latestState.classroomOnlyFavorites,
                        favoriteIds = latestState.favoriteClassroomIds
                    )
                }
                _syncState.value = latestState.copy(
                    classrooms = filtered,
                    allCampusClassrooms = allCampusItems,
                    classroomsLoading = false,
                    classroomsError = null,
                    classroomsFetchedAt = fetchedAt,
                    jwglxtLoggedIn = true,
                    jwglxtError = null,
                    jwglxtSessionSource = result.sessionSource,
                    needsWebVpnLoginPrompt = false,
                    silentWebVpnAutoAttempted = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val stillLoggedIn = hasAnyJwglxtSession() && e !is WebVpnSessionExpiredException
                val message = extractErrorMessage(e, "获取场地列表失败，请检查网络连接后重试")

                if (!stillLoggedIn) {
                    loadedClassroomCampusId = null
                    scheduleCacheBySemester.clear()
                    _syncState.value = _syncState.value.copy(
                        classroomsLoading = false,
                        classroomsError = null,
                        jwglxtLoggedIn = false,
                        jwglxtBusy = false,
                        jwglxtError = message,
                        jwglxtSessionSource = JwglxtSession.SOURCE_DIRECT,
                        dataSourceMode = DATA_SOURCE_PUBLIC,
                        needsWebVpnLoginPrompt = true
                    )
                } else {
                    _syncState.value = _syncState.value.copy(
                        classroomsLoading = false,
                        classroomsError = message,
                        needsWebVpnLoginPrompt = isVpnOrNetworkFailure(message)
                    )
                }
                maybeStartSilentWebVpnLogin()
            }
        }
    }

    /**
     * 切换空教室列表是否仅显示「可借用」场地。
     */
    fun setClassroomOnlyBorrowable(enabled: Boolean) {
        val current = _syncState.value
        val filtered = filterClassrooms(
            classrooms = current.allCampusClassrooms,
            query = current.classroomQuery,
            onlyBorrowable = enabled,
            onlyFavorites = current.classroomOnlyFavorites,
            favoriteIds = current.favoriteClassroomIds
        )
        _syncState.value = current.copy(
            classroomOnlyBorrowable = enabled,
            classrooms = filtered
        )
    }

    /**
     * 切换空教室列表是否仅显示已收藏场地。
     */
    fun setClassroomOnlyFavorites(enabled: Boolean) {
        val current = _syncState.value
        val filtered = filterClassrooms(
            classrooms = current.allCampusClassrooms,
            query = current.classroomQuery,
            onlyBorrowable = current.classroomOnlyBorrowable,
            onlyFavorites = enabled,
            favoriteIds = current.favoriteClassroomIds
        )
        _syncState.value = current.copy(
            classroomOnlyFavorites = enabled,
            classrooms = filtered
        )
    }

    /**
     * 收藏或取消收藏指定场地，持久化至本地 DataStore。
     */
    fun toggleClassroomFavorite(classroom: JwglxtClassroom) {
        val key = classroomFavoriteKey(classroom)
        if (key.isBlank()) return
        viewModelScope.launch {
            appSettingsRepository.toggleFavoriteClassroomId(key)
        }
    }

    /**
     * 将已加载的教务个人课表一键导入本地课表（按 课程名+星期+起始节次 判重与增量更新）。
     */
    fun importScheduleToLocal() {
        val schedule = _syncState.value.schedule ?: return
        if (schedule.entries.isEmpty() || _syncState.value.scheduleImporting) return

        viewModelScope.launch {
            _syncState.value = _syncState.value.copy(
                scheduleImporting = true,
                scheduleImportMessage = null
            )
            try {
                val settings = appSettingsRepository.getAppSettings().first()
                val tableId = settings.currentCourseTableId.ifBlank {
                    courseTableRepository.getAllCourseTables().first().firstOrNull()?.id.orEmpty()
                }
                if (tableId.isBlank()) {
                    _syncState.value = _syncState.value.copy(
                        scheduleImporting = false,
                        syncStatusMessage = "未找到可用的本地课表"
                    )
                    return@launch
                }

                val existingCourses = courseTableRepository.getCoursesWithWeeksByTableId(tableId).first()
                val colorPoolSize = styleSettingsRepository.getStyleOnce().courseColorMaps.size.coerceAtLeast(1)
                val plan = withContext(Dispatchers.Default) {
                    planJwglxtScheduleImport(
                        entries = schedule.entries,
                        existingCourses = existingCourses,
                        courseTableId = tableId,
                        colorPoolSize = colorPoolSize
                    )
                }

                withContext(NonCancellable) {
                    for (item in plan.toInsert) {
                        courseTableRepository.upsertCourse(item.course, item.weeks)
                    }
                    for (item in plan.toUpdate) {
                        courseTableRepository.upsertCourse(item.course, item.weeks)
                    }
                    if (courseTableRepository.hasDuplicateCourseColors(tableId, colorPoolSize)) {
                        courseTableRepository.autoAssignDistinctColors(tableId, colorPoolSize)
                    }
                }

                val resultMessage =
                    "已导入 ${plan.insertedCount} 门，跳过 ${plan.skippedCount} 门，更新 ${plan.updatedCount} 门"
                _syncState.value = _syncState.value.copy(
                    scheduleImporting = false,
                    scheduleImported = true,
                    scheduleImportMessage = resultMessage,
                    syncStatusMessage = resultMessage
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = extractErrorMessage(e, "导入本地课表失败，请重试")
                _syncState.value = _syncState.value.copy(
                    scheduleImporting = false,
                    syncStatusMessage = err
                )
            }
        }
    }

    /**
     * 手动触发同步已登录账号的个人考试安排。
     */
    fun refreshPersonalExams(resetSilentRetry: Boolean = true) {
        if (resetSilentRetry) {
            resetSilentWebVpnAutoAttempt()
        }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            initialRestoreJob.join()
            syncPersonalExams()
        }
    }

    /**
     * 通过已登录的教务系统会话拉取个人考试安排（优先校园网直连，失败时静默回退至有效 WebVPN 会话）。
     */
    private suspend fun syncPersonalExams(silentErrors: Boolean = false) {
        _syncState.value = _syncState.value.copy(
            isQuerying = true,
            errorMessage = null,
            importMessage = null,
            dataSourceMode = DATA_SOURCE_PERSONAL
        )

        try {
            val fetched = executeWithWebVpnFallback(
                directCall = { jwglxtClient.fetchPersonalExams() },
                webVpnCall = { vpnSession -> jwglxtClient.fetchPersonalExams(webVpnSession = vpnSession) }
            )
            val rawExams = fetched.value
            val nowMillis = Clock.System.now().toEpochMilliseconds()
            appSettingsRepository.saveNjuptExamLastCheckedAt(nowMillis)

            // 个人考试每条记录已标记为 Matched，这里仅做同时间段考场合并与排序
            val mergedExams = withContext(Dispatchers.Default) {
                mergeSameSlot(rawExams)
            }
            val previousSnapshot = appSettingsRepository.getNjuptExamSnapshot(PERSONAL_EXAMS_SNAPSHOT_KEY)
            val diff = withContext(Dispatchers.Default) {
                previousSnapshot?.let { computeExamDiff(it, mergedExams) }
            }
            appSettingsRepository.saveNjuptExamSnapshot(PERSONAL_EXAMS_SNAPSHOT_KEY, mergedExams)
            appSettingsRepository.saveNjuptExamSource(EXAM_SOURCE_JWGLXT)

            val arrangementChanges = recordExamChangesAndNotify(PERSONAL_EXAMS_SNAPSHOT_KEY, mergedExams)

            _syncState.value = _syncState.value.copy(
                isQuerying = false,
                hasQueried = true,
                exams = mergedExams,
                examsBatchId = _syncState.value.examsBatchId + 1L,
                errorMessage = null,
                source = EXAM_SOURCE_JWGLXT,
                lastCheckedAt = nowMillis,
                diff = diff,
                importMessage = null,
                tableHasClassColumn = false,
                jwglxtLoggedIn = true,
                jwglxtError = null,
                jwglxtSessionSource = if (fetched.usedWebVpn) JwglxtSession.SOURCE_WEBVPN else jwglxtClient.getSessionSource(),
                dataSourceMode = DATA_SOURCE_PERSONAL,
                pendingExamChanges = if (arrangementChanges.isNotEmpty()) {
                    arrangementChanges
                } else {
                    _syncState.value.pendingExamChanges
                },
                needsWebVpnLoginPrompt = false,
                silentWebVpnAutoAttempted = false
            )
            if (_syncState.value.schedule == null) {
                loadSchedule(silentErrors = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val isWebVpnExpired = e is WebVpnSessionExpiredException
            val stillLoggedIn = !isWebVpnExpired && hasAnyJwglxtSession()
            val message = extractErrorMessage(e, "获取个人考试失败，请检查网络连接后重试")

            if (!stillLoggedIn) {
                _syncState.value = _syncState.value.copy(
                    isQuerying = false,
                    jwglxtLoggedIn = false,
                    jwglxtBusy = false,
                    jwglxtError = if (silentErrors && !isWebVpnExpired) null else message,
                    jwglxtSessionSource = JwglxtSession.SOURCE_DIRECT,
                    dataSourceMode = DATA_SOURCE_PUBLIC,
                    errorMessage = if (silentErrors && !isWebVpnExpired) null else message,
                    needsWebVpnLoginPrompt = true
                )
                maybeStartSilentWebVpnLogin()
            } else if (silentErrors) {
                _syncState.value = _syncState.value.copy(
                    isQuerying = false,
                    dataSourceMode = DATA_SOURCE_PERSONAL
                )
            } else {
                _syncState.value = _syncState.value.copy(
                    isQuerying = false,
                    hasQueried = true,
                    exams = emptyList(),
                    examsBatchId = _syncState.value.examsBatchId + 1L,
                    errorMessage = message,
                    diff = null,
                    tableHasClassColumn = false,
                    dataSourceMode = DATA_SOURCE_PERSONAL,
                    needsWebVpnLoginPrompt = isVpnOrNetworkFailure(message)
                )
                maybeStartSilentWebVpnLogin()
            }
        }
    }

    /**
     * 查询并从教务处直连同步考试安排（公开表兜底）。
     */
    fun syncExams(classCode: String) {
        val normalizedCode = classCode.filterNot { it.isWhitespace() }.uppercase()

        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            if (normalizedCode.isNotEmpty()) {
                appSettingsRepository.saveNjuptExamClassCode(normalizedCode)
            }
            _syncState.value = _syncState.value.copy(
                isQuerying = true,
                errorMessage = null,
                importMessage = null,
                dataSourceMode = DATA_SOURCE_PUBLIC,
                silentWebVpnAutoAttempted = false
            )

            try {
                val fetchResult = njuptJwcExamClient.fetchExamsWithMeta(normalizedCode)
                val exams = fetchResult.exams
                val tableHasClassColumn = fetchResult.tableHasClassColumn

                // 若教务处仍是含班级列的旧表且未输入班级代码，则提示输入班级代码
                if (tableHasClassColumn && normalizedCode.isEmpty()) {
                    _syncState.value = _syncState.value.copy(
                        isQuerying = false,
                        hasQueried = true,
                        exams = emptyList(),
                        examsBatchId = _syncState.value.examsBatchId + 1L,
                        errorMessage = "请输入班级代码",
                        diff = null,
                        myCoursesLoaded = false,
                        tableHasClassColumn = true
                    )
                    return@launch
                }

                val nowMillis = Clock.System.now().toEpochMilliseconds()
                appSettingsRepository.saveNjuptExamLastCheckedAt(nowMillis)
                val myCourses = loadMyCourses()
                val myCoursesLoaded = myCourses.isNotEmpty()

                if (exams.isEmpty()) {
                    // 无班级列且课表为空时，交由空态引导卡片展示，不作为错误卡片显示
                    val emptyMessage = if (!tableHasClassColumn && !myCoursesLoaded) {
                        null
                    } else {
                        "未查询到该班级的考试安排"
                    }
                    _syncState.value = _syncState.value.copy(
                        isQuerying = false,
                        hasQueried = true,
                        exams = emptyList(),
                        examsBatchId = _syncState.value.examsBatchId + 1L,
                        errorMessage = emptyMessage,
                        source = EXAM_SOURCE_JWC,
                        lastCheckedAt = nowMillis,
                        diff = null,
                        importMessage = null,
                        myCoursesLoaded = myCoursesLoaded,
                        tableHasClassColumn = tableHasClassColumn
                    )
                } else {
                    val snapshotKey = normalizedCode.ifEmpty { ALL_EXAMS_SNAPSHOT_KEY }
                    val previousSnapshot = appSettingsRepository.getNjuptExamSnapshot(snapshotKey)

                    // 无班级列且课表为空时，仅保存快照并展示空态引导，避免匹配与渲染上千行全校考试
                    if (!tableHasClassColumn && !myCoursesLoaded) {
                        appSettingsRepository.saveNjuptExamSnapshot(snapshotKey, exams)
                        appSettingsRepository.saveNjuptExamSource(EXAM_SOURCE_JWC)
                        _syncState.value = _syncState.value.copy(
                            isQuerying = false,
                            hasQueried = true,
                            exams = emptyList(),
                            examsBatchId = _syncState.value.examsBatchId + 1L,
                            errorMessage = null,
                            source = EXAM_SOURCE_JWC,
                            lastCheckedAt = nowMillis,
                            diff = null,
                            importMessage = null,
                            myCoursesLoaded = false,
                            tableHasClassColumn = false
                        )
                        return@launch
                    }

                    // 匹配、合并同时间段考场与差异对比放在 Default 调度器，避免新表上千行时阻塞主线程
                    val matchedExams = withContext(Dispatchers.Default) {
                        mergeSameSlot(ExamMatcher.match(exams, myCourses))
                    }
                    val diff = withContext(Dispatchers.Default) {
                        computeRelevantDiff(
                            previousSnapshot = previousSnapshot,
                            currentExams = exams,
                            matchedCurrentExams = matchedExams,
                            myCourses = myCourses,
                            tableHasClassColumn = tableHasClassColumn
                        )
                    }
                    appSettingsRepository.saveNjuptExamSnapshot(snapshotKey, exams)
                    appSettingsRepository.saveNjuptExamSource(EXAM_SOURCE_JWC)
                    val changeCandidates = if (tableHasClassColumn) {
                        matchedExams
                    } else {
                        matchedExams.filter { it.matchState == ExamMatchState.Matched }
                    }
                    val arrangementChanges = recordExamChangesAndNotify(snapshotKey, changeCandidates)

                    _syncState.value = _syncState.value.copy(
                        isQuerying = false,
                        hasQueried = true,
                        exams = matchedExams,
                        examsBatchId = _syncState.value.examsBatchId + 1L,
                        errorMessage = null,
                        source = EXAM_SOURCE_JWC,
                        lastCheckedAt = nowMillis,
                        diff = diff,
                        showOnlyMyCourses = if (myCoursesLoaded) {
                            true
                        } else {
                            _syncState.value.showOnlyMyCourses
                        },
                        importMessage = null,
                        myCoursesLoaded = myCoursesLoaded,
                        tableHasClassColumn = tableHasClassColumn,
                        pendingExamChanges = if (arrangementChanges.isNotEmpty()) {
                            arrangementChanges
                        } else {
                            _syncState.value.pendingExamChanges
                        },
                        needsWebVpnLoginPrompt = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val validWebVpn = runCatching { jwglxtSessionRepository.loadValidWebVpnSession() }.getOrNull()
                if (validWebVpn != null) {
                    syncPersonalExams(silentErrors = false)
                    return@launch
                }
                val message = extractErrorMessage(e, "网络连接失败，请检查网络后重试")
                _syncState.value = _syncState.value.copy(
                    isQuerying = false,
                    hasQueried = true,
                    exams = emptyList(),
                    examsBatchId = _syncState.value.examsBatchId + 1L,
                    errorMessage = message,
                    diff = null,
                    myCoursesLoaded = false,
                    needsWebVpnLoginPrompt = true
                )
                maybeStartSilentWebVpnLogin()
            }
        }
    }

    /**
     * 检查考试增量更新。
     *
     * 仅在已同步过或已保存有效班级代码且距离上次检查超过 6 小时时发起真实网络请求；
     * 无变化或网络失败时仅静默刷新状态，不向界面报错。
     */
    fun checkUpdates() {
        if (syncJob?.isActive == true) return

        syncJob = viewModelScope.launch {
            initialRestoreJob.join()
            val lastCheckedAt = appSettingsRepository.getNjuptExamLastCheckedAt().first()

            if (hasAnyJwglxtSession()) {
                val cachedPersonal = appSettingsRepository.getNjuptExamSnapshot(PERSONAL_EXAMS_SNAPSHOT_KEY)
                val effectiveSource = if (jwglxtClient.hasDirectSession()) {
                    JwglxtSession.SOURCE_DIRECT
                } else {
                    JwglxtSession.SOURCE_WEBVPN
                }
                _syncState.value = _syncState.value.copy(
                    jwglxtLoggedIn = true,
                    jwglxtBusy = false,
                    jwglxtSessionSource = effectiveSource,
                    dataSourceMode = DATA_SOURCE_PERSONAL,
                    source = EXAM_SOURCE_JWGLXT,
                    lastCheckedAt = lastCheckedAt.takeIf { it > 0L },
                    exams = cachedPersonal ?: _syncState.value.exams,
                    examsBatchId = if (cachedPersonal != null) {
                        _syncState.value.examsBatchId + 1L
                    } else {
                        _syncState.value.examsBatchId
                    },
                    hasQueried = cachedPersonal != null || _syncState.value.hasQueried,
                    tableHasClassColumn = false,
                    silentWebVpnAutoAttempted = false
                )

                val nowMillis = Clock.System.now().toEpochMilliseconds()
                if (cachedPersonal == null || nowMillis - lastCheckedAt > EXAM_CHECK_INTERVAL_MILLIS) {
                    syncPersonalExams(silentErrors = true)
                }
                if (_syncState.value.schedule == null) {
                    loadSchedule(silentErrors = true)
                }
                return@launch
            }

            val savedCode = appSettingsRepository.getNjuptExamClassCode()
                .first()
                .filterNot { it.isWhitespace() }
                .uppercase()
            val hasSyncedBefore = lastCheckedAt > 0L ||
                (savedCode.isNotEmpty() && savedCode != DEFAULT_NJUPT_CLASS_CODE)
            val snapshotKey = savedCode.ifEmpty { ALL_EXAMS_SNAPSHOT_KEY }
            val cachedSnapshot = if (hasSyncedBefore) {
                appSettingsRepository.getNjuptExamSnapshot(snapshotKey)
            } else {
                null
            }
            val myCourses = loadMyCourses()
            val myCoursesLoaded = myCourses.isNotEmpty()
            val cachedHasClassColumn = cachedSnapshot?.any { it.classCodes.isNotEmpty() }
                ?: _syncState.value.tableHasClassColumn
            val matchedCached = when {
                cachedSnapshot == null -> null
                // 无班级列且课表为空时不向列表输出上千条未匹配数据
                !cachedHasClassColumn && !myCoursesLoaded -> emptyList()
                else -> withContext(Dispatchers.Default) {
                    mergeSameSlot(ExamMatcher.match(cachedSnapshot, myCourses))
                }
            }
            val effectiveCachedCoursesLoaded = if (cachedSnapshot != null) {
                myCoursesLoaded
            } else {
                _syncState.value.myCoursesLoaded
            }

            _syncState.value = _syncState.value.copy(
                jwglxtLoggedIn = false,
                dataSourceMode = DATA_SOURCE_PUBLIC,
                source = EXAM_SOURCE_JWC,
                lastCheckedAt = lastCheckedAt.takeIf { it > 0L },
                exams = matchedCached ?: _syncState.value.exams,
                examsBatchId = if (matchedCached != null) {
                    _syncState.value.examsBatchId + 1L
                } else {
                    _syncState.value.examsBatchId
                },
                hasQueried = cachedSnapshot != null || _syncState.value.hasQueried,
                showOnlyMyCourses = if (!cachedHasClassColumn && effectiveCachedCoursesLoaded) {
                    true
                } else {
                    _syncState.value.showOnlyMyCourses
                },
                myCoursesLoaded = effectiveCachedCoursesLoaded,
                tableHasClassColumn = cachedHasClassColumn
            )

            if (!hasSyncedBefore) return@launch

            val nowMillis = Clock.System.now().toEpochMilliseconds()
            if (lastCheckedAt > 0L && nowMillis - lastCheckedAt <= EXAM_CHECK_INTERVAL_MILLIS) {
                return@launch
            }

            try {
                val fetchResult = njuptJwcExamClient.fetchExamsWithMeta(savedCode)
                val exams = fetchResult.exams
                val tableHasClassColumn = fetchResult.tableHasClassColumn
                if (tableHasClassColumn && savedCode.isEmpty()) return@launch

                appSettingsRepository.saveNjuptExamLastCheckedAt(nowMillis)

                if (exams.isEmpty()) {
                    _syncState.value = _syncState.value.copy(
                        source = EXAM_SOURCE_JWC,
                        lastCheckedAt = nowMillis,
                        tableHasClassColumn = tableHasClassColumn
                    )
                } else {
                    val latestCourses = loadMyCourses()
                    val latestCoursesLoaded = latestCourses.isNotEmpty()
                    if (!tableHasClassColumn && !latestCoursesLoaded) {
                        appSettingsRepository.saveNjuptExamSnapshot(snapshotKey, exams)
                        appSettingsRepository.saveNjuptExamSource(EXAM_SOURCE_JWC)
                        _syncState.value = _syncState.value.copy(
                            hasQueried = true,
                            exams = emptyList(),
                            examsBatchId = _syncState.value.examsBatchId + 1L,
                            errorMessage = null,
                            source = EXAM_SOURCE_JWC,
                            lastCheckedAt = nowMillis,
                            diff = null,
                            myCoursesLoaded = false,
                            tableHasClassColumn = false
                        )
                        return@launch
                    }

                    val matchedExams = withContext(Dispatchers.Default) {
                        mergeSameSlot(ExamMatcher.match(exams, latestCourses))
                    }
                    val diff = withContext(Dispatchers.Default) {
                        computeRelevantDiff(
                            previousSnapshot = cachedSnapshot,
                            currentExams = exams,
                            matchedCurrentExams = matchedExams,
                            myCourses = latestCourses,
                            tableHasClassColumn = tableHasClassColumn
                        )
                    }
                    appSettingsRepository.saveNjuptExamSnapshot(snapshotKey, exams)
                    appSettingsRepository.saveNjuptExamSource(EXAM_SOURCE_JWC)
                    val changeCandidates = if (tableHasClassColumn) {
                        matchedExams
                    } else {
                        matchedExams.filter { it.matchState == ExamMatchState.Matched }
                    }
                    val arrangementChanges = recordExamChangesAndNotify(snapshotKey, changeCandidates)

                    _syncState.value = _syncState.value.copy(
                        hasQueried = true,
                        exams = matchedExams,
                        examsBatchId = _syncState.value.examsBatchId + 1L,
                        errorMessage = null,
                        source = EXAM_SOURCE_JWC,
                        lastCheckedAt = nowMillis,
                        diff = diff,
                        showOnlyMyCourses = if (!tableHasClassColumn && latestCoursesLoaded) {
                            true
                        } else {
                            _syncState.value.showOnlyMyCourses
                        },
                        myCoursesLoaded = latestCoursesLoaded,
                        tableHasClassColumn = tableHasClassColumn,
                        pendingExamChanges = if (arrangementChanges.isNotEmpty()) {
                            arrangementChanges
                        } else {
                            _syncState.value.pendingExamChanges
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 自动更新检查失败或无变化时不报错打扰用户
            }
        }
    }

    /**
     * 手动编辑同步结果列表中的指定条目，仅覆盖可编辑字段并保留其余元数据与当前勾选状态。
     */
    fun updateSyncedExam(index: Int, updated: ExamImportItem) {
        val current = _syncState.value
        val updatedExams = applyExamEditAt(current.exams, index, updated)
        if (updatedExams !== current.exams) {
            _syncState.value = current.copy(exams = updatedExams)
        }
    }

    /**
     * 手动编辑并持久化一条已导入的考试日程，保留其 `id`/`courseTableId`/`type` 等关联字段。
     */
    fun updateImportedExam(event: ScheduleEvent, edited: ValidatedExamEdit) {
        viewModelScope.launch {
            scheduleEventRepository.updateEvent(applyScheduleEventEdit(event, edited))
        }
    }

    /**
     * 导入选中的考试安排到当前课表，按「归一化课程名 + 日期 + 开始时间」去重或增量更新。
     */
    fun importExamEvents(items: List<ExamImportItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val settings = appSettingsRepository.getAppSettings().first()
            val tableId = settings.currentCourseTableId
            // 查询当前课表的全部考试（含已过期）进行去重，避免历史考试重复导入
            val existingExams = scheduleEventRepository.getAllExams(tableId)
            val existingByKey = existingExams.associateBy { event ->
                ExamDedupKey(
                    normalizedCourseName = ExamMatcher.normalizeCourseName(event.title),
                    date = event.date.trim(),
                    startTime = event.startTime?.trim().orEmpty()
                )
            }.toMutableMap()

            val toInsert = mutableListOf<ScheduleEvent>()
            var updatedCount = 0
            var skippedCount = 0

            for (item in items) {
                val key = ExamDedupKey(
                    normalizedCourseName = ExamMatcher.normalizeCourseName(item.courseName),
                    date = item.date.trim(),
                    startTime = item.startTime?.trim().orEmpty()
                )
                val trimmedCampus = item.campus?.trim()?.takeIf { it.isNotEmpty() }
                val trimmedLocation = item.location?.trim()?.takeIf { it.isNotEmpty() }
                val newLocation = when {
                    trimmedLocation != null && trimmedCampus != null && !trimmedLocation.startsWith(trimmedCampus) ->
                        "$trimmedCampus $trimmedLocation"
                    trimmedLocation != null -> trimmedLocation
                    else -> trimmedCampus
                }
                val newStartTime = item.startTime?.trim()?.takeIf { it.isNotEmpty() }
                val newEndTime = item.endTime?.trim()?.takeIf { it.isNotEmpty() }
                val newTeacher = item.teacher?.trim()?.takeIf { it.isNotEmpty() }
                val trimmedNote = item.note?.trim()?.takeIf { it.isNotEmpty() }
                val trimmedSeat = item.seat?.trim()?.takeIf { it.isNotEmpty() }
                val seatLabel = trimmedSeat
                    ?.takeIf { seat -> trimmedNote == null || !trimmedNote.contains(seat) }
                    ?.let { seat -> if (seat.startsWith("座位")) seat else "座位号 $seat" }
                val newDetail = listOfNotNull(
                    item.students?.let { "人数 $it" },
                    item.college?.trim()?.takeIf { it.isNotEmpty() },
                    item.courseCode?.trim()?.takeIf { it.isNotEmpty() },
                    seatLabel,
                    trimmedNote
                ).joinToString(" · ").ifBlank { null }

                val existing = existingByKey[key]
                if (existing != null) {
                    val existingLocation = existing.location?.trim()?.takeIf { it.isNotEmpty() }
                    val existingEndTime = existing.endTime?.trim()?.takeIf { it.isNotEmpty() }
                    val existingDetail = existing.detail?.trim()?.takeIf { it.isNotEmpty() }
                    val effectiveNewDetail = newDetail ?: existingDetail
                    if (existingLocation == newLocation &&
                        existingEndTime == newEndTime &&
                        existingDetail == effectiveNewDetail
                    ) {
                        skippedCount++
                    } else {
                        val updatedEvent = existing.copy(
                            title = item.courseName.trim(),
                            date = item.date.trim(),
                            startTime = newStartTime,
                            endTime = newEndTime,
                            location = newLocation,
                            detail = newDetail ?: existing.detail,
                            teacher = newTeacher ?: existing.teacher
                        )
                        scheduleEventRepository.updateEvent(updatedEvent)
                        existingByKey[key] = updatedEvent
                        updatedCount++
                    }
                } else {
                    val insertedEvent = ScheduleEvent(
                        id = Uuid.random().toString(),
                        courseTableId = tableId,
                        title = item.courseName.trim(),
                        type = "EXAM",
                        date = item.date.trim(),
                        startTime = newStartTime,
                        endTime = newEndTime,
                        location = newLocation,
                        detail = newDetail,
                        teacher = newTeacher
                    )
                    toInsert += insertedEvent
                    existingByKey[key] = insertedEvent
                }
            }

            if (toInsert.isNotEmpty()) {
                scheduleEventRepository.insertEvents(toInsert)
            }

            _syncState.value = _syncState.value.copy(
                importMessage = "导入 ${toInsert.size} 场，更新 $updatedCount 场，跳过 $skippedCount 场已存在"
            )
        }
    }

    /**
     * 删除一条已导入的考试事件。
     */
    fun deleteExamEvent(event: ScheduleEvent) {
        viewModelScope.launch {
            scheduleEventRepository.deleteEvent(event)
        }
    }

    /**
     * 读取当前课表的精简课程列表。
     */
    private suspend fun loadMyCourses(): List<ExamMatcher.MyCourse> {
        val tableId = appSettingsRepository.getAppSettings().first().currentCourseTableId
        if (tableId.isBlank()) return emptyList()
        return courseTableRepository.getCoursesWithWeeksByTableId(tableId)
            .first()
            .map {
                ExamMatcher.MyCourse(
                    name = it.course.name,
                    teacher = it.course.teacher,
                    courseCode = it.course.courseCode
                )
            }
            .distinct()
    }

    /**
     * 计算增量变更：新表无班级列时仅对用户课表匹配并合并后的考试做 diff，避免上千行全校变更造成误报和性能开销。
     */
    private fun computeRelevantDiff(
        previousSnapshot: List<ExamImportItem>?,
        currentExams: List<ExamImportItem>,
        matchedCurrentExams: List<ExamImportItem>,
        myCourses: List<ExamMatcher.MyCourse>,
        tableHasClassColumn: Boolean
    ): ExamDiff? {
        val prev = previousSnapshot ?: return null
        if (tableHasClassColumn) {
            return computeExamDiff(prev, currentExams)
        }
        if (myCourses.isEmpty()) return null
        val previousMatched = mergeSameSlot(ExamMatcher.match(prev, myCourses))
            .filter { it.matchState == ExamMatchState.Matched }
        val currentMatched = matchedCurrentExams
            .filter { it.matchState == ExamMatchState.Matched }
        return computeExamDiff(previousMatched, currentMatched)
    }

    private suspend fun hasAnyJwglxtSession(): Boolean =
        jwglxtClassroomRepository.hasAnyJwglxtSession()

    /**
     * 统一教务数据加载顺序，委托 [JwglxtClassroomRepository.executeWithWebVpnFallback] 执行。
     */
    private suspend fun <T> executeWithWebVpnFallback(
        directCall: suspend () -> T,
        webVpnCall: suspend (WebVpnSession) -> T
    ): JwglxtFallbackResult<T> =
        jwglxtClassroomRepository.executeWithWebVpnFallback(
            directCall = directCall,
            webVpnCall = webVpnCall
        )

    private suspend fun recordExamChangesAndNotify(
        snapshotKey: String,
        currentExams: List<ExamImportItem>
    ): List<ExamArrangementChange> {
        val previous = examChangeSnapshotRepository.loadSnapshot(snapshotKey)
        val changes = if (previous != null) {
            withContext(Dispatchers.Default) {
                detectExamArrangementChanges(previous, currentExams)
            }
        } else {
            emptyList()
        }
        examChangeSnapshotRepository.saveSnapshot(snapshotKey, currentExams)
        if (changes.isNotEmpty()) {
            examChangeSnapshotRepository.savePendingChanges(changes)
            PlatformExamChangeNotifier.notifyExamChanges(changes)
        }
        return changes
    }

    private fun extractErrorMessage(e: Exception, fallback: String): String =
        (e as? ExamSyncException)?.message
            ?: e.message?.takeIf { it.isNotBlank() }
            ?: fallback

    private fun isVpnOrNetworkFailure(message: String): Boolean =
        message.contains("校园网") ||
            message.contains("VPN", ignoreCase = true) ||
            message.contains("网络") ||
            message.contains("超时") ||
            message.contains("WebVPN", ignoreCase = true) ||
            message.contains("会话")

    private data class ExamDedupKey(
        val normalizedCourseName: String,
        val date: String,
        val startTime: String
    )
}

private data class ExamSlotKey(
    val courseName: String,
    val date: String,
    val startTime: String
)

/**
 * 按「课程名 + 日期 + 开始时间」合并同一考试场次的多条考场记录。
 *
 * - location 保留首条教室，若存在多个不同考场则追加「 等 N 个考场」；
 * - note 汇总去重后的全部教室，以「、」连接；
 * - students 取首条，classCodes 取并集，保留 matchState；
 * - 维持按日期、开始时间、课程名的既有排序规则。
 */
internal fun mergeSameSlot(exams: List<ExamImportItem>): List<ExamImportItem> {
    if (exams.isEmpty()) return emptyList()

    return exams
        .groupBy { item ->
            ExamSlotKey(
                courseName = item.courseName.trim(),
                date = item.date.trim(),
                startTime = item.startTime?.trim().orEmpty()
            )
        }
        .values
        .map { group ->
            val first = group.first()
            if (group.size == 1) {
                first
            } else {
                val distinctCampuses = group
                    .mapNotNull { it.campus?.trim()?.takeIf(String::isNotEmpty) }
                    .distinct()
                // 若同一课程跨多个校区，汇总考场时附带校区前缀以免混淆
                val includeCampusInSummary = distinctCampuses.size > 1
                val distinctRoomDetails = group
                    .mapNotNull { item ->
                        val room = item.location?.trim()?.takeIf(String::isNotEmpty)
                        if (includeCampusInSummary) {
                            listOfNotNull(
                                item.campus?.trim()?.takeIf(String::isNotEmpty),
                                room
                            ).joinToString(" ").takeIf(String::isNotEmpty)
                        } else {
                            room
                        }
                    }
                    .distinct()

                val firstLocation = group
                    .firstNotNullOfOrNull { it.location?.trim()?.takeIf(String::isNotEmpty) }
                val mergedLocation = when {
                    distinctRoomDetails.size > 1 && firstLocation != null ->
                        "$firstLocation 等 ${distinctRoomDetails.size} 个考场"
                    firstLocation != null -> firstLocation
                    distinctRoomDetails.size > 1 ->
                        "${distinctRoomDetails.first()} 等 ${distinctRoomDetails.size} 个考场"
                    else -> null
                }

                val existingNotes = group
                    .mapNotNull { it.note?.trim()?.takeIf(String::isNotEmpty) }
                    .distinct()
                val roomsSummary = if (distinctRoomDetails.size > 1) {
                    "全部考场：${distinctRoomDetails.joinToString("、")}"
                } else {
                    null
                }
                val mergedNote = listOfNotNull(roomsSummary)
                    .plus(existingNotes)
                    .joinToString(" · ")
                    .ifBlank { null }

                val mergedClassCodes = group
                    .flatMap { it.classCodes }
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()

                val mergedMatchState = when {
                    group.any { it.matchState == ExamMatchState.Matched } -> ExamMatchState.Matched
                    group.any { it.matchState == ExamMatchState.Unmatched } -> ExamMatchState.Unmatched
                    else -> first.matchState
                }

                first.copy(
                    location = mergedLocation,
                    teacher = first.teacher?.trim()?.takeIf(String::isNotEmpty)
                        ?: group.firstNotNullOfOrNull { it.teacher?.trim()?.takeIf(String::isNotEmpty) },
                    note = mergedNote,
                    students = first.students,
                    classCodes = mergedClassCodes,
                    matchState = mergedMatchState
                )
            }
        }
        .sortedWith(
            compareBy<ExamImportItem> { it.date }
                .thenBy { it.startTime ?: "99:99" }
                .thenBy { it.courseName }
        )
}

/**
 * 「考试」页面在线同步的界面状态。
 */
data class ExamCenterSyncUiState(
    val isQuerying: Boolean = false,
    val hasQueried: Boolean = false,
    val exams: List<ExamImportItem> = emptyList(),
    val examsBatchId: Long = 0L,
    val errorMessage: String? = null,
    val source: String = "教务处",
    val lastCheckedAt: Long? = null,
    val diff: ExamDiff? = null,
    val showOnlyMyCourses: Boolean = true,
    val importMessage: String? = null,
    val myCoursesLoaded: Boolean = false,
    val tableHasClassColumn: Boolean = true,
    val jwglxtLoggedIn: Boolean = false,
    val jwglxtBusy: Boolean = false,
    val jwglxtError: String? = null,
    val jwglxtSessionSource: String = JwglxtSession.SOURCE_DIRECT,
    val dataSourceMode: String = ExamCenterViewModel.DATA_SOURCE_PUBLIC,
    val grades: List<GradeItem> = emptyList(),
    val gradesLoading: Boolean = false,
    val gradesError: String? = null,
    val gradesFetchedAt: Long? = null,
    val gradeSemesterResults: List<GradeSemesterResult> = emptyList(),
    val missingGradeSemesters: List<GradeSemesterResult> = emptyList(),
    val newGradeCount: Int = 0,
    val schedule: JwglxtSchedule? = null,
    val scheduleLoading: Boolean = false,
    val scheduleError: String? = null,
    val scheduleFetchedAt: Long? = null,
    val scheduleImporting: Boolean = false,
    val scheduleImported: Boolean = false,
    val scheduleImportMessage: String? = null,
    val selectedScheduleSemester: Pair<String, String> = defaultCurrentScheduleSemester(),
    val availableScheduleSemesters: List<Pair<String, String>> = defaultAvailableScheduleSemesters(),
    val classrooms: List<JwglxtClassroom> = emptyList(),
    val allCampusClassrooms: List<JwglxtClassroom> = emptyList(),
    val classroomsLoading: Boolean = false,
    val classroomsError: String? = null,
    val classroomQuery: JwglxtClassroomQuery = JwglxtClassroomQuery(),
    val classroomOnlyBorrowable: Boolean = false,
    val classroomOnlyFavorites: Boolean = false,
    val favoriteClassroomIds: Set<String> = emptySet(),
    val classroomsFetchedAt: Long? = null,
    val syncStatusMessage: String? = null,
    val savedStudentId: String? = null,
    val pendingExamChanges: List<ExamArrangementChange> = emptyList(),
    val needsWebVpnLoginPrompt: Boolean = false,
    val hasSavedWebVpnCredential: Boolean = false,
    val silentWebVpnAutoAttempted: Boolean = false,
    val silentWebVpnLoggingIn: Boolean = false,
    val silentWebVpnError: String? = null
)

/**
 * AI 成绩分析弹窗的界面状态（仅内存保留，不落库）。
 */
data class GradeAnalysisUiState(
    val isOpen: Boolean = false,
    val filterLabel: String = "全部",
    val analyzedCount: Int = 0,
    val isLoading: Boolean = false,
    val resultText: String? = null,
    val errorMessage: String? = null,
    val needsAiConfig: Boolean = false,
    val lastAnalyzedSignature: String? = null
)

/**
 * 成绩学业概览统计结果。
 */
data class GradeOverview(
    val totalCredits: Float,
    val weightedGpa: Float?,
    val courseCount: Int,
    val gpaCourseCount: Int = 0,
    val semesterCount: Int = 0
)

/**
 * 计算总学分、按学分加权的平均绩点（仅计入 `gpa != null && gpa > 0` 的课程）、
 * 已出分门数、有绩点课程数与统计学期数。
 */
fun computeGradeOverview(grades: List<GradeItem>): GradeOverview {
    var totalCredits = 0.0
    var gpaCreditSum = 0.0
    var gpaWeightedSum = 0.0
    var gpaCourseCount = 0
    val semesterKeys = HashSet<String>()

    for (item in grades) {
        if (item.semesterKey.isNotBlank()) {
            semesterKeys.add(item.semesterKey)
        }
        val credit = item.credit?.takeIf { it > 0f }?.toDouble() ?: continue
        totalCredits += credit
        val gpa = item.gpa?.takeIf { it > 0f }?.toDouble() ?: continue
        gpaCreditSum += credit
        gpaWeightedSum += credit * gpa
        gpaCourseCount++
    }

    val weightedGpa = if (gpaCreditSum > 0.0) {
        (gpaWeightedSum / gpaCreditSum).toFloat()
    } else {
        null
    }

    return GradeOverview(
        totalCredits = totalCredits.toFloat(),
        weightedGpa = weightedGpa,
        courseCount = grades.size,
        gpaCourseCount = gpaCourseCount,
        semesterCount = semesterKeys.size
    )
}

private fun defaultAvailableScheduleSemesters(): List<Pair<String, String>> {
    val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    val current = JwglxtClient.calculateSemesterParams(today.year, today.month.number)
    val next = JwglxtClient.nextSemester(current.first, current.second)
    val recent = JwglxtClient.recentSemesters(
        today.year,
        today.month.number,
        ExamCenterViewModel.SCHEDULE_SEMESTER_COUNT
    )
    return (listOf(next) + recent).distinct()
}

private fun defaultCurrentScheduleSemester(): Pair<String, String> {
    val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    return JwglxtClient.calculateSemesterParams(today.year, today.month.number)
}
