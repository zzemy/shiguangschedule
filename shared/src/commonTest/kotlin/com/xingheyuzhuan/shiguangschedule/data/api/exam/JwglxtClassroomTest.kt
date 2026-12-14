package com.xingheyuzhuan.shiguangschedule.data.api.exam

import com.xingheyuzhuan.shiguangschedule.ui.exam.aggregateClassroomBuildings
import com.xingheyuzhuan.shiguangschedule.ui.exam.aggregateClassroomCategories
import com.xingheyuzhuan.shiguangschedule.ui.exam.resolveClassroomNowStatus
import com.xingheyuzhuan.shiguangschedule.ui.exam.resolveCurrentMajorPeriod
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
        assertEquals(1, resolveCurrentMajorPeriod(8 * 60)?.periodNumber)
        assertEquals(2, resolveCurrentMajorPeriod(10 * 60 + 15)?.periodNumber)
        assertEquals(3, resolveCurrentMajorPeriod(13 * 60 + 30)?.periodNumber)
        assertEquals(4, resolveCurrentMajorPeriod(15 * 60 + 45)?.periodNumber)
        assertEquals(5, resolveCurrentMajorPeriod(18 * 60 + 30)?.periodNumber)
        assertEquals(6, resolveCurrentMajorPeriod(20 * 60 + 20)?.periodNumber)
        assertNull(resolveCurrentMajorPeriod(12 * 60 + 30))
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
                )
            )
        )

        // 有课时段
        val busy = resolveClassroomNowStatus(
            nowMinutes = 10 * 60 + 10,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = schedule
        )
        assertEquals("第 2 大节（3-4 节 · 10:00）", busy.periodTitle)
        assertEquals("你正在上：计算机网络（教3-201）", busy.courseMessage)

        // 没课时段
        val free = resolveClassroomNowStatus(
            nowMinutes = 13 * 60 + 45,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = schedule
        )
        assertEquals("第 3 大节（5-6 节 · 13:30）", free.periodTitle)
        assertEquals("你现在没课，可以找教室自习", free.courseMessage)

        // 无课表数据时只显示时间段
        val noSchedule = resolveClassroomNowStatus(
            nowMinutes = 13 * 60 + 45,
            todayWeekday = 1,
            currentTeachingWeek = 5,
            schedule = null
        )
        assertEquals("第 3 大节（5-6 节 · 13:30）", noSchedule.periodTitle)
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
}
