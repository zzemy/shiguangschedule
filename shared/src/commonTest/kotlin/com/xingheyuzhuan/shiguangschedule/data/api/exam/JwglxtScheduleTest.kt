package com.xingheyuzhuan.shiguangschedule.data.api.exam

import com.xingheyuzhuan.shiguangschedule.data.db.main.Course
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseWeek
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseWithWeeks
import com.xingheyuzhuan.shiguangschedule.ui.exam.computeCurrentSectionLinePosition
import com.xingheyuzhuan.shiguangschedule.ui.exam.countTodayWeekCourses
import com.xingheyuzhuan.shiguangschedule.ui.exam.findNextUpcomingCourse
import com.xingheyuzhuan.shiguangschedule.ui.exam.layoutJwglxtScheduleWeek
import com.xingheyuzhuan.shiguangschedule.ui.exam.planJwglxtScheduleImport
import com.xingheyuzhuan.shiguangschedule.ui.exam.summarizeScheduleForImport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
        assertEquals("B24150524", schedule.studentId)
        assertEquals("2025", schedule.grade)
        assertNull(schedule.college)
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
        assertTrue(placedA.hasConflict)
        assertTrue(placedB.hasConflict)

        assertEquals(1, placedC.subColumnCount)
        assertEquals(0, placedC.subColumnIndex)
        assertFalse(placedC.hasConflict)

        val week4Placed = layoutJwglxtScheduleWeek(listOf(entryA, entryB, entryC, entryWeek4Only), week = 4)
        assertEquals(listOf("仅第4周课程"), week4Placed.map { it.entry.courseName })
    }

    @Test
    fun scheduleEnhancementHelpers_countTodayAndFindNextUpcomingAndSectionLine() {
        val entries = listOf(
            JwglxtScheduleEntry(
                courseName = "高等数学",
                classroom = "教3-201",
                weekday = 2,
                startSection = 1,
                endSection = 2,
                weeks = setOf(1, 2, 3),
                weekText = "1-3周"
            ),
            JwglxtScheduleEntry(
                courseName = "数据结构",
                classroom = "教2-410",
                weekday = 2,
                startSection = 3,
                endSection = 4,
                weeks = setOf(2),
                weekText = "2周"
            ),
            JwglxtScheduleEntry(
                courseName = "大学物理",
                classroom = "教1-101",
                weekday = 2,
                startSection = 6,
                endSection = 7,
                weeks = setOf(4),
                weekText = "4周"
            )
        )

        assertEquals(2, countTodayWeekCourses(entries, currentWeek = 2, todayWeekday = 2))
        assertEquals(0, countTodayWeekCourses(entries, currentWeek = null, todayWeekday = 2))

        // 08:20 时第 1 节已开始（08:00），下一节应为第 3 节（09:50），距开始 90 分钟
        val next = findNextUpcomingCourse(
            entries = entries,
            currentWeek = 2,
            todayWeekday = 2,
            nowMinutes = 8 * 60 + 20
        )
        assertNotNull(next)
        assertEquals("数据结构", next.entry.courseName)
        assertEquals("09:50", next.startTimeText)
        assertEquals(90, next.minutesUntilStart)

        // 08:00-08:45 第 1 节中点应接近 0.5；非上课时间返回 null
        val midSection1 = computeCurrentSectionLinePosition(nowMinutes = 8 * 60 + 22, maxSection = 12)
        assertNotNull(midSection1)
        assertTrue(midSection1 in 0.45f..0.55f)
        assertNull(computeCurrentSectionLinePosition(nowMinutes = 23 * 60, maxSection = 12))
    }

    @Test
    fun planJwglxtScheduleImport_handlesInsertSkipUpdateAndWeeksMapping() {
        val existingUnchanged = CourseWithWeeks(
            course = Course(
                id = "c-unchanged",
                courseTableId = "table-1",
                name = "高等数学",
                teacher = "张老师",
                position = "教2-101",
                day = 1,
                startSection = 1,
                endSection = 2,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 3
            ),
            weeks = (1..16).map { CourseWeek("c-unchanged", it) }
        )
        val existingChangedRoom = CourseWithWeeks(
            course = Course(
                id = "c-changed",
                courseTableId = "table-1",
                name = "数据结构",
                teacher = "李老师",
                position = "教3-201",
                day = 3,
                startSection = 3,
                endSection = 4,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 5
            ),
            weeks = listOf(1, 3, 5, 7).map { CourseWeek("c-changed", it) }
        )

        val entries = listOf(
            // 与本地完全一致 -> 跳过
            JwglxtScheduleEntry(
                courseName = "高等数学",
                teacher = "张老师",
                classroom = "教2-101",
                weekday = 1,
                startSection = 1,
                endSection = 2,
                weeks = (1..16).toSet(),
                weekText = "1-16周"
            ),
            // 教室和周次均变化 -> 更新（保留原 ID 和 colorInt）
            JwglxtScheduleEntry(
                courseName = "数据结构",
                teacher = "李老师",
                classroom = "教4-305",
                weekday = 3,
                startSection = 3,
                endSection = 4,
                weeks = setOf(1, 3, 5, 7, 9, 11),
                weekText = "1-11周(单)"
            ),
            // 新课程（分段周次）-> 新增，且第 2 个时段复用同课程颜色
            JwglxtScheduleEntry(
                courseName = "操作系统",
                teacher = "王老师",
                classroom = "基础实验楼402",
                campus = "仙林",
                weekday = 5,
                startSection = 5,
                endSection = 6,
                weeks = (1..8).toSet() + (10..14).toSet(),
                weekText = "1-8周,10-14周",
                credit = "3.5"
            ),
            JwglxtScheduleEntry(
                courseName = "操作系统",
                teacher = "王老师",
                classroom = "教1-202",
                weekday = 2,
                startSection = 7,
                endSection = 8,
                weeks = (2..16 step 2).toSet(),
                weekText = "2-16周(双)"
            )
        )

        val summary = summarizeScheduleForImport(JwglxtSchedule(entries = entries))
        assertEquals(3, summary.courseCount)
        assertEquals(4, summary.slotCount)

        var seq = 0
        val plan = planJwglxtScheduleImport(
            entries = entries,
            existingCourses = listOf(existingUnchanged, existingChangedRoom),
            courseTableId = "table-1",
            idGenerator = { "new-${++seq}" }
        )

        assertEquals(1, plan.skippedCount)
        assertEquals(1, plan.updatedCount)
        assertEquals(2, plan.insertedCount)

        val updated = plan.toUpdate.single()
        assertEquals("c-changed", updated.course.id)
        assertEquals(5, updated.course.colorInt)
        assertEquals("教4-305", updated.course.position)
        assertEquals(listOf(1, 3, 5, 7, 9, 11), updated.weeks)

        val inserted1 = plan.toInsert[0]
        assertEquals("new-1", inserted1.course.id)
        assertEquals("操作系统", inserted1.course.name)
        assertEquals(5, inserted1.course.startSection)
        assertEquals(6, inserted1.course.endSection)
        assertEquals((1..8).toList() + (10..14).toList(), inserted1.weeks)
        assertEquals(3.5f, inserted1.course.credit)

        val inserted2 = plan.toInsert[1]
        assertEquals(inserted1.course.colorInt, inserted2.course.colorInt)
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16), inserted2.weeks)
    }
}
