package top.zzemy.youke.data.nlp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * AI 助手对话结构化响应模型。
 */
data class AiAssistantParsedResponse(
    val reply: String,
    val events: List<AiParsedEvent> = emptyList(),
    val courseChanges: List<AiParsedCourseChange> = emptyList()
)

/**
 * 容错型 AI 助手 JSON 响应解析器。
 *
 * 期望结构：`{"reply": "...", "events": [...], "courseChanges": [...]}`。
 * 对 `<think>` 块、Markdown 代码围栏、缺失字段（如省略 `events`/`courseChanges`）做容错处理，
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

        val rawReply = when (val replyElem = root["reply"]) {
            null, is JsonNull -> null
            is JsonPrimitive -> replyElem.contentOrNull?.trim()?.takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true)
            }
            else -> throw AiScheduleParseException("AI 返回的 reply 字段格式不正确")
        }

        val reply = when {
            rawReply != null -> rawReply
            parsedEvents.isNotEmpty() || parsedCourseChanges.isNotEmpty() ->
                "已为你整理出以下待确认内容，勾选后点击应用即可生效。"
            else -> throw AiScheduleParseException("AI 返回缺少 reply 回复内容")
        }

        return AiAssistantParsedResponse(
            reply = reply,
            events = parsedEvents,
            courseChanges = parsedCourseChanges
        )
    }
}
