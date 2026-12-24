package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AiCourseChangeParsingTest {

    private fun localCourses(): List<CourseWithWeeks> {
        val gfx = Course(
            id = "c-gfx",
            courseTableId = "table-1",
            name = "计算机图形学",
            teacher = "张老师",
            position = "教4-415",
            day = 4,
            startSection = 3,
            endSection = 4,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 3,
            remark = null,
            credit = 3.0f
        )
        return listOf(
            CourseWithWeeks(
                course = gfx,
                weeks = listOf(15, 16, 17).map { CourseWeek(gfx.id, it) }
            )
        )
    }

    @Test
    fun extractsRescheduleCancelAddAndChangeLocationPatterns() {
        val courses = localCourses()

        val reschedule = AiCourseChangeExtractor.extract(
            "本周（16周）周四上午3-4节的《计算机图形学》课调整到下周（17周）周五下午10-11节，上课地点不变（教4－415）",
            courses
        ).single()
        assertEquals(CourseChangeAction.RESCHEDULE, reschedule.action)
        assertEquals("计算机图形学", reschedule.courseName)
        assertEquals(16, reschedule.fromWeek)
        assertEquals(4, reschedule.fromDay)
        assertEquals(3, reschedule.fromStartSection)
        assertEquals(4, reschedule.fromEndSection)
        assertEquals(17, reschedule.toWeek)
        assertEquals(5, reschedule.toDay)
        assertEquals(10, reschedule.toStartSection)
        assertEquals(11, reschedule.toEndSection)
        assertEquals("教4-415", reschedule.location)

        val cancel = AiCourseChangeExtractor.extract(
            "第17周周四3-4节计算机图形学停课",
            courses
        ).single()
        assertEquals(CourseChangeAction.CANCEL, cancel.action)
        assertEquals("计算机图形学", cancel.courseName)
        assertEquals(17, cancel.fromWeek)
        assertEquals(4, cancel.fromDay)
        assertEquals(3, cancel.fromStartSection)
        assertEquals(4, cancel.fromEndSection)

        val add = AiCourseChangeExtractor.extract(
            "第17周周五10-11节计算机图形学补课，教4-415",
            emptyList()
        ).single()
        assertEquals(CourseChangeAction.ADD, add.action)
        assertEquals("计算机图形学", add.courseName)
        assertEquals(17, add.toWeek)
        assertEquals(5, add.toDay)
        assertEquals(10, add.toStartSection)
        assertEquals(11, add.toEndSection)
        assertEquals("教4-415", add.location)

        val changeLoc = AiCourseChangeExtractor.extract(
            "第17周周五10-11节计算机图形学教室改到教2-101",
            courses
        ).single()
        assertEquals(CourseChangeAction.CHANGE_LOCATION, changeLoc.action)
        assertEquals("计算机图形学", changeLoc.courseName)
        assertEquals(17, changeLoc.fromWeek)
        assertEquals(5, changeLoc.fromDay)
        assertEquals(10, changeLoc.fromStartSection)
        assertEquals(11, changeLoc.fromEndSection)
        assertEquals("教2-101", changeLoc.location)
    }

    @Test
    fun parsesCourseChangesOnlyEnvelopeAndCombinedEnvelope() {
        val raw = """
            {
              "events": [],
              "courseChanges": [
                {
                  "action": "CANCEL",
                  "courseName": "《计算机图形学》",
                  "fromWeek": 17,
                  "fromDay": 4,
                  "fromStartSection": 3,
                  "fromEndSection": 4,
                  "toWeek": null,
                  "toDay": null,
                  "toStartSection": null,
                  "toEndSection": null,
                  "location": null,
                  "reason": "教师出差"
                }
              ]
            }
        """.trimIndent()

        val result = AiScheduleResponseParser.parseScheduleOrThrow(raw)
        assertTrue(result.events.isEmpty())
        assertEquals(1, result.courseChanges.size)
        val change = result.courseChanges.single()
        assertEquals(CourseChangeAction.CANCEL, change.action)
        assertEquals("计算机图形学", change.courseName)
        assertEquals(17, change.fromWeek)
        assertEquals("教师出差", change.reason)
    }

    @Test
    fun matchedRescheduleRemovesDuplicateMakeupButPreservesOtherEvents() {
        val today = LocalDate(2026, 12, 24)
        val semesterStart = LocalDate(2026, 9, 7)
        val input = "本周（16周）周四上午3-4节的《计算机图形学》课调整到下周（17周）周五下午10-11节，上课地点不变（教4－415）；下周三上午9点线代考试在教1-101"

        val rawParsed = AiParsedScheduleResult(
            events = listOf(
                AiParsedEvent(
                    type = SmartScheduleParser.TYPE_MAKEUP,
                    title = "计算机图形学调课",
                    date = LocalDate(2027, 1, 1),
                    isAllDay = false,
                    startTime = "18:30",
                    endTime = "20:05",
                    location = "教4-415",
                    teacher = null,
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
            ),
            courseChanges = emptyList()
        )

        val matchedRefined = AiSchedulePostProcessor.refineSchedule(
            parsed = rawParsed,
            inputText = input,
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 16,
            coursesWithWeeks = localCourses()
        )

        // 匹配到本地课程：生成 RESCHEDULE 变更，并去掉重复的 MAKEUP，保留独立的 EXAM
        assertEquals(1, matchedRefined.courseChanges.size)
        assertEquals(CourseChangeAction.RESCHEDULE, matchedRefined.courseChanges.single().action)
        assertEquals(1, matchedRefined.events.size)
        assertEquals(SmartScheduleParser.TYPE_EXAM, matchedRefined.events.single().type)

        // 若本地课表无该课程：保留 MAKEUP 事件作为兜底，且预览标为不可应用
        val unmatchedRefined = AiSchedulePostProcessor.refineSchedule(
            parsed = rawParsed,
            inputText = input,
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 16,
            coursesWithWeeks = emptyList()
        )
        assertEquals(1, unmatchedRefined.courseChanges.size)
        assertTrue(unmatchedRefined.events.any { it.type == SmartScheduleParser.TYPE_MAKEUP })
        val previews = CourseChangePlanner.previewChanges(emptyList(), unmatchedRefined.courseChanges)
        assertFalse(previews.single().canApply)
    }

    @Test
    fun promptBuilderInjectsCoursesContextAndCourseChangeSchema() {
        val prompt = AiSchedulePromptBuilder.buildScheduleSystemPrompt(
            today = LocalDate(2026, 12, 24),
            currentWeek = 16,
            semesterStartDate = LocalDate(2026, 9, 7),
            courses = localCourses()
        )
        assertTrue(prompt.contains("\"courseChanges\""))
        assertTrue(prompt.contains("RESCHEDULE|CANCEL|ADD|CHANGE_LOCATION"))
        assertTrue(prompt.contains("计算机图形学"))
        assertTrue(prompt.contains("张老师"))
        assertTrue(prompt.contains("第3-4节"))
        assertTrue(prompt.contains("教4-415"))
    }
}
