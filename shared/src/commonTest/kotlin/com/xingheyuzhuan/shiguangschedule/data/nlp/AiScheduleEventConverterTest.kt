package com.xingheyuzhuan.shiguangschedule.data.nlp

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiScheduleEventConverterTest {

    @Test
    fun convertsSingleParsedEventToScheduleEventWithoutWeeks() {
        val parsed = AiParsedEvent(
            type = SmartScheduleParser.TYPE_EXAM,
            title = "  线性代数期末考试  ",
            date = LocalDate(2027, 1, 5),
            isAllDay = false,
            startTime = "09:00",
            endTime = "11:00",
            location = "  教2-101  ",
            teacher = "  张老师  ",
            detail = "  座位号 18  ",
            weeks = null
        )

        var seq = 0
        val events = AiScheduleEventConverter.expandToScheduleEvents(
            parsedEvents = listOf(parsed),
            courseTableId = "table-1",
            semesterStartDate = LocalDate(2026, 9, 7),
            currentWeek = 16,
            today = LocalDate(2026, 12, 24),
            idGenerator = { "id-${++seq}" }
        )

        assertEquals(1, events.size)
        val event = events.single()
        assertEquals("id-2", event.id)
        assertEquals("table-1", event.courseTableId)
        assertEquals("EXAM", event.type)
        assertEquals("线性代数期末考试", event.title)
        assertEquals("2027-01-05", event.date)
        assertEquals("09:00", event.startTime)
        assertEquals("11:00", event.endTime)
        assertEquals("教2-101", event.location)
        assertEquals("张老师", event.teacher)
        assertEquals("座位号 18", event.detail)
        assertFalse(event.isCompleted)
    }

    @Test
    fun convertsAllDayEventClearingTimes() {
        val parsed = AiParsedEvent(
            type = SmartScheduleParser.TYPE_DAILY,
            title = "提交课程论文",
            date = LocalDate(2026, 12, 28),
            isAllDay = true,
            startTime = "08:00",
            endTime = "10:00",
            location = "   ",
            teacher = null,
            detail = null,
            weeks = null
        )

        val candidates = AiScheduleEventConverter.expandEvents(
            parsedEvents = listOf(parsed),
            semesterStartDate = null,
            currentWeek = null,
            today = LocalDate(2026, 12, 24),
            idGenerator = { "cid-1" }
        )
        assertEquals(1, candidates.size)
        assertTrue(candidates.first().isAllDay)
        assertNull(candidates.first().startTime)
        assertNull(candidates.first().endTime)
        assertNull(candidates.first().location)

        val events = AiScheduleEventConverter.toScheduleEvents(
            candidates = candidates,
            courseTableId = "table-2",
            idGenerator = { "eid-1" }
        )
        assertEquals(1, events.size)
        assertNull(events.first().startTime)
        assertNull(events.first().endTime)
        assertNull(events.first().location)
        assertFalse(events.first().isCompleted)
    }

    @Test
    fun expandsMultiWeeksUsingSemesterStartDateBySameWeekday() {
        // 第1周周一 = 2026-09-07; 2026-10-28 为星期三
        // 第8周周三 = 2026-09-07 + 7*7 + 2 = 2026-10-28
        // 第9周周三 = 2026-11-04
        // 第10周周三 = 2026-11-11
        val parsed = AiParsedEvent(
            type = SmartScheduleParser.TYPE_MAKEUP,
            title = "计网实验补课",
            date = LocalDate(2026, 10, 28),
            isAllDay = false,
            startTime = "14:00",
            endTime = "15:35",
            location = "实验楼302",
            teacher = "王老师",
            detail = "带实验报告",
            weeks = listOf(10, 8, 9, 8)
        )

        var seq = 0
        val events = AiScheduleEventConverter.expandToScheduleEvents(
            parsedEvents = listOf(parsed),
            courseTableId = "table-njupt",
            semesterStartDate = LocalDate(2026, 9, 7),
            currentWeek = null,
            today = LocalDate(2026, 12, 24),
            idGenerator = { "ev-${++seq}" }
        )

        assertEquals(3, events.size)
        assertEquals(listOf("2026-10-28", "2026-11-04", "2026-11-11"), events.map { it.date })
        events.forEach { event ->
            assertEquals(DayOfWeek.WEDNESDAY, LocalDate.parse(event.date).dayOfWeek)
            assertEquals("MAKEUP", event.type)
            assertEquals("计网实验补课", event.title)
            assertEquals("14:00", event.startTime)
            assertEquals("15:35", event.endTime)
            assertEquals("实验楼302", event.location)
            assertEquals("王老师", event.teacher)
            assertFalse(event.isCompleted)
        }
        assertEquals("带实验报告 · 第8周", events[0].detail)
        assertEquals("带实验报告 · 第9周", events[1].detail)
        assertEquals("带实验报告 · 第10周", events[2].detail)
    }

    @Test
    fun expandsMultiWeeksUsingCurrentWeekWhenSemesterStartDateIsMissing() {
        // today = 2026-12-24（星期四），currentWeek = 16
        // 第16周周一 = 2026-12-21
        // 目标星期五（2026-12-25）：第16周周五 = 2026-12-25，第17周周五 = 2027-01-01
        val parsed = AiParsedEvent(
            type = SmartScheduleParser.TYPE_MAKEUP,
            title = "高数习题课",
            date = LocalDate(2026, 12, 25),
            isAllDay = false,
            startTime = "18:30",
            endTime = "20:05",
            location = "教3-206",
            teacher = "李老师",
            detail = null,
            weeks = listOf(16, 17)
        )

        var seq = 0
        val events = AiScheduleEventConverter.expandToScheduleEvents(
            parsedEvents = listOf(parsed),
            courseTableId = "table-1",
            semesterStartDate = null,
            currentWeek = 16,
            today = LocalDate(2026, 12, 24),
            idGenerator = { "ev-${++seq}" }
        )

        assertEquals(2, events.size)
        assertEquals("2026-12-25", events[0].date)
        assertEquals("第16周", events[0].detail)
        assertEquals("2027-01-01", events[1].date)
        assertEquals("第17周", events[1].detail)
    }

    @Test
    fun keepsOriginalDateWithWeeksNoteWhenWeekCalculationFails() {
        val parsed = AiParsedEvent(
            type = SmartScheduleParser.TYPE_MAKEUP,
            title = "大物补课",
            date = LocalDate(2026, 12, 30),
            isAllDay = false,
            startTime = "14:00",
            endTime = "15:35",
            location = "教1-101",
            teacher = "赵老师",
            detail = "带教材",
            weeks = listOf(8, 10, 12)
        )

        var seq = 0
        val events = AiScheduleEventConverter.expandToScheduleEvents(
            parsedEvents = listOf(parsed),
            courseTableId = "table-1",
            semesterStartDate = null,
            currentWeek = null,
            today = LocalDate(2026, 12, 24),
            idGenerator = { "ev-${++seq}" }
        )

        assertEquals(1, events.size)
        val event = events.single()
        assertEquals("2026-12-30", event.date)
        val detail = event.detail.orEmpty()
        assertTrue(detail.contains("带教材"))
        assertTrue(detail.contains("第8、10、12周"))
    }

    @Test
    fun avoidsDuplicatingWeekLabelWhenDetailAlreadyContainsIt() {
        val parsed = AiParsedEvent(
            type = SmartScheduleParser.TYPE_DAILY,
            title = "实验室值日",
            date = LocalDate(2026, 10, 28),
            isAllDay = true,
            startTime = null,
            endTime = null,
            location = null,
            teacher = null,
            detail = "第8周轮值",
            weeks = listOf(8)
        )

        val candidates = AiScheduleEventConverter.expandEvents(
            parsedEvents = listOf(parsed),
            semesterStartDate = LocalDate(2026, 9, 7),
            currentWeek = null,
            today = LocalDate(2026, 12, 24),
            idGenerator = { "cid" }
        )

        assertEquals(1, candidates.size)
        assertEquals("第8周轮值", candidates.single().detail)
        assertEquals("第8周", candidates.single().weekLabel)
    }
}
