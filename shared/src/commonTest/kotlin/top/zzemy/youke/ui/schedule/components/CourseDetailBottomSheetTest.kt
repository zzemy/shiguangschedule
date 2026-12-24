package top.zzemy.youke.ui.schedule.components

import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.navigation.PresetCourseData
import top.zzemy.youke.ui.settings.course.CourseScheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CourseDetailBottomSheetTest {

    @Test
    fun toCourseDetailUIModel_populatesAndTrimsCourseCode() {
        val courseWithCode = CourseWithWeeks(
            course = Course(
                id = "c-1",
                courseTableId = "t-1",
                name = "大学英语",
                teacher = "张老师",
                position = "教2-101",
                day = 1,
                startSection = 1,
                endSection = 2,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 2,
                credit = 3.0f,
                courseCode = "  LX1021F6S  "
            ),
            weeks = listOf(CourseWeek("c-1", 1), CourseWeek("c-1", 2))
        )

        val model = courseWithCode.toCourseDetailUIModel(
            weekDaysFullNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日"),
            sectionSuffix = "节",
            singleLabel = "单周",
            doubleLabel = "双周"
        )

        assertEquals("LX1021F6S", model.courseCode)
        assertEquals("周一", model.dayStr)
        assertEquals("1-2 节", model.timeStr)
        assertEquals("1-2", model.weeksDisplayStr)
    }

    @Test
    fun toCourseDetailUIModel_treatsBlankCourseCodeAsNull() {
        val courseWithoutCode = CourseWithWeeks(
            course = Course(
                id = "c-2",
                courseTableId = "t-1",
                name = "高等数学",
                teacher = "李老师",
                position = "教1-201",
                day = 3,
                startSection = 3,
                endSection = 4,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = 0,
                courseCode = "   "
            ),
            weeks = listOf(CourseWeek("c-2", 1))
        )

        val model = courseWithoutCode.toCourseDetailUIModel(
            weekDaysFullNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日"),
            sectionSuffix = "节",
            singleLabel = "单周",
            doubleLabel = "双周"
        )

        assertNull(model.courseCode)
    }

    @Test
    fun courseSchemeAndPresetCourseData_preserveOptionalCourseCode() {
        val defaultScheme = CourseScheme()
        assertNull(defaultScheme.courseCode)

        val schemeWithCode = CourseScheme(courseCode = "B080101")
        assertEquals("B080101", schemeWithCode.courseCode)

        val defaultPreset = PresetCourseData()
        assertNull(defaultPreset.courseCode)

        val presetWithCode = PresetCourseData(name = "数据结构", courseCode = "B080010")
        assertEquals("B080010", presetWithCode.courseCode)
    }
}
