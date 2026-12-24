package top.zzemy.youke.data.api.exam

/**
 * 考试安排与用户课表课程的匹配器。
 *
 * 用于在同步南邮班级考试后识别哪些考试属于当前课表的在修课程，
 * 以过滤掉选修、分方向或合班中的非本人考试。
 */
object ExamMatcher {

    /**
     * 用户当前课表中的精简课程信息。
     */
    data class MyCourse(
        val name: String,
        val teacher: String,
        val courseCode: String? = null
    )

    private val TRAILING_PAREN_SUFFIX_REGEX = Regex("""(\([^()]*\))+$""")
    private val PAREN_CONTENT_REGEX = Regex("""\([^()]*\)""")
    private val TEACHER_ID_REGEX = Regex("""\d{3,}""")

    /**
     * 将考试列表与用户课表课程进行匹配，更新每条考试的 [ExamImportItem.matchState]。
     *
     * 当 [myCourses] 为空时，所有考试保持 [ExamMatchState.Unknown]。
     */
    fun match(exams: List<ExamImportItem>, myCourses: List<MyCourse>): List<ExamImportItem> {
        if (myCourses.isEmpty()) {
            return exams.map { item ->
                if (item.matchState == ExamMatchState.Unknown) {
                    item
                } else {
                    item.copy(matchState = ExamMatchState.Unknown)
                }
            }
        }

        val normalizedCourses = myCourses.map { course ->
            NormalizedCourse(
                normalizedCode = normalizeCourseCode(course.courseCode),
                normalizedName = normalizeCourseName(course.name),
                teacherNames = extractTeacherNames(course.teacher)
            )
        }
        val hasAnyLocalCourseCode = normalizedCourses.any { it.normalizedCode != null }

        return exams.map { exam ->
            val matched = isExamMatched(exam, normalizedCourses, hasAnyLocalCourseCode)
            exam.copy(
                matchState = if (matched) ExamMatchState.Matched else ExamMatchState.Unmatched
            )
        }
    }

    /**
     * 课程名归一化：去除所有空白、全角括号转半角、转小写，并移除结尾括号后缀（如（上）（下）（混合式）（双语）（在线）等）。
     */
    fun normalizeCourseName(name: String): String {
        val compact = name
            .filterNot { it.isWhitespace() }
            .replace('（', '(')
            .replace('）', ')')
            .lowercase()
        if (compact.isEmpty()) return ""
        val stripped = compact.replace(TRAILING_PAREN_SUFFIX_REGEX, "")
        return stripped.ifEmpty { compact }
    }

    /**
     * 课程代码归一化：去除所有空白并统一大写，空串返回 null。
     */
    fun normalizeCourseCode(code: String?): String? {
        val compact = code?.filterNot { it.isWhitespace() }?.uppercase().orEmpty()
        return compact.ifEmpty { null }
    }

    private fun isExamMatched(
        exam: ExamImportItem,
        myCourses: List<NormalizedCourse>,
        hasAnyLocalCourseCode: Boolean
    ): Boolean {
        val normalizedExamCode = normalizeCourseCode(exam.courseCode)
        // 当考试有课程代码且本地课表至少有一门课已带有课程代码时，严格仅按课程代码匹配，不再回退名称/教师
        if (normalizedExamCode != null && hasAnyLocalCourseCode) {
            return myCourses.any { it.normalizedCode == normalizedExamCode }
        }

        val normalizedExamName = normalizeCourseName(exam.courseName)
        val compactExamTeacher = exam.teacher?.filterNot { it.isWhitespace() }.orEmpty()

        return myCourses.any { course ->
            matchesByNameOrTeacher(
                normalizedExamName = normalizedExamName,
                compactExamTeacher = compactExamTeacher,
                course = course
            )
        }
    }

    private fun matchesByNameOrTeacher(
        normalizedExamName: String,
        compactExamTeacher: String,
        course: NormalizedCourse
    ): Boolean {
        val courseName = course.normalizedName
        val nameMatched = if (normalizedExamName.isNotEmpty() && courseName.isNotEmpty()) {
            normalizedExamName == courseName || (
                (normalizedExamName.contains(courseName) || courseName.contains(normalizedExamName)) &&
                    minOf(normalizedExamName.length, courseName.length) >= 4
                )
        } else {
            false
        }

        val teacherMatched = compactExamTeacher.isNotEmpty() &&
            course.teacherNames.any { teacherName ->
                compactExamTeacher.contains(teacherName, ignoreCase = true)
            }

        return nameMatched || teacherMatched
    }

    /**
     * 从课表教师字段中提取去掉工号后的教师姓名列表。
     */
    private fun extractTeacherNames(rawTeacher: String): List<String> {
        if (rawTeacher.isBlank()) return emptyList()
        return rawTeacher
            .replace('（', '(')
            .replace('）', ')')
            .replace(PAREN_CONTENT_REGEX, " ")
            .split(',', '，', '、', ';', '；', '/')
            .flatMap { it.split(Regex("""\s+""")) }
            .map { token -> token.replace(TEACHER_ID_REGEX, "").trim() }
            .filter { token -> token.isNotEmpty() && token.any { ch -> ch.isLetter() } }
            .distinct()
    }

    private data class NormalizedCourse(
        val normalizedCode: String?,
        val normalizedName: String,
        val teacherNames: List<String>
    )
}
