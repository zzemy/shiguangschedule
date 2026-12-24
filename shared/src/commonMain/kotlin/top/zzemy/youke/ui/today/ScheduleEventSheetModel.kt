package top.zzemy.youke.ui.today

import top.zzemy.youke.data.db.main.ScheduleEvent

/**
 * 日程事件底部抽屉的模式：新增或编辑。
 */
internal enum class ScheduleEventSheetMode {
    ADD,
    EDIT
}

/**
 * 控制 [AddScheduleEventBottomSheet] 在新增与编辑两种模式下的标题、可见区块与操作文案。
 */
internal data class ScheduleEventSheetUiConfig(
    val mode: ScheduleEventSheetMode,
    val title: String,
    val showAiInputSection: Boolean,
    val showSmartSuggestion: Boolean,
    val showQuickImportIcs: Boolean,
    val showTypeSelector: Boolean,
    val showTypeBadge: Boolean,
    val typeBadgeLabel: String,
    val showClearDraftAction: Boolean,
    val showCloseButton: Boolean,
    val primaryButtonText: String,
    val showCancelButton: Boolean,
    val showDeleteButton: Boolean
) {
    val isEditing: Boolean get() = mode == ScheduleEventSheetMode.EDIT
}

/**
 * 根据 [initialEvent] 是否存在，解析弹窗在新增模式与编辑模式下的 UI 配置。
 */
internal fun resolveScheduleEventSheetConfig(
    initialEvent: ScheduleEvent?
): ScheduleEventSheetUiConfig {
    if (initialEvent == null) {
        return ScheduleEventSheetUiConfig(
            mode = ScheduleEventSheetMode.ADD,
            title = "添加事项",
            showAiInputSection = true,
            showSmartSuggestion = true,
            showQuickImportIcs = true,
            showTypeSelector = true,
            showTypeBadge = false,
            typeBadgeLabel = "",
            showClearDraftAction = true,
            showCloseButton = false,
            primaryButtonText = "保存事项",
            showCancelButton = false,
            showDeleteButton = false
        )
    }

    val editTitle = when (initialEvent.type) {
        "MAKEUP" -> "编辑补课"
        "EXAM" -> "编辑考试"
        else -> "编辑日程"
    }
    val badgeLabel = when (initialEvent.type) {
        "MAKEUP" -> "补课"
        "EXAM" -> "考试"
        else -> "日程"
    }
    return ScheduleEventSheetUiConfig(
        mode = ScheduleEventSheetMode.EDIT,
        title = editTitle,
        showAiInputSection = false,
        showSmartSuggestion = false,
        showQuickImportIcs = false,
        showTypeSelector = false,
        showTypeBadge = true,
        typeBadgeLabel = badgeLabel,
        showClearDraftAction = false,
        showCloseButton = true,
        primaryButtonText = "保存修改",
        showCancelButton = true,
        showDeleteButton = true
    )
}

/**
 * 将已有 [ScheduleEvent] 转换为表单预填草稿；若事件日期为空白则回退到 [fallbackDate]。
 */
internal fun ScheduleEvent.toDraftState(fallbackDate: String = date): DraftState = DraftState(
    type = type,
    title = title,
    date = date.ifBlank { fallbackDate },
    isAllDay = startTime.isNullOrBlank() && endTime.isNullOrBlank(),
    startTime = startTime.orEmpty(),
    endTime = endTime.orEmpty(),
    location = location.orEmpty(),
    detail = detail.orEmpty(),
    teacher = teacher.orEmpty()
)

/**
 * 根据编辑后的表单草稿构造待保存的 [ScheduleEvent]，保留原事件的 id、courseTableId、type、isCompleted 与 colorInt。
 */
internal fun buildUpdatedScheduleEvent(
    baseEvent: ScheduleEvent,
    draft: DraftState,
    resolvedDate: String
): ScheduleEvent {
    val formStartTime = if (draft.isAllDay) null else draft.startTime.trim().takeIf { it.isNotBlank() }
    val formEndTime = if (draft.isAllDay) null else draft.endTime.trim().takeIf { it.isNotBlank() }
    return baseEvent.copy(
        title = draft.title.trim(),
        type = baseEvent.type,
        date = resolvedDate,
        startTime = formStartTime,
        endTime = formEndTime,
        location = draft.location.trim().takeIf { it.isNotBlank() },
        detail = draft.detail.trim().takeIf { it.isNotBlank() },
        teacher = draft.teacher.trim().takeIf { it.isNotBlank() }
    )
}
