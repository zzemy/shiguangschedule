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
    val emptyClassroomParams: AiEmptyClassroomParams? = null
)

/**
 * 容错型 AI 助手 JSON 响应解析器。
 *
 * 期望结构：
 * `{"intent": "CHAT|SCHEDULE_OR_CHANGE|EMPTY_CLASSROOM", "reply": "...", "emptyClassroomQuery": {...}, "events": [...], "courseChanges": [...]}`。
 * 对 `<think>` 块、Markdown 代码围栏、缺失字段（如省略 `intent`/`emptyClassroomQuery`/`events`/`courseChanges`）做容错处理，
 * 并在非法 JSON 或完全无效结构时抛出可读中文 [AiScheduleParseException]。
 */
object AiAssistantResponseParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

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
        val jsonPayload = AiScheduleResponseParser.extractJsonPayload(rawResponse)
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

        val parsedEvents = rawEventObjects.mapNotNull { AiScheduleResponseParser.normalizeEvent(it) }
        val parsedCourseChanges = rawChangeObjects.mapNotNull { AiScheduleResponseParser.normalizeCourseChange(it) }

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
            }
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
            emptyClassroomParams = emptyClassroomParams
        )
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
