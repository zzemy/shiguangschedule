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
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
 * 教务聚合页顶部分栏。
 */
private enum class JwglxtTab(
    val title: String,
    val planTitle: String,
    val planDescription: String
) {
    EXAM(
        title = "考试",
        planTitle = "",
        planDescription = ""
    ),
    GRADE(
        title = "成绩",
        planTitle = "成绩查询",
        planDescription = "即将上线：支持按学期查看课程成绩、学分与绩点统计，以及出分变动提醒。"
    ),
    SCHEDULE(
        title = "课表",
        planTitle = "课表对比",
        planDescription = "即将上线：支持拉取教务系统个人课表，并与本地课表差异对比、按需同步。"
    ),
    EMPTY_ROOM(
        title = "空教室",
        planTitle = "空教室查询",
        planDescription = "即将上线：支持按校区、日期、节次与教学楼查询当前空闲教室。"
    )
}

/**
 * 独立「教务」一级页面（聚合考试、成绩、课表与空教室）。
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

    var selectedTabIndex by rememberSaveable { mutableStateOf(0) }
    val selectedTab = JwglxtTab.entries.getOrElse(selectedTabIndex) { JwglxtTab.EXAM }

    var classCode by remember(savedClassCode) {
        mutableStateOf(savedClassCode.ifBlank { ExamCenterViewModel.DEFAULT_NJUPT_CLASS_CODE })
    }
    var studentId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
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

    LaunchedEffect(state.jwglxtLoggedIn) {
        if (state.jwglxtLoggedIn) {
            password = ""
        }
    }

    LaunchedEffect(savedClassCode) {
        if (classCode.isBlank()) {
            classCode = savedClassCode.ifBlank { ExamCenterViewModel.DEFAULT_NJUPT_CLASS_CODE }
        }
    }

    val isPersonalMode = state.dataSourceMode == ExamCenterViewModel.DATA_SOURCE_PERSONAL
    val matchedCount = remember(state.exams) {
        state.exams.count { it.matchState == ExamMatchState.Matched }
    }
    // 个人考试数据源下全部为本人考试，不启用课表筛选；公开新表无班级列且课表已加载时强制只看我的课
    val forceOnlyMyCourses = !isPersonalMode && !state.tableHasClassColumn && state.myCoursesLoaded
    val effectiveOnlyMyCourses = !isPersonalMode && (forceOnlyMyCourses || (state.myCoursesLoaded && state.showOnlyMyCourses))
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
                        text = "教务",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors()
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SecondaryTabRow(selectedTabIndex = selectedTabIndex) {
                JwglxtTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(
                    top = 12.dp,
                    bottom = 88.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "jwglxt_card") {
                    JwglxtAccountCard(
                        loggedIn = state.jwglxtLoggedIn,
                        busy = state.jwglxtBusy,
                        errorMessage = state.jwglxtError,
                        studentId = studentId,
                        onStudentIdChange = { studentId = it.filterNot { ch -> ch.isWhitespace() } },
                        password = password,
                        onPasswordChange = { password = it },
                        onLogin = { viewModel.loginJwglxt(studentId, password) },
                        onLogout = {
                            password = ""
                            viewModel.logoutJwglxt()
                        }
                    )
                }

                if (selectedTab == JwglxtTab.EXAM) {
                    item(key = "sync_card") {
                if (state.jwglxtLoggedIn) {
                    PersonalExamSyncCard(
                        onSync = { viewModel.refreshPersonalExams() },
                        isQuerying = state.isQuerying,
                        lastCheckedAt = state.lastCheckedAt,
                        diff = state.diff
                    )
                } else {
                    ExamSyncCard(
                        classCode = classCode,
                        onClassCodeChange = { newValue ->
                            classCode = newValue.uppercase().filterNot { it.isWhitespace() }
                        },
                        onSync = { viewModel.syncExams(classCode) },
                        isQuerying = state.isQuerying,
                        enabled = !state.isQuerying && !state.jwglxtBusy,
                        source = state.source,
                        lastCheckedAt = state.lastCheckedAt,
                        diff = state.diff
                    )
                }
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
                        onRetry = {
                            if (state.jwglxtLoggedIn) {
                                viewModel.refreshPersonalExams()
                            } else {
                                viewModel.syncExams(classCode)
                            }
                        }
                    )
                }
            } else if (state.exams.isNotEmpty() && !isPersonalMode && !state.tableHasClassColumn && !state.myCoursesLoaded) {
                item(key = "empty_new_table_no_courses") {
                    EmptyNewTableNoCoursesCard()
                }
            } else if (state.exams.isNotEmpty()) {
                item(key = "filter_row") {
                    if (isPersonalMode) {
                        Text(
                            text = "数据来源：教务系统 · 个人考试",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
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
                        val sectionTitle = when {
                            isPersonalMode -> "我的个人考试 ${visibleIndexedExams.size} 门"
                            effectiveOnlyMyCourses -> "我的课表考试 ${visibleIndexedExams.size} 门"
                            else -> "共找到 ${state.exams.size} 门考试"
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
                    when {
                        isPersonalMode -> {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "当前学期暂未查询到个人考试安排",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(onClick = { viewModel.refreshPersonalExams() }) {
                                        Text("重新查询")
                                    }
                                }
                            }
                        }
                        !state.tableHasClassColumn && !state.myCoursesLoaded -> EmptyNewTableNoCoursesCard()
                        else -> ExamSyncErrorCard(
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
                } else {
                    item(key = "coming_soon_${selectedTab.name}") {
                        JwglxtComingSoonCard(
                            tabTitle = selectedTab.planTitle,
                            description = selectedTab.planDescription
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JwglxtComingSoonCard(
    tabTitle: String,
    description: String
) {
    OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = tabTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "即将上线",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun JwglxtAccountCard(
    loggedIn: Boolean,
    busy: Boolean,
    errorMessage: String?,
    studentId: String,
    onStudentIdChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit
) {
    OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (loggedIn) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "教务系统",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "已登录 · 个人考试数据源",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(onClick = onLogout) {
                    Text("退出登录")
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "登录教务系统（推荐）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "用学号登录后直接读取你的个人考试与准确考场",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = studentId,
                    onValueChange = onStudentIdChange,
                    label = { Text("学号") },
                    enabled = !busy,
                    trailingIcon = {
                        if (studentId.isNotEmpty() && !busy) {
                            IconButton(onClick = { onStudentIdChange("") }) {
                                Icon(
                                    painter = painterResource(Res.drawable.close_24px),
                                    contentDescription = "清除学号",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    label = { Text("密码") },
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (!busy && studentId.isNotBlank() && password.isNotEmpty()) {
                                onLogin()
                            }
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = onLogin,
                    enabled = !busy && studentId.isNotBlank() && password.isNotEmpty(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "登录中…",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = "登录",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalExamSyncCard(
    onSync: () -> Unit,
    isQuerying: Boolean,
    lastCheckedAt: Long?,
    diff: ExamDiff?
) {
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
                    text = "个人考试同步",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "数据来源：教务系统 · 个人考试 · 上次检查：$checkedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onSync,
                enabled = !isQuerying,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (isQuerying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "同步中…",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "同步我的考试",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            diff?.takeIf { it.hasChanges }?.let { validDiff ->
                ExamDiffSummaryCard(diff = validDiff)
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
    enabled: Boolean,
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
                    text = "公开考试安排 · 公开表（不含个人考场）",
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
                        if (enabled) onSync()
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = onSync,
                enabled = enabled,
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
