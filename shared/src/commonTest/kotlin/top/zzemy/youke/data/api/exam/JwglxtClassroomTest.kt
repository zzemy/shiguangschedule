package top.zzemy.youke.data.api.exam

import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.ui.exam.aggregateClassroomBuildings
import top.zzemy.youke.ui.exam.aggregateClassroomCategories
import top.zzemy.youke.ui.exam.resolveClassroomNowStatus
import top.zzemy.youke.ui.exam.resolveCurrentMajorPeriod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JwglxtClassroomTest {

    @Test
    fun campusConstants_matchExpectedIds() {
        assertEquals("1", JwglxtClient.CAMPUS_BENBU)
        assertEquals("2", JwglxtClient.CAMPUS_XIANLIN)
        assertEquals("3", JwglxtClient.CAMPUS_SUOJINCUN)
        assertEquals(JwglxtClient.CAMPUS_XIANLIN, JwglxtClient.DEFAULT_CAMPUS_ID)
        assertEquals(JwglxtClient.CAMPUS_XIANLIN, JwglxtClassroomQuery().campusId)
    }

    @Test
    fun parseClassroomSeats_handlesValidBlankNonNumericAndNegative() {
        val client = JwglxtClient()
        assertEquals(172, client.parseClassroomSeats("172"))
        assertEquals(60, client.parseClassroomSeats(" 60 "))
        assertEquals(0, client.parseClassroomSeats("0"))
        assertNull(client.parseClassroomSeats(""))
        assertNull(client.parseClassroomSeats("   "))
        assertNull(client.parseClassroomSeats("--"))
        assertNull(client.parseClassroomSeats("不限"))
        assertNull(client.parseClassroomSeats("-5"))
        assertNull(client.parseClassroomSeats(null))
    }

    @Test
    fun parseClassroomFlagYes_parsesSfkjyAndSfkpk() {
        val client = JwglxtClient()
        assertTrue(client.parseClassroomFlagYes("是"))
        assertTrue(client.parseClassroomFlagYes(" 是 "))
        assertFalse(client.parseClassroomFlagYes("否"))
        assertFalse(client.parseClassroomFlagYes(""))
        assertFalse(client.parseClassroomFlagYes("1"))
        assertFalse(client.parseClassroomFlagYes(null))
    }

    @Test
    fun parseClassroomsPageJson_parsesFieldsAndFaultTolerantSeats() {
        val mockJson = """
            {
              "totalResult": 323,
              "items": [
                {
                  "cdmc": "教4－518",
                  "jxlmc": "教4",
                  "cdlbmc": "仙林多媒体",
                  "zws": "172",
                  "sfkjy": "是",
                  "sfkpk": "是",
                  "xqmc": "仙林",
                  "bz": "阶梯教室",
                  "cd_id": "CD001",
                  "cdbh": "4518",
                  "cdlb_id": "LB01"
                },
                {
                  "cdmc": "学科楼B－201",
                  "jxlmc": "学科楼B",
                  "cdlbmc": "软件机房",
                  "zws": "",
                  "sfkjy": "否",
                  "sfkpk": "是",
                  "xqmc": "仙林",
                  "bz": "",
                  "cd_id": "CD002",
                  "cdbh": "B201",
                  "cdlb_id": "LB02"
                },
                {
                  "cdmc": "体育馆副馆",
                  "jxlmc": "非教学楼",
                  "cdlbmc": "非教室",
                  "zws": "未知",
                  "sfkjy": "否",
                  "sfkpk": "否",
                  "xqmc": "仙林",
                  "bz": null,
                  "cd_id": "CD003",
                  "cdlb_id": "LB03"
                }
              ]
            }
        """.trimIndent()

        val client = JwglxtClient()
        val page = client.parseClassroomsPageJson(mockJson)

        assertEquals(323, page.totalResult)
        assertEquals(3, page.items.size)

        val first = page.items[0]
        assertEquals("教4－518", first.name)
        assertEquals("教4", first.building)
        assertEquals("仙林多媒体", first.category)
        assertEquals(172, first.seats)
        assertTrue(first.borrowable)
        assertTrue(first.schedulable)
        assertEquals("仙林", first.campus)
        assertEquals("阶梯教室", first.remark)
        assertEquals("CD001", first.id)
        assertEquals("LB01", first.categoryId)

        val second = page.items[1]
        assertEquals("学科楼B－201", second.name)
        assertNull(second.seats)
        assertFalse(second.borrowable)
        assertTrue(second.schedulable)

        val third = page.items[2]
        assertEquals("体育馆副馆", third.name)
        assertNull(third.seats)
        assertFalse(third.borrowable)
        assertFalse(third.schedulable)
        assertEquals("", third.remark)
    }

    @Test
    fun parseClassroomsPageJson_throwsExamSyncExceptionOnInvalidJson() {
        val client = JwglxtClient()
        assertFailsWith<ExamSyncException> {
            client.parseClassroomsPageJson("<html>login</html>")
        }
    }

    @Test
    fun filterClassrooms_filtersByBuildingCategorySeatsKeywordAndBorrowable() {
        val rooms = listOf(
            JwglxtClassroom(
                name = "教4－518",
                building = "教4",
                category = "仙林多媒体",
                seats = 172,
                borrowable = true,
                schedulable = true,
                campus = "仙林",
                remark = "",
                id = "1",
                categoryId = "LB01"
            ),
            JwglxtClassroom(
                name = "教4－102",
                building = "教4",
                category = "软件机房",
                seats = 60,
                borrowable = false,
                schedulable = true,
                campus = "仙林",
                remark = "仅上机实验",
                id = "2",
                categoryId = "LB02"
            ),
            JwglxtClassroom(
                name = "教2－201",
                building = "教2",
                category = "仙林多媒体",
                seats = 120,
                borrowable = true,
                schedulable = true,
                campus = "仙林",
                remark = "",
                id = "3",
                categoryId = "LB01"
            ),
            JwglxtClassroom(
                name = "教2－105",
                building = "教2",
                category = "仙林语音室",
                seats = null,
                borrowable = true,
                schedulable = false,
                campus = "仙林",
                remark = "",
                id = "4",
                categoryId = "LB03"
            )
        )

        // 全量无筛选
        assertEquals(4, filterClassrooms(rooms, JwglxtClassroomQuery()).size)

        // 按教学楼筛选（含「全部」等价于无筛选）
        assertEquals(
            listOf("1", "2"),
            filterClassrooms(rooms, JwglxtClassroomQuery(building = "教4")).map { it.id }
        )
        assertEquals(4, filterClassrooms(rooms, JwglxtClassroomQuery(building = "全部")).size)

        // 按类别名称或类别 ID 筛选
        assertEquals(
            listOf("1", "3"),
            filterClassrooms(rooms, JwglxtClassroomQuery(categoryId = "仙林多媒体")).map { it.id }
        )
        assertEquals(
            listOf("2"),
            filterClassrooms(rooms, JwglxtClassroomQuery(categoryId = "LB02")).map { it.id }
        )

        // 按最少座位数筛选（seats == null 不满足 minSeats > 0）
        assertEquals(
            listOf("1", "3"),
            filterClassrooms(rooms, JwglxtClassroomQuery(minSeats = 100)).map { it.id }
        )

        // 按关键词搜索（支持半角连字符匹配全角连字符）
        assertEquals(
            listOf("1"),
            filterClassrooms(rooms, JwglxtClassroomQuery(keyword = "教4-518")).map { it.id }
        )
        assertEquals(
            listOf("3"),
            filterClassrooms(rooms, JwglxtClassroomQuery(keyword = "201")).map { it.id }
        )

        // 只看可借用
        assertEquals(
            listOf("1", "3", "4"),
            filterClassrooms(rooms, JwglxtClassroomQuery(), onlyBorrowable = true).map { it.id }
        )

        // 组合条件：教4 + 最少 50 座 + 只看可借用
        assertEquals(
            listOf("1"),
            filterClassrooms(
                rooms,
                JwglxtClassroomQuery(building = "教4", minSeats = 50),
                onlyBorrowable = true
            ).map { it.id }
        )
    }

    @Test
    fun aggregateBuildingAndCategoryOptions_sortsByCountDescending() {
        val rooms = listOf(
            JwglxtClassroom(name = "教2－101", building = "教2", category = "仙林多媒体", seats = 100, borrowable = true, schedulable = true, campus = "仙林", remark = "", id = "1"),
            JwglxtClassroom(name = "教2－102", building = "教2", category = "仙林多媒体", seats = 100, borrowable = true, schedulable = true, campus = "仙林", remark = "", id = "2"),
            JwglxtClassroom(name = "教4－101", building = "教4", category = "软件机房", seats = 60, borrowable = false, schedulable = true, campus = "仙林", remark = "", id = "3"),
            JwglxtClassroom(name = "无归属", building = "", category = "", seats = null, borrowable = false, schedulable = false, campus = "仙林", remark = "", id = "4")
        )

        assertEquals(listOf("教2", "教4"), aggregateClassroomBuildings(rooms))
        assertEquals(listOf("仙林多媒体", "软件机房"), aggregateClassroomCategories(rooms))
    }

    @Test
    fun filterClassrooms_pinsFavoritesToTopAndFiltersOnlyFavorites() {
        val rooms = listOf(
            JwglxtClassroom(name = "教2-101", building = "教2", id = "A1"),
            JwglxtClassroom(name = "教2-102", building = "教2", id = "A2"),
            JwglxtClassroom(name = "教4-101", building = "教4", id = "A3"),
            JwglxtClassroom(name = "教4-102", building = "教4", id = "A4")
        )

        val pinned = filterClassrooms(
            classrooms = rooms,
            query = JwglxtClassroomQuery(),
            favoriteIds = setOf("A3", "A1")
        )
        assertEquals(listOf("A1", "A3", "A2", "A4"), pinned.map { it.id })

        val onlyFav = filterClassrooms(
            classrooms = rooms,
            query = JwglxtClassroomQuery(),
            onlyFavorites = true,
            favoriteIds = setOf("A3", "A1")
        )
        assertEquals(listOf("A1", "A3"), onlyFav.map { it.id })
    }

    @Test
    fun classroomNowStatus_resolvesMajorPeriodsAndPersonalCourse() {
        // 无本地配置时回退至与 SmartScheduleParser.SECTION_TIME_RANGES 一致的南邮作息
        assertEquals(1, resolveCurrentMajorPeriod(8 * 60)?.periodNumber)
        assertEquals(2, resolveCurrentMajorPeriod(10 * 60 + 15)?.periodNumber)
        assertEquals(3, resolveCurrentMajorPeriod(11 * 60 + 45)?.periodNumber)
        assertNull(resolveCurrentMajorPeriod(12 * 60 + 30))
        assertNull(resolveCurrentMajorPeriod(13 * 60 + 30))
        assertEquals(4, resolveCurrentMajorPeriod(14 * 60 + 15)?.periodNumber)
        assertEquals(5, resolveCurrentMajorPeriod(15 * 60 + 50)?.periodNumber)
        assertEquals(6, resolveCurrentMajorPeriod(18 * 60 + 30)?.periodNumber)
        assertEquals(7, resolveCurrentMajorPeriod(20 * 60 + 20)?.periodNumber)
        assertNull(resolveCurrentMajorPeriod(22 * 60 + 10))

        val schedule = JwglxtSchedule(
            entries = listOf(
                JwglxtScheduleEntry(
                    courseName = "计算机网络",
                    classroom = "教3-201",
                    weekday = 1,
                    startSection = 3,
                    endSection = 4,
                    weeks = setOf(5),
                    weekText = "5周"
                ),
                JwglxtScheduleEntry(
                    courseName = "离散数学",
                    classroom = "教2-105",
                    weekday = 1,
                    startSection = 10,
                    endSection = 11,
                    weeks = setOf(5),
                    weekText = "5周"
                )
            )
        )

        // 上午第 2 大节（3-4 节）有课
        val busy = resolveClassroomNowStatus(
            nowMinutes = 10 * 60 + 10,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = schedule
        )
        assertEquals("第 2 大节（3-4 节 · 09:50）", busy.periodTitle)
        assertEquals("你正在上：计算机网络（教3-201）", busy.courseMessage)

        // 上午第 3 大节（第 5 节）没课
        val fifthPeriodFree = resolveClassroomNowStatus(
            nowMinutes = 11 * 60 + 45,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = schedule
        )
        assertEquals("第 3 大节（第 5 节 · 11:30）", fifthPeriodFree.periodTitle)
        assertEquals("你现在没课，可以找教室自习", fifthPeriodFree.courseMessage)

        // 下午第 4 大节（6-7 节）没课
        val afternoonFree = resolveClassroomNowStatus(
            nowMinutes = 14 * 60 + 15,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = schedule
        )
        assertEquals("第 4 大节（6-7 节 · 13:45）", afternoonFree.periodTitle)
        assertEquals("你现在没课，可以找教室自习", afternoonFree.courseMessage)

        // 晚上第 6 大节（10-11 节）有课
        val eveningBusy = resolveClassroomNowStatus(
            nowMinutes = 18 * 60 + 40,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = schedule
        )
        assertEquals("第 6 大节（10-11 节 · 18:30）", eveningBusy.periodTitle)
        assertEquals("你正在上：离散数学（教2-105）", eveningBusy.courseMessage)

        // 晚上第 7 大节（第 12 节）没课（10-11 节课程不应延误判定为第 12 节正在上课）
        val twelfthPeriodFree = resolveClassroomNowStatus(
            nowMinutes = 20 * 60 + 25,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = schedule
        )
        assertEquals("第 7 大节（第 12 节 · 20:20）", twelfthPeriodFree.periodTitle)
        assertEquals("你现在没课，可以找教室自习", twelfthPeriodFree.courseMessage)

        // 无课表数据时只显示时间段
        val noSchedule = resolveClassroomNowStatus(
            nowMinutes = 14 * 60 + 15,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = null
        )
        assertEquals("第 4 大节（6-7 节 · 13:45）", noSchedule.periodTitle)
        assertNull(noSchedule.courseMessage)

        // 非上课时段
        val offHours = resolveClassroomNowStatus(
            nowMinutes = 12 * 60 + 20,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = schedule
        )
        assertEquals("当前非上课时段", offHours.periodTitle)
        assertNull(offHours.courseMessage)
    }

    @Test
    fun classroomNowStatus_prefersLocalTimeSlotsOverFallback() {
        val customLocalSlots = listOf(
            TimeSlot(timeTableId = "t1", number = 1, startTime = "08:00", endTime = "08:45"),
            TimeSlot(timeTableId = "t1", number = 2, startTime = "08:50", endTime = "09:35"),
            TimeSlot(timeTableId = "t1", number = 3, startTime = "09:50", endTime = "10:35"),
            TimeSlot(timeTableId = "t1", number = 4, startTime = "10:40", endTime = "11:25"),
            TimeSlot(timeTableId = "t1", number = 5, startTime = "11:30", endTime = "12:15"),
            TimeSlot(timeTableId = "t1", number = 6, startTime = "13:30", endTime = "14:15"),
            TimeSlot(timeTableId = "t1", number = 7, startTime = "14:20", endTime = "15:05"),
            TimeSlot(timeTableId = "t1", number = 8, startTime = "15:25", endTime = "16:10"),
            TimeSlot(timeTableId = "t1", number = 9, startTime = "16:15", endTime = "17:00"),
            TimeSlot(timeTableId = "t1", number = 10, startTime = "18:30", endTime = "19:15"),
            TimeSlot(timeTableId = "t1", number = 11, startTime = "19:25", endTime = "20:10"),
            TimeSlot(timeTableId = "t1", number = 12, startTime = "20:30", endTime = "21:15")
        )
        val schedule = JwglxtSchedule(
            entries = listOf(
                JwglxtScheduleEntry(
                    courseName = "操作系统",
                    classroom = "教4-202",
                    weekday = 2,
                    startSection = 6,
                    endSection = 7,
                    weeks = setOf(6),
                    weekText = "6周"
                ),
                JwglxtScheduleEntry(
                    courseName = "人工智能导论",
                    classroom = "教1-101",
                    weekday = 2,
                    startSection = 10,
                    endSection = 12,
                    weeks = setOf(6),
                    weekText = "6周"
                )
            )
        )

        // 13:35 在默认回退作息(13:45开课)下尚未上课，但命中本地 13:30 开课作息
        assertNull(resolveCurrentMajorPeriod(13 * 60 + 35))
        val afternoonBusy = resolveClassroomNowStatus(
            nowMinutes = 13 * 60 + 35,
            todayWeekday = 2,
            currentTeachingWeek = 6,
            schedule = schedule,
            timeSlots = customLocalSlots
        )
        assertEquals("第 4 大节（6-7 节 · 13:30）", afternoonBusy.periodTitle)
        assertEquals("你正在上：操作系统（教4-202）", afternoonBusy.courseMessage)

        // 下午 8-9 节按本地 15:25 判定（回退作息 15:35 开课尚未开始）
        assertNull(resolveCurrentMajorPeriod(15 * 60 + 30))
        val period5 = resolveCurrentMajorPeriod(15 * 60 + 30, customLocalSlots)
        assertEquals(5, period5?.periodNumber)
        assertEquals("15:25", period5?.startTimeText)

        // 晚上 10-12 节连续课程在 21:10（本地第 12 节 20:30-21:15）仍处于上课状态（回退作息 21:05 已结束）
        assertNull(resolveCurrentMajorPeriod(21 * 60 + 10))
        val eveningLateBusy = resolveClassroomNowStatus(
            nowMinutes = 21 * 60 + 10,
            todayWeekday = 2,
            currentTeachingWeek = 6,
            schedule = schedule,
            timeSlots = customLocalSlots
        )
        assertEquals("第 7 大节（第 12 节 · 20:30）", eveningLateBusy.periodTitle)
        assertEquals("你正在上：人工智能导论（教1-101）", eveningLateBusy.courseMessage)
    }
}
