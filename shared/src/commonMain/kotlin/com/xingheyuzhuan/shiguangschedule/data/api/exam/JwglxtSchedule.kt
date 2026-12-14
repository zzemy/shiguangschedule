package com.xingheyuzhuan.shiguangschedule.data.api.exam

import kotlinx.serialization.Serializable

/**
 * 正方教务系统个人课表中的单条排课记录。
 *
 * 对应 `/kbcx/xskbcx_cxXsgrkb.html` 返回的 `kbList` 单项。
 */
@Serializable
data class JwglxtScheduleEntry(
    val courseName: String,
    val teacher: String? = null,
    val classroom: String? = null,
    val campus: String? = null,
    val weekday: Int,
    val startSection: Int,
    val endSection: Int,
    val weeks: Set<Int>,
    val weekText: String,
    val courseCode: String? = null,
    val className: String? = null,
    val credit: String? = null
)

/**
 * 正方教务系统个人课表查询结果。
 *
 * 汇总学生基础信息（来自 `xsxx`）与本学期排课列表（来自 `kbList`）。
 */
@Serializable
data class JwglxtSchedule(
    val entries: List<JwglxtScheduleEntry>,
    val studentName: String? = null,
    val major: String? = null,
    val className: String? = null,
    val studentId: String? = null,
    val college: String? = null,
    val grade: String? = null,
    val courseCount: Int = 0,
    val xnm: String = "",
    val xqm: String = ""
)
