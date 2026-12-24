package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.NjuptTimeSlots
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiLocalScheduleResponderTest {

    private val slots: List<TimeSlot> = NjuptTimeSlots.defaultTimeSlots("table-1")
    private val today = LocalDate(2026, 12, 24)
    private val tomorrow = LocalDate(2026, 12, 25)

    private fun sampleTodayCourses(): List<CourseWithWeeks> = listOf(
        CourseWithWeeks(
            course = Course(
                id = "c-linalg",
                courseTableId = "table-1",
                name = "线性代数",
                teacher = "李老师",
                position = "教2-101",
                day = 4,
                startSection = 1,
                endSection = 2,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 1
            ),
            weeks = listOf(CourseWeek("c-linalg", 17))
        ),
        CourseWithWeeks(
            course = Course(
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
                colorInt = 2
            ),
            weeks = listOf(CourseWeek("c-gfx", 17))
        ),
        CourseWithWeeks(
            course = Course(
                id = "c-clang",
                courseTableId = "table-1",
                name = "C语言程序设计",
                teacher = "王老师",
                position = "教3-205",
                day = 4,
                startSection = 8,
                endSection = 9,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 3
            ),
            weeks = listOf(CourseWeek("c-clang", 17))
        )
    )

    private fun sampleTodayEvents(): List<ScheduleEvent> = listOf(
        ScheduleEvent(
            id = "ev-daily-1",
            courseTableId = "table-1",
            title = "年级大会",
            type = SmartScheduleParser.TYPE_DAILY,
            date = "2026-12-24",
            startTime = "12:30",
            endTime = null,
            location = "大学生活动中心",
            isCompleted = true
        ),
        ScheduleEvent(
            id = "ev-makeup-1",
            courseTableId = "table-1",
            title = "Python 实验课",
            type = SmartScheduleParser.TYPE_MAKEUP,
            date = "2026-12-24",
            startTime = "18:30",
            endTime = "20:10",
            location = "计算机学科楼108",
            teacher = "赵老师"
        )
    )

    @Test
    fun todayScheduleQuery_includesAllRegularCoursesAndMakeupWithoutDuplicatesAndMarksCompletedDaily() {
        val courses = sampleTodayCourses()
        val events = sampleTodayEvents()
        val ctx = DayScheduleContext(
            date = today,
            week = 17,
            courses = courses,
            events = events,
            timeSlots = slots,
            hasCourseTable = true,
            isHoliday = false,
            semesterStartDate = LocalDate(2026, 8, 31)
        )

        val queries = listOf(
            "今天有什么课？",
            "今天的课",
            "今天课程",
            "今天的安排",
            "今天有几节课？"
        )
        queries.forEach { q ->
            val reply = AiLocalScheduleResponder.tryAnswer(q, ctx)
            assertNotNull(reply, "Expected local answer for query: $q")
            assertTrue(reply.contains("共 4 节课（含 1 节补课）"), "Count mismatch in: $reply")
            assertTrue(reply.contains("线性代数"))
            assertTrue(reply.contains("计算机图形学"))
            assertTrue(reply.contains("C语言程序设计"))
            assertTrue(reply.contains("[补课] Python 实验课"))
            assertTrue(reply.contains("年级大会"))
            assertTrue(reply.contains("已完成"))
            assertTrue(reply.contains("无冲突"))
            assertFalse(reply.contains("|---"))
            assertFalse(reply.contains("\"events\""))

            // 按时间顺序排列：1-2节 -> 3-4节 -> 8-9节 -> 10-11节
            val idx1 = reply.indexOf("线性代数")
            val idx2 = reply.indexOf("计算机图形学")
            val idx3 = reply.indexOf("C语言程序设计")
            val idx4 = reply.indexOf("[补课] Python 实验课")
            assertTrue(idx1 in 0 until idx2 && idx2 < idx3 && idx3 < idx4)
        }

        // 若今日课程列表中存在同名 [补课] 伪课程，不应重复统计或重复列出
        val pseudoMakeupCourse = CourseWithWeeks(
            course = Course(
                id = "ev-makeup-1",
                courseTableId = "table-1",
                name = "[补课] Python 实验课",
                teacher = "赵老师",
                position = "计算机学科楼108",
                day = 4,
                startSection = 10,
                endSection = 11,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 4
            ),
            weeks = listOf(CourseWeek("ev-makeup-1", 17))
        )
        val dedupCtx = ctx.copy(courses = courses + pseudoMakeupCourse)
        val dedupReply = AiLocalScheduleResponder.tryAnswer("今天有什么课？", dedupCtx)!!
        assertEquals(1, Regex("Python 实验课").findAll(dedupReply).count())
    }

    @Test
    fun conflictQuery_ignoresNonOverlappingCompletedAllDayAndDetectsRealOverlapOnly() {
        val courses = sampleTodayCourses()
        val events = sampleTodayEvents() + listOf(
            // 与 1-2 节重叠但已完成，不得参与冲突
            ScheduleEvent(
                id = "ev-completed-overlap",
                courseTableId = "table-1",
                title = "已完成晨会",
                type = SmartScheduleParser.TYPE_DAILY,
                date = "2026-12-24",
                startTime = "08:30",
                endTime = "09:00",
                isCompleted = true
            ),
            // 全天事件不得参与冲突
            ScheduleEvent(
                id = "ev-allday",
                courseTableId = "table-1",
                title = "提交实验报告",
                type = SmartScheduleParser.TYPE_DAILY,
                date = "2026-12-24",
                startTime = null,
                endTime = null,
                isCompleted = false
            )
        )
        // 传入重复 id 事件也仅计一次
        val duplicatedEvents = events + events.first()

        val cleanCtx = DayScheduleContext(
            date = today,
            week = 17,
            courses = courses,
            events = duplicatedEvents,
            timeSlots = slots,
            hasCourseTable = true,
            isHoliday = false,
            semesterStartDate = LocalDate(2026, 8, 31)
        )

        val cleanConflicts = AiLocalScheduleResponder.detectConflicts(courses, duplicatedEvents, slots)
        assertTrue(cleanConflicts.isEmpty(), "Expected no conflicts, got: $cleanConflicts")

        listOf("有没有冲突？", "哪冲突", "有冲突吗", "时间冲突", "冲突？").forEach { q ->
            val reply = AiLocalScheduleResponder.tryAnswer(q, cleanCtx)
            assertNotNull(reply)
            assertTrue(reply.contains("没有时间冲突"), "Expected no conflict in: $reply")
            assertTrue(reply.contains("线性代数"))
            assertTrue(reply.contains("Python 实验课"))
        }

        // 构造真实重叠：18:00-19:00 日程 vs 18:30-20:10 补课
        val overlappingEvent = ScheduleEvent(
            id = "ev-overlap-real",
            courseTableId = "table-1",
            title = "班会",
            type = SmartScheduleParser.TYPE_DAILY,
            date = "2026-12-24",
            startTime = "18:00",
            endTime = "19:00",
            isCompleted = false
        )
        val overlapCtx = cleanCtx.copy(events = events + overlappingEvent)
        val realConflicts = AiLocalScheduleResponder.detectConflicts(courses, overlapCtx.events, slots)
        assertEquals(1, realConflicts.size)
        val overlapReply = AiLocalScheduleResponder.tryAnswer("今天有没有冲突？", overlapCtx)!!
        assertTrue(overlapReply.contains("1 处时间冲突"))
        assertTrue(overlapReply.contains("班会"))
        assertTrue(overlapReply.contains("Python 实验课"))
        assertTrue(overlapReply.contains("18:30-19:00"))
    }

    @Test
    fun tomorrowQueriesAndActionGuard_workAsExpected() {
        val todayCtx = DayScheduleContext(
            date = today,
            week = 17,
            courses = sampleTodayCourses(),
            events = sampleTodayEvents(),
            timeSlots = slots,
            hasCourseTable = true,
            isHoliday = false,
            semesterStartDate = LocalDate(2026, 8, 31)
        )
        val tomorrowCourse = CourseWithWeeks(
            course = Course(
                id = "c-os",
                courseTableId = "table-1",
                name = "操作系统",
                teacher = "陈老师",
                position = "教1-202",
                day = 5,
                startSection = 3,
                endSection = 4,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 4
            ),
            weeks = listOf(CourseWeek("c-os", 17))
        )
        val tomorrowCtx = DayScheduleContext(
            date = tomorrow,
            week = 17,
            courses = listOf(tomorrowCourse),
            events = emptyList(),
            timeSlots = slots,
            hasCourseTable = true,
            isHoliday = false,
            semesterStartDate = LocalDate(2026, 8, 31)
        )

        val tomorrowSchedule = AiLocalScheduleResponder.tryAnswer("明天有什么课？", todayCtx, tomorrowCtx)
        assertNotNull(tomorrowSchedule)
        assertTrue(tomorrowSchedule.contains("明天（2026-12-25 星期五，第17周）共 1 节课"))
        assertTrue(tomorrowSchedule.contains("操作系统"))

        val tomorrowConflict = AiLocalScheduleResponder.tryAnswer("明天有没有冲突？", todayCtx, tomorrowCtx)
        assertNotNull(tomorrowConflict)
        assertTrue(tomorrowConflict.contains("没有时间冲突"))

        // 假期时不列出常规课
        val holidayTomorrow = tomorrowCtx.copy(courses = emptyList(), isHoliday = true)
        val holidayReply = AiLocalScheduleResponder.tryAnswer("明天有什么课？", todayCtx, holidayTomorrow)!!
        assertTrue(holidayReply.contains("假期"))

        // 动作请求、空教室查询、特定课程追问与寒暄不得被拦截
        val mustNotIntercept = listOf(
            "给今天加课",
            "把今天课调到明天",
            "帮我把今天的线代调到周五 1-2 节",
            "明天 3-4 节仙林有空教室吗？",
            "常规课今天没有 py 吧",
            "我是说今天没有常规课的 Python 课吧",
            "你好",
            "那明天呢"
        )
        mustNotIntercept.forEach { query ->
            assertNull(AiLocalScheduleResponder.classifyQuery(query), "Should not intercept: $query")
        }
    }
}
