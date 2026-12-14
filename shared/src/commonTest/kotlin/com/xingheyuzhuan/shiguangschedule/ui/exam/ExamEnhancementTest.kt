package com.xingheyuzhuan.shiguangschedule.ui.exam

import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamImportItem
import com.xingheyuzhuan.shiguangschedule.data.api.exam.JwglxtSchedule
import com.xingheyuzhuan.shiguangschedule.data.api.exam.detectExamArrangementChanges
import com.xingheyuzhuan.shiguangschedule.data.repository.WebVpnSession
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExamEnhancementTest {

    @Test
    fun webVpnSession_validityRequiresSavedAgeUnderEightHours() {
        val savedAt = 1_700_000_000_000L
        val session = WebVpnSession(
            baseUrl = "/https/webvpn85b2",
            cookie = "twfid=test",
            savedAt = savedAt
        )
        assertTrue(session.isValid(savedAt))
        assertTrue(session.isValid(savedAt + WebVpnSession.MAX_AGE_MILLIS - 1L))
        assertFalse(session.isValid(savedAt + WebVpnSession.MAX_AGE_MILLIS))
        assertFalse(session.isValid(savedAt + WebVpnSession.MAX_AGE_MILLIS + 60_000L))
        assertFalse(session.isValid(savedAt - 1L))
        assertFalse(WebVpnSession(baseUrl = "", cookie = "twfid=t", savedAt = savedAt).isValid(savedAt))
        assertFalse(WebVpnSession(baseUrl = "/https/webvpn", cookie = "", savedAt = savedAt).isValid(savedAt))
    }

    @Test
    fun detectExamArrangementChanges_matchesByNameAndCodeAndReportsTimeRoomSeatChanges() {
        val oldList = listOf(
            ExamImportItem(
                courseName = "高等数学A(上)",
                courseCode = "B120010",
                date = "2026-12-20",
                startTime = "09:00",
                endTime = "11:00",
                location = "教2-101",
                campus = "仙林",
                seat = "12"
            ),
            ExamImportItem(
                courseName = "数据结构",
                courseCode = "B080010",
                date = "2026-12-22",
                startTime = "14:00",
                endTime = "16:00",
                location = "教4-201",
                seat = "08"
            )
        )
        val newList = listOf(
            ExamImportItem(
                courseName = "高等数学A(上)",
                courseCode = "B120010",
                date = "2026-12-21",
                startTime = "13:30",
                endTime = "15:20",
                location = "教3-305",
                campus = "仙林",
                seat = "25"
            ),
            ExamImportItem(
                courseName = "数据结构",
                courseCode = "B080010",
                date = "2026-12-22",
                startTime = "14:00",
                endTime = "16:00",
                location = "教4-201",
                note = "座位号 08"
            )
        )

        val changes = detectExamArrangementChanges(oldList, newList)
        assertEquals(1, changes.size)
        val mathChange = changes[0]
        assertEquals("高等数学A(上)", mathChange.courseName)
        assertEquals("B120010", mathChange.courseCode)
        assertEquals(3, mathChange.fieldChanges.size)
        assertEquals("考试时间", mathChange.fieldChanges[0].fieldLabel)
        assertEquals("2026-12-20 09:00-11:00", mathChange.fieldChanges[0].oldValue)
        assertEquals("2026-12-21 13:30-15:20", mathChange.fieldChanges[0].newValue)
        assertEquals("考场", mathChange.fieldChanges[1].fieldLabel)
        assertEquals("仙林 教2-101", mathChange.fieldChanges[1].oldValue)
        assertEquals("仙林 教3-305", mathChange.fieldChanges[1].newValue)
        assertEquals("座位号", mathChange.fieldChanges[2].fieldLabel)
        assertEquals("12", mathChange.fieldChanges[2].oldValue)
        assertEquals("25", mathChange.fieldChanges[2].newValue)
    }

    @Test
    fun countdownFormatting_andNextExamSelectionFollowGranularityRules() {
        val hourMillis = 60L * 60L * 1000L
        val minuteMillis = 60L * 1000L

        assertEquals(
            "距开考还有 3 天 5 小时",
            formatExamCountdownRemaining((3 * 24 + 5) * hourMillis)
        )
        assertEquals(
            "距开考还有 12 小时",
            formatExamCountdownRemaining(12 * hourMillis + 30 * minuteMillis)
        )
        assertEquals(
            "距开考还有 42 分钟",
            formatExamCountdownRemaining(42 * minuteMillis)
        )

        val candidates = listOf(
            ExamCountdownCandidate(
                courseName = "已结束课程",
                date = "2026-12-14",
                startTime = "08:00",
                endTime = "10:00",
                location = "教1-101"
            ),
            ExamCountdownCandidate(
                courseName = "编译原理",
                date = "2026-12-16",
                startTime = "13:30",
                endTime = "15:20",
                location = "仙林 教2-201"
            ),
            ExamCountdownCandidate(
                courseName = "操作系统",
                date = "2026-12-18",
                startTime = "09:00",
                endTime = "11:00",
                location = "仙林 教3-101"
            )
        )
        val now = LocalDateTime(2026, 12, 14, 10, 30)
        val next = findNextUpcomingExam(candidates, now, TimeZone.UTC)
        assertNotNull(next)
        assertEquals("编译原理", next.courseName)
        assertEquals("12月16日 13:30", next.formattedDateTime)
        assertEquals("仙林 教2-201", next.location)
        assertEquals("距开考还有 2 天 3 小时", next.remainingText)

        val today = LocalDate(2026, 12, 14)
        assertEquals("D-3", computeExamDayBadge("2026-12-17", today)?.label)
        assertEquals("今天", computeExamDayBadge("2026-12-14", today)?.label)
        assertEquals("已结束", computeExamDayBadge("2026-12-13", today)?.label)
    }

    @Test
    fun resolveStudentProfile_appliesPriorityAndHidesWhenUnauthenticatedOrEmpty() {
        assertNull(resolveStudentProfile(loggedIn = false, schedule = null, savedStudentId = "B24010101"))
        assertNull(resolveStudentProfile(loggedIn = true, schedule = null, savedStudentId = null))

        val idOnly = resolveStudentProfile(loggedIn = true, schedule = null, savedStudentId = "B24010101")
        assertNotNull(idOnly)
        assertEquals("B24010101", idOnly.studentId)
        assertEquals("学号 B24010101", idOnly.collapsedTitle)

        val schedule = JwglxtSchedule(
            entries = emptyList(),
            studentName = "郑昊",
            major = "数据科学与大数据技术",
            className = "B250607",
            studentId = "B24150524",
            college = null,
            grade = "2025"
        )
        val full = resolveStudentProfile(loggedIn = true, schedule = schedule, savedStudentId = "B00000000")
        assertNotNull(full)
        assertEquals("B24150524", full.studentId)
        assertEquals("郑昊 · 数据科学与大数据技术", full.collapsedTitle)
        assertEquals("2025级", full.grade)
        assertNull(full.college)
    }
}
