package top.zzemy.youke.ui.today

import top.zzemy.youke.data.db.main.ScheduleEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScheduleEventSheetModelTest {

    @Test
    fun resolveScheduleEventSheetConfig_addModeShowsAiTypeTabsAndAddTitle() {
        val config = resolveScheduleEventSheetConfig(initialEvent = null)

        assertEquals(ScheduleEventSheetMode.ADD, config.mode)
        assertFalse(config.isEditing)
        assertEquals("添加事项", config.title)
        assertTrue(config.showAiInputSection)
        assertTrue(config.showSmartSuggestion)
        assertTrue(config.showQuickImportIcs)
        assertTrue(config.showTypeSelector)
        assertFalse(config.showTypeBadge)
        assertTrue(config.showClearDraftAction)
        assertFalse(config.showCloseButton)
        assertEquals("保存事项", config.primaryButtonText)
        assertFalse(config.showCancelButton)
        assertFalse(config.showDeleteButton)
    }

    @Test
    fun resolveScheduleEventSheetConfig_editModeUsesExplicitTypeTitleAndHidesAddOnlyUi() {
        val makeupConfig = resolveScheduleEventSheetConfig(sampleEvent(type = "MAKEUP"))
        assertEquals(ScheduleEventSheetMode.EDIT, makeupConfig.mode)
        assertTrue(makeupConfig.isEditing)
        assertEquals("编辑补课", makeupConfig.title)
        assertEquals("补课", makeupConfig.typeBadgeLabel)
        assertEditModeCommonFlags(makeupConfig)

        val examConfig = resolveScheduleEventSheetConfig(sampleEvent(type = "EXAM"))
        assertEquals("编辑考试", examConfig.title)
        assertEquals("考试", examConfig.typeBadgeLabel)
        assertEditModeCommonFlags(examConfig)

        val dailyConfig = resolveScheduleEventSheetConfig(sampleEvent(type = "DAILY"))
        assertEquals("编辑日程", dailyConfig.title)
        assertEquals("日程", dailyConfig.typeBadgeLabel)
        assertEditModeCommonFlags(dailyConfig)
    }

    @Test
    fun toDraftState_prefillsAllEventFieldsAccurately() {
        val timedEvent = sampleEvent(
            type = "MAKEUP",
            title = "Python 实验课",
            date = "2026-12-26",
            startTime = "18:30",
            endTime = "20:05",
            location = "实验楼 302",
            detail = "自带笔记本",
            teacher = "李老师"
        )

        val timedDraft = timedEvent.toDraftState()
        assertEquals("MAKEUP", timedDraft.type)
        assertEquals("Python 实验课", timedDraft.title)
        assertEquals("2026-12-26", timedDraft.date)
        assertFalse(timedDraft.isAllDay)
        assertEquals("18:30", timedDraft.startTime)
        assertEquals("20:05", timedDraft.endTime)
        assertEquals("实验楼 302", timedDraft.location)
        assertEquals("自带笔记本", timedDraft.detail)
        assertEquals("李老师", timedDraft.teacher)
        assertEquals("", timedDraft.smartInput)

        val allDayEvent = sampleEvent(
            type = "DAILY",
            date = "",
            startTime = null,
            endTime = null
        )
        val allDayDraft = allDayEvent.toDraftState(fallbackDate = "2026-12-24")
        assertTrue(allDayDraft.isAllDay)
        assertEquals("2026-12-24", allDayDraft.date)
    }

    @Test
    fun buildUpdatedScheduleEvent_preservesIdentityMetadataAndTrimsEditedFields() {
        val original = ScheduleEvent(
            id = "event-1",
            courseTableId = "table-7",
            title = "Python 实验课",
            type = "MAKEUP",
            date = "2026-12-26",
            startTime = "18:30",
            endTime = "20:05",
            location = "实验楼 302",
            detail = "旧备注",
            teacher = "李老师",
            isCompleted = true,
            colorInt = 4
        )
        val editedDraft = DraftState(
            type = "DAILY", // 编辑模式即使外部草稿不同，也不应覆盖原事件类型
            title = "  Python 实验补课  ",
            date = "2026-12-27",
            isAllDay = false,
            startTime = "19:00",
            endTime = "20:30",
            location = "  教三 206  ",
            detail = "   ",
            teacher = "  王老师  "
        )

        val updated = buildUpdatedScheduleEvent(
            baseEvent = original,
            draft = editedDraft,
            resolvedDate = "2026-12-27"
        )

        assertEquals("event-1", updated.id)
        assertEquals("table-7", updated.courseTableId)
        assertEquals("MAKEUP", updated.type)
        assertTrue(updated.isCompleted)
        assertEquals(4, updated.colorInt)
        assertEquals("Python 实验补课", updated.title)
        assertEquals("2026-12-27", updated.date)
        assertEquals("19:00", updated.startTime)
        assertEquals("20:30", updated.endTime)
        assertEquals("教三 206", updated.location)
        assertNull(updated.detail)
        assertEquals("王老师", updated.teacher)
    }

    @Test
    fun buildUpdatedScheduleEvent_clearsTimesWhenSwitchedToAllDay() {
        val original = sampleEvent(
            type = "EXAM",
            startTime = "09:00",
            endTime = "11:00"
        )
        val updated = buildUpdatedScheduleEvent(
            baseEvent = original,
            draft = original.toDraftState().copy(isAllDay = true),
            resolvedDate = original.date
        )

        assertNull(updated.startTime)
        assertNull(updated.endTime)
        assertEquals("EXAM", updated.type)
    }

    private fun assertEditModeCommonFlags(config: ScheduleEventSheetUiConfig) {
        assertFalse(config.showAiInputSection)
        assertFalse(config.showSmartSuggestion)
        assertFalse(config.showQuickImportIcs)
        assertFalse(config.showTypeSelector)
        assertTrue(config.showTypeBadge)
        assertFalse(config.showClearDraftAction)
        assertTrue(config.showCloseButton)
        assertEquals("保存修改", config.primaryButtonText)
        assertTrue(config.showCancelButton)
        assertTrue(config.showDeleteButton)
    }

    private fun sampleEvent(
        type: String,
        title: String = "测试事项",
        date: String = "2026-12-24",
        startTime: String? = "14:00",
        endTime: String? = "15:35",
        location: String? = "教二 101",
        detail: String? = null,
        teacher: String? = null
    ) = ScheduleEvent(
        id = "evt-1",
        courseTableId = "tbl-1",
        title = title,
        type = type,
        date = date,
        startTime = startTime,
        endTime = endTime,
        location = location,
        detail = detail,
        teacher = teacher
    )
}
