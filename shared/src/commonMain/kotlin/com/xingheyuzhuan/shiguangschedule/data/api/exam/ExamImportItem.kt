package com.xingheyuzhuan.shiguangschedule.data.api.exam

import kotlinx.serialization.Serializable

/**
 * 考试条目与当前课表的匹配状态。
 */
@Serializable
enum class ExamMatchState {
    /** 已匹配当前课表中的课程。 */
    Matched,

    /** 已加载课表但未匹配到对应课程。 */
    Unmatched,

    /** 当前课表为空或尚未执行匹配。 */
    Unknown
}

/**
 * 通用考试导入数据模型。
 *
 * 供南邮教务处直连与离线 .ics 解析共用，
 * UI 层可将其转换为 [com.xingheyuzhuan.shiguangschedule.data.db.main.ScheduleEvent] 后落库。
 */
@Serializable
data class ExamImportItem(
    val courseName: String,
    val date: String, // YYYY-MM-DD
    val startTime: String? = null, // HH:mm
    val endTime: String? = null, // HH:mm
    val location: String? = null,
    val teacher: String? = null,
    val note: String? = null,
    val campus: String? = null,
    val courseCode: String? = null,
    val college: String? = null,
    val students: Int? = null,
    val studentColleges: String? = null,
    val classCodes: List<String> = emptyList(),
    val sourceKind: String? = null,
    val matchState: ExamMatchState = ExamMatchState.Unknown,
    val seat: String? = null
)