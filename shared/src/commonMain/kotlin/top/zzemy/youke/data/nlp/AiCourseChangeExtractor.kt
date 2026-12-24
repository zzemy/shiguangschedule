package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent

/**
 * 确定性课程与考试变更提取器：针对常见调课、停课、补课、改教室、新增常规课、删除整门课与考试变更句式
 * 直接提取结构化 [AiParsedCourseChange]，避免大语言模型遗漏字段或错算周次/节次。
 */
internal object AiCourseChangeExtractor {

    private const val WEEK_PREFIX = """(?:本周|下周|这周|上周)?\s*[（(]?\s*第?\s*(\d+)\s*周\s*[)）]?"""
    private const val WEEKDAY_TOKEN = """(?:周|星期|礼拜)?\s*([一二三四五六日天])"""
    private const val PERIOD_OPT = """\s*(?:上午|下午|晚上|中午|早上|傍晚)?"""
    private const val SECTION_OPT = """\s*(?:(?:第)?\s*(\d+)(?:\s*[-~～至到]\s*(\d+))?\s*节)?"""
    private const val SECTION_REQ = """\s*(?:第)?\s*(\d+)(?:\s*[-~～至到]\s*(\d+))?\s*节"""

    private val TIME_SLOT_OPT_REGEX = Regex(
        """$WEEK_PREFIX\s*$WEEKDAY_TOKEN$PERIOD_OPT$SECTION_OPT"""
    )

    private val RESCHEDULE_TARGET_REGEX = Regex(
        """(?:调整到|调整至|调到|调至|改到|改至|移到|移至|安排到|安排至|换到|换至)\s*$WEEK_PREFIX\s*$WEEKDAY_TOKEN$PERIOD_OPT$SECTION_REQ"""
    )

    private val CHANGE_LOCATION_REGEX = Regex(
        """(?:上课地点|地点|教室)\s*(?:改到|改为|调整到|调整为|换到|换为|变更为|改为在|改在|移至|移到)\s*([^，,。；;）)\n]{1,30})"""
    )

    private val CANCEL_KEYWORD_REGEX = Regex("""(?:停课|取消|停上|不上)""")
    private val ADD_KEYWORD_REGEX = Regex("""(?:补课|加课)""")

    // DELETE_COURSE: 删除整门课程
    private val DELETE_FROM_TABLE_REGEX = Regex(
        """(?:把|将)?\s*([^，,。；;\n]{1,40}?)\s*从课表(?:里|中)?(?:删除|删掉|移除)"""
    )
    private val DELETE_WHOLE_COURSE_REGEX = Regex(
        """(?:删除|删掉|移除)\s*(?:整门(?:课程|课)?)?\s*([^，,。；;\n]{1,40}?)(?:这门课|整门课|（所有周）|\(所有周\)|所有周)"""
    )

    // ADD_COURSE: 新增常规课程（多周）
    private val ADD_COURSE_TRIGGER_REGEX = Regex("""(?:加一门|新增课程|添加课程|加门课|新增一门)""")
    private val EVERY_WEEKDAY_REGEX = Regex("""每周\s*([一二三四五六日天])""")
    private val DAY_ONLY_REGEX = Regex("""(?:周|星期|礼拜)\s*([一二三四五六日天])""")
    private val SECTION_PAIR_REGEX = Regex("""(?:第)?\s*(\d+)\s*[-~～至到]\s*(\d+)\s*节""")
    private val SINGLE_SECTION_REGEX = Regex("""第\s*(\d+)\s*节""")
    private val TIME_RANGE_REGEX = Regex("""(\d{1,2}[:：]\d{2})\s*[-~～至到]\s*(\d{1,2}[:：]\d{2})""")
    private val WEEK_EXPR_REGEX = Regex(
        """第?\s*\d+(?:\s*[-~～至到]\s*\d+)?(?:\s*[,，、]\s*\d+(?:\s*[-~～至到]\s*\d+)?)*\s*(?:周(?:\s*[（(]\s*[单双]周?\s*[)）])?|[单双]周?)(?:\s*[,，、]\s*第?\s*\d+(?:\s*[-~～至到]\s*\d+)?\s*(?:周(?:\s*[（(]\s*[单双]周?\s*[)）])?|[单双]周?))*"""
    )

    // EXAM_CHANGE: 修改或取消已导入考试
    private val EXAM_KEYWORD_REGEX = Regex("""(?:期末考试|期中考试|期末考|期中考|考试)""")
    private val EXAM_MODIFY_TARGET_REGEX = Regex(
        """(?:调整到|调整至|调到|调至|改到|改至|改为|改在|移到|移至|换到|换至|延期到|延期至|推迟到|推迟至|延后到|延后至)"""
    )
    private val EXAM_CANCEL_REGEX = Regex("""(?:取消|不考|删除|停考)""")

    private val COURSE_BRACKET_REGEX = Regex("""《([^》]{1,40})》""")
    private val LOCATION_REGEX = Regex(
        """(?:上课地点|地点|教室|考场)\s*(?:(?:不变)?\s*(?:[：:]\s*[（(]?|[（(])|(?:改为|变更为|调整为|调整到|换到|在|为)\s*[（(]?|\s+)\s*([^，,。；;）)\n]{1,30})"""
    )
    private val BRACKET_LOCATION_REGEX = Regex(
        """[（(]\s*([^）)]*(?:教|楼|室|馆|中心|广场|操场)[^）)]*)[）)]"""
    )
    private val ROOM_FALLBACK_REGEX = Regex(
        """(?:(?:计算机|电子|光电|物联网|自动化|软件)?学科楼|自动化楼|软件楼|鼎山楼|中兴报告厅|教[1-4一二三四]|实验[楼室]|通达馆|圆楼|文科楼|理科楼|图书馆)\s*[-]?\s*(?:[A-Za-z]-?)?\d{2,4}(?:\s*[、,/]\s*(?:[A-Za-z]-?)?\d{2,4})*"""
    )
    private val ZAI_LOCATION_REGEX = Regex("""(?:在|于)\s*([^\s，,。；;、！？!?]{2,20})""")
    private val TEACHER_REGEX = Regex("""([\u4e00-\u9fa5]{1,3})\s*(?:老师|教师|教授)""")
    private val PURE_CN_NAME_REGEX = Regex("""^[\u4e00-\u9fa5]{2,4}$""")

    private val INVALID_LOCATION_TOKENS = setOf(
        "不变", "原地点", "原教室", "同上", "待定", "暂无", "另行通知"
    )

    private val PREFIX_NOISE_REGEX = Regex(
        """^(?:@所有人|同学们(?:上午好|下午好|晚上好|好)?|各位同学|大家好|通知|提醒|因[^，,。；;]*|由于[^，,。；;]*|原定|关于|请将|现将|把)+\s*"""
    )

    private val QUESTION_SENTENCE_REGEX = Regex(
        """(?:[？?]\s*$|吗\s*[？?]?$|呢\s*[？?]?$|^(?:请问|帮我查|查一下|看看|今天有什么|明天有什么|下周有什么)|(?:有没有|是不是|什么时候|几点|在哪|哪里|哪节|哪些))"""
    )

    fun extract(
        inputText: String,
        coursesWithWeeks: List<CourseWithWeeks> = emptyList(),
        existingExams: List<ScheduleEvent> = emptyList(),
        today: LocalDate? = null,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null
    ): List<AiParsedCourseChange> {
        val normalized = normalizeDashes(inputText)
        val rawSentences = normalized
            .split(Regex("""[。！；;\n]+"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val knownNames = coursesWithWeeks
            .map { it.course.name.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.length }

        val knownExamNames = existingExams
            .map { it.title.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.length }

        val results = mutableListOf<AiParsedCourseChange>()
        for (rawSentence in rawSentences) {
            if (QUESTION_SENTENCE_REGEX.containsMatchIn(rawSentence)) continue
            val sentence = rawSentence.trimEnd('？', '?', ' ').trim()
            if (sentence.isEmpty()) continue
            extractFromSentence(
                sentence = sentence,
                knownNames = knownNames,
                knownExamNames = knownExamNames,
                today = today,
                currentWeek = currentWeek,
                semesterStartDate = semesterStartDate
            )?.let { results.add(it) }
        }
        return results
    }

    private fun extractFromSentence(
        sentence: String,
        knownNames: List<String>,
        knownExamNames: List<String>,
        today: LocalDate?,
        currentWeek: Int?,
        semesterStartDate: LocalDate?
    ): AiParsedCourseChange? {
        // 0. 考试修改 / 取消 EXAM_CHANGE（优先于普通 CANCEL，避免被“取消”误判为停课）
        if (EXAM_KEYWORD_REGEX.containsMatchIn(sentence)) {
            extractExamChange(sentence, knownExamNames, knownNames, today, currentWeek, semesterStartDate)
                ?.let { return it }
        }

        // 0.5 删除整门课程 DELETE_COURSE
        extractDeleteCourse(sentence, knownNames)?.let { return it }

        // 0.6 新增常规多周课程 ADD_COURSE（如“每周三3-4节加一门人工智能导论，1-16周，教2-101，龙显忠”）
        if (!ADD_KEYWORD_REGEX.containsMatchIn(sentence) &&
            (ADD_COURSE_TRIGGER_REGEX.containsMatchIn(sentence) || EVERY_WEEKDAY_REGEX.containsMatchIn(sentence))
        ) {
            extractAddCourse(sentence, knownNames)?.let { return it }
        }
        // 1. 调课 RESCHEDULE
        val rescheduleMatch = RESCHEDULE_TARGET_REGEX.find(sentence)
        if (rescheduleMatch != null) {
            val toWeek = rescheduleMatch.groupValues[1].toIntOrNull()?.takeIf { it in 1..60 }
            val toDay = parseWeekday(rescheduleMatch.groupValues[2])
            val (toStart, toEnd) = normalizeSections(
                rescheduleMatch.groupValues[3].toIntOrNull(),
                rescheduleMatch.groupValues[4].toIntOrNull()
            )
            val prefix = sentence.substring(0, rescheduleMatch.range.first)
            val originalMatch = TIME_SLOT_OPT_REGEX.findAll(prefix).lastOrNull()

            if (toWeek != null && toDay != null && toStart != null && toEnd != null && originalMatch != null) {
                val fromWeek = originalMatch.groupValues[1].toIntOrNull()?.takeIf { it in 1..60 }
                val fromDay = parseWeekday(originalMatch.groupValues[2])
                val (fromStart, fromEnd) = normalizeSections(
                    originalMatch.groupValues[3].toIntOrNull(),
                    originalMatch.groupValues[4].toIntOrNull()
                )
                val between = prefix.substring(originalMatch.range.last + 1).trim()
                val beforeOriginal = prefix.substring(0, originalMatch.range.first).trim()
                val courseName = resolveCourseName(
                    sentence = sentence,
                    knownNames = knownNames,
                    candidateSegments = listOf(between, beforeOriginal)
                ) ?: return null

                val location = extractLocation(sentence)
                val teacher = TEACHER_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.let { "${it}老师" }
                return AiParsedCourseChange(
                    action = CourseChangeAction.RESCHEDULE,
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
                    reason = extractReason(sentence)
                )
            }
        }

        // 2. 改教室 CHANGE_LOCATION
        val changeLocMatch = CHANGE_LOCATION_REGEX.find(sentence)
        if (changeLocMatch != null) {
            val rawLoc = cleanLocation(changeLocMatch.groupValues[1])
            val timeMatch = TIME_SLOT_OPT_REGEX.findAll(sentence.substring(0, changeLocMatch.range.first)).lastOrNull()
                ?: TIME_SLOT_OPT_REGEX.find(sentence)
            if (rawLoc != null && timeMatch != null) {
                val week = timeMatch.groupValues[1].toIntOrNull()?.takeIf { it in 1..60 }
                val day = parseWeekday(timeMatch.groupValues[2])
                val (startSec, endSec) = normalizeSections(
                    timeMatch.groupValues[3].toIntOrNull(),
                    timeMatch.groupValues[4].toIntOrNull()
                )
                val beforeKeyword = if (timeMatch.range.last < changeLocMatch.range.first) {
                    sentence.substring(timeMatch.range.last + 1, changeLocMatch.range.first)
                } else {
                    ""
                }
                val beforeTime = sentence.substring(0, timeMatch.range.first)
                val courseName = resolveCourseName(
                    sentence = sentence,
                    knownNames = knownNames,
                    candidateSegments = listOf(beforeKeyword, beforeTime)
                ) ?: return null

                return AiParsedCourseChange(
                    action = CourseChangeAction.CHANGE_LOCATION,
                    courseName = courseName,
                    fromWeek = week,
                    fromDay = day,
                    fromStartSection = startSec,
                    fromEndSection = endSec,
                    location = rawLoc,
                    reason = extractReason(sentence)
                )
            }
        }

        // 3. 停课 CANCEL
        val cancelMatch = CANCEL_KEYWORD_REGEX.find(sentence)
        if (cancelMatch != null) {
            val timeMatch = TIME_SLOT_OPT_REGEX.findAll(sentence.substring(0, cancelMatch.range.first)).lastOrNull()
                ?: TIME_SLOT_OPT_REGEX.find(sentence)
            if (timeMatch != null) {
                val week = timeMatch.groupValues[1].toIntOrNull()?.takeIf { it in 1..60 }
                val day = parseWeekday(timeMatch.groupValues[2])
                val (startSec, endSec) = normalizeSections(
                    timeMatch.groupValues[3].toIntOrNull(),
                    timeMatch.groupValues[4].toIntOrNull()
                )
                val between = if (timeMatch.range.last < cancelMatch.range.first) {
                    sentence.substring(timeMatch.range.last + 1, cancelMatch.range.first)
                } else {
                    ""
                }
                val beforeTime = sentence.substring(0, timeMatch.range.first)
                val afterCancel = sentence.substring(cancelMatch.range.last + 1)
                val courseName = resolveCourseName(
                    sentence = sentence,
                    knownNames = knownNames,
                    candidateSegments = listOf(between, beforeTime, afterCancel)
                ) ?: return null

                return AiParsedCourseChange(
                    action = CourseChangeAction.CANCEL,
                    courseName = courseName,
                    fromWeek = week,
                    fromDay = day,
                    fromStartSection = startSec,
                    fromEndSection = endSec,
                    reason = extractReason(sentence)
                )
            }
        }

        // 4. 补课 / 加课 ADD
        val addMatch = ADD_KEYWORD_REGEX.find(sentence)
        if (addMatch != null) {
            val timeMatch = TIME_SLOT_OPT_REGEX.findAll(sentence.substring(0, addMatch.range.first)).lastOrNull()
                ?: TIME_SLOT_OPT_REGEX.find(sentence)
            if (timeMatch != null) {
                val week = timeMatch.groupValues[1].toIntOrNull()?.takeIf { it in 1..60 }
                val day = parseWeekday(timeMatch.groupValues[2])
                val (startSec, endSec) = normalizeSections(
                    timeMatch.groupValues[3].toIntOrNull(),
                    timeMatch.groupValues[4].toIntOrNull()
                )
                if (week != null && day != null && startSec != null && endSec != null) {
                    val between = if (timeMatch.range.last < addMatch.range.first) {
                        sentence.substring(timeMatch.range.last + 1, addMatch.range.first)
                    } else {
                        ""
                    }
                    val beforeTime = sentence.substring(0, timeMatch.range.first)
                    val afterAdd = sentence.substring(addMatch.range.last + 1)
                    val courseName = resolveCourseName(
                        sentence = sentence,
                        knownNames = knownNames,
                        candidateSegments = listOf(between, beforeTime, afterAdd)
                    ) ?: return null

                    val location = extractLocation(sentence)
                        ?: extractTrailingCommaLocation(afterAdd)
                    val teacher = TEACHER_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.let { "${it}老师" }

                    return AiParsedCourseChange(
                        action = CourseChangeAction.ADD,
                        courseName = courseName,
                        toWeek = week,
                        toDay = day,
                        toStartSection = startSec,
                        toEndSection = endSec,
                        location = location,
                        teacher = teacher,
                        reason = extractReason(sentence)
                    )
                }
            }
        }

        return null
    }

    private fun extractDeleteCourse(
        sentence: String,
        knownNames: List<String>
    ): AiParsedCourseChange? {
        if (sentence.contains("停课")) return null
        val fromTable = DELETE_FROM_TABLE_REGEX.find(sentence)
        val wholeCourse = DELETE_WHOLE_COURSE_REGEX.find(sentence)
        val rawCandidate = (fromTable ?: wholeCourse)?.groupValues?.getOrNull(1) ?: return null

        val courseName = COURSE_BRACKET_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: knownNames.firstOrNull { sentence.contains(it) }
            ?: cleanCandidateCourseName(rawCandidate)
            ?: return null

        return AiParsedCourseChange(
            action = CourseChangeAction.DELETE_COURSE,
            courseName = courseName,
            reason = extractReason(sentence)
        )
    }

    private fun extractAddCourse(
        sentence: String,
        knownNames: List<String>
    ): AiParsedCourseChange? {
        val dayMatch = EVERY_WEEKDAY_REGEX.find(sentence) ?: DAY_ONLY_REGEX.find(sentence) ?: return null
        val day = parseWeekday(dayMatch.groupValues[1]) ?: return null

        val sectionPairMatch = SECTION_PAIR_REGEX.find(sentence)
        val singleSectionMatch = if (sectionPairMatch == null) SINGLE_SECTION_REGEX.find(sentence) else null
        val (startSec, endSec) = when {
            sectionPairMatch != null -> normalizeSections(
                sectionPairMatch.groupValues[1].toIntOrNull(),
                sectionPairMatch.groupValues[2].toIntOrNull()
            )
            singleSectionMatch != null -> normalizeSections(
                singleSectionMatch.groupValues[1].toIntOrNull(),
                singleSectionMatch.groupValues[1].toIntOrNull()
            )
            else -> null to null
        }

        val timeRangeMatch = if (startSec == null) TIME_RANGE_REGEX.find(sentence) else null
        val customStart = timeRangeMatch?.groupValues?.getOrNull(1)?.let(::normalizeColonTime)
        val customEnd = timeRangeMatch?.groupValues?.getOrNull(2)?.let(::normalizeColonTime)

        if (startSec == null && (customStart == null || customEnd == null)) return null

        val weekExprMatch = WEEK_EXPR_REGEX.find(sentence)
        val weeksText = weekExprMatch?.value?.trim()
        val weeks = weeksText?.let { CourseChangePlanner.parseWeeksText(it) }?.takeIf { it.isNotEmpty() }

        // 提取课程名：优先《》，否则已知课程，否则取“加一门/新增课程”之后的第一个逗号前短语
        val triggerMatch = ADD_COURSE_TRIGGER_REGEX.find(sentence)
        val afterTrigger = triggerMatch?.let { sentence.substring(it.range.last + 1) }.orEmpty()
        val firstClauseAfterTrigger = afterTrigger.substringBefore('，').substringBefore(',').trim()
        val courseName = COURSE_BRACKET_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: knownNames.firstOrNull { sentence.contains(it) }
            ?: cleanCandidateCourseName(firstClauseAfterTrigger)
            ?: return null

        val location = extractLocation(sentence) ?: findLocationInCommaParts(sentence, courseName)
        val teacher = TEACHER_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.let { "${it}老师" }
            ?: findTrailingTeacherName(sentence, courseName, location)

        return AiParsedCourseChange(
            action = CourseChangeAction.ADD_COURSE,
            courseName = courseName,
            toDay = day,
            toStartSection = startSec,
            toEndSection = endSec,
            location = location,
            teacher = teacher,
            reason = extractReason(sentence),
            weeks = weeks,
            weeksText = weeksText,
            customStartTime = customStart,
            customEndTime = customEnd
        )
    }

    private fun extractExamChange(
        sentence: String,
        knownExamNames: List<String>,
        knownCourseNames: List<String>,
        today: LocalDate?,
        currentWeek: Int?,
        semesterStartDate: LocalDate?
    ): AiParsedCourseChange? {
        val examKwMatch = EXAM_KEYWORD_REGEX.find(sentence) ?: return null
        val modifyMatch = EXAM_MODIFY_TARGET_REGEX.find(sentence)
        val cancelMatch = if (modifyMatch == null) EXAM_CANCEL_REGEX.find(sentence) else null
        if (modifyMatch == null && cancelMatch == null) return null

        val isCancel = cancelMatch != null
        val beforeAction = sentence.substring(0, (modifyMatch ?: cancelMatch)!!.range.first)
        val afterAction = sentence.substring((modifyMatch ?: cancelMatch)!!.range.last + 1)

        val beforeExamKw = sentence.substring(0, examKwMatch.range.first)
        val matchedKnownExam = knownExamNames.firstOrNull { sentence.contains(it) }
        val matchedKnownCourse = knownCourseNames.firstOrNull { sentence.contains(it) }
        val courseName = COURSE_BRACKET_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: matchedKnownExam
            ?: matchedKnownCourse
            ?: cleanExamSubjectName(beforeExamKw)
            ?: return null

        if (isCancel) {
            val fromDate = extractDateFromSegment(beforeAction, today, currentWeek, semesterStartDate)
            val (fromStart, fromEnd) = extractClockTimePair(beforeAction)
            val fromLoc = extractLocation(beforeAction)
            return AiParsedCourseChange(
                action = CourseChangeAction.EXAM_CHANGE,
                courseName = courseName,
                examCancel = true,
                fromDate = fromDate,
                fromStartTime = fromStart,
                fromEndTime = fromEnd,
                fromLocation = fromLoc
            )
        }

        val fromDate = extractDateFromSegment(beforeAction, today, currentWeek, semesterStartDate)
        val (fromStart, fromEnd) = extractClockTimePair(beforeAction)
        val fromLoc = extractLocation(beforeAction)

        val toDate = extractDateFromSegment(afterAction, today, currentWeek, semesterStartDate)
        val (toStart, toEnd) = extractClockTimePair(afterAction)
        val toLoc = extractLocation(afterAction) ?: findLocationInCommaParts(afterAction, courseName)

        if (toDate == null && toStart == null && toEnd == null && toLoc == null) return null

        return AiParsedCourseChange(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = courseName,
            examCancel = false,
            fromDate = fromDate,
            fromStartTime = fromStart,
            fromEndTime = fromEnd,
            fromLocation = fromLoc,
            toDate = toDate,
            toStartTime = toStart,
            toEndTime = toEnd,
            location = toLoc
        )
    }

    private fun cleanExamSubjectName(beforeExamKw: String): String? {
        var text = beforeExamKw
            .replace(Regex("""(?:今天|明天|后天|本周|这周|下周|上周)"""), " ")
            .replace(Regex("""(?:周|星期|礼拜)[一二三四五六日天]"""), " ")
            .replace(Regex("""\d{4}-\d{1,2}-\d{1,2}"""), " ")
            .replace(Regex("""\d{1,2}月\d{1,2}[日号]?"""), " ")
            .replace(Regex("""(?:上午|下午|晚上|中午|早上)\s*\d{1,2}\s*[点时:：]\s*(?:\d{1,2}|半)?\s*(?:分)?"""), " ")
            .trim()
        text = text.substringAfterLast('的')
            .substringAfterLast('，')
            .substringAfterLast(',')
            .trim()
        return cleanCandidateCourseName(text)
    }

    private fun findLocationInCommaParts(text: String, courseName: String): String? {
        val parts = text.split('，', ',').map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            if (part.contains(courseName)) continue
            if (WEEK_EXPR_REGEX.containsMatchIn(part)) continue
            if (SECTION_PAIR_REGEX.containsMatchIn(part) || SINGLE_SECTION_REGEX.containsMatchIn(part)) continue
            ROOM_FALLBACK_REGEX.find(part)?.value?.let { cleanLocation(it)?.let { loc -> return loc } }
            if (Regex("""^(?:教|楼|实验|学科|综合|信息|图书馆|体育馆|操场|报告厅|[A-Za-z]-?\d).{1,18}$""").matches(part)) {
                cleanLocation(part)?.let { return it }
            }
        }
        return null
    }

    private fun findTrailingTeacherName(
        sentence: String,
        courseName: String,
        location: String?
    ): String? {
        val parts = sentence.split('，', ',').map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts.reversed()) {
            if (part.contains(courseName)) continue
            if (location != null && part.contains(location)) continue
            if (WEEK_EXPR_REGEX.containsMatchIn(part)) continue
            if (SECTION_PAIR_REGEX.containsMatchIn(part)) continue
            if (PURE_CN_NAME_REGEX.matches(part) && part !in INVALID_LOCATION_TOKENS) {
                return part
            }
        }
        return null
    }

    private fun extractDateFromSegment(
        segment: String,
        today: LocalDate?,
        currentWeek: Int?,
        semesterStartDate: LocalDate?
    ): String? {
        Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""").find(segment)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null) {
                runCatching { LocalDate(y, mo, d).toString() }.getOrNull()?.let { return it }
            }
        }
        if (today != null) {
            Regex("""(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]?""").find(segment)?.let { m ->
                val mo = m.groupValues[1].toIntOrNull()
                val d = m.groupValues[2].toIntOrNull()
                if (mo != null && d != null) {
                    resolveMonthDayForChange(mo, d, today)?.toString()?.let { return it }
                }
            }
            if (segment.contains("大后天")) return LocalDate.fromEpochDays(today.toEpochDays() + 3).toString()
            if (segment.contains("后天")) return LocalDate.fromEpochDays(today.toEpochDays() + 2).toString()
            if (segment.contains("明天")) return LocalDate.fromEpochDays(today.toEpochDays() + 1).toString()
            if (segment.contains("今天")) return today.toString()

            val weekNum = Regex("""第?\s*(\d+)\s*周""").find(segment)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val weekdayMatch = Regex("""(下周|本周|这周)?\s*(?:周|星期|礼拜)?\s*([一二三四五六日天])""").find(segment)
            if (weekdayMatch != null) {
                val weekday = parseWeekday(weekdayMatch.groupValues[2])
                if (weekday != null) {
                    if (weekNum != null) {
                        AiScheduleEventConverter.resolveWeekDate(
                            targetWeek = weekNum,
                            targetWeekday = weekday,
                            today = today,
                            semesterStartDate = semesterStartDate,
                            currentWeek = currentWeek
                        )?.toString()?.let { return it }
                    } else {
                        val todayDow = today.dayOfWeek.isoDayNumber
                        val thisMonday = LocalDate.fromEpochDays(today.toEpochDays() - (todayDow - 1))
                        val weekOffset = when (weekdayMatch.groupValues[1]) {
                            "下周" -> 7
                            "本周", "这周" -> 0
                            else -> if (weekday < todayDow) 7 else 0
                        }
                        return LocalDate.fromEpochDays(thisMonday.toEpochDays() + weekOffset + (weekday - 1)).toString()
                    }
                }
            }
        }
        return null
    }

    private fun extractClockTimePair(segment: String): Pair<String?, String?> {
        TIME_RANGE_REGEX.find(segment)?.let { m ->
            val s = normalizeColonTime(m.groupValues[1])
            val e = normalizeColonTime(m.groupValues[2])
            if (s != null && e != null) return s to e
        }
        Regex("""(\d{1,2})\s*[:：]\s*(\d{2})""").find(segment)?.let { m ->
            val s = normalizeColonTime("${m.groupValues[1]}:${m.groupValues[2]}")
            if (s != null) return s to null
        }
        val cnRange = Regex("""(上午|下午|晚上|中午|早上|凌晨)?\s*(\d{1,2})\s*[点时]\s*(半|\d{1,2}分?)?\s*[-~～至到]\s*(上午|下午|晚上|中午|早上|凌晨)?\s*(\d{1,2})\s*[点时]\s*(半|\d{1,2}分?)?""")
            .find(segment)
        if (cnRange != null) {
            val p1 = cnRange.groupValues[1].ifEmpty { cnRange.groupValues[4] }
            val s = parseCnHourMinute(p1, cnRange.groupValues[2], cnRange.groupValues[3])
            val p2 = cnRange.groupValues[4].ifEmpty { p1 }
            val e = parseCnHourMinute(p2, cnRange.groupValues[5], cnRange.groupValues[6])
            if (s != null) return s to e
        }
        val cnSingle = Regex("""(上午|下午|晚上|中午|早上|凌晨)?\s*(\d{1,2})\s*[点时]\s*(半|\d{1,2}分?)?""")
            .find(segment)
        if (cnSingle != null) {
            val s = parseCnHourMinute(cnSingle.groupValues[1], cnSingle.groupValues[2], cnSingle.groupValues[3])
            if (s != null) return s to null
        }
        return null to null
    }

    private fun parseCnHourMinute(period: String, hourStr: String, minStr: String): String? {
        var hour = hourStr.toIntOrNull() ?: return null
        if ((period == "下午" || period == "晚上") && hour in 1..11) {
            hour += 12
        } else if (period == "中午" && hour in 1..10) {
            hour += 12
        }
        if (hour !in 0..23) return null
        val minute = when {
            minStr == "半" -> 30
            minStr.isNotEmpty() -> minStr.removeSuffix("分").toIntOrNull()?.takeIf { it in 0..59 } ?: 0
            else -> 0
        }
        return "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    }

    private fun normalizeColonTime(raw: String): String? {
        val parts = raw.replace('：', ':').split(':')
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
    }

    private fun resolveCourseName(
        sentence: String,
        knownNames: List<String>,
        candidateSegments: List<String>
    ): String? {
        COURSE_BRACKET_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { return it }

        knownNames.firstOrNull { name -> sentence.contains(name) }?.let { return it }

        for (segment in candidateSegments) {
            val cleaned = cleanCandidateCourseName(segment)
            if (cleaned != null) return cleaned
        }
        return null
    }

    private fun cleanCandidateCourseName(rawSegment: String): String? {
        // 如果包含逗号，优先取紧邻关键词的最后一个短语
        val lastClause = rawSegment
            .substringAfterLast('，')
            .substringAfterLast(',')
            .trim()
        var text = lastClause.ifEmpty { rawSegment.trim() }

        // 去掉穿插在课程名前的地点（例如“在教4-415计算机图形学”）
        text = text.replace(ROOM_FALLBACK_REGEX, " ")
        text = text.replace(Regex("""(?:在|于)\s*[^\s，,]{2,15}\s*"""), " ")
        text = text.replace(Regex("""(?:上课地点|地点|教室)[：:]?\s*[^\s，,]*"""), " ")
        text = text.trim()

        var prev: String
        do {
            prev = text
            text = text.replace(PREFIX_NOISE_REGEX, "").trim()
            text = text.removePrefix("的").removePrefix("将").removePrefix("把").trim()
        } while (text != prev)

        text = text.removeSuffix("课程")
            .removeSuffix("的课")
            .removeSuffix("课")
            .removeSuffix("的")
            .trim('《', '》', '(', ')', '（', '）', '：', ':', ' ', '\t')

        if (text.isEmpty() || text.length > 30) return null
        if (text in INVALID_LOCATION_TOKENS) return null
        if (text in setOf("上课", "补课", "加课", "停课", "取消", "调课", "调整")) return null
        return text
    }

    private fun extractLocation(sentence: String): String? {
        LOCATION_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.let { matched ->
            cleanLocation(matched)?.let { return it }
        }
        BRACKET_LOCATION_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.let { matched ->
            cleanLocation(matched)?.let { return it }
        }
        ROOM_FALLBACK_REGEX.find(sentence)?.value?.let { matched ->
            cleanLocation(matched)?.let { return it }
        }
        ZAI_LOCATION_REGEX.find(sentence)?.groupValues?.getOrNull(1)?.let { matched ->
            cleanLocation(matched)?.let { return it }
        }
        return null
    }

    private fun extractTrailingCommaLocation(afterKeyword: String): String? {
        val candidate = afterKeyword
            .trimStart('，', ',', '：', ':', ' ', '在')
            .substringBefore('，')
            .substringBefore(',')
            .trim()
        if (candidate.isEmpty() || candidate.length > 20) return null
        return cleanLocation(candidate)
    }

    private fun cleanLocation(raw: String): String? {
        val cleaned = normalizeDashes(raw)
            .trim()
            .trim('(', ')', '（', '）', '，', ',', '。', '；', ';', ' ')
            .removeSuffix("上课")
            .trim()
        if (cleaned.isEmpty()) return null
        if (cleaned in INVALID_LOCATION_TOKENS) return null
        if (cleaned.startsWith("不变")) return null
        return cleaned
    }

    private fun extractReason(sentence: String): String? {
        val match = Regex("""(?:因|由于)\s*([^，,。；;\n]{2,20})""").find(sentence) ?: return null
        return match.groupValues[1].trim().takeIf { it.isNotEmpty() }
    }

    private fun normalizeSections(start: Int?, end: Int?): Pair<Int?, Int?> {
        if (start == null) return null to null
        val s = start.takeIf { it in 1..20 } ?: return null to null
        val e = (end ?: start).takeIf { it in 1..20 } ?: s
        return minOf(s, e) to maxOf(s, e)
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

    private fun resolveMonthDayForChange(month: Int, day: Int, today: LocalDate): LocalDate? {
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
        )
    }

    private fun normalizeDashes(text: String): String =
        text.replace('－', '-')
            .replace('—', '-')
            .replace('–', '-')
            .replace('−', '-')
            .replace('﹣', '-')
}
