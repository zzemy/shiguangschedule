package com.xingheyuzhuan.shiguangschedule.data.model

/**
 * AI 智能能力配置模型。
 *
 * 独立存储于加密隔离的 DataStore，不纳入通用备份导出。
 */
data class AiConfig(
    val enabled: Boolean = false,
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
    val apiKey: String = "",
    val wifiOnly: Boolean = false,
    val timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()

    val isReady: Boolean
        get() = enabled && isConfigured

    override fun toString(): String {
        return "AiConfig(enabled=$enabled, baseUrl='$baseUrl', model='$model', " +
            "hasApiKey=${apiKey.isNotBlank()}, wifiOnly=$wifiOnly, timeoutSeconds=$timeoutSeconds)"
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_MODEL = "gpt-4o-mini"
        const val DEFAULT_TIMEOUT_SECONDS = 25
        const val MIN_TIMEOUT_SECONDS = 10
        const val MAX_TIMEOUT_SECONDS = 60
    }
}
