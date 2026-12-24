package top.zzemy.youke.ui.exam

import top.zzemy.youke.data.api.exam.ExamImportItem
import top.zzemy.youke.data.api.exam.ExamMatchState
import top.zzemy.youke.data.db.main.ScheduleEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ExamEditTest {

    @Test
    fun validateExamDraft_validFullDraftNormalizesWhitespaceAndPasses() {
        val result = validateExamDraft(
            ExamEditDraft(
                courseName = "  高等数学A(上)  ",
                date = " 2026-12-28 ",
                startTime = " 09:00 ",
                endTime = " 11:00 ",
                location = "  教2-101  ",
                seat = " 15 ",
                note = " 带计算器 "
            )
        )

        val valid = assertIs<ExamDraftValidationResult.Valid>(result).value
        assertEquals("高等数学A(上)", valid.courseName)
        assertEquals("2026-12-28", valid.date)
        assertEquals("09:00", valid.startTime)
        assertEquals("11:00", valid.endTime)
        assertEquals("教2-101", valid.location)
        assertEquals("15", valid.seat)
        assertEquals("带计算器", valid.note)
    }

    @Test
    fun validateExamDraft_blankOptionalFieldsBecomeNull() {
        val result = validateExamDraft(
            ExamEditDraft(
                courseName = "大学物理",
                date = "2026-12-30",
                startTime = "   ",
                endTime = "",
                location = " ",
                seat = "",
                note = "\t"
            )
        )

        val valid = assertIs<ExamDraftValidationResult.Valid>(result).value
        assertEquals("大学物理", valid.courseName)
        assertEquals("2026-12-30", valid.date)
        assertNull(valid.startTime)
        assertNull(valid.endTime)
        assertNull(valid.location)
        assertNull(valid.seat)
        assertNull(valid.note)
    }

    @Test
    fun validateExamDraft_rejectsBlankCourseNameAndInvalidDates() {
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(ExamEditDraft(courseName = "   ", date = "2026-12-28"))
        )
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(ExamEditDraft(courseName = "数据结构", date = ""))
        )
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(ExamEditDraft(courseName = "数据结构", date = "2026/12/28"))
        )
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(ExamEditDraft(courseName = "数据结构", date = "2026-2-5"))
        )
        // 2026 不是闰年，2 月无 29 日
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(ExamEditDraft(courseName = "数据结构", date = "2026-02-29"))
        )
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(ExamEditDraft(courseName = "数据结构", date = "2026-04-31"))
        )
    }

    @Test
    fun validateExamDraft_rejectsInvalidTimeFormatAndEndNotAfterStart() {
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(
                ExamEditDraft(courseName = "编译原理", date = "2026-12-28", startTime = "9:00")
            )
        )
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(
                ExamEditDraft(courseName = "编译原理", date = "2026-12-28", startTime = "24:00")
            )
        )
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(
                ExamEditDraft(courseName = "编译原理", date = "2026-12-28", endTime = "13:60")
            )
        )
        // 结束时间等于开始时间 -> 拒绝
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(
                ExamEditDraft(
                    courseName = "编译原理",
                    date = "2026-12-28",
                    startTime = "14:00",
                    endTime = "14:00"
                )
            )
        )
        // 结束时间早于开始时间 -> 拒绝
        assertIs<ExamDraftValidationResult.Invalid>(
            validateExamDraft(
                ExamEditDraft(
                    courseName = "编译原理",
                    date = "2026-12-28",
                    startTime = "15:00",
                    endTime = "14:30"
                )
            )
        )
    }

    @Test
    fun applyExamEditAt_updatesOnlyEditableFieldsAndPreservesMetadataAndOtherItems() {
        val item0 = ExamImportItem(
            courseName = "线性代数",
            date = "2026-12-20",
            startTime = "09:00",
            endTime = "11:00",
            location = "教1-101",
            teacher = "王老师",
            note = "原备注",
            campus = "仙林",
            courseCode = "B120001",
            college = "理学院",
            students = 120,
            studentColleges = "计算机学院",
            classCodes = listOf("B240101"),
            sourceKind = "jwc",
            matchState = ExamMatchState.Unmatched,
            seat = null
        )
        // 假设当前开启“只看我的课”筛选后，界面中第 0 项对应原列表下标 1
        val item1 = ExamImportItem(
            courseName = "操作系统",
            date = "2026-12-22",
            startTime = "14:00",
            endTime = "16:00",
            location = "教3-201",
            teacher = "李老师",
            note = "座位号 08",
            campus = "仙林",
            courseCode = "B080022",
            college = "计算机学院",
            students = 95,
            studentColleges = "计算机学院",
            classCodes = listOf("B240101", "B240102"),
            sourceKind = "jwglxt",
            matchState = ExamMatchState.Matched,
            seat = "08"
        )
        val item2 = ExamImportItem(
            courseName = "计算机网络",
            date = "2026-12-25",
            startTime = "09:00",
            endTime = "11:00",
            location = "教4-301",
            matchState = ExamMatchState.Matched
        )

        val originalList = listOf(item0, item1, item2)
        val validated = (validateExamDraft(
            ExamEditDraft(
                courseName = "操作系统(改)",
                date = "2026-12-23",
                startTime = "13:30",
                endTime = "15:20",
                location = "教2-405",
                seat = "21",
                note = "教务系统同步延迟，手动修正"
            )
        ) as ExamDraftValidationResult.Valid).value

        // 即便传入的 updated 携带被篡改的 metadata，applyExamEditAt 也应保留原条目元数据
        val patch = applyExamEdit(item1, validated).copy(
            courseCode = "FAKE",
            campus = "三牌楼",
            college = "假学院",
            students = 999,
            classCodes = emptyList(),
            sourceKind = "other",
            matchState = ExamMatchState.Unknown
        )
        val updatedList = applyExamEditAt(originalList, index = 1, updated = patch)

        assertEquals(3, updatedList.size)
        // 其它下标项完全未被改动
        assertEquals(item0, updatedList[0])
        assertEquals(item2, updatedList[2])

        val edited = updatedList[1]
        // 可编辑字段已覆盖
        assertEquals("操作系统(改)", edited.courseName)
        assertEquals("2026-12-23", edited.date)
        assertEquals("13:30", edited.startTime)
        assertEquals("15:20", edited.endTime)
        assertEquals("教2-405", edited.location)
        assertEquals("21", edited.seat)
        assertEquals("教务系统同步延迟，手动修正", edited.note)
        // 元数据全部保留
        assertEquals("李老师", edited.teacher)
        assertEquals("仙林", edited.campus)
        assertEquals("B080022", edited.courseCode)
        assertEquals("计算机学院", edited.college)
        assertEquals(95, edited.students)
        assertEquals("计算机学院", edited.studentColleges)
        assertEquals(listOf("B240101", "B240102"), edited.classCodes)
        assertEquals("jwglxt", edited.sourceKind)
        assertEquals(ExamMatchState.Matched, edited.matchState)
    }

    @Test
    fun applyScheduleEventEdit_updatesEditableFieldsAndPreservesIdentityFields() {
        val original = ScheduleEvent(
            id = "exam-uuid-1",
            courseTableId = "table-1",
            title = "离散数学",
            type = "EXAM",
            date = "2026-12-21",
            startTime = "09:00",
            endTime = "11:00",
            location = "仙林 教1-202",
            detail = "座位号 10",
            teacher = "张老师",
            isCompleted = false,
            colorInt = 3
        )
        val valid = (validateExamDraft(
            ExamEditDraft(
                courseName = "离散数学期末",
                date = "2026-12-24",
                startTime = "14:00",
                endTime = "",
                location = "仙林 教2-105",
                note = "座位号 18 · 开卷"
            )
        ) as ExamDraftValidationResult.Valid).value

        val updated = applyScheduleEventEdit(original, valid)
        assertEquals("exam-uuid-1", updated.id)
        assertEquals("table-1", updated.courseTableId)
        assertEquals("EXAM", updated.type)
        assertEquals("张老师", updated.teacher)
        assertEquals(false, updated.isCompleted)
        assertEquals(3, updated.colorInt)

        assertEquals("离散数学期末", updated.title)
        assertEquals("2026-12-24", updated.date)
        assertEquals("14:00", updated.startTime)
        assertNull(updated.endTime)
        assertEquals("仙林 教2-105", updated.location)
        assertEquals("座位号 18 · 开卷", updated.detail)
    }
}
