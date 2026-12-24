package top.zzemy.youke.data.nlp

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmartScheduleParserTest {

    // 基准日期：2026-11-05，星期四
    private val today = LocalDate(2026, 11, 5)

    @Test
    fun parsesRelativeDateAndChineseTimeWithLocation() {
        val result = SmartScheduleParser.parse("明天下午五点去教三 206 上课", today)

        assertNotNull(result)
        assertEquals("去教三 206 上课", result.title)
        assertEquals(SmartScheduleParser.TYPE_DAILY, result.type)
        assertEquals(LocalDate(2026, 11, 6), result.date)
        assertEquals("17:00", result.startTime)
        assertEquals("18:00", result.endTime)
        assertEquals("教三 206", result.location)
        assertTrue(result.hasExplicitDate)
    }

    @Test
    fun parsesNextWeekExamWithColonTime() {
        val result = SmartScheduleParser.parse("下周三上午9:50高数期末考试在教2-410", today)

        assertNotNull(result)
        assertEquals("高数期末考试", result.title)
        assertEquals(SmartScheduleParser.TYPE_EXAM, result.type)
        assertEquals(LocalDate(2026, 11, 11), result.date)
        assertEquals("09:50", result.startTime)
        assertEquals("10:50", result.endTime)
        assertEquals("教2-410", result.location)
        assertTrue(result.hasExplicitDate)
    }

    @Test
    fun parsesTonightWithHalfHourAndImplicitDate() {
        val result = SmartScheduleParser.parse("今晚8点半交操作系统作业", today)

        assertNotNull(result)
        assertEquals("交操作系统作业", result.title)
        assertEquals(SmartScheduleParser.TYPE_DAILY, result.type)
        assertEquals(today, result.date)
        assertEquals("20:30", result.startTime)
        assertEquals("21:30", result.endTime)
        assertNull(result.location)
        assertTrue(result.hasExplicitDate)
    }

    @Test
    fun parsesExplicitTimeRangeAndMakeupType() {
        val result = SmartScheduleParser.parse("11月6日上午9点到11点补课", today)

        assertNotNull(result)
        assertEquals("补课", result.title)
        assertEquals(SmartScheduleParser.TYPE_MAKEUP, result.type)
        assertEquals(LocalDate(2026, 11, 6), result.date)
        assertEquals("09:00", result.startTime)
        assertEquals("11:00", result.endTime)
    }

    @Test
    fun parsesAfternoonRangeWithPeriodInheritance() {
        val result = SmartScheduleParser.parse("下周三下午3点到5点开会", today)

        assertNotNull(result)
        assertEquals("开会", result.title)
        assertEquals(LocalDate(2026, 11, 11), result.date)
        assertEquals("15:00", result.startTime)
        assertEquals("17:00", result.endTime)
    }

    @Test
    fun parsesIsoDateAndExperimentLocation() {
        val result = SmartScheduleParser.parse("2026-12-01 14:00 数据库实验 在实验楼", today)

        assertNotNull(result)
        assertEquals("数据库实验", result.title)
        assertEquals(SmartScheduleParser.TYPE_MAKEUP, result.type)
        assertEquals(LocalDate(2026, 12, 1), result.date)
        assertEquals("14:00", result.startTime)
        assertEquals("15:00", result.endTime)
        assertEquals("实验楼", result.location)
    }

    @Test
    fun parsesChineseNumeralHourAndWeekday() {
        val result = SmartScheduleParser.parse("周六上午十点图书馆自习", today)

        assertNotNull(result)
        assertEquals("图书馆自习", result.title)
        assertEquals(LocalDate(2026, 11, 7), result.date)
        assertEquals("10:00", result.startTime)
        assertEquals("11:00", result.endTime)
        assertEquals("图书馆", result.location)
    }

    @Test
    fun parsesQuLocationFallback() {
        val result = SmartScheduleParser.parse("明天下午两点去南门取快递", today)

        assertNotNull(result)
        assertEquals("去南门取快递", result.title)
        assertEquals("南门", result.location)
        assertEquals("14:00", result.startTime)
        assertEquals("15:00", result.endTime)
    }

    @Test
    fun keepsTextWithoutDateOrTimeAsTitle() {
        val result = SmartScheduleParser.parse("交操作系统作业", today)

        assertNotNull(result)
        assertEquals("交操作系统作业", result.title)
        assertEquals(today, result.date)
        assertFalse(result.hasExplicitDate)
        assertNull(result.startTime)
        assertNull(result.endTime)
        assertEquals(SmartScheduleParser.TYPE_DAILY, result.type)
    }

    @Test
    fun treatsExplicitMonthAndDayAndExamKeyword() {
        val result = SmartScheduleParser.parse("12月31日期末测试", today)

        assertNotNull(result)
        assertEquals("期末测试", result.title)
        assertEquals(SmartScheduleParser.TYPE_EXAM, result.type)
        assertEquals(LocalDate(2026, 12, 31), result.date)
    }

    @Test
    fun rollsMonthDayToNextYearWhenAlreadyPassed() {
        val result = SmartScheduleParser.parse("1月5日交材料", today)

        assertNotNull(result)
        assertEquals(LocalDate(2027, 1, 5), result.date)
    }

    @Test
    fun parsesWeekAndSectionRangeWithLocation() {
        val result = SmartScheduleParser.parse(
            "第10周 周三 1到2节 计网补课 在教三206",
            today,
            semesterStartDate = LocalDate(2026, 9, 7)
        )

        assertNotNull(result)
        assertEquals("计网补课", result.title)
        assertEquals(SmartScheduleParser.TYPE_MAKEUP, result.type)
        assertEquals(LocalDate(2026, 11, 11), result.date)
        assertEquals("08:00", result.startTime)
        assertEquals("09:35", result.endTime)
        assertEquals("教三206", result.location)
        assertTrue(result.hasExplicitDate)
    }

    @Test
    fun parsesSectionRangeWithoutWeekday() {
        val result = SmartScheduleParser.parse("第3到4节 操作系统实验 在实验楼302", today)

        assertNotNull(result)
        assertEquals("操作系统实验", result.title)
        assertEquals(SmartScheduleParser.TYPE_MAKEUP, result.type)
        assertEquals(today, result.date)
        assertFalse(result.hasExplicitDate)
        assertEquals("09:50", result.startTime)
        assertEquals("11:25", result.endTime)
        assertEquals("实验楼302", result.location)
    }

    @Test
    fun parsesSectionRangeWithWeekday() {
        val result = SmartScheduleParser.parse("周四 第1至2节 高数", today)

        assertNotNull(result)
        assertEquals("高数", result.title)
        assertEquals(today, result.date)
        assertTrue(result.hasExplicitDate)
        assertEquals("08:00", result.startTime)
        assertEquals("09:35", result.endTime)
    }

    @Test
    fun parsesWeekRangeAndSectionWithoutName() {
        val result = SmartScheduleParser.parse("第1到16周 1-2节", today)

        assertNotNull(result)
        assertEquals("补课", result.title)
        assertEquals(SmartScheduleParser.TYPE_MAKEUP, result.type)
        assertEquals(today, result.date)
        assertFalse(result.hasExplicitDate)
        assertEquals("08:00", result.startTime)
        assertEquals("09:35", result.endTime)
    }

    @Test
    fun parsesNjuptBuildingWithMultipleRoomsAndTeachers() {
        val result = SmartScheduleParser.parse(
            "计算机学科楼405、407 宋和平、李博文、研究生 11周 周五6-7节",
            today,
            semesterStartDate = LocalDate(2026, 9, 7)
        )

        assertNotNull(result)
        assertEquals("计算机学科楼405、407", result.location)
        assertEquals("宋和平、李博文、研究生", result.teacher)
        assertEquals(SmartScheduleParser.TYPE_MAKEUP, result.type)
        assertEquals("补课", result.title)
        assertEquals(LocalDate(2026, 11, 20), result.date)
        assertEquals("13:45", result.startTime)
        assertEquals("15:20", result.endTime)
    }

    @Test
    fun extractsTeacherSuffixAndCourseName() {
        val result = SmartScheduleParser.parse("周五6-7节 操作系统实验 张三老师", today)

        assertNotNull(result)
        assertEquals("张三", result.teacher)
        assertEquals("操作系统实验", result.title)
        assertEquals(SmartScheduleParser.TYPE_MAKEUP, result.type)
    }

    @Test
    fun extractsSlashSeparatedRooms() {
        val result = SmartScheduleParser.parse("周三3-4节 电子学科楼B201/B202 补课", today)

        assertNotNull(result)
        assertEquals("电子学科楼B201/B202", result.location)
        assertEquals("补课", result.title)
    }

    @Test
    fun computesDateFromWeekAndSemesterStart() {
        val result = SmartScheduleParser.parse(
            "第3周 周三 1到2节 高数",
            today,
            semesterStartDate = LocalDate(2026, 9, 7)
        )

        assertNotNull(result)
        assertEquals(LocalDate(2026, 9, 23), result.date)
        assertTrue(result.hasExplicitDate)
    }

    @Test
    fun computesDateFromWeekRangeUsingStartWeek() {
        val result = SmartScheduleParser.parse(
            "第10周到第12周 周四 第3到4节 操作系统实验",
            today,
            semesterStartDate = LocalDate(2026, 9, 7)
        )

        assertNotNull(result)
        assertEquals(LocalDate(2026, 11, 12), result.date)
        assertEquals("09:50", result.startTime)
        assertEquals("11:25", result.endTime)
        assertEquals("操作系统实验", result.title)
    }

    @Test
    fun computesDateFromWeekWithCurrentWeek() {
        val result = SmartScheduleParser.parse(
            "第10周 周三 1到2节 计网补课",
            today,
            currentWeek = 10
        )

        assertNotNull(result)
        assertEquals(LocalDate(2026, 11, 4), result.date)
        assertTrue(result.hasExplicitDate)
    }

    @Test
    fun parsesChineseNumeralWeekAndSection() {
        val result = SmartScheduleParser.parse(
            "第十周 星期三 第一到二节 高数",
            today,
            semesterStartDate = LocalDate(2026, 9, 7)
        )

        assertNotNull(result)
        assertEquals(LocalDate(2026, 11, 11), result.date)
        assertEquals("08:00", result.startTime)
        assertEquals("09:35", result.endTime)
        assertEquals("高数", result.title)
    }

    @Test
    fun parsesWeekRangeWithTildeAndEmDashConnectors() {
        val result = SmartScheduleParser.parse(
            "第8~10周 星期五 第1——2节 补课",
            today,
            semesterStartDate = LocalDate(2026, 9, 7)
        )

        assertNotNull(result)
        assertEquals(LocalDate(2026, 10, 30), result.date)
        assertEquals("08:00", result.startTime)
        assertEquals("09:35", result.endTime)
        assertEquals("补课", result.title)
    }

    @Test
    fun explicitClockTimeTakesPrecedenceOverSectionMapping() {
        val result = SmartScheduleParser.parse("第3到4节 14:00-15:00 补课", today)

        assertNotNull(result)
        assertEquals("14:00", result.startTime)
        assertEquals("15:00", result.endTime)
        assertEquals("补课", result.title)
    }

    @Test
    fun keepsColloquialAfternoonTwoPeriodsIntact() {
        val result = SmartScheduleParser.parse("明天下午两节高数", today)

        assertNotNull(result)
        assertEquals("高数", result.title)
        assertEquals(LocalDate(2026, 11, 6), result.date)
        assertEquals("13:45", result.startTime)
        assertEquals("15:20", result.endTime)
    }

    @Test
    fun weekWithoutWeekdayDoesNotChangeDateButIsRemovedFromTitle() {
        val result = SmartScheduleParser.parse("第5周 3-4节 高数", today)

        assertNotNull(result)
        assertEquals("高数", result.title)
        assertEquals(today, result.date)
        assertFalse(result.hasExplicitDate)
        assertEquals("09:50", result.startTime)
        assertEquals("11:25", result.endTime)
    }

    @Test
    fun mapsNjuptStandardSections6Through12AndRejectsSection13() {
        val sec67 = SmartScheduleParser.parse("明天第6-7节高数补课", today)
        assertNotNull(sec67)
        assertEquals("13:45", sec67.startTime)
        assertEquals("15:20", sec67.endTime)

        val sec89 = SmartScheduleParser.parse("明天第8-9节线代补课", today)
        assertNotNull(sec89)
        assertEquals("15:35", sec89.startTime)
        assertEquals("17:10", sec89.endTime)

        val sec1011 = SmartScheduleParser.parse("明天10-11节计算机图形学调课", today)
        assertNotNull(sec1011)
        assertEquals("18:30", sec1011.startTime)
        assertEquals("20:10", sec1011.endTime)

        val sec12 = SmartScheduleParser.parse("明天第12节实验补课", today)
        assertNotNull(sec12)
        assertEquals("20:20", sec12.startTime)
        assertEquals("21:05", sec12.endTime)

        val sec13 = SmartScheduleParser.parse("明天第13节答疑", today)
        assertNotNull(sec13)
        assertNull(sec13.startTime)
        assertNull(sec13.endTime)
    }

    @Test
    fun returnsNullForBlankInput() {
        assertNull(SmartScheduleParser.parse("   ", today))
    }

    @Test
    fun parsesExamWithLabeledLocationAndSeatNumber() {
        val dec24 = LocalDate(2026, 12, 24)
        val inputs = listOf(
            "12月30日 12:00 到 13:15 地点：计算机学科楼204 座位号：50 C语言阶段考试",
            "12 月 30 日 12:00 到 13:15 地点：计算机学科楼204 座位号：50 C语言阶段考试",
            "12月30日12:00到13:15 地点：计算机学科楼204 座位号：50 C语言阶段考试"
        )
        for (input in inputs) {
            val result = SmartScheduleParser.parse(input, dec24)
            assertNotNull(result, "Expected non-null ParseResult for: $input")
            assertEquals(LocalDate(2026, 12, 30), result.date, "Wrong date for: $input")
            assertEquals("12:00", result.startTime, "Wrong startTime for: $input")
            assertEquals("13:15", result.endTime, "Wrong endTime for: $input")
            assertEquals("C语言阶段考试", result.title, "Wrong title for: $input")
            assertEquals("计算机学科楼204", result.location, "Wrong location for: $input")
            assertEquals("座位号 50", result.detail, "Wrong detail for: $input")
            assertEquals(SmartScheduleParser.TYPE_EXAM, result.type, "Wrong type for: $input")
            assertTrue(result.hasExplicitDate)
        }
    }

    @Test
    fun parsesCrossYearSpacedMonthDayAndExamTypeKeywords() {
        val dec24 = LocalDate(2026, 12, 24)
        val crossYear = SmartScheduleParser.parse(
            "1 月 2 日 09:00-11:00 地点：教2-101 座位号 18 高数期末考试",
            dec24
        )
        assertNotNull(crossYear)
        assertEquals(LocalDate(2027, 1, 2), crossYear.date)
        assertEquals("09:00", crossYear.startTime)
        assertEquals("11:00", crossYear.endTime)
        assertEquals("教2-101", crossYear.location)
        assertEquals("座位号 18", crossYear.detail)
        assertEquals("高数期末考试", crossYear.title)
        assertEquals(SmartScheduleParser.TYPE_EXAM, crossYear.type)

        val quiz = SmartScheduleParser.parse("12月30日 14:00 随堂测验", dec24)
        assertNotNull(quiz)
        assertEquals(SmartScheduleParser.TYPE_EXAM, quiz.type)

        val defense = SmartScheduleParser.parse("12月30日 14:00 毕业答辩", dec24)
        assertNotNull(defense)
        assertEquals(SmartScheduleParser.TYPE_EXAM, defense.type)
    }
}