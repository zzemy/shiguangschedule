package com.xingheyuzhuan.shiguangschedule.data.api.exam

import kotlinx.serialization.Serializable

/**
 * 教务系统场地/教室信息。
 *
 * 对应 `/cdjy/cdjy_cxKxcdlb.html` 返回的 `items` 单项。
 */
@Serializable
data class JwglxtClassroom(
    val name: String,
    val building: String = "",
    val category: String = "",
    val seats: Int? = null,
    val borrowable: Boolean = false,
    val schedulable: Boolean = false,
    val campus: String = "",
    val remark: String = "",
    val id: String = "",
    val categoryId: String = ""
)

/**
 * 教务系统场地/教室查询条件。
 */
@Serializable
data class JwglxtClassroomQuery(
    val campusId: String = JwglxtClient.DEFAULT_CAMPUS_ID,
    val building: String? = null,
    val categoryId: String? = null,
    val minSeats: Int? = null,
    val keyword: String? = null
)

/**
 * 生成场地收藏持久化使用的稳定标识键。
 */
fun classroomFavoriteKey(classroom: JwglxtClassroom): String =
    classroom.id.trim().ifEmpty {
        "${classroom.campus.trim()}|${classroom.building.trim()}|${classroom.name.trim()}"
    }

/**
 * 判断场地是否在收藏 ID 集合中。
 */
fun isClassroomFavorite(classroom: JwglxtClassroom, favoriteIds: Set<String>): Boolean {
    if (favoriteIds.isEmpty()) return false
    val trimmedId = classroom.id.trim()
    return (trimmedId.isNotEmpty() && trimmedId in favoriteIds) ||
        classroomFavoriteKey(classroom) in favoriteIds
}

/**
 * 对全量校区场地列表执行本地筛选与排序（已收藏置顶），避免频繁请求教务接口。
 */
fun filterClassrooms(
    classrooms: List<JwglxtClassroom>,
    query: JwglxtClassroomQuery,
    onlyBorrowable: Boolean = false,
    onlyFavorites: Boolean = false,
    favoriteIds: Set<String> = emptySet()
): List<JwglxtClassroom> {
    val targetBuilding = query.building?.trim()?.takeIf { it.isNotEmpty() && it != "全部" }
    val targetCategory = query.categoryId?.trim()?.takeIf { it.isNotEmpty() && it != "全部" }
    val minSeats = query.minSeats?.takeIf { it > 0 }
    val normalizedKeyword = query.keyword
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let(::normalizeClassroomSearchText)

    val filtered = classrooms.filter { room ->
        if (onlyBorrowable && !room.borrowable) return@filter false
        if (onlyFavorites && !isClassroomFavorite(room, favoriteIds)) return@filter false
        if (targetBuilding != null && !room.building.trim().equals(targetBuilding, ignoreCase = true)) {
            return@filter false
        }
        if (targetCategory != null &&
            !room.categoryId.trim().equals(targetCategory, ignoreCase = true) &&
            !room.category.trim().equals(targetCategory, ignoreCase = true)
        ) {
            return@filter false
        }
        if (minSeats != null && (room.seats == null || room.seats < minSeats)) {
            return@filter false
        }
        if (normalizedKeyword != null) {
            val normalizedName = normalizeClassroomSearchText(room.name)
            if (!normalizedName.contains(normalizedKeyword, ignoreCase = true)) {
                return@filter false
            }
        }
        true
    }

    if (favoriteIds.isEmpty()) return filtered
    return filtered.sortedByDescending { isClassroomFavorite(it, favoriteIds) }
}

internal fun normalizeClassroomSearchText(raw: String): String =
    raw.trim()
        .replace('－', '-')
        .replace('—', '-')
        .replace('–', '-')
        .replace('−', '-')
