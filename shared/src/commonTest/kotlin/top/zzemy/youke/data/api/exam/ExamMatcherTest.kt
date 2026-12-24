package top.zzemy.youke.data.api.exam

import kotlin.test.Test
import kotlin.test.assertEquals

class ExamMatcherTest {

    @Test
    fun match_emptyMyCoursesReturnsUnknown() {
        val exams = listOf(
            ExamImportItem(
                courseName = "大学英语",
                date = "2026-12-20",
                teacher = "张老师",
                courseCode = "LX1021F6S",
                matchState = ExamMatchState.Matched
            ),
            ExamImportItem(
                courseName = "高等数学",
                date = "2026-12-21",
                matchState = ExamMatchState.Unmatched
            )
        )

        val result = ExamMatcher.match(exams, emptyList())
        assertEquals(listOf(ExamMatchState.Unknown, ExamMatchState.Unknown), result.map { it.matchState })
    }

    @Test
    fun match_sameNameAndTeacherWithDifferentCourseCodesDoesNotMatch() {
        val myCourses = listOf(
            ExamMatcher.MyCourse(
                name = "大学英语",
                teacher = "张老师",
                courseCode = "LX1021F6S"
            )
        )
        val exams = listOf(
            ExamImportItem(
                courseName = "大学英语",
                date = "2026-12-20",
                teacher = "张老师",
                courseCode = "LX1021F7S"
            )
        )

        val result = ExamMatcher.match(exams, myCourses)
        assertEquals(ExamMatchState.Unmatched, result.single().matchState)
    }

    @Test
    fun match_sameCourseCodeWithDifferentCourseNameAndTeacherMatches() {
        val myCourses = listOf(
            ExamMatcher.MyCourse(
                name = "大学英语（读写译）",
                teacher = "李老师",
                courseCode = "LX1021F6S"
            )
        )
        val exams = listOf(
            ExamImportItem(
                courseName = "大学外语分级拓展模块",
                date = "2026-12-20",
                teacher = "王老师",
                courseCode = "LX1021F6S"
            )
        )

        val result = ExamMatcher.match(exams, myCourses)
        assertEquals(ExamMatchState.Matched, result.single().matchState)
    }

    @Test
    fun match_courseCodeIgnoresCaseAndWhitespace() {
        val myCourses = listOf(
            ExamMatcher.MyCourse(
                name = "高级语言程序设计",
                teacher = "赵老师",
                courseCode = "  lx1021 f6s \t"
            )
        )
        val exams = listOf(
            ExamImportItem(
                courseName = "完全不同的名称",
                date = "2026-12-20",
                teacher = "不同教师",
                courseCode = "LX1021F6S"
            ),
            ExamImportItem(
                courseName = "完全不同的名称2",
                date = "2026-12-21",
                teacher = "不同教师",
                courseCode = " lx1021f6s "
            )
        )

        val result = ExamMatcher.match(exams, myCourses)
        assertEquals(listOf(ExamMatchState.Matched, ExamMatchState.Matched), result.map { it.matchState })
    }

    @Test
    fun match_whenExamHasCodeAndLocalHasAnyCode_strictlyMatchesByCodeWithoutFallback() {
        val myCourseWithCode = ExamMatcher.MyCourse(
            name = "高等数学A(上)",
            teacher = "孙老师(10234)",
            courseCode = "MA1001"
        )
        val myCourseWithoutCode = ExamMatcher.MyCourse(
            name = "数据结构",
            teacher = "周老师",
            courseCode = null
        )

        val exams = listOf(
            // 同代码 -> Matched
            ExamImportItem(
                courseName = "高数期末统考",
                date = "2026-12-20",
                teacher = "其他老师",
                courseCode = "MA1001"
            ),
            // 同名同教师但代码不同 -> Unmatched
            ExamImportItem(
                courseName = "高等数学A(上)",
                date = "2026-12-21",
                teacher = "孙老师",
                courseCode = "MA1002"
            ),
            // 本地部分课程缺少代码，但课表中至少有一门已有代码 -> 不再回退名称/教师 -> Unmatched
            ExamImportItem(
                courseName = "数据结构（实验）",
                date = "2026-12-22",
                teacher = "周老师",
                courseCode = "CS2001"
            )
        )

        val result = ExamMatcher.match(exams, listOf(myCourseWithCode, myCourseWithoutCode))
        assertEquals(
            listOf(
                ExamMatchState.Matched,
                ExamMatchState.Unmatched,
                ExamMatchState.Unmatched
            ),
            result.map { it.matchState }
        )
    }

    @Test
    fun match_whenAllLocalCoursesLackCourseCode_fallsBackToNameAndTeacher() {
        val legacyCourses = listOf(
            ExamMatcher.MyCourse(
                name = "数据结构",
                teacher = "周老师",
                courseCode = null
            ),
            ExamMatcher.MyCourse(
                name = "线性代数",
                teacher = "钱老师",
                courseCode = "   "
            )
        )

        val exams = listOf(
            // 本地全部无代码（旧数据），即使考试带代码也回退名称/教师匹配
            ExamImportItem(
                courseName = "数据结构（实验）",
                date = "2026-12-22",
                teacher = "周老师",
                courseCode = "CS2001"
            ),
            ExamImportItem(
                courseName = "代数学统考",
                date = "2026-12-23",
                teacher = "钱老师",
                courseCode = "MA1002"
            ),
            ExamImportItem(
                courseName = "大学物理",
                date = "2026-12-24",
                teacher = "吴老师",
                courseCode = "PH1001"
            )
        )

        val result = ExamMatcher.match(exams, legacyCourses)
        assertEquals(
            listOf(
                ExamMatchState.Matched,
                ExamMatchState.Matched,
                ExamMatchState.Unmatched
            ),
            result.map { it.matchState }
        )
    }

    @Test
    fun match_whenExamLacksCourseCode_fallsBackToNameAndTeacher() {
        val myCourseWithCode = ExamMatcher.MyCourse(
            name = "高等数学A(上)",
            teacher = "孙老师(10234)",
            courseCode = "MA1001"
        )

        val exams = listOf(
            // 考试无代码，课表有代码 -> 回退到名称匹配
            ExamImportItem(
                courseName = "高等数学A（双语）",
                date = "2026-12-20",
                teacher = "其他老师",
                courseCode = null
            ),
            // 考试空白代码，课表有代码 -> 回退到教师匹配
            ExamImportItem(
                courseName = "数学期末统一考试",
                date = "2026-12-21",
                teacher = "孙老师",
                courseCode = "   "
            ),
            // 考试无代码且名称/教师都不匹配 -> Unmatched
            ExamImportItem(
                courseName = "大学物理",
                date = "2026-12-23",
                teacher = "吴老师",
                courseCode = null
            )
        )

        val result = ExamMatcher.match(exams, listOf(myCourseWithCode))
        assertEquals(
            listOf(
                ExamMatchState.Matched,
                ExamMatchState.Matched,
                ExamMatchState.Unmatched
            ),
            result.map { it.matchState }
        )
    }
}
