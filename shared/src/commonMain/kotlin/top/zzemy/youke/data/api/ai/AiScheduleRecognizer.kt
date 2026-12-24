package top.zzemy.youke.data.api.ai

import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.AiConfig
import top.zzemy.youke.data.nlp.AiAssistantParsedResponse
import top.zzemy.youke.data.nlp.AiAssistantResponseParser
import top.zzemy.youke.data.nlp.AiParsedEvent
import top.zzemy.youke.data.nlp.AiParsedScheduleResult
import top.zzemy.youke.data.nlp.AiScheduleParseException
import top.zzemy.youke.data.nlp.AiSchedulePostProcessor
import top.zzemy.youke.data.nlp.AiSchedulePromptBuilder
import top.zzemy.youke.data.nlp.AiScheduleResponseParser
import top.zzemy.youke.data.repository.AiConfigRepository
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import org.koin.core.annotation.Single
import top.zzemy.youke.data.nlp.AiAssistantIntent
import top.zzemy.youke.data.nlp.AiLocalScheduleResponder
import top.zzemy.youke.data.nlp.DayScheduleContext
import kotlin.time.Clock

/**
 * AI 日程识别服务。
 *
 * 负责校验 AI 配置就绪状态与网络策略（通过 [OpenAiCompatibleClient]），
 * 构建校园日程及课表变更系统提示词并解析模型返回的结构化日程事件与课程变更提案。
 */
@Single
class AiScheduleRecognizer(
    private val aiConfigRepository: AiConfigRepository,
    private val openAiCompatibleClient: OpenAiCompatibleClient
) {
    /**
     * 识别自然语言文本，同时返回解析后的普通日程 [AiParsedEvent] 与课程变更提案 [AiParsedScheduleResult.courseChanges]。
     */
    suspend fun recognizeSchedule(
        inputText: String,
        semesterStartDate: LocalDate? = null,
        currentWeek: Int? = null,
        today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
        coursesWithWeeks: List<CourseWithWeeks> = emptyList(),
        upcomingExams: List<ScheduleEvent> = emptyList()
    ): AiParsedScheduleResult {
        val trimmedInput = inputText.trim()
        if (trimmedInput.isEmpty()) {
            throw AiClientException.InvalidConfig("请输入需要识别的日程内容")
        }

        val snapshot = aiConfigRepository.getSnapshot()
        val config = snapshot.config
        if (snapshot.decryptionError) {
            throw AiClientException.InvalidConfig("本地保存的 API Key 解密失败，请前往 AI 设置重新保存")
        }
        if (!config.enabled) {
            throw AiClientException.InvalidConfig("AI 智能识别未开启，请先前往 AI 设置启用")
        }
        if (!config.isReady) {
            throw AiClientException.InvalidConfig("AI 配置不完整，请先填写接口地址、模型名称与 API Key")
        }

        val systemPrompt = AiSchedulePromptBuilder.buildScheduleSystemPrompt(
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStartDate,
            courses = coursesWithWeeks,
            upcomingExams = upcomingExams
        )

        val rawContent = openAiCompatibleClient.complete(
            config = config,
            messages = listOf(
                AiChatMessage.system(systemPrompt),
                AiChatMessage.user(trimmedInput)
            ),
            jsonMode = true,
            temperature = 0.1
        )

        val parsed = AiScheduleResponseParser.parseScheduleOrThrow(rawContent)
        return AiSchedulePostProcessor.refineSchedule(
            parsed = parsed,
            inputText = trimmedInput,
            today = today,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek,
            coursesWithWeeks = coursesWithWeeks,
            existingExams = upcomingExams
        )
    }

    /**
     * 在 AI 助手对话模式下发起一次多轮问答/通知解析（支持附图），返回结构化的回复、日程与课程/考试变更提案。
     */
    suspend fun chatWithAssistant(
        userMessage: String,
        conversationHistory: List<AiChatMessage> = emptyList(),
        semesterStartDate: LocalDate? = null,
        currentWeek: Int? = null,
        today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
        courseTableName: String? = null,
        todayCourses: List<CourseWithWeeks> = emptyList(),
        upcomingExams: List<ScheduleEvent> = emptyList(),
        allCourses: List<CourseWithWeeks> = emptyList(),
        timeSlots: List<TimeSlot> = emptyList(),
        userImageUrls: List<String> = emptyList(),
        allExams: List<ScheduleEvent> = emptyList(),
        todayEvents: List<ScheduleEvent> = emptyList(),
        hasCourseTable: Boolean = true,
        isHoliday: Boolean = false,
        semesterTotalWeeks: Int? = null
    ): AiAssistantParsedResponse {
        val trimmedInput = userMessage.trim()
        val validImages = userImageUrls.map { it.trim() }.filter { it.isNotEmpty() }
        if (trimmedInput.isEmpty() && validImages.isEmpty()) {
            throw AiClientException.InvalidConfig("请输入问题、通知内容或添加需要识别的图片")
        }

        val config = requireReadyConfig()
        return chatWithAssistantWithConfig(
            config = config,
            userMessage = trimmedInput,
            conversationHistory = conversationHistory,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek,
            today = today,
            courseTableName = courseTableName,
            todayCourses = todayCourses,
            upcomingExams = upcomingExams,
            allCourses = allCourses,
            timeSlots = timeSlots,
            userImageUrls = validImages,
            allExams = allExams,
            todayEvents = todayEvents,
            hasCourseTable = hasCourseTable,
            isHoliday = isHoliday,
            semesterTotalWeeks = semesterTotalWeeks
        )
    }

    internal suspend fun chatWithAssistantWithConfig(
        config: AiConfig,
        userMessage: String,
        conversationHistory: List<AiChatMessage> = emptyList(),
        semesterStartDate: LocalDate? = null,
        currentWeek: Int? = null,
        today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
        courseTableName: String? = null,
        todayCourses: List<CourseWithWeeks> = emptyList(),
        upcomingExams: List<ScheduleEvent> = emptyList(),
        allCourses: List<CourseWithWeeks> = emptyList(),
        timeSlots: List<TimeSlot> = emptyList(),
        userImageUrls: List<String> = emptyList(),
        allExams: List<ScheduleEvent> = emptyList(),
        todayEvents: List<ScheduleEvent> = emptyList(),
        hasCourseTable: Boolean = true,
        isHoliday: Boolean = false,
        semesterTotalWeeks: Int? = null
    ): AiAssistantParsedResponse {
        val trimmedInput = userMessage.trim()
        val validImages = userImageUrls.map { it.trim() }.filter { it.isNotEmpty() }
        val systemPrompt = AiSchedulePromptBuilder.buildAssistantSystemPrompt(
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStartDate,
            courseTableName = courseTableName,
            todayCourses = todayCourses,
            upcomingExams = upcomingExams,
            allCourses = allCourses,
            timeSlots = timeSlots,
            todayEvents = todayEvents,
            hasCourseTable = hasCourseTable,
            isHoliday = isHoliday,
            semesterTotalWeeks = semesterTotalWeeks
        )

        val userChatMessage = AiVisionImageUtils.buildVisionUserMessage(
            text = trimmedInput,
            imageDataUrls = validImages
        )
        val trimmedHistory = trimConversationHistory(conversationHistory)

        val messages = buildList {
            add(AiChatMessage.system(systemPrompt))
            addAll(trimmedHistory)
            add(userChatMessage)
        }

        val rawContent = openAiCompatibleClient.complete(
            config = config,
            messages = messages,
            jsonMode = true,
            temperature = 0.2
        )

        val parsed = AiAssistantResponseParser.parse(rawContent).getOrElse { firstParseError ->
            // 仅在模型返回异常结构时做 1 次严格 JSON 提醒重试；API/网络/鉴权/限流错误已在上一步直接抛出
            val retryMessages = messages + listOf(
                AiChatMessage.assistant(rawContent.take(2_000)),
                AiChatMessage.user(
                    "请严格仅输出一个合法的 JSON 对象（包含 intent、reply、emptyClassroomQuery、events、courseChanges），不要输出额外说明或残缺 JSON。"
                )
            )
            val retryRaw = openAiCompatibleClient.complete(
                config = config,
                messages = retryMessages,
                jsonMode = true,
                temperature = 0.1
            )
            AiAssistantResponseParser.parse(retryRaw).getOrElse {
                throw firstParseError
            }
        }

        val examsForMatching = if (allExams.isNotEmpty()) allExams else upcomingExams
        var refined = AiSchedulePostProcessor.refineAssistant(
            parsed = parsed,
            inputText = trimmedInput,
            today = today,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek,
            coursesWithWeeks = allCourses,
            existingExams = examsForMatching
        )

        val previousUserText = trimmedHistory.lastOrNull { it.role == AiChatMessage.ROLE_USER }?.text
        val previousAssistantReply = trimmedHistory.lastOrNull { it.role == AiChatMessage.ROLE_ASSISTANT }
            ?.text
            ?.let { extractAssistantReplyFromHistory(it) }

        val userChanged = previousUserText != null &&
            normalizeForRepeatCheck(previousUserText) != normalizeForRepeatCheck(trimmedInput)
        val shouldCheckRepeat = trimmedInput.isNotBlank() &&
            userChanged &&
            previousAssistantReply != null &&
            refined.events.isEmpty() &&
            refined.courseChanges.isEmpty() &&
            refined.intent != AiAssistantIntent.EMPTY_CLASSROOM

        if (shouldCheckRepeat && isRepeatedReply(previousAssistantReply, refined.reply)) {
            val antiRepeatMessages = messages + listOf(
                AiChatMessage.assistant(formatAssistantHistoryJson(refined.reply, refined.intent.name)),
                AiChatMessage.user(
                    "不要重复上一条回答，请只回答用户最新问题：「$trimmedInput」。" +
                        "请严格仅输出一个合法的 JSON 对象（包含 intent、reply、emptyClassroomQuery、events、courseChanges）。"
                )
            )
            val retriedCandidate = runCatching {
                val retryRaw = openAiCompatibleClient.complete(
                    config = config,
                    messages = antiRepeatMessages,
                    jsonMode = true,
                    temperature = 0.2
                )
                val retryParsed = AiAssistantResponseParser.parse(retryRaw).getOrThrow()
                AiSchedulePostProcessor.refineAssistant(
                    parsed = retryParsed,
                    inputText = trimmedInput,
                    today = today,
                    semesterStartDate = semesterStartDate,
                    currentWeek = currentWeek,
                    coursesWithWeeks = allCourses,
                    existingExams = examsForMatching
                )
            }.getOrNull()

            refined = if (retriedCandidate != null && !isRepeatedReply(previousAssistantReply, retriedCandidate.reply)) {
                retriedCandidate
            } else {
                val localFallbackReply = AiLocalScheduleResponder.buildAntiRepeatLocalFallback(
                    userMessage = trimmedInput,
                    todayContext = DayScheduleContext(
                        date = today,
                        week = currentWeek,
                        courses = todayCourses,
                        events = todayEvents,
                        timeSlots = timeSlots,
                        hasCourseTable = hasCourseTable,
                        isHoliday = isHoliday,
                        semesterStartDate = semesterStartDate
                    )
                )
                val base = retriedCandidate ?: refined
                base.copy(
                    intent = AiAssistantIntent.CHAT,
                    reply = localFallbackReply,
                    events = emptyList(),
                    courseChanges = emptyList(),
                    emptyClassroomParams = null
                )
            }
        }

        if (refined.isPlainTextFallback &&
            refined.events.isEmpty() &&
            refined.courseChanges.isEmpty() &&
            refined.intent != AiAssistantIntent.EMPTY_CLASSROOM &&
            (validImages.isNotEmpty() || looksLikeScheduleEditRequest(trimmedInput))
        ) {
            val softHint = "（未识别到可直接应用的课表变更或日程条目；如需修改课表或添加日程，请补充明确课程名、日期/周次与节次后重试。）"
            val nextReply = if (refined.reply.contains("未识别到")) {
                refined.reply
            } else {
                "${refined.reply}\n\n$softHint"
            }
            return refined.copy(reply = nextReply)
        }

        return refined
    }

    private fun looksLikeScheduleEditRequest(inputText: String): Boolean {
        if (inputText.isBlank()) return false
        val isQuestion = inputText.endsWith("？") ||
            inputText.endsWith("?") ||
            inputText.contains("吗") ||
            inputText.contains("有什么") ||
            inputText.contains("有没有") ||
            inputText.contains("几节")
        if (isQuestion) return false
        val actionKeywords = listOf(
            "调课", "调整到", "调到", "停课", "改教室", "加课", "删掉", "删除课程",
            "添加日程", "记一下", "帮我加", "帮我改", "帮我删", "解析这段通知"
        )
        return actionKeywords.any { inputText.contains(it) }
    }

    private suspend fun requireReadyConfig() = aiConfigRepository.getSnapshot().let { snapshot ->
        val config = snapshot.config
        if (snapshot.decryptionError) {
            throw AiClientException.InvalidConfig("本地保存的 API Key 解密失败，请前往 AI 设置重新保存")
        }
        if (!config.enabled) {
            throw AiClientException.InvalidConfig("AI 智能识别未开启，请先前往 AI 设置启用")
        }
        if (!config.isReady) {
            throw AiClientException.InvalidConfig("AI 配置不完整，请先填写接口地址、模型名称与 API Key")
        }
        config
    }

    /**
     * 识别自然语言日程文本，返回解析后的 [AiParsedEvent] 列表。
     *
     * 失败时抛出 [AiClientException]（包含未开启/未配置、仅 Wi-Fi 拦截、鉴权失败、限流、网络异常等）
     * 或 [AiScheduleParseException]（响应格式无法解析）。
     */
    suspend fun recognize(
        inputText: String,
        semesterStartDate: LocalDate? = null,
        currentWeek: Int? = null,
        today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    ): List<AiParsedEvent> {
        return recognizeSchedule(
            inputText = inputText,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek,
            today = today
        ).events
    }

    /**
     * 将识别过程中抛出的异常转换为适合展示给用户的中文提示。
     */
    fun toUserMessage(
        error: Throwable,
        forAssistant: Boolean = false,
        hasImage: Boolean = false
    ): String {
        if (error is CancellationException) throw error
        return when (error) {
            is AiClientException.WifiRequired ->
                error.message ?: "已开启「仅 Wi-Fi 使用」，当前网络不可用，请连接 Wi-Fi 或在 AI 设置中关闭限制"
            is AiClientException.InvalidConfig ->
                error.message ?: "AI 尚未启用或配置不完整，请前往 AI 设置检查"
            is AiClientException.AuthError ->
                error.message ?: "API Key 无效或无权访问该模型，请前往 AI 设置检查密钥"
            is AiClientException.RateLimitError ->
                error.message ?: "AI 请求过于频繁或账户余额不足，请稍后再试"
            is AiClientException.ModelOrEndpointError -> {
                val base = error.message ?: "AI 接口地址或模型名称配置有误，请前往 AI 设置检查"
                if (hasImage) {
                    "当前模型或接口可能不支持图片识别，请前往 AI 设置更换支持视觉（Vision）的模型后再试：$base"
                } else {
                    base
                }
            }
            is AiClientException.NetworkError ->
                error.message ?: "网络连接失败或超时，请检查网络后重试"
            is AiClientException.ResponseFormatError ->
                if (hasImage) {
                    "AI 未返回有效 JSON 格式（当前模型可能不支持图片识别），请重试或更换支持图片的模型"
                } else {
                    error.message ?: if (forAssistant) {
                        "AI 返回格式异常，请重试或换一种表述"
                    } else {
                        "AI 返回格式异常，请重试或使用本地识别"
                    }
                }
            is AiScheduleParseException ->
                if (hasImage) {
                    "${error.message ?: "AI 返回格式异常"}（部分模型不支持图片识别），请重试或更换支持图片的模型"
                } else if (forAssistant) {
                    "${error.message ?: "AI 返回格式异常"}，请重试或换一种表述"
                } else {
                    "${error.message ?: "未解析出有效日程"}，可使用下方本地识别或手动填写"
                }
            else -> {
                if (forAssistant) {
                    "AI 服务暂时不可用，请稍后重试"
                } else {
                    "AI 识别失败，请稍后重试"
                }
            }
        }
    }

    companion object {
        const val MAX_HISTORY_MESSAGES = 8
        const val MAX_HISTORY_TOTAL_CHARS = 4_000
        const val MAX_HISTORY_ITEM_CHARS = 800

        private val historyJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        /**
         * 将历史助手回复格式化为规范 JSON 摘要（`{"intent":"...","reply":"..."}`），
         * 与系统要求的 JSON 输出格式保持一致，避免模型把纯文本历史当成可续写正文。
         */
        fun formatAssistantHistoryJson(
            reply: String,
            intent: String = "CHAT",
            maxTotalChars: Int = MAX_HISTORY_ITEM_CHARS
        ): String {
            val normalizedIntent = intent.trim().ifEmpty { "CHAT" }
            val cleanReply = reply.trim()
            if (maxTotalChars <= 32) {
                return buildJsonObject {
                    put("intent", normalizedIntent)
                    put("reply", "")
                }.toString()
            }

            var candidateReply = cleanReply
            var serialized = buildJsonObject {
                put("intent", normalizedIntent)
                put("reply", candidateReply)
            }.toString()

            if (serialized.length <= maxTotalChars) {
                return serialized
            }

            val overhead = serialized.length - candidateReply.length
            var maxReplyLen = (maxTotalChars - overhead - 1).coerceAtLeast(16)
            while (maxReplyLen > 0) {
                val clipped = candidateReply.take(maxReplyLen).trimEnd() + "…"
                serialized = buildJsonObject {
                    put("intent", normalizedIntent)
                    put("reply", clipped)
                }.toString()
                if (serialized.length <= maxTotalChars) {
                    return serialized
                }
                maxReplyLen = (maxReplyLen - (serialized.length - maxTotalChars).coerceAtLeast(8)).coerceAtLeast(0)
            }
            return buildJsonObject {
                put("intent", normalizedIntent)
                put("reply", "…")
            }.toString()
        }

        /**
         * 从历史 assistant 消息中提取实际文本回复（支持 JSON 摘要格式与纯文本格式）。
         */
        fun extractAssistantReplyFromHistory(rawText: String): String {
            val trimmed = rawText.trim()
            if (trimmed.startsWith("{")) {
                val obj = runCatching { historyJson.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
                val reply = (obj?.get("reply") as? JsonPrimitive)?.contentOrNull?.trim()
                if (!reply.isNullOrEmpty()) return reply
            }
            return trimmed
        }

        /**
         * 判断模型新回复是否复读了上一条 assistant 回复。
         *
         * 规范化空白与标点后：
         * - 完全相同返回 true；
         * - 一方包含另一方且长度接近（比例 >= 0.72 且短串 >= 12 字）返回 true；
         * - 较长文本（>= 12 字）在字符二元组 Dice 相似度与编辑距离相似度均高时返回 true；
         * - 对“今天 -> 明天”等日期切换追问与短寒暄避免误判。
         */
        fun isRepeatedReply(previousReply: String?, newReply: String?): Boolean {
            if (previousReply.isNullOrBlank() || newReply.isNullOrBlank()) return false
            val prevNorm = normalizeForRepeatCheck(previousReply)
            val newNorm = normalizeForRepeatCheck(newReply)
            if (prevNorm.isEmpty() || newNorm.isEmpty()) return false
            if (prevNorm == newNorm) return true

            val (shorter, longer) = if (prevNorm.length <= newNorm.length) {
                prevNorm to newNorm
            } else {
                newNorm to prevNorm
            }

            if (shorter.length >= 12 &&
                longer.contains(shorter) &&
                shorter.length.toDouble() / longer.length >= 0.72
            ) {
                return true
            }

            // 保护“今天 -> 明天”的正常追问回答（如“那明天呢”）
            val prevTodayOnly = (prevNorm.contains("今天") || prevNorm.contains("今日")) &&
                !prevNorm.contains("明天") && !prevNorm.contains("明日")
            val newTomorrowOnly = (newNorm.contains("明天") || newNorm.contains("明日")) &&
                !newNorm.contains("今天") && !newNorm.contains("今日")
            if (prevTodayOnly && newTomorrowOnly) {
                return false
            }

            if (shorter.length >= 12) {
                val dice = bigramDiceSimilarity(prevNorm, newNorm)
                if (dice >= 0.88) return true
                if (dice >= 0.82 && levenshteinSimilarity(prevNorm, newNorm) >= 0.78) return true
            }

            return false
        }

        private fun normalizeForRepeatCheck(text: String): String {
            return buildString(text.length) {
                for (ch in text) {
                    if (ch.isLetterOrDigit()) {
                        append(ch.lowercaseChar())
                    }
                }
            }
        }

        private fun bigramDiceSimilarity(a: String, b: String): Double {
            if (a.length < 2 || b.length < 2) return if (a == b) 1.0 else 0.0
            val aBigrams = HashMap<String, Int>()
            for (i in 0 until a.length - 1) {
                val bg = a.substring(i, i + 2)
                aBigrams[bg] = (aBigrams[bg] ?: 0) + 1
            }
            var intersection = 0
            for (i in 0 until b.length - 1) {
                val bg = b.substring(i, i + 2)
                val count = aBigrams[bg] ?: 0
                if (count > 0) {
                    intersection++
                    aBigrams[bg] = count - 1
                }
            }
            val totalBigrams = (a.length - 1) + (b.length - 1)
            return if (totalBigrams == 0) 0.0 else (2.0 * intersection) / totalBigrams
        }

        private fun levenshteinSimilarity(a: String, b: String): Double {
            val maxLen = maxOf(a.length, b.length)
            if (maxLen == 0) return 1.0
            if (a == b) return 1.0
            val prev = IntArray(b.length + 1) { it }
            val curr = IntArray(b.length + 1)
            for (i in 1..a.length) {
                curr[0] = i
                val ca = a[i - 1]
                for (j in 1..b.length) {
                    val cost = if (ca == b[j - 1]) 0 else 1
                    curr[j] = minOf(
                        curr[j - 1] + 1,
                        prev[j] + 1,
                        prev[j - 1] + cost
                    )
                }
                curr.copyInto(prev)
            }
            val dist = prev[b.length]
            return 1.0 - dist.toDouble() / maxLen
        }

        /**
         * 裁剪对话历史以控制上下文长度：保留最近 [maxMessages] 条且总字符数不超过 [maxTotalChars]，
         * 单条超过 [maxItemChars] 自动截断；始终保持时间顺序，且绝不影响 system 上下文与当前用户消息。
         */
        fun trimConversationHistory(
            history: List<AiChatMessage>,
            maxMessages: Int = MAX_HISTORY_MESSAGES,
            maxTotalChars: Int = MAX_HISTORY_TOTAL_CHARS,
            maxItemChars: Int = MAX_HISTORY_ITEM_CHARS
        ): List<AiChatMessage> {
            if (history.isEmpty() || maxMessages <= 0 || maxTotalChars <= 0) return emptyList()
            val filtered = history.filter { msg ->
                msg.role != AiChatMessage.ROLE_SYSTEM &&
                    (!msg.text.isNullOrBlank() || msg.imageUrls.isNotEmpty())
            }
            if (filtered.isEmpty()) return emptyList()

            val keptReversed = mutableListOf<AiChatMessage>()
            var remainingBudget = maxTotalChars

            for (msg in filtered.asReversed()) {
                if (keptReversed.size >= maxMessages) break
                val rawText = msg.text.orEmpty().trim()
                val cappedText = capHistoryMessageText(
                    role = msg.role,
                    rawText = rawText,
                    maxChars = maxItemChars
                )
                val cost = cappedText.length.coerceAtLeast(1)
                if (keptReversed.isNotEmpty() && cost > remainingBudget) {
                    break
                }
                val finalText = if (cost > remainingBudget && remainingBudget > 1) {
                    capHistoryMessageText(
                        role = msg.role,
                        rawText = cappedText,
                        maxChars = remainingBudget
                    )
                } else {
                    cappedText
                }
                // 历史消息不重复回传旧图片的 base64，避免请求体膨胀
                keptReversed.add(msg.copy(text = finalText, imageUrls = emptyList()))
                remainingBudget -= finalText.length.coerceAtLeast(1)
                if (remainingBudget <= 0) break
            }

            val chronological = keptReversed.asReversed().toMutableList()
            while (chronological.size > 1 &&
                chronological.first().role == AiChatMessage.ROLE_ASSISTANT &&
                chronological.any { it.role == AiChatMessage.ROLE_USER }
            ) {
                chronological.removeAt(0)
            }
            return chronological
        }

        private fun capHistoryMessageText(
            role: String,
            rawText: String,
            maxChars: Int
        ): String {
            if (rawText.length <= maxChars) return rawText
            if (role == AiChatMessage.ROLE_ASSISTANT && rawText.startsWith("{")) {
                val obj = runCatching { historyJson.parseToJsonElement(rawText) as? JsonObject }.getOrNull()
                val replyText = (obj?.get("reply") as? JsonPrimitive)?.contentOrNull
                val intentText = (obj?.get("intent") as? JsonPrimitive)?.contentOrNull ?: "CHAT"
                if (replyText != null) {
                    return formatAssistantHistoryJson(
                        reply = replyText,
                        intent = intentText,
                        maxTotalChars = maxChars
                    )
                }
            }
            return if (maxChars > 1) {
                rawText.take(maxChars - 1).trimEnd() + "…"
            } else {
                rawText.take(maxChars)
            }
        }
    }
}
