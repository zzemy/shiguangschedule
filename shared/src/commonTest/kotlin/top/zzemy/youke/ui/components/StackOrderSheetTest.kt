package top.zzemy.youke.ui.components

import androidx.compose.ui.graphics.Color
import top.zzemy.youke.data.db.main.Course
import kotlin.test.Test
import kotlin.test.assertEquals

class StackOrderSheetTest {

    @Test
    fun courseToStackOrderEntryPreservesCourseIdAndFormatsSectionTime() {
        val course = Course(
            id = "course-123",
            courseTableId = "table-1",
            name = "编译原理",
            teacher = "张老师",
            position = "教2-301",
            day = 2,
            startSection = 3,
            endSection = 4,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 1
        )

        val entry = course.toStackOrderEntry(
            dayText = "周二",
            sectionSuffix = "节",
            color = Color.Blue
        )

        assertEquals("course-123", entry.id)
        assertEquals("course-123", entry.courseId)
        assertEquals("编译原理", entry.title)
        assertEquals("周二 · 3-4节", entry.subtitle)
        assertEquals(Color.Blue, entry.color)
    }

    @Test
    fun customTimeEntryUsesCustomStartAndEndTime() {
        val pseudoCourse = Course(
            id = "event-99",
            courseTableId = "table-1",
            name = "[补课] Python 实验课",
            teacher = "",
            position = "实验楼",
            day = 4,
            startSection = null,
            endSection = null,
            isCustomTime = true,
            customStartTime = "18:30",
            customEndTime = "20:05",
            colorInt = 2
        )

        val entry = pseudoCourse.toStackOrderEntry(
            dayText = "周四",
            sectionSuffix = "节",
            color = Color.Red
        )

        assertEquals("event-99", entry.id)
        assertEquals("event-99", entry.courseId)
        assertEquals("[补课] Python 实验课", entry.title)
        assertEquals("周四 · 18:30 - 20:05", entry.subtitle)
    }

    @Test
    fun sortEntriesKeepsCourseIdMappingAfterReordering() {
        val first = StackOrderEntry(
            id = "a",
            title = "课程A",
            subtitle = "周一 · 1-2节",
            color = Color.Red,
            courseId = "course-a"
        )
        val second = StackOrderEntry(
            id = "b",
            title = "课程B",
            subtitle = "周一 · 1-2节",
            color = Color.Green,
            courseId = "course-b"
        )
        val third = StackOrderEntry(
            id = "c",
            title = "课程C",
            subtitle = "周一 · 1-2节",
            color = Color.Blue,
            courseId = "course-c"
        )

        val sorted = sortEntries(
            entries = listOf(first, second, third),
            orderIds = listOf("c", "a")
        )

        assertEquals(listOf("c", "a", "b"), sorted.map { it.id })
        assertEquals(listOf("course-c", "course-a", "course-b"), sorted.map { it.courseId })
    }
}
