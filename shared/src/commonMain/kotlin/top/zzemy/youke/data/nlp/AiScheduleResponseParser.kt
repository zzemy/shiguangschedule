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

    private val THINK_CLOSED_REGEX = Regex("""(?is)<think>[\s\S]*?</think>""")
    private val THINK_UNCLOSED_REGEX = Regex("""(?is)<think>[\s\S]*$""")
    private val CODE_FENCE_REGEX = Regex("""```(?:[a-zA-Z0-9_-]+)?\s*([\s\S]*?)\s*```""")
    private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val TIME_HH_MM_REGEX = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")
    private val ALLOWED_TYPES = setOf(
        SmartScheduleParser.TYPE_DAILY,
        SmartScheduleParser.TYPE_EXAM,
        SmartScheduleParser.TYPE_MAKEUP
    )

    internal const val MAX_RAW_RESPONSE_CHARS = 60_000
    internal const val MAX_EVENTS_COUNT = 30
    internal const val MAX_COURSE_CHANGES_COUNT = 20
    internal const val MAX_TITLE_CHARS = 80
    internal const val MAX_LOCATION_CHARS = 60
    internal const val MAX_TEACHER_CHARS = 40
    internal const val MAX_DETAIL_CHARS = 300
    internal const val MAX_REASON_CHARS = 200
    internal const val MAX_WEEKS_TEXT_CHARS = 60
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
        if (rawResponse.length > MAX_RAW_RESPONSE_CHARS) {
            throw AiScheduleParseException("AI 返回内容过长，请简化输入后重试")
        }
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

        val parsedEvents = deduplicateAndCapEvents(rawEventObjects.mapNotNull { normalizeEvent(it) })
        val parsedCourseChanges = deduplicateAndCapCourseChanges(
            rawCourseChangeObjects.mapNotNull { normalizeCourseChange(it) }
        )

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

    internal fun stripThinkBlocks(raw: String): String {
        val withoutClosed = THINK_CLOSED_REGEX.replace(raw, "")
        return THINK_UNCLOSED_REGEX.replace(withoutClosed, "").trim()
    }

    internal data class BalancedJsonScan(
        val candidates: List<String>,
        val hasUnclosedStart: Boolean
    )

    internal fun scanBalancedJsonSegments(
        text: String,
        openChar: Char = '{',
        closeChar: Char = '}'
    ): BalancedJsonScan {
        val candidates = mutableListOf<String>()
        var depth = 0
        var startIdx = -1
        var inString = false
        var escaped = false

        for (i in text.indices) {
            val ch = text[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                continue
            }

            if (ch == '"') {
                if (depth > 0) inString = true
                continue
            }

            if (ch == openChar) {
                if (depth == 0) startIdx = i
                depth++
            } else if (ch == closeChar && depth > 0) {
                depth--
                if (depth == 0 && startIdx >= 0) {
                    candidates.add(text.substring(startIdx, i + 1))
                    startIdx = -1
                }
            }
        }
        return BalancedJsonScan(
            candidates = candidates,
            hasUnclosedStart = depth > 0 && startIdx >= 0
        )
    }

    internal fun sanitizeBoundedText(
        raw: String,
        maxLength: Int,
        preserveNewlines: Boolean = false
    ): String {
        val cleaned = buildString(minOf(raw.length, maxLength + 16)) {
            for (ch in raw) {
                if (ch == '\uFFFD') continue
                if (ch.isISOControl()) {
                    if (preserveNewlines && (ch == '\n' || ch == '\t')) {
                        append(ch)
                    } else if (ch == '\r') {
                        // skip \r
                    } else {
                        append(' ')
                    }
                } else {
                    append(ch)
                }
            }
        }.let { text ->
            if (preserveNewlines) {
                text.replace(Regex("""\n{3,}"""), "\n\n").trim()
            } else {
                text.replace(Regex("""\s+"""), " ").trim()
            }
        }
        if (cleaned.length <= maxLength) return cleaned
        return cleaned.take(maxLength).trimEnd() + "…"
    }

    internal fun deduplicateAndCapEvents(events: List<AiParsedEvent>): List<AiParsedEvent> {
        if (events.isEmpty()) return emptyList()
        return events.distinctBy { ev ->
            listOf(
                ev.type,
                ev.title.lowercase(),
                ev.date.toString(),
                ev.isAllDay.toString(),
                ev.startTime.orEmpty(),
                ev.endTime.orEmpty(),
                ev.location.orEmpty().lowercase(),
                ev.weeks?.joinToString(",").orEmpty()
            ).joinToString("|")
        }.take(MAX_EVENTS_COUNT)
    }

    internal fun deduplicateAndCapCourseChanges(
        changes: List<AiParsedCourseChange>
    ): List<AiParsedCourseChange> {
        if (changes.isEmpty()) return emptyList()
        return changes.distinctBy { ch ->
            listOf(
                ch.action.name,
                CourseChangePlanner.cleanCourseName(ch.courseName).lowercase(),
                ch.fromWeek?.toString().orEmpty(),
                ch.fromDay?.toString().orEmpty(),
                ch.fromStartSection?.toString().orEmpty(),
                ch.toWeek?.toString().orEmpty(),
                ch.toDay?.toString().orEmpty(),
                ch.toStartSection?.toString().orEmpty(),
                ch.weeks?.joinToString(",").orEmpty(),
                ch.fromDate.orEmpty(),
                ch.toDate.orEmpty(),
                ch.toStartTime.orEmpty(),
                ch.examCancel.toString(),
                ch.location.orEmpty().lowercase()
            ).joinToString("|")
        }.take(MAX_COURSE_CHANGES_COUNT)
    }

    internal fun extractJsonPayload(rawResponse: String): String {
        val withoutThink = stripThinkBlocks(rawResponse)
        if (withoutThink.isEmpty()) {
            throw AiScheduleParseException("AI 返回内容为空")
        }

        val fenceBodies = CODE_FENCE_REGEX.findAll(withoutThink)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .toList()
        val searchTargets = if (fenceBodies.isNotEmpty()) fenceBodies + withoutThink else listOf(withoutThink)

        var sawUnclosedObject = false
        var sawUnclosedArray = false

        for (target in searchTargets) {
            val firstObjIdx = target.indexOf('{')
            val firstArrIdx = target.indexOf('[')
            val arrayFirst = firstArrIdx != -1 && (firstObjIdx == -1 || firstArrIdx < firstObjIdx)

            val objScan = scanBalancedJsonSegments(target, '{', '}')
            val arrScan = scanBalancedJsonSegments(target, '[', ']')
            if (objScan.hasUnclosedStart) sawUnclosedObject = true
            if (arrScan.hasUnclosedStart) sawUnclosedArray = true

            if (arrayFirst) {
                val validArr = arrScan.candidates.firstOrNull { cand ->
                    runCatching { json.parseToJsonElement(cand) }.getOrNull() is JsonArray
                }
                if (validArr != null) {
                    return validArr
                }
            }

            val validObjects = objScan.candidates.mapNotNull { cand ->
                val elem = runCatching { json.parseToJsonElement(cand) }.getOrNull() as? JsonObject
                if (elem != null) cand to elem else null
            }
            val preferredObj = validObjects.firstOrNull { (_, obj) ->
                obj.containsKey("events") || obj.containsKey("courseChanges")
            } ?: validObjects.firstOrNull()
            if (preferredObj != null) {
                return preferredObj.first
            }

            if (!arrayFirst) {
                val validArr = arrScan.candidates.firstOrNull { cand ->
                    runCatching { json.parseToJsonElement(cand) }.getOrNull() is JsonArray
                }
                if (validArr != null) {
                    return validArr
                }
            }
        }

        if (sawUnclosedObject) {
            throw AiScheduleParseException("AI 返回的 JSON 对象不完整")
        }
        if (sawUnclosedArray) {
            throw AiScheduleParseException("AI 返回的 JSON 数组不完整")
        }

        val joined = searchTargets.first()
        val firstObj = joined.indexOf('{')
        val firstArr = joined.indexOf('[')
        if (firstObj == -1 && firstArr == -1) {
            throw AiScheduleParseException("AI 返回内容中未找到 JSON 结构")
        }
        throw AiScheduleParseException("AI 返回内容不是合法 JSON")
    }

    internal fun normalizeEvent(obj: JsonObject): AiParsedEvent? {
        val rawTitle = obj["title"].asTrimmedStringOrNull() ?: return null
        val title = sanitizeBoundedText(rawTitle, MAX_TITLE_CHARS).ifEmpty { return null }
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
            location = obj["location"].asTrimmedStringOrNull()
                ?.let { sanitizeBoundedText(it, MAX_LOCATION_CHARS) }
                ?.takeIf { it.isNotEmpty() },
            teacher = obj["teacher"].asTrimmedStringOrNull()
                ?.let { sanitizeBoundedText(it, MAX_TEACHER_CHARS) }
                ?.takeIf { it.isNotEmpty() },
            detail = obj["detail"].asTrimmedStringOrNull()
                ?.let { sanitizeBoundedText(it, MAX_DETAIL_CHARS, preserveNewlines = true) }
                ?.takeIf { it.isNotEmpty() },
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
        val courseName = sanitizeBoundedText(
            CourseChangePlanner.cleanCourseName(rawName),
            MAX_TITLE_CHARS
        )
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

        val weeksText = (obj["weeksText"].asTrimmedStringOrNull()
            ?: obj["weekRange"].asTrimmedStringOrNull()
            ?: (obj["weeks"] as? JsonPrimitive)?.takeIf { it.isString }?.asTrimmedStringOrNull())
            ?.let { sanitizeBoundedText(it, MAX_WEEKS_TEXT_CHARS) }
            ?.takeIf { it.isNotEmpty() }
        val weeksArray = (obj["weeks"] as? JsonArray)?.asNormalizedWeeksOrNull(maxCount = MAX_WEEK_NUMBER)
        val weeks = weeksArray ?: weeksText?.let { CourseChangePlanner.parseWeeksText(it) }?.takeIf { it.isNotEmpty() }

        val customStartTime = obj["customStartTime"].asNormalizedTimeOrNull()
        val customEndTime = obj["customEndTime"].asNormalizedTimeOrNull()
        val examCancel = obj["examCancel"].asBooleanOrNull() ?: false
        val fromDate = obj["fromDate"].asIsoLocalDateOrNull()?.toString()
        val fromStartTime = obj["fromStartTime"].asNormalizedTimeOrNull()
        val fromEndTime = obj["fromEndTime"].asNormalizedTimeOrNull()
        val fromLocation = obj["fromLocation"].asTrimmedStringOrNull()
            ?.let(::normalizeDashes)
            ?.let { sanitizeBoundedText(it, MAX_LOCATION_CHARS) }
            ?.takeIf { it.isNotEmpty() }
        val toDate = obj["toDate"].asIsoLocalDateOrNull()?.toString()
        val toStartTime = obj["toStartTime"].asNormalizedTimeOrNull()
        val toEndTime = obj["toEndTime"].asNormalizedTimeOrNull()
        val newTitle = obj["newTitle"].asTrimmedStringOrNull()
            ?.let { sanitizeBoundedText(it, MAX_TITLE_CHARS) }
            ?.takeIf { it.isNotEmpty() }

        val location = obj["location"].asTrimmedStringOrNull()?.let(::normalizeDashes)?.takeIf {
            it != "不变" && it != "原地点"
        }?.let { sanitizeBoundedText(it, MAX_LOCATION_CHARS) }?.takeIf { it.isNotEmpty() }
        val teacher = obj["teacher"].asTrimmedStringOrNull()
            ?.let { sanitizeBoundedText(it, MAX_TEACHER_CHARS) }
            ?.takeIf { it.isNotEmpty() }
        val reason = obj["reason"].asTrimmedStringOrNull()
            ?.let { sanitizeBoundedText(it, MAX_REASON_CHARS) }
            ?.takeIf { it.isNotEmpty() }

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
