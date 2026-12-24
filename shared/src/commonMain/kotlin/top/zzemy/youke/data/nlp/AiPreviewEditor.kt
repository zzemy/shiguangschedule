package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.ScheduleEvent

private const val MIN_WEEK = 1
private const val MAX_WEEK = 60
private const val MIN_SECTION = 1
private const val MAX_SECTION = 12
private val STRICT_ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
private val TIME_HH_MM_REGEX = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")
private val ANY_SIGNED_INT_REGEX = Regex("""(?<!\d)-?\d+""")

/**
 * 日程候选项编辑草稿。
 */
data class AiEventEditDraft(
    val title: String,
    val date: String,
    val isAllDay: Boolean,
    val startTime: String,
    val endTime: String,
    val location: String,
    val teacher: String,
    val detail: String
)

/**
 * 日程候选项编辑表单的就地校验结果。
 */
data class AiEventDraftValidation(
    val titleError: String? = null,
    val dateError: String? = null,
    val startTimeError: String? = null,
    val endTimeError: String? = null
) {
    val summaryError: String?
        get() = titleError ?: dateError ?: startTimeError ?: endTimeError

    val isValid: Boolean
        get() = summaryError == null
}

/**
 * 日程候选项重校验结果（含更新后的候选列表与勾选状态）。
 */
data class EventCandidatesUpdateResult(
    val candidates: List<AiScheduleCandidate>,
    val selectedIds: Set<String>,
    val editedCandidate: AiScheduleCandidate?,
    val becameUnapplicable: Boolean
)

/**
 * 课程/考试变更编辑草稿。
 */
data class CourseChangeEditDraft(
    val action: CourseChangeAction,
    val courseName: String,
    val fromWeek: String = "",
    val fromDay: Int? = null,
    val fromStartSection: String = "",
    val fromEndSection: String = "",
    val toWeek: String = "",
    val toDay: Int? = null,
    val toStartSection: String = "",
    val toEndSection: String = "",
    val location: String = "",
    val teacher: String = "",
    val reason: String = "",
    val weeksText: String = "",
    val useCustomTime: Boolean = false,
    val customStartTime: String = "",
    val customEndTime: String = "",
    val examCancel: Boolean = false,
    val fromDate: String = "",
    val fromStartTime: String = "",
    val fromLocation: String = "",
    val toDate: String = "",
    val toStartTime: String = "",
    val toEndTime: String = "",
    val newTitle: String = ""
)

/**
 * 课程/考试变更编辑表单的就地校验结果。
 */
data class CourseChangeDraftValidation(
    val courseNameError: String? = null,
    val fromWeekError: String? = null,
    val fromDayError: String? = null,
    val fromSectionError: String? = null,
    val toWeekError: String? = null,
    val toDayError: String? = null,
    val toSectionError: String? = null,
    val weeksTextError: String? = null,
    val customTimeError: String? = null,
    val locationError: String? = null,
    val fromDateError: String? = null,
    val fromStartTimeError: String? = null,
    val toDateError: String? = null,
    val toTimeError: String? = null,
    val examChangeContentError: String? = null
) {
    val summaryError: String?
        get() = courseNameError
            ?: fromWeekError
            ?: fromDayError
            ?: fromSectionError
            ?: toWeekError
            ?: toDayError
            ?: toSectionError
            ?: weeksTextError
            ?: customTimeError
            ?: locationError
            ?: fromDateError
            ?: fromStartTimeError
            ?: toDateError
            ?: toTimeError
            ?: examChangeContentError

    val isValid: Boolean
        get() = summaryError == null
}

/**
 * 课程/考试变更编辑并重新跑 [CourseChangePlanner] 预览后的更新结果。
 */
data class CourseChangesUpdateResult(
    val courseChanges: List<CourseChangePreviewItem>,
    val selectedIds: Set<String>,
    val editedItem: CourseChangePreviewItem?,
    val becameUnapplicable: Boolean
)

/**
 * 纯函数式 AI 预览项编辑、校验、重规划与选中映射辅助器。
 */
object AiPreviewEditor {

    fun AiScheduleCandidate.toEditDraft(): AiEventEditDraft = AiEventEditDraft(
        title = title,
        date = date.toString(),
        isAllDay = isAllDay,
        startTime = if (isAllDay) "" else startTime.orEmpty(),
        endTime = if (isAllDay) "" else endTime.orEmpty(),
        location = location.orEmpty(),
        teacher = teacher.orEmpty(),
        detail = detail.orEmpty()
    )

    fun parseStrictIsoDate(raw: String): LocalDate? {
        val trimmed = raw.trim()
        if (!STRICT_ISO_DATE_REGEX.matches(trimmed)) return null
        return runCatching { LocalDate.parse(trimmed) }.getOrNull()
    }

    fun parseNormalizedTime(raw: String): String? {
        val trimmed = raw.trim()
        val match = TIME_HH_MM_REGEX.matchEntire(trimmed) ?: return null
        val hour = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val minute = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    }

    fun timeToMinutes(hhmm: String): Int {
        val parts = hhmm.split(':')
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    fun validateEventDraft(draft: AiEventEditDraft): AiEventDraftValidation {
        val titleError = if (draft.title.trim().isEmpty()) "标题不能为空" else null
        val dateError = if (parseStrictIsoDate(draft.date) == null) "请输入合法日期（YYYY-MM-DD）" else null

        var startTimeError: String? = null
        var endTimeError: String? = null
        if (!draft.isAllDay) {
            val rawStart = draft.startTime.trim()
            val rawEnd = draft.endTime.trim()
            val normStart = if (rawStart.isEmpty()) null else parseNormalizedTime(rawStart)
            val normEnd = if (rawEnd.isEmpty()) null else parseNormalizedTime(rawEnd)

            if (rawStart.isNotEmpty() && normStart == null) {
                startTimeError = "开始时间格式须为 HH:mm"
            }
            if (rawEnd.isNotEmpty() && normEnd == null) {
                endTimeError = "结束时间格式须为 HH:mm"
            }
            if (rawStart.isEmpty() && rawEnd.isNotEmpty() && normEnd != null) {
                startTimeError = "填写结束时间时请同时填写开始时间"
            }
            if (normStart != null && normEnd != null && timeToMinutes(normEnd) <= timeToMinutes(normStart)) {
                endTimeError = "结束时间须晚于开始时间"
            }
        }

        return AiEventDraftValidation(
            titleError = titleError,
            dateError = dateError,
            startTimeError = startTimeError,
            endTimeError = endTimeError
        )
    }

    fun applyEditToCandidate(
        original: AiScheduleCandidate,
        draft: AiEventEditDraft,
        semesterStartDate: LocalDate? = null,
        currentWeek: Int? = null,
        today: LocalDate? = null
    ): AiScheduleCandidate? {
        if (!validateEventDraft(draft).isValid) return null
        val parsedDate = parseStrictIsoDate(draft.date) ?: return null
        val cleanStart = if (draft.isAllDay) null else draft.startTime.trim().takeIf { it.isNotEmpty() }?.let(::parseNormalizedTime)
        val cleanEnd = if (draft.isAllDay || cleanStart == null) null else draft.endTime.trim().takeIf { it.isNotEmpty() }?.let(::parseNormalizedTime)

        val updatedWeekLabel = if (parsedDate == original.date) {
            original.weekLabel
        } else {
            resolveWeekLabelForDate(
                date = parsedDate,
                semesterStartDate = semesterStartDate,
                currentWeek = currentWeek,
                today = today
            )
        }

        return original.copy(
            title = draft.title.trim(),
            date = parsedDate,
            isAllDay = draft.isAllDay,
            startTime = cleanStart,
            endTime = cleanEnd,
            location = draft.location.trim().takeIf { it.isNotEmpty() },
            teacher = draft.teacher.trim().takeIf { it.isNotEmpty() },
            detail = draft.detail.trim().takeIf { it.isNotEmpty() },
            weekLabel = updatedWeekLabel
        )
    }

    fun revalidateEventCandidates(
        candidates: List<AiScheduleCandidate>,
        selectedIds: Set<String>,
        appliedIds: Set<String> = emptySet(),
        existingEvents: List<ScheduleEvent> = emptyList(),
        editedId: String? = null
    ): EventCandidatesUpdateResult {
        val wasSelected = editedId != null && editedId in selectedIds
        val existingKeys = existingEvents.map { event ->
            eventDedupKey(
                title = event.title,
                date = event.date.trim(),
                startTime = event.startTime,
                endTime = event.endTime
            )
        }.toSet()

        val seenKeys = existingKeys.toMutableSet()
        val revalidatedById = mutableMapOf<String, AiScheduleCandidate>()

        // 先处理已应用项，确保未应用重复项被标记而不是已应用项
        candidates.filter { it.id in appliedIds }.forEach { cand ->
            val key = candidateDedupKey(cand)
            seenKeys.add(key)
            revalidatedById[cand.id] = cand.copy(canApply = true, invalidReason = null)
        }

        // 再处理未编辑的未应用项，最后处理刚刚编辑的项（若与现有项重复则标红新编辑项）
        val unappliedOrdered = candidates.filter { it.id !in appliedIds }
            .sortedBy { if (it.id == editedId) 1 else 0 }

        for (cand in unappliedOrdered) {
            val intrinsicError = intrinsicCandidateError(cand)
            if (intrinsicError != null) {
                revalidatedById[cand.id] = cand.copy(canApply = false, invalidReason = intrinsicError)
                continue
            }

            val key = candidateDedupKey(cand)
            if (key in existingKeys) {
                revalidatedById[cand.id] = cand.copy(
                    canApply = false,
                    invalidReason = "本地该日期已存在相同日程"
                )
            } else if (!seenKeys.add(key)) {
                revalidatedById[cand.id] = cand.copy(
                    canApply = false,
                    invalidReason = "与待添加列表中的其他日程重复"
                )
            } else {
                revalidatedById[cand.id] = cand.copy(canApply = true, invalidReason = null)
            }
        }

        val updatedList = candidates.map { revalidatedById[it.id] ?: it }
        val applicableIds = updatedList.filter { it.canApply && it.id !in appliedIds }.map { it.id }.toSet()
        val nextSelected = selectedIds.filterTo(mutableSetOf()) { it in applicableIds }
        val editedCandidate = editedId?.let { id -> updatedList.firstOrNull { it.id == id } }
        val becameUnapplicable = wasSelected && editedCandidate?.canApply == false

        return EventCandidatesUpdateResult(
            candidates = updatedList,
            selectedIds = nextSelected,
            editedCandidate = editedCandidate,
            becameUnapplicable = becameUnapplicable
        )
    }

    private fun intrinsicCandidateError(candidate: AiScheduleCandidate): String? {
        if (candidate.title.trim().isEmpty()) return "标题不能为空"
        if (!candidate.isAllDay) {
            val rawStart = candidate.startTime?.trim().orEmpty()
            val rawEnd = candidate.endTime?.trim().orEmpty()
            val normStart = if (rawStart.isEmpty()) null else parseNormalizedTime(rawStart)
            val normEnd = if (rawEnd.isEmpty()) null else parseNormalizedTime(rawEnd)
            if (rawStart.isNotEmpty() && normStart == null) return "开始时间格式须为 HH:mm"
            if (rawEnd.isNotEmpty() && normEnd == null) return "结束时间格式须为 HH:mm"
            if (rawStart.isEmpty() && rawEnd.isNotEmpty()) return "填写结束时间时请同时填写开始时间"
            if (normStart != null && normEnd != null && timeToMinutes(normEnd) <= timeToMinutes(normStart)) {
                return "结束时间须晚于开始时间"
            }
        }
        return null
    }

    private fun candidateDedupKey(candidate: AiScheduleCandidate): String {
        val effStart = if (candidate.isAllDay) null else candidate.startTime
        val effEnd = if (candidate.isAllDay || effStart == null) null else candidate.endTime
        return eventDedupKey(
            title = candidate.title,
            date = candidate.date.toString(),
            startTime = effStart,
            endTime = effEnd
        )
    }

    private fun eventDedupKey(
        title: String,
        date: String,
        startTime: String?,
        endTime: String?
    ): String {
        val normTitle = title.trim().replace(Regex("""\s+"""), " ").lowercase()
        val normStart = startTime?.trim()?.takeIf { it.isNotEmpty() }?.let(::parseNormalizedTime).orEmpty()
        val normEnd = if (normStart.isEmpty()) "" else endTime?.trim()?.takeIf { it.isNotEmpty() }?.let(::parseNormalizedTime).orEmpty()
        return "$normTitle|$date|$normStart|$normEnd"
    }

    private fun resolveWeekLabelForDate(
        date: LocalDate,
        semesterStartDate: LocalDate?,
        currentWeek: Int?,
        today: LocalDate?
    ): String? {
        if (semesterStartDate != null) {
            val firstWeekMonday = LocalDate.fromEpochDays(
                semesterStartDate.toEpochDays() + (1 - semesterStartDate.dayOfWeek.isoDayNumber)
            )
            val diffDays = date.toEpochDays() - firstWeekMonday.toEpochDays()
            val week = if (diffDays >= 0) diffDays / 7 + 1 else return null
            return week.takeIf { it in MIN_WEEK..MAX_WEEK }?.let { "第${it}周" }
        }
        if (currentWeek != null && currentWeek > 0 && today != null) {
            val currentWeekMonday = LocalDate.fromEpochDays(
                today.toEpochDays() + (1 - today.dayOfWeek.isoDayNumber)
            )
            val diffDays = date.toEpochDays() - currentWeekMonday.toEpochDays()
            val weekOffset = if (diffDays >= 0) diffDays / 7 else (diffDays - 6) / 7
            val week = currentWeek + weekOffset
            return week.takeIf { it in MIN_WEEK..MAX_WEEK }?.let { "第${it}周" }
        }
        return null
    }

    fun CourseChangePreviewItem.toEditDraft(): CourseChangeEditDraft {
        val c = change
        val resolvedWeeksText = c.weeksText?.trim()?.takeIf { it.isNotEmpty() }
            ?: c.weeks?.takeIf { it.isNotEmpty() }?.let(::formatWeeksInput).orEmpty()
        val resolvedToDay = when (c.action) {
            CourseChangeAction.ADD,
            CourseChangeAction.ADD_COURSE -> c.toDay ?: c.fromDay
            else -> c.toDay
        }
        val resolvedFromWeek = when (c.action) {
            CourseChangeAction.CANCEL,
            CourseChangeAction.CHANGE_LOCATION -> c.fromWeek ?: c.toWeek
            else -> c.fromWeek
        }
        val resolvedToWeek = when (c.action) {
            CourseChangeAction.ADD -> c.toWeek ?: c.fromWeek
            else -> c.toWeek
        }
        val resolvedFromDay = when (c.action) {
            CourseChangeAction.CANCEL,
            CourseChangeAction.CHANGE_LOCATION -> c.fromDay ?: c.toDay
            else -> c.fromDay
        }
        val resolvedFromStart = when (c.action) {
            CourseChangeAction.CANCEL,
            CourseChangeAction.CHANGE_LOCATION -> c.fromStartSection ?: c.toStartSection
            else -> c.fromStartSection
        }
        val resolvedFromEnd = when (c.action) {
            CourseChangeAction.CANCEL,
            CourseChangeAction.CHANGE_LOCATION -> c.fromEndSection ?: c.toEndSection
            else -> c.fromEndSection
        }
        val resolvedToStart = when (c.action) {
            CourseChangeAction.ADD,
            CourseChangeAction.ADD_COURSE -> c.toStartSection ?: c.fromStartSection
            else -> c.toStartSection
        }
        val resolvedToEnd = when (c.action) {
            CourseChangeAction.ADD,
            CourseChangeAction.ADD_COURSE -> c.toEndSection ?: c.fromEndSection
            else -> c.toEndSection
        }
        val usesCustomTime = c.action == CourseChangeAction.ADD_COURSE &&
            resolvedToStart == null &&
            (!c.customStartTime.isNullOrBlank() || !c.customEndTime.isNullOrBlank())

        return CourseChangeEditDraft(
            action = c.action,
            courseName = c.courseName,
            fromWeek = resolvedFromWeek?.toString().orEmpty(),
            fromDay = resolvedFromDay,
            fromStartSection = resolvedFromStart?.toString().orEmpty(),
            fromEndSection = resolvedFromEnd?.toString().orEmpty(),
            toWeek = resolvedToWeek?.toString().orEmpty(),
            toDay = resolvedToDay,
            toStartSection = resolvedToStart?.toString().orEmpty(),
            toEndSection = resolvedToEnd?.toString().orEmpty(),
            location = c.location.orEmpty(),
            teacher = c.teacher.orEmpty(),
            reason = c.reason.orEmpty(),
            weeksText = resolvedWeeksText,
            useCustomTime = usesCustomTime,
            customStartTime = c.customStartTime.orEmpty(),
            customEndTime = c.customEndTime.orEmpty(),
            examCancel = c.examCancel,
            fromDate = c.fromDate.orEmpty(),
            fromStartTime = c.fromStartTime.orEmpty(),
            fromLocation = c.fromLocation.orEmpty(),
            toDate = c.toDate.orEmpty(),
            toStartTime = c.toStartTime.orEmpty(),
            toEndTime = c.toEndTime.orEmpty(),
            newTitle = c.newTitle.orEmpty()
        )
    }

    fun formatWeeksInput(weeks: List<Int>): String {
        val sorted = weeks.filter { it in MIN_WEEK..MAX_WEEK }.distinct().sorted()
        if (sorted.isEmpty()) return ""
        if (sorted.size == 1) return "${sorted.first()}"
        val isContiguous = sorted.zipWithNext().all { (a, b) -> b == a + 1 }
        if (isContiguous) return "${sorted.first()}-${sorted.last()}"
        val isStepTwo = sorted.zipWithNext().all { (a, b) -> b == a + 2 }
        if (isStepTwo) {
            if (sorted.all { it % 2 == 1 }) return "${sorted.first()}-${sorted.last()}单"
            if (sorted.all { it % 2 == 0 }) return "${sorted.first()}-${sorted.last()}双"
        }
        return sorted.joinToString(",")
    }

    fun validateCourseChangeDraft(draft: CourseChangeEditDraft): CourseChangeDraftValidation {
        val courseNameError = if (CourseChangePlanner.cleanCourseName(draft.courseName).isEmpty()) {
            when (draft.action) {
                CourseChangeAction.EXAM_CHANGE -> "原考试/课程名称不能为空"
                else -> "课程名称不能为空"
            }
        } else {
            null
        }

        var fromWeekError: String? = null
        var fromDayError: String? = null
        var fromSectionError: String? = null
        var toWeekError: String? = null
        var toDayError: String? = null
        var toSectionError: String? = null
        var weeksTextError: String? = null
        var customTimeError: String? = null
        var locationError: String? = null
        var fromDateError: String? = null
        var fromStartTimeError: String? = null
        var toDateError: String? = null
        var toTimeError: String? = null
        var examChangeContentError: String? = null

        when (draft.action) {
            CourseChangeAction.RESCHEDULE -> {
                fromWeekError = validateWeekField(draft.fromWeek, required = true, label = "原周次")
                fromDayError = validateDayField(draft.fromDay, required = false, label = "原星期")
                fromSectionError = validateSectionFields(
                    draft.fromStartSection,
                    draft.fromEndSection,
                    required = false,
                    label = "原节次"
                )
                toWeekError = validateWeekField(draft.toWeek, required = true, label = "新周次")
                toDayError = validateDayField(draft.toDay, required = false, label = "新星期")
                toSectionError = validateSectionFields(
                    draft.toStartSection,
                    draft.toEndSection,
                    required = false,
                    label = "新节次"
                )
            }

            CourseChangeAction.CANCEL -> {
                fromWeekError = validateWeekField(draft.fromWeek, required = true, label = "停课周次")
                fromDayError = validateDayField(draft.fromDay, required = false, label = "星期")
                fromSectionError = validateSectionFields(
                    draft.fromStartSection,
                    draft.fromEndSection,
                    required = false,
                    label = "节次"
                )
            }

            CourseChangeAction.ADD -> {
                toWeekError = validateWeekField(draft.toWeek, required = true, label = "补课周次")
                toDayError = validateDayField(draft.toDay, required = true, label = "补课星期")
                toSectionError = validateSectionFields(
                    draft.toStartSection,
                    draft.toEndSection,
                    required = true,
                    label = "补课节次"
                )
            }

            CourseChangeAction.CHANGE_LOCATION -> {
                fromWeekError = validateWeekField(draft.fromWeek, required = true, label = "周次")
                fromDayError = validateDayField(draft.fromDay, required = false, label = "星期")
                fromSectionError = validateSectionFields(
                    draft.fromStartSection,
                    draft.fromEndSection,
                    required = false,
                    label = "节次"
                )
                if (draft.location.trim().isEmpty()) {
                    locationError = "新地点不能为空"
                }
            }

            CourseChangeAction.ADD_COURSE -> {
                weeksTextError = validateWeeksTextField(draft.weeksText)
                toDayError = validateDayField(draft.toDay, required = true, label = "上课星期")
                if (draft.useCustomTime) {
                    val rawStart = draft.customStartTime.trim()
                    val rawEnd = draft.customEndTime.trim()
                    val normStart = parseNormalizedTime(rawStart)
                    val normEnd = parseNormalizedTime(rawEnd)
                    customTimeError = when {
                        rawStart.isEmpty() || rawEnd.isEmpty() -> "请填写开始和结束时间"
                        normStart == null || normEnd == null -> "时间格式须为 HH:mm"
                        timeToMinutes(normEnd) <= timeToMinutes(normStart) -> "结束时间须晚于开始时间"
                        else -> null
                    }
                } else {
                    toSectionError = validateSectionFields(
                        draft.toStartSection,
                        draft.toEndSection,
                        required = true,
                        label = "上课节次"
                    )
                }
            }

            CourseChangeAction.DELETE_COURSE -> Unit

            CourseChangeAction.EXAM_CHANGE -> {
                val rawFromDate = draft.fromDate.trim()
                if (rawFromDate.isNotEmpty() && parseStrictIsoDate(rawFromDate) == null) {
                    fromDateError = "原日期格式须为合法的 YYYY-MM-DD"
                }
                val rawFromStart = draft.fromStartTime.trim()
                if (rawFromStart.isNotEmpty() && parseNormalizedTime(rawFromStart) == null) {
                    fromStartTimeError = "原开始时间格式须为 HH:mm"
                }
                if (!draft.examCancel) {
                    val rawToDate = draft.toDate.trim()
                    if (rawToDate.isNotEmpty() && parseStrictIsoDate(rawToDate) == null) {
                        toDateError = "新日期格式须为合法的 YYYY-MM-DD"
                    }
                    val rawToStart = draft.toStartTime.trim()
                    val rawToEnd = draft.toEndTime.trim()
                    val normToStart = if (rawToStart.isEmpty()) null else parseNormalizedTime(rawToStart)
                    val normToEnd = if (rawToEnd.isEmpty()) null else parseNormalizedTime(rawToEnd)
                    toTimeError = when {
                        rawToStart.isNotEmpty() && normToStart == null -> "新开始时间格式须为 HH:mm"
                        rawToEnd.isNotEmpty() && normToEnd == null -> "新结束时间格式须为 HH:mm"
                        normToStart != null && normToEnd != null &&
                            timeToMinutes(normToEnd) <= timeToMinutes(normToStart) ->
                            "考试结束时间须晚于开始时间"
                        else -> null
                    }
                    val hasAnyChange = draft.newTitle.trim().isNotEmpty() ||
                        rawToDate.isNotEmpty() ||
                        rawToStart.isNotEmpty() ||
                        rawToEnd.isNotEmpty() ||
                        draft.location.trim().isNotEmpty()
                    if (!hasAnyChange) {
                        examChangeContentError = "请至少填写一项变更内容，或开启取消考试"
                    }
                }
            }
        }

        return CourseChangeDraftValidation(
            courseNameError = courseNameError,
            fromWeekError = fromWeekError,
            fromDayError = fromDayError,
            fromSectionError = fromSectionError,
            toWeekError = toWeekError,
            toDayError = toDayError,
            toSectionError = toSectionError,
            weeksTextError = weeksTextError,
            customTimeError = customTimeError,
            locationError = locationError,
            fromDateError = fromDateError,
            fromStartTimeError = fromStartTimeError,
            toDateError = toDateError,
            toTimeError = toTimeError,
            examChangeContentError = examChangeContentError
        )
    }

    fun applyDraftToCourseChange(
        original: AiParsedCourseChange,
        draft: CourseChangeEditDraft
    ): AiParsedCourseChange? {
        if (!validateCourseChangeDraft(draft).isValid) return null
        val cleanName = CourseChangePlanner.cleanCourseName(draft.courseName)
        val cleanLocation = draft.location.trim().takeIf { it.isNotEmpty() }
        val cleanTeacher = draft.teacher.trim().takeIf { it.isNotEmpty() }
        val cleanReason = draft.reason.trim().takeIf { it.isNotEmpty() }

        return when (draft.action) {
            CourseChangeAction.RESCHEDULE -> original.copy(
                courseName = cleanName,
                fromWeek = draft.fromWeek.trim().toIntOrNull(),
                fromDay = draft.fromDay,
                fromStartSection = draft.fromStartSection.trim().toIntOrNull(),
                fromEndSection = draft.fromEndSection.trim().toIntOrNull(),
                toWeek = draft.toWeek.trim().toIntOrNull(),
                toDay = draft.toDay,
                toStartSection = draft.toStartSection.trim().toIntOrNull(),
                toEndSection = draft.toEndSection.trim().toIntOrNull(),
                location = cleanLocation,
                reason = cleanReason
            )

            CourseChangeAction.CANCEL -> original.copy(
                courseName = cleanName,
                fromWeek = draft.fromWeek.trim().toIntOrNull(),
                fromDay = draft.fromDay,
                fromStartSection = draft.fromStartSection.trim().toIntOrNull(),
                fromEndSection = draft.fromEndSection.trim().toIntOrNull(),
                toWeek = null,
                toDay = null,
                toStartSection = null,
                toEndSection = null,
                reason = cleanReason
            )

            CourseChangeAction.ADD -> original.copy(
                courseName = cleanName,
                fromWeek = null,
                fromDay = null,
                fromStartSection = null,
                fromEndSection = null,
                toWeek = draft.toWeek.trim().toIntOrNull(),
                toDay = draft.toDay,
                toStartSection = draft.toStartSection.trim().toIntOrNull(),
                toEndSection = draft.toEndSection.trim().toIntOrNull(),
                location = cleanLocation,
                teacher = cleanTeacher,
                reason = cleanReason
            )

            CourseChangeAction.CHANGE_LOCATION -> original.copy(
                courseName = cleanName,
                fromWeek = draft.fromWeek.trim().toIntOrNull(),
                fromDay = draft.fromDay,
                fromStartSection = draft.fromStartSection.trim().toIntOrNull(),
                fromEndSection = draft.fromEndSection.trim().toIntOrNull(),
                toWeek = null,
                toDay = null,
                toStartSection = null,
                toEndSection = null,
                location = cleanLocation,
                reason = cleanReason
            )

            CourseChangeAction.ADD_COURSE -> {
                val parsedWeeks = CourseChangePlanner.parseWeeksText(draft.weeksText)
                val cleanWeeksText = draft.weeksText.trim().takeIf { it.isNotEmpty() }
                original.copy(
                    courseName = cleanName,
                    fromWeek = null,
                    fromDay = null,
                    fromStartSection = null,
                    fromEndSection = null,
                    toWeek = null,
                    toDay = draft.toDay,
                    toStartSection = if (draft.useCustomTime) null else draft.toStartSection.trim().toIntOrNull(),
                    toEndSection = if (draft.useCustomTime) null else draft.toEndSection.trim().toIntOrNull(),
                    weeks = parsedWeeks,
                    weeksText = cleanWeeksText,
                    customStartTime = if (draft.useCustomTime) parseNormalizedTime(draft.customStartTime) else null,
                    customEndTime = if (draft.useCustomTime) parseNormalizedTime(draft.customEndTime) else null,
                    location = cleanLocation,
                    teacher = cleanTeacher,
                    reason = cleanReason
                )
            }

            CourseChangeAction.DELETE_COURSE -> original.copy(
                courseName = cleanName,
                reason = cleanReason
            )

            CourseChangeAction.EXAM_CHANGE -> original.copy(
                courseName = cleanName,
                examCancel = draft.examCancel,
                fromDate = draft.fromDate.trim().takeIf { it.isNotEmpty() }?.let(::parseStrictIsoDate)?.toString(),
                fromStartTime = draft.fromStartTime.trim().takeIf { it.isNotEmpty() }?.let(::parseNormalizedTime),
                fromLocation = draft.fromLocation.trim().takeIf { it.isNotEmpty() },
                newTitle = if (draft.examCancel) null else draft.newTitle.trim().takeIf { it.isNotEmpty() },
                toDate = if (draft.examCancel) null else draft.toDate.trim().takeIf { it.isNotEmpty() }?.let(::parseStrictIsoDate)?.toString(),
                toStartTime = if (draft.examCancel) null else draft.toStartTime.trim().takeIf { it.isNotEmpty() }?.let(::parseNormalizedTime),
                toEndTime = if (draft.examCancel) null else draft.toEndTime.trim().takeIf { it.isNotEmpty() }?.let(::parseNormalizedTime),
                location = if (draft.examCancel) null else cleanLocation,
                reason = cleanReason
            )
        }
    }

    /**
     * 替换指定预览项的 [AiParsedCourseChange] 并重新运行 [CourseChangePlanner.previewChanges]，
     * 保留原有稳定 ID，同步更新文案、冲突警告、可应用状态与选中 ID 集合。
     */
    fun repreviewCourseChanges(
        existingPreviews: List<CourseChangePreviewItem>,
        selectedIds: Set<String>,
        appliedIds: Set<String> = emptySet(),
        previewId: String,
        editedChange: AiParsedCourseChange,
        coursesWithWeeks: List<CourseWithWeeks>,
        courseTableId: String = "",
        existingExams: List<ScheduleEvent> = emptyList(),
        today: LocalDate? = null,
        currentWeek: Int? = null,
        semesterStartDate: LocalDate? = null
    ): CourseChangesUpdateResult {
        if (previewId in appliedIds) {
            return CourseChangesUpdateResult(
                courseChanges = existingPreviews,
                selectedIds = selectedIds,
                editedItem = existingPreviews.firstOrNull { it.id == previewId },
                becameUnapplicable = false
            )
        }
        val wasSelected = previewId in selectedIds

        val unappliedExisting = existingPreviews.filter { it.id !in appliedIds }
        val unappliedChanges = unappliedExisting.map { item ->
            if (item.id == previewId) editedChange else item.change
        }

        val recomputedUnapplied = if (unappliedChanges.isNotEmpty()) {
            CourseChangePlanner.previewChanges(
                coursesWithWeeks = coursesWithWeeks,
                changes = unappliedChanges,
                courseTableId = courseTableId,
                existingExams = existingExams,
                today = today,
                currentWeek = currentWeek,
                semesterStartDate = semesterStartDate
            ).mapIndexed { index, preview ->
                val stableId = unappliedExisting.getOrNull(index)?.id ?: preview.id
                preview.copy(id = stableId)
            }
        } else {
            emptyList()
        }

        val recomputedById = recomputedUnapplied.associateBy { it.id }
        val updatedPreviews = existingPreviews.map { old ->
            if (old.id in appliedIds) old else recomputedById[old.id] ?: old
        }

        val applicableUnappliedIds = updatedPreviews
            .filter { it.canApply && it.id !in appliedIds }
            .map { it.id }
            .toSet()
        val nextSelected = selectedIds.filterTo(mutableSetOf()) { it in applicableUnappliedIds }
        val editedItem = updatedPreviews.firstOrNull { it.id == previewId }
        val becameUnapplicable = wasSelected && editedItem?.canApply == false

        return CourseChangesUpdateResult(
            courseChanges = updatedPreviews,
            selectedIds = nextSelected,
            editedItem = editedItem,
            becameUnapplicable = becameUnapplicable
        )
    }

    private fun validateWeekField(raw: String, required: Boolean, label: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return if (required) "${label}不能为空" else null
        }
        val value = trimmed.toIntOrNull()
        return if (value == null || value !in MIN_WEEK..MAX_WEEK) {
            "${label}须为 $MIN_WEEK-$MAX_WEEK 之间的正整数"
        } else {
            null
        }
    }

    private fun validateDayField(day: Int?, required: Boolean, label: String): String? {
        if (day == null) {
            return if (required) "请选择${label}" else null
        }
        return if (day !in 1..7) "${label}须在周一至周日（1-7）范围内" else null
    }

    private fun validateSectionFields(
        rawStart: String,
        rawEnd: String,
        required: Boolean,
        label: String
    ): String? {
        val sTrim = rawStart.trim()
        val eTrim = rawEnd.trim()
        if (sTrim.isEmpty() && eTrim.isEmpty()) {
            return if (required) "请填写${label}的开始和结束节次" else null
        }
        if (sTrim.isEmpty() || eTrim.isEmpty()) {
            return "请同时填写${label}的开始和结束节次"
        }
        val start = sTrim.toIntOrNull()
        val end = eTrim.toIntOrNull()
        if (start == null || end == null || start !in MIN_SECTION..MAX_SECTION || end !in MIN_SECTION..MAX_SECTION) {
            return "${label}须为 $MIN_SECTION-$MAX_SECTION 之间的整数"
        }
        if (start > end) {
            return "${label}的开始节次不能大于结束节次"
        }
        return null
    }

    private fun validateWeeksTextField(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "周次不能为空（如 1-16 或 1-16单周）"
        val badToken = ANY_SIGNED_INT_REGEX.findAll(trimmed)
            .mapNotNull { it.value.toIntOrNull() }
            .firstOrNull { it !in MIN_WEEK..MAX_WEEK }
        if (badToken != null) {
            return "周次须为 $MIN_WEEK-$MAX_WEEK 之间的正整数（不支持 $badToken）"
        }
        val parsed = CourseChangePlanner.parseWeeksText(trimmed)
        if (parsed.isEmpty()) {
            return "未能解析出有效周次，请使用如 1-16、1-16单、1,3,5 的格式"
        }
        return null
    }
}
