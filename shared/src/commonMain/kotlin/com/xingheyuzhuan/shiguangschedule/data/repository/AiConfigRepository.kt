package com.xingheyuzhuan.shiguangschedule.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xingheyuzhuan.shiguangschedule.data.model.AiConfig
import com.xingheyuzhuan.shiguangschedule.tool.SecureCrypto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.koin.core.annotation.Named
import org.koin.core.annotation.Single

/**
 * AI 配置及密钥安全读取快照，供设置页区分“未保存密钥”与“解密失败需重填”。
 */
data class AiConfigSnapshot(
    val config: AiConfig = AiConfig(),
    val hasSavedApiKey: Boolean = false,
    val apiKeyHint: String? = null,
    val decryptionError: Boolean = false,
    val privacyAcknowledged: Boolean = false
)

/**
 * AI 智能能力配置持久化仓库。
 *
 * 与 [ApiConfigRepository] 共用已排除系统自动备份的 `api_config.preferences_pb` DataStore，
 * 所有键均以 `ai_` 为前缀严格隔离；API Key 经 [SecureCrypto] 加密并保存独立 IV，
 * 严禁明文落盘、打印日志或进入通用备份白名单。
 */
@Single
class AiConfigRepository(
    @Named("AiConfig") private val dataStore: DataStore<Preferences>,
    private val secureCrypto: SecureCrypto
) {
    private object Keys {
        val ENABLED = booleanPreferencesKey("ai_enabled")
        val BASE_URL = stringPreferencesKey("ai_base_url")
        val MODEL = stringPreferencesKey("ai_model")
        val WIFI_ONLY = booleanPreferencesKey("ai_wifi_only")
        val TIMEOUT_SECONDS = intPreferencesKey("ai_timeout_seconds")
        val PRIVACY_ACKNOWLEDGED = booleanPreferencesKey("ai_privacy_acknowledged")
        val ENCRYPTED_API_KEY = stringPreferencesKey("ai_encrypted_api_key")
        val CRYPTO_IV = stringPreferencesKey("ai_crypto_iv")
        val API_KEY_HINT = stringPreferencesKey("ai_api_key_hint")
    }

    val snapshotFlow: Flow<AiConfigSnapshot> = dataStore.data.map { prefs ->
        val encrypted = prefs[Keys.ENCRYPTED_API_KEY]
        val iv = prefs[Keys.CRYPTO_IV]
        val hasEncrypted = !encrypted.isNullOrBlank() && !iv.isNullOrBlank()
        val decryptedKey = if (hasEncrypted) {
            secureCrypto.decrypt(encrypted, iv).orEmpty()
        } else {
            ""
        }
        val decryptionError = hasEncrypted && decryptedKey.isBlank()

        val config = AiConfig(
            enabled = prefs[Keys.ENABLED] ?: false,
            baseUrl = prefs[Keys.BASE_URL]?.takeIf { it.isNotBlank() } ?: AiConfig.DEFAULT_BASE_URL,
            model = prefs[Keys.MODEL]?.takeIf { it.isNotBlank() } ?: AiConfig.DEFAULT_MODEL,
            apiKey = decryptedKey,
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            timeoutSeconds = (prefs[Keys.TIMEOUT_SECONDS] ?: AiConfig.DEFAULT_TIMEOUT_SECONDS)
                .coerceIn(AiConfig.MIN_TIMEOUT_SECONDS, AiConfig.MAX_TIMEOUT_SECONDS)
        )

        AiConfigSnapshot(
            config = config,
            hasSavedApiKey = hasEncrypted,
            apiKeyHint = prefs[Keys.API_KEY_HINT]?.takeIf { it.isNotBlank() },
            decryptionError = decryptionError,
            privacyAcknowledged = prefs[Keys.PRIVACY_ACKNOWLEDGED] ?: false
        )
    }

    val configFlow: Flow<AiConfig> = snapshotFlow.map { it.config }

    val privacyAcknowledgedFlow: Flow<Boolean> = snapshotFlow.map { it.privacyAcknowledged }

    val apiKeyHintFlow: Flow<String?> = snapshotFlow.map { it.apiKeyHint }

    suspend fun getConfig(): AiConfig = configFlow.first()

    suspend fun getSnapshot(): AiConfigSnapshot = snapshotFlow.first()

    suspend fun hasApiKey(): Boolean = getConfig().apiKey.isNotBlank()

    /**
     * 保存 AI 配置。
     *
     * 若 [newApiKey] 非空，必须通过 [SecureCrypto.encrypt] 加密成功才允许落盘，
     * 加密失败直接返回失败结果，绝不明文降级写入；若 [newApiKey] 为空或 null，则保留既有密文与 IV。
     */
    suspend fun saveConfig(
        enabled: Boolean,
        baseUrl: String,
        model: String,
        newApiKey: String?,
        wifiOnly: Boolean,
        timeoutSeconds: Int
    ): Result<Unit> {
        val normalizedBaseUrl = baseUrl.trim().ifBlank { AiConfig.DEFAULT_BASE_URL }
        val normalizedModel = model.trim().ifBlank { AiConfig.DEFAULT_MODEL }
        val clampedTimeout = timeoutSeconds.coerceIn(
            AiConfig.MIN_TIMEOUT_SECONDS,
            AiConfig.MAX_TIMEOUT_SECONDS
        )
        val trimmedNewKey = newApiKey?.trim().orEmpty()

        val encryptedResult = if (trimmedNewKey.isNotEmpty()) {
            secureCrypto.encrypt(trimmedNewKey)
                ?: return Result.failure(IllegalStateException("密钥加密失败，请重试"))
        } else {
            null
        }

        dataStore.edit { prefs ->
            prefs[Keys.ENABLED] = enabled
            prefs[Keys.BASE_URL] = normalizedBaseUrl
            prefs[Keys.MODEL] = normalizedModel
            prefs[Keys.WIFI_ONLY] = wifiOnly
            prefs[Keys.TIMEOUT_SECONDS] = clampedTimeout

            if (encryptedResult != null) {
                prefs[Keys.ENCRYPTED_API_KEY] = encryptedResult.encryptedData
                prefs[Keys.CRYPTO_IV] = encryptedResult.iv
                prefs[Keys.API_KEY_HINT] = maskApiKeyHint(trimmedNewKey)
            }
        }
        return Result.success(Unit)
    }

    suspend fun acknowledgePrivacy() {
        dataStore.edit { prefs ->
            prefs[Keys.PRIVACY_ACKNOWLEDGED] = true
        }
    }

    suspend fun clearApiKey() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_API_KEY)
            prefs.remove(Keys.CRYPTO_IV)
            prefs.remove(Keys.API_KEY_HINT)
        }
    }

    private fun maskApiKeyHint(rawKey: String): String {
        return if (rawKey.length >= 4) {
            "••••${rawKey.takeLast(4)}"
        } else {
            "••••"
        }
    }
}
