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

    @Test
    fun explicitDateOverridesWrongWeeksAndClearsWeeksForOneOffExam() {
        val today = LocalDate(2026, 12, 24) // 第17周周四
        val semesterStart = LocalDate(2026, 8, 31) // 第17周周一 = 2026-12-21
        val input = "下周三（12月30日）12:00 到 13:15 地点：计算机学科楼204 座位号：50 c语言阶段考试"

        val wrongModelEvents = listOf(
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_EXAM,
                title = "C语言阶段考试",
                date = LocalDate(2026, 12, 23),
                isAllDay = false,
                startTime = "12:00",
                endTime = "13:15",
                location = "计算机学科楼204",
                teacher = null,
                detail = "座位号:50 · 第17周",
                weeks = listOf(17)
            )
        )

        val refined = AiSchedulePostProcessor.refine(
            events = wrongModelEvents,
            inputText = input,
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 17
        )

        assertEquals(1, refined.size)
        val event = refined.single()
        assertEquals(SmartScheduleParser.TYPE_EXAM, event.type)
        assertEquals(LocalDate(2026, 12, 30), event.date)
        assertNull(event.weeks)
        assertEquals("座位号:50", event.detail)

        val candidates = AiScheduleEventConverter.expandEvents(
            parsedEvents = refined,
            semesterStartDate = semesterStart,
            currentWeek = 17,
            today = today,
            idGenerator = { "cand-1" }
        )
        assertEquals(1, candidates.size)
        val candidate = candidates.single()
        assertEquals(LocalDate(2026, 12, 30), candidate.date)
        assertNull(candidate.weekLabel)
        assertEquals("座位号:50", candidate.detail)
        assertFalse(candidate.detail.orEmpty().contains("第17周"))
    }

    @Test
    fun followUpDateCorrectionAndRelativeNextWednesdayWorkWithoutWeeksOverwrite() {
        val today = LocalDate(2026, 12, 24) // 第17周周四
        val semesterStart = LocalDate(2026, 8, 31)

        // 用户在下一轮追问纠正“是12.30日”
        val correctionRefined = AiSchedulePostProcessor.refine(
            events = listOf(
                AiParsedEvent(
                    type = SmartScheduleParser.TYPE_EXAM,
                    title = "C语言阶段考试",
                    date = LocalDate(2026, 12, 23),
                    isAllDay = false,
                    startTime = "12:00",
                    endTime = "13:15",
                    location = "计算机学科楼204",
                    teacher = null,
                    detail = "座位号:50",
                    weeks = listOf(17)
                )
            ),
            inputText = "是12.30日",
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 17
        ).single()
        assertEquals(LocalDate(2026, 12, 30), correctionRefined.date)
        assertNull(correctionRefined.weeks)

        // 原文仅写“下周三”未写明确公历日期时，按今天周四 12-24 换算为 12-30，且一次性考试不填 weeks
        val relativeRefined = AiSchedulePostProcessor.refine(
            events = listOf(
                AiParsedEvent(
                    type = SmartScheduleParser.TYPE_EXAM,
                    title = "C语言阶段考试",
                    date = LocalDate(2026, 12, 23),
                    isAllDay = false,
                    startTime = "12:00",
                    endTime = "13:15",
                    location = "计算机学科楼204",
                    teacher = null,
                    detail = "座位号:50",
                    weeks = listOf(17)
                )
            ),
            inputText = "下周三 12:00到13:15 计算机学科楼204 座位号50 C语言阶段考试",
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 17
        ).single()
        assertEquals(LocalDate(2026, 12, 30), relativeRefined.date)
        assertNull(relativeRefined.weeks)
    }

    @Test
    fun multipleExplicitDatesMatchEachEventWithoutCorruptingUnrelatedEvents() {
        val today = LocalDate(2026, 12, 24)
        val input = "12月28日晚上8点前交计网实验报告；12月30日12:00到13:15在计算机学科楼204进行C语言阶段考试，座位号50"
        val modelEvents = listOf(
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_DAILY,
                title = "交计网实验报告",
                date = LocalDate(2026, 12, 28),
                isAllDay = false,
                startTime = "20:00",
                endTime = null,
                location = null,
                teacher = null,
                detail = null,
                weeks = null
            ),
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_EXAM,
                title = "C语言阶段考试",
                date = LocalDate(2026, 12, 23),
                isAllDay = false,
                startTime = "12:00",
                endTime = "13:15",
                location = "计算机学科楼204",
                teacher = null,
                detail = "座位号 50",
                weeks = listOf(17)
            )
        )

        val refined = AiSchedulePostProcessor.refine(
            events = modelEvents,
            inputText = input,
            today = today,
            semesterStartDate = null,
            currentWeek = 17
        )
        assertEquals(2, refined.size)
        assertEquals(LocalDate(2026, 12, 28), refined[0].date)
        assertNull(refined[0].weeks)
        assertEquals(LocalDate(2026, 12, 30), refined[1].date)
        assertNull(refined[1].weeks)
    }

    @Test
    fun preservesRecurringWeeksAndExpandsEveryWednesdayEvent() {
        val today = LocalDate(2026, 12, 24)
        val semesterStart = LocalDate(2026, 9, 7)
        val input = "第8-10周每周三 14:00-15:35 在实验楼302 计网实验补课"
        val modelEvents = listOf(
            AiParsedEvent(
                type = SmartScheduleParser.TYPE_MAKEUP,
                title = "计网实验补课",
                date = LocalDate(2026, 10, 28),
                isAllDay = false,
                startTime = "14:00",
                endTime = "15:35",
                location = "实验楼302",
                teacher = null,
                detail = null,
                weeks = listOf(8, 9, 10)
            )
        )

        val refined = AiSchedulePostProcessor.refine(
            events = modelEvents,
            inputText = input,
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 16
        )
        assertEquals(1, refined.size)
        assertEquals(listOf(8, 9, 10), refined.single().weeks)

        var seq = 0
        val expanded = AiScheduleEventConverter.expandEvents(
            parsedEvents = refined,
            semesterStartDate = semesterStart,
            currentWeek = 16,
            today = today,
            idGenerator = { "ev-${++seq}" }
        )
        assertEquals(3, expanded.size)
        assertEquals(
            listOf(LocalDate(2026, 10, 28), LocalDate(2026, 11, 4), LocalDate(2026, 11, 11)),
            expanded.map { it.date }
        )
        assertEquals(listOf("第8周", "第9周", "第10周"), expanded.map { it.weekLabel })
    }

    @Test
    fun convertsBogusExamChangeWithoutModificationVerbIntoNewExamEvent() {
        val today = LocalDate(2026, 12, 24)
        val semesterStart = LocalDate(2026, 8, 31)
        val input = "12月30日12:00到13:15 地点：计算机学科楼204 座位号：50 C语言阶段考试"

        // 模型误判为 EXAM_CHANGE 且填错日期为今天、events 为空
        val bogusAiResult = AiParsedScheduleResult(
            events = emptyList(),
            courseChanges = listOf(
                AiParsedCourseChange(
                    action = CourseChangeAction.EXAM_CHANGE,
                    courseName = "C语言阶段",
                    examCancel = false,
                    fromDate = "2026-12-24",
                    fromStartTime = "12:00",
                    fromEndTime = "13:15",
                    fromLocation = "计算机学科楼204",
                    reason = null
                )
            )
        )

        val refined = AiSchedulePostProcessor.refineSchedule(
            parsed = bogusAiResult,
            inputText = input,
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 17,
            coursesWithWeeks = emptyList(),
            existingExams = emptyList()
        )

        assertTrue(refined.courseChanges.isEmpty())
        assertEquals(1, refined.events.size)
        val event = refined.events.single()
        assertEquals(SmartScheduleParser.TYPE_EXAM, event.type)
        assertEquals("C语言阶段考试", event.title)
        assertEquals(LocalDate(2026, 12, 30), event.date)
        assertFalse(event.isAllDay)
        assertEquals("12:00", event.startTime)
        assertEquals("13:15", event.endTime)
        assertEquals("计算机学科楼204", event.location)
        assertNull(event.weeks)
        assertTrue(event.detail.orEmpty().contains("50"))
    }

    @Test
    fun dropsBogusExamChangeWithoutDuplicatingExistingEventAndCleansSeatFromTitle() {
        val today = LocalDate(2026, 12, 24)
        val input = "12月30日12:00到13:15 地点：计算机学科楼204 座位号：50 C语言阶段考试"
        val aiResult = AiParsedScheduleResult(
            events = listOf(
                AiParsedEvent(
                    type = SmartScheduleParser.TYPE_EXAM,
                    title = "C语言阶段考试 座位号：50",
                    date = today,
                    isAllDay = false,
                    startTime = "12:00",
                    endTime = "13:15",
                    location = "计算机学科楼204",
                    teacher = null,
                    detail = null,
                    weeks = listOf(17)
                )
            ),
            courseChanges = listOf(
                AiParsedCourseChange(
                    action = CourseChangeAction.EXAM_CHANGE,
                    courseName = "C语言阶段考试",
                    fromDate = "2026-12-30"
                )
            )
        )

        val refined = AiSchedulePostProcessor.refineSchedule(
            parsed = aiResult,
            inputText = input,
            today = today,
            semesterStartDate = null,
            currentWeek = 17,
            coursesWithWeeks = emptyList(),
            existingExams = emptyList()
        )

        assertTrue(refined.courseChanges.isEmpty())
        assertEquals(1, refined.events.size)
        val event = refined.events.single()
        assertEquals("C语言阶段考试", event.title)
        assertEquals(LocalDate(2026, 12, 30), event.date)
        assertNull(event.weeks)
        assertEquals("座位号：50", event.detail)
    }

    @Test
    fun unrelatedWordContainingGaiDoesNotTriggerExamChangeIntent() {
        val today = LocalDate(2026, 12, 24)
        val input = "12月30日 14:00-15:30 教1-101 课程改革专题考试"
        val aiResult = AiParsedScheduleResult(
            events = emptyList(),
            courseChanges = listOf(
                AiParsedCourseChange(
                    action = CourseChangeAction.EXAM_CHANGE,
                    courseName = "课程改革专题考试",
                    fromDate = "2026-12-30",
                    fromStartTime = "14:00",
                    fromEndTime = "15:30",
                    fromLocation = "教1-101"
                )
            )
        )

        val refined = AiSchedulePostProcessor.refineSchedule(
            parsed = aiResult,
            inputText = input,
            today = today,
            semesterStartDate = null,
            currentWeek = 17,
            coursesWithWeeks = emptyList(),
            existingExams = emptyList()
        )

        assertTrue(refined.courseChanges.isEmpty())
        assertEquals(1, refined.events.size)
        assertEquals("课程改革专题考试", refined.events.single().title)
        assertEquals(LocalDate(2026, 12, 30), refined.events.single().date)
    }

    @Test
    fun keepsRealExamChangeWhenModificationOrCancelKeywordPresent() {
        val today = LocalDate(2026, 12, 24)

        val modifyCases = listOf(
            "原定12月30日的C语言阶段考试改到1月2日上午9:00-11:00，地点教2-101",
            "C语言阶段考试改地点到教2-101",
            "把12月30日的C语言阶段考试取消"
        )
        for (input in modifyCases) {
            val aiResult = AiParsedScheduleResult(
                events = emptyList(),
                courseChanges = listOf(
                    AiParsedCourseChange(
                        action = CourseChangeAction.EXAM_CHANGE,
                        courseName = "C语言阶段考试",
                        examCancel = input.contains("取消"),
                        fromDate = "2026-12-30",
                        toDate = if (input.contains("1月2日")) "2027-01-02" else null,
                        location = if (input.contains("教2-101")) "教2-101" else null
                    )
                )
            )
            val refined = AiSchedulePostProcessor.refineSchedule(
                parsed = aiResult,
                inputText = input,
                today = today,
                semesterStartDate = null,
                currentWeek = 17,
                coursesWithWeeks = emptyList(),
                existingExams = emptyList()
            )
            assertEquals(1, refined.courseChanges.size, "Expected EXAM_CHANGE kept for: $input")
            assertEquals(CourseChangeAction.EXAM_CHANGE, refined.courseChanges.single().action)
            assertTrue(refined.events.isEmpty())

            val preview = CourseChangePlanner.previewChanges(
                coursesWithWeeks = emptyList(),
                changes = refined.courseChanges,
                existingExams = emptyList(),
                today = today
            ).single()
            assertFalse(preview.canApply)
        }
    }
}
