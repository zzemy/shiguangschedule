package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber

/**
 * 对 AI 返回的日程候选项做确定性校正：
 * 1. 识别“本周（16周）周四3-4节 → 调整到下周（17周）周五10-11节”这类调课/补课通知，
 *    直接按周次+节次+作息表重算日期与时间，不依赖模型猜测。
 * 2. 丢弃原文没有日期/时间线索、却被模型填成“今天全天”的作业/提醒。
 * 3. 规范化全角横线地点。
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
            ?.takeIf { it.isNotEmpty() }
            ?.let { return it }
        // 兜底：文本中括号内的“教X-X”等地点
        val bracketLocation = Regex("""[（(]\s*([^）)]*(?:教|楼|室|馆)[^）)]*)[）)]""")
            .find(text)?.groupValues?.getOrNull(1)?.trim()
        return bracketLocation?.takeIf { it.isNotEmpty() }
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
