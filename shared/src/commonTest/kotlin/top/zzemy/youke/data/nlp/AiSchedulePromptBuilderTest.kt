package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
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

    @Test
    fun assistantPromptContainsLocalCourseAndExamContextWithoutSensitiveFields() {
        val todayCourse = CourseWithWeeks(
            course = Course(
                id = "c-1",
                courseTableId = "t-1",
                name = "计算机网络",
                teacher = "王老师",
                position = "教3-201",
                day = 4,
                startSection = 3,
                endSection = 4,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 2,
                remark = null,
                credit = 3f
            ),
            weeks = listOf(CourseWeek("c-1", 16))
        )
        val exam = ScheduleEvent(
            id = "e-1",
            courseTableId = "t-1",
            title = "线性代数期末考",
            type = "EXAM",
            date = "2027-01-05",
            startTime = "09:00",
            endTime = "11:00",
            location = "教2-101"
        )
        val slots = listOf(
            TimeSlot(number = 3, startTime = "09:50", endTime = "10:35", timeTableId = "t-1"),
            TimeSlot(number = 4, startTime = "10:40", endTime = "11:25", timeTableId = "t-1")
        )

        val prompt = AiSchedulePromptBuilder.buildAssistantSystemPrompt(
            today = LocalDate(2026, 12, 24),
            currentWeek = 16,
            semesterStartDate = LocalDate(2026, 9, 7),
            courseTableName = "2026秋主课表",
            todayCourses = listOf(todayCourse),
            upcomingExams = listOf(exam),
            allCourses = listOf(todayCourse),
            timeSlots = slots
        )

        assertTrue(prompt.contains("2026-12-24"))
        assertTrue(prompt.contains("第16周"))
        assertTrue(prompt.contains("2026秋主课表"))
        assertTrue(prompt.contains("计算机网络"))
        assertTrue(prompt.contains("第3-4节 (09:50-11:25)"))
        assertTrue(prompt.contains("教3-201"))
        assertTrue(prompt.contains("王老师"))
        assertTrue(prompt.contains("线性代数期末考"))
        assertTrue(prompt.contains("2027-01-05 09:00-11:00"))
        assertTrue(prompt.contains("教2-101"))
        assertTrue(prompt.contains("\"intent\""))
        assertTrue(prompt.contains("EMPTY_CLASSROOM"))
        assertTrue(prompt.contains("\"emptyClassroomQuery\""))
        assertTrue(prompt.contains("\"reply\""))
        assertTrue(prompt.contains("\"events\""))
        assertTrue(prompt.contains("\"courseChanges\""))
        assertTrue(prompt.contains("18:30-20:05"))
        assertFalse(prompt.contains("学号："))
        assertFalse(prompt.contains("密码："))
        assertFalse(prompt.contains("sk-"))
    }
}
