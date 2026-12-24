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
    fun match_fallsBackToNameAndTeacherWhenEitherSideLacksCourseCode() {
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
            // 考试无代码，课表有代码 -> 回退到名称匹配
            ExamImportItem(
                courseName = "高等数学A（双语）",
                date = "2026-12-20",
                teacher = "孙老师",
                courseCode = null
            ),
            // 考试空白代码，课表有代码 -> 回退到教师匹配
            ExamImportItem(
                courseName = "数学期末统一考试",
                date = "2026-12-21",
                teacher = "孙老师",
                courseCode = "   "
            ),
            // 考试有代码，课表无代码 -> 回退到名称/教师匹配
            ExamImportItem(
                courseName = "数据结构（实验）",
                date = "2026-12-22",
                teacher = "周老师",
                courseCode = "CS2001"
            ),
            // 双方均无代码且名称/教师都不匹配 -> Unmatched
            ExamImportItem(
                courseName = "大学物理",
                date = "2026-12-23",
                teacher = "吴老师",
                courseCode = null
            )
        )

        val result = ExamMatcher.match(exams, listOf(myCourseWithCode, myCourseWithoutCode))
        assertEquals(
            listOf(
                ExamMatchState.Matched,
                ExamMatchState.Matched,
                ExamMatchState.Matched,
                ExamMatchState.Unmatched
            ),
            result.map { it.matchState }
        )
    }
}
