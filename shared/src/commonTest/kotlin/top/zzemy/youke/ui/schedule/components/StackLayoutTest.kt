package top.zzemy.youke.ui.schedule.components

import androidx.compose.ui.graphics.Color
import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.model.StackClusterOrder
import top.zzemy.youke.ui.components.toStackOrderEntry
import top.zzemy.youke.ui.schedule.model.MergedCourseBlock
import top.zzemy.youke.ui.schedule.util.StackOrderUtils
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class StackLayoutTest {

    private fun courseWithWeeks(
        id: String,
        name: String,
        weeks: List<Int>,
        day: Int = 1,
        startSection: Int? = 1,
        endSection: Int? = 2,
        isCustomTime: Boolean = false,
        customStartTime: String? = null,
        customEndTime: String? = null
    ): CourseWithWeeks {
        return CourseWithWeeks(
            course = Course(
                id = id,
                courseTableId = "table",
                name = name,
                teacher = "老师",
                position = "教室",
                day = day,
                startSection = startSection,
                endSection = endSection,
                isCustomTime = isCustomTime,
                customStartTime = customStartTime,
                customEndTime = customEndTime,
                colorInt = 0
            ),
            weeks = weeks.map { CourseWeek(courseId = id, weekNumber = it) }
        )
    }

    private fun block(
        course: CourseWithWeeks,
        isDemoted: Boolean,
        cluster: List<CourseWithWeeks>,
        day: Int = 1,
        startSection: Float = 0f,
        endSection: Float = 1f,
        subColumn: Float = 0f,
        totalColumns: Float = 1f
    ): MergedCourseBlock {
        return MergedCourseBlock(
            day = day,
            startSection = startSection,
            endSection = endSection,
            courses = listOf(course),
            isVisualDemoted = isDemoted,
            nonActiveRanges = listOf(subColumn to totalColumns),
            clusterCourses = cluster
        )
    }

    @Test
    fun oddEvenWeekVariantsAreNotCountedAsConflict() {
        val odd = courseWithWeeks("odd", "单周课程", listOf(1, 3, 5, 7, 9, 11))
        val even = courseWithWeeks("even", "双周课程", listOf(2, 4, 6, 8, 10, 12))
        val cluster = listOf(odd, even)
        val clusterKey = StackOrderUtils.clusterKey(day = 1, courseIds = cluster.map { it.course.id })
        val pinnedOdd = StackClusterOrder(clusterKey = clusterKey, courseIds = listOf("odd"))

        // 双周：odd 不在本周，即使被置顶也不能盖住 even
        val items = calculateSingleSchedulables(
            mergedCourses = listOf(
                block(odd, isDemoted = true, cluster = cluster),
                block(even, isDemoted = false, cluster = cluster)
            ),
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true,
            stackClusterOrders = listOf(pinnedOdd)
        )

        val oddItem = items.single { it.courseWrapper.course.id == "odd" }
        val evenItem = items.single { it.courseWrapper.course.id == "even" }

        assertTrue(evenItem.isStackTop)
        assertFalse(oddItem.isStackTop)
        assertEquals(1, evenItem.conflictCount)
        assertEquals(2, evenItem.stackCount)
        assertEquals(0, evenItem.stackRank)
        assertEquals(1, oddItem.stackRank)
    }

    @Test
    fun activeConflictsKeepExplicitOrderAndConflictCount() {
        val first = courseWithWeeks("first", "第一门", listOf(4))
        val second = courseWithWeeks("second", "第二门", listOf(4))
        val cluster = listOf(first, second)
        val clusterKey = StackOrderUtils.clusterKey(day = 1, courseIds = cluster.map { it.course.id })
        val pinnedSecond = StackClusterOrder(clusterKey = clusterKey, courseIds = listOf("second"))

        val items = calculateSingleSchedulables(
            mergedCourses = listOf(
                block(first, isDemoted = false, cluster = cluster),
                block(second, isDemoted = false, cluster = cluster)
            ),
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true,
            stackClusterOrders = listOf(pinnedSecond)
        )

        val firstItem = items.single { it.courseWrapper.course.id == "first" }
        val secondItem = items.single { it.courseWrapper.course.id == "second" }

        assertTrue(secondItem.isStackTop)
        assertFalse(firstItem.isStackTop)
        assertEquals(0, secondItem.stackRank)
        assertEquals(1, firstItem.stackRank)
        assertEquals(2, secondItem.conflictCount)
        assertEquals(2, secondItem.stackCount)
    }

    @Test
    fun transitiveOverlapDoesNotMergeNonOverlappingCoursesIntoSameStack() {
        val math = courseWithWeeks("math", "高等数学", listOf(10), day = 3, startSection = 3, endSection = 4)
        val ai = courseWithWeeks("ai", "人工智能", listOf(10), day = 3, startSection = 3, endSection = 5)
        // 11:45 - 13:00 与 ai 第 5 节（11:30 - 12:15）真实重叠 30 分钟（0.667 节）
        val exam = courseWithWeeks(
            id = "exam",
            name = "[考试] C语言阶段考试",
            weeks = listOf(10),
            day = 3,
            startSection = null,
            endSection = null,
            isCustomTime = true,
            customStartTime = "11:45",
            customEndTime = "13:00"
        )
        // 即使上游传入了包含三者的传递 cluster，堆叠布局也只把真正互叠的 math+ai 分为一组
        val transitiveCluster = listOf(math, ai, exam)
        val merged = listOf(
            block(math, isDemoted = false, cluster = transitiveCluster, day = 3, startSection = 2f, endSection = 4f, subColumn = 0f, totalColumns = 2f),
            block(ai, isDemoted = false, cluster = transitiveCluster, day = 3, startSection = 2f, endSection = 5f, subColumn = 1f, totalColumns = 2f),
            block(exam, isDemoted = false, cluster = transitiveCluster, day = 3, startSection = 4.333f, endSection = 5f, subColumn = 0f, totalColumns = 2f)
        )

        val defaultStacked = calculateSingleSchedulables(
            mergedCourses = merged,
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true
        )
        val mathDefault = defaultStacked.single { it.courseWrapper.course.id == "math" }
        val aiDefault = defaultStacked.single { it.courseWrapper.course.id == "ai" }
        val examDefault = defaultStacked.single { it.courseWrapper.course.id == "exam" }

        assertEquals(2, mathDefault.stackCount)
        assertEquals(2, mathDefault.conflictCount)
        assertEquals(mathDefault.stackClusterKey, aiDefault.stackClusterKey)
        assertEquals(setOf("math", "ai"), mathDefault.parentBlock.clusterCourses.map { it.course.id }.toSet())

        // 考试仅与 ai 第 5 节尾显著重叠，不应被串进 math 的堆叠组或徽标
        assertEquals(1, examDefault.stackCount)
        assertEquals(1, examDefault.conflictCount)
        assertFalse(examDefault.isStackTop)
        assertEquals("", examDefault.stackClusterKey)
        assertEquals(listOf("exam"), examDefault.parentBlock.clusterCourses.map { it.course.id })
        // 默认 top 为 math(3-4)，不与 exam 重叠，因此各自独占全宽
        assertEquals(1, mathDefault.subColumnCount)
        assertEquals(1, examDefault.subColumnCount)

        // 若用户把 ai(3-5) 置顶，ai 与 exam 在第 5 节重叠 30 分钟，二者应并排分列显示而非堆叠混组
        val aiTopOrder = StackClusterOrder(
            clusterKey = StackOrderUtils.clusterKey(3, listOf("math", "ai")),
            courseIds = listOf("ai", "math")
        )
        val aiTopStacked = calculateSingleSchedulables(
            mergedCourses = merged,
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true,
            stackClusterOrders = listOf(aiTopOrder)
        )
        val aiTopItem = aiTopStacked.single { it.courseWrapper.course.id == "ai" }
        val examSideItem = aiTopStacked.single { it.courseWrapper.course.id == "exam" }

        assertTrue(aiTopItem.isStackTop)
        assertEquals(2, aiTopItem.conflictCount)
        assertEquals(2, aiTopItem.subColumnCount)
        assertEquals(2, examSideItem.subColumnCount)
        assertNotEquals(aiTopItem.subColumnIndex, examSideItem.subColumnIndex)
    }

    @Test
    fun fifteenMinuteTailTouchExamDoesNotStackOrNarrowMainCourses() {
        val math = courseWithWeeks("math", "高等数学A(I)上", listOf(18), day = 3, startSection = 3, endSection = 5)
        val ai = courseWithWeeks("ai", "人工智能导论及其Python应用", listOf(18), day = 3, startSection = 3, endSection = 4)
        val exam = courseWithWeeks(
            id = "exam",
            name = "[考试] C语言阶段考试",
            weeks = listOf(18),
            day = 3,
            startSection = null,
            endSection = null,
            isCustomTime = true,
            customStartTime = "12:00",
            customEndTime = "13:15"
        )
        // 即使上游传入污染过的 3 项 cluster，堆叠布局也按 >=20 分钟阈值剔除 15 分钟擦边考试
        val pollutedCluster = listOf(math, ai, exam)
        val items = calculateSingleSchedulables(
            mergedCourses = listOf(
                block(math, isDemoted = false, cluster = pollutedCluster, day = 3, startSection = 2f, endSection = 5f)
                    .copy(startMinutes = 9 * 60 + 50, endMinutes = 12 * 60 + 15),
                block(ai, isDemoted = false, cluster = pollutedCluster, day = 3, startSection = 2f, endSection = 4f)
                    .copy(startMinutes = 9 * 60 + 50, endMinutes = 11 * 60 + 25),
                block(exam, isDemoted = false, cluster = pollutedCluster, day = 3, startSection = 4.667f, endSection = 5f)
                    .copy(startMinutes = 12 * 60, endMinutes = 13 * 60 + 15)
            ),
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true
        )

        val mathItem = items.single { it.courseWrapper.course.id == "math" }
        val aiItem = items.single { it.courseWrapper.course.id == "ai" }
        val examItem = items.single { it.courseWrapper.course.id == "exam" }

        assertTrue(mathItem.isStackTop)
        assertEquals(2, mathItem.stackCount)
        assertEquals(2, mathItem.conflictCount)
        assertEquals(1, mathItem.subColumnCount)
        assertEquals(listOf("math", "ai"), mathItem.parentBlock.clusterCourses.map { it.course.id })
        assertFalse(aiItem.isStackTop)

        assertFalse(examItem.isStackTop)
        assertEquals(1, examItem.stackCount)
        assertEquals(1, examItem.conflictCount)
        assertEquals(1, examItem.subColumnCount)
        assertEquals("", examItem.stackClusterKey)
        assertEquals(listOf("exam"), examItem.parentBlock.clusterCourses.map { it.course.id })
    }

    @Test
    fun nonStackedSideBySideLayoutIsPreserved() {
        val math = courseWithWeeks("math", "高等数学", listOf(10), day = 3, startSection = 3, endSection = 4)
        val ai = courseWithWeeks("ai", "人工智能", listOf(10), day = 3, startSection = 3, endSection = 5)
        val exam = courseWithWeeks("exam", "[考试] C语言阶段考试", listOf(10), day = 3, startSection = null, endSection = null, isCustomTime = true, customStartTime = "12:00", customEndTime = "13:15")
        val merged = listOf(
            block(math, isDemoted = false, cluster = listOf(math, ai), day = 3, startSection = 2f, endSection = 4f, subColumn = 0f, totalColumns = 2f),
            block(ai, isDemoted = false, cluster = listOf(math, ai, exam), day = 3, startSection = 2f, endSection = 5f, subColumn = 1f, totalColumns = 2f),
            block(exam, isDemoted = false, cluster = listOf(ai, exam), day = 3, startSection = 4.667f, endSection = 5f, subColumn = 0f, totalColumns = 2f)
        )

        val items = calculateSingleSchedulables(
            mergedCourses = merged,
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = false
        )
        val mathItem = items.single { it.courseWrapper.course.id == "math" }
        val aiItem = items.single { it.courseWrapper.course.id == "ai" }
        val examItem = items.single { it.courseWrapper.course.id == "exam" }

        assertEquals(0, mathItem.subColumnIndex)
        assertEquals(2, mathItem.subColumnCount)
        assertEquals(1, aiItem.subColumnIndex)
        assertEquals(2, aiItem.subColumnCount)
        assertEquals(0, examItem.subColumnIndex)
        assertEquals(2, examItem.subColumnCount)
        assertTrue(items.all { it.stackCount == 1 && !it.isStackTop })
    }

    @Test
    fun directOverlapWithScheduleEventProducesConflictBadgeAndCleanPopupEntries() {
        val ai = courseWithWeeks("ai", "人工智能", listOf(10), day = 3, startSection = 3, endSection = 5)
        // 11:45 - 13:00 与第 5 节（11:30 - 12:15）真实重叠 30 分钟（>= 20 分钟）
        val exam = courseWithWeeks(
            id = "exam",
            name = "[考试] C语言阶段考试",
            weeks = listOf(10),
            day = 3,
            startSection = null,
            endSection = null,
            isCustomTime = true,
            customStartTime = "11:45",
            customEndTime = "13:00"
        )
        val items = calculateSingleSchedulables(
            mergedCourses = listOf(
                block(ai, isDemoted = false, cluster = listOf(ai, exam), day = 3, startSection = 2f, endSection = 5f),
                block(exam, isDemoted = false, cluster = listOf(ai, exam), day = 3, startSection = 4.333f, endSection = 5f)
            ),
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true
        )

        val top = items.single { it.isStackTop }
        assertEquals(2, top.stackCount)
        assertEquals(2, top.conflictCount)

        val popupEntries = top.parentBlock.clusterCourses.map { wrapper ->
            wrapper.course.toStackOrderEntry(dayText = "周三", sectionSuffix = "节", color = Color.Gray)
        }
        assertEquals(listOf("ai", "exam"), popupEntries.map { it.courseId })
        assertEquals(listOf("周三 · 3-5节", "周三 · 11:45 - 13:00"), popupEntries.map { it.subtitle })
    }

    @Test
    fun separateTimeSlotsWithSameCourseIdsDoNotMergeIntoOneStack() {
        val morningA = courseWithWeeks("a", "课程A", listOf(1), day = 1, startSection = 1, endSection = 2)
        val morningB = courseWithWeeks("b", "课程B", listOf(1), day = 1, startSection = 1, endSection = 2)
        val afternoonA = courseWithWeeks("a", "课程A", listOf(1), day = 1, startSection = 6, endSection = 7)
        val afternoonB = courseWithWeeks("b", "课程B", listOf(1), day = 1, startSection = 6, endSection = 7)

        val items = calculateSingleSchedulables(
            mergedCourses = listOf(
                block(morningA, isDemoted = false, cluster = listOf(morningA, morningB), day = 1, startSection = 0f, endSection = 2f),
                block(morningB, isDemoted = false, cluster = listOf(morningA, morningB), day = 1, startSection = 0f, endSection = 2f),
                block(afternoonA, isDemoted = false, cluster = listOf(afternoonA, afternoonB), day = 1, startSection = 5f, endSection = 7f),
                block(afternoonB, isDemoted = false, cluster = listOf(afternoonA, afternoonB), day = 1, startSection = 5f, endSection = 7f)
            ),
            firstDayOfWeek = 1,
            showWeekends = true,
            stackConflictCourses = true
        )

        assertTrue(items.all { it.stackCount == 2 && it.conflictCount == 2 })
        assertEquals(2, items.count { it.isStackTop })
    }
}