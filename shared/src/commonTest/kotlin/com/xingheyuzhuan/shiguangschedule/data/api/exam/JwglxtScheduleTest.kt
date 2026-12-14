package com.xingheyuzhuan.shiguangschedule.data.api.exam

import com.xingheyuzhuan.shiguangschedule.ui.exam.layoutJwglxtScheduleWeek
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JwglxtScheduleTest {

    @Test
    fun parseJcSections_parsesRangesAndSingleValues() {
        assertEquals(1 to 2, JwglxtClient.parseJcSections("1-2节"))
        assertEquals(3 to 4, JwglxtClient.parseJcSections("3-4节"))
        assertEquals(5 to 5, JwglxtClient.parseJcSections("5节"))
        assertEquals(9 to 11, JwglxtClient.parseJcSections("9－11节"))
        assertEquals(7 to 8, JwglxtClient.parseJcSections("7-8"))
        assertEquals(6 to 6, JwglxtClient.parseJcSections("6"))

        assertNull(JwglxtClient.parseJcSections(""))
        assertNull(JwglxtClient.parseJcSections("   "))
        assertNull(JwglxtClient.parseJcSections("0节"))
        assertNull(JwglxtClient.parseJcSections("无节次"))
    }

    @Test
    fun parseZcdWeeks_parsesNormalOddEvenSingleAndMultiSegments() {
        assertEquals((1..18).toSet(), JwglxtClient.parseZcdWeeks("1-18周"))
        assertEquals((4..18).toSet(), JwglxtClient.parseZcdWeeks("4-18周"))
        assertEquals(setOf(1, 3, 5, 7, 9, 11, 13, 15, 17), JwglxtClient.parseZcdWeeks("1-17周(单)"))
        assertEquals(setOf(2, 4, 6, 8, 10, 12, 14, 16), JwglxtClient.parseZcdWeeks("2-16周(双)"))
        assertEquals(setOf(2, 4, 6, 8), JwglxtClient.parseZcdWeeks("1-9周（双）"))
        assertEquals(setOf(5), JwglxtClient.parseZcdWeeks("5周"))

        // 逗号与分号分隔的多段合并
        assertEquals(
            (1..8).toSet() + (10..16).toSet(),
            JwglxtClient.parseZcdWeeks("1-8周,10-16周")
        )
        assertEquals(
            setOf(1, 3, 5, 7, 10, 12, 14, 18),
            JwglxtClient.parseZcdWeeks("1-7周(单);10-14周(双)，18周")
        )
        assertTrue(JwglxtClient.parseZcdWeeks("").isEmpty())
    }

    @Test
    fun parseScheduleJson_parsesXsxxAndKbList() {
        val mockJson = """
            {
              "xsxx": {
                "BJMC": "B250607",
                "XNMC": "2026-2027",
                "XH": "B24150524",
                "XM": "郑昊",
                "XQM": "3",
                "XNM": "2026",
                "ZYMC": "数据科学与大数据技术",
                "KCMS": 14,
                "NJDM_ID": "2025"
              },
              "kbList": [
                {
                  "kcmc": "大数据分析",
                  "cdmc": "教3－313",
                  "xm": "张老师",
                  "xqj": "1",
                  "jc": "1-2节",
                  "zcd": "1-18周",
                  "kch": "B080101",
                  "jxbmc": "B250607-01",
                  "xqmc": "仙林",
                  "xf": "3.0"
                },
                {
                  "kcmc": "Python程序设计",
                  "cdmc": "学科楼B-201",
                  "xm": "李老师",
                  "xqj": "3",
                  "jc": "5节",
                  "zcd": "1-17周(单)",
                  "kch": "B080102",
                  "jxbmc": "B250607-02",
                  "xqmc": "仙林",
                  "xf": "2.5"
                },
                {
                  "kcmc": "操作系统实验",
                  "cdmc": "基础实验楼402",
                  "xm": "王老师",
                  "xqj": "5",
                  "jc": "3-4节",
                  "zcd": "1-8周,10-16周",
                  "kch": "B080103",
                  "jxbmc": "B250607-03",
                  "xqmc": "仙林",
                  "xf": "1.0"
                }
              ],
              "sjkList": [],
              "xqjmcMap": {}
            }
        """.trimIndent()

        val client = JwglxtClient()
        val schedule = client.parseScheduleJson(mockJson, queryXnm = "2026", queryXqm = "3")

        assertEquals("郑昊", schedule.studentName)
        assertEquals("数据科学与大数据技术", schedule.major)
        assertEquals("B250607", schedule.className)
        assertEquals(14, schedule.courseCount)
        assertEquals("2026", schedule.xnm)
        assertEquals("3", schedule.xqm)
        assertEquals(3, schedule.entries.size)

        val first = schedule.entries[0]
        assertEquals("大数据分析", first.courseName)
        assertEquals("张老师", first.teacher)
        assertEquals("教3－313", first.classroom)
        assertEquals("仙林", first.campus)
        assertEquals(1, first.weekday)
        assertEquals(1, first.startSection)
        assertEquals(2, first.endSection)
        assertEquals((1..18).toSet(), first.weeks)
        assertEquals("1-18周", first.weekText)
        assertEquals("B080101", first.courseCode)
        assertEquals("B250607-01", first.className)
        assertEquals("3.0", first.credit)

        val second = schedule.entries[1]
        assertEquals("Python程序设计", second.courseName)
        assertEquals(3, second.weekday)
        assertEquals(5, second.startSection)
        assertEquals(5, second.endSection)
        assertEquals(setOf(1, 3, 5, 7, 9, 11, 13, 15, 17), second.weeks)

        val third = schedule.entries[2]
        assertEquals("操作系统实验", third.courseName)
        assertEquals((1..8).toSet() + (10..16).toSet(), third.weeks)
    }

    @Test
    fun parseScheduleJson_throwsExamSyncExceptionOnInvalidJson() {
        val client = JwglxtClient()
        assertFailsWith<ExamSyncException> {
            client.parseScheduleJson("not-json", queryXnm = "2026", queryXqm = "3")
        }
    }

    @Test
    fun layoutJwglxtScheduleWeek_filtersActiveWeekAndPlacesOverlapsSideBySide() {
        val entryA = JwglxtScheduleEntry(
            courseName = "课程A",
            weekday = 1,
            startSection = 1,
            endSection = 2,
            weeks = setOf(1, 2, 3),
            weekText = "1-3周"
        )
        val entryB = JwglxtScheduleEntry(
            courseName = "课程B",
            weekday = 1,
            startSection = 2,
            endSection = 4,
            weeks = setOf(2, 3),
            weekText = "2-3周"
        )
        val entryC = JwglxtScheduleEntry(
            courseName = "课程C",
            weekday = 1,
            startSection = 5,
            endSection = 6,
            weeks = setOf(1, 2),
            weekText = "1-2周"
        )
        val entryWeek4Only = JwglxtScheduleEntry(
            courseName = "仅第4周课程",
            weekday = 2,
            startSection = 1,
            endSection = 2,
            weeks = setOf(4),
            weekText = "4周"
        )

        val week2Placed = layoutJwglxtScheduleWeek(listOf(entryA, entryB, entryC, entryWeek4Only), week = 2)
        assertEquals(3, week2Placed.size)

        val placedA = week2Placed.first { it.entry.courseName == "课程A" }
        val placedB = week2Placed.first { it.entry.courseName == "课程B" }
        val placedC = week2Placed.first { it.entry.courseName == "课程C" }

        assertEquals(2, placedA.subColumnCount)
        assertEquals(2, placedB.subColumnCount)
        assertEquals(setOf(0, 1), setOf(placedA.subColumnIndex, placedB.subColumnIndex))

        assertEquals(1, placedC.subColumnCount)
        assertEquals(0, placedC.subColumnIndex)

        val week4Placed = layoutJwglxtScheduleWeek(listOf(entryA, entryB, entryC, entryWeek4Only), week = 4)
        assertEquals(listOf("仅第4周课程"), week4Placed.map { it.entry.courseName })
    }
}
