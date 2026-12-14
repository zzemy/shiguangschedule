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

/**
 * 单个学期的成绩查询诊断结果。
 *
 * @property xnm 学年参数，例如 `"2025"`
 * @property xqm 学期参数，`"3"` 表示第 1 学期，`"12"` 表示第 2 学期
 * @property label 展示用学期标签，例如 `"2024-2025 第1学期"`
 * @property count 该学期解析到的成绩条数
 * @property error 查询或解析失败原因，成功时为 null
 */
@Serializable
data class GradeSemesterResult(
    val xnm: String,
    val xqm: String,
    val label: String,
    val count: Int,
    val error: String? = null
)

/**
 * 提取 `(学年起始年, 学期序号)` 用于按 `xnm/xqm` 倒序排列成绩学期分组。
 */
internal fun semesterSortPair(
    academicYear: String?,
    semester: String?,
    semesterKey: String
): Pair<Int, Int> {
    val yearText = academicYear?.trim()?.takeIf { it.isNotEmpty() } ?: semesterKey
    val startYear = yearText.substringBefore('-').toIntOrNull()
        ?: SEMESTER_YEAR_REGEX.find(semesterKey)?.value?.toIntOrNull()
        ?: 0
    val rawTerm = semester?.trim()?.takeIf { it.isNotEmpty() }
        ?: semesterKey.substringAfterLast('-', "")
    val termOrder = when (rawTerm) {
        "12" -> 2
        else -> rawTerm.toIntOrNull() ?: 0
    }
    return startYear to termOrder
}

private val SEMESTER_YEAR_REGEX = Regex("""\d{4}""")
