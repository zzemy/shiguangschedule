package top.zzemy.youke.ui.schedule.util

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.schedule_style.ScheduleModeProto
import top.zzemy.youke.ui.schedule.components.calculateSingleSchedulables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CourseMergeUtilsTest {

    private val njuptSlots = listOf(
        TimeSlot(number = 1, startTime = "08:00", endTime = "08:45", timeTableId = "t"),
        TimeSlot(number = 2, startTime = "08:50", endTime = "09:35", timeTableId = "t"),
        TimeSlot(number = 3, startTime = "09:50", endTime = "10:35", timeTableId = "t"),
        TimeSlot(number = 4, startTime = "10:40", endTime = "11:25", timeTableId = "t"),
        TimeSlot(number = 5, startTime = "11:30", endTime = "12:15", timeTableId = "t"),
        TimeSlot(number = 6, startTime = "14:00", endTime = "14:45", timeTableId = "t")
    )

    private fun course(
        id: String,
        name: String,
        day: Int = 3,
        startSection: Int? = null,
        endSection: Int? = null,
        customStart: String? = null,
        customEnd: String? = null,
        weeks: List<Int> = listOf(10)
    ): CourseWithWeeks {
        return CourseWithWeeks(
            course = Course(
                id = id,
                courseTableId = "t",
                name = name,
                teacher = "",
                position = "",
                day = day,
                startSection = startSection,
                endSection = endSection,
                isCustomTime = customStart != null && customEnd != null,
                customStartTime = customStart,
                customEndTime = customEnd,
                colorInt = 0
            ),
            weeks = weeks.map { CourseWeek(courseId = id, weekNumber = it) }
        )
    }

    @Test
    fun mergeCoursesRecordsOnlyDirectOverlapsInClusterCoursesAndKeepsSideBySideRanges() {
        val math = course(id = "math", name = "高等数学", startSection = 3, endSection = 4)
        val ai = course(id = "ai", name = "人工智能", startSection = 3, endSection = 5)
        val exam = course(
            id = "exam",
            name = "[考试] C语言阶段考试",
            customStart = "12:00",
            customEnd = "13:15"
        )

        val merged = CourseMergeUtils.mergeCourses(
            courses = listOf(math, ai, exam),
            timeSlots = njuptSlots,
            currentWeek = 10,
            mode = ScheduleModeProto.SECTION_MODE
        )

        val mathBlock = merged.single { it.courses.single().course.id == "math" }
        val aiBlock = merged.single { it.courses.single().course.id == "ai" }
        val examBlock = merged.single { it.courses.single().course.id == "exam" }

        // 非堆叠并排布局保持 2 列：较长的 ai 占第 0 列，math 与 exam 共用第 1 列
        assertEquals(listOf(0f to 2f), aiBlock.nonActiveRanges)
        assertEquals(listOf(1f to 2f), mathBlock.nonActiveRanges)
        assertEquals(listOf(1f to 2f), examBlock.nonActiveRanges)

        // clusterCourses 只含直接重叠项，不把 3-4 节高数与 12:00-13:15 考试串进同一列表
        assertEquals(setOf("math", "ai"), mathBlock.clusterCourses.map { it.course.id }.toSet())
        assertEquals(setOf("ai", "exam"), examBlock.clusterCourses.map { it.course.id }.toSet())
        assertEquals(setOf("math", "ai", "exam"), aiBlock.clusterCourses.map { it.course.id }.toSet())

        // 接入堆叠计算后：高数与人工智能堆叠（+1），考试不混入堆叠组且与顶层人工智能并排分列
        val stacked = calculateSingleSchedulables(
            mergedCourses = merged,
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true
        )
        val stackedMath = stacked.single { it.courseWrapper.course.id == "math" }
        val stackedAi = stacked.single { it.courseWrapper.course.id == "ai" }
        val stackedExam = stacked.single { it.courseWrapper.course.id == "exam" }

        assertTrue(stackedAi.isStackTop)
        assertEquals(2, stackedAi.conflictCount)
        assertEquals(setOf("math", "ai"), stackedAi.parentBlock.clusterCourses.map { it.course.id }.toSet())
        assertFalse(stackedMath.isStackTop)
        assertFalse(stackedExam.isStackTop)
        assertEquals(1, stackedExam.stackCount)
        assertEquals(1, stackedExam.conflictCount)
        assertEquals(2, stackedAi.subColumnCount)
        assertEquals(2, stackedExam.subColumnCount)
        assertTrue(stackedAi.subColumnIndex != stackedExam.subColumnIndex)
    }

    @Test
    fun adjacentSectionsDoNotOverlap() {
        val first = course(id = "c1", name = "1-2节", day = 1, startSection = 1, endSection = 2)
        val second = course(id = "c2", name = "3-4节", day = 1, startSection = 3, endSection = 4)

        val merged = CourseMergeUtils.mergeCourses(
            courses = listOf(first, second),
            timeSlots = njuptSlots,
            currentWeek = 10,
            mode = ScheduleModeProto.SECTION_MODE
        )

        assertTrue(merged.all { it.nonActiveRanges == listOf(0f to 1f) })
        assertTrue(merged.all { it.clusterCourses.size == 1 })
    }
}
