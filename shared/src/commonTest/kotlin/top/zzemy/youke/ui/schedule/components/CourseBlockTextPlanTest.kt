package top.zzemy.youke.ui.schedule.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CourseBlockTextPlanTest {

    @Test
    fun `full height keeps entire course name and all secondary lines`() {
        val plan = planCourseBlockText(
            lineBottomsPx = listOf(16f, 32f, 48f),
            contentHeightPx = 120f,
            allowSecondary = true,
            timeHeightPx = 12f,
            locationHeightPx = 12f,
            teacherHeightPx = 12f
        )

        assertEquals(3, plan.courseNameMaxLines)
        assertTrue(plan.showLocation)
        assertTrue(plan.showTime)
        assertTrue(plan.showTeacher)
    }

    @Test
    fun `tight height prioritizes complete course name and drops lower priority secondary lines`() {
        // 4 lines of course name = 64px, contentHeight = 82px -> 18px left, enough for 1 secondary line (location) only
        val plan = planCourseBlockText(
            lineBottomsPx = listOf(16f, 32f, 48f, 64f),
            contentHeightPx = 82f,
            allowSecondary = true,
            timeHeightPx = 12f,
            locationHeightPx = 12f,
            teacherHeightPx = 12f
        )

        assertEquals(4, plan.courseNameMaxLines)
        assertTrue(plan.showLocation)
        assertFalse(plan.showTime)
        assertFalse(plan.showTeacher)
    }

    @Test
    fun `overflowing course name gets all fitting lines instead of clamping to 1 or 2 lines`() {
        val plan = planCourseBlockText(
            lineBottomsPx = listOf(16f, 32f, 48f, 64f, 80f, 96f),
            contentHeightPx = 85f,
            allowSecondary = true,
            timeHeightPx = 12f,
            locationHeightPx = 12f,
            teacherHeightPx = 12f
        )

        assertEquals(5, plan.courseNameMaxLines)
        assertFalse(plan.showLocation)
        assertFalse(plan.showTime)
        assertFalse(plan.showTeacher)
    }

    @Test
    fun `compact block hides secondary info while still allowing multiple course name lines`() {
        val plan = planCourseBlockText(
            lineBottomsPx = listOf(16f, 32f, 48f),
            contentHeightPx = 36f,
            allowSecondary = false,
            timeHeightPx = 12f,
            locationHeightPx = 12f,
            teacherHeightPx = 12f
        )

        assertEquals(2, plan.courseNameMaxLines)
        assertFalse(plan.showLocation)
        assertFalse(plan.showTime)
        assertFalse(plan.showTeacher)
    }

    @Test
    fun `item spacing is accounted for when allocating secondary lines`() {
        // Name takes 40px out of 68px -> 28px remaining.
        // With 4px spacing + 12px item = 16px per secondary item: 1 fits (12px left < 16px).
        val plan = planCourseBlockText(
            lineBottomsPx = listOf(20f, 40f),
            contentHeightPx = 68f,
            allowSecondary = true,
            timeHeightPx = null,
            locationHeightPx = 12f,
            teacherHeightPx = 12f,
            itemSpacingPx = 4f
        )

        assertEquals(2, plan.courseNameMaxLines)
        assertTrue(plan.showLocation)
        assertFalse(plan.showTeacher)
    }

    @Test
    fun `tiny block safely returns at least one line for course name`() {
        val plan = planCourseBlockText(
            lineBottomsPx = listOf(16f, 32f),
            contentHeightPx = 8f,
            allowSecondary = true,
            timeHeightPx = 12f,
            locationHeightPx = 12f,
            teacherHeightPx = 12f
        )

        assertEquals(1, plan.courseNameMaxLines)
        assertFalse(plan.showLocation)
        assertFalse(plan.showTime)
        assertFalse(plan.showTeacher)
    }
}
