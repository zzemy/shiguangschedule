package com.xingheyuzhuan.shiguangschedule.data.api.exam

/**
 * 南邮考试同步增量变更结果。
 *
 * @property added 新增的考试列表
 * @property removed 取消/移除的考试列表
 * @property updated 发生时间或教室变化的考试列表（`Pair<新, 旧>`）
 */
data class ExamDiff(
    val added: List<ExamImportItem> = emptyList(),
    val removed: List<ExamImportItem> = emptyList(),
    val updated: List<Pair<ExamImportItem, ExamImportItem>> = emptyList()
) {
    /** 是否存在任意新增、变更或取消。 */
    val hasChanges: Boolean
        get() = added.isNotEmpty() || removed.isNotEmpty() || updated.isNotEmpty()
}

private data class ExamFullKey(
    val courseName: String,
    val date: String,
    val startTime: String?,
    val location: String?
)

private data class ExamCourseDateKey(
    val courseName: String,
    val date: String
)

private fun ExamImportItem.fullKey(): ExamFullKey = ExamFullKey(
    courseName = courseName.trim(),
    date = date.trim(),
    startTime = startTime?.trim()?.takeIf { it.isNotEmpty() },
    location = location?.trim()?.takeIf { it.isNotEmpty() }
)

private fun ExamImportItem.courseDateKey(): ExamCourseDateKey = ExamCourseDateKey(
    courseName = courseName.trim(),
    date = date.trim()
)

/**
 * 计算新旧考试快照之间的差异。
 *
 * 比较键为 `(courseName, date, startTime, location)`；
 * 若同一 `courseName + date` 的时间或教室发生变化，则归类为 [ExamDiff.updated]（`Pair<新, 旧>`）。
 */
fun computeExamDiff(
    oldList: List<ExamImportItem>,
    newList: List<ExamImportItem>
): ExamDiff {
    val remainingOld = oldList.toMutableList()
    val unmatchedNew = mutableListOf<ExamImportItem>()

    // 先剔除四元组完全一致的未变更项
    for (newItem in newList) {
        val newKey = newItem.fullKey()
        val exactIdx = remainingOld.indexOfFirst { it.fullKey() == newKey }
        if (exactIdx >= 0) {
            remainingOld.removeAt(exactIdx)
        } else {
            unmatchedNew.add(newItem)
        }
    }

    // 再按 courseName + date 匹配时间或教室发生变化的项
    val updated = mutableListOf<Pair<ExamImportItem, ExamImportItem>>()
    val added = mutableListOf<ExamImportItem>()
    for (newItem in unmatchedNew) {
        val cdKey = newItem.courseDateKey()
        val matchIdx = remainingOld.indexOfFirst { it.courseDateKey() == cdKey }
        if (matchIdx >= 0) {
            val oldItem = remainingOld.removeAt(matchIdx)
            updated.add(newItem to oldItem)
        } else {
            added.add(newItem)
        }
    }

    return ExamDiff(
        added = added,
        removed = remainingOld.toList(),
        updated = updated
    )
}
