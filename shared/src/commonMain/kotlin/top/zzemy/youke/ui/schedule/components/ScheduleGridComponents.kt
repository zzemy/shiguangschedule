package top.zzemy.youke.ui.schedule.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.StackClusterOrder
import top.zzemy.youke.ui.schedule.model.MergedCourseBlock
import top.zzemy.youke.ui.schedule.util.CourseMergeUtils
import top.zzemy.youke.ui.schedule.util.StackOrderUtils
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * 课表项统一调度接口
 */
interface ISingleSchedulable {
    val columnIndex: Int
    val subColumnIndex: Int
    val subColumnCount: Int
    val startSection: Float
    val endSection: Float
    val courseWrapper: CourseWithWeeks
    val parentBlock: MergedCourseBlock

    /** 堆叠层级：0 为最上层；非堆叠固定为 0。 */
    val stackRank: Int get() = 0

    /** 当前格子内的课程数量；非堆叠固定为 1。 */
    val stackCount: Int get() = 1

    /** 本周真正生效且互相冲突的课程数；用于 +N 角标，非本周课程不计入。 */
    val conflictCount: Int get() = stackCount

    /** 是否绘制“堆叠格”角标（仅最上层且数量大于 1）。 */
    val isStackTop: Boolean get() = false

    /** 当前堆叠格的稳定 key；非堆叠为空字符串。 */
    val stackClusterKey: String get() = ""
}

/**
 * 核心设计：移动意图（Move Intent）
 */
data class CourseMoveIntent(
    val parentBlock: MergedCourseBlock,     // 原始被拖拽的块
    val initialDay: Int,                   // 拖拽前是周几 (1..7)
    val initialStartSection: Float,        // 拖拽前的起始节次/时间
    val duration: Float                    // 课程跨越的时间/节次长度 (end - start)
)

/**
 * 1. 数据收拢：外部向课表传递的纯展示数据与基础配置
 */
@Immutable
data class ScheduleGridViewState(
    val dates: List<String>,
    val currentYear: String,
    val currentWeek: String? = null,
    val timeSlots: List<TimeSlot>,
    val mergedCourses: List<MergedCourseBlock>,
    val showWeekends: Boolean,
    val todayIndex: Int,
    val firstDayOfWeek: Int,
    val currentSectionIndex: Int = -1
)

/**
 * 2. 动作收拢：外部业务逻辑响应的交互回调接口
 */
interface ScheduleGridActions {
    fun onCourseBlockClicked(block: MergedCourseBlock)
    fun onGridCellClicked(day: Int, section: Int)
    fun onTimeSlotClicked()
    fun onHoldStateChanged(isHolding: Boolean) {}
    fun onStackBadgeClicked(block: MergedCourseBlock) {}
    fun onCourseMovedWithinGrid(block: MergedCourseBlock, newDay: Int, newStartSection: Float, newEndSection: Float) {}
    fun onCourseTimeAdjusted(block: MergedCourseBlock, newStart: Float, newEnd: Float) {}
    fun onInitiateFloatingMode(block: MergedCourseBlock) {}
}

/**
 * 3. 运行状态收拢：课表内部手势运行时的临时状态管理类
 */
@Stable
class ScheduleGridState(
    val gridScrollState: ScrollState
) {
    var expandedItem by mutableStateOf<ISingleSchedulable?>(null)

    var activeMoveIntent by mutableStateOf<CourseMoveIntent?>(null)
    var bodyDragOffsetX by mutableStateOf(0f)
    var bodyDragOffsetY by mutableStateOf(0f)

    var isTopHandleDragging by mutableStateOf(false)
    var isBottomHandleDragging by mutableStateOf(false)

    var topHandleDragOffsetY by mutableStateOf(0f)
    var bottomHandleDragOffsetY by mutableStateOf(0f)

    var gridWidthPx by mutableStateOf(0f)
    var viewportHeightPx by mutableStateOf(0f)

    val isEditingActive: Boolean
        get() = expandedItem != null && (activeMoveIntent != null || isTopHandleDragging || isBottomHandleDragging)

    fun resetAllStates() {
        expandedItem = null
        activeMoveIntent = null
        isTopHandleDragging = false
        isBottomHandleDragging = false
        topHandleDragOffsetY = 0f
        bottomHandleDragOffsetY = 0f
        bodyDragOffsetX = 0f
        bodyDragOffsetY = 0f
    }
}

/**
 * 方便在 Composable 中创建并记住 ScheduleGridState 实例的快捷函数
 */
@Composable
fun rememberScheduleGridState(
    gridScrollState: ScrollState = rememberScrollState()
): ScheduleGridState {
    return remember(gridScrollState) {
        ScheduleGridState(gridScrollState)
    }
}

/**
 * 课表顶部日期/星期标头组件
 */
@Composable
fun DayHeader(
    style: ScheduleGridStyleComposed,
    displayDays: List<String>,
    dates: List<String>,
    currentYear: String,
    currentWeek: String?,
    todayIndex: Int,
    lineColor: Color,
    textColor: Color,
    subTextColor: Color,
    strokeWidthPx: Float
) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(style.dayHeaderHeight)) {
        val shouldShowDate = !style.hideDateUnderDay && maxHeight >= 42.dp

        Row(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .width(style.timeColumnWidth)
                    .fillMaxHeight()
                    .drawBehind {
                        if (!style.hideGridLines) {
                            drawLine(lineColor, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidthPx)
                            drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidthPx)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = currentYear,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = subTextColor,
                        style = TextStyle.Default
                    )

                    if (!currentWeek.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = currentWeek,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Normal,
                            color = subTextColor,
                            style = TextStyle.Default
                        )
                    }
                }
            }

            val displayDaysCount = displayDays.size

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .drawBehind {
                        if (!style.hideGridLines) {
                            val cellWidth = size.width / displayDaysCount
                            for (i in 1..displayDaysCount) {
                                val x = i * cellWidth
                                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = strokeWidthPx)
                            }
                            drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidthPx)
                        }
                    }
            ) {
                displayDays.forEachIndexed { index, day ->
                    val isToday = index == todayIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isToday) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    Color.Transparent
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(vertical = 1.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = day,
                                fontSize = 13.sp,
                                fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Bold,
                                color = if (isToday) MaterialTheme.colorScheme.primary else textColor,
                                maxLines = 1,
                                style = TextStyle(
                                    lineHeight = 15.sp
                                )
                            )

                            if (shouldShowDate && dates.size > index) {
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = dates[index],
                                    fontSize = 10.sp,
                                    color = if (isToday) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                    } else {
                                        subTextColor
                                    },
                                    maxLines = 1,
                                    style = TextStyle(
                                        lineHeight = 12.sp,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 课表左侧时间轴/节次轴组件
 */
@Composable
fun TimeColumn(
    style: ScheduleGridStyleComposed,
    timeSlots: List<TimeSlot>,
    maxGridSections: Int,
    is24HourMode: Boolean,
    onTimeSlotClicked: () -> Unit,
    modifier: Modifier,
    lineColor: Color,
    currentSectionIndex: Int = -1,
    textColor: Color,
    subTextColor: Color,
    strokeWidthPx: Float,
    activeDragHour: Int? = null,
    activeDragMinuteStr: String? = null
) {
    val currentHour = remember {
        try {
            Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour
        } catch (e: Exception) {
            -1
        }
    }

    Column(modifier.width(style.timeColumnWidth)) {
        for (index in 0 until maxGridSections) {
            val isCurrentHourActive = if (is24HourMode) {
                currentHour == index && currentSectionIndex != -1
            } else {
                index + 1 == currentSectionIndex
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(style.sectionHeight)
                    .clickable { onTimeSlotClicked() }
                    .background(if (isCurrentHourActive) MaterialTheme.colorScheme.primaryContainer.copy(0.4f) else Color.Transparent)
                    .drawBehind {
                        if (!style.hideGridLines) {
                            drawLine(lineColor, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidthPx)
                            if (!is24HourMode) {
                                drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidthPx)
                            }
                        }
                    },
                contentAlignment = if (is24HourMode) Alignment.TopCenter else Alignment.Center
            ) {
                val h = maxHeight
                if (is24HourMode && activeDragMinuteStr != null && index == activeDragHour) {
                    Box(
                        modifier = Modifier.matchParentSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ":$activeDragMinuteStr",
                            fontSize = if (h < 32.dp) 11.sp else 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = if (is24HourMode) Arrangement.Top else Arrangement.Center,
                    modifier = Modifier
                        .padding(horizontal = 1.dp)
                        .then(if (is24HourMode) Modifier.offset(y = (-7).dp) else Modifier)
                ) {
                    if (is24HourMode) {
                        val formatHourStr = "${index.toString().padStart(2, '0')}:00"
                        Text(
                            text = formatHourStr,
                            fontSize = if (h < 32.dp) 11.sp else 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isCurrentHourActive) MaterialTheme.colorScheme.primary else textColor
                        )
                    } else {
                        val slot = timeSlots.getOrNull(index)
                        if (slot != null) {
                            Text(
                                text = slot.alias ?: slot.number.toString(),
                                fontSize = if (h < 32.dp) 11.sp else 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isCurrentHourActive) MaterialTheme.colorScheme.primary else textColor,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!style.hideSectionTime) {
                                when {
                                    h >= 52.dp -> {
                                        Spacer(Modifier.height(2.dp))
                                        TimeText(slot.startTime, subTextColor)
                                        TimeText(slot.endTime, subTextColor)
                                    }
                                    h >= 38.dp -> {
                                        Text(text = "${slot.startTime}-${slot.endTime}", fontSize = 8.sp, color = subTextColor, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 课表编辑状态下的拉伸手柄（上下边界调整）
 */
@Composable
fun BoxScope.CourseEditHandles(
    onDragStart: (isTop: Boolean) -> Unit,
    onDragging: (deltaY: Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val handleBoxSize = 32.dp

    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset(x = (-16).dp, y = (-16).dp)
            .size(handleBoxSize)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart(true) },
                    onDragEnd = { onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragging(dragAmount.y)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        EditHandleDot()
    }

    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .offset(x = 16.dp, y = 16.dp)
            .size(handleBoxSize)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart(false) },
                    onDragEnd = { onDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragging(dragAmount.y)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        EditHandleDot()
    }
}

@Composable
private fun EditHandleDot() {
    Box(
        modifier = Modifier
            .size(14.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
    )
}

@Composable
fun TimeText(text: String, color: Color) {
    Text(text = text, fontSize = 10.sp, color = color, style = TextStyle(lineHeight = 1.em))
}

/**
 * 计算扁平化的可调度项列表。
 *
 * @param stackConflictCourses 开启后，冲突簇内的课程不再横向分列，而是全宽重叠绘制。
 * @param stackClusterOrders 每个冲突格独立的堆叠顺序。
 */
fun calculateSingleSchedulables(
    mergedCourses: List<MergedCourseBlock>,
    firstDayOfWeek: Int,
    showWeekends: Boolean,
    stackConflictCourses: Boolean = false,
    stackClusterOrders: List<StackClusterOrder> = emptyList()
): List<ISingleSchedulable> {
    val stackLayouts = if (stackConflictCourses) {
        buildStackLayouts(mergedCourses, stackClusterOrders)
    } else {
        emptyMap()
    }

    val list = mutableListOf<ISingleSchedulable>()
    mergedCourses.forEachIndexed { blockIndex, block ->
        val displayIdx = mapDayToDisplayIndex(block.day, firstDayOfWeek, showWeekends)
        if (displayIdx != -1) {
            val layoutInfo = block.nonActiveRanges.firstOrNull() ?: (0f to 1f)
            block.courses.firstOrNull()?.let { course ->
                val stackLayout = stackLayouts[blockIndex]
                val stackCount = stackLayout?.totalCount ?: 1
                val conflictCount = stackLayout?.conflictCount?.coerceAtLeast(1) ?: 1
                val stackRank = stackLayout?.rank ?: 0
                val isStacked = stackCount > 1
                val stackClusterKey = stackLayout?.clusterKey.orEmpty()
                val effectiveParentBlock = if (stackLayout != null) {
                    block.copy(
                        courses = listOf(course),
                        clusterCourses = stackLayout.groupCourses
                    )
                } else {
                    block.copy(courses = listOf(course))
                }

                list.add(object : ISingleSchedulable {
                    override val columnIndex = displayIdx
                    override val subColumnIndex = stackLayout?.subColumnIndex ?: layoutInfo.first.toInt()
                    override val subColumnCount = stackLayout?.subColumnCount ?: layoutInfo.second.toInt()
                    override val startSection = block.startSection
                    override val endSection = block.endSection
                    override val courseWrapper = course
                    override val parentBlock = effectiveParentBlock
                    override val stackRank = stackRank
                    override val stackCount = stackCount
                    override val conflictCount = conflictCount
                    override val isStackTop = isStacked && stackRank == 0
                    override val stackClusterKey = stackClusterKey
                })
            }
        }
    }
    return list
}

private const val OVERLAP_EPSILON = 0.01f

private data class StackLayout(
    val rank: Int,
    val totalCount: Int,
    val conflictCount: Int,
    val clusterKey: String,
    val subColumnIndex: Int,
    val subColumnCount: Int,
    val groupCourses: List<CourseWithWeeks>
)

private data class StackGroup(
    val ordered: List<IndexedValue<MergedCourseBlock>>,
    val clusterKey: String
)

private fun blocksOverlap(a: MergedCourseBlock, b: MergedCourseBlock): Boolean {
    return CourseMergeUtils.hasSignificantConflict(a, b)
}

private fun overlapSpanForRanking(clique: List<IndexedValue<MergedCourseBlock>>): Float {
    val allHaveMinutes = clique.all { it.value.startMinutes != null && it.value.endMinutes != null }
    return if (allHaveMinutes) {
        val maxStart = clique.maxOf { it.value.startMinutes!! }
        val minEnd = clique.minOf { it.value.endMinutes!! }
        (minEnd - maxStart).coerceAtLeast(0).toFloat()
    } else {
        val maxStart = clique.maxOf { it.value.startSection }
        val minEnd = clique.minOf { it.value.endSection }
        (minEnd - maxStart).coerceAtLeast(0f) * 45f
    }
}

/**
 * 启用冲突堆叠时，按单日内的“两两直接重叠团（clique）”划分堆叠组，避免传递重叠把不交叠的课程串进同一堆叠：
 * 1. 通过扫描线端点集合寻找最大互叠子集（优先成员更多、重叠区间更长、本周生效课程更多者）；
 * 2. 组内按“本周生效优先 + 用户显式顺序 + 原始顺序”决定顶层课程；
 * 3. 若某堆叠组的顶层课程仍与其他组（未堆叠到一起的部分重叠课程）在时间上重叠，再为这些组分配并排子列。
 */
private fun buildStackLayouts(
    mergedCourses: List<MergedCourseBlock>,
    stackClusterOrders: List<StackClusterOrder>
): Map<Int, StackLayout> {
    val result = mutableMapOf<Int, StackLayout>()

    mergedCourses.withIndex()
        .filter { (_, block) -> block.courses.isNotEmpty() }
        .groupBy { (_, block) -> block.day }
        .forEach { (day, dailyBlocks) ->
            val groups = partitionMutualOverlapCliques(day, dailyBlocks, stackClusterOrders)
            val subColumnMap = assignGroupSubColumns(groups)

            groups.forEachIndexed { groupIndex, group ->
                val (subColIdx, subColCount) = subColumnMap[groupIndex] ?: (0 to 1)
                val conflictCount = group.ordered.count { (_, block) -> !block.isVisualDemoted }
                val groupCourses = group.ordered.mapNotNull { (_, block) -> block.courses.firstOrNull() }
                val clusterKey = if (group.ordered.size > 1) group.clusterKey else ""

                group.ordered.forEachIndexed { rank, (blockIndex, _) ->
                    result[blockIndex] = StackLayout(
                        rank = rank,
                        totalCount = group.ordered.size,
                        conflictCount = conflictCount,
                        clusterKey = clusterKey,
                        subColumnIndex = subColIdx,
                        subColumnCount = subColCount,
                        groupCourses = groupCourses
                    )
                }
            }
        }

    return result
}

private fun partitionMutualOverlapCliques(
    day: Int,
    dailyBlocks: List<IndexedValue<MergedCourseBlock>>,
    stackClusterOrders: List<StackClusterOrder>
): List<StackGroup> {
    val remaining = dailyBlocks.toMutableList()
    val groups = mutableListOf<StackGroup>()

    while (remaining.isNotEmpty()) {
        val isolated = remaining.filter { candidate ->
            remaining.none { other ->
                other.index != candidate.index && blocksOverlap(candidate.value, other.value)
            }
        }
        if (isolated.isNotEmpty()) {
            isolated.forEach { item ->
                val id = item.value.courses.firstOrNull()?.course?.id.orEmpty()
                groups.add(
                    StackGroup(
                        ordered = listOf(item),
                        clusterKey = StackOrderUtils.clusterKey(day, listOf(id))
                    )
                )
            }
            remaining.removeAll(isolated.toSet())
            continue
        }

        val allHaveMinutes = remaining.all { it.value.startMinutes != null && it.value.endMinutes != null }
        val candidateCliques = remaining
            .map { anchor ->
                val rawCandidates = if (allHaveMinutes) {
                    val pointMin = anchor.value.startMinutes!!
                    remaining.filter { item ->
                        item.value.startMinutes!! <= pointMin &&
                            item.value.endMinutes!! >= pointMin + CourseMergeUtils.MIN_CONFLICT_OVERLAP_MINUTES
                    }
                } else {
                    val point = anchor.value.startSection
                    remaining.filter { item ->
                        item.value.startSection <= point &&
                            item.value.endSection >= point + CourseMergeUtils.MIN_CONFLICT_OVERLAP_SECTIONS_FALLBACK
                    }
                }
                // 确保候选组内两两皆满足显著冲突阈值，杜绝传递或舍入擦边混入
                rawCandidates.filter { candidate ->
                    rawCandidates.all { other ->
                        other.index == candidate.index || blocksOverlap(candidate.value, other.value)
                    }
                }
            }
            .filter { it.size >= 2 }

        if (candidateCliques.isEmpty()) {
            remaining.forEach { item ->
                val id = item.value.courses.firstOrNull()?.course?.id.orEmpty()
                groups.add(
                    StackGroup(
                        ordered = listOf(item),
                        clusterKey = StackOrderUtils.clusterKey(day, listOf(id))
                    )
                )
            }
            break
        }

        val bestClique = candidateCliques.maxWith(
            compareBy<List<IndexedValue<MergedCourseBlock>>> { it.size }
                .thenBy { clique -> overlapSpanForRanking(clique) }
                .thenBy { clique -> clique.count { !it.value.isVisualDemoted } }
                .thenByDescending { clique -> clique.minOf { it.value.startSection } }
                .thenByDescending { clique -> clique.minOf { it.index } }
        )

        val defaultSorted = bestClique.sortedWith(
            compareBy<IndexedValue<MergedCourseBlock>> { it.value.startSection }
                .thenBy { it.value.nonActiveRanges.firstOrNull()?.first ?: 0f }
                .thenBy { it.index }
        )
        val clusterIds = defaultSorted.mapNotNull { it.value.courses.firstOrNull()?.course?.id }
        val clusterKey = StackOrderUtils.clusterKey(day, clusterIds)
        val ordered = StackOrderUtils.sortByStackOrder(
            items = defaultSorted,
            explicitOrderIds = StackOrderUtils.findClusterOrder(stackClusterOrders, clusterKey),
            idOf = { (_, block) -> block.courses.firstOrNull()?.course?.id.orEmpty() },
            isDemoted = { (_, block) -> block.isVisualDemoted }
        )

        groups.add(StackGroup(ordered = ordered, clusterKey = clusterKey))
        remaining.removeAll(bestClique.toSet())
    }

    return groups
}

private fun assignGroupSubColumns(groups: List<StackGroup>): Map<Int, Pair<Int, Int>> {
    if (groups.isEmpty()) return emptyMap()

    val indexedGroups = groups.withIndex().sortedWith(
        compareBy<IndexedValue<StackGroup>> { it.value.ordered.first().value.startSection }
            .thenByDescending {
                val top = it.value.ordered.first().value
                top.endSection - top.startSection
            }
            .thenBy { it.index }
    )

    val components = mutableListOf<MutableList<IndexedValue<StackGroup>>>()
    for (entry in indexedGroups) {
        val topBlock = entry.value.ordered.first().value
        val targetComponent = components.find { component ->
            component.any { existing ->
                blocksOverlap(topBlock, existing.value.ordered.first().value)
            }
        }
        if (targetComponent != null) {
            targetComponent.add(entry)
        } else {
            components.add(mutableListOf(entry))
        }
    }

    val result = mutableMapOf<Int, Pair<Int, Int>>()
    for (component in components) {
        val columnEnds = mutableListOf<Float>()
        val assignedColumns = mutableMapOf<Int, Int>()

        for (entry in component) {
            val topBlock = entry.value.ordered.first().value
            var colIdx = -1
            for (i in columnEnds.indices) {
                if (columnEnds[i] <= topBlock.startSection + OVERLAP_EPSILON) {
                    colIdx = i
                    columnEnds[i] = topBlock.endSection
                    break
                }
            }
            if (colIdx == -1) {
                columnEnds.add(topBlock.endSection)
                colIdx = columnEnds.size - 1
            }
            assignedColumns[entry.index] = colIdx
        }

        val totalColumns = columnEnds.size.coerceAtLeast(1)
        for (entry in component) {
            result[entry.index] = (assignedColumns[entry.index] ?: 0) to totalColumns
        }
    }
    return result
}

fun rearrangeDays(originalDays: List<String>, firstDayOfWeek: Int): List<String> {
    val startIndex = (firstDayOfWeek - 1).coerceIn(0, 6)
    return originalDays.subList(startIndex, originalDays.size) + originalDays.subList(0, startIndex)
}

fun mapDayToDisplayIndex(courseDay: Int, firstDayOfWeek: Int, showWeekends: Boolean): Int {
    val idx = (courseDay - firstDayOfWeek + 7) % 7
    return if (idx >= if (showWeekends) 7 else 5) -1 else idx
}

fun mapDisplayIndexToDay(idx: Int, firstDayOfWeek: Int): Int = (firstDayOfWeek - 1 + idx) % 7 + 1