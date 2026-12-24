package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiSchedulePostProcessorTest {

    @Test
    fun refinesRealCourseAdjustmentNoticeAndDropsFabricatedHomework() {
        val today = LocalDate(2026, 12, 24)
        val input = """
            @所有人 同学们下午好，因公差安排，本周（16周）周四上午3-4节的《计算机图形学》课调整到下周（17周）周五下午10-11节，上课地点不变（教4－415），请同学们相互转告一下，感谢各位同学，谢谢！
            另外，请同学们专家完成作业2，并与小组成员讨论着手课程大作业[抱拳][抱拳][抱拳]
        """.trimIndent()

        val wrongModelEvents = listOf(
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_MAKEUP,
                title = "计算机图形学课程调整",
                date = today,
                isAllDay = false,
                startTime = "10:00",
                endTime = "11:00",
                location = "教4-415",
                teacher = null,
                detail = null,
                weeks = null
            ),
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_DAILY,
                title = "完成作业2",
                date = today,
                isAllDay = true,
                startTime = null,
                endTime = null,
                location = null,
                teacher = null,
                detail = null,
                weeks = null
            ),
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_DAILY,
                title = "讨论课程大作业",
                date = today,
                isAllDay = true,
                startTime = null,
                endTime = null,
                location = null,
                teacher = null,
                detail = null,
                weeks = null
            )
        )

        val refined = AiSchedulePostProcessor.refine(
            events = wrongModelEvents,
            inputText = input,
            today = today,
            semesterStartDate = null,
            currentWeek = 17
        )

        assertEquals(1, refined.size)
        val event = refined.single()
        assertEquals(SmartScheduleParser.TYPE_MAKEUP, event.type)
        assertEquals("计算机图形学调课", event.title)
        assertEquals(LocalDate(2026, 12, 25), event.date)
        assertFalse(event.isAllDay)
        assertEquals("18:30", event.startTime)
        assertEquals("20:05", event.endTime)
        assertEquals("教4-415", event.location)
        assertEquals("原第16周周四上午3-4节调至第17周周五下午10-11节", event.detail)
        assertNull(event.weeks)
    }

    @Test
    fun dropsAllFabricatedTodayAllDayEventsForPureUndatedHomeworkNotice() {
        val today = LocalDate(2026, 12, 24)
        val input = "请大家完成作业2并讨论大作业"
        val fabricated = listOf(
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_DAILY,
                title = "完成作业2",
                date = today,
                isAllDay = true,
                startTime = null,
                endTime = null,
                location = null,
                teacher = null,
                detail = null
            ),
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_DAILY,
                title = "讨论大作业",
                date = today,
                isAllDay = true,
                startTime = null,
                endTime = null,
                location = null,
                teacher = null,
                detail = null
            )
        )

        val refined = AiSchedulePostProcessor.refine(
            events = fabricated,
            inputText = input,
            today = today,
            semesterStartDate = null,
            currentWeek = 16
        )

        assertTrue(refined.isEmpty())
    }

    @Test
    fun keepsValidDatedEventsWithoutFalsePositiveRemoval() {
        val today = LocalDate(2026, 12, 24)
        val tomorrow = LocalDate(2026, 12, 25)
        val input = "明天 20:00 交实验报告；明天交作业2"
        val modelEvents = listOf(
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_DAILY,
                title = "交实验报告",
                date = tomorrow,
                isAllDay = false,
                startTime = "20:00",
                endTime = null,
                location = null,
                teacher = null,
                detail = null
            ),
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_DAILY,
                title = "交作业2",
                date = today,
                isAllDay = true,
                startTime = null,
                endTime = null,
                location = null,
                teacher = null,
                detail = null
            )
        )

        val refined = AiSchedulePostProcessor.refine(
            events = modelEvents,
            inputText = input,
            today = today,
            semesterStartDate = null,
            currentWeek = 16
        )

        assertEquals(2, refined.size)
        assertEquals("交实验报告", refined[0].title)
        assertEquals(tomorrow, refined[0].date)
        assertEquals("20:00", refined[0].startTime)
        assertEquals("交作业2", refined[1].title)
    }

    @Test
    fun normalizesFullwidthDashesInLocation() {
        val today = LocalDate(2026, 12, 24)
        val input = "明天下午2点在教4－415开班会"
        val modelEvents = listOf(
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_DAILY,
                title = "班会",
                date = LocalDate(2026, 12, 25),
                isAllDay = false,
                startTime = "14:00",
                endTime = null,
                location = "教4－415",
                teacher = null,
                detail = null
            )
        )

        val refined = AiSchedulePostProcessor.refine(
            events = modelEvents,
            inputText = input,
            today = today,
            semesterStartDate = null,
            currentWeek = 16
        )

        assertEquals(1, refined.size)
        assertEquals("教4-415", refined.single().location)
    }

    @Test
    fun resolvesWeek16ToWeek17AndSections10To11AndPreservesUnrelatedEvents() {
        val today = LocalDate(2026, 12, 24)
        val semesterStart = LocalDate(2026, 9, 7)
        val input = "原定第16周周四上午3-4节《操作系统》调到第17周周五10-11节，地点：教2－301；下周三上午9点线代考试在教1-101"
        val modelEvents = listOf(
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_MAKEUP,
                title = "操作系统调课",
                date = today,
                isAllDay = false,
                startTime = "09:50",
                endTime = "11:25",
                location = "教2－301",
                teacher = "王老师",
                detail = null
            ),
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_EXAM,
                title = "线代考试",
                date = LocalDate(2026, 12, 30),
                isAllDay = false,
                startTime = "09:00",
                endTime = null,
                location = "教1-101",
                teacher = null,
                detail = null
            )
        )

        val refined = AiSchedulePostProcessor.refine(
            events = modelEvents,
            inputText = input,
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 16
        )

        assertEquals(2, refined.size)
        val makeup = refined[0]
        assertEquals(SmartScheduleParser.TYPE_MAKEUP, makeup.type)
        assertEquals("操作系统调课", makeup.title)
        assertEquals(LocalDate(2027, 1, 1), makeup.date)
        assertEquals("18:30", makeup.startTime)
        assertEquals("20:05", makeup.endTime)
        assertEquals("教2-301", makeup.location)
        assertEquals("王老师", makeup.teacher)
        assertEquals("原第16周周四上午3-4节调至第17周周五10-11节", makeup.detail)

        val exam = refined[1]
        assertEquals(SmartScheduleParser.TYPE_EXAM, exam.type)
        assertEquals("线代考试", exam.title)
        assertEquals(LocalDate(2026, 12, 30), exam.date)
    }

    @Test
    fun doesNotGuessWhenTargetWeekNumberIsOmitted() {
        val today = LocalDate(2026, 12, 24)
        val input = "本周周四上午3-4节的《计算机图形学》改到下周周五下午10-11节，地点教4－415"
        val modelEvents = listOf(
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_MAKEUP,
                title = "计算机图形学调课",
                date = LocalDate(2027, 1, 1),
                isAllDay = false,
                startTime = "18:30",
                endTime = "20:05",
                location = "教4－415",
                teacher = null,
                detail = "AI原解析"
            )
        )

        val refined = AiSchedulePostProcessor.refine(
            events = modelEvents,
            inputText = input,
            today = today,
            semesterStartDate = null,
            currentWeek = 16
        )

        assertEquals(1, refined.size)
        val event = refined.single()
        assertEquals(LocalDate(2027, 1, 1), event.date)
        assertEquals("18:30", event.startTime)
        assertEquals("20:05", event.endTime)
        assertEquals("教4-415", event.location)
        assertEquals("AI原解析", event.detail)
    }
}
