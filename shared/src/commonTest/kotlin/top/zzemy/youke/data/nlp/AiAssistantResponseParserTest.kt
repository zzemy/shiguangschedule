package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AiAssistantResponseParserTest {

    @Test
    fun parsesReplyEventsAndCourseChangesWithThinkAndFences() {
        val raw = """
            <think>分析用户的调课通知和考试安排...</think>
            ```json
            {
              "reply": "已识别到《计算机图形学》调课通知及 1 条考试安排，请确认后应用。",
              "events": [
                {
                  "type": "EXAM",
                  "title": "操作系统期末考",
                  "date": "2027-01-06",
                  "isAllDay": false,
                  "startTime": "09:00",
                  "endTime": "11:00",
                  "location": "教2-201",
                  "teacher": null,
                  "detail": "闭卷",
                  "weeks": null
                }
              ],
              "courseChanges": [
                {
                  "action": "RESCHEDULE",
                  "courseName": "计算机图形学",
                  "fromWeek": 16,
                  "fromDay": 4,
                  "fromStartSection": 3,
                  "fromEndSection": 4,
                  "toWeek": 17,
                  "toDay": 5,
                  "toStartSection": 10,
                  "toEndSection": 11,
                  "location": "教4－415",
                  "reason": "因公差调整"
                }
              ]
            }
            ```
        """.trimIndent()

        val parsed = AiAssistantResponseParser.parse(raw).getOrThrow()
        assertEquals("已识别到《计算机图形学》调课通知及 1 条考试安排，请确认后应用。", parsed.reply)
        assertEquals(1, parsed.events.size)
        assertEquals("EXAM", parsed.events.single().type)
        assertEquals(LocalDate(2027, 1, 6), parsed.events.single().date)
        assertEquals(1, parsed.courseChanges.size)
        val change = parsed.courseChanges.single()
        assertEquals(CourseChangeAction.RESCHEDULE, change.action)
        assertEquals("计算机图形学", change.courseName)
        assertEquals("教4-415", change.location)
    }

    @Test
    fun toleratesEmptyArraysAndMissingOptionalFields() {
        val withEmptyArrays = """
            {
              "reply": "今天第16周周四共有1门课：计算机图形学（第3-4节，教4-415）。",
              "events": [],
              "courseChanges": []
            }
        """.trimIndent()
        val parsedEmpty = AiAssistantResponseParser.parseOrThrow(withEmptyArrays)
        assertTrue(parsedEmpty.reply.contains("计算机图形学"))
        assertTrue(parsedEmpty.events.isEmpty())
        assertTrue(parsedEmpty.courseChanges.isEmpty())

        val missingOptionalKeys = """
            {
              "reply": "未来30天暂无已导入的考试安排。"
            }
        """.trimIndent()
        val parsedMissing = AiAssistantResponseParser.parseOrThrow(missingOptionalKeys)
        assertEquals("未来30天暂无已导入的考试安排。", parsedMissing.reply)
        assertTrue(parsedMissing.events.isEmpty())
        assertTrue(parsedMissing.courseChanges.isEmpty())
    }

    @Test
    fun providesFallbackReplyWhenReplyOmittedButChangesExist() {
        val raw = """
            {
              "courseChanges": [
                {
                  "action": "CANCEL",
                  "courseName": "高等数学",
                  "fromWeek": 16,
                  "fromDay": 4,
                  "fromStartSection": 1,
                  "fromEndSection": 2
                }
              ]
            }
        """.trimIndent()

        val parsed = AiAssistantResponseParser.parseOrThrow(raw)
        assertTrue(parsed.reply.isNotBlank())
        assertEquals(1, parsed.courseChanges.size)
        assertEquals(CourseChangeAction.CANCEL, parsed.courseChanges.single().action)
    }

    @Test
    fun throwsChineseErrorsOnInvalidJsonOrMissingReply() {
        val invalidJson = assertFailsWith<AiScheduleParseException> {
            AiAssistantResponseParser.parseOrThrow("{not valid json")
        }
        assertTrue(invalidJson.message!!.contains("JSON"))

        val noJson = assertFailsWith<AiScheduleParseException> {
            AiAssistantResponseParser.parseOrThrow("直接输出了一段非JSON纯文本")
        }
        assertTrue(noJson.message!!.contains("JSON"))

        val emptyObj = assertFailsWith<AiScheduleParseException> {
            AiAssistantResponseParser.parseOrThrow("""{"events":[],"courseChanges":[]}""")
        }
        assertTrue(emptyObj.message!!.contains("reply"))

        val badEvents = assertFailsWith<AiScheduleParseException> {
            AiAssistantResponseParser.parseOrThrow("""{"reply":"ok","events":"bad"}""")
        }
        assertTrue(badEvents.message!!.contains("events"))
    }

    @Test
    fun refineAssistantHandlesNoticeAndDoesNotFalseTriggerOnQuestion() {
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
            colorInt = 1,
            remark = null,
            credit = 3f
        )
        val courses = listOf(
            CourseWithWeeks(gfx, listOf(16, 17).map { CourseWeek(gfx.id, it) })
        )
        val today = LocalDate(2026, 12, 24)
        val semesterStart = LocalDate(2026, 9, 7)

        val questionInput = "第16周周四3-4节计算机图形学停课了吗？"
        val questionParsed = AiAssistantParsedResponse(
            reply = "第16周周四3-4节计算机图形学目前正常上课。",
            events = emptyList(),
            courseChanges = emptyList()
        )
        val refinedQuestion = AiSchedulePostProcessor.refineAssistant(
            parsed = questionParsed,
            inputText = questionInput,
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 16,
            coursesWithWeeks = courses
        )
        assertEquals(questionParsed.reply, refinedQuestion.reply)
        assertTrue(refinedQuestion.events.isEmpty())
        assertTrue(refinedQuestion.courseChanges.isEmpty())

        val noticeInput = "本周（16周）周四上午3-4节的《计算机图形学》课调整到下周（17周）周五下午10-11节，地点不变（教4－415）"
        val noticeParsed = AiAssistantParsedResponse(
            reply = "已识别到《计算机图形学》调课通知。",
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
                )
            ),
            courseChanges = emptyList()
        )
        val refinedNotice = AiSchedulePostProcessor.refineAssistant(
            parsed = noticeParsed,
            inputText = noticeInput,
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 16,
            coursesWithWeeks = courses
        )
        assertEquals("已识别到《计算机图形学》调课通知。", refinedNotice.reply)
        assertEquals(1, refinedNotice.courseChanges.size)
        assertEquals(CourseChangeAction.RESCHEDULE, refinedNotice.courseChanges.single().action)
        assertTrue(refinedNotice.events.isEmpty())
    }

    @Test
    fun parsesEmptyClassroomIntentAndParamsWhilePreservingBackwardCompatibility() {
        val raw = """
            {
              "intent": "EMPTY_CLASSROOM",
              "reply": "正在为你查询仙林校区明天第3-4节空教室。",
              "emptyClassroomQuery": {
                "date": "2026-12-25",
                "week": 16,
                "weekday": 5,
                "period": "MORNING",
                "startSection": 3,
                "endSection": 4,
                "campus": "仙林",
                "building": "教4",
                "minSeats": 60,
                "onlyBorrowable": true
              },
              "events": [],
              "courseChanges": []
            }
        """.trimIndent()

        val parsed = AiAssistantResponseParser.parseOrThrow(raw)
        assertEquals(AiAssistantIntent.EMPTY_CLASSROOM, parsed.intent)
        assertEquals("正在为你查询仙林校区明天第3-4节空教室。", parsed.reply)
        val params = parsed.emptyClassroomParams!!
        assertEquals(LocalDate(2026, 12, 25), params.date)
        assertEquals(16, params.week)
        assertEquals(5, params.weekday)
        assertEquals(ClassroomDayPeriod.MORNING, params.period)
        assertEquals(3, params.startSection)
        assertEquals(4, params.endSection)
        assertEquals("仙林", params.campus)
        assertEquals("教4", params.building)
        assertEquals(60, params.minSeats)
        assertEquals(true, params.onlyBorrowable)
        assertTrue(parsed.events.isEmpty())
        assertTrue(parsed.courseChanges.isEmpty())
    }

    @Test
    fun refineAssistantFallsBackToEmptyClassroomIntentWithoutGeneratingScheduleProposals() {
        val today = LocalDate(2026, 12, 24)
        val semesterStart = LocalDate(2026, 9, 7)
        val parsed = AiAssistantParsedResponse(
            intent = AiAssistantIntent.CHAT,
            reply = "我试试帮你查一下。",
            events = emptyList(),
            courseChanges = emptyList()
        )
        val refined = AiSchedulePostProcessor.refineAssistant(
            parsed = parsed,
            inputText = "明天 3-4 节仙林有空教室吗",
            today = today,
            semesterStartDate = semesterStart,
            currentWeek = 16,
            coursesWithWeeks = emptyList()
        )
        assertEquals(AiAssistantIntent.EMPTY_CLASSROOM, refined.intent)
        assertTrue(refined.events.isEmpty())
        assertTrue(refined.courseChanges.isEmpty())
    }
}
