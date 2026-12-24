package top.zzemy.youke.data.nlp

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import kotlin.math.abs
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * 纯函数式课程变更匹配与操作计划生成器。
 *
 * 负责将 [AiParsedCourseChange] 与本地课表 [CourseWithWeeks] 匹配，
 * 生成可供 UI 预览的 [CourseChangePreviewItem] 以及可直接提交给数据库事务执行的 [CourseChangePlan]。
 */
@OptIn(ExperimentalUuidApi::class)
object CourseChangePlanner {

    private const val COLOR_POOL_SIZE = 12
    private const val MAX_WEEK_NUMBER = 60

    private data class SimulationResult(
        val previews: List<CourseChangePreviewItem>,
        val plan: CourseChangePlan
    )

    private sealed interface MatchOutcome {
        data class Matched(val item: CourseWithWeeks) : MatchOutcome
        data class Unmatched(val reason: String) : MatchOutcome
    }

    /**
     * 基于当前课表数据生成可勾选预览列表（不产生任何副作用）。
     */
    fun previewChanges(
        coursesWithWeeks: List<CourseWithWeeks>,
        changes: List<AiParsedCourseChange>,
        courseTableId: String = "",
        idGenerator: () -> String = { Uuid.random().toString() }
    ): List<CourseChangePreviewItem> {
        return simulate(
            coursesWithWeeks = coursesWithWeeks,
            changes = changes,
            courseTableId = courseTableId,
            idGenerator = idGenerator
        ).previews
    }

    /**
     * 根据选中的课程变更列表与当前课表数据，规划数据库原子操作计划（纯函数，无 IO 副作用）。
     */
    fun planCourseChanges(
        coursesWithWeeks: List<CourseWithWeeks>,
        changes: List<AiParsedCourseChange>,
        courseTableId: String = "",
        idGenerator: () -> String = { Uuid.random().toString() }
    ): CourseChangePlan {
        return simulate(
            coursesWithWeeks = coursesWithWeeks,
            changes = changes,
            courseTableId = courseTableId,
            idGenerator = idGenerator
        ).plan
    }

    private fun simulate(
        coursesWithWeeks: List<CourseWithWeeks>,
        changes: List<AiParsedCourseChange>,
        courseTableId: String,
        idGenerator: () -> String
    ): SimulationResult {
        val working = coursesWithWeeks.map { item ->
            item.copy(weeks = item.weeks.distinctBy { it.weekNumber }.sortedBy { it.weekNumber })
        }.toMutableList()
        val operations = mutableListOf<CourseChangeDbOperation>()
        val previews = mutableListOf<CourseChangePreviewItem>()
        val skipped = mutableListOf<CourseChangePreviewItem>()
        var appliedCount = 0

        changes.forEach { rawChange ->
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
            }
            previews.add(outcome)
            if (outcome.canApply) {
                appliedCount++
            } else {
                skipped.add(outcome)
            }
        }

        return SimulationResult(
            previews = previews,
            plan = CourseChangePlan(
                operations = operations,
                appliedCount = appliedCount,
                skippedItems = skipped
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

        if (remainingWeeks.isEmpty()) {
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
            targetSummary = formatCandidateSlot(targetWeek, targetDay, targetStart, targetEnd, targetPosition)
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
            credit = template?.credit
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
            targetSummary = formatCandidateSlot(targetWeek, targetDay, targetStart, targetEnd, resolvedPosition)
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
            targetSummary = formatCandidateSlot(
                week = weekToChange,
                day = matchedCourse.day,
                startSection = matchedCourse.startSection,
                endSection = matchedCourse.endSection,
                location = newLocation
            )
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
        if (reqStart != null && reqEnd != null) {
            val exactSectionMatch = dayMatches.firstOrNull { item ->
                item.course.startSection == reqStart && item.course.endSection == reqEnd
            }
            if (exactSectionMatch != null) return MatchOutcome.Matched(exactSectionMatch)

            val overlapSectionMatch = dayMatches.firstOrNull { item ->
                val s = item.course.startSection
                val e = item.course.endSection
                s != null && e != null && maxOf(s, reqStart) <= minOf(e, reqEnd)
            }
            if (overlapSectionMatch != null) return MatchOutcome.Matched(overlapSectionMatch)

            val hasStandardSections = dayMatches.any { it.course.startSection != null && it.course.endSection != null }
            if (hasStandardSections) {
                return MatchOutcome.Unmatched(
                    "未匹配到本地课程（第${targetWeek}周第${reqStart}-${reqEnd}节无「$cleanName」排课）"
                )
            }
        }

        return MatchOutcome.Matched(dayMatches.first())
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
            reason = change.reason?.trim()?.takeIf { it.isNotEmpty() }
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
