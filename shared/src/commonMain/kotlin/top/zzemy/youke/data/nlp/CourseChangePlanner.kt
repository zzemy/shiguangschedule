package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import top.zzemy.youke.data.api.exam.ExamMatcher
import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent
import top.zzemy.youke.data.model.CourseColorAllocator
import kotlin.math.abs
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * 纯函数式课程与考试变更匹配及操作计划生成器。
 *
 * 负责将 [AiParsedCourseChange] 与本地课表 [CourseWithWeeks] 及本地已导入考试 [ScheduleEvent] 匹配，
 * 生成可供 UI 预览的 [CourseChangePreviewItem] 以及可直接提交给数据库事务执行的 [CourseChangePlan]。
 */
@OptIn(ExperimentalUuidApi::class)
object CourseChangePlanner {

    private const val COLOR_POOL_SIZE = 12
    private const val MAX_WEEK_NUMBER = 60
    private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val TIME_HH_MM_REGEX = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")
    private val EXAM_SUFFIX_REGEX = Regex("""(?:期末考试|期中考试|期末考|期中考|结课考试|重修考试|补考|考试|测验|考查)+$""")
    private val WEEK_RANGE_REGEX = Regex("""(\d+)\s*-\s*(\d+)""")
    private val STANDALONE_INT_REGEX = Regex("""(?<!\d)(\d+)(?!\d)""")

    private val COMMON_COURSE_ABBR = mapOf(
        "线代" to "线性代数",
        "高数" to "高等数学",
        "大物" to "大学物理",
        "大英" to "大学英语",
        "计网" to "计算机网络",
        "计组" to "计算机组成原理",
        "os" to "操作系统",
        "概率论" to "概率论与数理统计",
        "模电" to "模拟电子技术",
        "数电" to "数字电路",
        "离散" to "离散数学",
        "毛概" to "毛泽东思想和中国特色社会主义理论体系概论",
        "马原" to "马克思主义基本原理",
        "思修" to "思想道德与法治",
        "近代史" to "中国近现代史纲要",
        "近现代史" to "中国近现代史纲要"
    )

    private data class SimulationResult(
        val previews: List<CourseChangePreviewItem>,
        val plan: CourseChangePlan
    )

    private sealed interface MatchOutcome {
        data class Matched(val item: CourseWithWeeks) : MatchOutcome
        data class Unmatched(val reason: String) : MatchOutcome
    }

    /**
     * 基于当前课表与已导入考试数据生成可勾选预览列表（不产生任何副作用）。
     */
    fun previewChanges(
        coursesWithWeeks: List<CourseWithWeeks>,
        changes: List<AiParsedCourseChange>,
        courseTableId: String = "",
        existingExams: List<ScheduleEvent> = emptyList(),
        today: LocalDate? = null,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null,
        idGenerator: () -> String = { Uuid.random().toString() }
    ): List<CourseChangePreviewItem> {
        return simulate(
            coursesWithWeeks = coursesWithWeeks,
            changes = changes,
            courseTableId = courseTableId,
            existingExams = existingExams,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStartDate,
            idGenerator = idGenerator
        ).previews
    }

    /**
     * 根据选中的课程/考试变更列表与当前本地数据，规划数据库原子操作计划（纯函数，无 IO 副作用）。
     */
    fun planCourseChanges(
        coursesWithWeeks: List<CourseWithWeeks>,
        changes: List<AiParsedCourseChange>,
        courseTableId: String = "",
        existingExams: List<ScheduleEvent> = emptyList(),
        today: LocalDate? = null,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null,
        idGenerator: () -> String = { Uuid.random().toString() }
    ): CourseChangePlan {
        return simulate(
            coursesWithWeeks = coursesWithWeeks,
            changes = changes,
            courseTableId = courseTableId,
            existingExams = existingExams,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStartDate,
            idGenerator = idGenerator
        ).plan
    }

    private fun simulate(
        coursesWithWeeks: List<CourseWithWeeks>,
        changes: List<AiParsedCourseChange>,
        courseTableId: String,
        existingExams: List<ScheduleEvent>,
        today: LocalDate?,
        currentWeek: Int?,
        semesterStartDate: LocalDate?,
        idGenerator: () -> String
    ): SimulationResult {
        val working = coursesWithWeeks.map { item ->
            item.copy(weeks = item.weeks.distinctBy { it.weekNumber }.sortedBy { it.weekNumber })
        }.toMutableList()
        val workingExams = existingExams
            .filter { it.type == SmartScheduleParser.TYPE_EXAM }
            .toMutableList()
        val operations = mutableListOf<CourseChangeDbOperation>()
        val examOperations = mutableListOf<ExamChangeDbOperation>()
        val previews = mutableListOf<CourseChangePreviewItem>()
        val skipped = mutableListOf<CourseChangePreviewItem>()
        val appliedIndices = mutableSetOf<Int>()
        var appliedCount = 0

        changes.forEachIndexed { index, rawChange ->
            val change = normalizeChange(rawChange)
            val previewId = idGenerator()
            val outcome = when (change.action) {
                CourseChangeAction.RESCHEDULE -> planReschedule(
                    working = working,
                    change = change,
                    previewId = previewId,
                    operations = operations,
                    idGenerator = idGenerator
                )
                CourseChangeAction.CANCEL -> planCancel(
                    working = working,
                    change = change,
                    previewId = previewId,
                    operations = operations
                )
                CourseChangeAction.ADD -> planAdd(
                    working = working,
                    change = change,
                    previewId = previewId,
                    courseTableId = courseTableId,
                    operations = operations,
                    idGenerator = idGenerator
                )
                CourseChangeAction.CHANGE_LOCATION -> planChangeLocation(
                    working = working,
                    change = change,
                    previewId = previewId,
                    operations = operations,
                    idGenerator = idGenerator
                )
                CourseChangeAction.ADD_COURSE -> planAddCourse(
                    working = working,
                    change = change,
                    previewId = previewId,
                    courseTableId = courseTableId,
                    operations = operations,
                    idGenerator = idGenerator
                )
                CourseChangeAction.DELETE_COURSE -> planDeleteCourse(
                    working = working,
                    change = change,
                    previewId = previewId,
                    operations = operations
                )
                CourseChangeAction.EXAM_CHANGE -> planExamChange(
                    workingExams = workingExams,
                    change = change,
                    previewId = previewId,
                    today = today,
                    currentWeek = currentWeek,
                    semesterStartDate = semesterStartDate,
                    examOperations = examOperations
                )
            }
            previews.add(outcome)
            if (outcome.canApply) {
                appliedCount++
                appliedIndices.add(index)
            } else {
                skipped.add(outcome)
            }
        }

        return SimulationResult(
            previews = previews,
            plan = CourseChangePlan(
                operations = operations,
                appliedCount = appliedCount,
                skippedItems = skipped,
                examOperations = examOperations,
                appliedChangeIndices = appliedIndices
            )
        )
    }

    private fun planReschedule(
        working: MutableList<CourseWithWeeks>,
        change: AiParsedCourseChange,
        previewId: String,
        operations: MutableList<CourseChangeDbOperation>,
        idGenerator: () -> String
    ): CourseChangePreviewItem {
        val toWeek = change.toWeek?.takeIf { it in 1..MAX_WEEK_NUMBER }
        val toDay = change.toDay?.takeIf { it in 1..7 }
        val match = matchExistingCourse(
            working = working,
            courseName = change.courseName,
            targetWeek = change.fromWeek,
            targetDay = change.fromDay,
            startSection = change.fromStartSection,
            endSection = change.fromEndSection
        )
        if (match is MatchOutcome.Unmatched) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = formatCandidateSlot(
                    week = change.fromWeek,
                    day = change.fromDay,
                    startSection = change.fromStartSection,
                    endSection = change.fromEndSection,
                    location = null
                ),
                targetSummary = formatCandidateSlot(
                    week = toWeek,
                    day = toDay,
                    startSection = change.toStartSection,
                    endSection = change.toEndSection,
                    location = change.location
                ),
                reason = match.reason
            )
        }

        val matched = (match as MatchOutcome.Matched).item
        val matchedCourse = matched.course
        val fromWeek = change.fromWeek!!
        val targetWeek = toWeek ?: return unmatchedPreview(
            id = previewId,
            change = change,
            originalSummary = formatCourseSlot(fromWeek, matchedCourse),
            targetSummary = null,
            reason = "缺少调整后的目标周次"
        )
        val targetDay = toDay ?: matchedCourse.day
        val (targetStart, targetEnd) = resolveTargetSections(
            requestedStart = change.toStartSection,
            requestedEnd = change.toEndSection,
            fallbackCourse = matchedCourse
        )
        val targetPosition = change.location?.trim()?.takeIf { it.isNotEmpty() } ?: matchedCourse.position

        val existingWeeks = matched.weeks.map { it.weekNumber }.distinct().sorted()
        val remainingWeeks = existingWeeks.filter { it != fromWeek }

        val usesSections = targetStart != null && targetEnd != null
        val updatedFieldsCourse = matchedCourse.copy(
            day = targetDay,
            startSection = if (usesSections) targetStart else matchedCourse.startSection,
            endSection = if (usesSections) targetEnd else matchedCourse.endSection,
            isCustomTime = if (usesSections) false else matchedCourse.isCustomTime,
            customStartTime = if (usesSections) null else matchedCourse.customStartTime,
            customEndTime = if (usesSections) null else matchedCourse.customEndTime,
            position = targetPosition
        )

        if (targetWeek == fromWeek &&
            targetDay == matchedCourse.day &&
            updatedFieldsCourse.startSection == matchedCourse.startSection &&
            updatedFieldsCourse.endSection == matchedCourse.endSection &&
            updatedFieldsCourse.isCustomTime == matchedCourse.isCustomTime &&
            updatedFieldsCourse.customStartTime == matchedCourse.customStartTime &&
            updatedFieldsCourse.customEndTime == matchedCourse.customEndTime &&
            updatedFieldsCourse.position.trim() == matchedCourse.position.trim()
        ) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = formatCourseSlot(fromWeek, matchedCourse),
                targetSummary = formatCourseSlot(targetWeek, updatedFieldsCourse),
                reason = "调整前后周次、时段与地点完全一致，无需变更"
            )
        }

        val warningMessage: String?
        if (remainingWeeks.isEmpty()) {
            val conflicts = findConflictingCourses(
                working = working,
                candidateCourse = updatedFieldsCourse,
                candidateWeeks = listOf(targetWeek),
                excludeCourseId = matchedCourse.id
            )
            warningMessage = formatConflictWarning(
                conflicts = conflicts,
                selfCourseName = matchedCourse.name,
                prefix = "注意：调整后的时段与已有课程"
            )
            operations.add(CourseChangeDbOperation.UpdateCourse(updatedFieldsCourse))
            operations.add(CourseChangeDbOperation.UpdateCourseWeeks(matchedCourse.id, listOf(targetWeek)))
            replaceWorkingCourse(
                working = working,
                courseId = matchedCourse.id,
                replacement = CourseWithWeeks(
                    course = updatedFieldsCourse,
                    weeks = listOf(CourseWeek(courseId = matchedCourse.id, weekNumber = targetWeek))
                )
            )
        } else {
            operations.add(CourseChangeDbOperation.UpdateCourseWeeks(matchedCourse.id, remainingWeeks))
            val newId = idGenerator()
            val clonedCourse = updatedFieldsCourse.copy(id = newId)
            operations.add(CourseChangeDbOperation.InsertCourse(clonedCourse, listOf(targetWeek)))
            replaceWorkingCourse(
                working = working,
                courseId = matchedCourse.id,
                replacement = CourseWithWeeks(
                    course = matchedCourse,
                    weeks = remainingWeeks.map { CourseWeek(courseId = matchedCourse.id, weekNumber = it) }
                )
            )
            val conflicts = findConflictingCourses(
                working = working,
                candidateCourse = clonedCourse,
                candidateWeeks = listOf(targetWeek)
            )
            warningMessage = formatConflictWarning(
                conflicts = conflicts,
                selfCourseName = matchedCourse.name,
                prefix = "注意：调整后的时段与已有课程"
            )
            working.add(
                CourseWithWeeks(
                    course = clonedCourse,
                    weeks = listOf(CourseWeek(courseId = newId, weekNumber = targetWeek))
                )
            )
        }

        return CourseChangePreviewItem(
            id = previewId,
            change = change,
            canApply = true,
            matchedCourseId = matchedCourse.id,
            originalSummary = formatCourseSlot(fromWeek, matchedCourse),
            targetSummary = formatCourseSlot(targetWeek, updatedFieldsCourse),
            warningMessage = warningMessage
        )
    }

    private fun planCancel(
        working: MutableList<CourseWithWeeks>,
        change: AiParsedCourseChange,
        previewId: String,
        operations: MutableList<CourseChangeDbOperation>
    ): CourseChangePreviewItem {
        val targetWeek = change.fromWeek ?: change.toWeek
        val targetDay = change.fromDay ?: change.toDay
        val targetStart = change.fromStartSection ?: change.toStartSection
        val targetEnd = change.fromEndSection ?: change.toEndSection

        val match = matchExistingCourse(
            working = working,
            courseName = change.courseName,
            targetWeek = targetWeek,
            targetDay = targetDay,
            startSection = targetStart,
            endSection = targetEnd
        )
        if (match is MatchOutcome.Unmatched) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = formatCandidateSlot(targetWeek, targetDay, targetStart, targetEnd, null),
                targetSummary = "停课移除",
                reason = match.reason
            )
        }

        val matched = (match as MatchOutcome.Matched).item
        val matchedCourse = matched.course
        val weekToRemove = targetWeek!!
        val existingWeeks = matched.weeks.map { it.weekNumber }.distinct().sorted()
        val remainingWeeks = existingWeeks.filter { it != weekToRemove }

        if (remainingWeeks.isEmpty()) {
            operations.add(CourseChangeDbOperation.DeleteCourse(matchedCourse.id))
            working.removeAll { it.course.id == matchedCourse.id }
        } else {
            operations.add(CourseChangeDbOperation.UpdateCourseWeeks(matchedCourse.id, remainingWeeks))
            replaceWorkingCourse(
                working = working,
                courseId = matchedCourse.id,
                replacement = CourseWithWeeks(
                    course = matchedCourse,
                    weeks = remainingWeeks.map { CourseWeek(courseId = matchedCourse.id, weekNumber = it) }
                )
            )
        }

        return CourseChangePreviewItem(
            id = previewId,
            change = change,
            canApply = true,
            matchedCourseId = matchedCourse.id,
            originalSummary = formatCourseSlot(weekToRemove, matchedCourse),
            targetSummary = "停课（移除第${weekToRemove}周）"
        )
    }

    private fun planAdd(
        working: MutableList<CourseWithWeeks>,
        change: AiParsedCourseChange,
        previewId: String,
        courseTableId: String,
        operations: MutableList<CourseChangeDbOperation>,
        idGenerator: () -> String
    ): CourseChangePreviewItem {
        val targetWeek = (change.toWeek ?: change.fromWeek)?.takeIf { it in 1..MAX_WEEK_NUMBER }
        val targetDay = (change.toDay ?: change.fromDay)?.takeIf { it in 1..7 }
        val rawStart = change.toStartSection ?: change.fromStartSection
        val rawEnd = change.toEndSection ?: change.fromEndSection ?: rawStart
        val (targetStart, targetEnd) = normalizeSectionPair(rawStart, rawEnd)
        val cleanName = cleanCourseName(change.courseName)

        if (cleanName.isBlank() || targetWeek == null || targetDay == null || targetStart == null || targetEnd == null) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = formatCandidateSlot(targetWeek, targetDay, targetStart, targetEnd, change.location),
                reason = "补课时间或课程名不完整，需包含周次、星期与节次"
            )
        }

        val template = findMatchingCoursesByName(working, cleanName).firstOrNull()?.course
        val resolvedTableId = courseTableId.ifBlank { template?.courseTableId.orEmpty() }
        val resolvedTeacher = change.teacher?.trim()?.takeIf { it.isNotEmpty() } ?: template?.teacher.orEmpty()
        val resolvedPosition = change.location?.trim()?.takeIf { it.isNotEmpty() } ?: template?.position.orEmpty()
        val resolvedColorInt = template?.colorInt ?: defaultColorForName(cleanName)
        val resolvedRemark = change.reason?.trim()?.takeIf { it.isNotEmpty() } ?: template?.remark

        val newId = idGenerator()
        val newCourse = Course(
            id = newId,
            courseTableId = resolvedTableId,
            name = template?.name ?: cleanName,
            teacher = resolvedTeacher,
            position = resolvedPosition,
            day = targetDay,
            startSection = targetStart,
            endSection = targetEnd,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = resolvedColorInt,
            remark = resolvedRemark,
            credit = template?.credit,
            courseCode = template?.courseCode
        )

        val conflicts = findConflictingCourses(
            working = working,
            candidateCourse = newCourse,
            candidateWeeks = listOf(targetWeek)
        )
        val warningMessage = formatConflictWarning(
            conflicts = conflicts,
            selfCourseName = newCourse.name,
            prefix = "注意：与课表已有课程"
        )

        operations.add(CourseChangeDbOperation.InsertCourse(newCourse, listOf(targetWeek)))
        working.add(
            CourseWithWeeks(
                course = newCourse,
                weeks = listOf(CourseWeek(courseId = newId, weekNumber = targetWeek))
            )
        )

        return CourseChangePreviewItem(
            id = previewId,
            change = change,
            canApply = true,
            matchedCourseId = template?.id,
            originalSummary = null,
            targetSummary = formatCandidateSlot(targetWeek, targetDay, targetStart, targetEnd, resolvedPosition),
            warningMessage = warningMessage
        )
    }

    private fun planChangeLocation(
        working: MutableList<CourseWithWeeks>,
        change: AiParsedCourseChange,
        previewId: String,
        operations: MutableList<CourseChangeDbOperation>,
        idGenerator: () -> String
    ): CourseChangePreviewItem {
        val targetWeek = change.fromWeek ?: change.toWeek
        val targetDay = change.fromDay ?: change.toDay
        val targetStart = change.fromStartSection ?: change.toStartSection
        val targetEnd = change.fromEndSection ?: change.toEndSection
        val newLocation = change.location?.trim()?.takeIf { it.isNotEmpty() }

        if (newLocation == null) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = formatCandidateSlot(targetWeek, targetDay, targetStart, targetEnd, null),
                targetSummary = null,
                reason = "未识别到调整后的新教室"
            )
        }

        val match = matchExistingCourse(
            working = working,
            courseName = change.courseName,
            targetWeek = targetWeek,
            targetDay = targetDay,
            startSection = targetStart,
            endSection = targetEnd
        )
        if (match is MatchOutcome.Unmatched) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = formatCandidateSlot(targetWeek, targetDay, targetStart, targetEnd, null),
                targetSummary = newLocation,
                reason = match.reason
            )
        }

        val matched = (match as MatchOutcome.Matched).item
        val matchedCourse = matched.course
        val weekToChange = targetWeek!!
        if (newLocation == matchedCourse.position.trim()) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = formatCourseSlot(weekToChange, matchedCourse),
                targetSummary = formatCourseSlot(weekToChange, matchedCourse),
                reason = "新教室与原教室一致（$newLocation），无需修改"
            )
        }
        val existingWeeks = matched.weeks.map { it.weekNumber }.distinct().sorted()
        val remainingWeeks = existingWeeks.filter { it != weekToChange }

        val updatedCourse = matchedCourse.copy(position = newLocation)
        if (remainingWeeks.isEmpty()) {
            operations.add(CourseChangeDbOperation.UpdateCourse(updatedCourse))
            replaceWorkingCourse(
                working = working,
                courseId = matchedCourse.id,
                replacement = matched.copy(course = updatedCourse)
            )
        } else {
            operations.add(CourseChangeDbOperation.UpdateCourseWeeks(matchedCourse.id, remainingWeeks))
            val newId = idGenerator()
            val clonedCourse = updatedCourse.copy(id = newId)
            operations.add(CourseChangeDbOperation.InsertCourse(clonedCourse, listOf(weekToChange)))
            replaceWorkingCourse(
                working = working,
                courseId = matchedCourse.id,
                replacement = CourseWithWeeks(
                    course = matchedCourse,
                    weeks = remainingWeeks.map { CourseWeek(courseId = matchedCourse.id, weekNumber = it) }
                )
            )
            working.add(
                CourseWithWeeks(
                    course = clonedCourse,
                    weeks = listOf(CourseWeek(courseId = newId, weekNumber = weekToChange))
                )
            )
        }

        return CourseChangePreviewItem(
            id = previewId,
            change = change,
            canApply = true,
            matchedCourseId = matchedCourse.id,
            originalSummary = formatCourseSlot(weekToChange, matchedCourse),
            targetSummary = formatCourseSlot(weekToChange, updatedCourse)
        )
    }

    private fun planAddCourse(
        working: MutableList<CourseWithWeeks>,
        change: AiParsedCourseChange,
        previewId: String,
        courseTableId: String,
        operations: MutableList<CourseChangeDbOperation>,
        idGenerator: () -> String
    ): CourseChangePreviewItem {
        val cleanName = cleanCourseName(change.courseName)
        val targetDay = (change.toDay ?: change.fromDay)?.takeIf { it in 1..7 }
        val rawStart = change.toStartSection ?: change.fromStartSection
        val rawEnd = change.toEndSection ?: change.fromEndSection ?: rawStart
        val (targetStart, targetEnd) = normalizeSectionPair(rawStart, rawEnd)
        val customStart = normalizeTimeString(change.customStartTime)
        val customEnd = normalizeTimeString(change.customEndTime)
        val hasValidCustomTime = customStart != null && customEnd != null &&
            timeToMinutes(customStart) < timeToMinutes(customEnd)
        val usesStandardSections = targetStart != null && targetEnd != null

        val resolvedWeeks = resolveCourseWeeks(change.weeks, change.weeksText)
        val candidateTimeSummary = buildAddCourseSummary(
            weeks = resolvedWeeks,
            day = targetDay,
            startSection = targetStart,
            endSection = targetEnd,
            customStartTime = if (usesStandardSections) null else customStart,
            customEndTime = if (usesStandardSections) null else customEnd,
            location = change.location,
            teacher = change.teacher
        )

        if (cleanName.isBlank()) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = candidateTimeSummary,
                reason = "未识别到课程名称，不可应用"
            )
        }
        if (resolvedWeeks.isEmpty()) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = candidateTimeSummary,
                reason = "未解析到上课周次（如 1-16周、1-16单周），不可应用"
            )
        }
        if (targetDay == null) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = candidateTimeSummary,
                reason = "未解析到上课星期，不可应用"
            )
        }
        if (!usesStandardSections && !hasValidCustomTime) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = candidateTimeSummary,
                reason = "未解析到上课节次或起止时间，不可应用"
            )
        }

        val nameMatches = working.filter { normalizeCourseKey(it.course.name) == normalizeCourseKey(cleanName) }
        val template = nameMatches.firstOrNull()?.course
        val resolvedTableId = courseTableId.ifBlank { template?.courseTableId.orEmpty() }
        val resolvedTeacher = change.teacher?.trim()?.takeIf { it.isNotEmpty() } ?: template?.teacher.orEmpty()
        val resolvedPosition = change.location?.trim()?.takeIf { it.isNotEmpty() }.orEmpty()
        val colorMap = CourseColorAllocator.buildCourseColorMap(working.map { it.course }, COLOR_POOL_SIZE)
        val resolvedColorInt = CourseColorAllocator.allocateColor(
            existingNameToColor = colorMap,
            courseName = template?.name ?: cleanName,
            poolSize = COLOR_POOL_SIZE
        )

        val newId = idGenerator()
        val newCourse = Course(
            id = newId,
            courseTableId = resolvedTableId,
            name = template?.name ?: cleanName,
            teacher = resolvedTeacher,
            position = resolvedPosition,
            day = targetDay,
            startSection = if (usesStandardSections) targetStart else null,
            endSection = if (usesStandardSections) targetEnd else null,
            isCustomTime = !usesStandardSections,
            customStartTime = if (usesStandardSections) null else customStart,
            customEndTime = if (usesStandardSections) null else customEnd,
            colorInt = resolvedColorInt,
            remark = change.reason?.trim()?.takeIf { it.isNotEmpty() },
            credit = template?.credit,
            courseCode = template?.courseCode
        )

        val warningMessage = detectAddCourseWarning(
            working = working,
            newCourse = newCourse,
            newWeeks = resolvedWeeks,
            sameNameExists = nameMatches.isNotEmpty()
        )

        operations.add(CourseChangeDbOperation.InsertCourse(newCourse, resolvedWeeks))
        working.add(
            CourseWithWeeks(
                course = newCourse,
                weeks = resolvedWeeks.map { CourseWeek(courseId = newId, weekNumber = it) }
            )
        )

        return CourseChangePreviewItem(
            id = previewId,
            change = change.copy(weeks = resolvedWeeks),
            canApply = true,
            matchedCourseId = template?.id,
            originalSummary = null,
            targetSummary = buildAddCourseSummary(
                weeks = resolvedWeeks,
                day = targetDay,
                startSection = newCourse.startSection,
                endSection = newCourse.endSection,
                customStartTime = newCourse.customStartTime,
                customEndTime = newCourse.customEndTime,
                location = newCourse.position,
                teacher = newCourse.teacher
            ),
            warningMessage = warningMessage
        )
    }

    private fun planDeleteCourse(
        working: MutableList<CourseWithWeeks>,
        change: AiParsedCourseChange,
        previewId: String,
        operations: MutableList<CourseChangeDbOperation>
    ): CourseChangePreviewItem {
        val cleanName = cleanCourseName(change.courseName)
        if (cleanName.isBlank()) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = "删除整门课程",
                reason = "未指定要删除的课程名称"
            )
        }

        val trimExact = working.filter { it.course.name.trim() == cleanName }
        val normalizedKey = normalizeCourseKey(cleanName)
        val matched = when {
            trimExact.isNotEmpty() -> trimExact
            else -> {
                val keyExact = working.filter { normalizeCourseKey(it.course.name) == normalizedKey }
                if (keyExact.isNotEmpty()) {
                    keyExact
                } else if (normalizedKey.length >= 2) {
                    val fuzzy = working.filter { item ->
                        val candidate = normalizeCourseKey(item.course.name)
                        candidate.isNotEmpty() && (candidate.contains(normalizedKey) || normalizedKey.contains(candidate))
                    }
                    val distinctNames = fuzzy.map { normalizeCourseKey(it.course.name) }.distinct()
                    if (distinctNames.size > 1) {
                        val candidateLabels = fuzzy.map { it.course.name.trim() }.distinct().take(3).joinToString("、")
                        return unmatchedPreview(
                            id = previewId,
                            change = change,
                            originalSummary = null,
                            targetSummary = "删除整门课程",
                            reason = "匹配到多门相近课程（$candidateLabels），请指定完整课程名称"
                        )
                    }
                    fuzzy
                } else {
                    emptyList()
                }
            }
        }

        if (matched.isEmpty()) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = "删除整门课程",
                reason = "未在当前课表中找到课程「$cleanName」"
            )
        }

        val matchedIds = matched.map { it.course.id }.toSet()
        val distinctWeeks = matched.flatMap { item -> item.weeks.map { it.weekNumber } }.distinct().sorted()
        val totalWeekRecords = matched.sumOf { it.weeks.size }
        val weeksDesc = if (distinctWeeks.isNotEmpty()) formatWeeksBadge(distinctWeeks) else "无周次"
        val originalSummary = "共 ${matched.size} 个时段（${weeksDesc}，累计 ${totalWeekRecords} 条周次记录）"

        matched.forEach { item ->
            operations.add(CourseChangeDbOperation.DeleteCourse(item.course.id))
        }
        working.removeAll { it.course.id in matchedIds }

        return CourseChangePreviewItem(
            id = previewId,
            change = change.copy(courseName = matched.first().course.name),
            canApply = true,
            matchedCourseId = matched.first().course.id,
            originalSummary = originalSummary,
            targetSummary = "删除整门课程（所有周次）"
        )
    }

    private fun planExamChange(
        workingExams: MutableList<ScheduleEvent>,
        change: AiParsedCourseChange,
        previewId: String,
        today: LocalDate?,
        currentWeek: Int?,
        semesterStartDate: LocalDate?,
        examOperations: MutableList<ExamChangeDbOperation>
    ): CourseChangePreviewItem {
        val cleanName = cleanCourseName(change.courseName)
        if (cleanName.isBlank()) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = if (change.examCancel) "已取消" else null,
                reason = "未识别到考试课程名称"
            )
        }
        if (workingExams.isEmpty()) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = if (change.examCancel) "已取消" else null,
                reason = "当前课表暂无已导入的考试记录"
            )
        }

        val nameMatched = matchExamsByName(workingExams, cleanName)
        if (nameMatched.isEmpty()) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = null,
                targetSummary = if (change.examCancel) "已取消" else null,
                reason = "未在本地已导入考试中找到「$cleanName」"
            )
        }

        var candidates = nameMatched
        val resolvedFromDate = normalizeDateString(change.fromDate)
            ?: resolveDateFromWeekDay(change.fromWeek, change.fromDay, today, currentWeek, semesterStartDate)
        if (resolvedFromDate != null) {
            val byDate = candidates.filter { it.date.trim() == resolvedFromDate }
            if (byDate.isEmpty()) {
                return unmatchedPreview(
                    id = previewId,
                    change = change,
                    originalSummary = "$cleanName · $resolvedFromDate",
                    targetSummary = if (change.examCancel) "已取消" else null,
                    reason = "未找到 $resolvedFromDate 的「$cleanName」已导入考试"
                )
            }
            candidates = byDate
        }

        val normFromStart = normalizeTimeString(change.fromStartTime)
        if (normFromStart != null) {
            val exactTime = candidates.filter { normalizeTimeString(it.startTime) == normFromStart }
            val nearTime = if (exactTime.isNotEmpty()) {
                exactTime
            } else {
                val targetMin = timeToMinutes(normFromStart)
                candidates.filter { exam ->
                    val examMin = normalizeTimeString(exam.startTime)?.let(::timeToMinutes)
                    examMin != null && abs(examMin - targetMin) <= 30
                }
            }
            if (nearTime.isEmpty()) {
                return unmatchedPreview(
                    id = previewId,
                    change = change,
                    originalSummary = "$cleanName · $normFromStart",
                    targetSummary = if (change.examCancel) "已取消" else null,
                    reason = "未找到 $normFromStart 开始的「$cleanName」已导入考试"
                )
            }
            candidates = nearTime
        }

        val normFromLoc = change.fromLocation?.let(::normalizeCourseKey)?.takeIf { it.isNotEmpty() }
        if (normFromLoc != null) {
            val byLoc = candidates.filter { exam ->
                val locKey = exam.location?.let(::normalizeCourseKey).orEmpty()
                locKey.isNotEmpty() && (locKey.contains(normFromLoc) || normFromLoc.contains(locKey))
            }
            if (byLoc.isEmpty()) {
                return unmatchedPreview(
                    id = previewId,
                    change = change,
                    originalSummary = "$cleanName · ${change.fromLocation}",
                    targetSummary = if (change.examCancel) "已取消" else null,
                    reason = "未找到地点在 ${change.fromLocation} 的「$cleanName」考试"
                )
            }
            candidates = byLoc
        }

        if (candidates.size > 1) {
            val brief = candidates.take(3).joinToString("；") { formatExamSlotSummary(it) }
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = brief,
                targetSummary = if (change.examCancel) "已取消" else null,
                reason = "匹配到 ${candidates.size} 场「$cleanName」考试（$brief），请补充原日期、时间或地点以区分"
            )
        }

        val matchedExam = candidates.single()
        val originalSummary = "${matchedExam.title} · ${formatExamSlotSummary(matchedExam)}"

        if (matchedExam.title.contains("已取消") || matchedExam.detail?.contains("已取消") == true) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = originalSummary,
                targetSummary = if (change.examCancel) "已取消" else null,
                reason = "该场考试已标记为取消，无需重复变更"
            )
        }

        if (change.examCancel) {
            examOperations.add(ExamChangeDbOperation.DeleteExam(matchedExam))
            workingExams.removeAll { it.id == matchedExam.id }
            return CourseChangePreviewItem(
                id = previewId,
                change = change,
                canApply = true,
                matchedCourseId = matchedExam.id,
                originalSummary = originalSummary,
                targetSummary = "已取消（从本地考试日程删除）"
            )
        }

        val newTitle = change.newTitle?.trim()?.takeIf { it.isNotEmpty() } ?: matchedExam.title
        val newDate = normalizeDateString(change.toDate)
            ?: resolveDateFromWeekDay(change.toWeek, change.toDay, today, currentWeek, semesterStartDate)
            ?: matchedExam.date
        val requestedStart = normalizeTimeString(change.toStartTime)
        val requestedEnd = normalizeTimeString(change.toEndTime)
        val newStartTime = requestedStart ?: matchedExam.startTime
        val newEndTime = when {
            requestedEnd != null -> requestedEnd
            requestedStart != null && requestedStart != normalizeTimeString(matchedExam.startTime) -> null
            else -> matchedExam.endTime
        }
        val newLocation = change.location?.trim()?.takeIf { it.isNotEmpty() } ?: matchedExam.location

        if (newStartTime != null && newEndTime != null && timeToMinutes(newEndTime) <= timeToMinutes(newStartTime)) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = originalSummary,
                targetSummary = null,
                reason = "考试结束时间必须晚于开始时间（$newStartTime - $newEndTime）"
            )
        }

        val updatedExam = matchedExam.copy(
            title = newTitle,
            date = newDate,
            startTime = newStartTime,
            endTime = newEndTime,
            location = newLocation
        )
        if (updatedExam == matchedExam) {
            return unmatchedPreview(
                id = previewId,
                change = change,
                originalSummary = originalSummary,
                targetSummary = null,
                reason = "未识别到需要变更的考试日期、时间、地点或标题"
            )
        }

        examOperations.add(ExamChangeDbOperation.UpdateExam(updatedExam))
        val idx = workingExams.indexOfFirst { it.id == matchedExam.id }
        if (idx >= 0) {
            workingExams[idx] = updatedExam
        }

        val targetSummary = if (updatedExam.title != matchedExam.title) {
            "${updatedExam.title} · ${formatExamSlotSummary(updatedExam)}"
        } else {
            formatExamSlotSummary(updatedExam)
        }

        return CourseChangePreviewItem(
            id = previewId,
            change = change,
            canApply = true,
            matchedCourseId = matchedExam.id,
            originalSummary = originalSummary,
            targetSummary = targetSummary
        )
    }

    private fun matchExistingCourse(
        working: List<CourseWithWeeks>,
        courseName: String,
        targetWeek: Int?,
        targetDay: Int?,
        startSection: Int?,
        endSection: Int?
    ): MatchOutcome {
        val cleanName = cleanCourseName(courseName)
        if (cleanName.isBlank()) {
            return MatchOutcome.Unmatched("未匹配到本地课程（课程名称为空）")
        }

        val nameMatches = findMatchingCoursesByName(working, cleanName)
        if (nameMatches.isEmpty()) {
            return MatchOutcome.Unmatched("未匹配到本地课程「$cleanName」，请先去课表确认课程")
        }
        val distinctMatchedNames = nameMatches.map { normalizeCourseKey(it.course.name) }.distinct()
        if (distinctMatchedNames.size > 1) {
            val labels = nameMatches.map { it.course.name.trim() }.distinct().take(3).joinToString("、")
            return MatchOutcome.Unmatched("匹配到多门同名或相近课程（$labels），请补充完整课程名称")
        }

        if (targetWeek == null || targetWeek !in 1..MAX_WEEK_NUMBER) {
            return MatchOutcome.Unmatched("未匹配到本地课程（缺少原周次，请先去课表确认）")
        }

        val weekMatches = nameMatches.filter { item ->
            item.weeks.any { it.weekNumber == targetWeek }
        }
        if (weekMatches.isEmpty()) {
            return MatchOutcome.Unmatched("未匹配到本地课程（第${targetWeek}周无「$cleanName」排课）")
        }

        val dayMatches = if (targetDay != null && targetDay in 1..7) {
            weekMatches.filter { it.course.day == targetDay }
        } else {
            weekMatches
        }
        if (dayMatches.isEmpty()) {
            val dayLabel = targetDay?.let { "周${weekdayCn(it)}" }.orEmpty()
            return MatchOutcome.Unmatched("未匹配到本地课程（第${targetWeek}周${dayLabel}无「$cleanName」排课）")
        }

        val (reqStart, reqEnd) = normalizeSectionPair(startSection, endSection ?: startSection)
        val finalCandidates = if (reqStart != null && reqEnd != null) {
            val exactSectionMatches = dayMatches.filter { item ->
                item.course.startSection == reqStart && item.course.endSection == reqEnd
            }
            if (exactSectionMatches.isNotEmpty()) {
                exactSectionMatches
            } else {
                val reqTimeRange = sectionMinuteRange(reqStart, reqEnd)
                val overlapMatches = dayMatches.filter { item ->
                    val s = item.course.startSection
                    val e = item.course.endSection
                    if (s != null && e != null) {
                        maxOf(s, reqStart) <= minOf(e, reqEnd)
                    } else if (item.course.isCustomTime && reqTimeRange != null) {
                        val customRange = courseMinuteRange(item.course)
                        customRange != null &&
                            maxOf(customRange.first, reqTimeRange.first) < minOf(customRange.second, reqTimeRange.second)
                    } else {
                        false
                    }
                }
                if (overlapMatches.isEmpty()) {
                    return MatchOutcome.Unmatched(
                        "未匹配到本地课程（第${targetWeek}周第${reqStart}-${reqEnd}节无「$cleanName」排课）"
                    )
                }
                overlapMatches
            }
        } else {
            dayMatches
        }

        if (finalCandidates.size > 1) {
            val brief = finalCandidates.take(3).joinToString("；") { formatConflictBrief(it) }
            return MatchOutcome.Unmatched(
                "匹配到 ${finalCandidates.size} 个「$cleanName」时段（$brief），请补充星期或节次以区分"
            )
        }

        return MatchOutcome.Matched(finalCandidates.single())
    }

    internal fun findMatchingCoursesByName(
        courses: List<CourseWithWeeks>,
        courseName: String
    ): List<CourseWithWeeks> {
        val target = normalizeCourseKey(courseName)
        if (target.isEmpty()) return emptyList()

        val exactMatches = courses.filter { normalizeCourseKey(it.course.name) == target }
        if (exactMatches.isNotEmpty()) return exactMatches

        return courses.filter { item ->
            val candidate = normalizeCourseKey(item.course.name)
            candidate.isNotEmpty() && (candidate.contains(target) || target.contains(candidate))
        }
    }

    private fun normalizeChange(change: AiParsedCourseChange): AiParsedCourseChange {
        val (fromS, fromE) = normalizeSectionPair(change.fromStartSection, change.fromEndSection)
        val (toS, toE) = normalizeSectionPair(change.toStartSection, change.toEndSection)
        return change.copy(
            courseName = cleanCourseName(change.courseName),
            fromStartSection = fromS,
            fromEndSection = fromE,
            toStartSection = toS,
            toEndSection = toE,
            location = change.location?.let(::normalizeDashes)?.trim()?.takeIf { it.isNotEmpty() },
            teacher = change.teacher?.trim()?.takeIf { it.isNotEmpty() },
            reason = change.reason?.trim()?.takeIf { it.isNotEmpty() },
            fromLocation = change.fromLocation?.let(::normalizeDashes)?.trim()?.takeIf { it.isNotEmpty() },
            newTitle = change.newTitle?.let(::cleanCourseName)?.takeIf { it.isNotEmpty() }
        )
    }

    private fun resolveTargetSections(
        requestedStart: Int?,
        requestedEnd: Int?,
        fallbackCourse: Course
    ): Pair<Int?, Int?> {
        val normalized = normalizeSectionPair(requestedStart, requestedEnd ?: requestedStart)
        return if (normalized.first != null && normalized.second != null) {
            normalized
        } else {
            fallbackCourse.startSection to fallbackCourse.endSection
        }
    }

    private fun normalizeSectionPair(start: Int?, end: Int?): Pair<Int?, Int?> {
        if (start == null && end == null) return null to null
        val s = (start ?: end)!!.takeIf { it in 1..20 } ?: return null to null
        val e = (end ?: start)!!.takeIf { it in 1..20 } ?: s
        return minOf(s, e) to maxOf(s, e)
    }

    private fun replaceWorkingCourse(
        working: MutableList<CourseWithWeeks>,
        courseId: String,
        replacement: CourseWithWeeks
    ) {
        val idx = working.indexOfFirst { it.course.id == courseId }
        if (idx >= 0) {
            working[idx] = replacement
        }
    }

    private fun unmatchedPreview(
        id: String,
        change: AiParsedCourseChange,
        originalSummary: String?,
        targetSummary: String?,
        reason: String
    ): CourseChangePreviewItem {
        return CourseChangePreviewItem(
            id = id,
            change = change,
            canApply = false,
            matchedCourseId = null,
            originalSummary = originalSummary,
            targetSummary = targetSummary,
            mismatchReason = reason
        )
    }

    private fun formatCourseSlot(week: Int, course: Course): String {
        val loc = course.position.trim().takeIf { it.isNotEmpty() }
        return if (!course.isCustomTime && course.startSection != null && course.endSection != null) {
            formatCandidateSlot(week, course.day, course.startSection, course.endSection, loc)
                ?: "第${week}周 周${weekdayCn(course.day)}"
        } else {
            val timePart = listOfNotNull(course.customStartTime, course.customEndTime)
                .joinToString("-")
                .takeIf { it.isNotBlank() }
            listOfNotNull(
                "第${week}周",
                "周${weekdayCn(course.day)}",
                timePart,
                loc
            ).joinToString(" ")
        }
    }

    internal fun formatCandidateSlot(
        week: Int?,
        day: Int?,
        startSection: Int?,
        endSection: Int?,
        location: String?
    ): String? {
        val parts = buildList {
            if (week != null) add("第${week}周")
            if (day != null && day in 1..7) add("周${weekdayCn(day)}")
            if (startSection != null) {
                val end = endSection ?: startSection
                val sectionText = if (startSection == end) {
                    "第${startSection}节"
                } else {
                    "第${startSection}-${end}节"
                }
                val timeSuffix = sectionTimeText(startSection, end)
                add(if (timeSuffix != null) "$sectionText($timeSuffix)" else sectionText)
            }
            location?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    internal fun sectionTimeText(startSection: Int, endSection: Int): String? {
        val low = minOf(startSection, endSection)
        val high = maxOf(startSection, endSection)
        val startRange = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(low - 1) ?: return null
        val endRange = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(high - 1) ?: return null
        return "${formatMinutes(startRange.first)}-${formatMinutes(endRange.second)}"
    }

    private fun formatMinutes(totalMinutes: Int): String {
        val h = (totalMinutes / 60).toString().padStart(2, '0')
        val m = (totalMinutes % 60).toString().padStart(2, '0')
        return "$h:$m"
    }

    internal fun cleanCourseName(raw: String): String =
        raw.trim()
            .removePrefix("《")
            .removeSuffix("》")
            .trim()

    private fun normalizeCourseKey(raw: String): String =
        cleanCourseName(raw)
            .replace(Regex("""\s+"""), "")
            .replace('（', '(')
            .replace('）', ')')
            .lowercase()

    private fun normalizeDashes(text: String): String =
        text.replace('－', '-')
            .replace('—', '-')
            .replace('–', '-')
            .replace('−', '-')
            .replace('﹣', '-')

    private fun defaultColorForName(courseName: String): Int {
        val hash = courseName.hashCode()
        val positive = if (hash == Int.MIN_VALUE) 0 else abs(hash)
        return positive % COLOR_POOL_SIZE
    }

    /**
     * 解析周次文本为有序周次列表（支持 `1-16`、`1-16周`、`1-16单`、`1-16单周`、`1-16双周`、`1,3,5`、`1-8单,9-16双` 等写法）。
     * 未包含明确周次数字时返回空列表（绝不瞎猜）。
     */
    fun parseWeeksText(raw: String): List<Int> {
        val normalized = normalizeDashes(raw)
            .replace('~', '-')
            .replace('～', '-')
            .replace('至', '-')
            .replace('到', '-')
            .replace('（', '(')
            .replace('）', ')')
            .trim()
        if (normalized.isEmpty()) return emptyList()

        val result = mutableSetOf<Int>()
        val segments = normalized.split(Regex("""[,，、;；]+"""))
        for (rawSeg in segments) {
            val seg = rawSeg.trim()
            if (seg.isEmpty()) continue
            if ((seg.contains('节') || seg.contains(':')) && !seg.contains('周')) continue

            val isOddOnly = seg.contains('单')
            val isEvenOnly = seg.contains('双')
            if (isOddOnly && isEvenOnly) continue

            val consumedRanges = mutableListOf<IntRange>()
            for (match in WEEK_RANGE_REGEX.findAll(seg)) {
                consumedRanges.add(match.range)
                val start = match.groupValues[1].toIntOrNull() ?: continue
                val end = match.groupValues[2].toIntOrNull() ?: continue
                val low = minOf(start, end).coerceAtLeast(1)
                val high = maxOf(start, end).coerceAtMost(MAX_WEEK_NUMBER)
                if (low > high) continue
                for (w in low..high) {
                    if (isOddOnly && w % 2 == 0) continue
                    if (isEvenOnly && w % 2 == 1) continue
                    result.add(w)
                }
            }

            val withoutRanges = buildString {
                var idx = 0
                for (r in consumedRanges) {
                    if (idx < r.first) append(seg, idx, r.first)
                    append(' ')
                    idx = r.last + 1
                }
                if (idx < seg.length) append(seg, idx, seg.length)
            }
            for (match in STANDALONE_INT_REGEX.findAll(withoutRanges)) {
                val w = match.groupValues[1].toIntOrNull() ?: continue
                if (w !in 1..MAX_WEEK_NUMBER) continue
                if (isOddOnly && w % 2 == 0) continue
                if (isEvenOnly && w % 2 == 1) continue
                result.add(w)
            }
        }
        return result.sorted()
    }

    internal fun formatWeeksBadge(weeks: List<Int>): String {
        val sorted = weeks.filter { it in 1..MAX_WEEK_NUMBER }.distinct().sorted()
        if (sorted.isEmpty()) return ""
        if (sorted.size == 1) return "第${sorted.first()}周"
        val isContiguous = sorted.zipWithNext().all { (a, b) -> b == a + 1 }
        if (isContiguous) return "第${sorted.first()}-${sorted.last()}周"
        val isStepTwo = sorted.zipWithNext().all { (a, b) -> b == a + 2 }
        if (isStepTwo) {
            if (sorted.all { it % 2 == 1 }) return "第${sorted.first()}-${sorted.last()}单周"
            if (sorted.all { it % 2 == 0 }) return "第${sorted.first()}-${sorted.last()}双周"
        }
        return AiScheduleEventConverter.formatWeeksSummary(sorted)
    }

    private fun resolveCourseWeeks(weeks: List<Int>?, weeksText: String?): List<Int> {
        val direct = weeks
            ?.filter { it in 1..MAX_WEEK_NUMBER }
            ?.distinct()
            ?.sorted()
            .orEmpty()
        if (direct.isNotEmpty()) return direct
        val parsed = weeksText?.let(::parseWeeksText).orEmpty()
        return parsed
    }

    private fun buildAddCourseSummary(
        weeks: List<Int>,
        day: Int?,
        startSection: Int?,
        endSection: Int?,
        customStartTime: String?,
        customEndTime: String?,
        location: String?,
        teacher: String?
    ): String? {
        val parts = buildList {
            if (weeks.isNotEmpty()) add(formatWeeksBadge(weeks))
            if (day != null && day in 1..7) add("周${weekdayCn(day)}")
            if (startSection != null) {
                val end = endSection ?: startSection
                val secText = if (startSection == end) "第${startSection}节" else "第${startSection}-${end}节"
                val timeSuffix = sectionTimeText(startSection, end)
                add(if (timeSuffix != null) "$secText($timeSuffix)" else secText)
            } else if (customStartTime != null && customEndTime != null) {
                add("$customStartTime-$customEndTime")
            }
            location?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            teacher?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    private fun findConflictingCourses(
        working: List<CourseWithWeeks>,
        candidateCourse: Course,
        candidateWeeks: List<Int>,
        excludeCourseId: String? = null
    ): List<CourseWithWeeks> {
        val weekSet = candidateWeeks.toSet()
        val candidateRange = courseMinuteRange(candidateCourse)
        return working.filter { existing ->
            val c = existing.course
            if (excludeCourseId != null && c.id == excludeCourseId) return@filter false
            if (c.day != candidateCourse.day) return@filter false
            if (existing.weeks.none { it.weekNumber in weekSet }) return@filter false
            if (!c.isCustomTime && !candidateCourse.isCustomTime &&
                c.startSection != null && c.endSection != null &&
                candidateCourse.startSection != null && candidateCourse.endSection != null
            ) {
                maxOf(c.startSection, candidateCourse.startSection) <= minOf(c.endSection, candidateCourse.endSection)
            } else {
                val existingRange = courseMinuteRange(c)
                candidateRange != null && existingRange != null &&
                    maxOf(candidateRange.first, existingRange.first) < minOf(candidateRange.second, existingRange.second)
            }
        }
    }

    private fun detectAddCourseWarning(
        working: List<CourseWithWeeks>,
        newCourse: Course,
        newWeeks: List<Int>,
        sameNameExists: Boolean
    ): String? {
        val conflicts = findConflictingCourses(
            working = working,
            candidateCourse = newCourse,
            candidateWeeks = newWeeks
        )

        val sameNameKey = normalizeCourseKey(newCourse.name)
        val sameNameConflict = conflicts.firstOrNull { normalizeCourseKey(it.course.name) == sameNameKey }
        if (sameNameConflict != null) {
            return "警告：课表已存在同名课程「${sameNameConflict.course.name}」且时段冲突（${formatConflictBrief(sameNameConflict)}），仍可勾选新增"
        }
        val otherConflict = conflicts.firstOrNull()
        if (otherConflict != null) {
            return "注意：与课表已有课程「${otherConflict.course.name}」时段冲突（${formatConflictBrief(otherConflict)}），仍可勾选新增"
        }
        if (sameNameExists) {
            return "提示：课表中已有同名课程「${newCourse.name}」，将复用配色并新增此时段"
        }
        return null
    }

    private fun formatConflictWarning(
        conflicts: List<CourseWithWeeks>,
        selfCourseName: String,
        prefix: String
    ): String? {
        if (conflicts.isEmpty()) return null
        val selfKey = normalizeCourseKey(selfCourseName)
        val sameName = conflicts.firstOrNull { normalizeCourseKey(it.course.name) == selfKey }
        if (sameName != null) {
            return "警告：目标时段已存在同名课程「${sameName.course.name}」（${formatConflictBrief(sameName)}），请确认是否重复，仍可勾选应用"
        }
        val first = conflicts.first()
        return "$prefix「${first.course.name}」冲突（${formatConflictBrief(first)}），仍可勾选应用"
    }

    private fun sectionMinuteRange(startSection: Int, endSection: Int): Pair<Int, Int>? {
        val low = minOf(startSection, endSection)
        val high = maxOf(startSection, endSection)
        val s = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(low - 1)?.first ?: return null
        val e = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(high - 1)?.second ?: return null
        return s to e
    }

    private fun formatConflictBrief(item: CourseWithWeeks): String {
        val c = item.course
        val weeks = item.weeks.map { it.weekNumber }.distinct().sorted()
        val weekStr = if (weeks.isNotEmpty()) "${formatWeeksBadge(weeks)} " else ""
        val slotStr = if (!c.isCustomTime && c.startSection != null && c.endSection != null) {
            if (c.startSection == c.endSection) "第${c.startSection}节" else "第${c.startSection}-${c.endSection}节"
        } else {
            listOfNotNull(c.customStartTime, c.customEndTime).joinToString("-")
        }
        return "${weekStr}周${weekdayCn(c.day)} $slotStr".trim()
    }

    private fun courseMinuteRange(course: Course): Pair<Int, Int>? {
        return if (!course.isCustomTime && course.startSection != null && course.endSection != null) {
            val low = minOf(course.startSection, course.endSection)
            val high = maxOf(course.startSection, course.endSection)
            val s = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(low - 1)?.first ?: return null
            val e = SmartScheduleParser.SECTION_TIME_RANGES.getOrNull(high - 1)?.second ?: return null
            s to e
        } else {
            val s = normalizeTimeString(course.customStartTime)?.let(::timeToMinutes) ?: return null
            val e = normalizeTimeString(course.customEndTime)?.let(::timeToMinutes) ?: return null
            if (s < e) s to e else null
        }
    }

    private fun matchExamsByName(
        exams: List<ScheduleEvent>,
        queryName: String
    ): List<ScheduleEvent> {
        val targetKey = normalizeExamSearchKey(queryName)
        if (targetKey.isEmpty()) return emptyList()

        val exact = exams.filter { normalizeExamSearchKey(it.title) == targetKey }
        if (exact.isNotEmpty()) return exact

        val aliasExpanded = COMMON_COURSE_ABBR[targetKey]?.let { normalizeExamSearchKey(it) }
        if (aliasExpanded != null) {
            val aliasExact = exams.filter { normalizeExamSearchKey(it.title) == aliasExpanded }
            if (aliasExact.isNotEmpty()) return aliasExact
            val aliasSub = exams.filter {
                val key = normalizeExamSearchKey(it.title)
                key.isNotEmpty() && (key.contains(aliasExpanded) || aliasExpanded.contains(key))
            }
            if (aliasSub.isNotEmpty()) return aliasSub
        }

        return exams.filter { exam ->
            val key = normalizeExamSearchKey(exam.title)
            key.isNotEmpty() && (key.contains(targetKey) || targetKey.contains(key))
        }
    }

    internal fun normalizeExamSearchKey(raw: String): String {
        val cleaned = cleanCourseName(raw)
        val base = ExamMatcher.normalizeCourseName(cleaned)
        if (base.isEmpty()) return ""
        val stripped = base.replace(EXAM_SUFFIX_REGEX, "")
        return if (stripped.isNotEmpty()) {
            ExamMatcher.normalizeCourseName(stripped)
        } else {
            base
        }
    }

    private fun formatExamSlotSummary(exam: ScheduleEvent): String {
        val timeText = when {
            !exam.startTime.isNullOrBlank() && !exam.endTime.isNullOrBlank() -> "${exam.startTime}-${exam.endTime}"
            !exam.startTime.isNullOrBlank() -> exam.startTime
            else -> "时间待定"
        }
        val locText = exam.location?.trim()?.takeIf { it.isNotEmpty() }
        return listOfNotNull(exam.date, timeText, locText).joinToString(" ")
    }

    private fun normalizeDateString(raw: String?): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (!ISO_DATE_REGEX.matches(text)) return null
        return runCatching { LocalDate.parse(text).toString() }.getOrNull()
    }

    private fun resolveDateFromWeekDay(
        week: Int?,
        day: Int?,
        today: LocalDate?,
        currentWeek: Int?,
        semesterStartDate: LocalDate?
    ): String? {
        if (day == null || day !in 1..7 || today == null) return null
        val targetWeek = week ?: currentWeek ?: return null
        return AiScheduleEventConverter.resolveWeekDate(
            targetWeek = targetWeek,
            targetWeekday = day,
            today = today,
            semesterStartDate = semesterStartDate,
            currentWeek = currentWeek
        )?.toString()
    }

    private fun normalizeTimeString(raw: String?): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val match = TIME_HH_MM_REGEX.matchEntire(text) ?: return null
        val h = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val m = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
    }

    private fun timeToMinutes(hhmm: String): Int {
        val parts = hhmm.split(':')
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    private fun weekdayCn(day: Int): String = when (day) {
        1 -> "一"
        2 -> "二"
        3 -> "三"
        4 -> "四"
        5 -> "五"
        6 -> "六"
        7 -> "日"
        else -> day.toString()
    }
}
