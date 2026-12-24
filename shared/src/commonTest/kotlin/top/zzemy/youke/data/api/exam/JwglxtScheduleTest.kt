package top.zzemy.youke.data.api.exam

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.model.DualColor
import top.zzemy.youke.data.model.ScheduleGridStyle
import top.zzemy.youke.data.model.schedule_style.BorderTypeProto
import top.zzemy.youke.data.model.schedule_style.CourseTextColorModeProto
import top.zzemy.youke.ui.exam.allocateJwglxtCourseColorIndices
import top.zzemy.youke.ui.exam.computeCurrentSectionLinePosition
import top.zzemy.youke.ui.exam.sectionTimeMinutes
import top.zzemy.youke.ui.exam.countTodayWeekCourses
import top.zzemy.youke.ui.exam.findNextUpcomingCourse
import top.zzemy.youke.ui.exam.isLegacyAutoScheduleRemark
import top.zzemy.youke.ui.exam.jwglxtCourseColorKey
import top.zzemy.youke.ui.exam.layoutJwglxtScheduleWeek
import top.zzemy.youke.ui.exam.planJwglxtScheduleImport
import top.zzemy.youke.ui.exam.resolveJwglxtCourseBlockStyle
import top.zzemy.youke.ui.exam.summarizeScheduleForImport
import top.zzemy.youke.ui.theme.CourseTextColorUtils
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

        // 08:00-08:45 第 1 节中点应接近 0.5；第 12 节 20:20-21:05 处于网格内；第 13 节及 21:05 后越界返回 null
        val midSection1 = computeCurrentSectionLinePosition(nowMinutes = 8 * 60 + 22, maxSection = 12)
        assertNotNull(midSection1)
        assertTrue(midSection1 in 0.45f..0.55f)
        assertEquals((13 * 60 + 45) to (14 * 60 + 30), sectionTimeMinutes(6))
        assertEquals((14 * 60 + 35) to (15 * 60 + 20), sectionTimeMinutes(7))
        assertEquals((15 * 60 + 35) to (16 * 60 + 20), sectionTimeMinutes(8))
        assertEquals((16 * 60 + 25) to (17 * 60 + 10), sectionTimeMinutes(9))
        assertEquals((19 * 60 + 25) to (20 * 60 + 10), sectionTimeMinutes(11))
        assertEquals((20 * 60 + 20) to (21 * 60 + 5), sectionTimeMinutes(12))
        assertNull(sectionTimeMinutes(13))
        val inSection12 = computeCurrentSectionLinePosition(nowMinutes = 20 * 60 + 40, maxSection = 12)
        assertNotNull(inSection12)
        assertTrue(inSection12 in 11.4f..11.5f)
        assertNull(computeCurrentSectionLinePosition(nowMinutes = 21 * 60 + 10, maxSection = 13))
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
        assertNull(inserted1.course.remark)
        assertNull(inserted2.course.remark)
    }

    @Test
    fun planJwglxtScheduleImport_omitsTeachingClassRemarkAndCleansLegacyRemarks() {
        val existingWithLegacyCampusAndCode = CourseWithWeeks(
            course = Course(
                id = "c-legacy-1",
                courseTableId = "table-1",
                name = "大学英语",
                teacher = "赵老师",
                position = "教2-201",
                day = 1,
                startSection = 1,
                endSection = 2,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 2,
                remark = "仙林 · (2026-2027-1)-LX1021F6S-LXY00006-1"
            ),
            weeks = (1..16).map { CourseWeek("c-legacy-1", it) }
        )
        val existingWithLegacyCodeOnly = CourseWithWeeks(
            course = Course(
                id = "c-legacy-2",
                courseTableId = "table-1",
                name = "线性代数",
                teacher = "钱老师",
                position = "教3-105",
                day = 2,
                startSection = 3,
                endSection = 4,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 4,
                remark = "(2026-2027-1)-MA1002-02"
            ),
            weeks = (1..16).map { CourseWeek("c-legacy-2", it) }
        )
        val existingWithUserRemarkUnchanged = CourseWithWeeks(
            course = Course(
                id = "c-user-skip",
                courseTableId = "table-1",
                name = "物理实验",
                teacher = "孙老师",
                position = "实验楼301",
                day = 4,
                startSection = 5,
                endSection = 6,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 1,
                remark = "记得穿实验服"
            ),
            weeks = (1..8).map { CourseWeek("c-user-skip", it) }
        )
        val existingWithUserRemarkUpdated = CourseWithWeeks(
            course = Course(
                id = "c-user-update",
                courseTableId = "table-1",
                name = "计算机网络",
                teacher = "周老师",
                position = "教1-101",
                day = 5,
                startSection = 7,
                endSection = 8,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 6,
                remark = "带笔记本电脑"
            ),
            weeks = (1..16).map { CourseWeek("c-user-update", it) }
        )

        val entries = listOf(
            // 教室/教师/周次完全一致，但带有旧自动备注 -> 触发更新并清空 remark
            JwglxtScheduleEntry(
                courseName = "大学英语",
                teacher = "赵老师",
                classroom = "教2-201",
                campus = "仙林",
                className = "(2026-2027-1)-LX1021F6S-LXY00006-1",
                weekday = 1,
                startSection = 1,
                endSection = 2,
                weeks = (1..16).toSet(),
                weekText = "1-16周"
            ),
            // 仅含教学班代码的旧备注 -> 触发更新并清空 remark
            JwglxtScheduleEntry(
                courseName = "线性代数",
                teacher = "钱老师",
                classroom = "教3-105",
                weekday = 2,
                startSection = 3,
                endSection = 4,
                weeks = (1..16).toSet(),
                weekText = "1-16周"
            ),
            // 用户手写备注且信息未变 -> 跳过并保留原备注
            JwglxtScheduleEntry(
                courseName = "物理实验",
                teacher = "孙老师",
                classroom = "实验楼301",
                campus = "仙林",
                className = "(2026-2027-1)-PH101-01",
                weekday = 4,
                startSection = 5,
                endSection = 6,
                weeks = (1..8).toSet(),
                weekText = "1-8周"
            ),
            // 用户手写备注且教室变化 -> 更新教室同时保留用户备注
            JwglxtScheduleEntry(
                courseName = "计算机网络",
                teacher = "周老师",
                classroom = "教2-408",
                campus = "仙林",
                className = "(2026-2027-1)-CS301-01",
                weekday = 5,
                startSection = 7,
                endSection = 8,
                weeks = (1..16).toSet(),
                weekText = "1-16周"
            ),
            // 新导入课程带 campus 与教学班代码 -> remark 必须为 null
            JwglxtScheduleEntry(
                courseName = "编译原理",
                teacher = "吴老师",
                classroom = "教4-102",
                campus = "仙林",
                className = "(2026-2027-1)-CS401-03",
                weekday = 3,
                startSection = 1,
                endSection = 2,
                weeks = (1..16).toSet(),
                weekText = "1-16周"
            )
        )

        var seq = 0
        val plan = planJwglxtScheduleImport(
            entries = entries,
            existingCourses = listOf(
                existingWithLegacyCampusAndCode,
                existingWithLegacyCodeOnly,
                existingWithUserRemarkUnchanged,
                existingWithUserRemarkUpdated
            ),
            courseTableId = "table-1",
            idGenerator = { "new-${++seq}" }
        )

        assertEquals(1, plan.skippedCount)
        assertEquals(3, plan.updatedCount)
        assertEquals(1, plan.insertedCount)

        val updatedById = plan.toUpdate.associateBy { it.course.id }
        assertNull(updatedById.getValue("c-legacy-1").course.remark)
        assertNull(updatedById.getValue("c-legacy-2").course.remark)
        assertEquals("带笔记本电脑", updatedById.getValue("c-user-update").course.remark)
        assertEquals("教2-408", updatedById.getValue("c-user-update").course.position)

        val inserted = plan.toInsert.single()
        assertEquals("编译原理", inserted.course.name)
        assertNull(inserted.course.remark)

        assertTrue(isLegacyAutoScheduleRemark("仙林 · (2026-2027-1)-LX1021F6S-LXY00006-1"))
        assertTrue(isLegacyAutoScheduleRemark("(2026-2027-1)-LX1021F6S-LXY00006-1"))
        assertFalse(isLegacyAutoScheduleRemark("记得穿实验服"))
    }

    @Test
    fun planJwglxtScheduleImport_assignsDistinctColorsWithoutHashCollisions() {
        val existingCourse = CourseWithWeeks(
            course = Course(
                id = "c-existing",
                courseTableId = "table-1",
                name = "已有课程",
                teacher = "张老师",
                position = "教1-101",
                day = 1,
                startSection = 1,
                endSection = 2,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 4
            ),
            weeks = (1..16).map { CourseWeek("c-existing", it) }
        )

        // 构造多门不同课程（包含多时段同课），确保在 12 色池内颜色互不重复
        val newCourseNames = listOf(
            "高等数学", "大学物理", "线性代数", "数据结构",
            "操作系统", "计算机网络", "编译原理", "数据库系统",
            "软件工程", "人工智能", "机器学习"
        )
        val entries = newCourseNames.mapIndexed { idx, name ->
            JwglxtScheduleEntry(
                courseName = name,
                teacher = "教师$idx",
                classroom = "教2-${101 + idx}",
                weekday = (idx % 5) + 1,
                startSection = ((idx / 5) * 2) + 1,
                endSection = ((idx / 5) * 2) + 2,
                weeks = (1..16).toSet(),
                weekText = "1-16周"
            )
        } + JwglxtScheduleEntry(
            courseName = "高等数学",
            teacher = "教师0",
            classroom = "教2-101",
            weekday = 5,
            startSection = 7,
            endSection = 8,
            weeks = (1..16).toSet(),
            weekText = "1-16周"
        )

        var seq = 0
        val plan = planJwglxtScheduleImport(
            entries = entries,
            existingCourses = listOf(existingCourse),
            courseTableId = "table-1",
            colorPoolSize = 12,
            idGenerator = { "new-${++seq}" }
        )

        assertEquals(12, plan.insertedCount)
        val colorsByName = plan.toInsert.associate { it.course.name to it.course.colorInt }
        // 已有课程颜色 4 未被新课程占用，11 门新课程 + 1 门已有课程共 12 色全不重复
        assertFalse(4 in colorsByName.values)
        assertEquals(11, colorsByName.values.distinct().size)
        assertTrue(colorsByName.values.all { it in 0 until 12 })

        // 同名多时段课程颜色相同
        val mathCourses = plan.toInsert.filter { it.course.name == "高等数学" }
        assertEquals(2, mathCourses.size)
        assertEquals(mathCourses[0].course.colorInt, mathCourses[1].course.colorInt)
    }

    @Test
    fun planJwglxtScheduleImport_writesCourseCodeAndBackfillsLegacyNullCourseWithoutDuplicates() {
        val legacyWithoutCode = CourseWithWeeks(
            course = Course(
                id = "c-legacy-no-code",
                courseTableId = "table-1",
                name = "大学英语",
                teacher = "张老师",
                position = "教2-101",
                day = 1,
                startSection = 1,
                endSection = 2,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 2,
                courseCode = null
            ),
            weeks = (1..16).map { CourseWeek("c-legacy-no-code", it) }
        )
        val existingWithSameCode = CourseWithWeeks(
            course = Course(
                id = "c-has-code",
                courseTableId = "table-1",
                name = "线性代数",
                teacher = "李老师",
                position = "教3-201",
                day = 2,
                startSection = 3,
                endSection = 4,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 4,
                courseCode = "MA1002"
            ),
            weeks = (1..16).map { CourseWeek("c-has-code", it) }
        )

        val entries = listOf(
            // 其它字段完全一致，仅旧课程 courseCode = null -> 应走更新补齐 courseCode 且不新建
            JwglxtScheduleEntry(
                courseName = "大学英语",
                teacher = "张老师",
                classroom = "教2-101",
                weekday = 1,
                startSection = 1,
                endSection = 2,
                weeks = (1..16).toSet(),
                weekText = "1-16周",
                courseCode = "  LX1021F6S  "
            ),
            // 已有相同 courseCode 且其余一致 -> 跳过
            JwglxtScheduleEntry(
                courseName = "线性代数",
                teacher = "李老师",
                classroom = "教3-201",
                weekday = 2,
                startSection = 3,
                endSection = 4,
                weeks = (1..16).toSet(),
                weekText = "1-16周",
                courseCode = "MA1002"
            ),
            // 新课程 -> 写入 trim 后的 courseCode
            JwglxtScheduleEntry(
                courseName = "数据结构",
                teacher = "王老师",
                classroom = "教4-105",
                weekday = 4,
                startSection = 5,
                endSection = 6,
                weeks = (1..16).toSet(),
                weekText = "1-16周",
                courseCode = " B080010 "
            )
        )

        var seq = 0
        val plan = planJwglxtScheduleImport(
            entries = entries,
            existingCourses = listOf(legacyWithoutCode, existingWithSameCode),
            courseTableId = "table-1",
            idGenerator = { "new-${++seq}" }
        )

        assertEquals(1, plan.skippedCount)
        assertEquals(1, plan.updatedCount)
        assertEquals(1, plan.insertedCount)

        val backfilled = plan.toUpdate.single()
        assertEquals("c-legacy-no-code", backfilled.course.id)
        assertEquals("LX1021F6S", backfilled.course.courseCode)

        val inserted = plan.toInsert.single()
        assertEquals("new-1", inserted.course.id)
        assertEquals("B080010", inserted.course.courseCode)
    }

    @Test
    fun parseScheduleJson_extractsCourseCodeFromAliasFields() {
        val mockJson = """
            {
              "kbList": [
                {
                  "kcmc": "课程1",
                  "xqj": "1",
                  "jc": "1-2节",
                  "zcd": "1-16周",
                  "kch_id": "ID1001"
                },
                {
                  "kcmc": "课程2",
                  "xqj": "2",
                  "jc": "1-2节",
                  "zcd": "1-16周",
                  "kcdm": "DM2002"
                },
                {
                  "kcmc": "课程3",
                  "xqj": "3",
                  "jc": "1-2节",
                  "zcd": "1-16周",
                  "kcbm": "BM3003"
                },
                {
                  "kcmc": "课程4",
                  "xqj": "4",
                  "jc": "1-2节",
                  "zcd": "1-16周",
                  "kcdh": "DH4004"
                },
                {
                  "kcmc": "课程5",
                  "xqj": "5",
                  "jc": "1-2节",
                  "zcd": "1-16周",
                  "kch": "  ",
                  "courseCode": "CC5005"
                }
              ]
            }
        """.trimIndent()

        val schedule = JwglxtClient().parseScheduleJson(mockJson)
        assertEquals(
            listOf("ID1001", "DM2002", "BM3003", "DH4004", "CC5005"),
            schedule.entries.map { it.courseCode }
        )
    }

    @Test
    fun allocateJwglxtCourseColorIndices_avoidsCollisionsAndReusesSameCourseColor() {
        val entries = (1..12).map { idx ->
            JwglxtScheduleEntry(
                courseName = "课程$idx",
                weekday = ((idx - 1) % 5) + 1,
                startSection = 1,
                endSection = 2,
                weeks = setOf(1),
                weekText = "1周",
                courseCode = "C${idx.toString().padStart(3, '0')}"
            )
        } + listOf(
            // 同课多时段：与第 1 门课程同 courseCode，应复用同色号
            JwglxtScheduleEntry(
                courseName = "课程1",
                weekday = 3,
                startSection = 3,
                endSection = 4,
                weeks = setOf(1),
                weekText = "1周",
                courseCode = " C001 "
            ),
            // 超出色盘大小后按最少使用次数循环分配，且缺省 courseCode 时回退课程名
            JwglxtScheduleEntry(
                courseName = "额外课程",
                weekday = 4,
                startSection = 5,
                endSection = 6,
                weeks = setOf(1),
                weekText = "1周",
                courseCode = null
            )
        )

        val map = allocateJwglxtCourseColorIndices(entries, poolSize = 12)
        val first12Indices = (1..12).map { idx -> map.getValue("C${idx.toString().padStart(3, '0')}") }
        assertEquals(12, first12Indices.distinct().size)
        assertEquals(first12Indices.first(), map[jwglxtCourseColorKey(entries[12])])
        assertEquals(0, map["额外课程"])
    }

    @Test
    fun resolveJwglxtCourseBlockStyle_appliesCustomPaletteAlphaCornerBorderAndTonalContrast() {
        val customPalette = listOf(
            DualColor(light = Color(0xFF42A5F5), dark = Color(0xFF1565C0)),
            DualColor(light = Color(0xFFFF7043), dark = Color(0xFFBF360C))
        )
        val style = ScheduleGridStyle(
            courseColorMaps = customPalette,
            courseBlockAlphaFloat = 0.5f,
            courseBlockCornerRadiusDp = 18f,
            borderType = BorderTypeProto.BORDER_TYPE_SOLID,
            courseTextColorMode = CourseTextColorModeProto.COURSE_TEXT_COLOR_TONAL,
            courseTextTintStrength = 0.8f,
            courseTextContrastRatio = 6.0f
        )

        val lightCell = Color(0xFFF7F2FA)
        val lightResolved = resolveJwglxtCourseBlockStyle(
            colorIndex = 1,
            gridStyle = style,
            isDarkTheme = false,
            cellBackground = lightCell,
            fallbackTextColor = Color.Black
        )
        assertEquals(customPalette[1].light, lightResolved.visuals.baseColor)
        assertEquals(customPalette[1].light.copy(alpha = 0.5f), lightResolved.visuals.blockColor)
        assertEquals(0.5f, lightResolved.visuals.borderAlpha)
        assertEquals(12f, lightResolved.visuals.cornerRadiusDp)
        assertEquals(BorderTypeProto.BORDER_TYPE_SOLID, lightResolved.visuals.borderType)
        val expectedLightEffective = customPalette[1].light.copy(alpha = 0.5f).compositeOver(lightCell)
        assertEquals(expectedLightEffective, lightResolved.visuals.effectiveBackground)
        assertEquals(1f, lightResolved.textColors.primary.alpha)
        assertTrue(
            CourseTextColorUtils.contrastRatio(
                lightResolved.textColors.primary,
                lightResolved.visuals.effectiveBackground
            ) >= 4.5f
        )

        val darkCell = Color(0xFF141218)
        val darkResolved = resolveJwglxtCourseBlockStyle(
            colorIndex = 1,
            gridStyle = style,
            isDarkTheme = true,
            cellBackground = darkCell,
            fallbackTextColor = Color.White
        )
        assertEquals(customPalette[1].dark, darkResolved.visuals.baseColor)
        assertEquals(customPalette[1].dark.copy(alpha = 0.5f), darkResolved.visuals.blockColor)
        assertEquals(1f, darkResolved.textColors.primary.alpha)
        assertTrue(
            CourseTextColorUtils.contrastRatio(
                darkResolved.textColors.primary,
                darkResolved.visuals.effectiveBackground
            ) >= 4.5f
        )
    }

    @Test
    fun resolveJwglxtCourseBlockStyle_globalTextColorUsesConfiguredColorOrFallback() {
        val customTextColor = Color(0xFF223344)
        val styleWithGlobal = ScheduleGridStyle(
            courseBlockAlphaFloat = 0.35f,
            courseBlockCornerRadiusDp = 6f,
            courseTextColorMode = CourseTextColorModeProto.COURSE_TEXT_COLOR_GLOBAL,
            courseTextColorLong = customTextColor.toArgb().toLong()
        )
        val resolvedCustom = resolveJwglxtCourseBlockStyle(
            colorIndex = 0,
            gridStyle = styleWithGlobal,
            isDarkTheme = false,
            cellBackground = Color.White,
            fallbackTextColor = Color.Black
        )
        assertEquals(customTextColor, resolvedCustom.textColors.primary)
        assertEquals(6f, resolvedCustom.visuals.cornerRadiusDp)

        val styleWithDefaultFallback = styleWithGlobal.copy(courseTextColorLong = null)
        val resolvedFallback = resolveJwglxtCourseBlockStyle(
            colorIndex = 0,
            gridStyle = styleWithDefaultFallback,
            isDarkTheme = true,
            cellBackground = Color.Black,
            fallbackTextColor = Color.White
        )
        assertEquals(Color.White, resolvedFallback.textColors.primary)
    }
}
