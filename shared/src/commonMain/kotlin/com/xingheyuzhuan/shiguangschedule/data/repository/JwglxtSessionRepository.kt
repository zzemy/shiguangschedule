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

/**
 * 教务系统持久化会话模型。
 *
 * 仅存储会话标识、学号与保存时间戳，严禁包含密码明文或密文。
 */
@Serializable
data class JwglxtSession(
    val jsessionId: String,
    val studentId: String,
    val savedAt: Long
)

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

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 加密并保存教务系统会话。
     */
    suspend fun save(session: JwglxtSession) {
        val serialized = json.encodeToString(session)
        val cryptoResult = secureCrypto.encrypt(serialized) ?: return
        dataStore.edit { prefs ->
            prefs[KEY_ENCRYPTED_SESSION] = cryptoResult.encryptedData
            prefs[KEY_CRYPTO_IV] = cryptoResult.iv
        }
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
                .takeIf { it.jsessionId.isNotBlank() }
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
}
