package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiScheduleApplierTest {

    private fun sampleCourses(): List<CourseWithWeeks> {
        val course = Course(
            id = "course-1",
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
            colorInt = 2,
            remark = null,
            credit = 3f
        )
        return listOf(
            CourseWithWeeks(
                course = course,
                weeks = listOf(16, 17).map { CourseWeek(course.id, it) }
            )
        )
    }

    private fun sampleCandidate(): AiScheduleCandidate = AiScheduleCandidate(
        id = "cand-1",
        title = "实验报告提交",
        type = SmartScheduleParser.TYPE_DAILY,
        date = LocalDate(2026, 12, 25),
        startTime = "20:00",
        endTime = null,
        isAllDay = false,
        location = null,
        teacher = null,
        detail = null
    )

    @Test
    fun plansSelectedEventsAndCourseChangesTogether() {
        val change = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "计算机图形学",
            fromWeek = 16,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4
        )

        val plan = AiScheduleApplier.planApply(
            tableId = "table-1",
            selectedCandidates = listOf(sampleCandidate()),
            selectedCourseChanges = listOf(change),
            allCourseChanges = listOf(change),
            latestCourses = sampleCourses()
        )

        assertEquals(1, plan.eventsToInsert.size)
        assertEquals("table-1", plan.eventsToInsert.single().courseTableId)
        assertEquals("实验报告提交", plan.eventsToInsert.single().title)
        assertEquals(1, plan.appliedChangesCount)
        assertTrue(plan.courseOperations.isNotEmpty())
        assertNull(plan.errorMessage)
        assertNull(plan.refreshedCourseChanges)
    }

    @Test
    fun handlesStaleCourseChangeWithoutDroppingSelectedEvents() {
        val staleChange = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "不存在的课程",
            fromWeek = 16,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4
        )

        val plan = AiScheduleApplier.planApply(
            tableId = "table-1",
            selectedCandidates = listOf(sampleCandidate()),
            selectedCourseChanges = listOf(staleChange),
            allCourseChanges = listOf(staleChange),
            latestCourses = sampleCourses()
        )

        assertEquals(1, plan.eventsToInsert.size)
        assertEquals(0, plan.appliedChangesCount)
        assertTrue(plan.courseOperations.isEmpty())
        assertNotNull(plan.errorMessage)
        assertTrue(plan.errorMessage.contains("失效"))
        assertNotNull(plan.refreshedCourseChanges)
        assertEquals(1, plan.refreshedCourseChanges.size)
        assertEquals(false, plan.refreshedCourseChanges.single().canApply)
    }

    @Test
    fun returnsEmptyPlanWhenNothingSelected() {
        val plan = AiScheduleApplier.planApply(
            tableId = "table-1",
            selectedCandidates = emptyList(),
            selectedCourseChanges = emptyList(),
            allCourseChanges = emptyList(),
            latestCourses = emptyList()
        )

        assertTrue(plan.eventsToInsert.isEmpty())
        assertTrue(plan.courseOperations.isEmpty())
        assertTrue(plan.examOperations.isEmpty())
        assertEquals(0, plan.appliedChangesCount)
        assertNull(plan.errorMessage)
    }

    @Test
    fun plansExamUpdateAndCancelOperationsForPersistence() {
        val existingExam1 = ScheduleEvent(
            id = "exam-1",
            courseTableId = "table-1",
            title = "计算机图形学",
            type = "EXAM",
            date = "2026-12-26",
            startTime = "14:00",
            endTime = "16:00",
            location = "教1-101"
        )
        val existingExam2 = ScheduleEvent(
            id = "exam-2",
            courseTableId = "table-1",
            title = "线性代数",
            type = "EXAM",
            date = "2026-12-25",
            startTime = "09:00",
            endTime = "11:00",
            location = "教2-101"
        )
        val updateChange = AiParsedCourseChange(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = "计算机图形学",
            examCancel = false,
            toDate = "2026-12-27",
            toStartTime = "09:00",
            toEndTime = "11:00",
            location = "教2-101"
        )
        val cancelChange = AiParsedCourseChange(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = "线代",
            examCancel = true,
            fromDate = "2026-12-25"
        )

        val plan = AiScheduleApplier.planApply(
            tableId = "table-1",
            selectedCandidates = emptyList(),
            selectedCourseChanges = listOf(updateChange, cancelChange),
            allCourseChanges = listOf(updateChange, cancelChange),
            latestCourses = sampleCourses(),
            latestExams = listOf(existingExam1, existingExam2),
            today = LocalDate(2026, 12, 24)
        )

        assertEquals(2, plan.appliedChangesCount)
        assertNull(plan.errorMessage)
        assertTrue(plan.courseOperations.isEmpty())
        assertEquals(2, plan.examOperations.size)

        val updateOp = plan.examOperations[0] as ExamChangeDbOperation.UpdateExam
        assertEquals("exam-1", updateOp.event.id)
        assertEquals("2026-12-27", updateOp.event.date)
        assertEquals("09:00", updateOp.event.startTime)
        assertEquals("11:00", updateOp.event.endTime)
        assertEquals("教2-101", updateOp.event.location)

        val deleteOp = plan.examOperations[1] as ExamChangeDbOperation.DeleteExam
        assertEquals("exam-2", deleteOp.event.id)
    }

    @Test
    fun rejectsStalePreviewWhenTableSwitchedOrBlank() {
        val change = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "计算机图形学",
            fromWeek = 16,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4
        )

        val switchedPlan = AiScheduleApplier.planApply(
            tableId = "table-2",
            selectedCandidates = listOf(sampleCandidate()),
            selectedCourseChanges = listOf(change),
            allCourseChanges = listOf(change),
            latestCourses = sampleCourses(),
            expectedCourseTableId = "table-1"
        )
        assertTrue(switchedPlan.isPreviewStale)
        assertTrue(switchedPlan.eventsToInsert.isEmpty())
        assertTrue(switchedPlan.courseOperations.isEmpty())
        assertTrue(switchedPlan.errorMessage!!.contains("预览已失效"))

        val blankTablePlan = AiScheduleApplier.planApply(
            tableId = "",
            selectedCandidates = listOf(sampleCandidate()),
            selectedCourseChanges = emptyList(),
            allCourseChanges = emptyList(),
            latestCourses = emptyList()
        )
        assertTrue(blankTablePlan.isPreviewStale)
        assertTrue(blankTablePlan.eventsToInsert.isEmpty())
        assertTrue(blankTablePlan.errorMessage!!.contains("预览已失效"))
    }

    @Test
    fun tracksPartialCourseChangeAndDuplicateEventFailuresWithoutDroppingValidItems() {
        val validCancel = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "计算机图形学",
            fromWeek = 16,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4
        )
        val staleCancel = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "已删除课程",
            fromWeek = 16,
            fromDay = 1,
            fromStartSection = 1,
            fromEndSection = 2
        )
        val existingEvent = ScheduleEvent(
            id = "existing-1",
            courseTableId = "table-1",
            title = "实验报告提交",
            type = SmartScheduleParser.TYPE_DAILY,
            date = "2026-12-25",
            startTime = "20:00",
            endTime = null
        )
        val duplicateCandidate = sampleCandidate()
        val freshCandidate = sampleCandidate().copy(
            id = "cand-2",
            title = "英语口语打卡",
            date = LocalDate(2026, 12, 26),
            startTime = "10:00"
        )

        val plan = AiScheduleApplier.planApply(
            tableId = "table-1",
            selectedCandidates = listOf(duplicateCandidate, freshCandidate),
            selectedCourseChanges = listOf(validCancel, staleCancel),
            allCourseChanges = listOf(validCancel, staleCancel),
            latestCourses = sampleCourses(),
            existingEvents = listOf(existingEvent)
        )

        assertEquals(1, plan.appliedChangesCount)
        assertEquals(setOf(0), plan.appliedCourseChangeIndices)
        assertEquals(1, plan.skippedCourseChangeItems.size)
        assertEquals(1, plan.eventsToInsert.size)
        assertEquals(setOf("cand-2"), plan.appliedCandidateIds)
        assertTrue(plan.skippedCandidateReasons.containsKey("cand-1"))
        assertTrue(plan.isPreviewStale)
        assertNotNull(plan.errorMessage)
        assertTrue(plan.errorMessage!!.contains("预览已失效"))
    }
}
