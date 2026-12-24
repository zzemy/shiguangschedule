package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.api.exam.GradeItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiGradeAnalysisPromptBuilderTest {

    @Test
    fun buildPromptPayload_includesCourseCreditScoreGpaTypeAndExcludesSensitiveFields() {
        val grades = listOf(
            GradeItem(
                courseName = "数据结构",
                credit = 4.0f,
                gpa = 4.2f,
                score = "92",
                scoreNumeric = 92f,
                scoreDetail = "考试 · 正常考试 · 学分绩点 16.8",
                courseType = "学科基础必修",
                teacher = "张老师",
                college = "计算机学院",
                courseCode = "B080010",
                academicYear = "2025-2026",
                semester = "2",
                semesterKey = "2025-2026-2"
            ),
            GradeItem(
                courseName = "大学英语(三)",
                credit = 2.0f,
                gpa = 3.0f,
                score = "78",
                scoreNumeric = 78f,
                courseType = "通识教育必修",
                academicYear = "2025-2026",
                semester = "1",
                semesterKey = "2025-2026-1"
            ),
            GradeItem(
                courseName = "创新实践",
                credit = 1.0f,
                gpa = null,
                score = "优秀",
                scoreNumeric = null,
                courseType = "实践环节",
                academicYear = "2025-2026",
                semester = "2",
                semesterKey = "2025-2026-2"
            )
        )

        val payload = AiGradeAnalysisPromptBuilder.buildPromptPayload(
            grades = grades,
            filterLabel = "全部"
        )

        assertTrue(payload.hasData)
        assertNull(payload.fallbackMessage)
        assertEquals(3, payload.summary.courseCount)
        assertEquals(2, payload.summary.semesterCount)
        assertEquals(7.0f, payload.summary.totalCredits)
        assertEquals(2, payload.summary.gpaCourseCount)
        // (4*4.2 + 2*3.0) / 6 = 22.8 / 6 = 3.80
        assertEquals(3.8f, payload.summary.weightedGpa!!, 0.001f)
        // (4*92 + 2*78) / 6 = 524 / 6 = 87.33
        assertEquals(87.33f, payload.summary.weightedNumericScore!!, 0.02f)
        assertEquals(0, payload.summary.failingCount)

        // System prompt 包含 5 个分析维度和防编造约束
        assertTrue(payload.systemPrompt.contains("总体表现"))
        assertTrue(payload.systemPrompt.contains("优势课程"))
        assertTrue(payload.systemPrompt.contains("薄弱课程"))
        assertTrue(payload.systemPrompt.contains("学分与课程结构提醒"))
        assertTrue(payload.systemPrompt.contains("可执行的改进建议"))
        assertTrue(payload.systemPrompt.contains("严禁编造"))

        // User prompt 包含课程/学分/成绩/绩点/课程性质及准确汇总
        val userPrompt = payload.userPrompt
        assertTrue(userPrompt.contains("数据结构"))
        assertTrue(userPrompt.contains("学分:4"))
        assertTrue(userPrompt.contains("成绩:92"))
        assertTrue(userPrompt.contains("绩点:4.20"))
        assertTrue(userPrompt.contains("性质:学科基础必修"))
        assertTrue(userPrompt.contains("创新实践"))
        assertTrue(userPrompt.contains("成绩:优秀"))
        assertTrue(userPrompt.contains("绩点:无"))
        assertTrue(userPrompt.contains("加权平均绩点：3.80"))

        // 严禁包含任何学号/姓名/账号/密钥/Cookie 等敏感内容
        assertFalse(userPrompt.contains("学号"))
        assertFalse(userPrompt.contains("姓名"))
        assertFalse(userPrompt.contains("账号"))
        assertFalse(userPrompt.contains("密码"))
        assertFalse(userPrompt.contains("sk-"))
        assertFalse(userPrompt.contains("张老师"))
        assertFalse(userPrompt.contains("B080010"))
    }

    @Test
    fun buildPromptPayload_handlesEmptyAndAbnormalGradesWithFallback() {
        val emptyPayload = AiGradeAnalysisPromptBuilder.buildPromptPayload(
            grades = emptyList(),
            filterLabel = "必修"
        )
        assertFalse(emptyPayload.hasData)
        assertEquals(AiGradeAnalysisPromptBuilder.EMPTY_DATA_FALLBACK, emptyPayload.fallbackMessage)
        assertTrue(emptyPayload.userPrompt.contains("暂无"))
        assertTrue(emptyPayload.userPrompt.contains("同步成绩"))
        assertFalse(emptyPayload.userPrompt.contains("NaN"))

        // 异常数据：缺失学分/绩点/成绩、NaN/负学分、挂科、换行符注入
        val abnormalGrades = listOf(
            GradeItem(
                courseName = "离散数学\n补充",
                credit = Float.NaN,
                gpa = Float.NaN,
                score = "不及格",
                scoreNumeric = null,
                courseType = null,
                semesterKey = ""
            ),
            GradeItem(
                courseName = "概率论",
                credit = 3.0f,
                gpa = 0f,
                score = "52",
                scoreNumeric = 52f,
                courseType = "学科基础必修",
                semesterKey = "2025-2026-1"
            ),
            GradeItem(
                courseName = "体育达标",
                credit = 0f,
                gpa = null,
                score = null,
                scoreNumeric = null,
                courseType = "  ",
                semesterKey = "2025-2026-1"
            )
        )

        val abnormalPayload = AiGradeAnalysisPromptBuilder.buildPromptPayload(abnormalGrades)
        assertTrue(abnormalPayload.hasData)
        assertEquals(3, abnormalPayload.summary.courseCount)
        assertEquals(2, abnormalPayload.summary.failingCount)
        assertNull(abnormalPayload.summary.weightedGpa)
        assertTrue(abnormalPayload.userPrompt.contains("加权平均绩点：暂无"))
        assertTrue(abnormalPayload.userPrompt.contains("不及格/挂科门数：2 门"))
        assertTrue(abnormalPayload.userPrompt.contains("离散数学 补充"))
        assertFalse(abnormalPayload.userPrompt.contains("NaN"))
        assertFalse(abnormalPayload.userPrompt.contains("null"))
        assertTrue(abnormalPayload.userPrompt.contains("绩点提示"))
    }

    @Test
    fun buildPromptPayload_capsVeryLongGradeListsAndShowsPartialSemesterHint() {
        val manyGrades = (1..70).map { idx ->
            GradeItem(
                courseName = "专业课程$idx",
                credit = 2.0f,
                gpa = if (idx == 68) 0f else 3.5f,
                score = if (idx == 68) "54" else "85",
                scoreNumeric = if (idx == 68) 54f else 85f,
                courseType = "必修",
                academicYear = "2025-2026",
                semester = "1",
                semesterKey = "2025-2026-1"
            )
        }

        val payload = AiGradeAnalysisPromptBuilder.buildPromptPayload(
            grades = manyGrades,
            filterLabel = "全部",
            missingSemesterLabels = listOf("2025-2026 第2学期")
        )
        assertTrue(payload.hasData)
        assertEquals(70, payload.summary.courseCount)
        assertEquals(1, payload.summary.failingCount)
        assertTrue(payload.userPrompt.contains("共 70 门课程"))
        assertTrue(payload.userPrompt.contains("代表性 ${AiGradeAnalysisPromptBuilder.MAX_DETAILED_GRADES} 门"))
        assertTrue(payload.userPrompt.contains("专业课程68"))
        assertTrue(payload.userPrompt.contains("2025-2026 第2学期"))
    }
}
