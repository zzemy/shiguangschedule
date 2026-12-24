package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.CourseWithWeeks

/**
 * 确定性课程变更提取器：针对常见调课、停课、补课、改教室句式直接提取结构化 [AiParsedCourseChange]，
 * 避免大语言模型遗漏字段或错算周次/节次。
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

    private val COURSE_BRACKET_REGEX = Regex("""《([^》]{1,40})》""")
    private val LOCATION_REGEX = Regex(
        """(?:上课地点|地点|教室)\s*(?:(?:不变)?\s*(?:[：:]\s*[（(]?|[（(])|(?:改为|变更为|调整为|调整到|换到|在|为)\s*[（(]?|\s+)\s*([^，,。；;）)\n]{1,30})"""
    )
    private val BRACKET_LOCATION_REGEX = Regex(
        """[（(]\s*([^）)]*(?:教|楼|室|馆|中心|广场|操场)[^）)]*)[）)]"""
    )
    private val ROOM_FALLBACK_REGEX = Regex(
        """(?:(?:计算机|电子|光电|物联网|自动化|软件)?学科楼|自动化楼|软件楼|鼎山楼|中兴报告厅|教[1-4一二三四]|实验[楼室]|通达馆|圆楼|文科楼|理科楼|图书馆)\s*[-]?\s*(?:[A-Za-z]-?)?\d{2,4}(?:\s*[、,/]\s*(?:[A-Za-z]-?)?\d{2,4})*"""
    )
    private val ZAI_LOCATION_REGEX = Regex("""(?:在|于)\s*([^\s，,。；;、！？!?]{2,20})""")
    private val TEACHER_REGEX = Regex("""([\u4e00-\u9fa5]{1,3})\s*(?:老师|教师|教授)""")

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
        coursesWithWeeks: List<CourseWithWeeks> = emptyList()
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

        val results = mutableListOf<AiParsedCourseChange>()
        for (rawSentence in rawSentences) {
            if (QUESTION_SENTENCE_REGEX.containsMatchIn(rawSentence)) continue
            val sentence = rawSentence.trimEnd('？', '?', ' ').trim()
            if (sentence.isEmpty()) continue
            extractFromSentence(sentence, knownNames)?.let { results.add(it) }
        }
        return results
    }

    private fun extractFromSentence(
        sentence: String,
        knownNames: List<String>
    ): AiParsedCourseChange? {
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

    private fun normalizeDashes(text: String): String =
        text.replace('－', '-')
            .replace('—', '-')
            .replace('–', '-')
            .replace('−', '-')
            .replace('﹣', '-')
}
