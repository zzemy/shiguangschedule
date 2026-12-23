package com.xingheyuzhuan.shiguangschedule.data.api.exam

import com.xingheyuzhuan.shiguangschedule.data.repository.GradeCacheSnapshot
import com.xingheyuzhuan.shiguangschedule.data.repository.JwglxtGradeRepository
import com.xingheyuzhuan.shiguangschedule.data.repository.JwglxtSession
import com.xingheyuzhuan.shiguangschedule.ui.exam.GradeCourseTypeFilter
import com.xingheyuzhuan.shiguangschedule.ui.exam.computeGpaDistribution
import com.xingheyuzhuan.shiguangschedule.ui.exam.computeGradeOverview
import com.xingheyuzhuan.shiguangschedule.ui.exam.isFailingGrade
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JwglxtGradeTest {

    @Test
    fun parseGradesJson_handlesNumericStringAndTextScores() {
        val mockJson = """
            {
              "totalResult": 3,
              "items": [
                {
                  "kcmc": "数据结构",
                  "xf": "4.0",
                  "jd": "4.2",
                  "cj": "92",
                  "bfzcj": "92",
                  "xfjd": "16.8",
                  "kcxzmc": "学科基础必修",
                  "khfsmc": "考试",
                  "jsxm": "张老师",
                  "kkbmmc": "计算机学院",
                  "kch": "B080010",
                  "xnmmc": "2025-2026",
                  "xqmmc": "2",
                  "xnm": "2025",
                  "xqm": "12",
                  "ksxz": "正常考试",
                  "sfjf": "1"
                },
                {
                  "kcmc": "体育(四)",
                  "xf": 1.0,
                  "jd": "4.0",
                  "cj": "优秀",
                  "bfzcj": "",
                  "kcxzmc": "通识教育必修",
                  "jsxm": "李老师",
                  "kch": "B200040",
                  "xnmmc": "2025-2026",
                  "xqmmc": "2",
                  "xnm": "2025",
                  "xqm": "12"
                },
                {
                  "kcmc": "创新实践",
                  "xf": "2.0",
                  "cj": "合格",
                  "kch": "B900001",
                  "xnm": "2025",
                  "xqm": "12"
                }
              ]
            }
        """.trimIndent()

        val client = JwglxtClient()
        val grades = client.parseGradesJson(mockJson, queryXnm = "2025", queryXqm = "12")

        assertEquals(3, grades.size)

        val first = grades[0]
        assertEquals("数据结构", first.courseName)
        assertEquals(4.0f, first.credit)
        assertEquals(4.2f, first.gpa)
        assertEquals("92", first.score)
        assertEquals(92f, first.scoreNumeric)
        assertEquals("学科基础必修", first.courseType)
        assertEquals("张老师", first.teacher)
        assertEquals("计算机学院", first.college)
        assertEquals("B080010", first.courseCode)
        assertEquals("2025-2026", first.academicYear)
        assertEquals("2", first.semester)
        assertEquals("2025-2026-2", first.semesterKey)

        val second = grades[1]
        assertEquals("体育(四)", second.courseName)
        assertEquals(1.0f, second.credit)
        assertEquals(4.0f, second.gpa)
        assertEquals("优秀", second.score)
        assertNull(second.scoreNumeric)

        val third = grades[2]
        assertEquals("创新实践", third.courseName)
        assertEquals(2.0f, third.credit)
        assertNull(third.gpa)
        assertEquals("合格", third.score)
        assertNull(third.scoreNumeric)
        assertEquals("2025-2026-2", third.semesterKey)
    }

    @Test
    fun parseGradesJson_treatsBlankDashAndZeroGpaAsNull() {
        val mockJson = """
            {
              "items": [
                {"kcmc": "空绩点", "xf": "2.0", "jd": "", "cj": "合格", "xnm": "2024", "xqm": "3"},
                {"kcmc": "横线绩点", "xf": "1.5", "jd": "--", "cj": "免修", "xnm": "2024", "xqm": "3"},
                {"kcmc": "零字符串", "xf": "3.0", "jd": "0", "cj": "通过", "xnm": "2024", "xqm": "3"},
                {"kcmc": "零小数", "xf": "2.5", "jd": "0.0", "cj": "55", "xnm": "2024", "xqm": "3"},
                {"kcmc": "有效绩点", "xf": "4.0", "jd": "3.77", "cj": "87.7", "xnm": "2024", "xqm": "3"}
              ]
            }
        """.trimIndent()

        val client = JwglxtClient()
        val grades = client.parseGradesJson(mockJson, queryXnm = "2024", queryXqm = "3")

        assertEquals(5, grades.size)
        assertNull(grades[0].gpa)
        assertNull(grades[1].gpa)
        assertNull(grades[2].gpa)
        assertNull(grades[3].gpa)
        assertEquals(3.77f, grades[4].gpa)
    }

    @Test
    fun recentSemesters_stepsBackSixSemestersCorrectly() {
        val client = JwglxtClient()
        val semesters = client.recentSemesters(year = 2026, month = 12, count = 6)

        assertEquals(
            listOf(
                "2026" to "3",
                "2025" to "12",
                "2025" to "3",
                "2024" to "12",
                "2024" to "3",
                "2023" to "12"
            ),
            semesters
        )
    }

    @Test
    fun recentSemesters_stepsBackTwelveSemestersFrom2026FallCorrectly() {
        val client = JwglxtClient()
        assertEquals(12, JwglxtClient.DEFAULT_GRADE_SEMESTER_COUNT)
        val semesters = client.recentSemesters(year = 2026, month = 12, count = 12)

        assertEquals(
            listOf(
                "2026" to "3",
                "2025" to "12",
                "2025" to "3",
                "2024" to "12",
                "2024" to "3",
                "2023" to "12",
                "2023" to "3",
                "2022" to "12",
                "2022" to "3",
                "2021" to "12",
                "2021" to "3",
                "2020" to "12"
            ),
            semesters
        )
        assertEquals("2024-2025 第1学期", JwglxtClient.formatSemesterLabel("2024", "3"))
        assertEquals("2024-2025 第2学期", JwglxtClient.formatSemesterLabel("2024", "12"))
    }

    @Test
    fun nextSemester_computesNextSemesterSymmetrically() {
        val client = JwglxtClient()
        assertEquals("2025" to "12", JwglxtClient.nextSemester("2025", "3"))
        assertEquals("2026" to "3", JwglxtClient.nextSemester("2025", "12"))
        assertEquals("invalid" to "12", client.nextSemester("invalid", "3"))
        assertEquals("invalid" to "3", client.nextSemester("invalid", "12"))
    }

    @Test
    fun isSessionInvalidBody_detects901AndHtml() {
        val client = JwglxtClient()
        assertTrue(client.isSessionInvalidBody("901"))
        assertTrue(client.isSessionInvalidBody("  901\n"))
        assertTrue(client.isSessionInvalidBody("901 timeout"))
        assertTrue(client.isSessionInvalidBody("<html><body>login</body></html>"))
        assertFalse(client.isSessionInvalidBody("""{"totalResult":0,"items":[]}"""))
    }

    @Test
    fun computeGradeDiff_detectsNewlyReleasedCoursesByCourseCodeAndSemesterKey() {
        val oldList = listOf(
            GradeItem(courseName = "数据结构", courseCode = "B080010", semesterKey = "2025-2026-2", score = "92"),
            GradeItem(courseName = "高等数学", courseCode = "B120010", semesterKey = "2025-2026-1", score = "85")
        )
        val newList = listOf(
            GradeItem(courseName = "数据结构", courseCode = "B080010", semesterKey = "2025-2026-2", score = "92"),
            GradeItem(courseName = "高等数学", courseCode = "B120010", semesterKey = "2025-2026-1", score = "85"),
            // 同课程代码但不同学期（如重修/分段课程），应视为新记录
            GradeItem(courseName = "高等数学", courseCode = "B120010", semesterKey = "2025-2026-2", score = "90"),
            GradeItem(courseName = "操作系统", courseCode = "B080020", semesterKey = "2025-2026-2", score = "88")
        )

        val diff = computeGradeDiff(oldList, newList)
        assertTrue(diff.hasChanges)
        assertEquals(2, diff.added.size)
        assertEquals(listOf("高等数学", "操作系统"), diff.added.map { it.courseName })
    }

    @Test
    fun computeGradeOverview_calculatesWeightedGpaOnlyFromCoursesWithGpa() {
        val grades = listOf(
            GradeItem(courseName = "数据结构", credit = 4.0f, gpa = 4.0f, semesterKey = "2025-2026-2"),
            GradeItem(courseName = "大学英语", credit = 2.0f, gpa = 3.1f, semesterKey = "2025-2026-2"),
            // 无绩点或 0 绩点课程计入总学分与门数，但不拉低或参与加权平均绩点
            GradeItem(courseName = "军事理论", credit = 2.0f, gpa = null, score = "合格", semesterKey = "2025-2026-1"),
            GradeItem(courseName = "形势与政策", credit = 1.0f, gpa = 0f, score = "通过", semesterKey = "2024-2025-2")
        )

        val overview = computeGradeOverview(grades)
        assertEquals(9.0f, overview.totalCredits)
        assertEquals(4, overview.courseCount)
        assertEquals(2, overview.gpaCourseCount)
        assertEquals(3, overview.semesterCount)
        val weightedGpa = assertNotNull(overview.weightedGpa)
        // (4.0 * 4.0 + 2.0 * 3.1) / (4.0 + 2.0) = 22.2 / 6.0 = 3.7
        assertEquals(3.7f, weightedGpa, 0.0001f)
    }

    @Test
    fun gradeCacheSnapshot_isFreshWithinFourHours() {
        val fetchedAt = 1_000_000_000L
        val snapshot = GradeCacheSnapshot(fetchedAt = fetchedAt, grades = emptyList())
        assertTrue(snapshot.isFresh(fetchedAt + JwglxtGradeRepository.CACHE_TTL_MILLIS))
        assertFalse(snapshot.isFresh(fetchedAt + JwglxtGradeRepository.CACHE_TTL_MILLIS + 1L))
    }

    @Test
    fun parseCookieHeader_splitsAndDeduplicatesCaseInsensitively() {
        val parsed = JwglxtClient.parseCookieHeader("twfid=abc123; JSESSIONID=old; jsessionid=new; route=s1")
        assertEquals("abc123", parsed["twfid"])
        assertEquals("new", parsed["jsessionid"])
        assertFalse(parsed.containsKey("JSESSIONID"))
        assertEquals("s1", parsed["route"])
    }

    @Test
    fun jwglxtSession_supportsLegacyDirectAndWebVpnSerialization() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"jsessionId":"abc","studentId":"B22000101","savedAt":12345}"""
        val legacy = json.decodeFromString<JwglxtSession>(legacyJson)
        assertEquals(JwglxtSession.SOURCE_DIRECT, legacy.source)
        assertEquals("abc", legacy.jsessionId)
        assertNull(legacy.webVpnCookies)

        val vpnSession = JwglxtSession(
            jsessionId = "",
            studentId = "B22000101",
            savedAt = 99999L,
            source = JwglxtSession.SOURCE_WEBVPN,
            webVpnCookies = "twfid=t1",
            webVpnBaseUrl = "https://vpn.njupt.edu.cn:8443/https/webvpn1234"
        )
        val roundTrip = json.decodeFromString<JwglxtSession>(json.encodeToString(vpnSession))
        assertEquals(JwglxtSession.SOURCE_WEBVPN, roundTrip.source)
        assertEquals("twfid=t1", roundTrip.webVpnCookies)
        assertEquals("https://vpn.njupt.edu.cn:8443/https/webvpn1234", roundTrip.webVpnBaseUrl)
    }

    @Test
    fun gradeEnhancementHelpers_detectFailuresFilterTypesAndComputeGpaDistribution() {
        val failedByScore = GradeItem(
            courseName = "电路分析",
            credit = 3.0f,
            gpa = null,
            score = "54",
            scoreNumeric = 54f,
            courseType = "学科基础必修",
            semesterKey = "2025-2026-1"
        )
        val failedByText = GradeItem(
            courseName = "程序设计实践",
            credit = 1.0f,
            gpa = null,
            score = "不及格",
            scoreNumeric = null,
            courseType = "实践环节",
            semesterKey = "2025-2026-1"
        )
        val passedHigh = GradeItem(
            courseName = "数据结构",
            credit = 4.0f,
            gpa = 4.6f,
            score = "96",
            scoreNumeric = 96f,
            courseType = "学科基础必修",
            semesterKey = "2025-2026-2"
        )
        val passedMid = GradeItem(
            courseName = "心理学导论",
            credit = 2.0f,
            gpa = 3.6f,
            score = "86",
            scoreNumeric = 86f,
            courseType = "公共任选",
            semesterKey = "2025-2026-2"
        )
        val passFailOnly = GradeItem(
            courseName = "劳动教育",
            credit = 1.0f,
            gpa = null,
            score = "合格",
            semesterKey = "2025-2026-2"
        )

        assertTrue(isFailingGrade(failedByScore))
        assertTrue(isFailingGrade(failedByText))
        assertFalse(isFailingGrade(passedHigh))
        assertFalse(isFailingGrade(passFailOnly))

        val all = listOf(failedByScore, failedByText, passedHigh, passedMid, passFailOnly)
        assertEquals(2, all.count { GradeCourseTypeFilter.REQUIRED.matches(it.courseType) })
        assertEquals(1, all.count { GradeCourseTypeFilter.OPTIONAL.matches(it.courseType) })
        assertEquals(1, all.count { GradeCourseTypeFilter.PRACTICE.matches(it.courseType) })

        val dist = computeGpaDistribution(all).associate { it.label to it.count }
        assertEquals(1, dist["4.5-5.0"])
        assertEquals(0, dist["4.0-4.4"])
        assertEquals(1, dist["3.5-3.9"])
        assertEquals(0, dist["3.0-3.4"])
        assertEquals(0, dist["2.0-2.9"])
        assertEquals(2, dist["<2.0"])
    }
}
