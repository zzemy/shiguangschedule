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
 * WebVPN 自动登录可选记住的本地凭据模型。
 *
 * 仅在用户显式勾选「记住密码」时，经 [SecureCrypto] 加密后保存。
 */
@Serializable
data class WebVpnCredential(
    val studentId: String,
    val password: String
)

/**
 * WebVPN 自动登录凭据持久化仓库。
 *
 * 与 [JwglxtSessionRepository] 采用同等隔离策略：使用独立 DataStore 文件
 * （`webvpn_credential.preferences_pb`），通过 [SecureCrypto] 加密保存密文与 IV，
 * 不进入通用配置及应用备份白名单。
 */
@Single
class WebVpnCredentialRepository(
    @Named("WebVpnCredential") private val dataStore: DataStore<Preferences>,
    private val secureCrypto: SecureCrypto
) {
    private val KEY_ENCRYPTED_CREDENTIAL = stringPreferencesKey("webvpn_encrypted_credential")
    private val KEY_CRYPTO_IV = stringPreferencesKey("webvpn_credential_iv")

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 加密并保存用户显式选择记住的 WebVPN 学号与密码。
     */
    suspend fun save(studentId: String, password: String) {
        val trimmedId = studentId.trim()
        if (trimmedId.isEmpty() || password.isEmpty()) return
        val serialized = json.encodeToString(WebVpnCredential(trimmedId, password))
        val cryptoResult = secureCrypto.encrypt(serialized) ?: return
        dataStore.edit { prefs ->
            prefs[KEY_ENCRYPTED_CREDENTIAL] = cryptoResult.encryptedData
            prefs[KEY_CRYPTO_IV] = cryptoResult.iv
        }
    }

    /**
     * 读取并解密已记住的 WebVPN 凭据；未保存或解密失败时返回 null。
     */
    suspend fun load(): WebVpnCredential? {
        val prefs = dataStore.data.first()
        val encrypted = prefs[KEY_ENCRYPTED_CREDENTIAL]
        val iv = prefs[KEY_CRYPTO_IV]
        if (encrypted.isNullOrBlank() || iv.isNullOrBlank()) return null

        val decrypted = secureCrypto.decrypt(encrypted, iv) ?: return null
        if (decrypted.isBlank()) return null

        return try {
            json.decodeFromString<WebVpnCredential>(decrypted)
                .takeIf { it.studentId.isNotBlank() && it.password.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 清除本地保存的 WebVPN 凭据。
     */
    suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_ENCRYPTED_CREDENTIAL)
            prefs.remove(KEY_CRYPTO_IV)
        }
    }
}
