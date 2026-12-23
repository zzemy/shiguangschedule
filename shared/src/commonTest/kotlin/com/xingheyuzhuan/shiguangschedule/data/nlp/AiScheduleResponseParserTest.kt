package com.xingheyuzhuan.shiguangschedule.data.nlp

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiScheduleResponseParserTest {

    @Test
    fun parsesMultipleMixedEventsFromEnvelope() {
        val raw = """
            {
              "events": [
                {
                  "type": "DAILY",
                  "title": "提交计网实验报告",
                  "date": "2026-12-25",
                  "isAllDay": false,
                  "startTime": "20:00",
                  "endTime": null,
                  "location": null,
                  "teacher": null,
                  "detail": "20:00前提交",
                  "weeks": null
                },
                {
                  "type": "EXAM",
                  "title": "线性代数期末考试",
                  "date": "2027-01-05",
                  "isAllDay": false,
                  "startTime": "09:00",
                  "endTime": "11:00",
                  "location": "教2-101",
                  "teacher": "张老师",
                  "detail": "座位号 18",
                  "weeks": null
                },
                {
                  "type": "MAKEUP",
                  "title": "高数补课",
                  "date": "2026-12-30",
                  "isAllDay": false,
                  "startTime": "14:00",
                  "endTime": "15:35",
                  "location": "教3-206",
                  "teacher": "李老师",
                  "detail": "第8-10周",
                  "weeks": [8, 9, 10]
                }
              ]
            }
        """.trimIndent()

        val events = AiScheduleResponseParser.parse(raw).getOrThrow()
        assertEquals(3, events.size)

        assertEquals("DAILY", events[0].type)
        assertEquals(LocalDate(2026, 12, 25), events[0].date)
        assertFalse(events[0].isAllDay)
        assertEquals("20:00", events[0].startTime)
        assertNull(events[0].endTime)

        assertEquals("EXAM", events[1].type)
        assertEquals("教2-101", events[1].location)
        assertEquals("张老师", events[1].teacher)
        assertEquals("座位号 18", events[1].detail)

        assertEquals("MAKEUP", events[2].type)
        assertEquals(listOf(8, 9, 10), events[2].weeks)
    }

    @Test
    fun supportsSingleObjectAndTopLevelArray() {
        val singleObj = """
            {"type":"exam","title":"数据库测验","date":"2026-12-28","isAllDay":false,"startTime":"8:30","endTime":"10:00"}
        """.trimIndent()
        val singleEvents = AiScheduleResponseParser.parse(singleObj).getOrThrow()
        assertEquals(1, singleEvents.size)
        assertEquals("EXAM", singleEvents[0].type)
        assertEquals("08:30", singleEvents[0].startTime)
        assertEquals("10:00", singleEvents[0].endTime)

        val topArray = """
            [
              {"title":"班会","date":"2026-12-26","isAllDay":true},
              {"type":"makeup","title":"物理实验","date":"2026-12-27","startTime":"14:00","endTime":"16:00"}
            ]
        """.trimIndent()
        val arrayEvents = AiScheduleResponseParser.parse(topArray).getOrThrow()
        assertEquals(2, arrayEvents.size)
        assertTrue(arrayEvents[0].isAllDay)
        assertEquals("MAKEUP", arrayEvents[1].type)
    }

    @Test
    fun stripsThinkBlocksCodeFencesAndSurroundingExplanation() {
        val raw = """
            <think>
            用户提到了明天的补课，需要解析为 {"ignored": true}
            </think>
            好的，解析结果如下：
            ```json
            {
              "events": [
                {
                  "type": "MAKEUP",
                  "title": "概率论补课",
                  "date": "2026-12-25",
                  "isAllDay": false,
                  "startTime": "14:00",
                  "endTime": "15:35",
                  "location": "教3-201",
                  "teacher": "null",
                  "detail": ""
                }
              ]
            }
            ```
            以上为识别结果。
        """.trimIndent()

        val events = AiScheduleResponseParser.parse(raw).getOrThrow()
        assertEquals(1, events.size)
        assertEquals("概率论补课", events[0].title)
        assertNull(events[0].teacher)
        assertNull(events[0].detail)
    }

    @Test
    fun normalizesUnknownTypeAndAllDayAndInvalidTimes() {
        val raw = """
            {
              "events": [
                {
                  "type": "OTHER_UNKNOWN",
                  "title": "全天活动",
                  "date": "2026-12-25",
                  "isAllDay": true,
                  "startTime": "09:00",
                  "endTime": "12:00"
                },
                {
                  "type": "DAILY",
                  "title": "非法时间修正",
                  "date": "2026-12-26",
                  "isAllDay": false,
                  "startTime": "25:99",
                  "endTime": "10:00"
                },
                {
                  "type": "DAILY",
                  "title": "结束早于开始",
                  "date": "2026-12-27",
                  "isAllDay": false,
                  "startTime": "16:00",
                  "endTime": "14:00"
                }
              ]
            }
        """.trimIndent()

        val events = AiScheduleResponseParser.parse(raw).getOrThrow()
        assertEquals(3, events.size)

        assertEquals("DAILY", events[0].type)
        assertTrue(events[0].isAllDay)
        assertNull(events[0].startTime)
        assertNull(events[0].endTime)

        // 非法 startTime 会回退为全天事件且清空起止时间
        assertTrue(events[1].isAllDay)
        assertNull(events[1].startTime)
        assertNull(events[1].endTime)

        // 结束时间 <= 开始时间，仅清空 endTime
        assertFalse(events[2].isAllDay)
        assertEquals("16:00", events[2].startTime)
        assertNull(events[2].endTime)
    }

    @Test
    fun dropsItemsWithInvalidDateOrBlankTitle() {
        val raw = """
            {
              "events": [
                {"title": "   ", "date": "2026-12-25"},
                {"title": "缺少日期"},
                {"title": "非ISO格式日期", "date": "2026/12/25"},
                {"title": "不合法月日", "date": "2026-02-30"},
                {"title": "有效事件", "date": "2026-12-25", "isAllDay": true}
              ]
            }
        """.trimIndent()

        val events = AiScheduleResponseParser.parse(raw).getOrThrow()
        assertEquals(1, events.size)
        assertEquals("有效事件", events[0].title)
    }

    @Test
    fun failsOnEmptyOrNonJsonOrNoValidEvents() {
        assertTrue(AiScheduleResponseParser.parse("").isFailure)
        assertTrue(AiScheduleResponseParser.parse("这不是JSON格式").isFailure)
        assertTrue(AiScheduleResponseParser.parse("""{"events": [{"title": "broken"}""").isFailure)
        assertTrue(AiScheduleResponseParser.parse("""{"events": []}""").isFailure)
        assertTrue(
            AiScheduleResponseParser.parse(
                """{"events": [{"title": "无有效日期", "date": "明天"}]}"""
            ).isFailure
        )
    }

    @Test
    fun sanitizesAndCapsWeeksArray() {
        val rawWeeks = (1..40).joinToString(",")
        val raw = """
            {
              "events": [
                {
                  "type": "MAKEUP",
                  "title": "实验补课",
                  "date": "2026-12-25",
                  "isAllDay": false,
                  "startTime": "14:00",
                  "endTime": "15:35",
                  "weeks": [0, -1, 99, $rawWeeks, 5]
                }
              ]
            }
        """.trimIndent()

        val events = AiScheduleResponseParser.parse(raw).getOrThrow()
        assertEquals(1, events.size)
        val weeks = events[0].weeks!!
        assertEquals(30, weeks.size)
        assertEquals((1..30).toList(), weeks)
    }
}
