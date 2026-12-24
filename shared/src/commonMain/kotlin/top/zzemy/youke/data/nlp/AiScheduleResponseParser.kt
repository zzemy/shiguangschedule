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
 * AI 综合解析结果：包含普通日程事件与课表变更提案。
 */
data class AiParsedScheduleResult(
    val events: List<AiParsedEvent> = emptyList(),
    val courseChanges: List<AiParsedCourseChange> = emptyList()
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
 * 兼容 `{"events":[...],"courseChanges":[...]}`、单事件对象 `{...}` 及顶层数组 `[...]`，并对字段进行宽松容错与严格校验。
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
    private const val MAX_SECTION_NUMBER = 20

    /**
     * 解析模型原始返回文本为合法的 [AiParsedEvent] 列表。
     */
    fun parse(rawResponse: String): Result<List<AiParsedEvent>> {
        return runCatching { parseOrThrow(rawResponse) }
    }

    /**
     * 解析模型原始返回文本为 [AiParsedScheduleResult]（包含 events 与 courseChanges）。
     */
    fun parseSchedule(rawResponse: String): Result<AiParsedScheduleResult> {
        return runCatching { parseScheduleOrThrow(rawResponse) }
    }

    /**
     * 解析模型原始返回文本，失败时抛出 [AiScheduleParseException]。
     */
    fun parseOrThrow(rawResponse: String): List<AiParsedEvent> {
        val result = parseScheduleOrThrow(rawResponse, requireEvents = true)
        return result.events
    }

    /**
     * 解析模型原始返回文本为 [AiParsedScheduleResult]，当 events 与 courseChanges 均为空时抛出异常。
     */
    fun parseScheduleOrThrow(rawResponse: String): AiParsedScheduleResult {
        return parseScheduleOrThrow(rawResponse, requireEvents = false)
    }

    private fun parseScheduleOrThrow(
        rawResponse: String,
        requireEvents: Boolean
    ): AiParsedScheduleResult {
        val jsonPayload = extractJsonPayload(rawResponse)
        val root = try {
            json.parseToJsonElement(jsonPayload)
        } catch (e: Throwable) {
            throw AiScheduleParseException("AI 返回内容不是合法 JSON", e)
        }

        val rawEventObjects: List<JsonObject>
        val rawCourseChangeObjects: List<JsonObject>

        when (root) {
            is JsonObject -> {
                val eventsElem = root["events"]
                val changesElem = root["courseChanges"]
                rawEventObjects = when {
                    eventsElem is JsonArray -> eventsElem.mapNotNull { it as? JsonObject }
                    eventsElem == null || eventsElem is JsonNull -> {
                        if (changesElem != null && changesElem !is JsonNull) emptyList() else listOf(root)
                    }
                    else -> throw AiScheduleParseException("AI 返回的 events 字段格式不正确")
                }
                rawCourseChangeObjects = when {
                    changesElem is JsonArray -> changesElem.mapNotNull { it as? JsonObject }
                    changesElem == null || changesElem is JsonNull -> emptyList()
                    else -> throw AiScheduleParseException("AI 返回的 courseChanges 字段格式不正确")
                }
            }

            is JsonArray -> {
                rawEventObjects = root.mapNotNull { it as? JsonObject }
                rawCourseChangeObjects = emptyList()
            }

            else -> throw AiScheduleParseException("AI 返回的 JSON 根节点必须是对象或数组")
        }

        val parsedEvents = rawEventObjects.mapNotNull { normalizeEvent(it) }
        val parsedCourseChanges = rawCourseChangeObjects.mapNotNull { normalizeCourseChange(it) }

        if (requireEvents && parsedEvents.isEmpty()) {
            throw AiScheduleParseException("未从 AI 返回中解析出有效日程")
        }
        if (parsedEvents.isEmpty() && parsedCourseChanges.isEmpty()) {
            throw AiScheduleParseException("未从 AI 返回中解析出有效日程或课程变更")
        }
        return AiParsedScheduleResult(
            events = parsedEvents,
            courseChanges = parsedCourseChanges
        )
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

    internal fun normalizeEvent(obj: JsonObject): AiParsedEvent? {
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

    internal fun normalizeCourseChange(obj: JsonObject): AiParsedCourseChange? {
        val rawAction = obj["action"].asTrimmedStringOrNull()?.uppercase() ?: return null
        val action = runCatching { CourseChangeAction.valueOf(rawAction) }.getOrNull() ?: return null
        val rawName = obj["courseName"].asTrimmedStringOrNull()
            ?: obj["examName"].asTrimmedStringOrNull()
            ?: obj["title"].asTrimmedStringOrNull()
            ?: return null
        val courseName = CourseChangePlanner.cleanCourseName(rawName)
        if (courseName.isEmpty()) return null

        val fromWeek = obj["fromWeek"].asBoundedIntOrNull(1, MAX_WEEK_NUMBER)
        val fromDay = obj["fromDay"].asBoundedIntOrNull(1, 7)
        val (fromStart, fromEnd) = normalizeSectionPair(
            obj["fromStartSection"].asBoundedIntOrNull(1, MAX_SECTION_NUMBER),
            obj["fromEndSection"].asBoundedIntOrNull(1, MAX_SECTION_NUMBER)
        )

        val toWeek = obj["toWeek"].asBoundedIntOrNull(1, MAX_WEEK_NUMBER)
        val toDay = obj["toDay"].asBoundedIntOrNull(1, 7)
            ?: obj["day"].asBoundedIntOrNull(1, 7)
        val (toStart, toEnd) = normalizeSectionPair(
            obj["toStartSection"].asBoundedIntOrNull(1, MAX_SECTION_NUMBER)
                ?: obj["startSection"].asBoundedIntOrNull(1, MAX_SECTION_NUMBER),
            obj["toEndSection"].asBoundedIntOrNull(1, MAX_SECTION_NUMBER)
                ?: obj["endSection"].asBoundedIntOrNull(1, MAX_SECTION_NUMBER)
        )

        val weeksText = obj["weeksText"].asTrimmedStringOrNull()
            ?: obj["weekRange"].asTrimmedStringOrNull()
            ?: (obj["weeks"] as? JsonPrimitive)?.takeIf { it.isString }?.asTrimmedStringOrNull()
        val weeksArray = (obj["weeks"] as? JsonArray)?.asNormalizedWeeksOrNull(maxCount = MAX_WEEK_NUMBER)
        val weeks = weeksArray ?: weeksText?.let { CourseChangePlanner.parseWeeksText(it) }?.takeIf { it.isNotEmpty() }

        val customStartTime = obj["customStartTime"].asNormalizedTimeOrNull()
        val customEndTime = obj["customEndTime"].asNormalizedTimeOrNull()
        val examCancel = obj["examCancel"].asBooleanOrNull() ?: false
        val fromDate = obj["fromDate"].asIsoLocalDateOrNull()?.toString()
        val fromStartTime = obj["fromStartTime"].asNormalizedTimeOrNull()
        val fromEndTime = obj["fromEndTime"].asNormalizedTimeOrNull()
        val fromLocation = obj["fromLocation"].asTrimmedStringOrNull()?.let(::normalizeDashes)
        val toDate = obj["toDate"].asIsoLocalDateOrNull()?.toString()
        val toStartTime = obj["toStartTime"].asNormalizedTimeOrNull()
        val toEndTime = obj["toEndTime"].asNormalizedTimeOrNull()
        val newTitle = obj["newTitle"].asTrimmedStringOrNull()

        val location = obj["location"].asTrimmedStringOrNull()?.let(::normalizeDashes)?.takeIf {
            it != "不变" && it != "原地点"
        }
        val teacher = obj["teacher"].asTrimmedStringOrNull()
        val reason = obj["reason"].asTrimmedStringOrNull()

        return AiParsedCourseChange(
            action = action,
            courseName = courseName,
            fromWeek = fromWeek,
            fromDay = fromDay,
            fromStartSection = fromStart,
            fromEndSection = fromEnd,
            toWeek = toWeek,
            toDay = toDay,
            toStartSection = toStart,
            toEndSection = toEnd,
            location = location,
            teacher = teacher,
            reason = reason,
            weeks = weeks,
            weeksText = weeksText,
            customStartTime = customStartTime,
            customEndTime = customEndTime,
            examCancel = examCancel,
            fromDate = fromDate,
            fromStartTime = fromStartTime,
            fromEndTime = fromEndTime,
            fromLocation = fromLocation,
            toDate = toDate,
            toStartTime = toStartTime,
            toEndTime = toEndTime,
            newTitle = newTitle
        )
    }

    private fun normalizeSectionPair(start: Int?, end: Int?): Pair<Int?, Int?> {
        if (start == null && end == null) return null to null
        val s = start ?: end!!
        val e = end ?: s
        return minOf(s, e) to maxOf(s, e)
    }

    private fun normalizeDashes(text: String): String =
        text.replace('－', '-')
            .replace('—', '-')
            .replace('–', '-')
            .replace('−', '-')
            .replace('﹣', '-')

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

    private fun JsonElement?.asBoundedIntOrNull(min: Int, max: Int): Int? {
        val primitive = this as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        val value = primitive.intOrNull ?: primitive.contentOrNull?.trim()?.toIntOrNull() ?: return null
        return value.takeIf { it in min..max }
    }

    private fun JsonElement?.asNormalizedWeeksOrNull(maxCount: Int = MAX_WEEKS_COUNT): List<Int>? {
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
            .take(maxCount)

        return normalized.takeIf { it.isNotEmpty() }
    }
}
