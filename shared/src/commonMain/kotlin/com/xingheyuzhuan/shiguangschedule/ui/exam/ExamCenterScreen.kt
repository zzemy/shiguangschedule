package com.xingheyuzhuan.shiguangschedule.ui.exam

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamDiff
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamImportItem
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamMatchState
import com.xingheyuzhuan.shiguangschedule.data.db.main.ScheduleEvent
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel
import shiguangschedule.shared.generated.resources.Res
import shiguangschedule.shared.generated.resources.close_24px
import shiguangschedule.shared.generated.resources.delete_24px
import kotlin.time.Instant

/**
 * 独立「考试」一级页面。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamCenterScreen(
    onBack: () -> Unit = {},
    viewModel: ExamCenterViewModel = koinViewModel()
) {
    val state by viewModel.syncState.collectAsState()
    val savedClassCode by viewModel.njuptExamClassCode.collectAsState()
    val importedExams by viewModel.importedExams.collectAsState()

    var classCode by remember(savedClassCode) {
        mutableStateOf(savedClassCode.ifBlank { ExamCenterViewModel.DEFAULT_NJUPT_CLASS_CODE })
    }
    var selectedIndices by remember(state.exams, state.tableHasClassColumn) {
        mutableStateOf(
            state.exams.mapIndexedNotNull { index, item ->
                when (item.matchState) {
                    ExamMatchState.Matched -> index
                    // 新表无班级列时，未加载课表前不默认勾选全校考试，避免误导入
                    ExamMatchState.Unknown -> index.takeIf { state.tableHasClassColumn }
                    ExamMatchState.Unmatched -> null
                }
            }.toSet()
        )
    }

    LaunchedEffect(Unit) {
        viewModel.checkUpdates()
    }

    LaunchedEffect(savedClassCode) {
        if (classCode.isBlank()) {
            classCode = savedClassCode.ifBlank { ExamCenterViewModel.DEFAULT_NJUPT_CLASS_CODE }
        }
    }

    val matchedCount = remember(state.exams) {
        state.exams.count { it.matchState == ExamMatchState.Matched }
    }
    // 新表无班级列且课表已加载时，强制只显示课表匹配的课程
    val forceOnlyMyCourses = !state.tableHasClassColumn && state.myCoursesLoaded
    val effectiveOnlyMyCourses = forceOnlyMyCourses || (state.myCoursesLoaded && state.showOnlyMyCourses)
    val visibleIndexedExams = remember(state.exams, effectiveOnlyMyCourses) {
        state.exams.mapIndexed { index, item -> index to item }
            .filter { (_, item) ->
                !effectiveOnlyMyCourses || item.matchState == ExamMatchState.Matched
            }
    }
    val selectedVisibleIndices = remember(visibleIndexedExams, selectedIndices) {
        visibleIndexedExams.mapNotNull { (index, _) ->
            index.takeIf { it in selectedIndices }
        }
    }
    val visibleIndices = remember(visibleIndexedExams) {
        visibleIndexedExams.map { it.first }
    }
    val allVisibleSelected = visibleIndexedExams.isNotEmpty() &&
        selectedVisibleIndices.size == visibleIndexedExams.size

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "考试",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors()
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(
                top = 12.dp,
                bottom = 88.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "sync_card") {
                ExamSyncCard(
                    classCode = classCode,
                    onClassCodeChange = { newValue ->
                        classCode = newValue.uppercase().filterNot { it.isWhitespace() }
                    },
                    onSync = { viewModel.syncExams(classCode) },
                    isQuerying = state.isQuerying,
                    source = state.source,
                    lastCheckedAt = state.lastCheckedAt,
                    diff = state.diff
                )
            }

            if (state.isQuerying) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(36.dp),
                                strokeWidth = 3.dp
                            )
                            Text(
                                text = "正在获取考试安排…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            } else if (state.errorMessage != null) {
                item(key = "error") {
                    ExamSyncErrorCard(
                        message = state.errorMessage!!,
                        onRetry = { viewModel.syncExams(classCode) }
                    )
                }
            } else if (state.exams.isNotEmpty() && !state.tableHasClassColumn && !state.myCoursesLoaded) {
                item(key = "empty_new_table_no_courses") {
                    EmptyNewTableNoCoursesCard()
                }
            } else if (state.exams.isNotEmpty()) {
                item(key = "filter_row") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!state.tableHasClassColumn) {
                            Text(
                                text = "新表按你的课表筛选，同一课程可能有多个考场，以教务系统个人考试查询为准",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = effectiveOnlyMyCourses,
                                onClick = { viewModel.setShowOnlyMyCourses(true) },
                                label = { Text("只看我的课") }
                            )
                            if (!forceOnlyMyCourses) {
                                FilterChip(
                                    selected = !effectiveOnlyMyCourses,
                                    onClick = { viewModel.setShowOnlyMyCourses(false) },
                                    label = { Text("全部") }
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "课表匹配 $matchedCount 门",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!state.myCoursesLoaded) {
                            Text(
                                text = "当前课表暂无课程，展示本班全部考试",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }

                if (visibleIndexedExams.isEmpty()) {
                    item(key = "empty_filter") {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val emptyFilterText = if (state.tableHasClassColumn) {
                                "当前课表中没有匹配的考试，可切换「全部」查看本班所有 ${state.exams.size} 门考试"
                            } else {
                                "当前课表中没有匹配的考试，请确认课表课程名称是否与教务处一致，或以教务系统个人考试查询为准"
                            }
                            Text(
                                text = emptyFilterText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    item(key = "result_header") {
                        val sectionTitle = if (effectiveOnlyMyCourses) {
                            "我的课表考试 ${visibleIndexedExams.size} 门"
                        } else {
                            "共找到 ${state.exams.size} 门考试"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sectionTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "已选择 ${selectedVisibleIndices.size} 项",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            TextButton(
                                onClick = {
                                    val targetSet = visibleIndices.toSet()
                                    selectedIndices = if (allVisibleSelected) {
                                        selectedIndices - targetSet
                                    } else {
                                        selectedIndices + targetSet
                                    }
                                }
                            ) {
                                Text(if (allVisibleSelected) "取消全选" else "全选")
                            }
                        }
                    }

                    items(
                        items = visibleIndexedExams,
                        key = { (index, item) -> "${index}_${item.courseName}_${item.date}_${item.startTime.orEmpty()}" }
                    ) { (index, exam) ->
                        ExamSyncResultCard(
                            exam = exam,
                            selected = index in selectedIndices,
                            onToggle = { checked ->
                                selectedIndices = if (checked) {
                                    selectedIndices + index
                                } else {
                                    selectedIndices - index
                                }
                            }
                        )
                    }
                }

                item(key = "import_action") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.importExamEvents(
                                    selectedVisibleIndices.map { state.exams[it] }
                                )
                            },
                            enabled = selectedVisibleIndices.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text(
                                text = "导入选中的 ${selectedVisibleIndices.size} 门考试",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        state.importMessage?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (state.hasQueried) {
                item(key = "empty_queried") {
                    if (!state.tableHasClassColumn && !state.myCoursesLoaded) {
                        EmptyNewTableNoCoursesCard()
                    } else {
                        ExamSyncErrorCard(
                            message = "未查询到该班级的考试安排",
                            onRetry = { viewModel.syncExams(classCode) }
                        )
                    }
                }
            }

            item(key = "imported_divider") {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }

            item(key = "imported_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "已导入的考试",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${importedExams.size} 场",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            if (importedExams.isEmpty()) {
                item(key = "imported_empty") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "暂无已导入的考试，可在上方输入班级代码同步并导入。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = importedExams,
                    key = { it.id }
                ) { event ->
                    ImportedExamCard(
                        event = event,
                        onDelete = { viewModel.deleteExamEvent(event) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExamSyncCard(
    classCode: String,
    onClassCodeChange: (String) -> Unit,
    onSync: () -> Unit,
    isQuerying: Boolean,
    source: String,
    lastCheckedAt: Long?,
    diff: ExamDiff?
) {
    val sourceLabel = source.ifBlank { "教务处" }
    val checkedLabel = lastCheckedAt?.let(::formatExamCheckedTime) ?: "尚未检查"

    OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "南邮考试同步",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "数据来源：$sourceLabel · 上次检查：$checkedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedTextField(
                value = classCode,
                onValueChange = onClassCodeChange,
                label = { Text("班级代码") },
                placeholder = { Text(ExamCenterViewModel.DEFAULT_NJUPT_CLASS_CODE) },
                trailingIcon = {
                    if (classCode.isNotEmpty()) {
                        IconButton(onClick = { onClassCodeChange("") }) {
                            Icon(
                                painter = painterResource(Res.drawable.close_24px),
                                contentDescription = "清除班级代码",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                supportingText = { Text("旧表按班级筛选；新表按你的课表筛选") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (!isQuerying) onSync()
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = onSync,
                enabled = !isQuerying,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (isQuerying) "同步中…" else "同步考试",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            diff?.takeIf { it.hasChanges }?.let { validDiff ->
                ExamDiffSummaryCard(diff = validDiff)
            }
        }
    }
}

@Composable
private fun ExamDiffSummaryCard(diff: ExamDiff) {
    val changeLines = buildList {
        diff.added.forEach { add("新增：${it.courseName}") }
        diff.updated.forEach { (newItem, _) -> add("变更：${newItem.courseName}") }
        diff.removed.forEach { add("取消：${it.courseName}") }
    }
    val displayLines = if (changeLines.size <= 5) {
        changeLines
    } else {
        changeLines.take(4) + "…等共 ${changeLines.size} 门课程"
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "检测到 ${diff.added.size} 场新增、${diff.updated.size} 场变更、${diff.removed.size} 场取消",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            displayLines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExamSyncResultCard(
    exam: ExamImportItem,
    selected: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    var roomsExpanded by remember(exam) { mutableStateOf(false) }
    val hasMergedRooms = exam.note?.startsWith("全部考场：") == true

    OutlinedCard(
        onClick = { onToggle(!selected) },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = selected,
                onCheckedChange = onToggle
            )
            Spacer(modifier = Modifier.width(4.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = exam.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (exam.matchState == ExamMatchState.Unmatched) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "未在课表",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = exam.scheduleLine(),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
                exam.locationLine()?.let { locationText ->
                    Row(
                        modifier = if (hasMergedRooms) {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { roomsExpanded = !roomsExpanded }
                                .padding(vertical = 1.dp)
                        } else {
                            Modifier
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "教室：$locationText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (hasMergedRooms) {
                            Text(
                                text = if (roomsExpanded) "收起" else "展开",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                exam.teacher?.takeIf { it.isNotBlank() }?.let { teacher ->
                    Text(
                        text = "教师：$teacher",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                exam.metaLine()?.let { metaText ->
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                exam.note?.takeIf { it.isNotBlank() }?.let { note ->
                    // 合并多考场时默认收起详情，点开教室行或详情行可查看去重后的全部教室
                    val showDetail = !hasMergedRooms || roomsExpanded
                    if (showDetail) {
                        Text(
                            text = note,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasMergedRooms) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            maxLines = if (roomsExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (hasMergedRooms) {
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { roomsExpanded = false }
                                    .padding(vertical = 2.dp)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportedExamCard(
    event: ScheduleEvent,
    onDelete: () -> Unit
) {
    val timeText = when {
        event.startTime.isNullOrBlank() -> event.date
        event.endTime.isNullOrBlank() -> "${event.date} · ${event.startTime}"
        else -> "${event.date} · ${event.startTime} - ${event.endTime}"
    }

    OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
                event.location?.takeIf { it.isNotBlank() }?.let { location ->
                    Text(
                        text = "教室：$location",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(Res.drawable.delete_24px),
                    contentDescription = "删除考试",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyNewTableNoCoursesCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "教务处新表不含班级信息，请先在课表里添加课程后再同步",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "当前课表为空，在「课表」页面添加你的课程后，系统将自动按课表匹配考试。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExamSyncErrorCard(
    message: String,
    onRetry: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(onClick = onRetry) {
                Text("重试")
            }
        }
    }
}

private fun ExamImportItem.scheduleLine(): String {
    val timeRange = when {
        startTime.isNullOrBlank() -> null
        endTime.isNullOrBlank() -> startTime
        else -> "$startTime - $endTime"
    }
    return listOfNotNull(date.takeIf { it.isNotBlank() }, timeRange).joinToString(" · ")
}

private fun ExamImportItem.locationLine(): String? =
    listOfNotNull(campus, location)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { null }

private fun ExamImportItem.metaLine(): String? =
    listOfNotNull(
        students?.let { "人数 $it" },
        college?.trim()?.takeIf { it.isNotEmpty() },
        courseCode?.trim()?.takeIf { it.isNotEmpty() }
    )
        .joinToString(" · ")
        .ifBlank { null }

private fun formatExamCheckedTime(epochMillis: Long): String {
    val localDateTime = Instant.fromEpochMilliseconds(epochMillis)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    val month = localDateTime.month.number.toString().padStart(2, '0')
    val day = localDateTime.day.toString().padStart(2, '0')
    val hour = localDateTime.hour.toString().padStart(2, '0')
    val minute = localDateTime.minute.toString().padStart(2, '0')
    return "${localDateTime.year}-$month-$day $hour:$minute"
}
