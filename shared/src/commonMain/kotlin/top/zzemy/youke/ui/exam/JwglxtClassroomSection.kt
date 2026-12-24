package top.zzemy.youke.ui.exam

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.zzemy.youke.data.api.exam.JwglxtClassroom
import top.zzemy.youke.data.api.exam.JwglxtClassroomQuery
import top.zzemy.youke.data.api.exam.JwglxtClient
import top.zzemy.youke.data.api.exam.JwglxtSchedule
import top.zzemy.youke.data.api.exam.JwglxtScheduleEntry
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.nlp.SmartScheduleParser
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.theme.YouKeElevation
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeStroke
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.vectorResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.arrow_drop_down_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.check_circle_24px
import youke.shared.generated.resources.class_24px
import youke.shared.generated.resources.close_24px
import youke.shared.generated.resources.list_alt_24px
import youke.shared.generated.resources.location_on_24px
import youke.shared.generated.resources.people_alt_24px
import youke.shared.generated.resources.refresh_24px
import youke.shared.generated.resources.school_24px
import youke.shared.generated.resources.search_24px
import youke.shared.generated.resources.star_24px
import youke.shared.generated.resources.star_outline_24px
import youke.shared.generated.resources.sticky_note_2_24px

private const val OPTION_ALL = "全部"

/**
 * 当前大节时段定义。
 */
internal data class CurrentMajorPeriod(
    val periodNumber: Int,
    val startSection: Int,
    val endSection: Int,
    val startTimeText: String,
    val startMinutes: Int,
    val endMinutes: Int
)

/**
 * 空教室页面「现在」小卡的展示状态。
 */
internal data class ClassroomNowStatus(
    val period: CurrentMajorPeriod?,
    val currentCourse: JwglxtScheduleEntry?,
    val hasScheduleData: Boolean
) {
    val periodTitle: String
        get() = if (period != null) {
            val sectionText = if (period.startSection == period.endSection) {
                "第 ${period.startSection} 节"
            } else {
                "${period.startSection}-${period.endSection} 节"
            }
            "第 ${period.periodNumber} 大节（$sectionText · ${period.startTimeText}）"
        } else {
            "当前非上课时段"
        }

    val courseMessage: String?
        get() = when {
            period == null || !hasScheduleData -> null
            currentCourse != null -> {
                val room = currentCourse.classroom?.trim()?.takeIf { it.isNotEmpty() }
                if (room != null) {
                    "你正在上：${currentCourse.courseName}（$room）"
                } else {
                    "你正在上：${currentCourse.courseName}"
                }
            }
            else -> "你现在没课，可以找教室自习"
        }
}

private val MAJOR_PERIOD_SECTION_GROUPS = listOf(
    1..2,
    3..4,
    5..5,
    6..7,
    8..9,
    10..11,
    12..12
)

private data class ParsedSectionTime(
    val number: Int,
    val startMinutes: Int,
    val endMinutes: Int,
    val startTimeText: String
)

private fun parseSectionMinutes(timeText: String): Int? {
    val parts = timeText.trim().split(':')
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

private fun formatSectionMinutes(minutes: Int): String {
    val h = (minutes / 60).toString().padStart(2, '0')
    val m = (minutes % 60).toString().padStart(2, '0')
    return "$h:$m"
}

private val MAJOR_PERIOD_SLOTS: List<CurrentMajorPeriod> = buildMajorPeriodSlotsFromParsed(
    SmartScheduleParser.SECTION_TIME_RANGES.mapIndexed { index, (startMinutes, endMinutes) ->
        ParsedSectionTime(
            number = index + 1,
            startMinutes = startMinutes,
            endMinutes = endMinutes,
            startTimeText = formatSectionMinutes(startMinutes)
        )
    }
)

private fun buildMajorPeriodSlotsFromParsed(
    sections: List<ParsedSectionTime>
): List<CurrentMajorPeriod> {
    if (sections.isEmpty()) return emptyList()
    val sorted = sections.sortedBy { it.number }
    val byNumber = sorted.associateBy { it.number }
    val result = mutableListOf<CurrentMajorPeriod>()
    var periodNumber = 1

    for (group in MAJOR_PERIOD_SECTION_GROUPS) {
        val matched = group.mapNotNull { byNumber[it] }
        if (matched.isNotEmpty()) {
            val first = matched.first()
            val last = matched.last()
            result += CurrentMajorPeriod(
                periodNumber = periodNumber++,
                startSection = first.number,
                endSection = last.number,
                startTimeText = first.startTimeText,
                startMinutes = first.startMinutes,
                endMinutes = last.endMinutes
            )
        }
    }

    val extraSections = sorted.filter { it.number > 12 }
    for (chunk in extraSections.chunked(2)) {
        val first = chunk.first()
        val last = chunk.last()
        result += CurrentMajorPeriod(
            periodNumber = periodNumber++,
            startSection = first.number,
            endSection = last.number,
            startTimeText = first.startTimeText,
            startMinutes = first.startMinutes,
            endMinutes = last.endMinutes
        )
    }

    return result
}

internal fun resolveMajorPeriodSlots(
    timeSlots: List<TimeSlot> = emptyList()
): List<CurrentMajorPeriod> {
    val parsedLocal = timeSlots.mapNotNull { slot ->
        val start = parseSectionMinutes(slot.startTime) ?: return@mapNotNull null
        val end = parseSectionMinutes(slot.endTime) ?: return@mapNotNull null
        if (slot.number <= 0 || end <= start) return@mapNotNull null
        ParsedSectionTime(
            number = slot.number,
            startMinutes = start,
            endMinutes = end,
            startTimeText = formatSectionMinutes(start)
        )
    }
    return if (parsedLocal.isNotEmpty()) {
        buildMajorPeriodSlotsFromParsed(parsedLocal)
    } else {
        MAJOR_PERIOD_SLOTS
    }
}

/**
 * 根据当天 0 点起算分钟数判断当前所处大节；非上课时段返回 null。
 * 优先使用用户当前本地课表的 [timeSlots]，无本地作息时回退到南邮标准作息。
 */
internal fun resolveCurrentMajorPeriod(
    nowMinutes: Int,
    timeSlots: List<TimeSlot> = emptyList()
): CurrentMajorPeriod? =
    resolveMajorPeriodSlots(timeSlots).firstOrNull { nowMinutes in it.startMinutes..it.endMinutes }

/**
 * 结合个人课表状态生成空教室「现在」小卡的状态。
 */
internal fun resolveClassroomNowStatus(
    nowMinutes: Int,
    todayWeekday: Int,
    currentTeachingWeek: Int?,
    schedule: JwglxtSchedule?,
    timeSlots: List<TimeSlot> = emptyList()
): ClassroomNowStatus {
    val period = resolveCurrentMajorPeriod(nowMinutes, timeSlots)
    val hasScheduleData = schedule != null && currentTeachingWeek != null
    val currentCourse = if (period != null && schedule != null && currentTeachingWeek != null) {
        schedule.entries.firstOrNull { entry ->
            currentTeachingWeek in entry.weeks &&
                entry.weekday == todayWeekday &&
                entry.startSection <= period.endSection &&
                entry.endSection >= period.startSection
        }
    } else {
        null
    }
    return ClassroomNowStatus(
        period = period,
        currentCourse = currentCourse,
        hasScheduleData = hasScheduleData
    )
}

/**
 * 从全量校区场地中聚合教学楼选项（按场地数降序、名称升序）。
 */
internal fun aggregateClassroomBuildings(classrooms: List<JwglxtClassroom>): List<String> =
    classrooms
        .map { it.building.trim() }
        .filter { it.isNotEmpty() }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .map { it.key }

/**
 * 从全量校区场地中聚合场地类别选项（按场地数降序、名称升序）。
 */
internal fun aggregateClassroomCategories(classrooms: List<JwglxtClassroom>): List<String> =
    classrooms
        .map { it.category.trim() }
        .filter { it.isNotEmpty() }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .map { it.key }

/**
 * 未登录教务系统时的空教室引导卡片。
 */
@Composable
internal fun ClassroomLoginGuideCard() {
    StatusPlaceholder(
        icon = vectorResource(Res.drawable.location_on_24px),
        title = "登录后查询空教室与可借用场地",
        message = "请在上方输入学号和密码登录教务系统，登录后可按校区、教学楼、类别与座位数筛选可借用场地。"
    )
}

/**
 * 空教室顶部「现在」状态小卡：展示当前第几大节及本人当前是否有课。
 */
@Composable
internal fun ClassroomNowCard(status: ClassroomNowStatus) {
    val containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    val badgeBg = if (status.period != null) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val badgeTextColor = if (status.period != null) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = YouKeElevation.none),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "现在",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeTextColor
                    )
                }
                Text(
                    text = status.periodTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            status.courseMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (status.currentCourse != null) FontWeight.Medium else FontWeight.Normal,
                    color = if (status.currentCourse != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

/**
 * 空教室顶部小字提示。
 */
@Composable
internal fun ClassroomSourceNoticeText() {
    Text(
        text = "数据来自教务场地库，具体时段是否空闲请以借用申请为准",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * 空教室顶部可折叠筛选卡片：支持校区、教学楼、类别、最少座位数、只看可借用与场地名搜索。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassroomFilterCard(
    query: JwglxtClassroomQuery,
    onlyBorrowable: Boolean,
    onlyFavorites: Boolean,
    buildingOptions: List<String>,
    categoryOptions: List<String>,
    loading: Boolean,
    fetchedAt: Long?,
    updatedAtText: String?,
    onQueryChange: (JwglxtClassroomQuery) -> Unit,
    onOnlyBorrowableChange: (Boolean) -> Unit,
    onOnlyFavoritesChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onResetFilters: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    var minSeatsText by rememberSaveable { mutableStateOf(query.minSeats?.toString().orEmpty()) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(query.minSeats) {
        if (minSeatsText.toIntOrNull() != query.minSeats) {
            minSeatsText = query.minSeats?.toString().orEmpty()
        }
    }

    val campusLabel = JwglxtClient.CAMPUS_OPTIONS
        .firstOrNull { it.first == query.campusId }
        ?.second
        ?: "仙林"
    val statusText = when {
        loading -> "正在查询…"
        fetchedAt != null && updatedAtText != null -> "上次更新：$updatedAtText"
        else -> "尚未查询"
    }
    val hasActiveFilters = !query.building.isNullOrBlank() ||
        !query.categoryId.isNullOrBlank() ||
        (query.minSeats != null && query.minSeats > 0) ||
        !query.keyword.isNullOrBlank() ||
        onlyBorrowable ||
        onlyFavorites

    OutlinedCard(
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "场地筛选",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = campusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !loading
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            painter = painterResource(Res.drawable.refresh_24px),
                            contentDescription = "刷新场地列表",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Icon(
                    painter = painterResource(Res.drawable.arrow_drop_down_24px),
                    contentDescription = if (expanded) "收起筛选" else "展开筛选",
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(20.dp)
                        .rotate(if (expanded) 0f else -90f),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        JwglxtClient.CAMPUS_OPTIONS.forEach { (campusId, label) ->
                            FilterChip(
                                selected = query.campusId == campusId,
                                onClick = {
                                    if (query.campusId != campusId) {
                                        onQueryChange(
                                            query.copy(
                                                campusId = campusId,
                                                building = null,
                                                categoryId = null
                                            )
                                        )
                                    }
                                },
                                label = { Text(label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ClassroomDropdownField(
                            label = "教学楼",
                            selectedValue = query.building,
                            options = buildingOptions,
                            modifier = Modifier.weight(1f),
                            onSelected = { selected ->
                                onQueryChange(query.copy(building = selected))
                            }
                        )
                        ClassroomDropdownField(
                            label = "类别",
                            selectedValue = query.categoryId,
                            options = categoryOptions,
                            modifier = Modifier.weight(1f),
                            onSelected = { selected ->
                                onQueryChange(query.copy(categoryId = selected))
                            }
                        )
                    }

                    OutlinedTextField(
                        value = query.keyword.orEmpty(),
                        onValueChange = { value ->
                            onQueryChange(query.copy(keyword = value.takeIf { it.isNotBlank() } ?: value))
                        },
                        label = { Text("场地名") },
                        placeholder = { Text("搜索场地名（如 教4-518）") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(Res.drawable.search_24px),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = if (!query.keyword.isNullOrEmpty()) {
                            {
                                IconButton(
                                    onClick = { onQueryChange(query.copy(keyword = null)) }
                                ) {
                                    Icon(
                                        painter = painterResource(Res.drawable.close_24px),
                                        contentDescription = "清除搜索",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = minSeatsText,
                        onValueChange = { raw ->
                            val digits = raw.filter(Char::isDigit).take(4)
                            minSeatsText = digits
                            onQueryChange(query.copy(minSeats = digits.toIntOrNull()))
                        },
                        label = { Text("最少座位数") },
                        placeholder = { Text("不限") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOnlyBorrowableChange(!onlyBorrowable) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "只看可借用",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Switch(
                                checked = onlyBorrowable,
                                onCheckedChange = onOnlyBorrowableChange
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOnlyFavoritesChange(!onlyFavorites) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "只看收藏",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Switch(
                                checked = onlyFavorites,
                                onCheckedChange = onOnlyFavoritesChange
                            )
                        }
                    }

                    if (hasActiveFilters) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    minSeatsText = ""
                                    onResetFilters()
                                }
                            ) {
                                Text("重置筛选")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassroomDropdownField(
    label: String,
    selectedValue: String?,
    options: List<String>,
    modifier: Modifier = Modifier,
    onSelected: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val displayText = selectedValue?.takeIf { it.isNotBlank() } ?: OPTION_ALL

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = displayText,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .menuAnchor(
                    type = ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                    enabled = true
                )
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text(OPTION_ALL) },
                onClick = {
                    onSelected(null)
                    expanded = false
                }
            )
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * 结果计数栏：「共 N 个场地，其中 M 个可借用」。
 */
@Composable
internal fun ClassroomResultCountBar(
    totalFiltered: Int,
    borrowableCount: Int
) {
    Text(
        text = "共 $totalFiltered 个场地，其中 $borrowableCount 个可借用",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
    )
}

/**
 * 单个场地/教室列表项卡片。
 */
@Composable
internal fun ClassroomItemCard(
    classroom: JwglxtClassroom,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onClick: () -> Unit
) {
    val subtitle = listOfNotNull(
        classroom.building.takeIf { it.isNotBlank() },
        classroom.category.takeIf { it.isNotBlank() }
    ).joinToString(" · ").ifBlank { "—" }

    val seatsText = classroom.seats?.let { "${it} 座" } ?: "座位数未知"

    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = classroom.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = seatsText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                ClassroomBorrowableBadge(borrowable = classroom.borrowable)
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    painter = painterResource(
                        if (isFavorite) Res.drawable.star_24px else Res.drawable.star_outline_24px
                    ),
                    contentDescription = if (isFavorite) "取消收藏" else "收藏教室",
                    tint = if (isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ClassroomBorrowableBadge(borrowable: Boolean) {
    val containerColor = if (borrowable) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (borrowable) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = if (borrowable) "可借用" else "不可借用",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = contentColor
        )
    }
}

/**
 * 空状态提示卡片。
 */
@Composable
internal fun ClassroomEmptyCard(
    hasCachedData: Boolean,
    onResetFilters: () -> Unit
) {
    StatusPlaceholder(
        icon = vectorResource(Res.drawable.search_24px),
        title = "没有符合条件的场地",
        message = if (hasCachedData) "可尝试放宽校区、教学楼或座位数条件" else null,
        primaryActionLabel = if (hasCachedData) "重置筛选" else null,
        onPrimaryAction = if (hasCachedData) onResetFilters else null
    )
}

/**
 * 点击场地列表行后弹出的底部详情面板。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JwglxtClassroomDetailBottomSheet(
    classroom: JwglxtClassroom,
    onDismissRequest: () -> Unit
) {
    val locationIcon = vectorResource(Res.drawable.location_on_24px)
    val buildingIcon = vectorResource(Res.drawable.class_24px)
    val categoryIcon = vectorResource(Res.drawable.list_alt_24px)
    val campusIcon = vectorResource(Res.drawable.school_24px)
    val seatsIcon = vectorResource(Res.drawable.people_alt_24px)
    val borrowableIcon = vectorResource(Res.drawable.check_circle_24px)
    val schedulableIcon = vectorResource(Res.drawable.calendar_today_24px)
    val remarkIcon = vectorResource(Res.drawable.sticky_note_2_24px)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(topStart = YouKeRadius.sheet, topEnd = YouKeRadius.sheet),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = locationIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = classroom.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                ClassroomBorrowableBadge(borrowable = classroom.borrowable)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            ClassroomDetailRow(
                icon = buildingIcon,
                label = "教学楼",
                value = classroom.building.ifBlank { "—" }
            )
            ClassroomDetailRow(
                icon = categoryIcon,
                label = "类别",
                value = classroom.category.ifBlank { "—" }
            )
            ClassroomDetailRow(
                icon = campusIcon,
                label = "校区",
                value = classroom.campus.ifBlank { "—" }
            )
            ClassroomDetailRow(
                icon = seatsIcon,
                label = "座位数",
                value = classroom.seats?.let { "${it} 座" } ?: "—"
            )
            ClassroomDetailRow(
                icon = borrowableIcon,
                label = "可借用",
                value = if (classroom.borrowable) "是" else "否"
            )
            ClassroomDetailRow(
                icon = schedulableIcon,
                label = "可排课",
                value = if (classroom.schedulable) "是" else "否"
            )
            ClassroomDetailRow(
                icon = remarkIcon,
                label = "备注",
                value = classroom.remark.ifBlank { "无" }
            )
        }
    }
}

@Composable
private fun ClassroomDetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(56.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
