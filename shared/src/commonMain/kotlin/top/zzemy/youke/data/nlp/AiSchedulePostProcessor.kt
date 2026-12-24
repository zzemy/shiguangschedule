package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber

/**
 * 对 AI 返回的日程候选项及课程变更提案做确定性校正与协调：
 * 1. 识别“本周（16周）周四3-4节 → 调整到下周（17周）周五10-11节”这类调课/补课通知，
 *    直接按周次+节次+作息表重算日期与时间，不依赖模型猜测。
 * 2. 提取“调课 / 停课 / 补课 / 改教室”课程变更提案并与 AI 结果合并。
 * 3. 当课程变更可匹配或可直接新增到课表时，移除同一课程的重复 MAKEUP 日程（仅在无法匹配时保留 MAKEUP 兜底），
 *    同时保留原文中其他独立日程（如考试、作业提交等）。
 * 4. 丢弃原文没有日期/时间线索、却被模型填成“今天全天”的作业/提醒。
 * 5. 规范化全角横线地点。
 */
internal object AiSchedulePostProcessor {

    private val ADJUST_REGEX = Regex(
        """(?:调整到|调整至|调到|调至|改到|改至|移到|移至|安排到|安排至|换到|换至)\s*(?:下周|本周|这周|上周)?\s*[（(]?\s*第?\s*(\d+)\s*周\s*[)）]?\s*(?:周|星期|礼拜)?\s*([一二三四五六日天])\s*(上午|下午|晚上|中午|早上|傍晚)?\s*(?:第)?\s*(\d+)\s*[-－—–~～至到]\s*(\d+)\s*节"""
    )

    private val ORIGINAL_REGEX = Regex(
        """(?:本周|上周|这周)?\s*[（(]?\s*第?\s*(\d+)\s*周\s*[)）]?\s*(?:周|星期|礼拜)?\s*([一二三四五六日天])\s*(上午|下午|晚上|中午|早上|傍晚)?\s*(?:第)?\s*(\d+)\s*[-－—–~～至到]\s*(\d+)\s*节"""
    )

    private val COURSE_NAME_REGEX = Regex("""《([^》]{1,30})》""")

    private val LOCATION_REGEX = Regex(
        """(?:上课地点|地点|教室)\s*(?:(?:不变)?\s*(?:[：:]\s*[（(]?|[（(])|(?:改为|变更为|调整为|调整到|换到|在|为)\s*[（(]?|\s+)\s*([^，,。；;）)\n]{1,30})"""
    )

    private val DATE_OR_TIME_CLUE_REGEX = Regex(
        """(?:今天|明天|后天|大后天|今晚|明早|明晚|今早|昨晚|本周|下周|上周|这周|周末|下个月|本月|月底|周[一二三四五六日天]|星期[一二三四五六日天]|礼拜[一二三四五六日天]|\d{1,2}\s*月\s*\d{1,2}\s*[日号]|\d{4}\s*[-/.年]\s*\d{1,2}\s*[-/.月]\s*\d{1,2}|\d+\s*周|\d{1,2}\s*[:：]\s*\d{2}|(?:上午|下午|中午|晚上|早上|凌晨|傍晚)(?!好)|\d{1,2}\s*点|第?\s*\d+\s*[-－—–~～至到]\s*\d+\s*节)"""
    )

    private val PUNCTUATION_REGEX = Regex("""[\s，,。；;：:！!？?《》()（）\[\]【】"'“”‘’、]""")

    private val FULL_DATE_REGEX = Regex(
        """(?<!\d)(20\d{2})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})\s*[日号]?(?!\d)"""
    )
    private val MONTH_DAY_CN_REGEX = Regex(
        """(?<!\d)(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]?(?!\d)"""
    )
    private val MONTH_DAY_SEP_REGEX = Regex(
        """(?<![\d:：A-Za-z教楼室馆座号区栋第vV])(\d{1,2})\s*([./-])\s*(\d{1,2})\s*([日号])?(?![\d:：节周单双点时分秒楼室座号人元倍%个次名])"""
    )
    private val NON_DATE_PREFIX_REGEX = Regex("""(?:学分|绩点|均分|GPA|gpa|成绩|版本|教|楼|室|第)\s*[：:]?\s*$""")

    private val RECURRING_WEEK_REGEX = Regex(
        """(?:每\s*(?:周|星期|礼拜)|逢\s*(?:周|星期|礼拜)|连续\s*(?:\d+|[一二三四五六七八九十两多几]+)\s*周|第?\s*\d+\s*[-~～至到]\s*\d+\s*周|第?\s*\d+(?:\s*[,，、]\s*\d+)+\s*周|第?\s*\d+\s*周\s*[,，、和及与]\s*第?\s*\d+\s*周|(?:第?\s*\d+(?:\s*[-~～至到]\s*\d+)?\s*|每)[单双]周|(?:持续|共)\s*\d+\s*周|多周)"""
    )
    private val SINGLE_WEEK_NUM_REGEX = Regex("""第?\s*(\d{1,2})\s*周""")
    private val NEXT_WEEKDAY_REGEX = Regex("""下\s*(?:周|星期|礼拜)\s*([一二三四五六日天])""")
    private val THIS_WEEKDAY_REGEX = Regex("""(?:本|这)\s*(?:周|星期|礼拜)\s*([一二三四五六日天])""")
    private val RELATIVE_DAY_REGEX = Regex("""(大后天|大后晚|后天|后晚|明天|明日|明晚|明早|今天|今日|今晚|今早)""")
    private val EVERY_WEEKDAY_REGEX = Regex("""(?:每|逢)\s*(?:周|星期|礼拜)\s*([一二三四五六日天])""")
    private val EVENT_TITLE_SUFFIX_REGEX = Regex("""(?:期末考试|期中考试|阶段考试|考试|补课|调课|实验报告|报告|作业)$""")
    private val DETAIL_WEEK_TRAILING_REGEX = Regex("""(?:\s*[·•,，]\s*|\s+)第\s*(\d{1,2})\s*周\s*$""")
    private val DETAIL_WEEK_LEADING_REGEX = Regex("""^\s*第\s*(\d{1,2})\s*周(?:\s*[·•,，]\s*|\s+)""")
    private val DETAIL_WEEK_EXACT_REGEX = Regex("""^\s*第\s*(\d{1,2})\s*周\s*$""")
    private val SEAT_INFO_REGEX = Regex(
        """(?:座位号|座号|座位)\s*[：:]?\s*(?=[A-Za-z0-9-]*\d)([A-Za-z0-9-]{1,10})"""
    )
    private val SEAT_ORDINAL_REGEX = Regex("""第?\s*(\d{1,4})\s*号座位""")
    private val EMPTY_FIELD_LABEL_REGEX = Regex(
        """(?:上课地点|考试地点|地点|考场|教室|座位号|座号|座位|时间|日期)\s*[：:]\s*(?=$|\s|[，,。；;！？!?])"""
    )
    private val EXAM_CHANGE_INTENT_REGEX = Regex(
        """(?:调整到|调整至|调整为|调整成|调整|调到|调至|调换|改到|改至|改为|改成|改在|改期|改时间|改地点|改考场|改教室|改一下|改了|修改|更改|变更|移到|移至|换到|换至|换为|换成|换时间|换地点|换考场|延期|推迟|延后|顺延|提前到|提前至|取消|删除|删掉|移除|停考|不考了|不考(?:[，,。；;！!]|$)|免考|作废|(?:时间|地点|考场|教室|日期|考试)\s*(?:有)?改(?:动|变|了|一下|成|为|到|至|在)?|(?:把|将)[^，,。；;\n]{0,20}改(?:了|掉|动|一下|到|至|为|成|在))"""
    )
    private val ISO_DATE_EXACT_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")

    fun refine(
        events: List<AiParsedEvent>,
        inputText: String,
        today: LocalDate,
        semesterStartDate: LocalDate?,
        currentWeek: Int?
    ): List<AiParsedEvent> {
        val normalizedInput = normalizeDashes(inputText)
        val working = events.toMutableList()
        var adjusted: AiParsedEvent? = null

        val adjustMatch = ADJUST_REGEX.find(normalizedInput)
        if (adjustMatch != null) {
            val targetWeek = adjustMatch.groupValues[1].toIntOrNull()
            val targetWeekday = parseWeekday(adjustMatch.groupValues[2])
            val targetStartSection = adjustMatch.groupValues[4].toIntOrNull()
            val targetEndSection = adjustMatch.groupValues[5].toIntOrNull()
            val resolvedDate = if (targetWeek != null && targetWeekday != null) {
                AiScheduleEventConverter.resolveWeekDate(
                    targetWeek = targetWeek,
                    targetWeekday = targetWeekday,
                    today = today,
                    semesterStartDate = semesterStartDate,
                    currentWeek = currentWeek
                )
            } else {
                null
            }
            val timeRange = sectionRange(targetStartSection, targetEndSection)

            if (resolvedDate != null && timeRange != null) {
                val courseName = COURSE_NAME_REGEX.find(inputText)?.groupValues?.getOrNull(1)?.trim()
                    ?.takeIf { it.isNotEmpty() }
                val targetWeekdayText = adjustMatch.groupValues[2]
                val targetPeriod = adjustMatch.groupValues[3]
                val originalMatch = ORIGINAL_REGEX
                    .findAll(normalizedInput.substring(0, adjustMatch.range.first))
                    .lastOrNull()
                val originalSummary = originalMatch?.let { match ->
                    val oWeek = match.groupValues[1]
                    val oWeekday = match.groupValues[2]
                    val oPeriod = match.groupValues[3]
                    val oStart = match.groupValues[4]
                    val oEnd = match.groupValues[5]
                    "原第${oWeek}周周${oWeekday}${oPeriod}${oStart}-${oEnd}节"
                }
                val targetSummary = "第${targetWeek}周周${targetWeekdayText}${targetPeriod}${targetStartSection}-${targetEndSection}节"
                val generatedDetail = if (originalSummary != null) {
                    "${originalSummary}调至${targetSummary}"
                } else {
                    targetSummary
                }

                val existingTeacher = working.firstOrNull { event ->
                    event.type == SmartScheduleParser.TYPE_MAKEUP ||
                        (courseName != null && (event.title.contains(courseName) || event.detail?.contains(courseName) == true))
                }?.teacher
                val location = extractLocation(normalizedInput)
                    ?: working.firstOrNull { event ->
                        event.type == SmartScheduleParser.TYPE_MAKEUP ||
                            (courseName != null && event.title.contains(courseName))
                    }?.location?.let(::normalizeDashes)?.trim()?.takeIf { it.isNotEmpty() }

                adjusted = AiParsedEvent(
                    type = SmartScheduleParser.TYPE_MAKEUP,
                    title = if (courseName != null) "${courseName}调课" else "课程调课",
                    date = resolvedDate,
                    isAllDay = false,
                    startTime = timeRange.first,
                    endTime = timeRange.second,
                    location = location,
                    teacher = existingTeacher,
                    detail = generatedDetail,
                    weeks = null
                )

                // 移除模型针对同一调课通知生成的重复/错误事件（例如把补课放到今天 10:00）。
                working.removeAll { event ->
                    event.type == SmartScheduleParser.TYPE_MAKEUP ||
                        event.title.contains("调课") ||
                        event.title.contains("调整") ||
                        (courseName != null && (
                            event.title.contains(courseName) ||
                                event.detail?.contains(courseName) == true
                            ))
                }
            }
        }

        val result = mutableListOf<AiParsedEvent>()
        if (adjusted != null) result.add(adjusted)
        result.addAll(working)

        val sentences = normalizedInput
            .split(Regex("""[。！？；;\n]"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val inputExplicitDates = extractExplicitDates(normalizedInput, today)

        return result
            .filterNot { event -> isFabricatedUndatedTask(event, sentences, today) }
            .map { event ->
                val normalizedLoc = event.location?.let(::normalizeDashes)?.trim()?.takeIf { it.isNotEmpty() }
                val withLoc = if (normalizedLoc != event.location) {
                    event.copy(location = normalizedLoc)
                } else {
                    event
                }
                if (withLoc === adjusted) {
                    withLoc
                } else {
                    val sanitizedDateWeeks = sanitizeEventDateAndWeeks(
                        event = withLoc,
                        sentences = sentences,
                        normalizedInput = normalizedInput,
                        inputExplicitDates = inputExplicitDates,
                        totalEventsCount = result.size,
                        today = today,
                        semesterStartDate = semesterStartDate,
                        currentWeek = currentWeek
                    )
                    val matchedSegment = findBestMatchingSegment(sanitizedDateWeeks, sentences, today)
                        ?: if (result.size == 1) normalizedInput else null
                    sanitizeEventTitleAndDetail(
                        event = sanitizedDateWeeks,
                        sourceText = matchedSegment
                    )
                }
            }
    }

    private fun sanitizeEventDateAndWeeks(
        event: AiParsedEvent,
        sentences: List<String>,
        normalizedInput: String,
        inputExplicitDates: List<LocalDate>,
        totalEventsCount: Int,
        today: LocalDate,
        semesterStartDate: LocalDate?,
        currentWeek: Int?
    ): AiParsedEvent {
        val matchedSegment = findBestMatchingSegment(event, sentences, today)
        val sourceText = matchedSegment ?: if (totalEventsCount == 1) normalizedInput else null
        val isRecurring = sourceText != null && hasRecurringWeekSemantics(sourceText)

        // 1. 明确日期优先校正；仅当 matchedSegment 有唯一明确日期，或单事件全输入唯一明确日期（如纠正“是12.30日”）时校正。
        val segmentExplicitDates = matchedSegment?.let { extractExplicitDates(it, today) }.orEmpty()
        val resolvedExplicitDate = when {
            segmentExplicitDates.size == 1 -> segmentExplicitDates.single()
            segmentExplicitDates.size > 1 -> {
                if (event.date in segmentExplicitDates) event.date else segmentExplicitDates.last()
            }
            matchedSegment == null && totalEventsCount == 1 && inputExplicitDates.size == 1 ->
                inputExplicitDates.single()
            else -> null
        }

        // 2. 无明确日期且非重复事件时，检查相对日期（下周三/本周五/明天等）或单周周次换算，避免依赖 weeks。
        val resolvedRelativeDate = if (resolvedExplicitDate == null && !isRecurring && matchedSegment != null) {
            resolveNonRecurringRelativeOrWeekDate(
                segment = matchedSegment,
                today = today,
                semesterStartDate = semesterStartDate,
                currentWeek = currentWeek
            )
        } else {
            null
        }

        var nextDate = resolvedExplicitDate ?: resolvedRelativeDate ?: event.date
        val nextWeeks = if (isRecurring) {
            // 周期性重复事件保留 weeks；若日期星期与“每周X”冲突且可换算，顺带校正起算星期。
            val recurringWeekdays = EVERY_WEEKDAY_REGEX.findAll(sourceText!!)
                .mapNotNull { parseWeekday(it.groupValues[1]) }
                .distinct()
                .toList()
            if (recurringWeekdays.size == 1 && !event.weeks.isNullOrEmpty()) {
                val targetWeekday = recurringWeekdays.single()
                if (nextDate.dayOfWeek.isoDayNumber != targetWeekday) {
                    AiScheduleEventConverter.resolveWeekDate(
                        targetWeek = event.weeks.min(),
                        targetWeekday = targetWeekday,
                        today = today,
                        semesterStartDate = semesterStartDate,
                        currentWeek = currentWeek
                    )?.let { nextDate = it }
                }
            }
            event.weeks
        } else {
            null
        }

        val nextDetail = if (!isRecurring) {
            val referenceText = sourceText ?: normalizedInput
            stripUnmentionedWeekNote(event.detail, referenceText)
        } else {
            event.detail
        }

        return if (nextDate != event.date || nextWeeks != event.weeks || nextDetail != event.detail) {
            event.copy(
                date = nextDate,
                weeks = nextWeeks,
                detail = nextDetail
            )
        } else {
            event
        }
    }

    private fun findBestMatchingSegment(
        event: AiParsedEvent,
        sentences: List<String>,
        today: LocalDate
    ): String? {
        if (sentences.isEmpty()) return null
        val scoredSentences = sentences.map { sentence ->
            sentence to scoreSegmentMatch(event, sentence, today)
        }
        val bestSentencePair = scoredSentences.maxByOrNull { it.second } ?: return null
        if (bestSentencePair.second <= 0) return null

        val bestSentence = bestSentencePair.first
        val sentenceExplicitDates = extractExplicitDates(bestSentence, today)
        val sentenceRelativeDates = extractRelativeDates(bestSentence, today)
        val distinctDateCount = (sentenceExplicitDates + sentenceRelativeDates).distinct().size
        if (distinctDateCount <= 1) {
            return bestSentence
        }

        // 同一句中包含多个日期线索（例如逗号分隔两个日程）时，进一步按逗号子句匹配对应事件。
        val clauses = bestSentence.split(Regex("""[，,]"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (clauses.size <= 1) return bestSentence

        val bestClausePair = clauses.map { clause ->
            clause to scoreSegmentMatch(event, clause, today)
        }.maxByOrNull { it.second } ?: return bestSentence

        return if (bestClausePair.second > 0) bestClausePair.first else bestSentence
    }

    private fun scoreSegmentMatch(
        event: AiParsedEvent,
        segment: String,
        today: LocalDate
    ): Int {
        val compactSeg = segment.lowercase().replace(PUNCTUATION_REGEX, "")
        if (compactSeg.isEmpty()) return 0

        var score = 0
        val compactTitle = event.title.lowercase().replace(PUNCTUATION_REGEX, "")
        if (compactTitle.length >= 2) {
            if (compactSeg.contains(compactTitle)) {
                score += 30
            } else {
                val coreTitle = compactTitle.replace(EVENT_TITLE_SUFFIX_REGEX, "")
                if (coreTitle.length >= 2 && compactSeg.contains(coreTitle)) {
                    score += 20
                } else {
                    val bigrams = compactTitle.windowed(2).toSet()
                    score += bigrams.count { compactSeg.contains(it) } * 3
                }
            }
        }

        val compactLoc = event.location?.let(::normalizeDashes)
            ?.lowercase()
            ?.replace(PUNCTUATION_REGEX, "")
        if (!compactLoc.isNullOrEmpty() && compactLoc.length >= 2 && compactSeg.contains(compactLoc)) {
            score += 15
        }

        val startTime = event.startTime?.trim()
        if (!startTime.isNullOrEmpty()) {
            val noLeadingZero = startTime.removePrefix("0")
            val hourPart = startTime.substringBefore(':').toIntOrNull()
            val minutePart = startTime.substringAfter(':', "").toIntOrNull()
            val timeMatched = segment.contains(startTime) ||
                segment.contains(noLeadingZero) ||
                (hourPart != null && minutePart == 0 && (
                    segment.contains("${hourPart}点") ||
                        segment.contains("${hourPart % 12}点")
                    ))
            if (timeMatched) score += 10
        }

        val teacher = event.teacher?.trim()?.takeIf { it.length >= 2 }
        if (teacher != null) {
            val surname = teacher.removeSuffix("老师").removeSuffix("教师").removeSuffix("教授")
            if (segment.contains(teacher) || (surname.isNotEmpty() && segment.contains(surname))) {
                score += 10
            }
        }

        val detail = event.detail?.trim()
        if (!detail.isNullOrEmpty()) {
            val tokens = detail.split(Regex("""[\s，,；;·:：/]+"""))
                .map { it.trim() }
                .filter { it.length >= 2 && !DETAIL_WEEK_EXACT_REGEX.matches(it) }
            val detailHits = tokens.count { segment.contains(it, ignoreCase = true) }
            score += minOf(detailHits * 5, 15)
        }

        if (score > 0 && extractExplicitDates(segment, today).contains(event.date)) {
            score += 4
        }

        return score
    }

    private fun hasRecurringWeekSemantics(text: String): Boolean {
        return RECURRING_WEEK_REGEX.containsMatchIn(text)
    }

    private fun stripUnmentionedWeekNote(detail: String?, sourceText: String): String? {
        val trimmed = detail?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = DETAIL_WEEK_TRAILING_REGEX.find(trimmed)
            ?: DETAIL_WEEK_LEADING_REGEX.find(trimmed)
            ?: DETAIL_WEEK_EXACT_REGEX.find(trimmed)
            ?: return trimmed

        val weekNum = match.groupValues[1].toIntOrNull() ?: return trimmed
        val mentionedInSource = Regex("""(?:第\s*$weekNum\s*周|\b$weekNum\s*周)""").containsMatchIn(sourceText)
        if (mentionedInSource) return trimmed

        val cleaned = trimmed.removeRange(match.range).trim().trim('·', '•').trim()
        return cleaned.takeIf { it.isNotEmpty() }
    }

    private fun extractExplicitDates(text: String, today: LocalDate): List<LocalDate> {
        val matchedRanges = mutableListOf<IntRange>()
        val found = mutableListOf<Pair<Int, LocalDate>>()

        for (match in FULL_DATE_REGEX.findAll(text)) {
            val y = match.groupValues[1].toIntOrNull() ?: continue
            val m = match.groupValues[2].toIntOrNull() ?: continue
            val d = match.groupValues[3].toIntOrNull() ?: continue
            val date = runCatching { LocalDate(y, m, d) }.getOrNull() ?: continue
            matchedRanges.add(match.range)
            found.add(match.range.first to date)
        }

        for (match in MONTH_DAY_CN_REGEX.findAll(text)) {
            if (matchedRanges.any { overlaps(it, match.range) }) continue
            val m = match.groupValues[1].toIntOrNull() ?: continue
            val d = match.groupValues[2].toIntOrNull() ?: continue
            val date = resolveMonthDayClosestToToday(m, d, today) ?: continue
            matchedRanges.add(match.range)
            found.add(match.range.first to date)
        }

        for (match in MONTH_DAY_SEP_REGEX.findAll(text)) {
            if (matchedRanges.any { overlaps(it, match.range) }) continue
            val prefixWindow = text.substring(maxOf(0, match.range.first - 6), match.range.first)
            if (NON_DATE_PREFIX_REGEX.containsMatchIn(prefixWindow)) continue
            val sep = match.groupValues[2]
            val dayStr = match.groupValues[3]
            val hasDaySuffix = match.groupValues[4].isNotEmpty()
            // 仅用点号分隔且无“日/号”后缀时，单数字小数（如 3.5 / 4.0）按普通数值忽略，避免误伤学分/绩点。
            if (sep == "." && !hasDaySuffix && dayStr.length == 1) continue

            val m = match.groupValues[1].toIntOrNull() ?: continue
            val d = dayStr.toIntOrNull() ?: continue
            val date = resolveMonthDayClosestToToday(m, d, today) ?: continue
            matchedRanges.add(match.range)
            found.add(match.range.first to date)
        }

        return found.sortedBy { it.first }.map { it.second }.distinct()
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
        val reasonablePool = candidates.filter { it.toEpochDays() - todayEpoch >= -30 }
        val pool = reasonablePool.ifEmpty { candidates }
        return pool.minWithOrNull(
            compareBy<LocalDate> { kotlin.math.abs(it.toEpochDays() - todayEpoch) }
                .thenByDescending { it.toEpochDays() >= todayEpoch }
                .thenBy { kotlin.math.abs(it.year - today.year) }
        )
    }

    private fun resolveNonRecurringRelativeOrWeekDate(
        segment: String,
        today: LocalDate,
        semesterStartDate: LocalDate?,
        currentWeek: Int?
    ): LocalDate? {
        val explicitWeeks = SINGLE_WEEK_NUM_REGEX.findAll(segment)
            .mapNotNull { it.groupValues[1].toIntOrNull()?.takeIf { w -> w in 1..60 } }
            .distinct()
            .toList()
        if (explicitWeeks.size == 1) {
            val weekdays = Regex("""(?:周|星期|礼拜)\s*([一二三四五六日天])""")
                .findAll(segment)
                .mapNotNull { parseWeekday(it.groupValues[1]) }
                .distinct()
                .toList()
            if (weekdays.size == 1) {
                return AiScheduleEventConverter.resolveWeekDate(
                    targetWeek = explicitWeeks.single(),
                    targetWeekday = weekdays.single(),
                    today = today,
                    semesterStartDate = semesterStartDate,
                    currentWeek = currentWeek
                )
            }
            return null
        }
        if (explicitWeeks.size > 1) return null

        val relativeDates = extractRelativeDates(segment, today).distinct()
        return if (relativeDates.size == 1) relativeDates.single() else null
    }

    private fun extractRelativeDates(text: String, today: LocalDate): List<LocalDate> {
        val dates = mutableListOf<LocalDate>()
        val daysUntilNextMonday = 8 - today.dayOfWeek.isoDayNumber
        val thisMonday = LocalDate.fromEpochDays(today.toEpochDays() + (1 - today.dayOfWeek.isoDayNumber))

        for (match in NEXT_WEEKDAY_REGEX.findAll(text)) {
            val weekday = parseWeekday(match.groupValues[1]) ?: continue
            dates.add(LocalDate.fromEpochDays(today.toEpochDays() + daysUntilNextMonday + (weekday - 1)))
        }
        for (match in THIS_WEEKDAY_REGEX.findAll(text)) {
            val weekday = parseWeekday(match.groupValues[1]) ?: continue
            dates.add(LocalDate.fromEpochDays(thisMonday.toEpochDays() + (weekday - 1)))
        }
        for (match in RELATIVE_DAY_REGEX.findAll(text)) {
            val token = match.groupValues[1]
            val offset = when {
                token.startsWith("大后") -> 3
                token.startsWith("后") -> 2
                token.startsWith("明") -> 1
                else -> 0
            }
            dates.add(LocalDate.fromEpochDays(today.toEpochDays() + offset))
        }
        return dates
    }

    private fun overlaps(a: IntRange, b: IntRange): Boolean =
        a.first <= b.last && b.first <= a.last

    /**
     * 综合校正日程事件与课程变更提案，并在已匹配本地课表课程时移除冗余 MAKEUP 冲突事件。
     */
    fun refineSchedule(
        parsed: AiParsedScheduleResult,
        inputText: String,
        today: LocalDate,
        semesterStartDate: LocalDate?,
        currentWeek: Int?,
        coursesWithWeeks: List<CourseWithWeeks>,
        existingExams: List<ScheduleEvent> = emptyList()
    ): AiParsedScheduleResult {
        val refinedEvents = refine(
            events = parsed.events,
            inputText = inputText,
            today = today,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek
        ).toMutableList()

        val deterministicChanges = AiCourseChangeExtractor.extract(
            inputText = inputText,
            coursesWithWeeks = coursesWithWeeks,
            existingExams = existingExams,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStartDate
        )
        val normalizedAiChanges = parsed.courseChanges.map(::normalizeCourseChangeDirection)
        var mergedChanges = mergeCourseChanges(
            deterministic = deterministicChanges,
            aiChanges = normalizedAiChanges
        )

        val normalizedInput = normalizeDashes(inputText)
        if (!hasExamModificationIntent(normalizedInput) &&
            mergedChanges.any { it.action == CourseChangeAction.EXAM_CHANGE }
        ) {
            val droppedExamChanges = mergedChanges.filter { it.action == CourseChangeAction.EXAM_CHANGE }
            mergedChanges = mergedChanges.filterNot { it.action == CourseChangeAction.EXAM_CHANGE }
            mergeDroppedExamChangesIntoEvents(
                droppedExamChanges = droppedExamChanges,
                refinedEvents = refinedEvents,
                normalizedInput = normalizedInput,
                today = today,
                semesterStartDate = semesterStartDate,
                currentWeek = currentWeek
            )
        }

        if (mergedChanges.isNotEmpty()) {
            val previews = CourseChangePlanner.previewChanges(
                coursesWithWeeks = coursesWithWeeks,
                changes = mergedChanges,
                existingExams = existingExams,
                today = today,
                currentWeek = currentWeek,
                semesterStartDate = semesterStartDate
            )
            // 对于已成功匹配（或 ADD 可直接建课）的课程/考试变更，移除同一课程的重复 MAKEUP 或 EXAM 事件；
            // 若未能匹配本地课程，则保留 MAKEUP 事件作为兜底候选。
            val applicableChanges = previews.filter { it.canApply }.map { it.change }
            if (applicableChanges.isNotEmpty()) {
                refinedEvents.removeAll { event ->
                    val isDupMakeup = event.type == SmartScheduleParser.TYPE_MAKEUP &&
                        applicableChanges.any { change ->
                            change.action != CourseChangeAction.EXAM_CHANGE && matchesCourseEvent(change, event)
                        }
                    val isDupExam = event.type == SmartScheduleParser.TYPE_EXAM &&
                        applicableChanges.any { change ->
                            change.action == CourseChangeAction.EXAM_CHANGE && matchesCourseEvent(change, event)
                        }
                    isDupMakeup || isDupExam
                }
            }
        }

        return AiParsedScheduleResult(
            events = AiScheduleResponseParser.deduplicateAndCapEvents(refinedEvents),
            courseChanges = AiScheduleResponseParser.deduplicateAndCapCourseChanges(mergedChanges)
        )
    }

    /**
     * 对 AI 助手返回的结构化结果做事件与课程变更协调，保留助手的 reply 文案。
     * 若识别为空教室查询意图（AI 显式返回或确定性兜底命中且无日程/调课提案），仅保留空教室参数而不生成日程变更提案。
     */
    fun refineAssistant(
        parsed: AiAssistantParsedResponse,
        inputText: String,
        today: LocalDate,
        semesterStartDate: LocalDate?,
        currentWeek: Int?,
        coursesWithWeeks: List<CourseWithWeeks>,
        existingExams: List<ScheduleEvent> = emptyList()
    ): AiAssistantParsedResponse {
        val isDeterministicClassroom = EmptyClassroomIntentParser.isEmptyClassroomQuery(inputText)
        if (parsed.intent == AiAssistantIntent.EMPTY_CLASSROOM ||
            (isDeterministicClassroom && parsed.events.isEmpty() && parsed.courseChanges.isEmpty())
        ) {
            return parsed.copy(
                intent = AiAssistantIntent.EMPTY_CLASSROOM,
                events = emptyList(),
                courseChanges = emptyList()
            )
        }

        val refinedSchedule = refineSchedule(
            parsed = AiParsedScheduleResult(
                events = parsed.events,
                courseChanges = parsed.courseChanges
            ),
            inputText = inputText,
            today = today,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek,
            coursesWithWeeks = coursesWithWeeks,
            existingExams = existingExams
        )
        return parsed.copy(
            events = refinedSchedule.events,
            courseChanges = refinedSchedule.courseChanges
        )
    }

    private fun normalizeCourseChangeDirection(change: AiParsedCourseChange): AiParsedCourseChange {
        return when (change.action) {
            CourseChangeAction.CANCEL,
            CourseChangeAction.CHANGE_LOCATION -> {
                if (change.fromWeek == null && change.toWeek != null) {
                    change.copy(
                        fromWeek = change.toWeek,
                        fromDay = change.fromDay ?: change.toDay,
                        fromStartSection = change.fromStartSection ?: change.toStartSection,
                        fromEndSection = change.fromEndSection ?: change.toEndSection,
                        toWeek = null,
                        toDay = null,
                        toStartSection = null,
                        toEndSection = null
                    )
                } else {
                    change
                }
            }

            CourseChangeAction.ADD,
            CourseChangeAction.ADD_COURSE -> {
                if (change.toDay == null && change.fromDay != null) {
                    change.copy(
                        toWeek = change.toWeek ?: change.fromWeek,
                        toDay = change.fromDay,
                        toStartSection = change.toStartSection ?: change.fromStartSection,
                        toEndSection = change.toEndSection ?: change.fromEndSection,
                        fromWeek = null,
                        fromDay = null,
                        fromStartSection = null,
                        fromEndSection = null
                    )
                } else if (change.toWeek == null && change.fromWeek != null && change.action == CourseChangeAction.ADD) {
                    change.copy(
                        toWeek = change.fromWeek,
                        toDay = change.toDay ?: change.fromDay,
                        toStartSection = change.toStartSection ?: change.fromStartSection,
                        toEndSection = change.toEndSection ?: change.fromEndSection,
                        fromWeek = null,
                        fromDay = null,
                        fromStartSection = null,
                        fromEndSection = null
                    )
                } else {
                    change
                }
            }

            CourseChangeAction.RESCHEDULE,
            CourseChangeAction.DELETE_COURSE,
            CourseChangeAction.EXAM_CHANGE -> change
        }
    }

    private fun mergeCourseChanges(
        deterministic: List<AiParsedCourseChange>,
        aiChanges: List<AiParsedCourseChange>
    ): List<AiParsedCourseChange> {
        if (deterministic.isEmpty()) return aiChanges.distinctBy(::changeSignature)
        if (aiChanges.isEmpty()) return deterministic.distinctBy(::changeSignature)

        val remainingAi = aiChanges.toMutableList()
        val merged = deterministic.map { det ->
            val matchingAiIndex = remainingAi.indexOfFirst { ai ->
                ai.action == det.action && sameCourseName(ai.courseName, det.courseName)
            }
            if (matchingAiIndex >= 0) {
                val ai = remainingAi.removeAt(matchingAiIndex)
                det.copy(
                    location = det.location ?: ai.location,
                    teacher = det.teacher ?: ai.teacher,
                    reason = det.reason ?: ai.reason,
                    weeks = det.weeks ?: ai.weeks,
                    weeksText = det.weeksText ?: ai.weeksText,
                    customStartTime = det.customStartTime ?: ai.customStartTime,
                    customEndTime = det.customEndTime ?: ai.customEndTime,
                    fromDate = det.fromDate ?: ai.fromDate,
                    fromStartTime = det.fromStartTime ?: ai.fromStartTime,
                    fromEndTime = det.fromEndTime ?: ai.fromEndTime,
                    fromLocation = det.fromLocation ?: ai.fromLocation,
                    toDate = det.toDate ?: ai.toDate,
                    toStartTime = det.toStartTime ?: ai.toStartTime,
                    toEndTime = det.toEndTime ?: ai.toEndTime,
                    newTitle = det.newTitle ?: ai.newTitle
                )
            } else {
                det
            }
        }.toMutableList()

        val seen = merged.mapTo(mutableSetOf(), ::changeSignature)
        for (ai in remainingAi) {
            if (seen.add(changeSignature(ai))) {
                merged.add(ai)
            }
        }
        return merged
    }

    private fun changeSignature(change: AiParsedCourseChange): String {
        val normName = CourseChangePlanner.cleanCourseName(change.courseName).lowercase()
        return listOf(
            change.action.name,
            normName,
            change.fromWeek?.toString(),
            change.fromDay?.toString(),
            change.fromStartSection?.toString(),
            change.toWeek?.toString(),
            change.toDay?.toString(),
            change.toStartSection?.toString(),
            change.weeks?.joinToString(","),
            change.fromDate,
            change.toDate,
            change.toStartTime,
            change.examCancel.toString(),
            change.location
        ).joinToString("|")
    }

    private fun sameCourseName(a: String, b: String): Boolean {
        val na = CourseChangePlanner.cleanCourseName(a).replace(Regex("""\s+"""), "").lowercase()
        val nb = CourseChangePlanner.cleanCourseName(b).replace(Regex("""\s+"""), "").lowercase()
        return na.isNotEmpty() && (na == nb || na.contains(nb) || nb.contains(na))
    }

    private fun matchesCourseEvent(change: AiParsedCourseChange, event: AiParsedEvent): Boolean {
        val courseName = CourseChangePlanner.cleanCourseName(change.courseName)
        if (courseName.isEmpty()) return false
        if (event.title.contains(courseName, ignoreCase = true) ||
            event.detail?.contains(courseName, ignoreCase = true) == true
        ) {
            return true
        }
        if (change.action == CourseChangeAction.RESCHEDULE && event.title == "课程调课") {
            return true
        }
        return false
    }

    private fun isFabricatedUndatedTask(
        event: AiParsedEvent,
        sentences: List<String>,
        today: LocalDate
    ): Boolean {
        if (event.type != SmartScheduleParser.TYPE_DAILY) return false
        if (!event.isAllDay) return false
        if (event.date != today) return false
        val compactTitle = event.title.replace(PUNCTUATION_REGEX, "")
        if (compactTitle.length < 2) return false
        val bigrams = compactTitle.windowed(2).toSet()
        if (bigrams.isEmpty()) return false

        val scoredSentences = sentences.mapNotNull { sentence ->
            val compactSentence = sentence.replace(PUNCTUATION_REGEX, "")
            val hits = bigrams.count { bigram -> compactSentence.contains(bigram) }
            if (hits > 0) sentence to hits else null
        }
        if (scoredSentences.isEmpty()) return false
        val bestHits = scoredSentences.maxOf { it.second }
        val matchedSentences = scoredSentences.filter { it.second == bestHits }.map { it.first }
        return matchedSentences.none { sentence -> DATE_OR_TIME_CLUE_REGEX.containsMatchIn(sentence) }
    }

    private fun normalizeDashes(text: String): String =
        text.replace('－', '-')
            .replace('—', '-')
            .replace('–', '-')
            .replace('−', '-')
            .replace('﹣', '-')

    private fun extractLocation(text: String): String? {
        LOCATION_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
            ?.trim('(', ')', '（', '）', '，', ',', '。')
            ?.takeIf { it.isNotEmpty() && it != "不变" }
            ?.let { return it }
        // 兜底：文本中括号内的“教X-X”等地点
        val bracketLocation = Regex("""[（(]\s*([^）)]*(?:教|楼|室|馆)[^）)]*)[）)]""")
            .find(text)?.groupValues?.getOrNull(1)?.trim()
        return bracketLocation?.takeIf { it.isNotEmpty() && it != "不变" }
    }

    private fun sectionRange(startSection: Int?, endSection: Int?): Pair<String, String>? {
        if (startSection == null || endSection == null) return null
        val low = minOf(startSection, endSection)
        val high = maxOf(startSection, endSection)
        val startRange = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(low - 1) ?: return null
        val endRange = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(high - 1) ?: return null
        return formatMinutes(startRange.first) to formatMinutes(endRange.second)
    }

    private fun parseWeekday(text: String): Int? = when (text) {
        "一" -> 1
        "二" -> 2
        "三" -> 3
        "四" -> 4
        "五" -> 5
        "六" -> 6
        "日", "天" -> 7
        else -> null
    }

    internal fun hasExamModificationIntent(inputText: String): Boolean {
        val normalized = normalizeDashes(inputText)
        return EXAM_CHANGE_INTENT_REGEX.containsMatchIn(normalized)
    }

    private fun mergeDroppedExamChangesIntoEvents(
        droppedExamChanges: List<AiParsedCourseChange>,
        refinedEvents: MutableList<AiParsedEvent>,
        normalizedInput: String,
        today: LocalDate,
        semesterStartDate: LocalDate?,
        currentWeek: Int?
    ) {
        val sentences = normalizedInput
            .split(Regex("""[。！？；;\n]"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val inputExplicitDates = extractExplicitDates(normalizedInput, today)
        val fallbackLocal = SmartScheduleParser.parse(
            input = normalizedInput,
            today = today,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek
        )

        for (dropped in droppedExamChanges) {
            val existingIndex = refinedEvents.indexOfFirst { existing ->
                matchesExamChangeAsEvent(dropped, existing)
            }
            if (existingIndex >= 0) {
                val existing = refinedEvents[existingIndex]
                val enrichedLocation = existing.location
                    ?: (dropped.location ?: dropped.fromLocation)?.let(::normalizeDashes)?.trim()?.takeIf { it.isNotEmpty() }
                val enrichedStart = existing.startTime ?: dropped.toStartTime ?: dropped.fromStartTime
                val enrichedEnd = existing.endTime ?: dropped.toEndTime ?: dropped.fromEndTime
                val enrichedAllDay = existing.isAllDay && enrichedStart == null
                val updated = existing.copy(
                    isAllDay = enrichedAllDay,
                    startTime = if (enrichedAllDay) null else enrichedStart,
                    endTime = if (enrichedAllDay) null else enrichedEnd,
                    location = enrichedLocation
                )
                val matchedSegment = findBestMatchingSegment(updated, sentences, today)
                    ?: if (refinedEvents.size == 1) normalizedInput else null
                refinedEvents[existingIndex] = sanitizeEventTitleAndDetail(updated, matchedSegment)
                continue
            }

            val synthesizedTitle = buildCleanExamTitle(
                rawName = dropped.newTitle ?: dropped.courseName,
                normalizedInput = normalizedInput
            )
            val parsedDate = parseIsoDate(dropped.toDate)
                ?: parseIsoDate(dropped.fromDate)
                ?: inputExplicitDates.singleOrNull()
                ?: fallbackLocal?.date
                ?: today
            val startTime = dropped.toStartTime
                ?: dropped.fromStartTime
                ?: fallbackLocal?.startTime
            val endTime = dropped.toEndTime
                ?: dropped.fromEndTime
                ?: fallbackLocal?.endTime
            val isAllDay = startTime.isNullOrBlank()
            val location = (dropped.location ?: dropped.fromLocation)
                ?.let(::normalizeDashes)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: fallbackLocal?.location

            val rawSynthesized = AiParsedEvent(
                type = SmartScheduleParser.TYPE_EXAM,
                title = synthesizedTitle,
                date = parsedDate,
                isAllDay = isAllDay,
                startTime = if (isAllDay) null else startTime,
                endTime = if (isAllDay) null else endTime,
                location = location,
                teacher = dropped.teacher,
                detail = dropped.reason?.trim()?.takeIf { it.isNotEmpty() },
                weeks = null
            )

            val dateSanitized = sanitizeEventDateAndWeeks(
                event = rawSynthesized,
                sentences = sentences,
                normalizedInput = normalizedInput,
                inputExplicitDates = inputExplicitDates,
                totalEventsCount = maxOf(1, refinedEvents.size + 1),
                today = today,
                semesterStartDate = semesterStartDate,
                currentWeek = currentWeek
            )
            val matchedSegment = findBestMatchingSegment(dateSanitized, sentences, today)
                ?: normalizedInput
            refinedEvents.add(sanitizeEventTitleAndDetail(dateSanitized, matchedSegment))
        }
    }

    private fun sanitizeEventTitleAndDetail(
        event: AiParsedEvent,
        sourceText: String?
    ): AiParsedEvent {
        var nextTitle = event.title.trim()
        var extractedSeat: String? = null

        val titleSeatMatch = SEAT_INFO_REGEX.find(nextTitle) ?: SEAT_ORDINAL_REGEX.find(nextTitle)
        if (titleSeatMatch != null) {
            extractedSeat = titleSeatMatch.groupValues[1].trim()
            nextTitle = nextTitle.removeRange(titleSeatMatch.range)
        }

        nextTitle = nextTitle
            .replace(EMPTY_FIELD_LABEL_REGEX, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('，', ',', '。', '；', ';', '：', ':', '-', '·', ' ')
        if (nextTitle.isEmpty()) {
            nextTitle = event.title.trim()
        }

        if (extractedSeat == null &&
            event.type == SmartScheduleParser.TYPE_EXAM &&
            !sourceText.isNullOrBlank()
        ) {
            val sourceSeatMatch = SEAT_INFO_REGEX.find(sourceText) ?: SEAT_ORDINAL_REGEX.find(sourceText)
            extractedSeat = sourceSeatMatch?.groupValues?.getOrNull(1)?.trim()
        }

        var nextDetail = event.detail?.trim()?.takeIf { it.isNotEmpty() }
        if (!extractedSeat.isNullOrEmpty()) {
            val alreadyHasSeat = nextDetail != null &&
                nextDetail.contains(extractedSeat, ignoreCase = true) &&
                (nextDetail.contains("座") || nextDetail.equals(extractedSeat, ignoreCase = true))
            if (!alreadyHasSeat) {
                val seatNote = "座位号：$extractedSeat"
                nextDetail = if (nextDetail == null) seatNote else "$nextDetail · $seatNote"
            }
        }

        return if (nextTitle != event.title || nextDetail != event.detail) {
            event.copy(title = nextTitle, detail = nextDetail)
        } else {
            event
        }
    }

    private fun matchesExamChangeAsEvent(change: AiParsedCourseChange, event: AiParsedEvent): Boolean {
        val cleanChangeName = buildCleanExamTitle(change.newTitle ?: change.courseName, "")
            .replace(Regex("""(?:考试|考)$"""), "")
            .replace(PUNCTUATION_REGEX, "")
            .lowercase()
        val cleanEventTitle = event.title
            .replace(Regex("""(?:考试|考)$"""), "")
            .replace(PUNCTUATION_REGEX, "")
            .lowercase()
        if (cleanChangeName.isNotEmpty() && cleanEventTitle.isNotEmpty()) {
            if (cleanChangeName == cleanEventTitle ||
                cleanEventTitle.contains(cleanChangeName) ||
                cleanChangeName.contains(cleanEventTitle)
            ) {
                return true
            }
        }
        val changeDate = change.toDate ?: change.fromDate
        val changeTime = change.toStartTime ?: change.fromStartTime
        return event.type == SmartScheduleParser.TYPE_EXAM &&
            changeDate != null &&
            event.date.toString() == changeDate &&
            (changeTime == null || event.startTime == changeTime)
    }

    private fun buildCleanExamTitle(rawName: String, normalizedInput: String): String {
        var name = normalizeDashes(rawName)
            .replace(SEAT_INFO_REGEX, " ")
            .replace(SEAT_ORDINAL_REGEX, " ")
            .replace(EMPTY_FIELD_LABEL_REGEX, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('《', '》', '，', ',', '。', '；', ';', '：', ':', '-', ' ')

        // 消除重复的“考试”后缀（如“C语言阶段考试考试”）
        name = name.replace(Regex("""(?:考试)+$"""), "考试")
        if (name.isEmpty()) return "考试"

        val alreadyExamSuffix = Regex("""(?:考试|测验|测试|答辩|考)$""").containsMatchIn(name)
        if (!alreadyExamSuffix) {
            if (normalizedInput.isNotBlank()) {
                val expandedMatch = Regex(
                    """${Regex.escape(name)}\s*(?:阶段|期末|期中|模拟|补|重修)?\s*考试?"""
                ).find(normalizedInput)?.value?.replace(Regex("""\s+"""), "")
                if (!expandedMatch.isNullOrBlank()) {
                    return expandedMatch.replace(Regex("""(?:考试)+$"""), "考试")
                }
            }
            return "${name}考试"
        }
        return name
    }

    private fun parseIsoDate(raw: String?): LocalDate? {
        val text = raw?.trim()?.takeIf { ISO_DATE_EXACT_REGEX.matches(it) } ?: return null
        return runCatching { LocalDate.parse(text) }.getOrNull()
    }

    private fun formatMinutes(totalMinutes: Int): String {
        val h = (totalMinutes / 60).toString().padStart(2, '0')
        val m = (totalMinutes % 60).toString().padStart(2, '0')
        return "$h:$m"
    }
}
