package top.zzemy.youke.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.annotation.Single
import top.zzemy.youke.data.api.exam.ExamSyncException
import top.zzemy.youke.data.api.exam.JwglxtClassroom
import top.zzemy.youke.data.api.exam.JwglxtClassroomQuery
import top.zzemy.youke.data.api.exam.JwglxtClient
import top.zzemy.youke.data.api.exam.WebVpnSessionExpiredException
import top.zzemy.youke.data.api.exam.filterClassrooms
import kotlin.time.Clock

/**
 * 教务空教室/场地查询结果。
 */
data class JwglxtClassroomFetchResult(
    val allCampusClassrooms: List<JwglxtClassroom>,
    val classrooms: List<JwglxtClassroom>,
    val fetchedAt: Long,
    val usedWebVpn: Boolean,
    val sessionSource: String,
    val fromCache: Boolean
)

/**
 * 教务 WebVPN 回退调用结果。
 */
data class JwglxtFallbackResult<T>(
    val value: T,
    val usedWebVpn: Boolean,
    val sessionSource: String
)

/**
 * 教务空教室/场地可复用仓库。
 *
 * 封装会话恢复、直连优先 + WebVPN 静默回退、按校区内存缓存与本地筛选逻辑，
 * 供教务页 [top.zzemy.youke.ui.exam.ExamCenterViewModel] 与 AI 助手共用。
 */
@Single
class JwglxtClassroomRepository(
    private val jwglxtClient: JwglxtClient,
    private val jwglxtSessionRepository: JwglxtSessionRepository
) {
    private data class CachedCampusClassrooms(
        val items: List<JwglxtClassroom>,
        val fetchedAt: Long,
        val usedWebVpn: Boolean,
        val sessionSource: String
    )

    private val cacheMutex = Mutex()
    private val cachedByCampus = mutableMapOf<String, CachedCampusClassrooms>()

    /**
     * 判断当前是否存在可用的直连会话或有效 WebVPN 会话。
     */
    suspend fun hasAnyJwglxtSession(): Boolean =
        jwglxtClient.isLoggedIn() ||
            runCatching { jwglxtSessionRepository.loadValidWebVpnSession() != null }.getOrDefault(false)

    /**
     * 尝试从持久化存储恢复教务会话，并返回恢复后是否具备可用会话。
     */
    suspend fun ensureSessionAvailable(): Boolean {
        if (!jwglxtClient.isLoggedIn()) {
            runCatching { jwglxtClient.restoreSession() }
        }
        return hasAnyJwglxtSession()
    }

    /**
     * 统一教务数据请求执行器：
     * 1. 若存在校园网直连会话，优先直连；
     * 2. 直连失败（或无直连会话）且存在 8 小时内有效 WebVPN 会话，自动走 WebVPN 重试；
     * 3. WebVPN 会话失效时清理本地持久化 WebVPN 会话并抛出 [WebVpnSessionExpiredException]。
     */
    suspend fun <T> executeWithWebVpnFallback(
        directCall: suspend () -> T,
        webVpnCall: suspend (WebVpnSession) -> T
    ): JwglxtFallbackResult<T> {
        if (jwglxtClient.hasDirectSession()) {
            try {
                val value = directCall()
                return JwglxtFallbackResult(
                    value = value,
                    usedWebVpn = false,
                    sessionSource = jwglxtClient.getSessionSource()
                )
            } catch (e: CancellationException) {
                throw e
            } catch (directError: Exception) {
                val vpnSession = runCatching { jwglxtSessionRepository.loadValidWebVpnSession() }
                    .getOrNull()
                    ?: throw directError
                return try {
                    val value = webVpnCall(vpnSession)
                    JwglxtFallbackResult(
                        value = value,
                        usedWebVpn = true,
                        sessionSource = JwglxtSession.SOURCE_WEBVPN
                    )
                } catch (expired: WebVpnSessionExpiredException) {
                    runCatching { jwglxtSessionRepository.clearWebVpnSession() }
                    throw expired
                }
            }
        }

        val vpnSession = runCatching { jwglxtSessionRepository.loadValidWebVpnSession() }.getOrNull()
        if (vpnSession != null) {
            return try {
                val value = webVpnCall(vpnSession)
                JwglxtFallbackResult(
                    value = value,
                    usedWebVpn = true,
                    sessionSource = JwglxtSession.SOURCE_WEBVPN
                )
            } catch (expired: WebVpnSessionExpiredException) {
                runCatching { jwglxtSessionRepository.clearWebVpnSession() }
                throw expired
            }
        }

        if (jwglxtClient.isLoggedIn()) {
            val value = directCall()
            return JwglxtFallbackResult(
                value = value,
                usedWebVpn = jwglxtClient.getSessionSource() == JwglxtSession.SOURCE_WEBVPN,
                sessionSource = jwglxtClient.getSessionSource()
            )
        }

        throw ExamSyncException("请先登录教务系统或通过 WebVPN 登录")
    }

    /**
     * 若指定校区已有缓存，直接按条件本地筛选返回；否则返回 null。
     */
    suspend fun getCachedFiltered(
        query: JwglxtClassroomQuery,
        onlyBorrowable: Boolean = false,
        onlyFavorites: Boolean = false,
        favoriteIds: Set<String> = emptySet()
    ): JwglxtClassroomFetchResult? {
        val normalizedCampusId = query.campusId.trim().ifEmpty { JwglxtClient.DEFAULT_CAMPUS_ID }
        val normalizedQuery = query.copy(campusId = normalizedCampusId)
        val cached = cacheMutex.withLock { cachedByCampus[normalizedCampusId] } ?: return null
        val filtered = filterClassrooms(
            classrooms = cached.items,
            query = normalizedQuery,
            onlyBorrowable = onlyBorrowable,
            onlyFavorites = onlyFavorites,
            favoriteIds = favoriteIds
        )
        return JwglxtClassroomFetchResult(
            allCampusClassrooms = cached.items,
            classrooms = filtered,
            fetchedAt = cached.fetchedAt,
            usedWebVpn = cached.usedWebVpn,
            sessionSource = cached.sessionSource,
            fromCache = true
        )
    }

    /**
     * 查询指定校区的场地/教室列表并按条件本地过滤。
     *
     * 默认优先命中同校区内存缓存；传入 [force] = `true` 时重新请求教务系统并刷新缓存。
     *
     * @throws WebVpnSessionExpiredException WebVPN 会话失效时抛出
     * @throws ExamSyncException 未登录、会话失效、网络失败或解析异常时抛出
     */
    suspend fun queryClassrooms(
        query: JwglxtClassroomQuery = JwglxtClassroomQuery(),
        onlyBorrowable: Boolean = false,
        onlyFavorites: Boolean = false,
        favoriteIds: Set<String> = emptySet(),
        force: Boolean = false
    ): JwglxtClassroomFetchResult {
        val normalizedCampusId = query.campusId.trim().ifEmpty { JwglxtClient.DEFAULT_CAMPUS_ID }
        val normalizedQuery = query.copy(campusId = normalizedCampusId)

        if (!ensureSessionAvailable()) {
            throw ExamSyncException("请先登录教务系统或通过 WebVPN 登录")
        }

        if (!force) {
            getCachedFiltered(
                query = normalizedQuery,
                onlyBorrowable = onlyBorrowable,
                onlyFavorites = onlyFavorites,
                favoriteIds = favoriteIds
            )?.let { return it }
        }

        try {
            val fetched = executeWithWebVpnFallback(
                directCall = {
                    jwglxtClient.fetchClassrooms(
                        JwglxtClassroomQuery(campusId = normalizedCampusId)
                    )
                },
                webVpnCall = { vpnSession ->
                    jwglxtClient.fetchClassrooms(
                        JwglxtClassroomQuery(campusId = normalizedCampusId),
                        webVpnSession = vpnSession
                    )
                }
            )
            val allCampusItems = fetched.value
            val fetchedAt = Clock.System.now().toEpochMilliseconds()
            cacheMutex.withLock {
                cachedByCampus[normalizedCampusId] = CachedCampusClassrooms(
                    items = allCampusItems,
                    fetchedAt = fetchedAt,
                    usedWebVpn = fetched.usedWebVpn,
                    sessionSource = fetched.sessionSource
                )
            }
            val filtered = filterClassrooms(
                classrooms = allCampusItems,
                query = normalizedQuery,
                onlyBorrowable = onlyBorrowable,
                onlyFavorites = onlyFavorites,
                favoriteIds = favoriteIds
            )
            return JwglxtClassroomFetchResult(
                allCampusClassrooms = allCampusItems,
                classrooms = filtered,
                fetchedAt = fetchedAt,
                usedWebVpn = fetched.usedWebVpn,
                sessionSource = fetched.sessionSource,
                fromCache = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!hasAnyJwglxtSession() || e is WebVpnSessionExpiredException) {
                clearCache()
            }
            throw e
        }
    }

    /**
     * 判断异常是否表示教务系统未登录或会话/WebVPN 已失效。
     */
    suspend fun isAuthRequiredError(error: Throwable): Boolean {
        if (error is WebVpnSessionExpiredException) return true
        if (!hasAnyJwglxtSession()) return true
        val msg = error.message.orEmpty()
        return msg.contains("请先登录", ignoreCase = true) ||
            msg.contains("未登录", ignoreCase = true) ||
            msg.contains("登录已失效", ignoreCase = true) ||
            msg.contains("会话已过期", ignoreCase = true) ||
            msg.contains("WebVPN", ignoreCase = true)
    }

    /**
     * 清空已缓存的校区场地列表（退出登录或会话失效时调用）。
     */
    suspend fun clearCache() {
        cacheMutex.withLock {
            cachedByCampus.clear()
        }
    }
}
