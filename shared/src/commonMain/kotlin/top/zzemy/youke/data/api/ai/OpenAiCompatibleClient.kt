package top.zzemy.youke.data.api.ai

import top.zzemy.youke.data.model.AiConfig
import top.zzemy.youke.tool.NetworkPolicyChecker
import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.koin.core.annotation.Single
import kotlin.time.TimeSource

/**
 * 通用 OpenAI 兼容聊天消息模型。
 *
 * 同时支持纯文本消息与多模态图片消息（`image_url` 数组，可用于课表/通知截图识别等场景）。
 */
data class AiChatMessage(
    val role: String,
    val text: String? = null,
    val imageUrls: List<String> = emptyList()
) {
    override fun toString(): String {
        val textPreview = text?.let { "textLength=${it.length}" } ?: "text=null"
        return "AiChatMessage(role='$role', $textPreview, imageCount=${imageUrls.size})"
    }

    companion object {
        const val ROLE_SYSTEM = "system"
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"

        fun system(text: String) = AiChatMessage(role = ROLE_SYSTEM, text = text)

        fun user(text: String, imageUrls: List<String> = emptyList()) =
            AiChatMessage(role = ROLE_USER, text = text, imageUrls = imageUrls)

        fun assistant(text: String) = AiChatMessage(role = ROLE_ASSISTANT, text = text)
    }
}

/**
 * OpenAI 兼容客户端分级异常。所有异常信息均经过密钥脱敏。
 */
sealed class AiClientException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause) {
    class InvalidConfig(message: String) : AiClientException(message)
    class WifiRequired(
        message: String = "已开启「仅 Wi-Fi 使用」，当前为计费移动网络或未连接 Wi-Fi"
    ) : AiClientException(message)

    class AuthError(message: String) : AiClientException(message)
    class RateLimitError(message: String) : AiClientException(message)
    class ModelOrEndpointError(message: String) : AiClientException(message)
    class NetworkError(
        message: String,
        cause: Throwable? = null,
        val isTimeout: Boolean = false
    ) : AiClientException(message, cause)
    class ResponseFormatError(message: String, cause: Throwable? = null) : AiClientException(message, cause)
}

/**
 * 将用户填写的 Base URL 规范化为 `/chat/completions` 完整请求端点。
 *
 * 规则：
 * 1. 去除首尾空白及末尾全部 `/`；
 * 2. 仅允许 `http://` 或 `https://`，拒绝空白符、换行符与空主机；
 * 3. 已以 `/chat/completions` 结尾（忽略大小写）则保留；
 * 4. 以 `/v1` 结尾（忽略大小写）则追加 `/chat/completions`；
 * 5. 其余情况追加 `/v1/chat/completions`。
 */
fun normalizeChatCompletionsUrl(rawBaseUrl: String): Result<String> {
    val trimmed = rawBaseUrl.trim().trimEnd('/')
    if (trimmed.isEmpty()) {
        return Result.failure(AiClientException.InvalidConfig("Base URL 不能为空"))
    }
    if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
        return Result.failure(AiClientException.InvalidConfig("Base URL 不能包含空白或换行字符"))
    }

    val lower = trimmed.lowercase()
    val rest = when {
        lower.startsWith("https://") -> trimmed.substring("https://".length)
        lower.startsWith("http://") -> trimmed.substring("http://".length)
        else -> return Result.failure(
            AiClientException.InvalidConfig("Base URL 格式无效，请以 http:// 或 https:// 开头")
        )
    }

    val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
    if (authority.isBlank() || authority.startsWith(":")) {
        return Result.failure(AiClientException.InvalidConfig("Base URL 缺少有效的主机地址"))
    }

    val normalized = when {
        lower.endsWith("/chat/completions") -> trimmed
        lower.endsWith("/v1") -> "$trimmed/chat/completions"
        else -> "$trimmed/v1/chat/completions"
    }
    return Result.success(normalized)
}

/**
 * 通用 OpenAI 兼容 `chat/completions` 客户端。
 *
 * 不挂载任何请求头/请求体日志插件，并对异常消息执行密钥脱敏，
 * 适用于日程/通知识别、多模态截图识别、教务问答等所有 AI 场景。
 */
@Single
class OpenAiCompatibleClient(
    private val networkPolicyChecker: NetworkPolicyChecker = NetworkPolicyChecker(),
    private val httpClient: HttpClient = defaultHttpClient
) {
    /**
     * 向兼容端点发起一次对话补全请求，返回 `choices[0].message.content` 文本内容。
     *
     * 当 [jsonMode] 为 `true` 时先携带 `response_format: {"type":"json_object"}`；
     * 若服务端返回 HTTP 400 且错误信息明确提到 `response_format` / `json_object` 不支持，
     * 自动去掉 `response_format` 重试 1 次；其余错误均不自动重试。
     */
    suspend fun complete(
        config: AiConfig,
        messages: List<AiChatMessage>,
        jsonMode: Boolean = false,
        maxTokens: Int? = null,
        temperature: Double? = null
    ): String {
        val trimmedBaseUrl = config.baseUrl.trim()
        val trimmedModel = config.model.trim()
        val trimmedKey = config.apiKey.trim()

        if (trimmedBaseUrl.isEmpty()) {
            throw AiClientException.InvalidConfig("请先配置 Base URL")
        }
        if (trimmedModel.isEmpty()) {
            throw AiClientException.InvalidConfig("请先配置模型名称")
        }
        if (trimmedKey.isEmpty()) {
            throw AiClientException.InvalidConfig("请先配置 API Key")
        }
        if (messages.isEmpty()) {
            throw AiClientException.InvalidConfig("消息列表不能为空")
        }
        if (config.wifiOnly && !networkPolicyChecker.isUnmeteredOrWifi()) {
            throw AiClientException.WifiRequired()
        }

        val endpointUrl = normalizeChatCompletionsUrl(trimmedBaseUrl)
            .getOrElse { throw AiClientException.InvalidConfig(it.message ?: "Base URL 格式无效") }

        val timeoutMs = config.timeoutSeconds
            .coerceIn(AiConfig.MIN_TIMEOUT_SECONDS, AiConfig.MAX_TIMEOUT_SECONDS) * 1000L

        return executeChatCompletion(
            endpointUrl = endpointUrl,
            apiKey = trimmedKey,
            model = trimmedModel,
            messages = messages,
            includeJsonMode = jsonMode,
            allowJsonModeFallback = jsonMode,
            maxTokens = maxTokens,
            temperature = temperature,
            timeoutMs = timeoutMs
        )
    }

    /**
     * 发送极小探活请求测试配置连通性，成功返回耗时毫秒数，失败返回可读中文错误。
     */
    suspend fun testConnection(config: AiConfig): Result<Long> {
        val mark = TimeSource.Monotonic.markNow()
        return try {
            complete(
                config = config,
                messages = listOf(AiChatMessage.user("ping")),
                jsonMode = false,
                maxTokens = 8,
                temperature = 0.0
            )
            Result.success(mark.elapsedNow().inWholeMilliseconds.coerceAtLeast(1L))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private suspend fun executeChatCompletion(
        endpointUrl: String,
        apiKey: String,
        model: String,
        messages: List<AiChatMessage>,
        includeJsonMode: Boolean,
        allowJsonModeFallback: Boolean,
        maxTokens: Int?,
        temperature: Double?,
        timeoutMs: Long
    ): String {
        val requestBody = buildRequestJson(
            model = model,
            messages = messages,
            includeJsonMode = includeJsonMode,
            maxTokens = maxTokens,
            temperature = temperature
        ).toString()

        val response = try {
            httpClient.post(endpointUrl) {
                header(HttpHeaders.Authorization, "Bearer $apiKey")
                contentType(ContentType.Application.Json)
                timeout {
                    requestTimeoutMillis = timeoutMs
                    socketTimeoutMillis = timeoutMs
                    connectTimeoutMillis = minOf(timeoutMs, 15_000L)
                }
                setBody(requestBody)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw AiClientException.NetworkError("请求超时，请检查网络或适当调大超时时间", e, isTimeout = true)
        } catch (e: ConnectTimeoutException) {
            throw AiClientException.NetworkError("连接超时，请检查网络或 Base URL 是否可达", e, isTimeout = true)
        } catch (e: SocketTimeoutException) {
            throw AiClientException.NetworkError("网络响应超时，请稍后重试或适当调大超时时间", e, isTimeout = true)
        } catch (e: Throwable) {
            throw AiClientException.NetworkError(mapNetworkExceptionMessage(e), e)
        }

        val status = response.status.value
        val responseText = try {
            response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw AiClientException.NetworkError("读取服务响应失败", e)
        }

        if (!response.status.isSuccess()) {
            val rawErrorDetail = extractApiErrorMessage(responseText)
            if (status == 400 && allowJsonModeFallback && isResponseFormatUnsupported(rawErrorDetail, responseText)) {
                return executeChatCompletion(
                    endpointUrl = endpointUrl,
                    apiKey = apiKey,
                    model = model,
                    messages = messages,
                    includeJsonMode = false,
                    allowJsonModeFallback = false,
                    maxTokens = maxTokens,
                    temperature = temperature,
                    timeoutMs = timeoutMs
                )
            }
            throw mapHttpError(status, rawErrorDetail, apiKey)
        }

        return extractChatCompletionContent(responseText, apiKey)
    }

    private fun mapHttpError(status: Int, rawErrorDetail: String?, apiKey: String): AiClientException {
        val safeDetail = rawErrorDetail
            ?.let { sanitizeSecrets(it, apiKey) }
            ?.takeIf { it.isNotBlank() }
            ?.let { "（${it.take(160)}）" }
            .orEmpty()

        return when (status) {
            401, 403 -> AiClientException.AuthError(
                "API Key 无效或无权访问该模型，请前往 AI 设置检查密钥（HTTP $status）$safeDetail"
            )
            404 -> AiClientException.ModelOrEndpointError(
                "接口路径或模型名不存在，请检查 AI 设置中的 Base URL 与模型名称（HTTP 404）$safeDetail"
            )
            429 -> AiClientException.RateLimitError(
                "请求过于频繁或账户余额不足，请稍后重试或检查账户额度（HTTP 429）$safeDetail"
            )
            400, 422 -> AiClientException.ModelOrEndpointError(
                "请求参数或模型配置有误，请检查模型名称与输入内容（HTTP $status）$safeDetail"
            )
            in 500..599 -> AiClientException.NetworkError(
                "AI 服务暂时不可用，请稍后重试（HTTP $status）$safeDetail"
            )
            else -> AiClientException.NetworkError("AI 请求失败（HTTP $status）$safeDetail")
        }
    }

    companion object {
        private const val MAX_RAW_RESPONSE_CHARS = 512_000
        private const val MAX_CONTENT_CHARS = 128_000

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        private val SK_KEY_REGEX = Regex("""sk-[A-Za-z0-9_-]{6,}""")
        private val BEARER_REGEX = Regex("""(?i)Bearer\s+[A-Za-z0-9._-]{6,}""")
        private val COOKIE_TOKEN_REGEX = Regex("""(?i)(JSESSIONID|CASTGC|wengine_vpn_ticket|Cookie|Set-Cookie)\s*[:=]\s*[^\s;,"']+""")
        private val DATA_URL_IMAGE_REGEX = Regex("""(?i)data:image/[a-z0-9.+-]+;base64,[A-Za-z0-9+/=]+""")

        val defaultHttpClient: HttpClient by lazy {
            HttpClient {
                expectSuccess = false
                install(HttpTimeout) {
                    requestTimeoutMillis = AiConfig.DEFAULT_TIMEOUT_SECONDS * 1000L
                    connectTimeoutMillis = 10_000L
                    socketTimeoutMillis = AiConfig.DEFAULT_TIMEOUT_SECONDS * 1000L
                }
            }
        }

        internal fun buildRequestJson(
            model: String,
            messages: List<AiChatMessage>,
            includeJsonMode: Boolean,
            maxTokens: Int?,
            temperature: Double?
        ): JsonObject {
            return buildJsonObject {
                put("model", model)
                put("messages", buildJsonArray {
                    messages.forEach { msg ->
                        add(buildJsonObject {
                            put("role", msg.role)
                            val validImages = msg.imageUrls.map { it.trim() }.filter { it.isNotEmpty() }
                            if (validImages.isEmpty()) {
                                put("content", msg.text.orEmpty())
                            } else {
                                put("content", buildJsonArray {
                                    val textContent = msg.text?.takeIf { it.isNotBlank() }
                                    if (textContent != null) {
                                        add(buildJsonObject {
                                            put("type", "text")
                                            put("text", textContent)
                                        })
                                    }
                                    validImages.forEach { imageUrl ->
                                        add(buildJsonObject {
                                            put("type", "image_url")
                                            put("image_url", buildJsonObject {
                                                put("url", imageUrl)
                                            })
                                        })
                                    }
                                })
                            }
                        })
                    }
                })
                if (includeJsonMode) {
                    put("response_format", buildJsonObject {
                        put("type", "json_object")
                    })
                }
                if (maxTokens != null) {
                    put("max_tokens", maxTokens)
                }
                if (temperature != null) {
                    put("temperature", temperature)
                }
            }
        }

        internal fun extractChatCompletionContent(
            responseBody: String,
            apiKey: String = ""
        ): String {
            val trimmed = responseBody.trim()
            if (trimmed.isEmpty()) {
                throw AiClientException.ResponseFormatError("AI 服务返回内容为空")
            }
            if (trimmed.length > MAX_RAW_RESPONSE_CHARS) {
                throw AiClientException.ResponseFormatError("AI 服务返回内容过长，请缩小问题范围后重试")
            }

            val root = try {
                json.parseToJsonElement(trimmed).jsonObject
            } catch (e: Throwable) {
                throw AiClientException.ResponseFormatError("服务未返回有效 JSON，请确认 Base URL 正确", e)
            }

            val errorNode = root["error"]
            if (errorNode != null && errorNode !is JsonNull) {
                val detail = extractApiErrorMessage(trimmed)
                    ?.let { sanitizeSecrets(it, apiKey) }
                    ?.takeIf { it.isNotBlank() }
                    ?.take(160)
                val lower = detail.orEmpty().lowercase()
                throw when {
                    lower.contains("api key") || lower.contains("unauthorized") || lower.contains("invalid_key") || lower.contains("auth") ->
                        AiClientException.AuthError("API Key 无效或无权访问该模型，请检查 AI 设置中的密钥${detail?.let { "（$it）" }.orEmpty()}")
                    lower.contains("quota") || lower.contains("rate limit") || lower.contains("insufficient") ->
                        AiClientException.RateLimitError("请求过于频繁或账户余额不足${detail?.let { "（$it）" }.orEmpty()}")
                    lower.contains("model") && (lower.contains("not found") || lower.contains("exist") || lower.contains("invalid")) ->
                        AiClientException.ModelOrEndpointError("模型名不存在或配置有误，请检查 AI 设置中的模型名称${detail?.let { "（$it）" }.orEmpty()}")
                    else ->
                        AiClientException.ResponseFormatError(
                            detail?.let { "AI 服务返回错误：$it" } ?: "AI 服务返回错误，请稍后重试"
                        )
                }
            }

            val choices = root["choices"]?.let { element ->
                if (element is JsonArray) element else null
            } ?: throw AiClientException.ResponseFormatError("AI 返回缺少 choices 字段")

            if (choices.isEmpty()) {
                throw AiClientException.ResponseFormatError("AI 返回 choices 为空")
            }

            val firstChoice = choices[0].let { it as? JsonObject }
                ?: throw AiClientException.ResponseFormatError("AI 返回 choice 格式异常")
            val message = firstChoice["message"]?.let { it as? JsonObject }
                ?: throw AiClientException.ResponseFormatError("AI 返回缺少 message 字段")
            val contentElement = message["content"]
                ?: throw AiClientException.ResponseFormatError("AI 返回内容为空")

            val extracted = when (contentElement) {
                is JsonNull -> ""
                is JsonPrimitive -> contentElement.contentOrNull.orEmpty()
                is JsonArray -> contentElement.mapNotNull { part ->
                    when (part) {
                        is JsonPrimitive -> part.contentOrNull
                        is JsonObject -> {
                            part["text"]?.jsonPrimitive?.contentOrNull
                                ?: part["content"]?.jsonPrimitive?.contentOrNull
                        }
                        else -> null
                    }
                }.joinToString("")
                is JsonObject -> {
                    contentElement["text"]?.jsonPrimitive?.contentOrNull
                        ?: contentElement["content"]?.jsonPrimitive?.contentOrNull
                        ?: ""
                }
            }.trim()

            if (extracted.isEmpty()) {
                throw AiClientException.ResponseFormatError("AI 返回内容为空")
            }
            if (extracted.length > MAX_CONTENT_CHARS) {
                throw AiClientException.ResponseFormatError("AI 返回内容过长，请缩小问题范围后重试")
            }
            return extracted
        }

        internal fun extractApiErrorMessage(responseBody: String): String? {
            val trimmed = responseBody.trim()
            if (trimmed.isEmpty()) return null
            return runCatching {
                val root = json.parseToJsonElement(trimmed)
                val obj = root as? JsonObject ?: return@runCatching null
                val errorNode = obj["error"]
                when (errorNode) {
                    is JsonObject -> errorNode["message"]?.jsonPrimitive?.contentOrNull
                        ?: errorNode["code"]?.jsonPrimitive?.contentOrNull
                    is JsonPrimitive -> errorNode.contentOrNull
                    else -> null
                } ?: obj["message"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()?.takeIf { it.isNotBlank() }
        }

        internal fun isResponseFormatUnsupported(errorDetail: String?, rawBody: String): Boolean {
            val combined = "${errorDetail.orEmpty()} $rawBody".lowercase()
            return combined.contains("response_format") ||
                (combined.contains("json_object") && combined.contains("support"))
        }

        internal fun mapNetworkExceptionMessage(error: Throwable): String {
            val combined = "${error::class.simpleName.orEmpty()} ${error.message.orEmpty()}".lowercase()
            return when {
                combined.contains("timeout") || combined.contains("timed out") ->
                    "网络请求超时，请检查网络或适当调大超时时间"
                combined.contains("unknownhost") ||
                    combined.contains("unresolvedaddress") ||
                    combined.contains("unable to resolve host") ||
                    combined.contains("nodename nor servname") ->
                    "无法连接服务器，请检查网络连接或 Base URL 是否正确"
                combined.contains("connect") || combined.contains("refused") || combined.contains("unreachable") ->
                    "无法连接到 AI 服务，请检查网络或服务地址是否可用"
                combined.contains("ssl") || combined.contains("cert") || combined.contains("handshake") ->
                    "安全连接建立失败，请检查网络环境、代理或服务地址"
                combined.contains("reset") || combined.contains("broken pipe") || combined.contains("eof") || combined.contains("abort") ->
                    "网络连接已中断，请检查网络后重试"
                else -> "网络连接异常，请检查网络后重试"
            }
        }

        internal fun sanitizeSecrets(message: String, apiKey: String = ""): String {
            var sanitized = message
            val trimmedKey = apiKey.trim()
            if (trimmedKey.length >= 4) {
                sanitized = sanitized.replace(trimmedKey, "***")
            }
            sanitized = SK_KEY_REGEX.replace(sanitized, "sk-***")
            sanitized = BEARER_REGEX.replace(sanitized, "Bearer ***")
            sanitized = COOKIE_TOKEN_REGEX.replace(sanitized) { match ->
                "${match.groupValues[1]}=***"
            }
            sanitized = DATA_URL_IMAGE_REGEX.replace(sanitized, "[image-base64-redacted]")
            return sanitized
        }
    }
}
