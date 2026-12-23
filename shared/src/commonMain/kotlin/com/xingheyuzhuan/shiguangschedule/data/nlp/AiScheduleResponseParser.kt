package com.xingheyuzhuan.shiguangschedule.data.nlp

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
 * AI 日程解析输出事件模型。
 */
data class AiParsedEvent(
    val type: String,
    val title: String,
    val date: LocalDate,
    val isAllDay: Boolean,
    val startTime: String?,
    val endTime: String?,
    val location: String?,
    val teacher: String?,
    val detail: String?,
    val weeks: List<Int>? = null
)

/**
 * AI 日程响应解析异常。
 */
class AiScheduleParseException(
    message: String,
    cause: Throwable? = null
) : IllegalArgumentException(message, cause)

/**
 * 容错型 AI 日程 JSON 响应解析器。
 *
 * 能够自动剥离推理模型的 `<think>...</think>` 思考块、Markdown 代码围栏以及前后解释性文本，
 * 兼容 `{"events":[...]}`、单事件对象 `{...}` 及顶层数组 `[...]`，并对字段进行宽松容错与严格校验。
 */
object AiScheduleResponseParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val THINK_BLOCK_REGEX = Regex("""(?is)<think>[\s\S]*?</think>""")
    private val CODE_FENCE_REGEX = Regex("""```(?:[a-zA-Z0-9_-]+)?\s*([\s\S]*?)\s*```""")
    private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val TIME_HH_MM_REGEX = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")
    private val ALLOWED_TYPES = setOf(
        SmartScheduleParser.TYPE_DAILY,
        SmartScheduleParser.TYPE_EXAM,
        SmartScheduleParser.TYPE_MAKEUP
    )

    private const val MAX_WEEK_NUMBER = 60
    private const val MAX_WEEKS_COUNT = 30

    /**
     * 解析模型原始返回文本为合法的 [AiParsedEvent] 列表。
     */
    fun parse(rawResponse: String): Result<List<AiParsedEvent>> {
        return runCatching { parseOrThrow(rawResponse) }
    }

    /**
     * 解析模型原始返回文本，失败时抛出 [AiScheduleParseException]。
     */
    fun parseOrThrow(rawResponse: String): List<AiParsedEvent> {
        val jsonPayload = extractJsonPayload(rawResponse)
        val root = try {
            json.parseToJsonElement(jsonPayload)
        } catch (e: Throwable) {
            throw AiScheduleParseException("AI 返回内容不是合法 JSON", e)
        }

        val rawObjects: List<JsonObject> = when (root) {
            is JsonObject -> {
                val eventsElem = root["events"]
                when {
                    eventsElem is JsonArray -> eventsElem.mapNotNull { it as? JsonObject }
                    eventsElem == null || eventsElem is JsonNull -> listOf(root)
                    else -> throw AiScheduleParseException("AI 返回的 events 字段格式不正确")
                }
            }
            is JsonArray -> root.mapNotNull { it as? JsonObject }
            else -> throw AiScheduleParseException("AI 返回的 JSON 根节点必须是对象或数组")
        }

        val parsed = rawObjects.mapNotNull { normalizeEvent(it) }
        if (parsed.isEmpty()) {
            throw AiScheduleParseException("未从 AI 返回中解析出有效日程")
        }
        return parsed
    }

    internal fun extractJsonPayload(rawResponse: String): String {
        val withoutThink = THINK_BLOCK_REGEX.replace(rawResponse, "").trim()
        if (withoutThink.isEmpty()) {
            throw AiScheduleParseException("AI 返回内容为空")
        }

        val fenceMatch = CODE_FENCE_REGEX.find(withoutThink)
        val unfenced = (fenceMatch?.groupValues?.getOrNull(1) ?: withoutThink).trim()

        val firstObj = unfenced.indexOf('{')
        val firstArr = unfenced.indexOf('[')

        return when {
            firstObj == -1 && firstArr == -1 ->
                throw AiScheduleParseException("AI 返回内容中未找到 JSON 结构")
            firstObj != -1 && (firstArr == -1 || firstObj < firstArr) -> {
                val lastObj = unfenced.lastIndexOf('}')
                if (lastObj <= firstObj) {
                    throw AiScheduleParseException("AI 返回的 JSON 对象不完整")
                }
                unfenced.substring(firstObj, lastObj + 1)
            }
            else -> {
                val lastArr = unfenced.lastIndexOf(']')
                if (lastArr <= firstArr) {
                    throw AiScheduleParseException("AI 返回的 JSON 数组不完整")
                }
                unfenced.substring(firstArr, lastArr + 1)
            }
        }
    }

    private fun normalizeEvent(obj: JsonObject): AiParsedEvent? {
        val title = obj["title"].asTrimmedStringOrNull() ?: return null
        val date = obj["date"].asIsoLocalDateOrNull() ?: return null

        val rawType = obj["type"].asTrimmedStringOrNull()?.uppercase()
        val type = if (rawType in ALLOWED_TYPES) rawType!! else SmartScheduleParser.TYPE_DAILY

        val requestedAllDay = obj["isAllDay"].asBooleanOrNull() ?: false
        val rawStartTime = obj["startTime"].asNormalizedTimeOrNull()
        val rawEndTime = obj["endTime"].asNormalizedTimeOrNull()

        val isAllDay = requestedAllDay || rawStartTime == null
        val startTime = if (isAllDay) null else rawStartTime
        val endTime = if (isAllDay || rawEndTime == null || (startTime != null && rawEndTime <= startTime)) {
            null
        } else {
            rawEndTime
        }

        val weeks = obj["weeks"].asNormalizedWeeksOrNull()

        return AiParsedEvent(
            type = type,
            title = title,
            date = date,
            isAllDay = isAllDay,
            startTime = startTime,
            endTime = endTime,
            location = obj["location"].asTrimmedStringOrNull(),
            teacher = obj["teacher"].asTrimmedStringOrNull(),
            detail = obj["detail"].asTrimmedStringOrNull(),
            weeks = weeks
        )
    }

    private fun JsonElement?.asTrimmedStringOrNull(): String? {
        val primitive = this as? JsonPrimitive ?: return null
        if (primitive is JsonNull || !primitive.isString) return null
        val trimmed = primitive.contentOrNull?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) {
            return null
        }
        return trimmed
    }

    private fun JsonElement?.asIsoLocalDateOrNull(): LocalDate? {
        val text = asTrimmedStringOrNull() ?: return null
        if (!ISO_DATE_REGEX.matches(text)) return null
        return runCatching { LocalDate.parse(text) }.getOrNull()
    }

    private fun JsonElement?.asNormalizedTimeOrNull(): String? {
        val text = asTrimmedStringOrNull() ?: return null
        val match = TIME_HH_MM_REGEX.matchEntire(text) ?: return null
        val hour = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val minute = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    }

    private fun JsonElement?.asBooleanOrNull(): Boolean? {
        val primitive = this as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        primitive.booleanOrNull?.let { return it }
        return when (primitive.contentOrNull?.trim()?.lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> null
        }
    }

    private fun JsonElement?.asNormalizedWeeksOrNull(): List<Int>? {
        val elements = when (this) {
            null, is JsonNull -> return null
            is JsonArray -> this.toList()
            is JsonPrimitive -> listOf(this)
            else -> return null
        }
        val normalized = elements.mapNotNull { elem ->
            val primitive = elem as? JsonPrimitive ?: return@mapNotNull null
            if (primitive is JsonNull) return@mapNotNull null
            primitive.intOrNull ?: primitive.contentOrNull?.trim()?.toIntOrNull()
        }
            .filter { it in 1..MAX_WEEK_NUMBER }
            .distinct()
            .sorted()
            .take(MAX_WEEKS_COUNT)

        return normalized.takeIf { it.isNotEmpty() }
    }
}
