package com.xingheyuzhuan.shiguangschedule.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xingheyuzhuan.shiguangschedule.tool.SecureCrypto
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.core.annotation.Named
import org.koin.core.annotation.Single
import kotlin.time.Clock

/**
 * 教务系统持久化会话模型。
 *
 * 仅存储会话标识、学号与保存时间戳，严禁包含密码明文或密文。
 */
@Serializable
data class JwglxtSession(
    val jsessionId: String = "",
    val studentId: String = "",
    val savedAt: Long = 0L,
    val source: String = SOURCE_DIRECT,
    val webVpnCookies: String? = null,
    val webVpnBaseUrl: String? = null
) {
    companion object {
        const val SOURCE_DIRECT = "direct"
        const val SOURCE_WEBVPN = "webvpn"
    }
}

/**
 * WebVPN 持久化会话模型（独立于直连会话存储）。
 *
 * @property baseUrl WebVPN 教务前缀路径（例如 `/https/webvpn85b2...`）
 * @property cookie 完整 Cookie 请求头（含 HttpOnly）
 * @property savedAt 保存时间戳（Epoch 毫秒）
 */
@Serializable
data class WebVpnSession(
    val baseUrl: String,
    val cookie: String,
    val savedAt: Long
) {
    /**
     * 判断会话是否仍在有效期内：保存时间小于 8 小时且前缀与 Cookie 非空视为可用。
     */
    fun isValid(nowMillis: Long = Clock.System.now().toEpochMilliseconds()): Boolean =
        baseUrl.isNotBlank() &&
            cookie.isNotBlank() &&
            savedAt > 0L &&
            nowMillis >= savedAt &&
            (nowMillis - savedAt) < MAX_AGE_MILLIS

    companion object {
        /** WebVPN 会话最大有效时长：8 小时。 */
        const val MAX_AGE_MILLIS = 8L * 60L * 60L * 1000L
    }
}

/**
 * 教务系统会话持久化仓库。
 *
 * 使用独立的 DataStore 文件（`jwglxt_session.preferences_pb`），
 * 将会话 JSON 通过 [SecureCrypto] 加密后分别保存密文与 IV，避免混入通用配置及备份白名单。
 */
@Single
class JwglxtSessionRepository(
    @Named("JwglxtSession") private val dataStore: DataStore<Preferences>,
    private val secureCrypto: SecureCrypto
) {
    private val KEY_ENCRYPTED_SESSION = stringPreferencesKey("jwglxt_encrypted_session")
    private val KEY_CRYPTO_IV = stringPreferencesKey("jwglxt_session_iv")
    private val KEY_SAVED_STUDENT_ID = stringPreferencesKey("jwglxt_saved_student_id")
    private val KEY_ENCRYPTED_WEBVPN_SESSION = stringPreferencesKey("webvpn_encrypted_session")
    private val KEY_WEBVPN_CRYPTO_IV = stringPreferencesKey("webvpn_session_iv")

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 加密并保存教务系统会话，同时记录最近使用的学号。
     */
    suspend fun save(session: JwglxtSession) {
        val serialized = json.encodeToString(session)
        val cryptoResult = secureCrypto.encrypt(serialized) ?: return
        dataStore.edit { prefs ->
            prefs[KEY_ENCRYPTED_SESSION] = cryptoResult.encryptedData
            prefs[KEY_CRYPTO_IV] = cryptoResult.iv
            val trimmedId = session.studentId.trim()
            if (trimmedId.isNotEmpty()) {
                prefs[KEY_SAVED_STUDENT_ID] = trimmedId
            }
        }
    }

    /**
     * 单独保存学号（仅保存非敏感的学号标识，不包含密码）。
     */
    suspend fun saveStudentId(studentId: String) {
        val trimmed = studentId.trim()
        if (trimmed.isEmpty()) return
        dataStore.edit { prefs ->
            prefs[KEY_SAVED_STUDENT_ID] = trimmed
        }
    }

    /**
     * 读取已保存的学号；优先读取独立学号键，若为空则回退读取有效会话中的学号。
     */
    suspend fun loadStudentId(): String? {
        val prefs = dataStore.data.first()
        val saved = prefs[KEY_SAVED_STUDENT_ID]?.trim()?.takeIf { it.isNotEmpty() }
        return saved ?: load()?.studentId?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * 读取并解密本地保存的教务系统会话；不存在或解密/反序列化失败时返回 null。
     */
    suspend fun load(): JwglxtSession? {
        val prefs = dataStore.data.first()
        val encrypted = prefs[KEY_ENCRYPTED_SESSION]
        val iv = prefs[KEY_CRYPTO_IV]
        if (encrypted.isNullOrBlank() || iv.isNullOrBlank()) return null

        val decrypted = secureCrypto.decrypt(encrypted, iv) ?: return null
        if (decrypted.isBlank()) return null

        return try {
            json.decodeFromString<JwglxtSession>(decrypted)
                .takeIf {
                    it.jsessionId.isNotBlank() ||
                        (it.source == JwglxtSession.SOURCE_WEBVPN &&
                            !it.webVpnCookies.isNullOrBlank() &&
                            !it.webVpnBaseUrl.isNullOrBlank())
                }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 清空本地保存的教务系统会话。
     */
    suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_ENCRYPTED_SESSION)
            prefs.remove(KEY_CRYPTO_IV)
        }
    }

    /**
     * 加密并保存独立的 WebVPN 会话信息（不含密码，独立键存储且不写入日志）。
     */
    suspend fun saveWebVpnSession(session: WebVpnSession) {
        val normalized = session.copy(
            baseUrl = session.baseUrl.trim().trimEnd('/'),
            cookie = session.cookie.trim()
        )
        if (normalized.baseUrl.isBlank() || normalized.cookie.isBlank()) return
        val serialized = json.encodeToString(normalized)
        val cryptoResult = secureCrypto.encrypt(serialized) ?: return
        dataStore.edit { prefs ->
            prefs[KEY_ENCRYPTED_WEBVPN_SESSION] = cryptoResult.encryptedData
            prefs[KEY_WEBVPN_CRYPTO_IV] = cryptoResult.iv
        }
    }

    /**
     * 读取并解密独立保存的 WebVPN 会话；不存在或解密/反序列化失败时返回 null。
     */
    suspend fun loadWebVpnSession(): WebVpnSession? {
        val prefs = dataStore.data.first()
        val encrypted = prefs[KEY_ENCRYPTED_WEBVPN_SESSION]
        val iv = prefs[KEY_WEBVPN_CRYPTO_IV]
        if (encrypted.isNullOrBlank() || iv.isNullOrBlank()) return null

        val decrypted = secureCrypto.decrypt(encrypted, iv) ?: return null
        if (decrypted.isBlank()) return null

        return try {
            json.decodeFromString<WebVpnSession>(decrypted)
                .takeIf { it.baseUrl.isNotBlank() && it.cookie.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 读取当前仍处于 8 小时有效期内的 WebVPN 会话；若已过期则自动清理并返回 null。
     */
    suspend fun loadValidWebVpnSession(
        nowMillis: Long = Clock.System.now().toEpochMilliseconds()
    ): WebVpnSession? {
        val session = loadWebVpnSession() ?: return null
        if (!session.isValid(nowMillis)) {
            clearWebVpnSession()
            return null
        }
        return session
    }

    /**
     * 清空独立保存的 WebVPN 会话。
     */
    suspend fun clearWebVpnSession() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_ENCRYPTED_WEBVPN_SESSION)
            prefs.remove(KEY_WEBVPN_CRYPTO_IV)
        }
    }
}
