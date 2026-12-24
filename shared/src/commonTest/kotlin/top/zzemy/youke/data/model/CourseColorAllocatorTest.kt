package top.zzemy.youke.data.model

import top.zzemy.youke.data.db.main.Course
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CourseColorAllocatorTest {

    private fun testCourse(
        id: String,
        name: String,
        colorInt: Int,
        day: Int = 1,
        startSection: Int = 1
    ) = Course(
        id = id,
        courseTableId = "table-1",
        name = name,
        teacher = "",
        position = "",
        day = day,
        startSection = startSection,
        endSection = startSection + 1,
        isCustomTime = false,
        customStartTime = null,
        customEndTime = null,
        colorInt = colorInt
    )

    @Test
    fun allocateColors_assignsDistinctColorsWhenPoolSufficient() {
        val existing = mapOf("高等数学" to 2, "大学英语" to 5)
        val newNames = (1..10).map { "新课程$it" }

        val assigned = CourseColorAllocator.allocateColors(
            existingNameToColor = existing,
            courseNames = newNames,
            poolSize = 12
        )

        val allColors = existing.values + assigned.values
        assertEquals(12, allColors.distinct().size)
        assertTrue(assigned.values.all { it in 0 until 12 })
        // 已有颜色 2 和 5 不应被新课程占用
        assertFalse(2 in assigned.values)
        assertFalse(5 in assigned.values)
    }

    @Test
    fun allocateColor_reusesExistingColorForSameCourseName() {
        val existing = mapOf("数据结构" to 7, "操作系统" to 1)

        assertEquals(7, CourseColorAllocator.allocateColor(existing, "数据结构", poolSize = 12))
        assertEquals(7, CourseColorAllocator.allocateColor(existing, "  数据结构  ", poolSize = 12))

        val batch = CourseColorAllocator.allocateColors(
            existingNameToColor = existing,
            courseNames = listOf("数据结构", "计算机网络", " 计算机网络 "),
            poolSize = 12
        )
        assertEquals(7, batch["数据结构"])
        assertEquals(0, batch["计算机网络"])
        assertEquals(1, batch.values.count { it == 0 })
    }

    @Test
    fun allocateColors_picksLeastUsedSmallestIndexWhenPoolExhausted() {
        // 颜色池大小为 4，0..3 均已被各 1 门课使用
        val existing = mapOf(
            "课程A" to 0,
            "课程B" to 1,
            "课程C" to 2,
            "课程D" to 3
        )

        val assigned = CourseColorAllocator.allocateColors(
            existingNameToColor = existing,
            courseNames = listOf("课程E", "课程F", "课程G"),
            poolSize = 4
        )

        // 使用次数均为 1 时并列取最小下标：依次分到 0, 1, 2
        assertEquals(0, assigned["课程E"])
        assertEquals(1, assigned["课程F"])
        assertEquals(2, assigned["课程G"])
    }

    @Test
    fun allocateColors_isDeterministicAcrossInvocations() {
        val existing = mapOf("线性代数" to 4, "离散数学" to 9)
        val targets = listOf("信号与系统", "通信原理", "数字电路", "微机原理")

        val firstRun = CourseColorAllocator.allocateColors(existing, targets, poolSize = 12)
        val secondRun = CourseColorAllocator.allocateColors(existing, targets, poolSize = 12)

        assertEquals(firstRun, secondRun)
    }

    @Test
    fun planAutoAssignDistinctColors_groupsByNameFixesCollisionsAndCountsUpdates() {
        val courses = listOf(
            testCourse(id = "c1", name = "高等数学", colorInt = 0, day = 1, startSection = 1),
            testCourse(id = "c2", name = "高等数学", colorInt = 0, day = 3, startSection = 3),
            testCourse(id = "c3", name = "大学物理", colorInt = 0, day = 2, startSection = 1),
            testCourse(id = "c4", name = "线性代数", colorInt = 0, day = 4, startSection = 1),
            // 同名课程组内颜色不一致（一个 5 一个 6）
            testCourse(id = "c5", name = "英语", colorInt = 5, day = 5, startSection = 1),
            testCourse(id = "c6", name = " 英语 ", colorInt = 6, day = 5, startSection = 3),
            // 颜色越界
            testCourse(id = "c7", name = "体育", colorInt = 99, day = 2, startSection = 5)
        )

        assertTrue(CourseColorAllocator.hasDuplicateCourseColors(courses, poolSize = 12))

        val updates = CourseColorAllocator.planAutoAssignDistinctColors(courses, poolSize = 12)
        // 高等数学保留 0（c1, c2 不变）；c3, c4, c5, c6, c7 均需更新 -> 共 5 条修改
        assertEquals(5, updates.size)
        assertFalse("c1" in updates)
        assertFalse("c2" in updates)

        val finalColorsById = courses.associate { it.id to (updates[it.id] ?: it.colorInt) }
        // 同名课程同色
        assertEquals(finalColorsById["c1"], finalColorsById["c2"])
        assertEquals(finalColorsById["c5"], finalColorsById["c6"])

        // 5 门不同课程颜色互不重复
        val distinctCourseColors = listOf(
            finalColorsById.getValue("c1"),
            finalColorsById.getValue("c3"),
            finalColorsById.getValue("c4"),
            finalColorsById.getValue("c5"),
            finalColorsById.getValue("c7")
        )
        assertEquals(5, distinctCourseColors.distinct().size)
        assertTrue(distinctCourseColors.all { it in 0 until 12 })

        // 应用更新后不再有重复颜色
        val updatedCourses = courses.map { it.copy(colorInt = updates[it.id] ?: it.colorInt) }
        assertFalse(CourseColorAllocator.hasDuplicateCourseColors(updatedCourses, poolSize = 12))
        assertTrue(CourseColorAllocator.planAutoAssignDistinctColors(updatedCourses, poolSize = 12).isEmpty())
    }

    @Test
    fun planAutoAssignDistinctColors_returnsEmptyWhenAlreadyUnique() {
        val courses = listOf(
            testCourse(id = "c1", name = "高等数学", colorInt = 3, day = 1),
            testCourse(id = "c2", name = "高等数学", colorInt = 3, day = 3),
            testCourse(id = "c3", name = "数据结构", colorInt = 8, day = 2),
            testCourse(id = "c4", name = "计算机网络", colorInt = 11, day = 4)
        )

        assertFalse(CourseColorAllocator.hasDuplicateCourseColors(courses, poolSize = 12))
        val updates = CourseColorAllocator.planAutoAssignDistinctColors(courses, poolSize = 12)
        assertTrue(updates.isEmpty())
    }
}
