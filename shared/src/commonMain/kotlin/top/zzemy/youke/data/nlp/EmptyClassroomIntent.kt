package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import top.zzemy.youke.data.api.exam.JwglxtClassroomQuery
import top.zzemy.youke.data.api.exam.JwglxtClient

/**
 * AI 助手对话意图类型。
 */
enum class AiAssistantIntent {
    GENERAL,
    CHAT,
    SCHEDULE_OR_CHANGE,
    EMPTY_CLASSROOM
}

/**
 * 空教室自然语言查询中的一天时段枚举，映射到南邮标准节次范围。
 */
enum class ClassroomDayPeriod(
    val label: String,
    val defaultStartSection: Int,
    val defaultEndSection: Int
) {
    MORNING("上午", 1, 5),
    NOON("中午", 5, 5),
    AFTERNOON("下午", 6, 9),
    EVENING("晚上", 10, 12);

    companion object {
        fun fromRaw(raw: String?): ClassroomDayPeriod? {
            val normalized = raw?.trim()?.uppercase() ?: return null
            return when (normalized) {
                "MORNING", "上午", "早上", "早八" -> MORNING
                "NOON", "中午" -> NOON
                "AFTERNOON", "下午" -> AFTERNOON
                "EVENING", "NIGHT", "晚上", "夜间", "晚自习" -> EVENING
                else -> null
            }
        }
    }
}

/**
 * AI 或确定性规则提取出的原始空教室查询参数（允许部分字段为空）。
 */
data class AiEmptyClassroomParams(
    val date: LocalDate? = null,
    val week: Int? = null,
    val weekday: Int? = null,
    val period: ClassroomDayPeriod? = null,
    val startSection: Int? = null,
    val endSection: Int? = null,
    val campus: String? = null,
    val building: String? = null,
    val minSeats: Int? = null,
    val onlyBorrowable: Boolean? = null,
    val keyword: String? = null
)

/**
 * 归一化并映射到 [JwglxtClassroomQuery] 及南邮作息上下文后的空教室查询条件。
 */
data class ResolvedEmptyClassroomQuery(
    val classroomQuery: JwglxtClassroomQuery,
    val onlyBorrowable: Boolean,
    val campusLabel: String,
    val date: LocalDate,
    val week: Int?,
    val weekday: Int,
    val startSection: Int,
    val endSection: Int,
    val timeRangeText: String?,
    val periodSummary: String,
    val assumptions: List<String> = emptyList()
)

/**
 * 空教室自然语言意图识别与参数转换器（纯 Kotlin，可单测）。
 */
object EmptyClassroomIntentParser {

    private val EMPTY_CLASSROOM_TRIGGER_REGEX = Regex(
        """(?:空[余闲]?(?:教室|场地|自习室)|可借用(?:教室|场地)|借(?:用)?教室|自习室|自习教室|找教室自习|去哪里?自习|哪[里儿]有.*自习|有空.*(?:教室|场地)|(?:教室|场地)空闲)"""
    )

    private val ISO_DATE_REGEX = Regex("""(?<!\d)(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})(?!\d)""")
    private val MONTH_DAY_REGEX = Regex("""(?<!\d)(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]?""")
    private val WEEK_NUM_REGEX = Regex("""第?\s*(\d{1,2}|[一二三四五六七八九十]{1,3})\s*周""")
    private val NEXT_WEEKDAY_REGEX = Regex("""下\s*(?:周|星期|礼拜)\s*([一二三四五六日天])""")
    private val THIS_WEEKDAY_REGEX = Regex("""(?:这|本)\s*(?:周|星期|礼拜)\s*([一二三四五六日天])""")
    private val BARE_WEEKDAY_REGEX = Regex("""(?:周|星期|礼拜)\s*([一二三四五六日天])""")
    private val RELATIVE_DAY_REGEX = Regex("""(大后天|大后晚|后天|后晚|明天|明日|明晚|明早|今天|今日|今晚|今早)""")

    private val SECTION_RANGE_REGEX = Regex(
        """(?:第\s*)?(\d{1,2}|[一二三四五六七八九十]{1,2})\s*(?:节|小节)?\s*[-－—–~～至到]\s*(?:第\s*)?(\d{1,2}|[一二三四五六七八九十]{1,2})\s*(?:节|小节)"""
    )
    private val SECTION_SINGLE_REGEX = Regex(
        """(?:第\s*)?(\d{1,2}|[一二三四五六七八九十]{1,2})\s*(?:节|小节)"""
    )

    private val BUILDING_NUMBERED_REGEX = Regex("""(?:教|教学楼)\s*([1-9一二三四五六七八九])(?![-－—–]\d)""")
    private val BUILDING_NAMED_REGEX = Regex("""(学科楼\s*[A-Za-z]?|文科楼|实验楼|圆楼|综合楼)""")
    private val ROOM_KEYWORD_REGEX = Regex("""((?:教|教学楼)\s*[1-9一二三四五六七八九]\s*[-－—–]\s*\d{2,4}|学科楼\s*[A-Za-z]?\s*[-－—–]\s*\d{2,4})""")
    private val MIN_SEATS_REGEX = Regex("""(?:(?:至少|不少于|大于|超过)\s*(\d{2,3})\s*(?:人|座|个座位)?|(\d{2,3})\s*(?:人|座|个座位)\s*(?:以上|起))""")
    private val BORROWABLE_REGEX = Regex("""(?:可借用|能借|借用|借教室)""")

    /**
     * 判断用户输入是否为查询空教室/自习教室意图（避免误触发调课、考试或普通课表提问）。
     */
    fun isEmptyClassroomQuery(inputText: String): Boolean {
        val trimmed = inputText.trim()
        if (trimmed.isEmpty()) return false
        return EMPTY_CLASSROOM_TRIGGER_REGEX.containsMatchIn(trimmed)
    }

    /**
     * 确定性解析常见空教室问句中的日期、周次、星期、时段、节次、校区、教学楼、座位数等参数。
     * 未命中空教室意图时返回 null。
     */
    fun parseDeterministic(
        inputText: String,
        today: LocalDate,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null
    ): AiEmptyClassroomParams? {
        if (!isEmptyClassroomQuery(inputText)) return null
        val normalized = normalizeDashes(inputText.trim())

        val campus = when {
            normalized.contains("仙林") -> "仙林"
            normalized.contains("本部") || normalized.contains("三牌楼") -> "本部"
            normalized.contains("锁金村") -> "锁金村"
            else -> null
        }

        val roomKeyword = ROOM_KEYWORD_REGEX.find(normalized)?.groupValues?.getOrNull(1)
            ?.replace(Regex("""\s+"""), "")
            ?.replace("教学楼", "教")
        val building = if (roomKeyword == null) {
            BUILDING_NUMBERED_REGEX.find(normalized)?.groupValues?.getOrNull(1)?.let { token ->
                "教${parseSmallChineseOrInt(token) ?: token}"
            } ?: BUILDING_NAMED_REGEX.find(normalized)?.groupValues?.getOrNull(1)
                ?.replace(Regex("""\s+"""), "")
        } else {
            null
        }

        val minSeatsMatch = MIN_SEATS_REGEX.find(normalized)
        val minSeats = (minSeatsMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() }
            ?: minSeatsMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotEmpty() })
            ?.toIntOrNull()
            ?.takeIf { it > 0 }

        val onlyBorrowable = if (BORROWABLE_REGEX.containsMatchIn(normalized)) true else null

        // 解析节次或时段
        var startSection: Int? = null
        var endSection: Int? = null
        val rangeMatch = SECTION_RANGE_REGEX.find(normalized)
        if (rangeMatch != null) {
            val s1 = parseSmallChineseOrInt(rangeMatch.groupValues[1])
            val s2 = parseSmallChineseOrInt(rangeMatch.groupValues[2])
            if (s1 != null && s2 != null && s1 in 1..12 && s2 in 1..12) {
                startSection = minOf(s1, s2)
                endSection = maxOf(s1, s2)
            }
        } else {
            val singleMatch = SECTION_SINGLE_REGEX.find(normalized)
            val s = singleMatch?.groupValues?.getOrNull(1)?.let(::parseSmallChineseOrInt)
            if (s != null && s in 1..12) {
                startSection = s
                endSection = s
            }
        }

        val period = when {
            normalized.contains("早八") -> {
                if (startSection == null) {
                    startSection = 1
                    endSection = 2
                }
                ClassroomDayPeriod.MORNING
            }
            normalized.contains("晚自习") -> {
                if (startSection == null) {
                    startSection = 10
                    endSection = 12
                }
                ClassroomDayPeriod.EVENING
            }
            normalized.contains("上午") || normalized.contains("早上") || normalized.contains("明早") || normalized.contains("今早") ->
                ClassroomDayPeriod.MORNING
            normalized.contains("中午") ->
                ClassroomDayPeriod.NOON
            normalized.contains("下午") ->
                ClassroomDayPeriod.AFTERNOON
            normalized.contains("晚上") || normalized.contains("今晚") || normalized.contains("明晚") ||
                normalized.contains("后晚") || normalized.contains("大后晚") || normalized.contains("晚间") ->
                ClassroomDayPeriod.EVENING
            else -> null
        }

        // 解析日期 / 周次 / 星期
        val parsedIsoDate = ISO_DATE_REGEX.find(normalized)?.let { match ->
            val y = match.groupValues[1].toIntOrNull()
            val m = match.groupValues[2].toIntOrNull()
            val d = match.groupValues[3].toIntOrNull()
            if (y != null && m != null && d != null) runCatching { LocalDate(y, m, d) }.getOrNull() else null
        }
        val parsedMonthDay = if (parsedIsoDate == null) {
            MONTH_DAY_REGEX.find(normalized)?.let { match ->
                val m = match.groupValues[1].toIntOrNull()
                val d = match.groupValues[2].toIntOrNull()
                if (m != null && d != null) resolveMonthDayClosestToToday(m, d, today) else null
            }
        } else {
            null
        }

        val parsedWeek = WEEK_NUM_REGEX.find(normalized)?.groupValues?.getOrNull(1)
            ?.let(::parseSmallChineseOrInt)
            ?.takeIf { it in 1..30 }

        val nextWeekday = NEXT_WEEKDAY_REGEX.find(normalized)?.groupValues?.getOrNull(1)?.let(::parseWeekday)
        val thisWeekday = THIS_WEEKDAY_REGEX.find(normalized)?.groupValues?.getOrNull(1)?.let(::parseWeekday)
        val bareWeekday = BARE_WEEKDAY_REGEX.find(normalized)?.groupValues?.getOrNull(1)?.let(::parseWeekday)
        val relativeToken = RELATIVE_DAY_REGEX.find(normalized)?.groupValues?.getOrNull(1)

        var resolvedDate: LocalDate? = parsedIsoDate ?: parsedMonthDay
        var resolvedWeekday: Int? = resolvedDate?.dayOfWeek?.isoDayNumber
        var resolvedWeek: Int? = parsedWeek

        if (resolvedDate == null && parsedWeek != null) {
            val targetWeekday = nextWeekday ?: thisWeekday ?: bareWeekday ?: today.dayOfWeek.isoDayNumber
            resolvedWeekday = targetWeekday
            resolvedDate = AiScheduleEventConverter.resolveWeekDate(
                targetWeek = parsedWeek,
                targetWeekday = targetWeekday,
                today = today,
                semesterStartDate = semesterStartDate,
                currentWeek = currentWeek
            )
        } else if (resolvedDate == null && relativeToken != null) {
            val offset = when {
                relativeToken.startsWith("大后") -> 3
                relativeToken.startsWith("后") -> 2
                relativeToken.startsWith("明") -> 1
                else -> 0
            }
            resolvedDate = today.plusDays(offset)
            resolvedWeekday = resolvedDate.dayOfWeek.isoDayNumber
            resolvedWeek = inferTeachingWeek(resolvedDate, today, currentWeek, semesterStartDate)
        } else if (resolvedDate == null && nextWeekday != null) {
            val daysToNextMonday = 8 - today.dayOfWeek.isoDayNumber
            resolvedDate = today.plusDays(daysToNextMonday + (nextWeekday - 1))
            resolvedWeekday = nextWeekday
            resolvedWeek = inferTeachingWeek(resolvedDate, today, currentWeek, semesterStartDate)
                ?: currentWeek?.plus(1)
        } else if (resolvedDate == null && thisWeekday != null) {
            resolvedDate = today.plusDays(thisWeekday - today.dayOfWeek.isoDayNumber)
            resolvedWeekday = thisWeekday
            resolvedWeek = inferTeachingWeek(resolvedDate, today, currentWeek, semesterStartDate) ?: currentWeek
        } else if (resolvedDate == null && bareWeekday != null) {
            val delta = (bareWeekday - today.dayOfWeek.isoDayNumber + 7) % 7
            resolvedDate = today.plusDays(delta)
            resolvedWeekday = bareWeekday
            resolvedWeek = inferTeachingWeek(resolvedDate, today, currentWeek, semesterStartDate)
        } else if (resolvedDate != null && resolvedWeek == null) {
            resolvedWeek = inferTeachingWeek(resolvedDate, today, currentWeek, semesterStartDate)
        }

        return AiEmptyClassroomParams(
            date = resolvedDate,
            week = resolvedWeek,
            weekday = resolvedWeekday,
            period = period,
            startSection = startSection,
            endSection = endSection,
            campus = campus,
            building = building,
            minSeats = minSeats,
            onlyBorrowable = onlyBorrowable,
            keyword = roomKeyword
        )
    }

    /**
     * 合并 AI 结构化参数与确定性解析结果，补齐默认值并生成面向教务接口与展示卡片的查询对象。
     */
    fun mergeAndResolve(
        aiParams: AiEmptyClassroomParams?,
        inputText: String,
        today: LocalDate,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null
    ): ResolvedEmptyClassroomQuery {
        val det = parseDeterministic(
            inputText = inputText,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStartDate
        )

        val assumptions = mutableListOf<String>()

        // 1. 校区（默认仙林，与教务页面一致；多校区时先查首个并明确提示）
        val mentionedCampuses = detectMentionedCampuses(inputText)
        val rawCampus = det?.campus ?: aiParams?.campus
        val (campusId, campusLabel) = mapCampus(rawCampus)
        if (mentionedCampuses.size > 1) {
            assumptions += "检测到多个校区（${mentionedCampuses.joinToString("、")}），本次先查询${campusLabel}校区，如需查看其余校区请单独指定"
        } else if (rawCampus.isNullOrBlank()) {
            assumptions += "未指定校区，默认查询${campusLabel}校区"
        }

        // 2. 日期与教学周（确定性提取到的显式周次/相对日期优先，避免模型算错日期）
        val mergedWeek = det?.week ?: aiParams?.week
        val mergedWeekday = det?.weekday ?: aiParams?.weekday
        val rawDate = when {
            det?.date != null -> det.date
            mergedWeek != null && mergedWeekday != null ->
                AiScheduleEventConverter.resolveWeekDate(
                    targetWeek = mergedWeek,
                    targetWeekday = mergedWeekday,
                    today = today,
                    semesterStartDate = semesterStartDate,
                    currentWeek = currentWeek
                ) ?: aiParams?.date
            aiParams?.date != null -> aiParams.date
            mergedWeekday != null -> {
                val delta = (mergedWeekday - today.dayOfWeek.isoDayNumber + 7) % 7
                today.plusDays(delta)
            }
            else -> null
        }

        val resolvedDate = rawDate ?: today.also {
            assumptions += "未指定日期，默认按今天（$it）查询"
        }
        val resolvedWeekday = (mergedWeekday?.takeIf { it in 1..7 } ?: resolvedDate.dayOfWeek.isoDayNumber)
        val resolvedWeek = mergedWeek ?: inferTeachingWeek(resolvedDate, today, currentWeek, semesterStartDate)

        // 3. 节次与时段（遵循南邮标准作息表）
        val rawStart = det?.startSection ?: aiParams?.startSection
        val rawEnd = det?.endSection ?: aiParams?.endSection
        val rawPeriod = det?.period ?: aiParams?.period

        val (startSection, endSection, effectivePeriod) = when {
            rawStart != null && rawEnd != null -> {
                val s = rawStart.coerceIn(1, 12)
                val e = rawEnd.coerceIn(1, 12)
                Triple(minOf(s, e), maxOf(s, e), rawPeriod)
            }
            rawStart != null -> {
                val s = rawStart.coerceIn(1, 12)
                Triple(s, s, rawPeriod)
            }
            rawPeriod != null -> {
                Triple(rawPeriod.defaultStartSection, rawPeriod.defaultEndSection, rawPeriod)
            }
            else -> {
                val defaultPeriod = ClassroomDayPeriod.AFTERNOON
                assumptions += "未指定节次，默认按${defaultPeriod.label}（第${defaultPeriod.defaultStartSection}-${defaultPeriod.defaultEndSection}节）查询"
                Triple(defaultPeriod.defaultStartSection, defaultPeriod.defaultEndSection, defaultPeriod)
            }
        }

        val timeRangeText = sectionTimeRange(startSection, endSection)
        val sectionText = if (startSection == endSection) {
            "第${startSection}节"
        } else {
            "第${startSection}-${endSection}节"
        }
        val periodSummary = buildString {
            effectivePeriod?.let {
                append(it.label)
                append(' ')
            }
            append(sectionText)
            if (timeRangeText != null) {
                append(" (")
                append(timeRangeText)
                append(')')
            }
        }

        val building = (det?.building ?: aiParams?.building)
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "全部" }
        val minSeats = (det?.minSeats ?: aiParams?.minSeats)?.takeIf { it > 0 }
        val keyword = (det?.keyword ?: aiParams?.keyword)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let(::normalizeDashes)
        val onlyBorrowable = det?.onlyBorrowable ?: aiParams?.onlyBorrowable ?: false

        val mentionedPeriodLabels = detectMentionedPeriodLabels(inputText)
        val sectionRangeMatches = SECTION_RANGE_REGEX.findAll(normalizeDashes(inputText)).count()
        if (sectionRangeMatches > 1 || mentionedPeriodLabels.size > 1) {
            assumptions += "检测到多个时段条件，本次按 $sectionText 展示条件，教务场地库按校区/楼栋/座位数筛选"
        }

        return ResolvedEmptyClassroomQuery(
            classroomQuery = JwglxtClassroomQuery(
                campusId = campusId,
                building = building,
                minSeats = minSeats,
                keyword = keyword
            ),
            onlyBorrowable = onlyBorrowable,
            campusLabel = campusLabel,
            date = resolvedDate,
            week = resolvedWeek,
            weekday = resolvedWeekday,
            startSection = startSection,
            endSection = endSection,
            timeRangeText = timeRangeText,
            periodSummary = periodSummary,
            assumptions = assumptions
        )
    }

    /**
     * 将校区名称或编号映射到 [JwglxtClient] 校区常量与展示名称，未知时回退至默认仙林校区。
     */
    fun mapCampus(rawCampus: String?): Pair<String, String> {
        val text = rawCampus?.trim().orEmpty()
        return when {
            text == JwglxtClient.CAMPUS_BENBU || text.contains("本部") || text.contains("三牌楼") ->
                JwglxtClient.CAMPUS_BENBU to "本部"
            text == JwglxtClient.CAMPUS_SUOJINCUN || text.contains("锁金村") ->
                JwglxtClient.CAMPUS_SUOJINCUN to "锁金村"
            text == JwglxtClient.CAMPUS_XIANLIN || text.contains("仙林") ->
                JwglxtClient.CAMPUS_XIANLIN to "仙林"
            else ->
                JwglxtClient.DEFAULT_CAMPUS_ID to "仙林"
        }
    }

    /**
     * 根据南邮标准节次作息表计算起止时间文本（如 `"09:50-11:25"`）。
     */
    fun sectionTimeRange(startSection: Int, endSection: Int): String? {
        val low = minOf(startSection, endSection)
        val high = maxOf(startSection, endSection)
        val startRange = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(low - 1) ?: return null
        val endRange = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(high - 1) ?: return null
        return "${formatMinutes(startRange.first)}-${formatMinutes(endRange.second)}"
    }

    fun weekdayLabel(weekday: Int): String = when (weekday) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "周$weekday"
    }

    private fun detectMentionedCampuses(inputText: String): List<String> {
        val result = mutableListOf<String>()
        if (inputText.contains("仙林")) result.add("仙林")
        if (inputText.contains("本部") || inputText.contains("三牌楼")) result.add("本部")
        if (inputText.contains("锁金村")) result.add("锁金村")
        return result
    }

    private fun detectMentionedPeriodLabels(inputText: String): List<String> {
        val result = mutableListOf<String>()
        if (inputText.contains("上午") || inputText.contains("早上") || inputText.contains("早八")) {
            result.add("上午")
        }
        if (inputText.contains("中午")) result.add("中午")
        if (inputText.contains("下午")) result.add("下午")
        if (inputText.contains("晚上") || inputText.contains("晚间") || inputText.contains("晚自习")) {
            result.add("晚上")
        }
        return result
    }

    private fun resolveMonthDayClosestToToday(
        month: Int,
        day: Int,
        today: LocalDate
    ): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        val candidates = listOf(today.year - 1, today.year, today.year + 1).mapNotNull { year ->
            runCatching { LocalDate(year, month, day) }.getOrNull()
        }
        if (candidates.isEmpty()) return null
        val todayEpoch = today.toEpochDays()
        val reasonable = candidates.filter { it.toEpochDays() - todayEpoch >= -30 }
        val pool = reasonable.ifEmpty { candidates }
        return pool.minWithOrNull(
            compareBy<LocalDate> { kotlin.math.abs(it.toEpochDays() - todayEpoch) }
                .thenByDescending { it.toEpochDays() >= todayEpoch }
                .thenBy { kotlin.math.abs(it.year - today.year) }
        )
    }

    private fun inferTeachingWeek(
        targetDate: LocalDate,
        today: LocalDate,
        currentWeek: Int?,
        semesterStartDate: LocalDate?
    ): Int? {
        if (semesterStartDate != null) {
            val startMonday = semesterStartDate.plusDays(-(semesterStartDate.dayOfWeek.isoDayNumber - 1))
            val deltaDays = targetDate.toEpochDays() - startMonday.toEpochDays()
            val week = ((deltaDays / 7L) + 1L).toInt()
            return week.takeIf { it in 1..30 }
        }
        if (currentWeek != null) {
            val todayMonday = today.plusDays(-(today.dayOfWeek.isoDayNumber - 1))
            val targetMonday = targetDate.plusDays(-(targetDate.dayOfWeek.isoDayNumber - 1))
            val weekOffset = ((targetMonday.toEpochDays() - todayMonday.toEpochDays()) / 7L).toInt()
            val week = currentWeek + weekOffset
            return week.takeIf { it in 1..30 }
        }
        return null
    }

    private fun parseWeekday(token: String): Int? = when (token) {
        "一" -> 1
        "二" -> 2
        "三" -> 3
        "四" -> 4
        "五" -> 5
        "六" -> 6
        "日", "天" -> 7
        else -> null
    }

    private fun parseSmallChineseOrInt(raw: String): Int? {
        raw.trim().toIntOrNull()?.let { return it }
        return when (raw.trim()) {
            "一" -> 1
            "二", "两" -> 2
            "三" -> 3
            "四" -> 4
            "五" -> 5
            "六" -> 6
            "七" -> 7
            "八" -> 8
            "九" -> 9
            "十" -> 10
            "十一" -> 11
            "十二" -> 12
            "十三" -> 13
            "十四" -> 14
            "十五" -> 15
            "十六" -> 16
            "十七" -> 17
            "十八" -> 18
            "十九" -> 19
            "二十" -> 20
            else -> null
        }
    }

    private fun normalizeDashes(text: String): String =
        text.replace('－', '-')
            .replace('—', '-')
            .replace('–', '-')
            .replace('−', '-')
            .replace('﹣', '-')

    private fun formatMinutes(totalMinutes: Int): String {
        val h = (totalMinutes / 60).toString().padStart(2, '0')
        val m = (totalMinutes % 60).toString().padStart(2, '0')
        return "$h:$m"
    }

    private fun LocalDate.plusDays(days: Int): LocalDate =
        LocalDate.fromEpochDays(toEpochDays() + days)
}
