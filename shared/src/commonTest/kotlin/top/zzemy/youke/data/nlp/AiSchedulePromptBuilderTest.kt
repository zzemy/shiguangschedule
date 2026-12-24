package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.ui.ai.buildAssistantContextSummary
import top.zzemy.youke.ui.ai.formatTodaySummaryText
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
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
        // 南邮作息关键节次（1-12 节标准作息，无第 13 节）
        assertTrue(prompt.contains("第1节 08:00-08:45"))
        assertTrue(prompt.contains("第6节 13:45-14:30"))
        assertTrue(prompt.contains("第7节 14:35-15:20"))
        assertTrue(prompt.contains("第8节 15:35-16:20"))
        assertTrue(prompt.contains("第9节 16:25-17:10"))
        assertTrue(prompt.contains("第10节 18:30-19:15"))
        assertTrue(prompt.contains("第11节 19:25-20:10"))
        assertTrue(prompt.contains("第12节 20:20-21:05"))
        assertFalse(prompt.contains("第13节"))
        assertTrue(prompt.contains("\"startTime\":\"13:45\",\"endTime\":\"15:20\""))
        assertTrue(prompt.contains("\"startTime\":\"18:30\",\"endTime\":\"20:10\""))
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
        assertTrue(prompt.contains("示例 4"))
        assertTrue(prompt.contains("示例 5"))
        assertTrue(prompt.contains("EXAM_CHANGE"))
        assertTrue(prompt.contains("\"date\":\"2026-12-25\""))
        assertTrue(prompt.contains("\"date\":\"2026-12-30\""))
        assertTrue(prompt.contains("\"date\":\"2027-01-01\""))
        assertTrue(prompt.contains("C语言阶段考试"))
        assertTrue(prompt.contains("第17周"))
        assertTrue(prompt.contains("weeks 必须填 null"))
    }

    @Test
    fun promptsShowWeek18ForNextWednesdayWhenTodayIsDec24Week17() {
        val today = LocalDate(2026, 12, 24)
        val schedulePrompt = AiSchedulePromptBuilder.buildScheduleSystemPrompt(
            today = today,
            currentWeek = 17,
            semesterStartDate = LocalDate(2026, 8, 31)
        )
        assertTrue(schedulePrompt.contains("2026-12-30（第18周）"))
        assertTrue(schedulePrompt.contains("\"date\":\"2026-12-30\""))
        assertTrue(schedulePrompt.contains("\"weeks\":null"))

        val assistantPrompt = AiSchedulePromptBuilder.buildAssistantSystemPrompt(
            today = today,
            currentWeek = 17,
            semesterStartDate = LocalDate(2026, 8, 31)
        )
        assertTrue(assistantPrompt.contains("2026-12-30（第18周）"))
        assertTrue(assistantPrompt.contains("\"date\":\"2026-12-30\""))
        assertTrue(assistantPrompt.contains("\"weeks\":null"))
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
        assertTrue(prompt.contains("18:30-20:10"))
        assertTrue(prompt.contains("C语言阶段考试"))
        assertTrue(prompt.contains("\"date\":\"2026-12-30\""))
        assertTrue(prompt.contains("weeks 必须填 null"))
        assertTrue(prompt.contains("严禁重复、照抄或复述上一条 assistant 的回答原文"))
        assertTrue(prompt.contains("今天常规课表里没有 Python 课程"))
        assertFalse(prompt.contains("学号："))
        assertFalse(prompt.contains("密码："))
        assertFalse(prompt.contains("sk-"))
    }

    @Test
    fun assistantPromptIncludesTodayEventsDeduplicatesPseudoCoursesAndCountsMakeupInSummary() {
        val slots = listOf(
            TimeSlot(number = 1, startTime = "08:00", endTime = "08:45", timeTableId = "t-1"),
            TimeSlot(number = 2, startTime = "08:50", endTime = "09:35", timeTableId = "t-1"),
            TimeSlot(number = 3, startTime = "09:50", endTime = "10:35", timeTableId = "t-1"),
            TimeSlot(number = 4, startTime = "10:40", endTime = "11:25", timeTableId = "t-1"),
            TimeSlot(number = 6, startTime = "13:45", endTime = "14:30", timeTableId = "t-1"),
            TimeSlot(number = 7, startTime = "14:35", endTime = "15:20", timeTableId = "t-1"),
            TimeSlot(number = 8, startTime = "15:35", endTime = "16:20", timeTableId = "t-1"),
            TimeSlot(number = 9, startTime = "16:25", endTime = "17:10", timeTableId = "t-1"),
            TimeSlot(number = 10, startTime = "18:30", endTime = "19:15", timeTableId = "t-1"),
            TimeSlot(number = 11, startTime = "19:25", endTime = "20:10", timeTableId = "t-1")
        )
        val regularCourses = listOf(
            "线性代数与解析几何" to (1 to 2),
            "计算机图形学（双语）" to (3 to 4),
            "计算机问题求解" to (6 to 7),
            "概率论与数理统计" to (8 to 9)
        ).mapIndexed { idx, (name, sections) ->
            CourseWithWeeks(
                course = Course(
                    id = "c-$idx",
                    courseTableId = "t-1",
                    name = name,
                    teacher = "教师$idx",
                    position = "教2-10$idx",
                    day = 4,
                    startSection = sections.first,
                    endSection = sections.second,
                    isCustomTime = false,
                    customStartTime = null,
                    customEndTime = null,
                    colorInt = idx
                ),
                weeks = listOf(CourseWeek("c-$idx", 17))
            )
        }
        val makeupEvent = ScheduleEvent(
            id = "ev-makeup-1",
            courseTableId = "t-1",
            title = "Python 实验课",
            type = "MAKEUP",
            date = "2026-12-24",
            startTime = "18:30",
            endTime = "20:10",
            location = "计算机学科楼108",
            detail = "带笔记本电脑"
        )
        val dailyEvent = ScheduleEvent(
            id = "ev-daily-1",
            courseTableId = "t-1",
            title = "提交实验报告",
            type = "DAILY",
            date = "2026-12-24",
            startTime = null,
            endTime = null,
            location = null
        )

        val prompt = AiSchedulePromptBuilder.buildAssistantSystemPrompt(
            today = LocalDate(2026, 12, 24),
            currentWeek = 17,
            semesterStartDate = LocalDate(2026, 9, 7),
            courseTableName = "大二上课表",
            todayCourses = regularCourses,
            upcomingExams = emptyList(),
            allCourses = regularCourses,
            timeSlots = slots,
            todayEvents = listOf(makeupEvent, dailyEvent)
        )

        assertTrue(prompt.contains("合并今日事件"))
        assertTrue(prompt.contains("[补课] Python 实验课"))
        assertTrue(prompt.contains("18:30-20:10 (第10-11节)"))
        assertTrue(prompt.contains("计算机学科楼108"))
        assertTrue(prompt.contains("带笔记本电脑"))
        assertTrue(prompt.contains("[日程] 提交实验报告"))
        assertTrue(prompt.contains("冲突"))

        // 4 门常规课 + 1 条补课事件 => 摘要计入 5 节课且标明含 1 节补课
        val summary = buildAssistantContextSummary(
            tableName = "大二上课表",
            currentWeek = 17,
            todayCourses = regularCourses,
            todayEvents = listOf(makeupEvent),
            timeSlots = slots,
            upcomingExamsCount = 0
        )
        assertEquals(5, summary.todayCourseCount)
        assertEquals(1, summary.todayMakeupCount)
        assertEquals("今日 5 节课（含 1 节补课）", formatTodaySummaryText(summary))

        // 若今日课程已包含对应伪课程（同 id 或 [补课] 伪课程），不应重复计算或列出两遍
        val pseudoCourse = CourseWithWeeks(
            course = Course(
                id = "ev-makeup-1",
                courseTableId = "t-1",
                name = "[补课] Python 实验课",
                teacher = "",
                position = "计算机学科楼108",
                day = 4,
                startSection = 10,
                endSection = 11,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 0
            ),
            weeks = listOf(CourseWeek("ev-makeup-1", 17))
        )
        val deduped = AiSchedulePromptBuilder.deduplicateTodayEvents(
            todayCourses = regularCourses + pseudoCourse,
            todayEvents = listOf(makeupEvent, dailyEvent),
            timeSlots = slots
        )
        assertEquals(listOf(dailyEvent), deduped)
    }

    @Test
    fun assistantPromptReflectsNoTableNoSemesterHolidayLastWeekAndCrossYearWithoutFabrication() {
        val noTablePrompt = AiSchedulePromptBuilder.buildAssistantSystemPrompt(
            today = LocalDate(2026, 12, 24),
            currentWeek = null,
            semesterStartDate = null,
            courseTableName = null,
            hasCourseTable = false
        )
        assertTrue(noTablePrompt.contains("未配置课表"))
        assertTrue(noTablePrompt.contains("切勿编造") || noTablePrompt.contains("严禁编造"))

        val noSemesterPrompt = AiSchedulePromptBuilder.buildAssistantSystemPrompt(
            today = LocalDate(2026, 12, 24),
            currentWeek = null,
            semesterStartDate = null,
            courseTableName = "我的课表",
            hasCourseTable = true
        )
        assertTrue(noSemesterPrompt.contains("未设置开学日期"))

        val holidayPrompt = AiSchedulePromptBuilder.buildAssistantSystemPrompt(
            today = LocalDate(2026, 12, 24),
            currentWeek = 17,
            semesterStartDate = LocalDate(2026, 8, 31),
            courseTableName = "我的课表",
            hasCourseTable = true,
            isHoliday = true,
            semesterTotalWeeks = 17
        )
        assertTrue(holidayPrompt.contains("是（假期）"))
        assertTrue(holidayPrompt.contains("今日为假期"))
        assertTrue(holidayPrompt.contains("第17周（单周，本学期最后一周"))

        // 跨年周次 2026-12-28 (周一) -> 下周三 2027-01-06
        val crossYearPrompt = AiSchedulePromptBuilder.buildAssistantSystemPrompt(
            today = LocalDate(2026, 12, 28),
            currentWeek = 18,
            semesterStartDate = LocalDate(2026, 8, 31),
            courseTableName = "我的课表",
            semesterTotalWeeks = 20
        )
        assertTrue(crossYearPrompt.contains("第18周（双周"))
        assertTrue(crossYearPrompt.contains("2027-01-06"))
        assertFalse(crossYearPrompt.contains("sk-"))
        assertFalse(crossYearPrompt.contains("JSESSIONID"))
    }
}
