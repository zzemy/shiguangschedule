package top.zzemy.youke.data.api.ai

import kotlinx.coroutines.CancellationException
import org.koin.core.annotation.Single
import top.zzemy.youke.data.api.exam.GradeItem
import top.zzemy.youke.data.nlp.AiGradeAnalysisPromptBuilder
import top.zzemy.youke.data.repository.AiConfigRepository

/**
 * AI 成绩分析结果（只读，仅内存保留）。
 */
data class AiGradeAnalysisResult(
    val content: String,
    val analyzedCount: Int,
    val filterLabel: String
)

/**
 * 只读 AI 成绩分析服务。
 *
 * 复用 [AiConfigRepository] 与 [OpenAiCompatibleClient] 发起非流式分析请求，
 * 不修改任何成绩数据，也不将分析结果落库。
 */
@Single
class AiGradeAnalysisService(
    private val aiConfigRepository: AiConfigRepository,
    private val openAiCompatibleClient: OpenAiCompatibleClient
) {
    companion object {
        private val THINK_BLOCK_REGEX = Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)
        private val THINK_UNCLOSED_REGEX = Regex("""<think>[\s\S]*$""", RegexOption.IGNORE_CASE)
        private const val MAX_ANALYSIS_CHARS = 8_000
    }

    /**
     * 对传入成绩列表执行只读 AI 分析；成绩为空时直接返回友好提示且不发起网络请求。
     */
    suspend fun analyzeGrades(
        grades: List<GradeItem>,
        filterLabel: String = "全部",
        missingSemesterLabels: List<String> = emptyList()
    ): AiGradeAnalysisResult {
        val payload = AiGradeAnalysisPromptBuilder.buildPromptPayload(
            grades = grades,
            filterLabel = filterLabel,
            missingSemesterLabels = missingSemesterLabels
        )
        if (!payload.hasData) {
            throw AiClientException.InvalidConfig(
                payload.fallbackMessage ?: AiGradeAnalysisPromptBuilder.EMPTY_DATA_FALLBACK
            )
        }

        val snapshot = aiConfigRepository.getSnapshot()
        val config = snapshot.config
        if (snapshot.decryptionError) {
            throw AiClientException.InvalidConfig("本地保存的 API Key 解密失败，请前往 AI 设置重新保存")
        }
        if (!config.enabled) {
            throw AiClientException.InvalidConfig("AI 智能分析未开启，请先前往 AI 设置启用")
        }
        if (!config.isReady) {
            throw AiClientException.InvalidConfig("AI 配置不完整，请先填写接口地址、模型名称与 API Key")
        }

        val rawContent = openAiCompatibleClient.complete(
            config = config,
            messages = listOf(
                AiChatMessage.system(payload.systemPrompt),
                AiChatMessage.user(payload.userPrompt)
            ),
            jsonMode = false,
            temperature = 0.3
        )

        val cleaned = sanitizeAnalysisContent(rawContent)
        if (cleaned.isEmpty()) {
            throw AiClientException.ResponseFormatError("AI 返回的成绩分析内容为空，请重试")
        }

        return AiGradeAnalysisResult(
            content = cleaned,
            analyzedCount = grades.size,
            filterLabel = payload.summary.filterLabel
        )
    }

    /**
     * 将成绩分析异常转换为可读中文提示。
     */
    fun toUserMessage(error: Throwable): String {
        if (error is CancellationException) throw error
        return when (error) {
            is AiClientException.WifiRequired ->
                error.message ?: "已开启「仅 Wi-Fi 使用」，当前网络不可用，请切换 Wi-Fi 或关闭该限制"
            is AiClientException.InvalidConfig ->
                error.message ?: "AI 尚未启用或配置不完整，请前往 AI 设置检查"
            is AiClientException.AuthError ->
                error.message ?: "API Key 无效或无权访问该模型，请前往 AI 设置检查密钥"
            is AiClientException.RateLimitError ->
                error.message ?: "AI 请求过于频繁或余额不足，请稍后再试"
            is AiClientException.ModelOrEndpointError ->
                error.message ?: "AI 接口地址或模型名称配置有误，请前往 AI 设置检查"
            is AiClientException.NetworkError ->
                error.message ?: "网络连接失败或超时，请稍后重试"
            is AiClientException.ResponseFormatError ->
                error.message ?: "AI 返回格式异常，请稍后重试"
            else ->
                error.message?.let { OpenAiCompatibleClient.sanitizeSecrets(it) }
                    ?.takeIf { it.isNotBlank() }
                    ?: "成绩分析失败，请稍后重试"
        }
    }

    internal fun sanitizeAnalysisContent(raw: String): String {
        val stripped = raw.replace(THINK_BLOCK_REGEX, "")
            .replace(THINK_UNCLOSED_REGEX, "")
            .trim()
        if (stripped.length <= MAX_ANALYSIS_CHARS) return stripped
        return stripped.take(MAX_ANALYSIS_CHARS).trimEnd() + "\n\n…（分析内容过长已截断）"
    }
}
