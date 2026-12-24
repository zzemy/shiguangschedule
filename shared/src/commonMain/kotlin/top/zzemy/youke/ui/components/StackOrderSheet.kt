package top.zzemy.youke.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import top.zzemy.youke.data.db.main.Course
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.action_done
import youke.shared.generated.resources.desc_stack_order_sheet
import youke.shared.generated.resources.filter_list_24px
import youke.shared.generated.resources.hint_stack_order_drag
import youke.shared.generated.resources.text_no_course
import youke.shared.generated.resources.title_stack_order
import kotlin.math.roundToInt

/**
 * “堆叠显示顺序”列表使用的展示模型。
 *
 * @property id 冲突格排序使用的条目唯一标识
 * @property title 展示标题
 * @property subtitle 展示副标题（星期与时间段）
 * @property color 左侧圆点颜色
 * @property courseId 关联的可编辑课程或日程事件 ID
 */
data class StackOrderEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val color: Color,
    val courseId: String = id
)

/**
 * 单个冲突格的堆叠顺序编辑内容。
 *
 * @param entries 当前冲突格内的课程
 * @param orderIds 该冲突格已保存的顺序；未出现的条目按原始顺序追加
 * @param onOrderChange 拖动结束后回写新的格内顺序
 * @param onDismiss 关闭弹窗
 * @param onEntryClick 点击条目主体进入对应课程或事件编辑
 */
@Composable
fun StackOrderSheetContent(
    entries: List<StackOrderEntry>,
    orderIds: List<String>,
    onOrderChange: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onEntryClick: (StackOrderEntry) -> Unit = {}
) {
    var orderedEntries by remember(entries, orderIds) {
        mutableStateOf(sortEntries(entries, orderIds))
    }

    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(Res.string.title_stack_order),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(Res.string.desc_stack_order_sheet),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (orderedEntries.isEmpty()) {
            Text(
                text = stringResource(Res.string.text_no_course),
                modifier = Modifier.padding(vertical = 32.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            orderedEntries.forEach { entry ->
                key(entry.id) {
                    val isDragging = draggingId == entry.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragging) dragDelta else 0f }
                            .onSizeChanged { rowHeightPx = it.height.toFloat() }
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isDragging) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    Color.Transparent
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // 仅左侧主体区域响应点击，与右侧拖拽手柄隔离手势，避免误触或冲突
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(
                                    enabled = draggingId == null,
                                    role = Role.Button,
                                    onClick = { onEntryClick(entry) }
                                )
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .background(entry.color, CircleShape)
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .pointerInput(entry.id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggingId = entry.id
                                            dragDelta = 0f
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            dragDelta = 0f
                                        },
                                        onDragEnd = {
                                            val from = orderedEntries.indexOfFirst { it.id == entry.id }
                                            if (from >= 0 && rowHeightPx > 0f) {
                                                val to = (from + (dragDelta / rowHeightPx).roundToInt())
                                                    .coerceIn(0, orderedEntries.lastIndex)
                                                if (to != from) {
                                                    val reordered = orderedEntries.toMutableList()
                                                    val moved = reordered.removeAt(from)
                                                    reordered.add(to, moved)
                                                    orderedEntries = reordered
                                                    onOrderChange(reordered.map { it.id })
                                                }
                                            }
                                            draggingId = null
                                            dragDelta = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragDelta += dragAmount.y
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.filter_list_24px),
                                contentDescription = stringResource(Res.string.hint_stack_order_drag),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 16.dp)
        ) {
            Text(stringResource(Res.string.action_done))
        }
    }
}

internal fun Course.toStackOrderEntry(
    dayText: String,
    sectionSuffix: String,
    color: Color
): StackOrderEntry {
    val timeText = if (isCustomTime) {
        "${customStartTime.orEmpty()} - ${customEndTime.orEmpty()}"
    } else {
        "${startSection ?: 0}-${endSection ?: 0}$sectionSuffix"
    }
    return StackOrderEntry(
        id = id,
        title = name,
        subtitle = listOf(dayText, timeText)
            .filter { it.isNotBlank() }
            .joinToString(" · "),
        color = color,
        courseId = id
    )
}

internal fun sortEntries(
    entries: List<StackOrderEntry>,
    orderIds: List<String>
): List<StackOrderEntry> {
    val indexById = orderIds.withIndex().associate { (index, id) -> id to index }
    return entries.sortedWith(
        compareBy<StackOrderEntry> { indexById[it.id] ?: Int.MAX_VALUE }
    )
}