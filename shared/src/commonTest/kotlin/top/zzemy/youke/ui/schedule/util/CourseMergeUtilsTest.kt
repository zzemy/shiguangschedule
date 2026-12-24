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
        // 11:45 - 13:00 与第 5 节（11:30 - 12:15）真实重叠 30 分钟（>= 20 分钟阈值）
        val exam = course(
            id = "exam",
            name = "[考试] C语言阶段考试",
            customStart = "11:45",
            customEnd = "13:00"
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

        // clusterCourses 只含直接冲突项，不把 3-4 节高数与 11:45-13:00 考试串进同一列表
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
    fun wednesdayScreenshotScenarioDoesNotPolluteStackOrNarrowMathByFifteenMinuteExamTail() {
        val math = course(id = "math", name = "高等数学A(I)上", day = 3, startSection = 3, endSection = 5, weeks = listOf(17))
        val ai = course(id = "ai", name = "人工智能导论及其Python应用", day = 3, startSection = 3, endSection = 4, weeks = listOf(17))
        val exam = course(
            id = "exam",
            name = "[考试] C语言阶段考试",
            day = 3,
            customStart = "12:00",
            customEnd = "13:15",
            weeks = listOf(17)
        )

        val merged = CourseMergeUtils.mergeCourses(
            courses = listOf(math, ai, exam),
            timeSlots = njuptSlots,
            currentWeek = 17,
            mode = ScheduleModeProto.SECTION_MODE
        )

        val mathBlock = merged.single { it.courses.single().course.id == "math" }
        val aiBlock = merged.single { it.courses.single().course.id == "ai" }
        val examBlock = merged.single { it.courses.single().course.id == "exam" }

        // 未开启堆叠：高数与 AI 分为两列（总列数=2，不因考试变 3），考试独自占满整列且时间保持 12:00-13:15
        assertEquals(listOf(0f to 2f), mathBlock.nonActiveRanges)
        assertEquals(listOf(1f to 2f), aiBlock.nonActiveRanges)
        assertEquals(listOf(0f to 1f), examBlock.nonActiveRanges)
        assertEquals(setOf("math", "ai"), mathBlock.clusterCourses.map { it.course.id }.toSet())
        assertEquals(setOf("math", "ai"), aiBlock.clusterCourses.map { it.course.id }.toSet())
        assertEquals(listOf("exam"), examBlock.clusterCourses.map { it.course.id })
        assertEquals("12:00", examBlock.courses.single().course.customStartTime)
        assertEquals("13:15", examBlock.courses.single().course.customEndTime)

        val nonStacked = calculateSingleSchedulables(
            mergedCourses = merged,
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = false
        )
        val nonStackedMath = nonStacked.single { it.courseWrapper.course.id == "math" }
        val nonStackedAi = nonStacked.single { it.courseWrapper.course.id == "ai" }
        val nonStackedExam = nonStacked.single { it.courseWrapper.course.id == "exam" }
        assertEquals(2, nonStackedMath.subColumnCount)
        assertEquals(2, nonStackedAi.subColumnCount)
        assertTrue(nonStackedMath.subColumnIndex != nonStackedAi.subColumnIndex)
        assertEquals(1, nonStackedExam.subColumnCount)

        // 开启堆叠：{高数, AI} 为同一 2 项堆叠组，考试不入组且不挤占高数宽度；单组仅 1 项时不显示 +N
        val stacked = calculateSingleSchedulables(
            mergedCourses = merged,
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true
        )
        val stackedMath = stacked.single { it.courseWrapper.course.id == "math" }
        val stackedAi = stacked.single { it.courseWrapper.course.id == "ai" }
        val stackedExam = stacked.single { it.courseWrapper.course.id == "exam" }

        assertEquals(2, stackedMath.stackCount)
        assertEquals(2, stackedMath.conflictCount)
        assertEquals(stackedMath.stackClusterKey, stackedAi.stackClusterKey)
        assertEquals(setOf("math", "ai"), stackedMath.parentBlock.clusterCourses.map { it.course.id }.toSet())
        assertEquals(1, stackedMath.subColumnCount)
        assertEquals(1, stackedAi.subColumnCount)

        assertEquals(1, stackedExam.stackCount)
        assertEquals(1, stackedExam.conflictCount)
        assertFalse(stackedExam.isStackTop)
        assertEquals("", stackedExam.stackClusterKey)
        assertEquals(listOf("exam"), stackedExam.parentBlock.clusterCourses.map { it.course.id })
        assertEquals(1, stackedExam.subColumnCount)
        assertEquals("12:00", stackedExam.courseWrapper.course.customStartTime)
        assertEquals("13:15", stackedExam.courseWrapper.course.customEndTime)
    }

    @Test
    fun conflictThresholdSeparatesFifteenMinuteEdgeTouchFromTwentyMinuteAndFullSectionOverlap() {
        val base = course(id = "base", name = "3-4节主课", day = 3, startSection = 3, endSection = 4) // 09:50-11:25
        val edge15Min = course(id = "edge15", name = "15分钟擦边", day = 3, customStart = "11:10", customEnd = "12:00")
        val overlap20Min = course(id = "overlap20", name = "20分钟重叠", day = 3, customStart = "11:05", customEnd = "12:00")

        val nonConflictMerged = CourseMergeUtils.mergeCourses(
            courses = listOf(base, edge15Min),
            timeSlots = njuptSlots,
            currentWeek = 10,
            mode = ScheduleModeProto.SECTION_MODE
        )
        assertTrue(nonConflictMerged.all { it.nonActiveRanges == listOf(0f to 1f) })
        assertTrue(nonConflictMerged.all { it.clusterCourses.size == 1 })
        val nonConflictStacked = calculateSingleSchedulables(
            mergedCourses = nonConflictMerged,
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true
        )
        assertTrue(nonConflictStacked.all { it.stackCount == 1 && !it.isStackTop && it.subColumnCount == 1 })

        val conflictMerged = CourseMergeUtils.mergeCourses(
            courses = listOf(base, overlap20Min),
            timeSlots = njuptSlots,
            currentWeek = 10,
            mode = ScheduleModeProto.SECTION_MODE
        )
        assertTrue(conflictMerged.all { it.clusterCourses.size == 2 })
        val conflictStacked = calculateSingleSchedulables(
            mergedCourses = conflictMerged,
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true
        )
        assertTrue(conflictStacked.all { it.stackCount == 2 && it.conflictCount == 2 })
        assertEquals(1, conflictStacked.count { it.isStackTop })
    }

    @Test
    fun trueTripleOverlapGroupsAllThreeCoursesAndTransitiveChainAvoidsFalseNarrowing() {
        val c1 = course(id = "c1", name = "课程1", day = 3, startSection = 3, endSection = 4)
        val c2 = course(id = "c2", name = "课程2", day = 3, startSection = 3, endSection = 5)
        val c3 = course(id = "c3", name = "课程3", day = 3, startSection = 3, endSection = 5)

        val tripleMerged = CourseMergeUtils.mergeCourses(
            courses = listOf(c1, c2, c3),
            timeSlots = njuptSlots,
            currentWeek = 10,
            mode = ScheduleModeProto.SECTION_MODE
        )
        val tripleStacked = calculateSingleSchedulables(
            mergedCourses = tripleMerged,
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true
        )
        assertEquals(1, tripleStacked.count { it.isStackTop })
        assertTrue(tripleStacked.all { it.stackCount == 3 && it.conflictCount == 3 })
        assertEquals(setOf("c1", "c2", "c3"), tripleStacked.first().parentBlock.clusterCourses.map { it.course.id }.toSet())

        // 传递链：A(1-2) 仅与 B(1-4) 冲突，B 与 C(3-4)、D(3-4) 冲突；A 不应被 C/D 拉窄成 1/3 列
        val a = course(id = "a", name = "A", day = 1, startSection = 1, endSection = 2)
        val b = course(id = "b", name = "B", day = 1, startSection = 1, endSection = 4)
        val c = course(id = "c", name = "C", day = 1, startSection = 3, endSection = 4)
        val d = course(id = "d", name = "D", day = 1, startSection = 3, endSection = 4)
        val chainMerged = CourseMergeUtils.mergeCourses(
            courses = listOf(a, b, c, d),
            timeSlots = njuptSlots,
            currentWeek = 10,
            mode = ScheduleModeProto.SECTION_MODE
        )
        val aBlock = chainMerged.single { it.courses.single().course.id == "a" }
        assertEquals(2f, aBlock.nonActiveRanges.single().second)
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
