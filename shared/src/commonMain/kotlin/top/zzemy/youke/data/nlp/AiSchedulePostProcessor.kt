package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import kotlinx.datetime.LocalDate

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
            .split(Regex("""[。！？；\n]"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return result
            .filterNot { event -> isFabricatedUndatedTask(event, sentences, today) }
            .map { event ->
                val normalizedLoc = event.location?.let(::normalizeDashes)?.trim()?.takeIf { it.isNotEmpty() }
                if (normalizedLoc != event.location) {
                    event.copy(location = normalizedLoc)
                } else {
                    event
                }
            }
    }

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
        val mergedChanges = mergeCourseChanges(
            deterministic = deterministicChanges,
            aiChanges = normalizedAiChanges
        )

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
            events = refinedEvents,
            courseChanges = mergedChanges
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

    private fun formatMinutes(totalMinutes: Int): String {
        val h = (totalMinutes / 60).toString().padStart(2, '0')
        val m = (totalMinutes % 60).toString().padStart(2, '0')
        return "$h:$m"
    }
}
