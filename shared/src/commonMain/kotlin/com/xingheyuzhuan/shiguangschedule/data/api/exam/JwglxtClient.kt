package com.xingheyuzhuan.shiguangschedule.data.api.exam

import com.xingheyuzhuan.shiguangschedule.data.repository.JwglxtSession
import com.xingheyuzhuan.shiguangschedule.data.repository.JwglxtSessionRepository
import com.xingheyuzhuan.shiguangschedule.data.repository.WebVpnSession
import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single
import kotlin.concurrent.Volatile
import kotlin.time.Clock

/**
 * 南邮正方教务系统（jwglxt.njupt.edu.cn）直连客户端。
 *
 * 负责登录会话维持与个人考试安排查询，可直接获取包含考场与座位号的个人考试数据。
 */
@Single
class JwglxtClient(
    private val sessionRepository: JwglxtSessionRepository?,
    private val httpClient: HttpClient = defaultHttpClient
) {
    @Volatile
    private var defaultWebVpnSession: WebVpnSession? = null

    /**
     * 仅用于无会话持久化依赖的单元测试构造（支持可选注入 [WebVpnSession]）。
     */
    internal constructor(
        httpClient: HttpClient = defaultHttpClient,
        webVpnSession: WebVpnSession? = null
    ) : this(
        sessionRepository = null,
        httpClient = httpClient
    ) {
        this.defaultWebVpnSession = webVpnSession
    }
    /**
     * 解析后的考试时间结构。
     */
    internal data class ParsedExamTime(
        val date: String,
        val startTime: String?,
        val endTime: String?
    )

    private val sessionMutex = Mutex()

    @Volatile
    private var cookieStore: Map<String, String> = emptyMap()

    @Volatile
    private var loggedIn: Boolean = false

    @Volatile
    private var sessionSource: String = JwglxtSession.SOURCE_DIRECT

    @Volatile
    private var webVpnBaseUrl: String? = null

    companion object {
        private const val BASE_URL = "http://jwglxt.njupt.edu.cn"
        private const val WEBVPN_ORIGIN = "https://vpn.njupt.edu.cn:8443"
        private const val LOGIN_URL = "$BASE_URL/xtgl/login_slogin.html"
        private const val PUBLIC_KEY_URL = "$BASE_URL/xtgl/login_getPublicKey.html"
        private const val EXAM_PATH = "/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105"
        private const val EXAM_REFERER_PATH = "/kwgl/kscx_cxXsksxxIndex.html?gnmkdm=N358105&layout=default"
        private const val GRADE_PATH = "/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005"
        private const val GRADE_REFERER_PATH = "/cjcx/cjcx_cxDgXscj.html?gnmkdm=N305005&layout=default"
        private const val SCHEDULE_PATH = "/kbcx/xskbcx_cxXsgrkb.html?doType=query&gnmkdm=N2151"
        private const val SCHEDULE_REFERER_PATH = "/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N2151&layout=default"
        private const val CLASSROOM_PATH = "/cdjy/cdjy_cxKxcdlb.html?doType=query&gnmkdm=N2155"
        private const val CLASSROOM_REFERER_PATH = "/cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&layout=default"
        private const val EXAM_QUERY_URL = "$BASE_URL$EXAM_PATH"
        private const val EXAM_REFERER_URL = "$BASE_URL$EXAM_REFERER_PATH"
        private const val GRADE_QUERY_URL = "$BASE_URL$GRADE_PATH"
        private const val GRADE_REFERER_URL = "$BASE_URL$GRADE_REFERER_PATH"
        private const val SCHEDULE_QUERY_URL = "$BASE_URL$SCHEDULE_PATH"
        private const val SCHEDULE_REFERER_URL = "$BASE_URL$SCHEDULE_REFERER_PATH"
        private const val CLASSROOM_QUERY_URL = "$BASE_URL$CLASSROOM_PATH"
        private const val CLASSROOM_REFERER_URL = "$BASE_URL$CLASSROOM_REFERER_PATH"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private const val SESSION_MAX_AGE_MILLIS = 12L * 60L * 60L * 1000L

        /** 默认向前查询的学期数量（覆盖入学至今）。 */
        const val DEFAULT_GRADE_SEMESTER_COUNT = 12

        /** 校区 ID 常量：本部=1、仙林=2、锁金村=3（默认仙林）。 */
        const val CAMPUS_BENBU = "1"
        const val CAMPUS_XIANLIN = "2"
        const val CAMPUS_SUOJINCUN = "3"
        const val DEFAULT_CAMPUS_ID = CAMPUS_XIANLIN
        internal const val CLASSROOM_PAGE_SIZE = 400
        internal const val CLASSROOM_MAX_PAGES = 20

        internal val CAMPUS_OPTIONS: List<Pair<String, String>> = listOf(
            CAMPUS_XIANLIN to "仙林",
            CAMPUS_BENBU to "本部",
            CAMPUS_SUOJINCUN to "锁金村"
        )

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        private val INPUT_TAG_REGEX = Regex(
            """<input\b[^>]*>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val CSRF_NAME_OR_ID_REGEX = Regex(
            """\b(?:name|id)\s*=\s*["']csrftoken["']""",
            RegexOption.IGNORE_CASE
        )
        private val VALUE_ATTR_REGEX = Regex(
            """\bvalue\s*=\s*["']([^"']*)["']""",
            RegexOption.IGNORE_CASE
        )
        private val TIPS_ELEMENT_REGEX = Regex(
            """<(?:p|span|div)\b[^>]*\bid\s*=\s*["']tips["'][^>]*>(.*?)</(?:p|span|div)>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val DANGER_ELEMENT_REGEX = Regex(
            """<(?:p|span|div)\b[^>]*\bclass\s*=\s*["'][^"']*bg_danger[^"']*["'][^>]*>(.*?)</(?:p|span|div)>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        private val EXAM_TIME_REGEX = Regex(
            """(\d{4}-\d{2}-\d{2})\s*[(\（]?\s*(\d{1,2}:\d{2})\s*[-~—–]\s*(\d{1,2}:\d{2})\s*[)\）]?"""
        )
        private val DATE_REGEX = Regex("""\d{4}-\d{2}-\d{2}""")
        private val SECTION_RANGE_REGEX = Regex("""(\d+)\s*[-－~—–]\s*(\d+)""")
        private val SINGLE_NUMBER_REGEX = Regex("""(\d+)""")
        private val WEEK_SEGMENT_SPLIT_REGEX = Regex("""[,，;；、]+""")

        /**
         * 解析正方教务系统节次文本 `jc`。
         *
         * 示例：`"1-2节"` -> `(1, 2)`、`"3-4节"` -> `(3, 4)`、`"5节"` -> `(5, 5)`。
         */
        internal fun parseJcSections(raw: String): Pair<Int, Int>? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null

            val rangeMatch = SECTION_RANGE_REGEX.find(trimmed)
            if (rangeMatch != null) {
                val start = rangeMatch.groupValues[1].toIntOrNull() ?: return null
                val end = rangeMatch.groupValues[2].toIntOrNull() ?: return null
                if (start <= 0 || end <= 0) return null
                return minOf(start, end) to maxOf(start, end)
            }

            val single = SINGLE_NUMBER_REGEX.find(trimmed)?.groupValues?.get(1)?.toIntOrNull()
                ?: return null
            if (single <= 0) return null
            return single to single
        }

        /**
         * 解析正方教务系统周次文本 `zcd` 为升序周次集合。
         *
         * 支持单段（`"1-18周"`）、单双周（`"1-17周(单)"` / `"(双)"`）、单周（`"5周"`）
         * 以及逗号/分号分隔的多段合并（如 `"1-8周,10-16周"`、`"1-7周(单);10-16周(双)"`）。
         */
        internal fun parseZcdWeeks(raw: String): Set<Int> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptySet()

            val result = LinkedHashSet<Int>()
            val segments = trimmed.split(WEEK_SEGMENT_SPLIT_REGEX)
            for (segmentRaw in segments) {
                val segment = segmentRaw.trim()
                if (segment.isEmpty()) continue

                val isOddOnly = segment.contains("单")
                val isEvenOnly = segment.contains("双")

                val rangeMatch = SECTION_RANGE_REGEX.find(segment)
                if (rangeMatch != null) {
                    val startRaw = rangeMatch.groupValues[1].toIntOrNull() ?: continue
                    val endRaw = rangeMatch.groupValues[2].toIntOrNull() ?: continue
                    if (startRaw <= 0 || endRaw <= 0) continue
                    val start = minOf(startRaw, endRaw)
                    val end = maxOf(startRaw, endRaw)
                    for (week in start..end) {
                        val matchesParity = when {
                            isOddOnly && !isEvenOnly -> week % 2 == 1
                            isEvenOnly && !isOddOnly -> week % 2 == 0
                            else -> true
                        }
                        if (matchesParity) {
                            result.add(week)
                        }
                    }
                } else {
                    val single = SINGLE_NUMBER_REGEX.find(segment)?.groupValues?.get(1)?.toIntOrNull()
                        ?: continue
                    if (single <= 0) continue
                    val matchesParity = when {
                        isOddOnly && !isEvenOnly -> single % 2 == 1
                        isEvenOnly && !isOddOnly -> single % 2 == 0
                        else -> true
                    }
                    if (matchesParity) {
                        result.add(single)
                    }
                }
            }
            return result.sorted().toSet()
        }

        /**
         * 根据当前年月计算正方教务系统学年参数 `(xnm, xqm)`。
         *
         * 规则：9 月 - 次年 1 月为第一学期（`xqm=3`），2 - 8 月为第二学期（`xqm=12`）。
         * 其中 9 - 12 月学年取当年，1 - 8 月学年取前一年。
         */
        internal fun calculateSemesterParams(year: Int, month: Int): Pair<String, String> {
            val xnm = if (month >= 9) year else year - 1
            val xqm = if (month >= 9 || month == 1) "3" else "12"
            return xnm.toString() to xqm
        }

        /**
         * 计算指定 `(xnm, xqm)` 的上一学期。
         *
         * 规则：`xqm=3`（秋）→ 上一年 `xqm=12`（春）；`xqm=12`（春）→ 同年 `xqm=3`（秋）。
         */
        internal fun previousSemester(xnm: String, xqm: String): Pair<String, String> {
            return if (xqm == "3") {
                val prevYear = xnm.toIntOrNull()?.minus(1)?.toString() ?: xnm
                prevYear to "12"
            } else {
                xnm to "3"
            }
        }

        /**
         * 计算指定 `(xnm, xqm)` 的下一学期。
         *
         * 规则：`xqm=3`（第1学期/秋）→ 同年 `xqm=12`（春）；`xqm=12`（第2学期/春）→ 次年 `xqm=3`（秋）。
         */
        internal fun nextSemester(xnm: String, xqm: String): Pair<String, String> {
            return if (xqm == "3") {
                xnm to "12"
            } else {
                val nextYear = xnm.toIntOrNull()?.plus(1)?.toString() ?: xnm
                nextYear to "3"
            }
        }

        /**
         * 从指定年月所在学期起，按时间倒序生成连续 [count] 个 `(xnm, xqm)` 参数对。
         */
        internal fun recentSemesters(year: Int, month: Int, count: Int): List<Pair<String, String>> {
            if (count <= 0) return emptyList()
            val result = ArrayList<Pair<String, String>>(count)
            var current = calculateSemesterParams(year, month)
            repeat(count) {
                result.add(current)
                current = previousSemester(current.first, current.second)
            }
            return result
        }

        /**
         * 将 `(xnm, xqm)` 格式化为展示用学期名称（如 `"2024-2025 第1学期"`）。
         */
        internal fun formatSemesterLabel(xnm: String, xqm: String): String {
            val trimmedXnm = xnm.trim()
            val trimmedXqm = xqm.trim()
            val yearRange = trimmedXnm.toIntOrNull()?.let { "$it-${it + 1}" } ?: trimmedXnm
            val termText = when (trimmedXqm) {
                "3" -> "第1学期"
                "12" -> "第2学期"
                else -> trimmedXqm.takeIf { it.isNotEmpty() }?.let { "第${it}学期" }
            }
            return listOfNotNull(
                yearRange.takeIf { it.isNotEmpty() },
                termText
            ).joinToString(" ")
        }

        /**
         * 拼接 WebVPN 代理模式下的完整请求地址。
         *
         * 例如 `baseUrl = "/https/webvpn85b2..."`、`relativePath = "/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005"`
         * 会拼接为 `"https://vpn.njupt.edu.cn:8443/https/webvpn85b2.../cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005"`。
         */
        internal fun buildWebVpnUrl(baseUrl: String, relativePath: String): String {
            val trimmedBase = baseUrl.trim().trimEnd('/')
            val normalizedPath = if (relativePath.startsWith("/")) relativePath else "/$relativePath"
            return if (trimmedBase.startsWith("http://", ignoreCase = true) ||
                trimmedBase.startsWith("https://", ignoreCase = true)
            ) {
                "$trimmedBase$normalizedPath"
            } else {
                val prefixedBase = if (trimmedBase.startsWith("/")) trimmedBase else "/$trimmedBase"
                "$WEBVPN_ORIGIN$prefixedBase$normalizedPath"
            }
        }

        /**
         * 解析 HTTP Cookie 请求头字符串为键值对映射（不写入任何日志）。
         */
        internal fun parseCookieHeader(rawCookieHeader: String): Map<String, String> {
            if (rawCookieHeader.isBlank()) return emptyMap()
            val result = linkedMapOf<String, String>()
            for (part in rawCookieHeader.split(';')) {
                val trimmed = part.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx <= 0) continue
                val name = trimmed.substring(0, eqIdx).trim()
                val value = trimmed.substring(eqIdx + 1).trim()
                if (name.isEmpty()) continue
                val existingKey = result.keys.firstOrNull { it.equals(name, ignoreCase = true) }
                if (existingKey != null && existingKey != name) {
                    result.remove(existingKey)
                }
                result[name] = value
            }
            return result
        }

        val defaultHttpClient by lazy {
            HttpClient {
                expectSuccess = false
                followRedirects = false
                install(HttpTimeout) {
                    requestTimeoutMillis = 60_000
                    connectTimeoutMillis = 20_000
                    socketTimeoutMillis = 30_000
                }
            }
        }
    }

    /**
     * 判断当前是否已持有有效的教务系统登录态。
     */
    fun isLoggedIn(): Boolean =
        loggedIn && when (sessionSource) {
            JwglxtSession.SOURCE_WEBVPN ->
                cookieStore.isNotEmpty() && !webVpnBaseUrl.isNullOrBlank()
            else ->
                cookieStore.keys.any { it.equals("JSESSIONID", ignoreCase = true) }
        }

    /**
     * 判断当前是否持有校园网直连会话。
     */
    fun hasDirectSession(): Boolean =
        loggedIn &&
            sessionSource == JwglxtSession.SOURCE_DIRECT &&
            cookieStore.keys.any { it.equals("JSESSIONID", ignoreCase = true) }

    /**
     * 返回当前会话来源（`direct` 或 `webvpn`）。
     */
    fun getSessionSource(): String = sessionSource

    /**
     * 注入并持久化通过 WebVPN 页面登录后提取的会话 Cookie，以便后续复用。
     */
    suspend fun applyWebVpnSession(
        rawCookies: String,
        webVpnBaseUrl: String,
        studentId: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        val normalizedBaseUrl = webVpnBaseUrl.trim().trimEnd('/')
        val parsedCookies = parseCookieHeader(rawCookies)
        if (normalizedBaseUrl.isBlank() || parsedCookies.isEmpty()) {
            return@withContext false
        }

        sessionMutex.withLock {
            cookieStore = parsedCookies
            sessionSource = JwglxtSession.SOURCE_WEBVPN
            this@JwglxtClient.webVpnBaseUrl = normalizedBaseUrl
            loggedIn = true

            val jsessionId = parsedCookies.entries
                .firstOrNull { it.key.equals("JSESSIONID", ignoreCase = true) }
                ?.value
                .orEmpty()
            val now = Clock.System.now().toEpochMilliseconds()
            val basePrefix = com.xingheyuzhuan.shiguangschedule.ui.jwglxt.extractWebVpnBasePath(normalizedBaseUrl)
                ?: normalizedBaseUrl
            savePersistedWebVpnSessionSafely(
                WebVpnSession(
                    baseUrl = basePrefix,
                    cookie = rawCookies.trim(),
                    savedAt = now
                )
            )
            savePersistedSessionSafely(
                JwglxtSession(
                    jsessionId = jsessionId,
                    studentId = studentId.trim(),
                    savedAt = now,
                    source = JwglxtSession.SOURCE_WEBVPN,
                    webVpnCookies = rawCookies.trim(),
                    webVpnBaseUrl = normalizedBaseUrl
                )
            )
            true
        }
    }

    /**
     * 退出登录并清除本地会话与 Cookie。
     */
    suspend fun logout() {
        sessionMutex.withLock {
            clearSessionLocked()
            sessionRepository?.clear()
            sessionRepository?.clearWebVpnSession()
        }
    }

    /**
     * 从本地持久化存储恢复教务系统会话到内存。
     *
     * 若直连会话不存在、解密失败或超过 12 小时，会尝试恢复 8 小时有效期内的独立 WebVPN 会话。
     */
    suspend fun restoreSession(): Boolean = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            if (isLoggedIn()) {
                return@withLock true
            }
            val repo = sessionRepository ?: return@withLock false
            val now = Clock.System.now().toEpochMilliseconds()
            val session = repo.load()
            if (session != null) {
                val maxAge = if (session.source == JwglxtSession.SOURCE_WEBVPN) {
                    WebVpnSession.MAX_AGE_MILLIS
                } else {
                    SESSION_MAX_AGE_MILLIS
                }
                if (now - session.savedAt > maxAge) {
                    repo.clear()
                    clearSessionLocked()
                } else if (session.source == JwglxtSession.SOURCE_WEBVPN) {
                    val parsedCookies = parseCookieHeader(session.webVpnCookies.orEmpty())
                    val baseUrl = session.webVpnBaseUrl?.trim()?.trimEnd('/')
                    if (parsedCookies.isEmpty() || baseUrl.isNullOrBlank()) {
                        repo.clear()
                        clearSessionLocked()
                    } else {
                        cookieStore = parsedCookies
                        sessionSource = JwglxtSession.SOURCE_WEBVPN
                        webVpnBaseUrl = baseUrl
                        loggedIn = true
                        return@withLock true
                    }
                } else if (session.jsessionId.isBlank()) {
                    repo.clear()
                    clearSessionLocked()
                } else {
                    cookieStore = mapOf("JSESSIONID" to session.jsessionId)
                    sessionSource = JwglxtSession.SOURCE_DIRECT
                    webVpnBaseUrl = null
                    loggedIn = true
                    return@withLock true
                }
            }

            val validVpn = repo.loadValidWebVpnSession(now) ?: return@withLock false
            val parsedCookies = parseCookieHeader(validVpn.cookie)
            if (parsedCookies.isEmpty()) {
                repo.clearWebVpnSession()
                return@withLock false
            }
            cookieStore = parsedCookies
            sessionSource = JwglxtSession.SOURCE_WEBVPN
            webVpnBaseUrl = buildWebVpnUrl(validVpn.baseUrl, "").trimEnd('/')
            loggedIn = true
            true
        }
    }

    /**
     * 登录正方教务系统。
     *
     * @param studentId 学号
     * @param password 教务系统密码
     * @throws ExamSyncException 登录失败（账号或密码错误、需要验证码、网络异常等）时抛出
     */
    suspend fun login(studentId: String, password: String): Unit = withContext(Dispatchers.IO) {
        val trimmedId = studentId.trim()
        if (trimmedId.isEmpty() || password.isEmpty()) {
            throw ExamSyncException("学号或密码不能为空")
        }

        sessionMutex.withLock {
            clearSessionLocked()
            try {
                // 1. 请求登录页获取 csrftoken 与初始 JSESSIONID Cookie
                val loginPageResp = httpClient.get(LOGIN_URL) {
                    header(HttpHeaders.UserAgent, USER_AGENT)
                }
                updateCookiesLocked(loginPageResp)
                if (!loginPageResp.status.isSuccess()) {
                    throw ExamSyncException("教务系统暂时无法访问（HTTP ${loginPageResp.status.value}）")
                }
                val loginPageHtml = loginPageResp.bodyAsText()
                val csrfToken = extractCsrfToken(loginPageHtml)
                    ?: throw ExamSyncException("无法获取登录令牌，请稍后重试")

                // 2. 获取 RSA 公钥并加密密码
                val timestamp = Clock.System.now().toEpochMilliseconds()
                val publicKeyResp = httpClient.get("$PUBLIC_KEY_URL?time=$timestamp") {
                    header(HttpHeaders.UserAgent, USER_AGENT)
                    header("Referer", LOGIN_URL)
                    attachCookieHeaderLocked(this)
                }
                updateCookiesLocked(publicKeyResp)
                if (!publicKeyResp.status.isSuccess()) {
                    throw ExamSyncException("获取登录公钥失败（HTTP ${publicKeyResp.status.value}）")
                }
                val keyJson = json.parseToJsonElement(publicKeyResp.bodyAsText()).jsonObject
                val modulus = firstString(keyJson, "modulus")
                    ?: throw ExamSyncException("教务系统公钥数据异常")
                val exponent = firstString(keyJson, "exponent")
                    ?: throw ExamSyncException("教务系统公钥数据异常")

                val encryptedPassword = rsaEncryptPassword(password, modulus, exponent)

                // 3. 提交表单登录
                val loginPostResp = httpClient.post(LOGIN_URL) {
                    header(HttpHeaders.UserAgent, USER_AGENT)
                    header("Referer", LOGIN_URL)
                    header(HttpHeaders.Origin, BASE_URL)
                    attachCookieHeaderLocked(this)
                    setBody(
                        FormDataContent(
                            Parameters.build {
                                append("csrftoken", csrfToken)
                                append("yhm", trimmedId)
                                append("mm", encryptedPassword)
                                append("language", "zh_CN")
                            }
                        )
                    )
                }
                updateCookiesLocked(loginPostResp)

                val statusCode = loginPostResp.status.value
                if (statusCode in 300..399) {
                    val location = loginPostResp.headers[HttpHeaders.Location].orEmpty()
                    if (location.contains("index_initMenu", ignoreCase = true) ||
                        (location.isNotBlank() && !location.contains("login_slogin", ignoreCase = true))
                    ) {
                        val jsessionId = cookieStore.entries
                            .firstOrNull { it.key.equals("JSESSIONID", ignoreCase = true) }
                            ?.value
                            ?.takeIf { it.isNotBlank() }
                            ?: throw ExamSyncException("登录异常：未获取到会话 Cookie")
                        loggedIn = true
                        val now = Clock.System.now().toEpochMilliseconds()
                        savePersistedSessionSafely(
                            JwglxtSession(
                                jsessionId = jsessionId,
                                studentId = trimmedId,
                                savedAt = now
                            )
                        )
                        return@withLock
                    }
                    throw ExamSyncException("账号或密码错误")
                }

                if (statusCode in 200..299) {
                    val bodyHtml = loginPostResp.bodyAsText()
                    throw ExamSyncException(classifyLoginFailure(bodyHtml))
                }

                throw ExamSyncException("教务系统登录失败（HTTP $statusCode）")
            } catch (e: TimeoutCancellationException) {
                clearSessionLocked()
                throw ExamSyncException("网络失败：连接教务系统超时，教务系统仅对校园网或学校 VPN 开放", e)
            } catch (e: HttpRequestTimeoutException) {
                clearSessionLocked()
                throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
            } catch (e: CancellationException) {
                clearSessionLocked()
                throw e
            } catch (e: ExamSyncException) {
                clearSessionLocked()
                throw e
            } catch (e: Exception) {
                clearSessionLocked()
                throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
            }
        }
    }

    /**
     * 查询当前学期的个人考试安排（含考场与座位号）。
     *
     * @param webVpnSession 可选的 WebVPN 会话；传入时将通过 WebVPN 代理模式发起请求并附带 Cookie
     * @throws WebVpnSessionExpiredException WebVPN 会话失效（901 / 跳登录页 / 非 JSON）时抛出
     * @throws ExamSyncException 未登录、会话失效、网络失败或数据解析异常时抛出
     */
    suspend fun fetchPersonalExams(
        webVpnSession: WebVpnSession? = defaultWebVpnSession
    ): List<ExamImportItem> = withContext(Dispatchers.IO) {
        val activeVpnSession = webVpnSession?.takeIf { it.baseUrl.isNotBlank() && it.cookie.isNotBlank() }
        if (activeVpnSession == null && !isLoggedIn()) {
            throw ExamSyncException("请先登录教务系统")
        }

        sessionMutex.withLock {
            if (activeVpnSession == null && !isLoggedIn()) {
                throw ExamSyncException("请先登录教务系统")
            }

            try {
                val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                val (xnm, xqm) = calculateSemesterParams(today.year, today.month.number)
                val timestamp = Clock.System.now().toEpochMilliseconds().toString()
                val queryUrl = resolveQueryUrl(EXAM_PATH, EXAM_QUERY_URL, activeVpnSession)
                val refererUrl = resolveQueryUrl(EXAM_REFERER_PATH, EXAM_REFERER_URL, activeVpnSession)

                val response = httpClient.post(queryUrl) {
                    header(HttpHeaders.UserAgent, USER_AGENT)
                    header("X-Requested-With", "XMLHttpRequest")
                    header("Referer", refererUrl)
                    attachCookieForRequestLocked(this, activeVpnSession)
                    setBody(
                        FormDataContent(
                            Parameters.build {
                                append("xnm", xnm)
                                append("xqm", xqm)
                                append("ksmcdmb_id", "")
                                append("kch", "")
                                append("kc", "")
                                append("ksrq", "")
                                append("_search", "false")
                                append("nd", timestamp)
                                append("queryModel.showCount", "100")
                                append("queryModel.currentPage", "1")
                                append("queryModel.sortName", "")
                                append("queryModel.sortOrder", "asc")
                            }
                        )
                    )
                }
                if (activeVpnSession == null) {
                    updateCookiesLocked(response)
                }

                val bodyText = readAuthorizedBodyForRequestLocked(
                    response = response,
                    failurePrefix = "查询个人考试失败",
                    webVpnSession = activeVpnSession
                )
                parseExamsJson(bodyText)
            } catch (e: TimeoutCancellationException) {
                throw ExamSyncException("网络失败：查询个人考试超时，请确认已连接校园网或学校 VPN", e)
            } catch (e: HttpRequestTimeoutException) {
                throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: WebVpnSessionExpiredException) {
                throw e
            } catch (e: ExamSyncException) {
                throw e
            } catch (e: Exception) {
                throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
            }
        }
    }

    /**
     * 查询指定学年的指定学期个人成绩。
     *
     * @param xnm 学年参数，例如 `"2025"`
     * @param xqm 学期参数，`"3"` 表示第一学期（秋），`"12"` 表示第二学期（春）
     * @param webVpnSession 可选的 WebVPN 会话
     * @throws WebVpnSessionExpiredException WebVPN 会话失效时抛出
     * @throws ExamSyncException 未登录、会话失效、网络失败或数据解析异常时抛出
     */
    suspend fun fetchGrades(
        xnm: String,
        xqm: String,
        webVpnSession: WebVpnSession? = defaultWebVpnSession
    ): List<GradeItem> = withContext(Dispatchers.IO) {
        val activeVpnSession = webVpnSession?.takeIf { it.baseUrl.isNotBlank() && it.cookie.isNotBlank() }
        if (activeVpnSession == null && !isLoggedIn()) {
            throw ExamSyncException("请先登录教务系统")
        }

        sessionMutex.withLock {
            if (activeVpnSession == null && !isLoggedIn()) {
                throw ExamSyncException("请先登录教务系统")
            }
            fetchGradesLocked(xnm = xnm, xqm = xqm, webVpnSession = activeVpnSession)
        }
    }

    /**
     * 按当前学期往前推 [semesterCount] 个学期逐个查询成绩并合并。
     *
     * 学期递推规则：`(xnm, xqm="3") -> (xnm-1, "12")`，`(xnm, xqm="12") -> (xnm, "3")`。
     * 单个学期请求失败不会中断其余学期的查询。
     *
     * @param semesterCount 需要向前查询的学期数，默认 12 个学期
     * @param webVpnSession 可选的 WebVPN 会话
     * @throws WebVpnSessionExpiredException WebVPN 会话失效时抛出
     * @throws ExamSyncException 未登录或会话失效时抛出
     */
    suspend fun fetchRecentGrades(
        semesterCount: Int = DEFAULT_GRADE_SEMESTER_COUNT,
        webVpnSession: WebVpnSession? = defaultWebVpnSession
    ): List<GradeItem> = fetchRecentGradesDetailed(semesterCount, webVpnSession).first

    /**
     * 按当前学期往前推 [semesterCount] 个学期逐个查询成绩，并返回合并结果及每个学期的查询诊断信息。
     *
     * 单个学期请求失败时记录在 [GradeSemesterResult.error] 中并继续查询其余学期；
     * 若会话失效则立即中止并抛出 [ExamSyncException] 或 [WebVpnSessionExpiredException]。
     */
    suspend fun fetchRecentGradesDetailed(
        semesterCount: Int = DEFAULT_GRADE_SEMESTER_COUNT,
        webVpnSession: WebVpnSession? = defaultWebVpnSession
    ): Pair<List<GradeItem>, List<GradeSemesterResult>> = withContext(Dispatchers.IO) {
        if (semesterCount <= 0) return@withContext emptyList<GradeItem>() to emptyList()
        val activeVpnSession = webVpnSession?.takeIf { it.baseUrl.isNotBlank() && it.cookie.isNotBlank() }
        if (activeVpnSession == null && !isLoggedIn()) {
            throw ExamSyncException("请先登录教务系统")
        }

        sessionMutex.withLock {
            if (activeVpnSession == null && !isLoggedIn()) {
                throw ExamSyncException("请先登录教务系统")
            }

            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val semesters = recentSemesters(today.year, today.month.number, semesterCount)
            fetchGradesForSemesters(
                semesters = semesters,
                isSessionStillValid = {
                    if (activeVpnSession != null) true else isLoggedIn()
                }
            ) { xnm, xqm ->
                fetchGradesLocked(xnm = xnm, xqm = xqm, webVpnSession = activeVpnSession)
            }
        }
    }

    internal suspend fun fetchGradesForSemesters(
        semesters: List<Pair<String, String>>,
        isSessionStillValid: () -> Boolean = ::isLoggedIn,
        fetcher: suspend (xnm: String, xqm: String) -> List<GradeItem>
    ): Pair<List<GradeItem>, List<GradeSemesterResult>> {
        val merged = mutableListOf<GradeItem>()
        val results = ArrayList<GradeSemesterResult>(semesters.size)

        for ((xnm, xqm) in semesters) {
            val label = formatSemesterLabel(xnm, xqm)
            try {
                val items = fetcher(xnm, xqm)
                merged += items
                results += GradeSemesterResult(
                    xnm = xnm,
                    xqm = xqm,
                    label = label,
                    count = items.size,
                    error = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: WebVpnSessionExpiredException) {
                throw e
            } catch (e: Exception) {
                if (!isSessionStillValid()) {
                    throw e
                }
                val message = (e as? ExamSyncException)?.message
                    ?: e.message?.takeIf { it.isNotBlank() }
                    ?: "查询失败"
                results += GradeSemesterResult(
                    xnm = xnm,
                    xqm = xqm,
                    label = label,
                    count = 0,
                    error = message
                )
            }
        }

        val sortedGrades = merged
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

        return sortedGrades to results
    }

    private suspend fun fetchGradesLocked(
        xnm: String,
        xqm: String,
        webVpnSession: WebVpnSession? = null
    ): List<GradeItem> {
        try {
            val timestamp = Clock.System.now().toEpochMilliseconds().toString()
            val queryUrl = resolveQueryUrl(GRADE_PATH, GRADE_QUERY_URL, webVpnSession)
            val refererUrl = resolveQueryUrl(GRADE_REFERER_PATH, GRADE_REFERER_URL, webVpnSession)
            val response = httpClient.post(queryUrl) {
                header(HttpHeaders.UserAgent, USER_AGENT)
                header("X-Requested-With", "XMLHttpRequest")
                header("Referer", refererUrl)
                attachCookieForRequestLocked(this, webVpnSession)
                setBody(
                    FormDataContent(
                        Parameters.build {
                            append("xnm", xnm)
                            append("xqm", xqm)
                            append("kksj", "")
                            append("kcxz", "")
                            append("kcmc", "")
                            append("xsfs", "all")
                            append("_search", "false")
                            append("nd", timestamp)
                            append("queryModel.showCount", "100")
                            append("queryModel.currentPage", "1")
                            append("queryModel.sortName", "")
                            append("queryModel.sortOrder", "asc")
                        }
                    )
                )
            }
            if (webVpnSession == null) {
                updateCookiesLocked(response)
            }

            val bodyText = readAuthorizedBodyForRequestLocked(
                response = response,
                failurePrefix = "查询课程成绩失败",
                webVpnSession = webVpnSession
            )
            return parseGradesJson(bodyText, queryXnm = xnm, queryXqm = xqm)
        } catch (e: TimeoutCancellationException) {
            throw ExamSyncException("网络失败：查询课程成绩超时，请确认已连接校园网或学校 VPN", e)
        } catch (e: HttpRequestTimeoutException) {
            throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: WebVpnSessionExpiredException) {
            throw e
        } catch (e: ExamSyncException) {
            throw e
        } catch (e: Exception) {
            throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
        }
    }

    /**
     * 查询指定学年的指定学期个人课表。
     *
     * @param xnm 学年参数，例如 `"2026"`
     * @param xqm 学期参数，`"3"` 表示第一学期（秋），`"12"` 表示第二学期（春）
     * @param webVpnSession 可选的 WebVPN 会话
     * @throws WebVpnSessionExpiredException WebVPN 会话失效时抛出
     * @throws ExamSyncException 未登录、会话失效、网络失败或数据解析异常时抛出
     */
    suspend fun fetchSchedule(
        xnm: String,
        xqm: String,
        webVpnSession: WebVpnSession? = defaultWebVpnSession
    ): JwglxtSchedule = withContext(Dispatchers.IO) {
        val activeVpnSession = webVpnSession?.takeIf { it.baseUrl.isNotBlank() && it.cookie.isNotBlank() }
        if (activeVpnSession == null && !isLoggedIn()) {
            throw ExamSyncException("请先登录教务系统")
        }

        sessionMutex.withLock {
            if (activeVpnSession == null && !isLoggedIn()) {
                throw ExamSyncException("请先登录教务系统")
            }

            try {
                val queryUrl = resolveQueryUrl(SCHEDULE_PATH, SCHEDULE_QUERY_URL, activeVpnSession)
                val refererUrl = resolveQueryUrl(SCHEDULE_REFERER_PATH, SCHEDULE_REFERER_URL, activeVpnSession)
                val response = httpClient.post(queryUrl) {
                    header(HttpHeaders.UserAgent, USER_AGENT)
                    header("X-Requested-With", "XMLHttpRequest")
                    header("Referer", refererUrl)
                    attachCookieForRequestLocked(this, activeVpnSession)
                    setBody(
                        FormDataContent(
                            Parameters.build {
                                append("xnm", xnm)
                                append("xqm", xqm)
                                append("kzlx", "ck")
                            }
                        )
                    )
                }
                if (activeVpnSession == null) {
                    updateCookiesLocked(response)
                }

                val bodyText = readAuthorizedBodyForRequestLocked(
                    response = response,
                    failurePrefix = "查询个人课表失败",
                    webVpnSession = activeVpnSession
                )
                parseScheduleJson(bodyText, queryXnm = xnm, queryXqm = xqm)
            } catch (e: TimeoutCancellationException) {
                throw ExamSyncException("网络失败：查询个人课表超时，请确认已连接校园网或学校 VPN", e)
            } catch (e: HttpRequestTimeoutException) {
                throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: WebVpnSessionExpiredException) {
                throw e
            } catch (e: ExamSyncException) {
                throw e
            } catch (e: Exception) {
                throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
            }
        }
    }

    /**
     * 查询指定校区的可借用场地/教室列表，并在本地按 [query] 的筛选条件过滤。
     *
     * 默认单页拉取 400 条（仙林校区实测共 323 条，一页即可覆盖）；若 `totalResult > 400` 则自动翻页。
     *
     * @throws WebVpnSessionExpiredException WebVPN 会话失效时抛出
     * @throws ExamSyncException 未登录、会话失效、网络失败或数据解析异常时抛出
     */
    suspend fun fetchClassrooms(
        query: JwglxtClassroomQuery = JwglxtClassroomQuery(),
        webVpnSession: WebVpnSession? = defaultWebVpnSession
    ): List<JwglxtClassroom> = withContext(Dispatchers.IO) {
        val activeVpnSession = webVpnSession?.takeIf { it.baseUrl.isNotBlank() && it.cookie.isNotBlank() }
        if (activeVpnSession == null && !isLoggedIn()) {
            throw ExamSyncException("请先登录教务系统")
        }

        sessionMutex.withLock {
            if (activeVpnSession == null && !isLoggedIn()) {
                throw ExamSyncException("请先登录教务系统")
            }

            val campusId = query.campusId.trim().ifEmpty { DEFAULT_CAMPUS_ID }
            val allCampusItems = fetchClassroomsLocked(campusId, activeVpnSession)
            filterClassrooms(allCampusItems, query)
        }
    }

    private suspend fun fetchClassroomsLocked(
        campusId: String,
        webVpnSession: WebVpnSession? = null
    ): List<JwglxtClassroom> {
        try {
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val (xnm, xqm) = calculateSemesterParams(today.year, today.month.number)
            val dm = "$xnm-$xqm"
            val queryUrl = resolveQueryUrl(CLASSROOM_PATH, CLASSROOM_QUERY_URL, webVpnSession)
            val refererUrl = resolveQueryUrl(CLASSROOM_REFERER_PATH, CLASSROOM_REFERER_URL, webVpnSession)

            val collected = ArrayList<JwglxtClassroom>(CLASSROOM_PAGE_SIZE)
            var currentPage = 1
            while (currentPage <= CLASSROOM_MAX_PAGES) {
                val timestamp = Clock.System.now().toEpochMilliseconds().toString()
                val response = httpClient.post(queryUrl) {
                    header(HttpHeaders.UserAgent, USER_AGENT)
                    header("X-Requested-With", "XMLHttpRequest")
                    header("Referer", refererUrl)
                    attachCookieForRequestLocked(this, webVpnSession)
                    setBody(
                        FormDataContent(
                            Parameters.build {
                                append("xnm", xnm)
                                append("xqm", xqm)
                                append("dm", dm)
                                append("xqh_id", campusId)
                                append("lh", "")
                                append("cdlb_id", "")
                                append("cdejlb_id", "")
                                append("qszws", "")
                                append("jszws", "")
                                append("cdmc", "")
                                append("jyfs", "1")
                                append("qssj", "")
                                append("jssj", "")
                                append("sjfw1", "")
                                append("_search", "false")
                                append("nd", timestamp)
                                append("queryModel.showCount", CLASSROOM_PAGE_SIZE.toString())
                                append("queryModel.currentPage", currentPage.toString())
                                append("queryModel.sortName", "")
                                append("queryModel.sortOrder", "asc")
                            }
                        )
                    )
                }
                if (webVpnSession == null) {
                    updateCookiesLocked(response)
                }

                val bodyText = readAuthorizedBodyForRequestLocked(
                    response = response,
                    failurePrefix = "查询场地教室失败",
                    webVpnSession = webVpnSession
                )
                val pageResult = parseClassroomsPageJson(bodyText)
                if (pageResult.items.isEmpty()) break

                collected.addAll(pageResult.items)
                if (pageResult.totalResult <= CLASSROOM_PAGE_SIZE ||
                    collected.size >= pageResult.totalResult ||
                    pageResult.items.size < CLASSROOM_PAGE_SIZE
                ) {
                    break
                }
                currentPage++
            }

            return collected
                .distinctBy { item ->
                    item.id.takeIf { it.isNotBlank() } ?: "${item.campus}|${item.building}|${item.name}"
                }
                .sortedWith(
                    compareBy<JwglxtClassroom> { it.building }
                        .thenBy { it.name }
                )
        } catch (e: TimeoutCancellationException) {
            throw ExamSyncException("网络失败：查询场地教室超时，请确认已连接校园网或学校 VPN", e)
        } catch (e: HttpRequestTimeoutException) {
            throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: WebVpnSessionExpiredException) {
            throw e
        } catch (e: ExamSyncException) {
            throw e
        } catch (e: Exception) {
            throw ExamSyncException("网络失败：${classifyFetchError(e)}", e)
        }
    }

    /**
     * 统一响应状态与会话失效校验（支持直连会话与 WebVPN 会话）。
     *
     * 当处于 WebVPN 模式且响应为 3xx 重定向、401/403、`"901"`、HTML 登录页或非 JSON 时，
     * 清理持久化 WebVPN 会话并抛出 [WebVpnSessionExpiredException]。
     */
    private suspend fun readAuthorizedBodyForRequestLocked(
        response: HttpResponse,
        failurePrefix: String,
        webVpnSession: WebVpnSession?
    ): String {
        if (webVpnSession == null) {
            return readAuthorizedBodyLocked(response, failurePrefix)
        }

        val statusCode = response.status.value
        if (statusCode in 300..399 || statusCode == 401 || statusCode == 403) {
            clearPersistedWebVpnSessionSafely()
            throw WebVpnSessionExpiredException()
        }
        if (!response.status.isSuccess()) {
            throw ExamSyncException("$failurePrefix（HTTP $statusCode）")
        }

        val bodyText = response.bodyAsText()
        if (isWebVpnSessionExpiredBody(bodyText)) {
            clearPersistedWebVpnSessionSafely()
            throw WebVpnSessionExpiredException()
        }
        return bodyText
    }

    /**
     * 统一响应状态与会话失效校验。
     *
     * 当 HTTP 状态为重定向/未授权、正文为 HTML 登录页、或正文为 `"901"`（或以 `"901"` 开头）时，
     * 清除内存与持久化会话并将 `loggedIn` 置为 `false`，抛出 [ExamSyncException]。
     */
    private suspend fun readAuthorizedBodyLocked(
        response: HttpResponse,
        failurePrefix: String
    ): String {
        val statusCode = response.status.value
        if (statusCode in 300..399 || statusCode == 401 || statusCode == 403) {
            clearSessionLocked()
            clearPersistedSessionSafely()
            throw ExamSyncException("教务系统会话已过期，请重新登录")
        }
        if (!response.status.isSuccess()) {
            throw ExamSyncException("$failurePrefix（HTTP $statusCode）")
        }

        val bodyText = response.bodyAsText()
        if (isSessionInvalidBody(bodyText)) {
            clearSessionLocked()
            clearPersistedSessionSafely()
            throw ExamSyncException("教务系统会话已过期，请重新登录")
        }
        return bodyText
    }

    internal fun isSessionInvalidBody(bodyText: String): Boolean {
        val trimmed = bodyText.trim()
        return trimmed == "901" || trimmed.startsWith("901") || trimmed.startsWith("<")
    }

    internal fun isWebVpnSessionExpiredBody(bodyText: String): Boolean {
        val trimmed = bodyText.trim()
        if (trimmed.isEmpty()) return true
        if (isSessionInvalidBody(trimmed)) return true
        if (trimmed.contains("login_slogin", ignoreCase = true) ||
            trimmed.contains("enlink/sso", ignoreCase = true) ||
            trimmed.contains("user-login", ignoreCase = true)
        ) {
            return true
        }
        val parsed = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return true
        return parsed !is JsonObject && parsed !is JsonArray
    }

    internal fun calculateSemesterParams(year: Int, month: Int): Pair<String, String> =
        Companion.calculateSemesterParams(year, month)

    internal fun previousSemester(xnm: String, xqm: String): Pair<String, String> =
        Companion.previousSemester(xnm, xqm)

    internal fun nextSemester(xnm: String, xqm: String): Pair<String, String> =
        Companion.nextSemester(xnm, xqm)

    internal fun recentSemesters(year: Int, month: Int, count: Int): List<Pair<String, String>> =
        Companion.recentSemesters(year, month, count)

    /**
     * 解析正方教务系统个人课表 JSON 响应并映射为 [JwglxtSchedule]。
     */
    internal fun parseScheduleJson(
        jsonText: String,
        queryXnm: String = "",
        queryXqm: String = ""
    ): JwglxtSchedule {
        val root = try {
            json.parseToJsonElement(jsonText).jsonObject
        } catch (e: Exception) {
            throw ExamSyncException("教务系统返回课表数据格式异常", e)
        }

        val xsxx = root["xsxx"] as? JsonObject
        val studentName = xsxx?.let { firstString(it, "XM", "xm") }
        val major = xsxx?.let { firstString(it, "ZYMC", "zymc") }
        val studentClassName = xsxx?.let { firstString(it, "BJMC", "bjmc") }
        val studentId = xsxx?.let { firstString(it, "XH", "xh", "XHID", "xh_id") }
        val college = xsxx?.let { firstString(it, "XYMC", "xymc", "JGMC", "jgmc", "XY", "xy") }
            ?: firstString(root, "xymc", "XYMC", "college", "title")
        val grade = xsxx?.let { firstString(it, "NJMC", "njmc", "NJDM_ID", "njdm_id") }
        val kcms = xsxx?.let { firstString(it, "KCMS", "kcms")?.toIntOrNull() }
        val resolvedXnm = xsxx?.let { firstString(it, "XNM", "xnm") } ?: queryXnm
        val resolvedXqm = xsxx?.let { firstString(it, "XQM", "xqm") } ?: queryXqm

        val kbArray = (root["kbList"] ?: root["items"] ?: root["rows"])?.jsonArray
        val entries = if (kbArray == null) {
            emptyList()
        } else {
            val parsed = ArrayList<JwglxtScheduleEntry>(kbArray.size)
            for (element in kbArray) {
                val obj = element as? JsonObject ?: continue
                val entry = mapJsonObjectToScheduleEntry(obj) ?: continue
                parsed.add(entry)
            }
            parsed.sortedWith(
                compareBy<JwglxtScheduleEntry> { it.weekday }
                    .thenBy { it.startSection }
                    .thenBy { it.endSection }
                    .thenBy { it.courseName }
            )
        }

        val courseCount = kcms ?: entries
            .map { it.courseCode?.takeIf(String::isNotBlank) ?: it.courseName }
            .distinct()
            .size

        return JwglxtSchedule(
            entries = entries,
            studentName = studentName,
            major = major,
            className = studentClassName,
            studentId = studentId,
            college = college,
            grade = grade,
            courseCount = courseCount,
            xnm = resolvedXnm,
            xqm = resolvedXqm
        )
    }

    /**
     * 将单条课表 `kbList` JSON 对象映射为 [JwglxtScheduleEntry]。
     */
    internal fun mapJsonObjectToScheduleEntry(obj: JsonObject): JwglxtScheduleEntry? {
        val courseName = firstString(obj, "kcmc", "kc", "courseName") ?: return null
        val weekday = firstString(obj, "xqj", "weekday")?.toIntOrNull()?.takeIf { it in 1..7 }
            ?: return null
        val jcRaw = firstString(obj, "jc", "jcs", "section") ?: return null
        val (startSection, endSection) = parseJcSections(jcRaw) ?: return null
        val weekText = firstString(obj, "zcd", "weekText") ?: ""
        val weeks = parseZcdWeeks(weekText)

        return JwglxtScheduleEntry(
            courseName = courseName,
            teacher = firstString(obj, "xm", "jsxm", "teacher"),
            classroom = firstString(obj, "cdmc", "cd", "classroom"),
            campus = firstString(obj, "xqmc", "cdxqmc", "campus"),
            weekday = weekday,
            startSection = startSection,
            endSection = endSection,
            weeks = weeks,
            weekText = weekText,
            courseCode = firstString(obj, "kch", "kch_id", "courseCode"),
            className = firstString(obj, "jxbmc", "jxb", "className"),
            credit = firstString(obj, "xf", "credit")
        )
    }

    /**
     * 场地列表单页解析结果（含总数用于判断是否需要翻页）。
     */
    internal data class ClassroomPageResult(
        val totalResult: Int,
        val items: List<JwglxtClassroom>
    )

    /**
     * 解析正方教务系统场地/教室分页 JSON 响应。
     */
    internal fun parseClassroomsPageJson(jsonText: String): ClassroomPageResult {
        val root = try {
            json.parseToJsonElement(jsonText).jsonObject
        } catch (e: Exception) {
            throw ExamSyncException("教务系统返回场地数据格式异常", e)
        }

        val totalResult = firstString(root, "totalResult", "totalCount")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val itemsArray = (root["items"] ?: root["rows"])?.jsonArray
        val items = if (itemsArray == null) {
            emptyList()
        } else {
            val result = ArrayList<JwglxtClassroom>(itemsArray.size)
            for (element in itemsArray) {
                val obj = element as? JsonObject ?: continue
                val classroom = mapJsonObjectToClassroom(obj) ?: continue
                result.add(classroom)
            }
            result
        }
        return ClassroomPageResult(
            totalResult = maxOf(totalResult, items.size),
            items = items
        )
    }

    /**
     * 解析正方教务系统场地/教室列表 JSON 响应。
     */
    internal fun parseClassroomsJson(jsonText: String): List<JwglxtClassroom> =
        parseClassroomsPageJson(jsonText).items

    private fun mapJsonObjectToClassroom(obj: JsonObject): JwglxtClassroom? {
        val name = firstString(obj, "cdmc", "cdbh") ?: return null
        return JwglxtClassroom(
            name = name,
            building = firstString(obj, "jxlmc") ?: "",
            category = firstString(obj, "cdlbmc") ?: "",
            seats = parseClassroomSeats(firstString(obj, "zws")),
            borrowable = parseClassroomFlagYes(firstString(obj, "sfkjy")),
            schedulable = parseClassroomFlagYes(firstString(obj, "sfkpk")),
            campus = firstString(obj, "xqmc") ?: "",
            remark = firstString(obj, "bz") ?: "",
            id = firstString(obj, "cd_id", "cdbh") ?: "",
            categoryId = firstString(obj, "cdlb_id") ?: ""
        )
    }

    internal fun parseClassroomSeats(raw: String?): Int? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return trimmed.toIntOrNull()?.takeIf { it >= 0 }
    }

    internal fun parseClassroomFlagYes(raw: String?): Boolean = raw?.trim() == "是"

    /**
     * 解析正方教务系统个人成绩 JSON 响应并映射为 [GradeItem] 列表。
     */
    internal fun parseGradesJson(
        jsonText: String,
        queryXnm: String = "",
        queryXqm: String = ""
    ): List<GradeItem> {
        val root = try {
            json.parseToJsonElement(jsonText).jsonObject
        } catch (e: Exception) {
            throw ExamSyncException("教务系统返回成绩数据格式异常", e)
        }

        val itemsArray = (root["items"] ?: root["rows"] ?: root["data"])?.jsonArray
            ?: return emptyList()

        val results = ArrayList<GradeItem>(itemsArray.size)
        for (element in itemsArray) {
            val obj = element as? JsonObject ?: continue
            val item = mapJsonObjectToGradeItem(obj, queryXnm = queryXnm, queryXqm = queryXqm) ?: continue
            results.add(item)
        }
        return results
    }

    /**
     * 将单条成绩 JSON 对象映射为 [GradeItem]，兼容字符串数字、等级制成绩与空百分制字段。
     */
    internal fun mapJsonObjectToGradeItem(
        obj: JsonObject,
        queryXnm: String = "",
        queryXqm: String = ""
    ): GradeItem? {
        val courseName = firstString(obj, "kcmc", "kc", "courseName") ?: return null
        val credit = firstString(obj, "xf", "credit")?.toFloatOrNull()
        // jd 为空、"--"、"0" 或 "0.0" 时统一按无绩点处理
        val gpa = firstString(obj, "jd", "gpa")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "--" }
            ?.toFloatOrNull()
            ?.takeIf { it > 0f }
        val score = firstString(obj, "cj", "score")
        val scoreNumeric = firstString(obj, "bfzcj", "scoreNumeric")?.toFloatOrNull()

        val khfsmc = firstString(obj, "khfsmc")
        val ksxz = firstString(obj, "ksxz")
        val xfjd = firstString(obj, "xfjd")
        val scoreDetail = listOfNotNull(
            khfsmc,
            ksxz,
            xfjd?.let { "学分绩点 $it" }
        ).joinToString(" · ").ifBlank { null }

        val courseType = firstString(obj, "kcxzmc", "kcxz", "courseType")
        val teacherRaw = firstString(obj, "jsxm", "jsxx", "jsmc", "teacher")
        val teacher = teacherRaw
            ?.split(',', '，')
            ?.map { part ->
                val trimmed = part.trim()
                if (trimmed.contains('/')) trimmed.substringAfter('/').trim().ifEmpty { trimmed } else trimmed
            }
            ?.filter { it.isNotEmpty() }
            ?.joinToString(" / ")
            ?.ifBlank { null }
        val college = firstString(obj, "kkbmmc", "kkxy", "college")
        val courseCode = firstString(obj, "kch", "kch_id", "kcdm", "courseCode")

        val itemXnm = firstString(obj, "xnm") ?: queryXnm
        val itemXqm = firstString(obj, "xqm") ?: queryXqm
        val academicYear = firstString(obj, "xnmmc")
            ?: itemXnm.toIntOrNull()?.let { "$it-${it + 1}" }
            ?: itemXnm.ifBlank { null }
        val semester = firstString(obj, "xqmmc")
            ?: when (itemXqm) {
                "3" -> "1"
                "12" -> "2"
                else -> itemXqm.ifBlank { null }
            }
        val termOrder = when (itemXqm) {
            "3" -> "1"
            "12" -> "2"
            else -> semester.orEmpty()
        }
        val semesterKey = listOfNotNull(
            academicYear?.takeIf { it.isNotBlank() },
            termOrder.takeIf { it.isNotBlank() }
        ).joinToString("-").ifBlank { "$itemXnm-$itemXqm" }

        return GradeItem(
            courseName = courseName,
            credit = credit,
            gpa = gpa,
            score = score,
            scoreNumeric = scoreNumeric,
            scoreDetail = scoreDetail,
            courseType = courseType,
            teacher = teacher,
            college = college,
            courseCode = courseCode,
            academicYear = academicYear,
            semester = semester,
            semesterKey = semesterKey
        )
    }

    /**
     * 解析正方教务系统个人考试 JSON 响应并映射为 [ExamImportItem] 列表。
     */
    internal fun parseExamsJson(jsonText: String): List<ExamImportItem> {
        val root = try {
            json.parseToJsonElement(jsonText).jsonObject
        } catch (e: Exception) {
            throw ExamSyncException("教务系统返回数据格式异常", e)
        }

        val itemsArray = (root["items"] ?: root["rows"] ?: root["data"])?.jsonArray
            ?: return emptyList()

        val results = ArrayList<ExamImportItem>(itemsArray.size)
        for (element in itemsArray) {
            val obj = element as? JsonObject ?: continue
            val item = mapJsonObjectToExamItem(obj) ?: continue
            results.add(item)
        }

        return results
            .distinct()
            .sortedWith(
                compareBy<ExamImportItem> { it.date }
                    .thenBy { it.startTime ?: "99:99" }
                    .thenBy { it.courseName }
            )
    }

    /**
     * 将单条考试 JSON 对象映射为 [ExamImportItem]，字段名做多候选容错。
     */
    internal fun mapJsonObjectToExamItem(obj: JsonObject): ExamImportItem? {
        val courseName = firstString(obj, "kcmc", "kc", "kcmc_cx", "courseName") ?: return null
        val rawTime = firstString(obj, "kssj", "ksrq", "kssjmc", "examTime") ?: return null
        val parsedTime = parseExamTime(rawTime) ?: return null

        val location = firstString(obj, "cdmc", "kscd", "ksdd", "cdbh", "cd", "location")
        // 南邮实际字段为 jsxx（工号/姓名），兼容旧候选
        val teacherRaw = firstString(obj, "jsxx", "jsmc", "rkjs", "jsxm", "teacher")
        val teacher = teacherRaw
            ?.split(',', '，')
            ?.map { it.substringAfter('/').trim() }
            ?.filter { it.isNotEmpty() }
            ?.joinToString(" / ")
        val seat = firstString(obj, "zwh", "kczwh", "zw", "seat")
        val courseCode = firstString(obj, "kch", "kch_id", "kcdm", "courseCode")
        val campus = firstString(obj, "cdxqmc", "xqmc", "campus")
        val college = firstString(obj, "kkxy", "kkbmmc", "college")
        // 无座位号时用考试名称（南邮实际无 zwh 字段）
        val examName = firstString(obj, "ksmc", "examName")

        val note = seat?.let {
            if (it.startsWith("座位")) it else "座位号 $it"
        } ?: examName

        return ExamImportItem(
            courseName = courseName,
            date = parsedTime.date,
            startTime = parsedTime.startTime,
            endTime = parsedTime.endTime,
            location = location,
            teacher = teacher,
            note = note,
            campus = campus,
            courseCode = courseCode,
            college = college,
            sourceKind = "jwglxt",
            matchState = ExamMatchState.Matched,
            seat = seat
        )
    }

    /**
     * 解析正方教务系统考试时间字符串，兼容 `"2026-12-16(13:30-15:20)"` 与 `"2026-12-16 13:30-15:20"` 等格式。
     */
    internal fun parseExamTime(raw: String): ParsedExamTime? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val match = EXAM_TIME_REGEX.find(trimmed)
        if (match != null) {
            return ParsedExamTime(
                date = match.groupValues[1],
                startTime = padHour(match.groupValues[2]),
                endTime = padHour(match.groupValues[3])
            )
        }

        val dateOnly = DATE_REGEX.find(trimmed)?.value ?: return null
        return ParsedExamTime(date = dateOnly, startTime = null, endTime = null)
    }

    /**
     * 从登录页 HTML 中提取 `csrftoken` 隐藏表单值。
     */
    internal fun extractCsrfToken(html: String): String? {
        for (match in INPUT_TAG_REGEX.findAll(html)) {
            val tag = match.value
            if (!CSRF_NAME_OR_ID_REGEX.containsMatchIn(tag)) continue
            val value = VALUE_ATTR_REGEX.find(tag)?.groupValues?.get(1)?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        return null
    }

    private fun classifyLoginFailure(html: String): String {
        val tip = extractTipText(html)
        return when {
            tip.contains("验证码") -> "需要验证码，请稍后重试"
            tip.contains("用户名或密码") ||
                tip.contains("账号或密码") ||
                tip.contains("密码不正确") ||
                tip.contains("密码错误") ||
                tip.contains("不存在") -> "账号或密码错误"
            tip.isNotEmpty() -> tip
            html.contains("请输入验证码") || html.contains("验证码错误") -> "需要验证码，请稍后重试"
            else -> "账号或密码错误"
        }
    }

    private fun extractTipText(html: String): String {
        val raw = TIPS_ELEMENT_REGEX.find(html)?.groupValues?.get(1)
            ?: DANGER_ELEMENT_REGEX.find(html)?.groupValues?.get(1)
            ?: return ""
        return raw
            .replace(HTML_TAG_REGEX, " ")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    private fun resolveQueryUrl(
        relativePath: String,
        directUrl: String,
        webVpnSession: WebVpnSession?
    ): String {
        if (webVpnSession != null) {
            return buildWebVpnUrl(webVpnSession.baseUrl, relativePath)
        }
        return activeWebVpnBaseUrl()?.let { "$it$relativePath" } ?: directUrl
    }

    private fun attachCookieForRequestLocked(
        builder: io.ktor.client.request.HttpRequestBuilder,
        webVpnSession: WebVpnSession?
    ) {
        if (webVpnSession != null) {
            val cookie = webVpnSession.cookie.trim()
            if (cookie.isNotEmpty()) {
                builder.header(HttpHeaders.Cookie, cookie)
            }
            return
        }
        attachCookieHeaderLocked(builder)
    }

    private suspend fun savePersistedWebVpnSessionSafely(session: WebVpnSession) {
        try {
            sessionRepository?.saveWebVpnSession(session)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 持久化写入失败时保留当前内存会话
        }
    }

    private suspend fun clearPersistedWebVpnSessionSafely() {
        try {
            sessionRepository?.clearWebVpnSession()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 忽略清理异常，避免覆盖会话失效异常
        }
    }

    private fun activeWebVpnBaseUrl(): String? =
        webVpnBaseUrl?.takeIf { sessionSource == JwglxtSession.SOURCE_WEBVPN && it.isNotBlank() }

    private fun clearSessionLocked() {
        loggedIn = false
        cookieStore = emptyMap()
        sessionSource = JwglxtSession.SOURCE_DIRECT
        webVpnBaseUrl = null
    }

    private suspend fun savePersistedSessionSafely(session: JwglxtSession) {
        try {
            sessionRepository?.save(session)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 持久化写入失败时保留当前内存会话
        }
    }

    private suspend fun clearPersistedSessionSafely() {
        try {
            sessionRepository?.clear()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 忽略清理异常，避免覆盖业务失效提示
        }
    }

    private fun updateCookiesLocked(response: HttpResponse) {
        val setCookies = response.headers.getAll(HttpHeaders.SetCookie) ?: return
        val updated = cookieStore.toMutableMap()
        for (raw in setCookies) {
            val pair = raw.substringBefore(';').trim()
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) continue
            val name = pair.substring(0, eqIdx).trim()
            val value = pair.substring(eqIdx + 1).trim()
            if (name.isEmpty()) continue

            // 移除同名旧键（忽略大小写），避免重复发送
            val existingKey = updated.keys.firstOrNull { it.equals(name, ignoreCase = true) }
            if (existingKey != null && existingKey != name) {
                updated.remove(existingKey)
            }

            if (value.isEmpty() || value.equals("deleteMe", ignoreCase = true)) {
                updated.remove(name)
            } else {
                updated[name] = value
            }
        }
        cookieStore = updated
    }

    private fun attachCookieHeaderLocked(builder: io.ktor.client.request.HttpRequestBuilder) {
        val current = cookieStore
        if (current.isEmpty()) return
        builder.header(
            HttpHeaders.Cookie,
            current.entries.joinToString("; ") { "${it.key}=${it.value}" }
        )
    }

    private fun firstString(obj: JsonObject, vararg keys: String): String? {
        for (key in keys) {
            val primitive = obj[key] as? JsonPrimitive ?: continue
            val value = primitive.contentOrNull?.trim()
            if (!value.isNullOrEmpty() && !value.equals("null", ignoreCase = true)) {
                return value
            }
        }
        return null
    }

    private fun padHour(hhmm: String): String {
        val colon = hhmm.indexOf(':')
        return if (colon == 1) "0$hhmm" else hhmm
    }

    /**
     * 将教务系统请求异常归类为可展示给用户的简短中文原因。
     */
    private fun classifyFetchError(e: Throwable): String {
        val chain = buildList {
            var current: Throwable? = e
            var depth = 0
            while (current != null && depth < 10) {
                add(current)
                current = current.cause
                depth++
            }
        }
        return when {
            chain.any(::isConnectTimeoutError) -> "连接教务系统超时，教务系统仅对校园网或学校 VPN 开放"
            chain.any(::isSocketTimeoutError) -> "教务系统无响应，请确认已连接校园网或学校 VPN"
            chain.any(::isUnknownHostError) -> "无法解析教务系统域名，教务系统仅对校园网或学校 VPN 开放"
            chain.any(::isSslError) -> "HTTPS 握手失败"
            chain.any { it::class.simpleName == "ConnectException" } -> "无法连接教务系统服务器，请确认已连接校园网或学校 VPN"
            else -> {
                val msg = e.message?.replace(WHITESPACE_REGEX, " ")?.trim().orEmpty()
                if (msg.isNotEmpty()) msg.take(80) else (e::class.simpleName ?: "请求异常")
            }
        }
    }

    private fun isConnectTimeoutError(t: Throwable): Boolean {
        if (t is ConnectTimeoutException) return true
        val simpleName = t::class.simpleName.orEmpty()
        if (simpleName == "ConnectTimeoutException") return true
        if (t is SocketTimeoutException || simpleName == "SocketTimeoutException") {
            val msg = t.message.orEmpty()
            if (msg.contains("connect", ignoreCase = true)) return true
        }
        return false
    }

    private fun isSocketTimeoutError(t: Throwable): Boolean {
        if (t is HttpRequestTimeoutException ||
            t is SocketTimeoutException ||
            t is TimeoutCancellationException
        ) {
            return true
        }
        val simpleName = t::class.simpleName.orEmpty()
        return simpleName == "SocketTimeoutException" ||
            simpleName == "HttpRequestTimeoutException" ||
            simpleName == "TimeoutCancellationException"
    }

    private fun isUnknownHostError(t: Throwable): Boolean {
        val simpleName = t::class.simpleName.orEmpty()
        if (simpleName == "UnknownHostException") return true
        val msg = t.message.orEmpty()
        return msg.contains("Unable to resolve host", ignoreCase = true) ||
            msg.contains("UnknownHostException", ignoreCase = true)
    }

    private fun isSslError(t: Throwable): Boolean {
        val simpleName = t::class.simpleName.orEmpty()
        return (simpleName.contains("SSL", ignoreCase = true) && simpleName.endsWith("Exception")) ||
            simpleName == "CertificateException" ||
            simpleName == "CertPathValidatorException"
    }
}
