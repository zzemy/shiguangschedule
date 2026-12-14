package com.xingheyuzhuan.shiguangschedule.data.api.exam

/**
 * 教务系统成绩增量变更结果。
 *
 * @property added 本次新增出分的课程列表
 */
data class GradeDiff(
    val added: List<GradeItem> = emptyList()
) {
    /** 是否存在新增出分课程。 */
    val hasChanges: Boolean
        get() = added.isNotEmpty()
}

private data class GradeIdentityKey(
    val courseIdentity: String,
    val semesterKey: String
)

private fun GradeItem.identityKey(): GradeIdentityKey {
    val identity = courseCode?.trim()?.takeIf { it.isNotEmpty() } ?: courseName.trim()
    return GradeIdentityKey(
        courseIdentity = identity,
        semesterKey = semesterKey.trim()
    )
}

/**
 * 对比缓存成绩与最新成绩，识别新增出分的课程。
 *
 * 按 `courseCode + semesterKey` 判重（若课程代码为空则回退使用 `courseName + semesterKey`）。
 */
fun computeGradeDiff(
    oldList: List<GradeItem>,
    newList: List<GradeItem>
): GradeDiff {
    val existingKeys = oldList.mapTo(HashSet(oldList.size)) { it.identityKey() }
    val seenNewKeys = HashSet<GradeIdentityKey>(newList.size)
    val added = mutableListOf<GradeItem>()

    for (item in newList) {
        val key = item.identityKey()
        if (key !in existingKeys && seenNewKeys.add(key)) {
            added.add(item)
        }
    }

    return GradeDiff(added = added)
}
