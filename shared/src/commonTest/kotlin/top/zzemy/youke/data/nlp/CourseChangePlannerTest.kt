package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CourseChangePlannerTest {

    private fun sampleGraphicsCourse(weeks: List<Int> = listOf(15, 16)): CourseWithWeeks {
        val course = Course(
            id = "course-gfx-1",
            courseTableId = "table-njupt",
            name = "计算机图形学",
            teacher = "张老师",
            position = "教4-415",
            day = 4,
            startSection = 3,
            endSection = 4,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 5,
            remark = "带电脑",
            credit = 3.0f
        )
        return CourseWithWeeks(
            course = course,
            weeks = weeks.map { CourseWeek(courseId = course.id, weekNumber = it) }
        )
    }

    @Test
    fun reschedulesMultiWeekCourseSplittingTargetWeekAndPreservingOtherWeeks() {
        val existing = sampleGraphicsCourse(weeks = listOf(15, 16))
        val change = AiParsedCourseChange(
            action = CourseChangeAction.RESCHEDULE,
            courseName = "计算机图形学",
            fromWeek = 16,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4,
            toWeek = 17,
            toDay = 5,
            toStartSection = 10,
            toEndSection = 11,
            location = "教4-415"
        )

        var seq = 0
        val plan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(existing),
            changes = listOf(change),
            courseTableId = "table-njupt",
            idGenerator = { "id-${++seq}" }
        )

        assertEquals(1, plan.appliedCount)
        assertTrue(plan.skippedItems.isEmpty())
        assertEquals(2, plan.operations.size)

        val updateWeeks = plan.operations[0] as CourseChangeDbOperation.UpdateCourseWeeks
        assertEquals("course-gfx-1", updateWeeks.courseId)
        assertEquals(listOf(15), updateWeeks.weekNumbers)

        val insert = plan.operations[1] as CourseChangeDbOperation.InsertCourse
        assertEquals("table-njupt", insert.course.courseTableId)
        assertEquals("计算机图形学", insert.course.name)
        assertEquals("张老师", insert.course.teacher)
        assertEquals("教4-415", insert.course.position)
        assertEquals(5, insert.course.day)
        assertEquals(10, insert.course.startSection)
        assertEquals(11, insert.course.endSection)
        assertEquals(5, insert.course.colorInt)
        assertEquals("带电脑", insert.course.remark)
        assertEquals(3.0f, insert.course.credit)
        assertEquals(listOf(17), insert.weekNumbers)
        assertEquals("18:30-20:05", CourseChangePlanner.sectionTimeText(10, 11))
    }

    @Test
    fun reschedulesSingleWeekCourseInPlace() {
        val existing = sampleGraphicsCourse(weeks = listOf(16))
        val change = AiParsedCourseChange(
            action = CourseChangeAction.RESCHEDULE,
            courseName = "计算机图形学",
            fromWeek = 16,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4,
            toWeek = 17,
            toDay = 5,
            toStartSection = 10,
            toEndSection = 11,
            location = null
        )

        var seq = 0
        val plan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(existing),
            changes = listOf(change),
            courseTableId = "table-njupt",
            idGenerator = { "id-${++seq}" }
        )

        assertEquals(1, plan.appliedCount)
        assertEquals(2, plan.operations.size)
        val updateCourse = plan.operations[0] as CourseChangeDbOperation.UpdateCourse
        assertEquals("course-gfx-1", updateCourse.course.id)
        assertEquals(5, updateCourse.course.day)
        assertEquals(10, updateCourse.course.startSection)
        assertEquals(11, updateCourse.course.endSection)
        assertEquals("教4-415", updateCourse.course.position)

        val updateWeeks = plan.operations[1] as CourseChangeDbOperation.UpdateCourseWeeks
        assertEquals("course-gfx-1", updateWeeks.courseId)
        assertEquals(listOf(17), updateWeeks.weekNumbers)
    }

    @Test
    fun cancelsSingleWeekFromMultiWeekAndDeletesWhenLastWeekRemoved() {
        val multiWeek = sampleGraphicsCourse(weeks = listOf(16, 17))
        val cancel17 = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "计算机图形学",
            fromWeek = 17,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4
        )
        val multiPlan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(multiWeek),
            changes = listOf(cancel17),
            idGenerator = { "p1" }
        )
        assertEquals(1, multiPlan.appliedCount)
        assertEquals(1, multiPlan.operations.size)
        val updateWeeks = multiPlan.operations.single() as CourseChangeDbOperation.UpdateCourseWeeks
        assertEquals(listOf(16), updateWeeks.weekNumbers)

        val singleWeek = sampleGraphicsCourse(weeks = listOf(17))
        val singlePlan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(singleWeek),
            changes = listOf(cancel17),
            idGenerator = { "p2" }
        )
        assertEquals(1, singlePlan.appliedCount)
        assertEquals(1, singlePlan.operations.size)
        val deleteOp = singlePlan.operations.single() as CourseChangeDbOperation.DeleteCourse
        assertEquals("course-gfx-1", deleteOp.courseId)
    }

    @Test
    fun addsSingleWeekCourseInheritingOrUsingDefaults() {
        val addChange = AiParsedCourseChange(
            action = CourseChangeAction.ADD,
            courseName = "计算机图形学",
            toWeek = 17,
            toDay = 5,
            toStartSection = 10,
            toEndSection = 11,
            location = "教4-415"
        )

        var seq = 0
        val newCoursePlan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = emptyList(),
            changes = listOf(addChange),
            courseTableId = "table-njupt",
            idGenerator = { "add-${++seq}" }
        )
        assertEquals(1, newCoursePlan.appliedCount)
        val insertedNew = newCoursePlan.operations.single() as CourseChangeDbOperation.InsertCourse
        assertEquals("计算机图形学", insertedNew.course.name)
        assertEquals("table-njupt", insertedNew.course.courseTableId)
        assertEquals(5, insertedNew.course.day)
        assertEquals(10, insertedNew.course.startSection)
        assertEquals(11, insertedNew.course.endSection)
        assertEquals("教4-415", insertedNew.course.position)
        assertEquals(listOf(17), insertedNew.weekNumbers)
        assertTrue(insertedNew.course.colorInt in 0..11)

        val existing = sampleGraphicsCourse(weeks = listOf(15, 16))
        seq = 0
        val inheritPlan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(existing),
            changes = listOf(addChange),
            courseTableId = "table-njupt",
            idGenerator = { "add-${++seq}" }
        )
        val insertedInherited = inheritPlan.operations.single() as CourseChangeDbOperation.InsertCourse
        assertEquals(5, insertedInherited.course.colorInt)
        assertEquals("张老师", insertedInherited.course.teacher)
        assertEquals(3.0f, insertedInherited.course.credit)
    }

    @Test
    fun changesLocationSplittingOnlyTargetWeek() {
        val existing = sampleGraphicsCourse(weeks = listOf(16, 17)).let { item ->
            item.copy(
                course = item.course.copy(day = 5, startSection = 10, endSection = 11)
            )
        }
        val changeLoc = AiParsedCourseChange(
            action = CourseChangeAction.CHANGE_LOCATION,
            courseName = "计算机图形学",
            fromWeek = 17,
            fromDay = 5,
            fromStartSection = 10,
            fromEndSection = 11,
            location = "教2-101"
        )

        var seq = 0
        val plan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(existing),
            changes = listOf(changeLoc),
            courseTableId = "table-njupt",
            idGenerator = { "loc-${++seq}" }
        )

        assertEquals(1, plan.appliedCount)
        assertEquals(2, plan.operations.size)
        val updateWeeks = plan.operations[0] as CourseChangeDbOperation.UpdateCourseWeeks
        assertEquals(listOf(16), updateWeeks.weekNumbers)

        val insert = plan.operations[1] as CourseChangeDbOperation.InsertCourse
        assertEquals("教2-101", insert.course.position)
        assertEquals(5, insert.course.day)
        assertEquals(10, insert.course.startSection)
        assertEquals(11, insert.course.endSection)
        assertEquals("张老师", insert.course.teacher)
        assertEquals(5, insert.course.colorInt)
        assertEquals(listOf(17), insert.weekNumbers)
    }

    @Test
    fun unmatchedCourseOrWeekIsNotApplicableAndProducesNoOperations() {
        val existing = sampleGraphicsCourse(weeks = listOf(15))
        val wrongCourse = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "量子力学",
            fromWeek = 15,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4
        )
        val wrongWeek = AiParsedCourseChange(
            action = CourseChangeAction.RESCHEDULE,
            courseName = "计算机图形学",
            fromWeek = 16,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4,
            toWeek = 17,
            toDay = 5,
            toStartSection = 10,
            toEndSection = 11
        )

        var seq = 0
        val plan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(existing),
            changes = listOf(wrongCourse, wrongWeek),
            courseTableId = "table-njupt",
            idGenerator = { "u-${++seq}" }
        )

        assertEquals(0, plan.appliedCount)
        assertTrue(plan.operations.isEmpty())
        assertEquals(2, plan.skippedItems.size)
        assertFalse(plan.skippedItems[0].canApply)
        assertNull(plan.skippedItems[0].matchedCourseId)
        assertTrue(plan.skippedItems[0].mismatchReason!!.contains("未匹配到本地课程"))
        assertFalse(plan.skippedItems[1].canApply)
        assertTrue(plan.skippedItems[1].mismatchReason!!.contains("第16周"))
    }
}
