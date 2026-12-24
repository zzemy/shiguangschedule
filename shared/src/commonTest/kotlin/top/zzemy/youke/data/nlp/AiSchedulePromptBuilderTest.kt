package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertTrue

class AiSchedulePromptBuilderTest {

    @Test
    fun schedulePromptContainsContextSchemaAndSectionTimes() {
        val today = LocalDate(2026, 12, 24)
        val semesterStart = LocalDate(2026, 9, 7)
        val prompt = AiSchedulePromptBuilder.buildScheduleSystemPrompt(
            today = today,
            currentWeek = 16,
            semesterStartDate = semesterStart
        )

        assertTrue(prompt.contains("2026-12-24"))
        assertTrue(prompt.contains("星期四"))
        assertTrue(prompt.contains("2026-09-07"))
        assertTrue(prompt.contains("第16周"))
        // 南邮作息关键节次
        assertTrue(prompt.contains("第1节 08:00-08:45"))
        assertTrue(prompt.contains("第6节 14:00-14:45"))
        assertTrue(prompt.contains("第10节 18:30-19:15"))
        // 严格 JSON 字段要求
        assertTrue(prompt.contains("\"events\""))
        assertTrue(prompt.contains("DAILY|EXAM|MAKEUP"))
        assertTrue(prompt.contains("YYYY-MM-DD"))
        assertTrue(prompt.contains("\"isAllDay\""))
        assertTrue(prompt.contains("\"startTime\""))
        assertTrue(prompt.contains("\"endTime\""))
        assertTrue(prompt.contains("\"location\""))
        assertTrue(prompt.contains("\"teacher\""))
        assertTrue(prompt.contains("\"detail\""))
        assertTrue(prompt.contains("\"weeks\""))
        // Few-shot 示例（按固定 today=2026-12-24、第16周、开学2026-09-07 换算）
        assertTrue(prompt.contains("示例 1"))
        assertTrue(prompt.contains("示例 2"))
        assertTrue(prompt.contains("示例 3"))
        assertTrue(prompt.contains("\"date\":\"2026-12-25\""))
        assertTrue(prompt.contains("\"date\":\"2026-12-30\""))
        assertTrue(prompt.contains("\"date\":\"2027-01-01\""))
    }

    @Test
    fun generalPromptIncludesContextAndTaskInstruction() {
        val prompt = AiSchedulePromptBuilder.buildGeneralSystemPrompt(
            today = LocalDate(2026, 12, 24),
            currentWeek = 16,
            semesterStartDate = null,
            taskInstruction = "根据成绩单统计必修课均分"
        )

        assertTrue(prompt.contains("2026-12-24"))
        assertTrue(prompt.contains("第16周"))
        assertTrue(prompt.contains("未设置"))
        assertTrue(prompt.contains("根据成绩单统计必修课均分"))
    }
}
