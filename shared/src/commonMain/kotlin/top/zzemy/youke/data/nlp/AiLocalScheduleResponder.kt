package top.zzemy.youke.data.nlp

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.NjuptTimeSlots

/**
 * 确定性本地查询类型（仅限只读课表/冲突查询）。
 */
enum class LocalScheduleQueryType {
    TODAY_SCHEDULE,
    TODAY_CONFLICT,
    TOMORROW_SCHEDULE,
    TOMORROW_CONFLICT
}

/**
 * 单日课表/日程上下文快照，用于本地确定性查询与冲突检测。
 */
data class DayScheduleContext(
    val date: LocalDate,
    val week: Int?,
    val courses: List<CourseWithWeeks>,
    val events: List<ScheduleEvent>,
    val timeSlots: List<TimeSlot>,
    val hasCourseTable: Boolean,
    val isHoliday: Boolean,
    val semesterStartDate: LocalDate?
)

/**
 * 参与时间冲突计算的时间区间条目。
 */
data class TimedScheduleItem(
    val id: String,
    val displayName: String,
    val timeLabel: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val isPointTime: Boolean = false
)

/**
 * 两条存在真实时间重叠的安排。
 */
data class ScheduleConflict(
    val first: TimedScheduleItem,
    val second: TimedScheduleItem,
    val overlapStartMinutes: Int,
    val overlapEndMinutes: Int
)

/**
 * 本地确定性课表与时间冲突问答器。
 *
 * 对“今天有什么课”“今天有几节课”“今天有没有冲突”“明天有什么课/有没有冲突”等
 * 明确只读查询直接基于本地课程与事件数据计算回答，不经过模型猜测，也不拦截修改/动作请求。
 */
object AiLocalScheduleResponder {

    private const val MAX_QUERY_LENGTH = 40

    private val ACTION_OR_EDIT_KEYWORDS = listOf(
        "调课", "调整", "调到", "改到", "移到", "移至", "停课", "取消",
        "删除", "删掉", "加课", "添加", "新增", "记一下", "帮我加", "帮我改",
        "帮我删", "改教室", "换教室", "改时间", "补一节", "通知", "解析",
        "修改", "去掉", "把"
    )

    private val NON_FAST_PATH_KEYWORDS = listOf(
        "空教室", "自习室", "自习教室", "借用教室", "哪里有空", "哪个教室",
        "考试安排", "有什么考试", "有哪些考试", "近期考试", "下周考试", "考什么",
        "昨天", "前天", "后天", "大后天", "本周", "这周", "下周", "上周",
        "周一", "周二", "周三", "周四", "周五", "周六", "周日", "星期", "礼拜"
    )

    private val LEADING_POLITE_PREFIX_REGEX = Regex(
        """^(?:请问|帮我看一下|帮我看下|帮我查一下|帮我查下|查看一下|查一下|查下|看一下|看下|告诉我|看看)+"""
    )
    private val TRAILING_PUNCTUATION_REGEX = Regex("""[？?!！。.~～，,、\s]+$""")
    private val TRAILING_MODAL_REGEX = Regex("""[呀啊呢啦嘛]+$""")

    private val TODAY_CONFLICT_PATTERNS = listOf(
        Regex("""^(?:今天|今日)?(?:的)?(?:课程|课表|日程|安排)?(?:时间)?(?:有没有|是否有|有)(?:时间|课程|日程)?冲突吗?$"""),
        Regex("""^(?:今天|今日)?(?:哪里?|哪儿)(?:有)?(?:时间|课程|日程)?冲突$"""),
        Regex("""^(?:今天|今日)(?:的)?(?:时间|课程|课表|日程)冲突吗?$"""),
        Regex("""^(?:时间)?冲突吗?$""")
    )

    private val TOMORROW_CONFLICT_PATTERNS = listOf(
        Regex("""^(?:明天|明日)(?:的)?(?:课程|课表|日程|安排)?(?:时间)?(?:有没有|是否有|有)(?:时间|课程|日程)?冲突吗?$"""),
        Regex("""^(?:明天|明日)(?:哪里?|哪儿)(?:有)?(?:时间|课程|日程)?冲突$"""),
        Regex("""^(?:明天|明日)(?:的)?(?:时间|课程|课表|日程)冲突吗?$""")
    )

    private val TODAY_SCHEDULE_PATTERNS = listOf(
        Regex("""^(?:今天|今日)(?:都)?有什么(?:课|课程|安排|日程)$"""),
        Regex("""^(?:今天|今日)(?:都)?有啥(?:课|课程|安排|日程)$"""),
        Regex("""^(?:今天|今日)上什么课$"""),
        Regex("""^(?:今天|今日)的?(?:课|课程|课表|安排|日程)$"""),
        Regex("""^(?:今天|今日)(?:一共|总共|共有)?有?(?:几|多少)节?课$"""),
        Regex("""^(?:今天|今日)(?:有课|上课)吗$""")
    )

    private val TOMORROW_SCHEDULE_PATTERNS = listOf(
        Regex("""^(?:明天|明日)(?:都)?有什么(?:课|课程|安排|日程)$"""),
        Regex("""^(?:明天|明日)(?:都)?有啥(?:课|课程|安排|日程)$"""),
        Regex("""^(?:明天|明日)上什么课$"""),
        Regex("""^(?:明天|明日)的?(?:课|课程|课表|安排|日程)$"""),
        Regex("""^(?:明天|明日)(?:一共|总共|共有)?有?(?:几|多少)节?课$"""),
        Regex("""^(?:明天|明日)(?:有课|上课)吗$""")
    )

    /**
     * 识别输入是否属于明确的可本地直答查询；若包含动作请求或不确定句式则返回 `null`。
     */
    fun classifyQuery(input: String): LocalScheduleQueryType? {
        val raw = input.trim()
        if (raw.isEmpty() || raw.length > MAX_QUERY_LENGTH || raw.contains('\n')) {
            return null
        }
        if (ACTION_OR_EDIT_KEYWORDS.any { raw.contains(it) }) {
            return null
        }
        if (NON_FAST_PATH_KEYWORDS.any { raw.contains(it) }) {
            return null
        }

        val normalized = normalizeQueryText(raw)
        if (normalized.isEmpty()) return null

        if (TOMORROW_CONFLICT_PATTERNS.any { it.matches(normalized) }) {
            return LocalScheduleQueryType.TOMORROW_CONFLICT
        }
        if (TODAY_CONFLICT_PATTERNS.any { it.matches(normalized) }) {
            return LocalScheduleQueryType.TODAY_CONFLICT
        }
        if (TOMORROW_SCHEDULE_PATTERNS.any { it.matches(normalized) }) {
            return LocalScheduleQueryType.TOMORROW_SCHEDULE
        }
        if (TODAY_SCHEDULE_PATTERNS.any { it.matches(normalized) }) {
            return LocalScheduleQueryType.TODAY_SCHEDULE
        }
        return null
    }

    /**
     * 若 [input] 匹配本地只读查询，返回简洁完整的中文回答；否则返回 `null`。
     */
    fun tryAnswer(
        input: String,
        todayContext: DayScheduleContext,
        tomorrowContext: DayScheduleContext? = null
    ): String? {
        return when (classifyQuery(input)) {
            LocalScheduleQueryType.TODAY_SCHEDULE ->
                formatDayScheduleReply(dayLabel = "今天", ctx = todayContext)
            LocalScheduleQueryType.TODAY_CONFLICT ->
                formatDayConflictReply(dayLabel = "今天", ctx = todayContext)
            LocalScheduleQueryType.TOMORROW_SCHEDULE ->
                tomorrowContext?.let { formatDayScheduleReply(dayLabel = "明天", ctx = it) }
            LocalScheduleQueryType.TOMORROW_CONFLICT ->
                tomorrowContext?.let { formatDayConflictReply(dayLabel = "明天", ctx = it) }
            null -> null
        }
    }

    /**
     * 生成“今天/明天有什么课 / 安排”完整文本回复（无 Markdown 表格、无多余 JSON）。
     */
    fun formatDayScheduleReply(
        dayLabel: String,
        ctx: DayScheduleContext
    ): String {
        val weekdayCn = weekdayNameCn(ctx.date.dayOfWeek)
        val uniqueCourses = ctx.courses.distinctBy { it.course.id }
        val dedupEvents = deduplicateEvents(uniqueCourses, ctx.events, ctx.timeSlots)
        val makeupEvents = dedupEvents.filter { it.type.equals(SmartScheduleParser.TYPE_MAKEUP, ignoreCase = true) }
        val examEvents = dedupEvents.filter { it.type.equals(SmartScheduleParser.TYPE_EXAM, ignoreCase = true) }
        val dailyEvents = dedupEvents.filter {
            !it.type.equals(SmartScheduleParser.TYPE_MAKEUP, ignoreCase = true) &&
                !it.type.equals(SmartScheduleParser.TYPE_EXAM, ignoreCase = true)
        }

        val totalClasses = uniqueCourses.size + makeupEvents.size
        val makeupCount = makeupEvents.size
        val conflicts = detectConflicts(uniqueCourses, dedupEvents, ctx.timeSlots)

        val classLines = buildSortedClassLines(uniqueCourses, makeupEvents, ctx.timeSlots)

        return buildString {
            val statusHeader = when {
                !ctx.hasCourseTable ->
                    "${dayLabel}（${ctx.date} $weekdayCn）尚未配置课表，无法查询常规课程。"
                ctx.isHoliday ->
                    "${dayLabel}（${ctx.date} $weekdayCn）为假期，常规课程停上。"
                ctx.semesterStartDate == null || ctx.week == null ->
                    "${dayLabel}（${ctx.date} $weekdayCn）未设置开学日期或不在当前教学周内，暂无法确定常规课程。"
                else -> null
            }

            if (statusHeader != null) {
                append(statusHeader)
                if (makeupCount > 0) {
                    append("\n$dayLabel 共有 $makeupCount 节补课：")
                }
            } else {
                val weekPart = ctx.week?.let { "，第${it}周" }.orEmpty()
                when {
                    totalClasses == 0 ->
                        append("${dayLabel}（${ctx.date} $weekdayCn$weekPart）没有课程安排。")
                    makeupCount > 0 ->
                        append("${dayLabel}（${ctx.date} $weekdayCn$weekPart）共 $totalClasses 节课（含 $makeupCount 节补课）：")
                    else ->
                        append("${dayLabel}（${ctx.date} $weekdayCn$weekPart）共 $totalClasses 节课：")
                }
            }

            if (classLines.isNotEmpty()) {
                appendLine()
                classLines.forEachIndexed { index, line ->
                    append("${index + 1}. $line")
                    if (index < classLines.lastIndex) appendLine()
                }
            }

            if (examEvents.isNotEmpty()) {
                appendLine()
                appendLine()
                appendLine("考试安排（${examEvents.size} 项）：")
                val sortedExams = sortEventsChronologically(examEvents)
                sortedExams.forEachIndexed { index, event ->
                    append("- ${formatEventSummaryLine(event, ctx.timeSlots, prefix = "[考试]")}")
                    if (index < sortedExams.lastIndex) appendLine()
                }
            }

            if (dailyEvents.isNotEmpty()) {
                appendLine()
                appendLine()
                appendLine("日程提醒（${dailyEvents.size} 项）：")
                val sortedDaily = sortEventsChronologically(dailyEvents)
                sortedDaily.forEachIndexed { index, event ->
                    append("- ${formatEventSummaryLine(event, ctx.timeSlots, prefix = "[日程]")}")
                    if (index < sortedDaily.lastIndex) appendLine()
                }
            }

            if (conflicts.isNotEmpty()) {
                appendLine()
                appendLine()
                append(formatConflictWarningBlock(conflicts))
            } else if (totalClasses > 0 || examEvents.isNotEmpty() || dailyEvents.any { !it.isCompleted && !it.startTime.isNullOrBlank() }) {
                appendLine()
                appendLine()
                append("经核对，${dayLabel}各项安排时间无冲突。")
            }
        }.trim()
    }

    /**
     * 生成“今天/明天有没有时间冲突”完整文本回复。
     */
    fun formatDayConflictReply(
        dayLabel: String,
        ctx: DayScheduleContext
    ): String {
        val weekdayCn = weekdayNameCn(ctx.date.dayOfWeek)
        val uniqueCourses = ctx.courses.distinctBy { it.course.id }
        val dedupEvents = deduplicateEvents(uniqueCourses, ctx.events, ctx.timeSlots)
        val conflicts = detectConflicts(uniqueCourses, dedupEvents, ctx.timeSlots)

        val overviewLines = buildOverviewLines(uniqueCourses, dedupEvents, ctx.timeSlots)

        return buildString {
            if (!ctx.hasCourseTable && dedupEvents.isEmpty()) {
                append("${dayLabel}（${ctx.date} $weekdayCn）尚未配置课表，暂无可检测的课程或日程。")
                return@buildString
            }

            if (conflicts.isEmpty()) {
                val scopeNote = when {
                    !ctx.hasCourseTable -> "（仅核对已有日程/补课/考试，尚未配置常规课表）"
                    ctx.isHoliday -> "（${dayLabel}为假期，仅核对日程/补课/考试）"
                    ctx.semesterStartDate == null || ctx.week == null -> "（未确定教学周，仅核对日程/补课/考试）"
                    else -> ""
                }
                append("${dayLabel}（${ctx.date} $weekdayCn）没有时间冲突$scopeNote。")
            } else {
                append("${dayLabel}（${ctx.date} $weekdayCn）共发现 ${conflicts.size} 处时间冲突：\n")
                conflicts.forEachIndexed { idx, conflict ->
                    val overlapStr = "${formatMinutes(conflict.overlapStartMinutes)}-${formatMinutes(conflict.overlapEndMinutes)}"
                    append(
                        "${idx + 1}. 「${conflict.first.displayName}」（${conflict.first.timeLabel}）" +
                            "与「${conflict.second.displayName}」（${conflict.second.timeLabel}）重叠（$overlapStr）"
                    )
                    if (idx < conflicts.lastIndex) appendLine()
                }
            }

            if (overviewLines.isNotEmpty()) {
                appendLine()
                appendLine()
                appendLine("${dayLabel}安排概览：")
                overviewLines.forEachIndexed { idx, line ->
                    append("- $line")
                    if (idx < overviewLines.lastIndex) appendLine()
                }
            } else {
                append("\n\n${dayLabel}暂无课程或日程安排。")
            }
        }.trim()
    }

    /**
     * 当模型连续复读时，用本地数据为多轮追问（如“常规课今天没有 py 吧”）生成确定性澄清回答。
     */
    fun buildAntiRepeatLocalFallback(
        userMessage: String,
        todayContext: DayScheduleContext
    ): String {
        val uniqueCourses = todayContext.courses.distinctBy { it.course.id }
        val dedupEvents = deduplicateEvents(uniqueCourses, todayContext.events, todayContext.timeSlots)
        val makeupEvents = dedupEvents.filter { it.type.equals(SmartScheduleParser.TYPE_MAKEUP, ignoreCase = true) }
        val lowerMsg = userMessage.lowercase()

        val mentionsPython = lowerMsg.contains("python") || Regex("""\bpy\b""").containsMatchIn(lowerMsg)
        if (mentionsPython) {
            val regularMatches = uniqueCourses.filter {
                val lowerName = it.course.name.lowercase()
                lowerName.contains("python") || lowerName.contains("py")
            }
            val makeupMatches = makeupEvents.filter {
                val lowerTitle = it.title.lowercase()
                lowerTitle.contains("python") || lowerTitle.contains("py")
            }
            val regularSummary = if (regularMatches.isEmpty()) {
                "今天常规课表里没有 Python 相关课程"
            } else {
                "今天常规课表里有：${regularMatches.joinToString("、") { it.course.name }}"
            }
            val makeupSummary = if (makeupMatches.isNotEmpty()) {
                "；另有一条补课事件：${makeupMatches.joinToString("、") { formatEventSummaryLine(it, todayContext.timeSlots, prefix = "[补课]") }}"
            } else {
                ""
            }
            val allRegularList = if (uniqueCourses.isNotEmpty()) {
                "\n今天常规课共 ${uniqueCourses.size} 节：${uniqueCourses.joinToString("、") { it.course.name }}。"
            } else {
                ""
            }
            return "$regularSummary$makeupSummary。$allRegularList".trim()
        }

        val mentionsRegular = userMessage.contains("常规课") || userMessage.contains("正常课")
        if (mentionsRegular) {
            return if (!todayContext.hasCourseTable || todayContext.isHoliday || todayContext.week == null) {
                formatDayScheduleReply("今天", todayContext)
            } else if (uniqueCourses.isEmpty()) {
                if (makeupEvents.isEmpty()) {
                    "今天常规课表没有课，也没有补课安排。"
                } else {
                    "今天常规课表没有课程；仅有 ${makeupEvents.size} 节补课：${makeupEvents.joinToString("、") { formatEventSummaryLine(it, todayContext.timeSlots, prefix = "[补课]") }}。"
                }
            } else {
                val regularList = buildSortedClassLines(uniqueCourses, emptyList(), todayContext.timeSlots)
                buildString {
                    append("今天常规课共 ${uniqueCourses.size} 节：")
                    regularList.forEachIndexed { idx, line ->
                        append("\n${idx + 1}. $line")
                    }
                    if (makeupEvents.isNotEmpty()) {
                        append("\n另外有 ${makeupEvents.size} 节补课：")
                        makeupEvents.forEach { ev ->
                            append("\n- ${formatEventSummaryLine(ev, todayContext.timeSlots, prefix = "[补课]")}")
                        }
                    }
                }
            }
        }

        return tryAnswer(userMessage, todayContext)
            ?: "模型连续返回了重复内容，已切换为本地说明：未能直接生成针对「$userMessage」的新回复。如需核对今日课表或时间冲突，可直接发送“今天有什么课”或“今天有没有冲突”。"
    }

    /**
     * 计算当天的真实时间重叠列表。
     *
     * - 常规课程使用课表有效节次时间或自定义起止时间；
     * - 事件使用 `startTime`/`endTime` 实际区间；仅有 `startTime` 的未完成点事件按 `[t, t+1)` 分钟处理；
     * - 全天事件（无 `startTime`）与已完成事件（`isCompleted == true`）不参与冲突判定；
     * - 相同事件/课程先去重，确保同一对仅报告一次，且边界相接（如 `09:35` 与 `09:50`，或 `10:00` 结束与 `10:00` 开始）不判为冲突。
     */
    fun detectConflicts(
        courses: List<CourseWithWeeks>,
        events: List<ScheduleEvent>,
        timeSlots: List<TimeSlot> = emptyList()
    ): List<ScheduleConflict> {
        val uniqueCourses = courses.distinctBy { it.course.id }
        val dedupEvents = deduplicateEvents(uniqueCourses, events, timeSlots)
        val slotMap = timeSlots.associateBy { it.number }

        val items = mutableListOf<TimedScheduleItem>()

        uniqueCourses.forEach { item ->
            val resolved = resolveCourseTimeRange(item, slotMap) ?: return@forEach
            val sectionPart = if (!item.course.isCustomTime && item.course.startSection != null && item.course.endSection != null) {
                val sec = if (item.course.startSection == item.course.endSection) {
                    "第${item.course.startSection}节"
                } else {
                    "第${item.course.startSection}-${item.course.endSection}节"
                }
                "$sec ${resolved.first}-${resolved.second}"
            } else {
                "${resolved.first}-${resolved.second}"
            }
            items += TimedScheduleItem(
                id = "course:${item.course.id}",
                displayName = item.course.name.trim(),
                timeLabel = sectionPart,
                startMinutes = resolved.third.first,
                endMinutes = resolved.third.second
            )
        }

        dedupEvents.forEach { event ->
            if (event.isCompleted) return@forEach
            val startRaw = event.startTime?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            val startMin = parseMinutes(startRaw) ?: return@forEach
            val endRaw = event.endTime?.trim()?.takeIf { it.isNotEmpty() }
            val endMinParsed = parseMinutes(endRaw)
            val isPointTime = endMinParsed == null || endMinParsed <= startMin
            val effectiveEndMin = if (!isPointTime) endMinParsed!! else (startMin + 1).coerceAtMost(24 * 60)

            val prefix = eventTypeTag(event.type)
            val timeLabel = if (!isPointTime && endRaw != null) {
                val sectionHint = resolveSectionHint(startRaw, endRaw, timeSlots)
                if (sectionHint != null) "$sectionHint $startRaw-$endRaw" else "$startRaw-$endRaw"
            } else {
                startRaw
            }
            items += TimedScheduleItem(
                id = "event:${event.id}",
                displayName = "$prefix ${event.title.trim()}",
                timeLabel = timeLabel,
                startMinutes = startMin,
                endMinutes = effectiveEndMin,
                isPointTime = isPointTime
            )
        }

        val sorted = items.sortedWith(compareBy({ it.startMinutes }, { it.endMinutes }, { it.displayName }))
        val conflicts = mutableListOf<ScheduleConflict>()
        for (i in sorted.indices) {
            val a = sorted[i]
            for (j in (i + 1) until sorted.size) {
                val b = sorted[j]
                if (b.startMinutes >= a.endMinutes) break
                val overlapStart = maxOf(a.startMinutes, b.startMinutes)
                val overlapEnd = minOf(a.endMinutes, b.endMinutes)
                if (overlapStart < overlapEnd) {
                    conflicts += ScheduleConflict(
                        first = a,
                        second = b,
                        overlapStartMinutes = overlapStart,
                        overlapEndMinutes = overlapEnd
                    )
                }
            }
        }
        return conflicts
    }

    internal fun deduplicateEvents(
        courses: List<CourseWithWeeks>,
        events: List<ScheduleEvent>,
        timeSlots: List<TimeSlot>
    ): List<ScheduleEvent> {
        if (events.isEmpty()) return emptyList()
        val uniqueById = events.distinctBy { it.id }
        return AiSchedulePromptBuilder.deduplicateTodayEvents(
            todayCourses = courses,
            todayEvents = uniqueById,
            timeSlots = timeSlots
        )
    }

    private fun buildSortedClassLines(
        courses: List<CourseWithWeeks>,
        makeupEvents: List<ScheduleEvent>,
        timeSlots: List<TimeSlot>
    ): List<String> {
        val slotMap = timeSlots.associateBy { it.number }
        data class Entry(
            val startMin: Int,
            val endMin: Int,
            val sortName: String,
            val text: String
        )

        val entries = mutableListOf<Entry>()

        courses.forEach { item ->
            val course = item.course
            val resolved = resolveCourseTimeRange(item, slotMap)
            val startMin = resolved?.third?.first ?: Int.MAX_VALUE
            val endMin = resolved?.third?.second ?: Int.MAX_VALUE

            val sectionText = if (!course.isCustomTime && course.startSection != null && course.endSection != null) {
                if (course.startSection == course.endSection) {
                    "第${course.startSection}节"
                } else {
                    "第${course.startSection}-${course.endSection}节"
                }
            } else {
                "自定义时段"
            }
            val clockText = if (resolved != null) " ${resolved.first}-${resolved.second}" else ""
            val metaParts = buildList<String> {
                course.position.trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                course.teacher.trim().takeIf { it.isNotEmpty() }?.let { add(it) }
            }
            val metaSuffix = if (metaParts.isNotEmpty()) " · ${metaParts.joinToString(" · ")}" else ""
            entries += Entry(
                startMin = startMin,
                endMin = endMin,
                sortName = course.name,
                text = "${course.name}（$sectionText$clockText）$metaSuffix"
            )
        }

        makeupEvents.forEach { event ->
            val startMin = parseMinutes(event.startTime) ?: Int.MAX_VALUE
            val endMin = parseMinutes(event.endTime) ?: startMin
            entries += Entry(
                startMin = startMin,
                endMin = endMin,
                sortName = event.title,
                text = formatEventSummaryLine(event, timeSlots, prefix = "[补课]")
            )
        }

        return entries
            .sortedWith(compareBy({ it.startMin }, { it.endMin }, { it.sortName }))
            .map { it.text }
    }

    private fun buildOverviewLines(
        courses: List<CourseWithWeeks>,
        dedupEvents: List<ScheduleEvent>,
        timeSlots: List<TimeSlot>
    ): List<String> {
        val slotMap = timeSlots.associateBy { it.number }
        data class Entry(val startMin: Int, val endMin: Int, val name: String, val line: String)
        val entries = mutableListOf<Entry>()

        courses.forEach { item ->
            val resolved = resolveCourseTimeRange(item, slotMap)
            val startMin = resolved?.third?.first ?: Int.MAX_VALUE
            val endMin = resolved?.third?.second ?: Int.MAX_VALUE
            val sectionText = if (!item.course.isCustomTime && item.course.startSection != null && item.course.endSection != null) {
                "第${item.course.startSection}-${item.course.endSection}节"
            } else {
                ""
            }
            val timePart = buildString {
                if (resolved != null) append("${resolved.first}-${resolved.second}")
                if (sectionText.isNotEmpty()) {
                    if (isNotEmpty()) append("（$sectionText）") else append(sectionText)
                }
            }.ifEmpty { "时间待定" }
            val loc = item.course.position.trim().takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
            entries += Entry(startMin, endMin, item.course.name, "$timePart ${item.course.name}$loc")
        }

        dedupEvents.forEach { event ->
            val startMin = parseMinutes(event.startTime) ?: Int.MAX_VALUE
            val endMin = parseMinutes(event.endTime) ?: startMin
            val tag = eventTypeTag(event.type)
            val timePart = when {
                !event.startTime.isNullOrBlank() && !event.endTime.isNullOrBlank() -> {
                    val sec = resolveSectionHint(event.startTime, event.endTime, timeSlots)
                    if (sec != null) "${event.startTime}-${event.endTime}（$sec）" else "${event.startTime}-${event.endTime}"
                }
                !event.startTime.isNullOrBlank() -> event.startTime
                else -> "全天"
            }
            val flags = buildList<String> {
                if (event.isCompleted) add("已完成，不计入冲突")
                else if (event.startTime.isNullOrBlank()) add("全天，不计入冲突")
            }
            val flagSuffix = if (flags.isNotEmpty()) "（${flags.joinToString("，")}）" else ""
            val loc = event.location?.trim()?.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
            entries += Entry(startMin, endMin, event.title, "$timePart $tag ${event.title}$loc$flagSuffix")
        }

        return entries
            .sortedWith(compareBy({ it.startMin }, { it.endMin }, { it.name }))
            .map { it.line }
    }

    private fun formatEventSummaryLine(
        event: ScheduleEvent,
        timeSlots: List<TimeSlot>,
        prefix: String
    ): String {
        val timeText = when {
            !event.startTime.isNullOrBlank() && !event.endTime.isNullOrBlank() -> {
                val sectionHint = resolveSectionHint(event.startTime, event.endTime, timeSlots)
                if (sectionHint != null) {
                    "$sectionHint ${event.startTime}-${event.endTime}"
                } else {
                    "${event.startTime}-${event.endTime}"
                }
            }
            !event.startTime.isNullOrBlank() -> event.startTime
            else -> "全天"
        }
        val statusParts = buildList<String> {
            add(timeText)
            if (event.isCompleted) add("已完成")
        }
        val metaParts = buildList<String> {
            event.location?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            event.teacher?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            event.detail?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        }
        val metaSuffix = if (metaParts.isNotEmpty()) " · ${metaParts.joinToString(" · ")}" else ""
        return "$prefix ${event.title}（${statusParts.joinToString(" · ")}）$metaSuffix"
    }

    private fun formatConflictWarningBlock(conflicts: List<ScheduleConflict>): String {
        return buildString {
            appendLine("时间冲突提醒（共 ${conflicts.size} 处）：")
            conflicts.forEachIndexed { idx, conflict ->
                val overlap = "${formatMinutes(conflict.overlapStartMinutes)}-${formatMinutes(conflict.overlapEndMinutes)}"
                append(
                    "- 「${conflict.first.displayName}」（${conflict.first.timeLabel}）" +
                        "与「${conflict.second.displayName}」（${conflict.second.timeLabel}）重叠（$overlap）"
                )
                if (idx < conflicts.lastIndex) appendLine()
            }
        }
    }

    private fun sortEventsChronologically(events: List<ScheduleEvent>): List<ScheduleEvent> {
        return events.sortedWith(
            compareBy<ScheduleEvent> { parseMinutes(it.startTime) ?: Int.MAX_VALUE }
                .thenBy { parseMinutes(it.endTime) ?: Int.MAX_VALUE }
                .thenBy { it.title }
        )
    }

    private fun resolveCourseTimeRange(
        item: CourseWithWeeks,
        slotMap: Map<Int, TimeSlot>
    ): Triple<String, String, Pair<Int, Int>>? {
        val course = item.course
        val startStr = if (course.isCustomTime) {
            course.customStartTime?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            course.customStartTime?.trim()?.takeIf { it.isNotEmpty() }
                ?: course.startSection?.let { sec ->
                    slotMap[sec]?.startTime ?: NjuptTimeSlots.sectionMinuteRange(sec)?.first?.let(::formatMinutes)
                }
        }
        val endStr = if (course.isCustomTime) {
            course.customEndTime?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            course.customEndTime?.trim()?.takeIf { it.isNotEmpty() }
                ?: course.endSection?.let { sec ->
                    slotMap[sec]?.endTime ?: NjuptTimeSlots.sectionMinuteRange(sec)?.second?.let(::formatMinutes)
                }
        }
        val startMin = parseMinutes(startStr) ?: return null
        val endMin = parseMinutes(endStr) ?: return null
        if (endMin <= startMin) return null
        return Triple(formatMinutes(startMin), formatMinutes(endMin), startMin to endMin)
    }

    private fun resolveSectionHint(
        startTime: String?,
        endTime: String?,
        timeSlots: List<TimeSlot>
    ): String? {
        if (startTime.isNullOrBlank() || endTime.isNullOrBlank()) return null
        val normStart = parseMinutes(startTime)?.let(::formatMinutes) ?: return null
        val normEnd = parseMinutes(endTime)?.let(::formatMinutes) ?: return null
        val matchedFromSlots = if (timeSlots.isNotEmpty()) {
            val startNum = timeSlots.firstOrNull { parseMinutes(it.startTime)?.let(::formatMinutes) == normStart }?.number
            val endNum = timeSlots.firstOrNull { parseMinutes(it.endTime)?.let(::formatMinutes) == normEnd }?.number
            if (startNum != null && endNum != null && startNum <= endNum) startNum to endNum else null
        } else {
            null
        }
        val matched = matchedFromSlots ?: run {
            val startIdx = SmartScheduleParser.SECTION_TIME_RANGES.indexOfFirst { (s, _) ->
                formatMinutes(s) == normStart
            }
            val endIdx = SmartScheduleParser.SECTION_TIME_RANGES.indexOfFirst { (_, e) ->
                formatMinutes(e) == normEnd
            }
            if (startIdx >= 0 && endIdx >= startIdx) (startIdx + 1) to (endIdx + 1) else null
        }
        return matched?.let { (start, end) ->
            if (start == end) "第${start}节" else "第${start}-${end}节"
        }
    }

    private fun normalizeQueryText(raw: String): String {
        var s = raw.trim().lowercase().replace(Regex("""\s+"""), "")
        s = TRAILING_PUNCTUATION_REGEX.replace(s, "")
        s = LEADING_POLITE_PREFIX_REGEX.replace(s, "")
        s = TRAILING_MODAL_REGEX.replace(s, "")
        s = TRAILING_PUNCTUATION_REGEX.replace(s, "")
        return s
    }

    private fun eventTypeTag(type: String): String = when (type.uppercase()) {
        SmartScheduleParser.TYPE_MAKEUP -> "[补课]"
        SmartScheduleParser.TYPE_EXAM -> "[考试]"
        SmartScheduleParser.TYPE_DAILY -> "[日程]"
        else -> "[$type]"
    }

    internal fun parseMinutes(hhmm: String?): Int? {
        val raw = hhmm?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parts = raw.split(':', '：')
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    private fun formatMinutes(totalMinutes: Int): String {
        val h = (totalMinutes / 60).toString().padStart(2, '0')
        val m = (totalMinutes % 60).toString().padStart(2, '0')
        return "$h:$m"
    }

    private fun weekdayNameCn(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "星期一"
        DayOfWeek.TUESDAY -> "星期二"
        DayOfWeek.WEDNESDAY -> "星期三"
        DayOfWeek.THURSDAY -> "星期四"
        DayOfWeek.FRIDAY -> "星期五"
        DayOfWeek.SATURDAY -> "星期六"
        DayOfWeek.SUNDAY -> "星期日"
    }
}
