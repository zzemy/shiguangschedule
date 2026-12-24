package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import top.zzemy.youke.data.api.exam.JwglxtClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmptyClassroomIntentParserTest {

    // 2026-12-24 为星期四，第16周（开学第1周周一 2026-09-07）
    private val today = LocalDate(2026, 12, 24)
    private val semesterStart = LocalDate(2026, 9, 7)
    private val currentWeek = 16

    @Test
    fun parsesCommonNaturalLanguageClassroomQueries() {
        // 1. "周三下午哪里有空教室" -> 下一个周三 2026-12-30（第17周），下午 6-9 节 (13:45-17:10)，默认仙林
        val q1 = "周三下午哪里有空教室"
        assertTrue(EmptyClassroomIntentParser.isEmptyClassroomQuery(q1))
        val r1 = EmptyClassroomIntentParser.mergeAndResolve(
            aiParams = null,
            inputText = q1,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStart
        )
        assertEquals(LocalDate(2026, 12, 30), r1.date)
        assertEquals(17, r1.week)
        assertEquals(3, r1.weekday)
        assertEquals(6, r1.startSection)
        assertEquals(9, r1.endSection)
        assertEquals("13:45-17:10", r1.timeRangeText)
        assertEquals(JwglxtClient.CAMPUS_XIANLIN, r1.classroomQuery.campusId)
        assertEquals("仙林", r1.campusLabel)
        assertTrue(r1.assumptions.any { it.contains("仙林") })

        // 2. "明天 3-4 节仙林有空教室吗" -> 2026-12-25 周五 3-4 节 (09:50-11:25) 仙林
        val q2 = "明天 3-4 节仙林有空教室吗"
        assertTrue(EmptyClassroomIntentParser.isEmptyClassroomQuery(q2))
        val r2 = EmptyClassroomIntentParser.mergeAndResolve(
            aiParams = null,
            inputText = q2,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStart
        )
        assertEquals(LocalDate(2026, 12, 25), r2.date)
        assertEquals(16, r2.week)
        assertEquals(5, r2.weekday)
        assertEquals(3, r2.startSection)
        assertEquals(4, r2.endSection)
        assertEquals("09:50-11:25", r2.timeRangeText)
        assertEquals(JwglxtClient.CAMPUS_XIANLIN, r2.classroomQuery.campusId)
        assertTrue(r2.assumptions.isEmpty())

        // 3. "第17周周五 1-2 节空教室" -> 2027-01-01 周五 1-2 节 (08:00-09:35)
        val q3 = "第17周周五 1-2 节空教室"
        assertTrue(EmptyClassroomIntentParser.isEmptyClassroomQuery(q3))
        val r3 = EmptyClassroomIntentParser.mergeAndResolve(
            aiParams = null,
            inputText = q3,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStart
        )
        assertEquals(LocalDate(2027, 1, 1), r3.date)
        assertEquals(17, r3.week)
        assertEquals(5, r3.weekday)
        assertEquals(1, r3.startSection)
        assertEquals(2, r3.endSection)
        assertEquals("08:00-09:35", r3.timeRangeText)
        assertEquals(JwglxtClient.CAMPUS_XIANLIN, r3.classroomQuery.campusId)

        // 4. 校区、教学楼、最少座位数、可借用参数转换
        val q4 = "今天晚上本部教4 60人以上可借用教室"
        assertTrue(EmptyClassroomIntentParser.isEmptyClassroomQuery(q4))
        val r4 = EmptyClassroomIntentParser.mergeAndResolve(
            aiParams = null,
            inputText = q4,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStart
        )
        assertEquals(today, r4.date)
        assertEquals(10, r4.startSection)
        assertEquals(12, r4.endSection)
        assertEquals("18:30-21:05", r4.timeRangeText)
        assertEquals(JwglxtClient.CAMPUS_BENBU, r4.classroomQuery.campusId)
        assertEquals("本部", r4.campusLabel)
        assertEquals("教4", r4.classroomQuery.building)
        assertEquals(60, r4.classroomQuery.minSeats)
        assertTrue(r4.onlyBorrowable)
    }

    @Test
    fun missingDateAndSectionUsesDefaultsWithClearAssumptions() {
        val query = "锁金村哪里有空教室"
        assertTrue(EmptyClassroomIntentParser.isEmptyClassroomQuery(query))
        val resolved = EmptyClassroomIntentParser.mergeAndResolve(
            aiParams = null,
            inputText = query,
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStart
        )

        assertEquals(JwglxtClient.CAMPUS_SUOJINCUN, resolved.classroomQuery.campusId)
        assertEquals("锁金村", resolved.campusLabel)
        assertEquals(today, resolved.date)
        assertEquals(6, resolved.startSection)
        assertEquals(9, resolved.endSection)
        assertTrue(resolved.assumptions.any { it.contains("默认按今天") })
        assertTrue(resolved.assumptions.any { it.contains("默认按下午") })
    }

    @Test
    fun doesNotFalseTriggerOnNonClassroomQueries() {
        val nonQueries = listOf(
            "今天有什么课？",
            "下周有什么考试？",
            "本周（16周）周四上午3-4节的《计算机图形学》调整到下周（17周）周五10-11节",
            "第16周周四3-4节《高数》改教室到教4-415",
            "明天上午9点线代考试在哪个教室？",
            "帮我分析一下这学期成绩",
            "你好，请介绍一下你的功能",
            "请把作业2交一下"
        )
        for (input in nonQueries) {
            assertFalse(
                EmptyClassroomIntentParser.isEmptyClassroomQuery(input),
                "不应误触发空教室意图：$input"
            )
            assertNull(
                EmptyClassroomIntentParser.parseDeterministic(input, today, currentWeek, semesterStart)
            )
        }
    }

    @Test
    fun aiParamsAreMergedAndCorrectedWithDeterministicNjuptContext() {
        // 假设模型给出了 campus="本部" 和 building="教2"，但算错了第17周周五的日期
        val aiParams = AiEmptyClassroomParams(
            date = LocalDate(2026, 12, 26),
            week = 17,
            weekday = 5,
            period = ClassroomDayPeriod.MORNING,
            startSection = 1,
            endSection = 2,
            campus = "本部",
            building = "教2",
            minSeats = 80,
            onlyBorrowable = true
        )
        val resolved = EmptyClassroomIntentParser.mergeAndResolve(
            aiParams = aiParams,
            inputText = "第17周周五 1-2 节本部教2有空教室吗",
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStart
        )
        // 周次+星期按开学日期精确修正为 2027-01-01
        assertEquals(LocalDate(2027, 1, 1), resolved.date)
        assertEquals(17, resolved.week)
        assertEquals(5, resolved.weekday)
        assertEquals(1, resolved.startSection)
        assertEquals(2, resolved.endSection)
        assertEquals("08:00-09:35", resolved.timeRangeText)
        assertEquals(JwglxtClient.CAMPUS_BENBU, resolved.classroomQuery.campusId)
        assertEquals("教2", resolved.classroomQuery.building)
        assertEquals(80, resolved.classroomQuery.minSeats)
        assertTrue(resolved.onlyBorrowable)
        assertNotNull(resolved.periodSummary)
    }

    @Test
    fun handlesCrossYearDatesAndMultiCampusMultiPeriodQueries() {
        val crossYearResolved = EmptyClassroomIntentParser.mergeAndResolve(
            aiParams = null,
            inputText = "1月4日下午仙林有空教室吗",
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStart
        )
        assertEquals(LocalDate(2027, 1, 4), crossYearResolved.date)
        assertEquals("仙林", crossYearResolved.campusLabel)

        val multiResolved = EmptyClassroomIntentParser.mergeAndResolve(
            aiParams = null,
            inputText = "明天上午和下午仙林和本部哪里有空教室",
            today = today,
            currentWeek = currentWeek,
            semesterStartDate = semesterStart
        )
        assertEquals("仙林", multiResolved.campusLabel)
        assertTrue(multiResolved.assumptions.any { it.contains("多个校区") })
        assertTrue(multiResolved.assumptions.any { it.contains("多个时段") })
    }
}
