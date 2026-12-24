package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * AI 助手对话结构化响应模型。
 */
data class AiAssistantParsedResponse(
    val reply: String,
    val events: List<AiParsedEvent> = emptyList(),
    val courseChanges: List<AiParsedCourseChange> = emptyList(),
    val intent: AiAssistantIntent = AiAssistantIntent.GENERAL,
    val emptyClassroomParams: AiEmptyClassroomParams? = null,
    val isPlainTextFallback: Boolean = false
)

/**
 * 容错型 AI 助手响应解析器。
 *
 * 期望结构：
 * `{"intent": "CHAT|SCHEDULE_OR_CHANGE|EMPTY_CLASSROOM", "reply": "...", "emptyClassroomQuery": {...}, "events": [...], "courseChanges": [...]}`。
 * 对 `<think>` 块、Markdown 代码围栏、缺失字段（如省略 `intent`/`emptyClassroomQuery`/`events`/`courseChanges`）做容错处理；
 * 若模型返回非空且可用的纯文本（无 JSON 结构）时，剥离 `<think>` 与代码围栏后按 `CHAT` 对话文本正常返回；
 * 仅在空响应、乱码、损坏 JSON 或无效结构时抛出可读中文 [AiScheduleParseException]。
 */
object AiAssistantResponseParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private const val MAX_ASSISTANT_RAW_CHARS = 60_000
    private const val MAX_REPLY_CHARS = 4_000
    private val CODE_FENCE_REGEX = Regex("""```([a-zA-Z0-9_-]*)\s*([\s\S]*?)\s*```""")
    private val JSON_SCHEMA_HINT_REGEX = Regex(""""(?:intent|reply|events|courseChanges|emptyClassroomQuery|classroomQuery)"\s*:""")

    /**
     * 解析模型原始输出为 [Result]<[AiAssistantParsedResponse]>。
     */
    fun parse(rawResponse: String): Result<AiAssistantParsedResponse> {
        return runCatching { parseOrThrow(rawResponse) }
    }

    /**
     * 解析模型原始输出为 [AiAssistantParsedResponse]，失败时抛出 [AiScheduleParseException]。
     */
    fun parseOrThrow(rawResponse: String): AiAssistantParsedResponse {
        val withoutThink = AiScheduleResponseParser.stripThinkBlocks(rawResponse)
        if (withoutThink.isEmpty()) {
            throw AiScheduleParseException("AI 返回内容为空")
        }

        if (withoutThink.length > MAX_ASSISTANT_RAW_CHARS) {
            val trimmedStart = withoutThink.trimStart()
            if (trimmedStart.startsWith("{") ||
                CODE_FENCE_REGEX.containsMatchIn(withoutThink) ||
                JSON_SCHEMA_HINT_REGEX.containsMatchIn(withoutThink)
            ) {
                throw AiScheduleParseException("AI 返回内容过长，请缩小问题范围后重试")
            }
            return buildPlainTextFallback(withoutThink.take(MAX_REPLY_CHARS) + "…（内容过长已截断）")
        }

        val jsonPayload = extractAssistantJsonPayloadOrNull(withoutThink)
        if (jsonPayload == null) {
            return buildPlainTextFallback(withoutThink)
        }

        val root = try {
            json.parseToJsonElement(jsonPayload)
        } catch (e: Throwable) {
            throw AiScheduleParseException("AI 返回内容不是合法 JSON", e)
        }

        if (root !is JsonObject) {
            throw AiScheduleParseException("AI 助手返回的 JSON 根节点必须是对象")
        }

        val eventsElem = root["events"]
        val rawEventObjects = when {
            eventsElem == null || eventsElem is JsonNull -> emptyList()
            eventsElem is JsonArray -> eventsElem.mapNotNull { it as? JsonObject }
            else -> throw AiScheduleParseException("AI 返回的 events 字段格式不正确")
        }

        val changesElem = root["courseChanges"]
        val rawChangeObjects = when {
            changesElem == null || changesElem is JsonNull -> emptyList()
            changesElem is JsonArray -> changesElem.mapNotNull { it as? JsonObject }
            else -> throw AiScheduleParseException("AI 返回的 courseChanges 字段格式不正确")
        }

        val parsedEvents = AiScheduleResponseParser.deduplicateAndCapEvents(
            rawEventObjects.mapNotNull { AiScheduleResponseParser.normalizeEvent(it) }
        )
        val parsedCourseChanges = AiScheduleResponseParser.deduplicateAndCapCourseChanges(
            rawChangeObjects.mapNotNull { AiScheduleResponseParser.normalizeCourseChange(it) }
        )

        val rawClassroomElem = root["emptyClassroomQuery"] ?: root["classroomQuery"]
        val emptyClassroomParams = when {
            rawClassroomElem == null || rawClassroomElem is JsonNull -> null
            rawClassroomElem is JsonObject -> parseEmptyClassroomParams(rawClassroomElem)
            else -> null
        }

        val parsedIntent = parseIntent(
            rawIntent = (root["intent"] as? JsonPrimitive)?.contentOrNull,
            hasClassroomParams = emptyClassroomParams != null,
            hasProposals = parsedEvents.isNotEmpty() || parsedCourseChanges.isNotEmpty()
        )

        val rawReply = when (val replyElem = root["reply"]) {
            null, is JsonNull -> null
            is JsonPrimitive -> replyElem.contentOrNull?.trim()?.takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true)
            }?.let { AiScheduleResponseParser.sanitizeBoundedText(it, MAX_REPLY_CHARS, preserveNewlines = true) }
                ?.takeIf { it.isNotEmpty() }
            else -> throw AiScheduleParseException("AI 返回的 reply 字段格式不正确")
        }

        val reply = when {
            rawReply != null -> rawReply
            parsedIntent == AiAssistantIntent.EMPTY_CLASSROOM ->
                "正在为你查询符合条件的教室信息。"
            parsedEvents.isNotEmpty() || parsedCourseChanges.isNotEmpty() ->
                "已为你整理出以下待确认内容，勾选后点击应用即可生效。"
            else -> throw AiScheduleParseException("AI 返回缺少 reply 回复内容")
        }

        return AiAssistantParsedResponse(
            reply = reply,
            events = parsedEvents,
            courseChanges = parsedCourseChanges,
            intent = parsedIntent,
            emptyClassroomParams = emptyClassroomParams,
            isPlainTextFallback = false
        )
    }

    /**
     * 尝试从响应中提取助手 JSON 负载；若确认是无 JSON 的普通纯文本则返回 null 以便降级为纯文本回复。
     * 若发现明确意图为 JSON 但损坏/不完整的结构，则抛出 [AiScheduleParseException]。
     */
    private fun extractAssistantJsonPayloadOrNull(withoutThink: String): String? {
        val fenceMatches = CODE_FENCE_REGEX.findAll(withoutThink).toList()
        var sawExplicitJsonFenceFailure = false
        for (fenceMatch in fenceMatches) {
            val lang = fenceMatch.groupValues[1].trim().lowercase()
            val body = fenceMatch.groupValues[2].trim()
            val isExplicitJsonFence = lang == "json" || body.trimStart().startsWith("{")
            val fenceScan = AiScheduleResponseParser.scanBalancedJsonSegments(body, '{', '}')
            val validInFence = selectPreferredAssistantJson(fenceScan.candidates)
            if (validInFence != null) {
                return validInFence
            }
            if (isExplicitJsonFence) {
                sawExplicitJsonFenceFailure = true
            }
        }
        if (sawExplicitJsonFenceFailure) {
            throw AiScheduleParseException("AI 返回的 JSON 对象不完整")
        }

        val trimmedStart = withoutThink.trimStart()
        val scan = AiScheduleResponseParser.scanBalancedJsonSegments(withoutThink, '{', '}')
        val preferred = selectPreferredAssistantJson(scan.candidates)
        if (preferred != null) {
            return preferred
        }

        if (trimmedStart.startsWith("{")) {
            throw AiScheduleParseException("AI 返回的 JSON 对象不完整")
        }

        if (trimmedStart.startsWith("[") && withoutThink.trimEnd().endsWith("]")) {
            val parsedArray = runCatching { json.parseToJsonElement(withoutThink.trim()) }.getOrNull()
            if (parsedArray is JsonArray) {
                return withoutThink.trim()
            }
        }

        if ((scan.hasUnclosedStart || trimmedStart.startsWith("```json", ignoreCase = true)) &&
            JSON_SCHEMA_HINT_REGEX.containsMatchIn(withoutThink)
        ) {
            throw AiScheduleParseException("AI 返回的 JSON 对象不完整")
        }

        return null
    }

    private fun selectPreferredAssistantJson(candidates: List<String>): String? {
        if (candidates.isEmpty()) return null
        val parsedObjects = candidates.mapNotNull { cand ->
            val obj = runCatching { json.parseToJsonElement(cand) }.getOrNull() as? JsonObject
            if (obj != null) cand to obj else null
        }
        if (parsedObjects.isEmpty()) return null

        return parsedObjects.maxByOrNull { (_, obj) ->
            var score = 0
            if (obj.containsKey("reply")) score += 4
            if (obj.containsKey("events")) score += 3
            if (obj.containsKey("courseChanges")) score += 3
            if (obj.containsKey("emptyClassroomQuery") || obj.containsKey("classroomQuery")) score += 3
            if (obj.containsKey("intent")) score += 2
            score
        }?.first
    }

    private fun buildPlainTextFallback(withoutThink: String): AiAssistantParsedResponse {
        val unfenced = CODE_FENCE_REGEX
            .replace(withoutThink) { match -> match.groupValues[2].trim() }
            .replace(Regex("""^\s*```[a-zA-Z0-9_-]*\s*"""), "")
            .replace(Regex("""\s*```\s*$"""), "")
            .trim()

        if (unfenced.isEmpty()) {
            throw AiScheduleParseException("AI 返回内容为空")
        }

        if (isGarbledOrUnusable(unfenced)) {
            throw AiScheduleParseException("AI 返回内容异常，请重试")
        }

        val bounded = AiScheduleResponseParser.sanitizeBoundedText(
            raw = unfenced,
            maxLength = MAX_REPLY_CHARS,
            preserveNewlines = true
        )
        if (bounded.isEmpty()) {
            throw AiScheduleParseException("AI 返回内容为空")
        }

        return AiAssistantParsedResponse(
            reply = bounded,
            events = emptyList(),
            courseChanges = emptyList(),
            intent = AiAssistantIntent.CHAT,
            emptyClassroomParams = null,
            isPlainTextFallback = true
        )
    }

    private fun isGarbledOrUnusable(text: String): Boolean {
        if (text.none { it.isLetterOrDigit() }) return true
        val replacementCount = text.count { it == '\uFFFD' }
        if (replacementCount > 0 && replacementCount * 3 >= text.length) return true
        val controlCount = text.count { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }
        if (controlCount > 0 && controlCount * 4 >= text.length) return true
        return false
    }

    private fun parseIntent(
        rawIntent: String?,
        hasClassroomParams: Boolean,
        hasProposals: Boolean
    ): AiAssistantIntent {
        val normalized = rawIntent?.trim()?.uppercase().orEmpty()
        return when (normalized) {
            "EMPTY_CLASSROOM", "CLASSROOM", "QUERY_EMPTY_CLASSROOM", "EMPTY_ROOM" ->
                AiAssistantIntent.EMPTY_CLASSROOM
            "CHAT", "QA" -> AiAssistantIntent.CHAT
            "SCHEDULE_OR_CHANGE", "SCHEDULE", "COURSE_CHANGE" ->
                AiAssistantIntent.SCHEDULE_OR_CHANGE
            else -> when {
                hasClassroomParams -> AiAssistantIntent.EMPTY_CLASSROOM
                hasProposals -> AiAssistantIntent.SCHEDULE_OR_CHANGE
                else -> AiAssistantIntent.GENERAL
            }
        }
    }

    private fun parseEmptyClassroomParams(obj: JsonObject): AiEmptyClassroomParams {
        val date = stringField(obj, "date")?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }
        val week = intField(obj, "week")?.takeIf { it in 1..30 }
        val weekday = intField(obj, "weekday")?.takeIf { it in 1..7 }
        val period = ClassroomDayPeriod.fromRaw(stringField(obj, "period"))
        val startSection = intField(obj, "startSection")?.takeIf { it in 1..12 }
        val endSection = intField(obj, "endSection")?.takeIf { it in 1..12 }
        val campus = stringField(obj, "campus")
        val building = stringField(obj, "building")
        val minSeats = intField(obj, "minSeats")?.takeIf { it > 0 }
        val onlyBorrowable = boolField(obj, "onlyBorrowable")
        val keyword = stringField(obj, "keyword")

        return AiEmptyClassroomParams(
            date = date,
            week = week,
            weekday = weekday,
            period = period,
            startSection = startSection,
            endSection = endSection,
            campus = campus,
            building = building,
            minSeats = minSeats,
            onlyBorrowable = onlyBorrowable,
            keyword = keyword
        )
    }

    private fun stringField(obj: JsonObject, key: String): String? {
        val elem: JsonElement = obj[key] ?: return null
        if (elem is JsonNull) return null
        val primitive = elem as? JsonPrimitive ?: return null
        return primitive.contentOrNull?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
        }
    }

    private fun intField(obj: JsonObject, key: String): Int? {
        val elem: JsonElement = obj[key] ?: return null
        if (elem is JsonNull) return null
        val primitive = elem as? JsonPrimitive ?: return null
        return primitive.intOrNull ?: primitive.contentOrNull?.trim()?.toIntOrNull()
    }

    private fun boolField(obj: JsonObject, key: String): Boolean? {
        val elem: JsonElement = obj[key] ?: return null
        if (elem is JsonNull) return null
        val primitive = elem as? JsonPrimitive ?: return null
        return primitive.booleanOrNull ?: when (primitive.contentOrNull?.trim()?.lowercase()) {
            "true", "1", "是" -> true
            "false", "0", "否" -> false
            else -> null
        }
    }
}
