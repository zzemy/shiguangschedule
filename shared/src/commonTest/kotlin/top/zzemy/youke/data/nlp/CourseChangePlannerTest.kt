package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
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
        assertEquals("18:30-20:10", CourseChangePlanner.sectionTimeText(10, 11))
        assertEquals("13:45-15:20", CourseChangePlanner.sectionTimeText(6, 7))
        assertEquals("15:35-17:10", CourseChangePlanner.sectionTimeText(8, 9))
        assertEquals("20:20-21:05", CourseChangePlanner.sectionTimeText(12, 12))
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

    @Test
    fun parsesOddEvenAndMultiRangeWeekExpressions() {
        assertEquals((1..16).toList(), CourseChangePlanner.parseWeeksText("1-16周"))
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), CourseChangePlanner.parseWeeksText("1-16单周"))
        assertEquals(listOf(2, 4, 6, 8, 10, 12, 14, 16), CourseChangePlanner.parseWeeksText("1-16周（双）"))
        assertEquals(
            listOf(1, 3, 5, 7, 10, 12, 14, 16),
            CourseChangePlanner.parseWeeksText("1-8单, 9-16双")
        )
        assertEquals(listOf(1, 3, 5, 9), CourseChangePlanner.parseWeeksText("第1、3、5、9周"))
        assertTrue(CourseChangePlanner.parseWeeksText("每周三").isEmpty())
    }

    @Test
    fun addCourseAllocatesDistinctColorAndRequiresExplicitWeeks() {
        val existing = sampleGraphicsCourse(weeks = (1..16).toList()) // colorInt = 5
        val addCourse = AiParsedCourseChange(
            action = CourseChangeAction.ADD_COURSE,
            courseName = "人工智能导论",
            toDay = 3,
            toStartSection = 3,
            toEndSection = 4,
            weeks = CourseChangePlanner.parseWeeksText("1-16单周"),
            location = "教2-101",
            teacher = "龙显忠"
        )

        var seq = 0
        val plan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(existing),
            changes = listOf(addCourse),
            courseTableId = "table-njupt",
            idGenerator = { "new-${++seq}" }
        )

        assertEquals(1, plan.appliedCount)
        val inserted = plan.operations.single() as CourseChangeDbOperation.InsertCourse
        assertEquals("人工智能导论", inserted.course.name)
        assertEquals(3, inserted.course.day)
        assertEquals(3, inserted.course.startSection)
        assertEquals(4, inserted.course.endSection)
        assertEquals("教2-101", inserted.course.position)
        assertEquals("龙显忠", inserted.course.teacher)
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), inserted.weekNumbers)
        assertNotEquals(existing.course.colorInt, inserted.course.colorInt)

        val missingWeeks = addCourse.copy(weeks = null, weeksText = null)
        val missingPreview = CourseChangePlanner.previewChanges(
            coursesWithWeeks = listOf(existing),
            changes = listOf(missingWeeks),
            courseTableId = "table-njupt",
            idGenerator = { "m-${++seq}" }
        ).single()
        assertFalse(missingPreview.canApply)
        assertTrue(missingPreview.mismatchReason!!.contains("周次"))
    }

    @Test
    fun addCourseWarnsOnSameNameConflictWhileRemainingApplicable() {
        val existing = sampleGraphicsCourse(weeks = (1..16).toList())
        val conflictingSameName = AiParsedCourseChange(
            action = CourseChangeAction.ADD_COURSE,
            courseName = "计算机图形学",
            toDay = 4,
            toStartSection = 3,
            toEndSection = 4,
            weeks = (1..8).toList(),
            location = "教4-415"
        )

        var seq = 0
        val preview = CourseChangePlanner.previewChanges(
            coursesWithWeeks = listOf(existing),
            changes = listOf(conflictingSameName),
            courseTableId = "table-njupt",
            idGenerator = { "c-${++seq}" }
        ).single()

        assertTrue(preview.canApply)
        assertNotNull(preview.warningMessage)
        assertTrue(preview.warningMessage.contains("同名课程"))
        assertTrue(preview.warningMessage.contains("冲突"))
    }

    @Test
    fun deleteCourseDeletesAllMatchingSlotsAndRejectsMissingOrAmbiguous() {
        val gfxMon = sampleGraphicsCourse(weeks = listOf(1, 2, 3))
        val gfxWed = CourseWithWeeks(
            course = gfxMon.course.copy(id = "course-gfx-2", day = 3, startSection = 1, endSection = 2),
            weeks = listOf(4, 5).map { CourseWeek("course-gfx-2", it) }
        )
        val otherMath1 = CourseWithWeeks(
            course = gfxMon.course.copy(id = "c-math-1", name = "高等数学", day = 1),
            weeks = listOf(CourseWeek("c-math-1", 1))
        )
        val otherMath2 = CourseWithWeeks(
            course = gfxMon.course.copy(id = "c-math-2", name = "离散数学", day = 2),
            weeks = listOf(CourseWeek("c-math-2", 1))
        )

        val deleteGfx = AiParsedCourseChange(
            action = CourseChangeAction.DELETE_COURSE,
            courseName = "  计算机图形学  "
        )
        var seq = 0
        val previews = CourseChangePlanner.previewChanges(
            coursesWithWeeks = listOf(gfxMon, gfxWed, otherMath1, otherMath2),
            changes = listOf(deleteGfx),
            idGenerator = { "d-${++seq}" }
        )
        assertTrue(previews.single().canApply)
        assertTrue(previews.single().originalSummary!!.contains("2 个时段"))

        val deletePlan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(gfxMon, gfxWed, otherMath1, otherMath2),
            changes = listOf(deleteGfx),
            idGenerator = { "d-${++seq}" }
        )
        assertEquals(1, deletePlan.appliedCount)
        assertEquals(2, deletePlan.operations.size)
        assertEquals(
            setOf("course-gfx-1", "course-gfx-2"),
            deletePlan.operations.map { (it as CourseChangeDbOperation.DeleteCourse).courseId }.toSet()
        )

        val missingAndAmbiguous = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = listOf(otherMath1, otherMath2),
            changes = listOf(
                AiParsedCourseChange(action = CourseChangeAction.DELETE_COURSE, courseName = "量子计算"),
                AiParsedCourseChange(action = CourseChangeAction.DELETE_COURSE, courseName = "数学")
            ),
            idGenerator = { "d-${++seq}" }
        )
        assertEquals(0, missingAndAmbiguous.appliedCount)
        assertTrue(missingAndAmbiguous.operations.isEmpty())
        assertEquals(2, missingAndAmbiguous.skippedItems.size)
        assertTrue(missingAndAmbiguous.skippedItems[0].mismatchReason!!.contains("未在当前课表中找到"))
        assertTrue(missingAndAmbiguous.skippedItems[1].mismatchReason!!.contains("多门相近课程"))
    }

    @Test
    fun examChangeSupportsMatchDisambiguationUpdateAndCancel() {
        val gfxExam = ScheduleEvent(
            id = "exam-gfx",
            courseTableId = "table-njupt",
            title = "计算机图形学",
            type = "EXAM",
            date = "2026-12-25",
            startTime = "14:00",
            endTime = "16:00",
            location = "教1-101"
        )
        val mathExam1 = ScheduleEvent(
            id = "exam-math-1",
            courseTableId = "table-njupt",
            title = "高等数学",
            type = "EXAM",
            date = "2026-12-28",
            startTime = "09:00",
            endTime = "11:00",
            location = "教2-201"
        )
        val mathExam2 = ScheduleEvent(
            id = "exam-math-2",
            courseTableId = "table-njupt",
            title = "高等数学",
            type = "EXAM",
            date = "2027-01-04",
            startTime = "09:00",
            endTime = "11:00",
            location = "教3-301"
        )
        val linearExam = ScheduleEvent(
            id = "exam-la",
            courseTableId = "table-njupt",
            title = "线性代数",
            type = "EXAM",
            date = "2026-12-25",
            startTime = "09:00",
            endTime = "11:00",
            location = "教2-101"
        )

        val updateGfx = AiParsedCourseChange(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = "计算机图形学考试",
            examCancel = false,
            toDate = "2026-12-26",
            toStartTime = "09:00",
            location = "教2-101"
        )
        val cancelLa = AiParsedCourseChange(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = "线代",
            examCancel = true,
            fromDate = "2026-12-25"
        )
        val ambiguousMath = AiParsedCourseChange(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = "高等数学",
            examCancel = true
        )
        val disambiguatedMath = AiParsedCourseChange(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = "高等数学",
            examCancel = false,
            fromDate = "2027-01-04",
            location = "教4-101"
        )
        val missingExam = AiParsedCourseChange(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = "编译原理",
            examCancel = true
        )

        var seq = 0
        val plan = CourseChangePlanner.planCourseChanges(
            coursesWithWeeks = emptyList(),
            changes = listOf(updateGfx, cancelLa, ambiguousMath, disambiguatedMath, missingExam),
            courseTableId = "table-njupt",
            existingExams = listOf(gfxExam, mathExam1, mathExam2, linearExam),
            today = LocalDate(2026, 12, 24),
            idGenerator = { "ex-${++seq}" }
        )

        assertEquals(3, plan.appliedCount)
        assertEquals(2, plan.skippedItems.size)
        assertTrue(plan.skippedItems[0].mismatchReason!!.contains("2 场"))
        assertTrue(plan.skippedItems[1].mismatchReason!!.contains("未在本地已导入考试中找到"))

        assertEquals(3, plan.examOperations.size)
        val updatedGfxOp = plan.examOperations[0] as ExamChangeDbOperation.UpdateExam
        assertEquals("exam-gfx", updatedGfxOp.event.id)
        assertEquals("2026-12-26", updatedGfxOp.event.date)
        assertEquals("09:00", updatedGfxOp.event.startTime)
        assertNull(updatedGfxOp.event.endTime)
        assertEquals("教2-101", updatedGfxOp.event.location)

        val cancelledLaOp = plan.examOperations[1] as ExamChangeDbOperation.DeleteExam
        assertEquals("exam-la", cancelledLaOp.event.id)

        val updatedMathOp = plan.examOperations[2] as ExamChangeDbOperation.UpdateExam
        assertEquals("exam-math-2", updatedMathOp.event.id)
        assertEquals("教4-101", updatedMathOp.event.location)
    }

    @Test
    fun rejectsAmbiguousMultiSlotCourseAndHandlesCustomTimeAndNoOpAndCancelledExam() {
        val gfxMon = sampleGraphicsCourse(weeks = listOf(16))
        val gfxMonSecondSlot = CourseWithWeeks(
            course = gfxMon.course.copy(id = "course-gfx-2", startSection = 6, endSection = 7),
            weeks = listOf(CourseWeek("course-gfx-2", 16))
        )
        val ambiguousCancel = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "计算机图形学",
            fromWeek = 16,
            fromDay = 4
        )
        val ambiguousPreview = CourseChangePlanner.previewChanges(
            coursesWithWeeks = listOf(gfxMon, gfxMonSecondSlot),
            changes = listOf(ambiguousCancel)
        ).single()
        assertFalse(ambiguousPreview.canApply)
        assertTrue(ambiguousPreview.mismatchReason!!.contains("2 个"))

        // 自定义时间课程：节次不重叠拒绝，重叠命中且保留自定义时间摘要
        val customCourse = CourseWithWeeks(
            course = Course(
                id = "c-custom",
                courseTableId = "table-1",
                name = "创新研讨课",
                teacher = "刘老师",
                position = "教1-102",
                day = 2,
                startSection = null,
                endSection = null,
                isCustomTime = true,
                customStartTime = "14:00",
                customEndTime = "16:00",
                colorInt = 1
            ),
            weeks = listOf(CourseWeek("c-custom", 16))
        )
        val customMismatch = AiParsedCourseChange(
            action = CourseChangeAction.CHANGE_LOCATION,
            courseName = "创新研讨课",
            fromWeek = 16,
            fromDay = 2,
            fromStartSection = 1,
            fromEndSection = 2,
            location = "教2-201"
        )
        val customMismatchPreview = CourseChangePlanner.previewChanges(
            coursesWithWeeks = listOf(customCourse),
            changes = listOf(customMismatch)
        ).single()
        assertFalse(customMismatchPreview.canApply)

        val customMatch = AiParsedCourseChange(
            action = CourseChangeAction.CHANGE_LOCATION,
            courseName = "创新研讨课",
            fromWeek = 16,
            fromDay = 2,
            fromStartSection = 6,
            fromEndSection = 7,
            location = "教2-201"
        )
        val customMatchPreview = CourseChangePlanner.previewChanges(
            coursesWithWeeks = listOf(customCourse),
            changes = listOf(customMatch)
        ).single()
        assertTrue(customMatchPreview.canApply)
        assertTrue(customMatchPreview.targetSummary!!.contains("14:00-16:00"))
        assertTrue(customMatchPreview.targetSummary!!.contains("教2-201"))

        // 无实质变更（同时间同地点）与已取消考试拒绝
        val noOpLoc = AiParsedCourseChange(
            action = CourseChangeAction.CHANGE_LOCATION,
            courseName = "计算机图形学",
            fromWeek = 16,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4,
            location = "教4-415"
        )
        assertFalse(CourseChangePlanner.previewChanges(listOf(gfxMon), listOf(noOpLoc)).single().canApply)

        val cancelledExam = ScheduleEvent(
            id = "ex-cancelled",
            courseTableId = "table-1",
            title = "物理实验（已取消）",
            type = "EXAM",
            date = "2026-12-29",
            startTime = "09:00",
            endTime = "11:00"
        )
        val cancelAgain = AiParsedCourseChange(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = "物理实验",
            examCancel = true
        )
        val cancelPreview = CourseChangePlanner.previewChanges(
            coursesWithWeeks = emptyList(),
            changes = listOf(cancelAgain),
            existingExams = listOf(cancelledExam)
        ).single()
        assertFalse(cancelPreview.canApply)
        assertTrue(cancelPreview.mismatchReason!!.contains("取消"))
    }
}
