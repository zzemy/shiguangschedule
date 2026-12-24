package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.nlp.AiPreviewEditor.toEditDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiPreviewEditorTest {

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
            remark = null,
            credit = 3.0f
        )
        return CourseWithWeeks(
            course = course,
            weeks = weeks.map { CourseWeek(courseId = course.id, weekNumber = it) }
        )
    }

    private fun sampleMathCourse(weeks: List<Int> = listOf(16, 17)): CourseWithWeeks {
        val course = Course(
            id = "course-math-1",
            courseTableId = "table-njupt",
            name = "高等数学",
            teacher = "李老师",
            position = "教1-201",
            day = 5,
            startSection = 10,
            endSection = 11,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 2,
            remark = null,
            credit = 4.0f
        )
        return CourseWithWeeks(
            course = course,
            weeks = weeks.map { CourseWeek(courseId = course.id, weekNumber = it) }
        )
    }

    private fun sampleCandidate(
        id: String = "cand-1",
        title: String = "实验报告提交",
        date: LocalDate = LocalDate(2026, 12, 25),
        isAllDay: Boolean = false,
        startTime: String? = "14:00",
        endTime: String? = "16:00"
    ): AiScheduleCandidate = AiScheduleCandidate(
        id = id,
        title = title,
        type = SmartScheduleParser.TYPE_DAILY,
        date = date,
        startTime = startTime,
        endTime = endTime,
        isAllDay = isAllDay,
        location = "教2-101",
        teacher = "王老师",
        detail = "带实验手册",
        weekLabel = "第16周"
    )

    @Test
    fun eventDraftValidationRejectsInvalidTitleDateAndTimes() {
        val base = sampleCandidate().toEditDraft()
        assertTrue(AiPreviewEditor.validateEventDraft(base).isValid)

        // 空标题
        val blankTitle = AiPreviewEditor.validateEventDraft(base.copy(title = "   "))
        assertFalse(blankTitle.isValid)
        assertNotNull(blankTitle.titleError)

        // 非法日期格式与不存在的日期（如 2月30日）
        val badFormatDate = AiPreviewEditor.validateEventDraft(base.copy(date = "2026/12/25"))
        assertFalse(badFormatDate.isValid)
        assertNotNull(badFormatDate.dateError)

        val nonexistentDate = AiPreviewEditor.validateEventDraft(base.copy(date = "2026-02-30"))
        assertFalse(nonexistentDate.isValid)
        assertNotNull(nonexistentDate.dateError)

        // 非法时间格式
        val badTime = AiPreviewEditor.validateEventDraft(base.copy(startTime = "25:00"))
        assertFalse(badTime.isValid)
        assertNotNull(badTime.startTimeError)

        val badEndFormat = AiPreviewEditor.validateEventDraft(base.copy(endTime = "12:60"))
        assertFalse(badEndFormat.isValid)
        assertNotNull(badEndFormat.endTimeError)

        // 结束时间不晚于开始时间
        val equalTimes = AiPreviewEditor.validateEventDraft(base.copy(startTime = "14:00", endTime = "14:00"))
        assertFalse(equalTimes.isValid)
        assertNotNull(equalTimes.endTimeError)

        val endBeforeStart = AiPreviewEditor.validateEventDraft(base.copy(startTime = "16:00", endTime = "14:00"))
        assertFalse(endBeforeStart.isValid)
        assertNotNull(endBeforeStart.endTimeError)

        // 全天开关开启时忽略起止时间错误，且允许起止时间均为空
        val allDayValid = AiPreviewEditor.validateEventDraft(base.copy(isAllDay = true, startTime = "25:00", endTime = "01:00"))
        assertTrue(allDayValid.isValid)

        val nullableTimesValid = AiPreviewEditor.validateEventDraft(base.copy(isAllDay = false, startTime = "", endTime = ""))
        assertTrue(nullableTimesValid.isValid)

        val startOnlyValid = AiPreviewEditor.validateEventDraft(base.copy(isAllDay = false, startTime = "09:30", endTime = ""))
        assertTrue(startOnlyValid.isValid)
    }

    @Test
    fun eventEditUpdatesDisplayPreservesSelectionAndDetectsDuplicates() {
        val cand1 = sampleCandidate(id = "c1", title = "组会", date = LocalDate(2026, 12, 25), startTime = "14:00", endTime = "16:00")
        val cand2 = sampleCandidate(id = "c2", title = "交报告", date = LocalDate(2026, 12, 26), startTime = "10:00", endTime = "11:00")

        // 编辑 cand2 为与 cand1 重复的内容 -> cand2 应被标记不可应用并取消勾选，cand1 保持勾选
        val dupDraft = cand2.toEditDraft().copy(
            title = "组会",
            date = "2026-12-25",
            startTime = "14:00",
            endTime = "16:00"
        )
        val editedDup = AiPreviewEditor.applyEditToCandidate(cand2, dupDraft)!!
        val dupResult = AiPreviewEditor.revalidateEventCandidates(
            candidates = listOf(cand1, editedDup),
            selectedIds = setOf("c1", "c2"),
            editedId = "c2"
        )
        assertTrue(dupResult.becameUnapplicable)
        assertTrue(dupResult.candidates[0].canApply)
        assertFalse(dupResult.candidates[1].canApply)
        assertTrue(dupResult.candidates[1].invalidReason!!.contains("重复"))
        assertEquals(setOf("c1"), dupResult.selectedIds)

        // 再把 cand2 改回不同时间且与本地库不重复 -> 重新变为可应用（且未改动 c1 的勾选状态）
        val fixedDraft = dupDraft.copy(title = "项目评审", date = "2026-12-27", startTime = "9:00", endTime = "10:30", location = "学科楼B202")
        val fixedCand2 = AiPreviewEditor.applyEditToCandidate(
            original = dupResult.candidates[1],
            draft = fixedDraft,
            today = LocalDate(2026, 12, 24),
            currentWeek = 16
        )!!
        val fixedResult = AiPreviewEditor.revalidateEventCandidates(
            candidates = listOf(cand1, fixedCand2),
            selectedIds = setOf("c1"),
            editedId = "c2"
        )
        assertFalse(fixedResult.becameUnapplicable)
        assertTrue(fixedResult.candidates[1].canApply)
        assertEquals("09:00", fixedResult.candidates[1].startTime)
        assertEquals("学科楼B202", fixedResult.candidates[1].location)
        assertEquals(setOf("c1"), fixedResult.selectedIds)

        // 若本地数据库该日期已存在同名同时间日程 -> 标记不可应用
        val existingDbEvent = ScheduleEvent(
            id = "db-1",
            courseTableId = "table-njupt",
            title = "项目评审",
            type = SmartScheduleParser.TYPE_DAILY,
            date = "2026-12-27",
            startTime = "09:00",
            endTime = "10:30"
        )
        val dbDupResult = AiPreviewEditor.revalidateEventCandidates(
            candidates = fixedResult.candidates,
            selectedIds = setOf("c1", "c2"),
            existingEvents = listOf(existingDbEvent),
            editedId = "c2"
        )
        assertFalse(dbDupResult.candidates[1].canApply)
        assertTrue(dbDupResult.candidates[1].invalidReason!!.contains("本地"))
        assertEquals(setOf("c1"), dbDupResult.selectedIds)
    }

    @Test
    fun courseChangeDraftValidationRejectsIllegalWeeksDaysSectionsAndMissingRequiredFields() {
        // RESCHEDULE 合法与非法周次/星期/节次校验
        val rescheduleDraft = CourseChangeEditDraft(
            action = CourseChangeAction.RESCHEDULE,
            courseName = "计算机图形学",
            fromWeek = "16",
            fromDay = 4,
            fromStartSection = "3",
            fromEndSection = "4",
            toWeek = "17",
            toDay = 5,
            toStartSection = "10",
            toEndSection = "11",
            location = "教4-415"
        )
        assertTrue(AiPreviewEditor.validateCourseChangeDraft(rescheduleDraft).isValid)

        // 周次为 0 或非正整数
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(rescheduleDraft.copy(fromWeek = "0")).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(rescheduleDraft.copy(toWeek = "-2")).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(rescheduleDraft.copy(toWeek = "61")).isValid)

        // 星期越界
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(rescheduleDraft.copy(fromDay = 8)).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(rescheduleDraft.copy(toDay = 0)).isValid)

        // 节次超出 1..12 或 起>止 或 只填半边
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(rescheduleDraft.copy(toStartSection = "13", toEndSection = "13")).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(rescheduleDraft.copy(toStartSection = "5", toEndSection = "3")).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(rescheduleDraft.copy(fromStartSection = "3", fromEndSection = "")).isValid)

        // CHANGE_LOCATION 新地点不能为空
        val locDraft = CourseChangeEditDraft(
            action = CourseChangeAction.CHANGE_LOCATION,
            courseName = "计算机图形学",
            fromWeek = "16",
            location = ""
        )
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(locDraft).isValid)
        assertTrue(AiPreviewEditor.validateCourseChangeDraft(locDraft.copy(location = "教2-301")).isValid)

        // ADD 补课必须含周次、星期、起止节次
        val addDraft = CourseChangeEditDraft(
            action = CourseChangeAction.ADD,
            courseName = "计算机图形学",
            toWeek = "18",
            toDay = 6,
            toStartSection = "1",
            toEndSection = "2"
        )
        assertTrue(AiPreviewEditor.validateCourseChangeDraft(addDraft).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(addDraft.copy(toDay = null)).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(addDraft.copy(toStartSection = "", toEndSection = "")).isValid)

        // ADD_COURSE 周次含 0 / 61 / 空文本拒绝，自定义时间 end<=start 拒绝
        val addCourseDraft = CourseChangeEditDraft(
            action = CourseChangeAction.ADD_COURSE,
            courseName = "人工智能导论",
            weeksText = "1-16单",
            toDay = 3,
            toStartSection = "3",
            toEndSection = "4"
        )
        assertTrue(AiPreviewEditor.validateCourseChangeDraft(addCourseDraft).isValid)
        assertTrue(AiPreviewEditor.validateCourseChangeDraft(addCourseDraft.copy(weeksText = "1 - 16单")).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(addCourseDraft.copy(weeksText = "0-8")).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(addCourseDraft.copy(weeksText = "-1")).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(addCourseDraft.copy(weeksText = "1-61")).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(addCourseDraft.copy(weeksText = "每周三")).isValid)
        assertFalse(
            AiPreviewEditor.validateCourseChangeDraft(
                addCourseDraft.copy(useCustomTime = true, customStartTime = "18:30", customEndTime = "18:00")
            ).isValid
        )
        assertTrue(
            AiPreviewEditor.validateCourseChangeDraft(
                addCourseDraft.copy(useCustomTime = true, customStartTime = "18:30", customEndTime = "20:05")
            ).isValid
        )

        // DELETE_COURSE 课程名不能为空
        assertFalse(
            AiPreviewEditor.validateCourseChangeDraft(
                CourseChangeEditDraft(action = CourseChangeAction.DELETE_COURSE, courseName = "  ")
            ).isValid
        )

        // EXAM_CHANGE 非法日期/时间/未填写任何调整内容
        val examDraft = CourseChangeEditDraft(
            action = CourseChangeAction.EXAM_CHANGE,
            courseName = "高等数学",
            examCancel = false,
            toDate = "2026-12-30",
            toStartTime = "09:00",
            toEndTime = "11:00"
        )
        assertTrue(AiPreviewEditor.validateCourseChangeDraft(examDraft).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(examDraft.copy(toDate = "2026-02-29")).isValid)
        assertFalse(AiPreviewEditor.validateCourseChangeDraft(examDraft.copy(toEndTime = "08:30")).isValid)
        assertFalse(
            AiPreviewEditor.validateCourseChangeDraft(
                examDraft.copy(toDate = "", toStartTime = "", toEndTime = "", location = "", newTitle = "")
            ).isValid
        )
        assertTrue(
            AiPreviewEditor.validateCourseChangeDraft(
                examDraft.copy(examCancel = true, toDate = "", toStartTime = "", toEndTime = "", location = "", newTitle = "")
            ).isValid
        )
    }

    @Test
    fun courseChangeEditReplaysPlannerUpdatesCanApplyConflictAndPreservesSelectionIds() {
        val gfx = sampleGraphicsCourse(weeks = listOf(15, 16))
        val math = sampleMathCourse(weeks = listOf(16, 17))
        val courses = listOf(gfx, math)

        // 初始预览：1) 第16周调至第17周（与 math 周五 10-11节不冲突吗？注意下面调到周五10-11节会与 math 冲突！）
        // 2) 一条原本未匹配的停课提案（第18周无图形学）
        val initialChange1 = AiParsedCourseChange(
            action = CourseChangeAction.RESCHEDULE,
            courseName = "计算机图形学",
            fromWeek = 16,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4,
            toWeek = 17,
            toDay = 2,
            toStartSection = 1,
            toEndSection = 2,
            location = "教4-415"
        )
        val initialChange2 = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "计算机图形学",
            fromWeek = 18,
            fromDay = 4,
            fromStartSection = 3,
            fromEndSection = 4
        )
        val initialPreviews = CourseChangePlanner.previewChanges(
            coursesWithWeeks = courses,
            changes = listOf(initialChange1, initialChange2),
            courseTableId = "table-njupt"
        )
        assertEquals(2, initialPreviews.size)
        val id1 = initialPreviews[0].id
        val id2 = initialPreviews[1].id
        assertTrue(initialPreviews[0].canApply)
        assertNull(initialPreviews[0].warningMessage)
        assertFalse(initialPreviews[1].canApply)

        // 场景 A：把第 1 条改为不存在的原周次（第19周），它原本被选中 -> 应变为不可应用并自动取消勾选
        val invalidEdit = initialChange1.copy(fromWeek = 19)
        val stepA = AiPreviewEditor.repreviewCourseChanges(
            existingPreviews = initialPreviews,
            selectedIds = setOf(id1),
            previewId = id1,
            editedChange = invalidEdit,
            coursesWithWeeks = courses,
            courseTableId = "table-njupt"
        )
        assertEquals(id1, stepA.courseChanges[0].id)
        assertEquals(id2, stepA.courseChanges[1].id)
        assertFalse(stepA.courseChanges[0].canApply)
        assertTrue(stepA.becameUnapplicable)
        assertTrue(stepA.selectedIds.isEmpty())

        // 场景 B：把第 1 条修回第16周调至第17周周五 10-11节（与 math 冲突）-> 重新变为可应用并带冲突警告，
        // 同时测试第 2 条如果本来没选中，编辑第 1 条也不会丢掉其它已选项
        val conflictEdit = initialChange1.copy(toWeek = 17, toDay = 5, toStartSection = 10, toEndSection = 11, location = "教3-101")
        val stepB = AiPreviewEditor.repreviewCourseChanges(
            existingPreviews = stepA.courseChanges,
            selectedIds = setOf(id1),
            previewId = id1,
            editedChange = conflictEdit,
            coursesWithWeeks = courses,
            courseTableId = "table-njupt"
        )
        assertTrue(stepB.courseChanges[0].canApply)
        assertNotNull(stepB.courseChanges[0].warningMessage)
        assertTrue(stepB.courseChanges[0].warningMessage!!.contains("高等数学"))
        assertTrue(stepB.courseChanges[0].targetSummary!!.contains("教3-101"))

        // 场景 C：把原本不可应用的第 2 条（第18周停课）改对成第15周停课 -> 变为可应用，且保留第 1 条原勾选状态
        val fixSecond = initialChange2.copy(fromWeek = 15)
        val stepC = AiPreviewEditor.repreviewCourseChanges(
            existingPreviews = stepB.courseChanges,
            selectedIds = setOf(id1),
            previewId = id2,
            editedChange = fixSecond,
            coursesWithWeeks = courses,
            courseTableId = "table-njupt"
        )
        assertTrue(stepC.courseChanges[1].canApply)
        assertEquals(setOf(id1), stepC.selectedIds) // 第 1 条勾选未丢失，第 2 条原本未选保持未选
    }

    @Test
    fun applyingAfterEditUsesEditedEventAndEditedCourseChangeValues() {
        val gfx = sampleGraphicsCourse(weeks = listOf(15, 16))
        val originalCand = sampleCandidate(
            id = "cand-edit",
            title = "AI 原始标题",
            date = LocalDate(2026, 12, 25),
            startTime = "14:00",
            endTime = "16:00"
        )
        val editedCand = AiPreviewEditor.applyEditToCandidate(
            original = originalCand,
            draft = originalCand.toEditDraft().copy(
                title = "用户调整后标题",
                date = "2026-12-28",
                startTime = "19:00",
                endTime = "21:00",
                location = "行政楼301",
                teacher = "陈老师",
                detail = "带学生证"
            )
        )!!

        val originalChange = AiParsedCourseChange(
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
        val previews = CourseChangePlanner.previewChanges(
            coursesWithWeeks = listOf(gfx),
            changes = listOf(originalChange),
            courseTableId = "table-njupt"
        )
        val editedChange = AiPreviewEditor.applyDraftToCourseChange(
            original = previews.single().change,
            draft = previews.single().toEditDraft().copy(
                toWeek = "18",
                toDay = 6,
                toStartSection = "1",
                toEndSection = "2",
                location = "教2-202"
            )
        )!!
        val updatedPreviews = AiPreviewEditor.repreviewCourseChanges(
            existingPreviews = previews,
            selectedIds = setOf(previews.single().id),
            previewId = previews.single().id,
            editedChange = editedChange,
            coursesWithWeeks = listOf(gfx),
            courseTableId = "table-njupt"
        ).courseChanges

        val plan = AiScheduleApplier.planApply(
            tableId = "table-njupt",
            selectedCandidates = listOf(editedCand),
            selectedCourseChanges = updatedPreviews.map { it.change },
            allCourseChanges = updatedPreviews.map { it.change },
            latestCourses = listOf(gfx)
        )

        assertNull(plan.errorMessage)
        assertEquals(1, plan.eventsToInsert.size)
        val insertedEvent = plan.eventsToInsert.single()
        assertEquals("用户调整后标题", insertedEvent.title)
        assertEquals("2026-12-28", insertedEvent.date)
        assertEquals("19:00", insertedEvent.startTime)
        assertEquals("21:00", insertedEvent.endTime)
        assertEquals("行政楼301", insertedEvent.location)
        assertEquals("陈老师", insertedEvent.teacher)
        assertEquals("带学生证", insertedEvent.detail)

        assertEquals(1, plan.appliedChangesCount)
        val insertCourseOp = plan.courseOperations.filterIsInstance<CourseChangeDbOperation.InsertCourse>().single()
        assertEquals(6, insertCourseOp.course.day)
        assertEquals(1, insertCourseOp.course.startSection)
        assertEquals(2, insertCourseOp.course.endSection)
        assertEquals("教2-202", insertCourseOp.course.position)
        assertEquals(listOf(18), insertCourseOp.weekNumbers)
    }

    @Test
    fun repreviewPreservesAlreadyAppliedItemsAndIgnoresEditsToAppliedIds() {
        val gfx = sampleGraphicsCourse(weeks = listOf(15, 16))
        val math = sampleMathCourse(weeks = listOf(16, 17))
        val c1 = AiParsedCourseChange(
            action = CourseChangeAction.CANCEL,
            courseName = "计算机图形学",
            fromWeek = 16
        )
        val c2 = AiParsedCourseChange(
            action = CourseChangeAction.CHANGE_LOCATION,
            courseName = "高等数学",
            fromWeek = 16,
            location = "教2-101"
        )
        val previews = CourseChangePlanner.previewChanges(
            coursesWithWeeks = listOf(gfx, math),
            changes = listOf(c1, c2),
            courseTableId = "table-njupt"
        )
        val appliedId = previews[0].id
        val editableId = previews[1].id

        // 模拟 c1 已应用，c2 编辑新教室为 教5-505
        val attemptEditApplied = AiPreviewEditor.repreviewCourseChanges(
            existingPreviews = previews,
            selectedIds = setOf(editableId),
            appliedIds = setOf(appliedId),
            previewId = appliedId,
            editedChange = c1.copy(fromWeek = 15),
            coursesWithWeeks = listOf(gfx, math),
            courseTableId = "table-njupt"
        )
        assertEquals(previews[0], attemptEditApplied.courseChanges[0])

        val editUnapplied = AiPreviewEditor.repreviewCourseChanges(
            existingPreviews = previews,
            selectedIds = setOf(editableId),
            appliedIds = setOf(appliedId),
            previewId = editableId,
            editedChange = c2.copy(location = "教5-505"),
            coursesWithWeeks = listOf(gfx, math),
            courseTableId = "table-njupt"
        )
        assertEquals(previews[0], editUnapplied.courseChanges[0])
        assertTrue(editUnapplied.courseChanges[1].canApply)
        assertTrue(editUnapplied.courseChanges[1].targetSummary!!.contains("教5-505"))
        assertEquals(setOf(editableId), editUnapplied.selectedIds)
    }
}
