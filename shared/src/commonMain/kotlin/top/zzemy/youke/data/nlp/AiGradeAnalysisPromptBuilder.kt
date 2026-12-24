package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.api.exam.GradeItem
import top.zzemy.youke.data.api.exam.semesterSortPair
import kotlin.math.abs
import kotlin.math.round

/**
 * 基于当前传入成绩列表计算的只读学业汇总统计（纯计算，不落库、不修改数据）。
 */
data class GradeAnalysisSummary(
    val filterLabel: String,
    val courseCount: Int,
    val semesterCount: Int,
    val totalCredits: Float,
    val gpaCourseCount: Int,
    val weightedGpa: Float?,
    val numericCourseCount: Int,
    val weightedNumericScore: Float?,
    val failingCount: Int,
    val creditByCourseType: Map<String, Float>
)

/**
 * AI 成绩分析提示词构建结果。
 */
data class GradeAnalysisPromptPayload(
    val hasData: Boolean,
    val summary: GradeAnalysisSummary,
    val systemPrompt: String,
    val userPrompt: String,
    val fallbackMessage: String? = null
)

/**
 * AI 成绩分析 Prompt 构建器（位于 `nlp` 层，纯函数可单测）。
 *
 * 仅序列化课程名、学期、学分、成绩/等级、绩点与课程性质，
 * 严禁包含学号、姓名、账号、密码、Cookie 或 API Key 等任何敏感字段。
 */
object AiGradeAnalysisPromptBuilder {

    const val EMPTY_DATA_FALLBACK = "当前暂无可分析的成绩数据，请先同步成绩。"
    const val MAX_DETAILED_GRADES = 50

    /**
     * 构造 AI 成绩分析所需的 system prompt 与结构化 user prompt。
     */
    fun buildPromptPayload(
        grades: List<GradeItem>,
        filterLabel: String = "全部",
        missingSemesterLabels: List<String> = emptyList()
    ): GradeAnalysisPromptPayload {
        val normalizedFilter = filterLabel.trim().ifEmpty { "全部" }
        val summary = computeSummary(grades, normalizedFilter)
        val systemPrompt = buildSystemPrompt()
        val userPrompt = buildUserPrompt(grades, normalizedFilter, summary, missingSemesterLabels)
        return GradeAnalysisPromptPayload(
            hasData = grades.isNotEmpty(),
            summary = summary,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            fallbackMessage = if (grades.isEmpty()) EMPTY_DATA_FALLBACK else null
        )
    }

    /**
     * 生成成绩分析 system prompt，明确要求 5 个分析维度与严格防编造约束。
     */
    fun buildSystemPrompt(): String = buildString {
        appendLine("你是“邮课”高校学业分析助手，负责根据学生当前已同步的课程成绩数据，给出客观、清晰、可执行的中文学业分析报告。")
        appendLine("严格要求：")
        appendLine("1. 只能依据用户提供的统计汇总与课程明细进行分析，严禁编造不存在的课程、分数、学分、绩点或个人身份信息。")
        appendLine("2. 加权平均绩点与加权平均分必须严格以“汇总概览”中给出的数值为准；若某项为“暂无”或数据不足，必须如实说明，不得自行估算或捏造。")
        appendLine("3. 如果课程列表为空或数据不足，请明确提示用户先在教务页同步成绩。")
        appendLine("4. 输出使用简洁清晰的分节结构（可用简短标题与分点列表），不要输出 <think> 思考过程，也不要输出 JSON。")
        appendLine()
        appendLine("报告必须包含以下 5 个部分：")
        appendLine("1. 总体表现：概括加权平均绩点/加权均分、总学分与出分课程规模。")
        appendLine("2. 优势课程：指出高分/高绩点表现突出的课程或学科方向。")
        appendLine("3. 薄弱课程：指出低分、低绩点或挂科风险课程（若均良好请如实说明暂无明显短板）。")
        appendLine("4. 学分与课程结构提醒：结合必修/选修/任选/实践等学分分布及无绩点课程情况给出结构提醒。")
        append("5. 可执行的改进建议：给出 3-5 条简洁、具体、可落地的学习或选课改进建议。")
    }

    /**
     * 生成包含汇总概览与逐门课程明细的结构化 user prompt（已剥离任何身份隐私字段）。
     */
    fun buildUserPrompt(
        grades: List<GradeItem>,
        filterLabel: String = "全部",
        precomputedSummary: GradeAnalysisSummary? = null,
        missingSemesterLabels: List<String> = emptyList()
    ): String {
        val normalizedFilter = filterLabel.trim().ifEmpty { "全部" }
        val summary = precomputedSummary ?: computeSummary(grades, normalizedFilter)

        if (grades.isEmpty()) {
            return buildString {
                appendLine("当前筛选范围：$normalizedFilter")
                appendLine("状态：暂无课程成绩记录（0 门）。")
                append("请提示用户当前成绩数据为空，先在教务页同步成绩后再分析，不要编造任何成绩数据。")
            }
        }

        val sortedGrades = grades.sortedWith(
            compareByDescending<GradeItem> {
                semesterSortPair(it.academicYear, it.semester, it.semesterKey).first
            }.thenByDescending {
                semesterSortPair(it.academicYear, it.semester, it.semesterKey).second
            }.thenByDescending { it.semesterKey }
                .thenBy { it.courseName }
        )
        val displayedGrades = selectGradesForDetail(sortedGrades)

        val weightedGpaText = summary.weightedGpa?.let { formatDecimal(it.toDouble(), 2) } ?: "暂无"
        val weightedScoreText = summary.weightedNumericScore?.let { formatDecimal(it.toDouble(), 2) } ?: "暂无"
        val typeBreakdownText = if (summary.creditByCourseType.isEmpty()) {
            "未标注"
        } else {
            summary.creditByCourseType.entries
                .sortedByDescending { it.value }
                .joinToString("；") { (type, credits) ->
                    "${type} ${formatCompactFloat(credits)}学分"
                }
        }

        return buildString {
            appendLine("请对以下成绩数据进行学业分析（数据已脱敏，仅含课程维度信息）：")
            appendLine()
            appendLine("【汇总概览】")
            appendLine("- 筛选范围：$normalizedFilter")
            appendLine("- 课程门数：${summary.courseCount} 门（覆盖 ${summary.semesterCount} 个学期）")
            appendLine("- 累计学分：${formatCompactFloat(summary.totalCredits)}")
            appendLine("- 加权平均绩点：$weightedGpaText（基于 ${summary.gpaCourseCount} 门有绩点且学分>0课程）")
            appendLine("- 加权百分制均分：$weightedScoreText（基于 ${summary.numericCourseCount} 门有百分制分且学分>0课程）")
            appendLine("- 不及格/挂科门数：${summary.failingCount} 门")
            appendLine("- 课程性质学分分布：$typeBreakdownText")
            if (summary.gpaCourseCount == 0) {
                appendLine("- 绩点提示：当前记录均无有效绩点字段（可能为等级制或暂未公布绩点），请如实说明绩点数据不足，切勿自行估算或编造 GPA。")
            }
            val cleanMissing = missingSemesterLabels.mapNotNull { sanitizeField(it) }.distinct()
            if (cleanMissing.isNotEmpty()) {
                appendLine("- 部分学期提示：以下学期暂未同步成功（${cleanMissing.joinToString("、")}），请提示用户本次分析仅基于已同步部分学期。")
            } else if (summary.semesterCount <= 1 || summary.courseCount <= 2) {
                appendLine("- 数据完整度提示：当前仅包含 ${summary.semesterCount} 个学期共 ${summary.courseCount} 门课程记录，样本较少，请如实说明当前数据有限，切勿推断未同步学期的表现。")
            }
            appendLine()
            appendLine("【课程明细】")
            if (displayedGrades.size < sortedGrades.size) {
                appendLine("（共 ${sortedGrades.size} 门课程，上方汇总已基于全部 ${sortedGrades.size} 门精确计算；受篇幅限制，明细仅展示最近及代表性 ${displayedGrades.size} 门）")
            }
            displayedGrades.forEachIndexed { index, item ->
                appendLine("${index + 1}. ${formatGradeLine(item)}")
            }
        }.trimEnd()
    }

    private fun selectGradesForDetail(sortedGrades: List<GradeItem>): List<GradeItem> {
        if (sortedGrades.size <= MAX_DETAILED_GRADES) return sortedGrades
        val selectedIndices = linkedSetOf<Int>()
        // 1. 保留全部不及格/挂科课程
        sortedGrades.forEachIndexed { index, item ->
            if (isFailing(item) && selectedIndices.size < MAX_DETAILED_GRADES) {
                selectedIndices.add(index)
            }
        }
        // 2. 保留最近学期课程（sortedGrades 已按学期降序排列）
        for (index in sortedGrades.indices) {
            if (selectedIndices.size >= MAX_DETAILED_GRADES - 8) break
            selectedIndices.add(index)
        }
        // 3. 补充高绩点/高分代表课程
        val topIndices = sortedGrades.indices
            .filter { it !in selectedIndices }
            .sortedByDescending { idx ->
                val item = sortedGrades[idx]
                item.gpa?.takeIf { it.isFinite() } ?: (resolveNumericScore(item)?.div(20f) ?: 0f)
            }
        for (idx in topIndices) {
            if (selectedIndices.size >= MAX_DETAILED_GRADES) break
            selectedIndices.add(idx)
        }
        return selectedIndices.sorted().map { sortedGrades[it] }
    }

    /**
     * 严格基于传入列表计算只读学业汇总，避免模型自行心算产生误差。
     */
    fun computeSummary(
        grades: List<GradeItem>,
        filterLabel: String = "全部"
    ): GradeAnalysisSummary {
        var totalCredits = 0.0
        var gpaCreditSum = 0.0
        var gpaWeightedSum = 0.0
        var gpaCourseCount = 0
        var numericCreditSum = 0.0
        var numericWeightedSum = 0.0
        var numericCourseCount = 0
        var failingCount = 0
        val semesterKeys = LinkedHashSet<String>()
        val creditsByType = linkedMapOf<String, Double>()

        for (item in grades) {
            val semKey = item.semesterKey.trim().ifEmpty {
                listOfNotNull(
                    item.academicYear?.trim()?.takeIf { it.isNotEmpty() },
                    item.semester?.trim()?.takeIf { it.isNotEmpty() }
                ).joinToString("-")
            }
            if (semKey.isNotEmpty()) {
                semesterKeys.add(semKey)
            }

            if (isFailing(item)) {
                failingCount++
            }

            val credit = item.credit?.takeIf { it.isFinite() && it > 0f }?.toDouble() ?: continue
            totalCredits += credit

            val typeLabel = sanitizeField(item.courseType) ?: "未分类"
            creditsByType[typeLabel] = (creditsByType[typeLabel] ?: 0.0) + credit

            val gpa = item.gpa?.takeIf { it.isFinite() && it > 0f }?.toDouble()
            if (gpa != null) {
                gpaCreditSum += credit
                gpaWeightedSum += credit * gpa
                gpaCourseCount++
            }

            val numeric = resolveNumericScore(item)?.toDouble()
            if (numeric != null) {
                numericCreditSum += credit
                numericWeightedSum += credit * numeric
                numericCourseCount++
            }
        }

        return GradeAnalysisSummary(
            filterLabel = filterLabel,
            courseCount = grades.size,
            semesterCount = semesterKeys.size,
            totalCredits = totalCredits.toFloat(),
            gpaCourseCount = gpaCourseCount,
            weightedGpa = if (gpaCreditSum > 0.0) (gpaWeightedSum / gpaCreditSum).toFloat() else null,
            numericCourseCount = numericCourseCount,
            weightedNumericScore = if (numericCreditSum > 0.0) {
                (numericWeightedSum / numericCreditSum).toFloat()
            } else {
                null
            },
            failingCount = failingCount,
            creditByCourseType = creditsByType.mapValues { (_, v) -> v.toFloat() }
        )
    }

    private fun formatGradeLine(item: GradeItem): String {
        val name = sanitizeField(item.courseName) ?: "未命名课程"
        val semester = formatSemesterLabel(item)
        val creditText = item.credit?.takeIf { it.isFinite() && it >= 0f }
            ?.let { "学分:${formatCompactFloat(it)}" }
            ?: "学分:未知"
        val scoreText = formatScoreText(item)
        val gpaText = item.gpa?.takeIf { it.isFinite() && it > 0f }
            ?.let { "绩点:${formatDecimal(it.toDouble(), 2)}" }
            ?: "绩点:无"
        val typeText = sanitizeField(item.courseType)?.let { "性质:$it" } ?: "性质:未标注"
        val failTag = if (isFailing(item)) " | 状态:不及格" else ""

        return buildString {
            append(name)
            if (semester != null) append(" | 学期:$semester")
            append(" | $creditText")
            append(" | 成绩:$scoreText")
            append(" | $gpaText")
            append(" | $typeText")
            append(failTag)
        }
    }

    private fun formatScoreText(item: GradeItem): String {
        val numeric = item.scoreNumeric?.takeIf { it.isFinite() }
        val rawScore = sanitizeField(item.score)
        return when {
            numeric != null && rawScore != null && rawScore != formatCompactFloat(numeric) ->
                "${formatCompactFloat(numeric)}($rawScore)"
            numeric != null -> formatCompactFloat(numeric)
            rawScore != null -> rawScore
            else -> "未知"
        }
    }

    private fun formatSemesterLabel(item: GradeItem): String? {
        val year = sanitizeField(item.academicYear)
        val sem = sanitizeField(item.semester)
        return when {
            year != null && sem != null -> {
                if (sem.all { it.isDigit() }) "$year 第${sem}学期" else "$year $sem"
            }
            year != null -> year
            else -> sanitizeField(item.semesterKey)
        }
    }

    private fun resolveNumericScore(item: GradeItem): Float? {
        val raw = item.scoreNumeric ?: item.score?.trim()?.toFloatOrNull()
        return raw?.takeIf { it.isFinite() && it >= 0f }
    }

    private fun isFailing(item: GradeItem): Boolean {
        val numeric = resolveNumericScore(item)
        return (numeric != null && numeric < 60f) ||
            (item.gpa != null && item.gpa.isFinite() && item.gpa == 0f) ||
            item.score?.trim() == "不及格"
    }

    private fun sanitizeField(raw: String?): String? =
        raw?.replace('\r', ' ')
            ?.replace('\n', ' ')
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    private fun formatCompactFloat(value: Float): String {
        val scaled = round(value * 100f).toInt()
        val sign = if (scaled < 0) "-" else ""
        val absScaled = abs(scaled)
        val intPart = absScaled / 100
        val frac = absScaled % 100
        return when {
            frac == 0 -> "$sign$intPart"
            frac % 10 == 0 -> "$sign$intPart.${frac / 10}"
            else -> "$sign$intPart.${frac.toString().padStart(2, '0')}"
        }
    }

    private fun formatDecimal(value: Double, decimals: Int = 2): String {
        val factor = when (decimals) {
            0 -> 1.0
            1 -> 10.0
            else -> 100.0
        }
        val rounded = round(value * factor).toLong()
        val sign = if (rounded < 0) "-" else ""
        val absRounded = abs(rounded)
        val factorLong = factor.toLong()
        val intPart = absRounded / factorLong
        val fracPart = absRounded % factorLong
        return if (decimals <= 0) {
            "$sign$intPart"
        } else {
            "$sign$intPart.${fracPart.toString().padStart(decimals, '0')}"
        }
    }
}
