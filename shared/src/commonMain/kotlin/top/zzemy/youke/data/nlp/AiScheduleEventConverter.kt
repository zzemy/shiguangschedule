package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.ScheduleEvent
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlin.uuid.Uuid

/**
 * 供界面预览、勾选及微调的 AI 日程候选项。
 */
data class AiScheduleCandidate(
    val id: String,
    val title: String,
    val type: String,
    val date: LocalDate,
    val startTime: String?,
    val endTime: String?,
    val isAllDay: Boolean,
    val location: String?,
    val teacher: String?,
    val detail: String?,
    val weekLabel: String? = null,
    val canApply: Boolean = true,
    val invalidReason: String? = null
) {
    fun toScheduleEvent(
        courseTableId: String = "",
        eventId: String = Uuid.random().toString()
    ): ScheduleEvent = ScheduleEvent(
        id = eventId,
        courseTableId = courseTableId,
        title = title.trim(),
        type = type,
        date = date.toString(),
        startTime = if (isAllDay) null else startTime?.trim()?.takeIf { it.isNotBlank() },
        endTime = if (isAllDay) null else endTime?.trim()?.takeIf { it.isNotBlank() },
        location = location?.trim()?.takeIf { it.isNotBlank() },
        detail = detail?.trim()?.takeIf { it.isNotBlank() },
        teacher = teacher?.trim()?.takeIf { it.isNotBlank() },
        isCompleted = false
    )
}

/**
 * 将 AI 解析出的 [AiParsedEvent] 展开为具体日期候选项并转换为 [ScheduleEvent]。
 */
object AiScheduleEventConverter {

    /**
     * 展开解析结果列表；包含 `weeks` 的事件会结合 [semesterStartDate] 或 [currentWeek]
     * 按原事件的星期几换算每周具体日期并在 `detail` 中附注 `第W周`。
     * 当缺少周次换算基准时保留原 `date` 一条并在 `detail` 附注原周次提示。
     */
    fun expandEvents(
        parsedEvents: List<AiParsedEvent>,
        semesterStartDate: LocalDate?,
        currentWeek: Int?,
        today: LocalDate,
        idGenerator: () -> String = { Uuid.random().toString() }
    ): List<AiScheduleCandidate> {
        return parsedEvents.flatMap { parsed ->
            expandSingleEvent(
                parsed = parsed,
                semesterStartDate = semesterStartDate,
                currentWeek = currentWeek,
                today = today,
                idGenerator = idGenerator
            )
        }
    }

    /**
     * 将候选项列表直接转换为 [ScheduleEvent] 列表。
     */
    fun toScheduleEvents(
        candidates: List<AiScheduleCandidate>,
        courseTableId: String = "",
        idGenerator: () -> String = { Uuid.random().toString() }
    ): List<ScheduleEvent> {
        return candidates.map { candidate ->
            candidate.toScheduleEvent(
                courseTableId = courseTableId,
                eventId = idGenerator()
            )
        }
    }

    /**
     * 将解析结果展开并直接转换为 [ScheduleEvent] 列表。
     */
    fun expandToScheduleEvents(
        parsedEvents: List<AiParsedEvent>,
        courseTableId: String = "",
        semesterStartDate: LocalDate?,
        currentWeek: Int?,
        today: LocalDate,
        idGenerator: () -> String = { Uuid.random().toString() }
    ): List<ScheduleEvent> {
        val candidates = expandEvents(
            parsedEvents = parsedEvents,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek,
            today = today,
            idGenerator = idGenerator
        )
        return toScheduleEvents(
            candidates = candidates,
            courseTableId = courseTableId,
            idGenerator = idGenerator
        )
    }

    /**
     * 按开学第一周周一（优先）或当前教学周推算指定周次与星期几对应的公历日期。
     */
    fun resolveWeekDate(
        targetWeek: Int,
        targetWeekday: Int,
        today: LocalDate,
        semesterStartDate: LocalDate?,
        currentWeek: Int?
    ): LocalDate? {
        if (targetWeek < 1 || targetWeekday !in 1..7) return null

        if (semesterStartDate != null) {
            val firstWeekMonday = semesterStartDate.plusDays(
                1 - semesterStartDate.dayOfWeek.isoDayNumber
            )
            return firstWeekMonday.plusDays((targetWeek - 1) * 7 + (targetWeekday - 1))
        }

        if (currentWeek != null && currentWeek > 0) {
            val currentWeekMonday = today.plusDays(1 - today.dayOfWeek.isoDayNumber)
            return currentWeekMonday.plusDays((targetWeek - currentWeek) * 7 + (targetWeekday - 1))
        }

        return null
    }

    private fun expandSingleEvent(
        parsed: AiParsedEvent,
        semesterStartDate: LocalDate?,
        currentWeek: Int?,
        today: LocalDate,
        idGenerator: () -> String
    ): List<AiScheduleCandidate> {
        val cleanStartTime = if (parsed.isAllDay) null else parsed.startTime?.trim()?.takeIf { it.isNotBlank() }
        val cleanEndTime = if (parsed.isAllDay || cleanStartTime == null) {
            null
        } else {
            parsed.endTime?.trim()?.takeIf { it.isNotBlank() }
        }
        val effectiveAllDay = parsed.isAllDay || cleanStartTime == null

        val weeks = parsed.weeks?.distinct()?.sorted()?.takeIf { it.isNotEmpty() }
        if (weeks == null) {
            return listOf(
                AiScheduleCandidate(
                    id = idGenerator(),
                    title = parsed.title.trim(),
                    type = parsed.type,
                    date = parsed.date,
                    startTime = cleanStartTime,
                    endTime = cleanEndTime,
                    isAllDay = effectiveAllDay,
                    location = parsed.location?.trim()?.takeIf { it.isNotBlank() },
                    teacher = parsed.teacher?.trim()?.takeIf { it.isNotBlank() },
                    detail = parsed.detail?.trim()?.takeIf { it.isNotBlank() },
                    weekLabel = null
                )
            )
        }

        val targetWeekday = parsed.date.dayOfWeek.isoDayNumber
        val resolvedPairs = weeks.mapNotNull { week ->
            resolveWeekDate(
                targetWeek = week,
                targetWeekday = targetWeekday,
                today = today,
                semesterStartDate = semesterStartDate,
                currentWeek = currentWeek
            )?.let { date -> week to date }
        }

        if (resolvedPairs.isEmpty()) {
            val weeksSummary = formatWeeksSummary(weeks)
            val fallbackNote = "$weeksSummary（未配置周次基准，暂按原日期保留）"
            return listOf(
                AiScheduleCandidate(
                    id = idGenerator(),
                    title = parsed.title.trim(),
                    type = parsed.type,
                    date = parsed.date,
                    startTime = cleanStartTime,
                    endTime = cleanEndTime,
                    isAllDay = effectiveAllDay,
                    location = parsed.location?.trim()?.takeIf { it.isNotBlank() },
                    teacher = parsed.teacher?.trim()?.takeIf { it.isNotBlank() },
                    detail = appendDetailNote(parsed.detail, fallbackNote),
                    weekLabel = weeksSummary
                )
            )
        }

        return resolvedPairs.map { (week, date) ->
            val weekLabel = "第${week}周"
            AiScheduleCandidate(
                id = idGenerator(),
                title = parsed.title.trim(),
                type = parsed.type,
                date = date,
                startTime = cleanStartTime,
                endTime = cleanEndTime,
                isAllDay = effectiveAllDay,
                location = parsed.location?.trim()?.takeIf { it.isNotBlank() },
                teacher = parsed.teacher?.trim()?.takeIf { it.isNotBlank() },
                detail = appendDetailNote(parsed.detail, weekLabel),
                weekLabel = weekLabel
            )
        }
    }

    internal fun formatWeeksSummary(weeks: List<Int>): String {
        if (weeks.isEmpty()) return ""
        if (weeks.size == 1) return "第${weeks.first()}周"
        val isContiguous = weeks.zipWithNext().all { (a, b) -> b == a + 1 }
        return if (isContiguous) {
            "第${weeks.first()}-${weeks.last()}周"
        } else {
            "第${weeks.joinToString("、")}周"
        }
    }

    private fun appendDetailNote(existingDetail: String?, note: String): String {
        val trimmedExisting = existingDetail?.trim()?.takeIf { it.isNotBlank() }
        val trimmedNote = note.trim()
        if (trimmedExisting == null) return trimmedNote
        if (trimmedNote.isBlank()) return trimmedExisting
        if (trimmedExisting.contains(trimmedNote)) return trimmedExisting
        return "$trimmedExisting · $trimmedNote"
    }

    private fun LocalDate.plusDays(days: Int): LocalDate =
        LocalDate.fromEpochDays(toEpochDays() + days)
}
