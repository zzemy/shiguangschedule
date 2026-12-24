package top.zzemy.youke.ui.exam

import kotlinx.datetime.LocalDate
import top.zzemy.youke.data.api.exam.ExamImportItem
import top.zzemy.youke.data.db.main.ScheduleEvent

/**
 * 考试手动编辑表单草稿。
 */
data class ExamEditDraft(
    val courseName: String = "",
    val date: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val location: String = "",
    val seat: String = "",
    val note: String = ""
)

/**
 * 校验通过并标准化后的考试编辑结果（空白可选项统一规范为 `null`）。
 */
data class ValidatedExamEdit(
    val courseName: String,
    val date: String,
    val startTime: String?,
    val endTime: String?,
    val location: String?,
    val seat: String?,
    val note: String?
)

/**
 * 考试编辑草稿校验结果。
 */
sealed interface ExamDraftValidationResult {
    data class Valid(val value: ValidatedExamEdit) : ExamDraftValidationResult
    data class Invalid(val errorMessage: String) : ExamDraftValidationResult
}

private val EXAM_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
private val EXAM_TIME_REGEX = Regex("""^([01]\d|2[0-3]):[0-5]\d$""")

/**
 * 校验考试编辑草稿：
 * - 课程名必填且不能为空白；
 * - 考试日期必填，必须符合 `YYYY-MM-DD` 且为合法日历日期；
 * - 开始/结束时间可空，非空时必须符合 24 小时制 `HH:mm`；
 * - 开始与结束时间均非空时，结束时间必须严格晚于开始时间；
 * - 地点、座位号、备注空白时保存为 `null`。
 */
fun validateExamDraft(draft: ExamEditDraft): ExamDraftValidationResult {
    val trimmedName = draft.courseName.trim()
    if (trimmedName.isEmpty()) {
        return ExamDraftValidationResult.Invalid("课程名不能为空")
    }

    val trimmedDate = draft.date.trim()
    if (trimmedDate.isEmpty()) {
        return ExamDraftValidationResult.Invalid("考试日期不能为空")
    }
    if (!EXAM_DATE_REGEX.matches(trimmedDate) ||
        runCatching { LocalDate.parse(trimmedDate) }.isFailure
    ) {
        return ExamDraftValidationResult.Invalid("考试日期格式无效，请使用合法的 YYYY-MM-DD 日期")
    }

    val trimmedStart = draft.startTime.trim().ifEmpty { null }
    if (trimmedStart != null && !EXAM_TIME_REGEX.matches(trimmedStart)) {
        return ExamDraftValidationResult.Invalid("开始时间格式无效，请使用 24 小时制 HH:mm")
    }

    val trimmedEnd = draft.endTime.trim().ifEmpty { null }
    if (trimmedEnd != null && !EXAM_TIME_REGEX.matches(trimmedEnd)) {
        return ExamDraftValidationResult.Invalid("结束时间格式无效，请使用 24 小时制 HH:mm")
    }

    if (trimmedStart != null && trimmedEnd != null) {
        if (timeToMinutes(trimmedEnd) <= timeToMinutes(trimmedStart)) {
            return ExamDraftValidationResult.Invalid("结束时间必须晚于开始时间")
        }
    }

    return ExamDraftValidationResult.Valid(
        ValidatedExamEdit(
            courseName = trimmedName,
            date = trimmedDate,
            startTime = trimmedStart,
            endTime = trimmedEnd,
            location = draft.location.trim().ifEmpty { null },
            seat = draft.seat.trim().ifEmpty { null },
            note = draft.note.trim().ifEmpty { null }
        )
    )
}

private fun timeToMinutes(hhmm: String): Int {
    val parts = hhmm.split(':')
    return parts[0].toInt() * 60 + parts[1].toInt()
}

/**
 * 将同步考试条目转为可编辑草稿。
 */
fun ExamImportItem.toEditDraft(): ExamEditDraft = ExamEditDraft(
    courseName = courseName,
    date = date,
    startTime = startTime.orEmpty(),
    endTime = endTime.orEmpty(),
    location = location.orEmpty(),
    seat = seat.orEmpty(),
    note = note.orEmpty()
)

/**
 * 将已导入的日程事件转为可编辑草稿（`detail` 映射到 `note`）。
 */
fun ScheduleEvent.toEditDraft(): ExamEditDraft = ExamEditDraft(
    courseName = title,
    date = date,
    startTime = startTime.orEmpty(),
    endTime = endTime.orEmpty(),
    location = location.orEmpty(),
    seat = "",
    note = detail.orEmpty()
)

/**
 * 将校验后的编辑内容应用到原 [ExamImportItem]，仅覆盖可编辑字段，保留课程代码、校区、匹配状态等元数据。
 */
fun applyExamEdit(original: ExamImportItem, edit: ValidatedExamEdit): ExamImportItem =
    original.copy(
        courseName = edit.courseName,
        date = edit.date,
        startTime = edit.startTime,
        endTime = edit.endTime,
        location = edit.location,
        seat = edit.seat,
        note = edit.note
    )

/**
 * 在同步考试列表中更新指定下标条目，仅覆盖可编辑字段并保留其余元数据，不改动其他下标。
 */
fun applyExamEditAt(
    exams: List<ExamImportItem>,
    index: Int,
    updated: ExamImportItem
): List<ExamImportItem> {
    if (index !in exams.indices) return exams
    val original = exams[index]
    val merged = original.copy(
        courseName = updated.courseName.trim(),
        date = updated.date.trim(),
        startTime = updated.startTime?.trim()?.takeIf { it.isNotEmpty() },
        endTime = updated.endTime?.trim()?.takeIf { it.isNotEmpty() },
        location = updated.location?.trim()?.takeIf { it.isNotEmpty() },
        seat = updated.seat?.trim()?.takeIf { it.isNotEmpty() },
        note = updated.note?.trim()?.takeIf { it.isNotEmpty() }
    )
    return exams.toMutableList().apply { this[index] = merged }
}

/**
 * 将校验后的编辑内容应用到已导入的 [ScheduleEvent]，仅修改展示与时间地点信息，保留 `id`/`courseTableId`/`type` 等字段。
 */
fun applyScheduleEventEdit(original: ScheduleEvent, edit: ValidatedExamEdit): ScheduleEvent =
    original.copy(
        title = edit.courseName,
        date = edit.date,
        startTime = edit.startTime,
        endTime = edit.endTime,
        location = edit.location,
        detail = edit.note
    )
