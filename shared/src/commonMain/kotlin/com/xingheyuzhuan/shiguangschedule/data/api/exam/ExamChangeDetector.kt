package com.xingheyuzhuan.shiguangschedule.data.api.exam

import kotlinx.serialization.Serializable

/**
 * 考试安排单个字段的变更明细（旧值 -> 新值）。
 */
@Serializable
data class ExamFieldChange(
    val fieldLabel: String,
    val oldValue: String,
    val newValue: String
)

/**
 * 单门考试的安排变更汇总。
 */
@Serializable
data class ExamArrangementChange(
    val courseName: String,
    val courseCode: String? = null,
    val fieldChanges: List<ExamFieldChange>
)

private data class ExamMatchIdentity(
    val courseName: String,
    val courseCode: String
)

private fun ExamImportItem.matchIdentity(): ExamMatchIdentity = ExamMatchIdentity(
    courseName = courseName.trim(),
    courseCode = courseCode?.trim().orEmpty()
)

internal fun formatExamChangeTime(item: ExamImportItem): String {
    val date = item.date.trim()
    val start = item.startTime?.trim()?.takeIf { it.isNotEmpty() }
    val end = item.endTime?.trim()?.takeIf { it.isNotEmpty() }
    val timeRange = when {
        start != null && end != null -> "$start-$end"
        start != null -> start
        else -> null
    }
    return listOfNotNull(date.takeIf { it.isNotEmpty() }, timeRange)
        .joinToString(" ")
        .ifBlank { "待定" }
}

internal fun formatExamChangeRoom(item: ExamImportItem): String {
    val campus = item.campus?.trim()?.takeIf { it.isNotEmpty() }
    val location = item.location?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        location != null && campus != null && !location.startsWith(campus) -> "$campus $location"
        location != null -> location
        campus != null -> campus
        else -> "待定"
    }
}

internal fun extractExamSeatNumber(item: ExamImportItem): String? {
    val direct = item.seat?.trim()?.takeIf { it.isNotEmpty() }
    if (direct != null) {
        return direct.removePrefix("座位号").removePrefix("座位").trim().ifEmpty { direct }
    }
    val note = item.note?.trim().orEmpty()
    if (note.startsWith("座位号")) {
        return note.removePrefix("座位号").trim().takeIf { it.isNotEmpty() }
    }
    if (note.startsWith("座位")) {
        return note.removePrefix("座位").trim().takeIf { it.isNotEmpty() }
    }
    return null
}

/**
 * 对比前后两次考试快照，按「课程名 + 课程代码」匹配，
 * 检测考试时间、考场、座位号是否发生变化。
 */
fun detectExamArrangementChanges(
    previous: List<ExamImportItem>,
    current: List<ExamImportItem>
): List<ExamArrangementChange> {
    if (previous.isEmpty() || current.isEmpty()) return emptyList()

    val remainingOld = previous.toMutableList()
    val changes = mutableListOf<ExamArrangementChange>()

    for (newItem in current) {
        val identity = newItem.matchIdentity()
        val matchIndex = remainingOld.indexOfFirst { it.matchIdentity() == identity }
        if (matchIndex < 0) continue

        val oldItem = remainingOld.removeAt(matchIndex)
        val fieldChanges = mutableListOf<ExamFieldChange>()

        val oldTime = formatExamChangeTime(oldItem)
        val newTime = formatExamChangeTime(newItem)
        if (oldTime != newTime) {
            fieldChanges += ExamFieldChange(
                fieldLabel = "考试时间",
                oldValue = oldTime,
                newValue = newTime
            )
        }

        val oldRoom = formatExamChangeRoom(oldItem)
        val newRoom = formatExamChangeRoom(newItem)
        if (oldRoom != newRoom) {
            fieldChanges += ExamFieldChange(
                fieldLabel = "考场",
                oldValue = oldRoom,
                newValue = newRoom
            )
        }

        val oldSeat = extractExamSeatNumber(oldItem)
        val newSeat = extractExamSeatNumber(newItem)
        if (oldSeat != newSeat) {
            fieldChanges += ExamFieldChange(
                fieldLabel = "座位号",
                oldValue = oldSeat ?: "待定",
                newValue = newSeat ?: "待定"
            )
        }

        if (fieldChanges.isNotEmpty()) {
            changes += ExamArrangementChange(
                courseName = newItem.courseName.trim(),
                courseCode = newItem.courseCode?.trim()?.takeIf { it.isNotEmpty() },
                fieldChanges = fieldChanges
            )
        }
    }

    return changes
}
