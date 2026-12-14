package com.xingheyuzhuan.shiguangschedule.data.api.exam

import kotlinx.serialization.Serializable

/**
 * 正方教务系统课程成绩数据模型。
 */
@Serializable
data class GradeItem(
    val courseName: String,
    val credit: Float? = null,
    val gpa: Float? = null,
    val score: String? = null,
    val scoreNumeric: Float? = null,
    val scoreDetail: String? = null,
    val courseType: String? = null,
    val teacher: String? = null,
    val college: String? = null,
    val courseCode: String? = null,
    val academicYear: String? = null,
    val semester: String? = null,
    val semesterKey: String
)
