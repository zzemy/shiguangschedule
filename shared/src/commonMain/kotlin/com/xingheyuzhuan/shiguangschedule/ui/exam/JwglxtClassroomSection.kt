package com.xingheyuzhuan.shiguangschedule.ui.exam

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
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
import com.xingheyuzhuan.shiguangschedule.data.api.exam.JwglxtClassroom
import com.xingheyuzhuan.shiguangschedule.data.api.exam.JwglxtClassroomQuery
import com.xingheyuzhuan.shiguangschedule.data.api.exam.JwglxtClient
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.vectorResource
import shiguangschedule.shared.generated.resources.Res
import shiguangschedule.shared.generated.resources.arrow_drop_down_24px
import shiguangschedule.shared.generated.resources.calendar_today_24px
import shiguangschedule.shared.generated.resources.check_circle_24px
import shiguangschedule.shared.generated.resources.class_24px
import shiguangschedule.shared.generated.resources.close_24px
import shiguangschedule.shared.generated.resources.list_alt_24px
import shiguangschedule.shared.generated.resources.location_on_24px
import shiguangschedule.shared.generated.resources.people_alt_24px
import shiguangschedule.shared.generated.resources.refresh_24px
import shiguangschedule.shared.generated.resources.school_24px
import shiguangschedule.shared.generated.resources.search_24px
import shiguangschedule.shared.generated.resources.sticky_note_2_24px

private const val OPTION_ALL = "全部"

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
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "登录后查询空教室与可借用场地",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "请在上方输入学号和密码登录教务系统，登录后可按校区、教学楼、类别与座位数筛选可借用场地。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
@Composable
internal fun ClassroomFilterCard(
    query: JwglxtClassroomQuery,
    onlyBorrowable: Boolean,
    buildingOptions: List<String>,
    categoryOptions: List<String>,
    loading: Boolean,
    fetchedAt: Long?,
    updatedAtText: String?,
    onQueryChange: (JwglxtClassroomQuery) -> Unit,
    onOnlyBorrowableChange: (Boolean) -> Unit,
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
        onlyBorrowable

    OutlinedCard(
        shape = RoundedCornerShape(16.dp),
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                                label = { Text(label) }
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                            modifier = Modifier.weight(1f)
                        )

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOnlyBorrowableChange(!onlyBorrowable) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
    onClick: () -> Unit
) {
    val subtitle = listOfNotNull(
        classroom.building.takeIf { it.isNotBlank() },
        classroom.category.takeIf { it.isNotBlank() }
    ).joinToString(" · ").ifBlank { "—" }

    val seatsText = classroom.seats?.let { "${it} 座" } ?: "座位数未知"

    OutlinedCard(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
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
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "没有符合条件的场地",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (hasCachedData) {
                TextButton(onClick = onResetFilters) {
                    Text("重置筛选")
                }
            }
        }
    }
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
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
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
