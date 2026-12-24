package top.zzemy.youke.ui.settings.coursemanagement

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.zzemy.youke.Destination
import top.zzemy.youke.navigation.AddEditCourseChannel
import top.zzemy.youke.navigation.PresetCourseData
import top.zzemy.youke.ui.components.StatusBadge
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.a11y_cancel_selection
import youke.shared.generated.resources.a11y_delete
import youke.shared.generated.resources.a11y_enter_selection_mode
import youke.shared.generated.resources.a11y_exit_selection_mode
import youke.shared.generated.resources.action_add
import youke.shared.generated.resources.action_deselect_all
import youke.shared.generated.resources.action_select_all
import youke.shared.generated.resources.add_24px
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.class_24px
import youke.shared.generated.resources.close_24px
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.done_all_24px
import youke.shared.generated.resources.item_course_management
import youke.shared.generated.resources.menu_open_24px
import youke.shared.generated.resources.text_no_unique_courses_hint
import youke.shared.generated.resources.title_selected_items_count

/**
 * 一级页面：展示所有不重复的课程名称列表 (Master View)。
 * 现使用两列网格 (LazyVerticalGrid)。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseNameListScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: CourseNameListViewModel = koinViewModel()
) {
    val uniqueCourseNames by viewModel.uniqueCourseNames.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var isSelectionMode by remember { mutableStateOf(false) }
    val selectedCourseNames = remember { mutableStateListOf<String>() }

    val exitSelectionMode: () -> Unit = {
        isSelectionMode = false
        selectedCourseNames.clear()
    }

    val openAddCourse: () -> Unit = {
        coroutineScope.launch {
            val defaultPresetData = PresetCourseData(
                startSection = 1,
                endSection = 2
            )
            AddEditCourseChannel.sendEvent(defaultPresetData)
            onNavigate(Destination.AddEditCourse(courseId = null))
        }
    }

    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isSelectionMode) {
                            stringResource(Res.string.title_selected_items_count, selectedCourseNames.size)
                        } else {
                            stringResource(Res.string.item_course_management)
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (isSelectionMode) {
                                exitSelectionMode()
                            } else {
                                onBack()
                            }
                        }
                    ) {
                        val icon = if (isSelectionMode) vectorResource(Res.drawable.close_24px) else vectorResource(Res.drawable.arrow_back_24px)
                        val description = if (isSelectionMode) {
                            stringResource(Res.string.a11y_cancel_selection)
                        } else {
                            stringResource(Res.string.a11y_back)
                        }
                        Icon(icon, contentDescription = description)
                    }
                },
                actions = {
                    val totalCount = uniqueCourseNames.size
                    val selectedCount = selectedCourseNames.size
                    val isAllSelected = totalCount > 0 && selectedCount == totalCount

                    if (isSelectionMode) {
                        IconButton(
                            onClick = {
                                if (isAllSelected) {
                                    selectedCourseNames.clear()
                                } else {
                                    selectedCourseNames.clear()
                                    selectedCourseNames.addAll(uniqueCourseNames.map { it.name })
                                }
                            },
                            enabled = totalCount > 0
                        ) {
                            val selectAllStringRes = if (isAllSelected) Res.string.action_deselect_all else Res.string.action_select_all
                            Icon(vectorResource(Res.drawable.done_all_24px), contentDescription = stringResource(selectAllStringRes))
                        }

                        IconButton(
                            onClick = {
                                if (selectedCourseNames.isNotEmpty()) {
                                    coroutineScope.launch {
                                        viewModel.deleteSelectedCourses(selectedCourseNames)
                                        exitSelectionMode()
                                    }
                                }
                            },
                            enabled = selectedCourseNames.isNotEmpty()
                        ) {
                            Icon(
                                vectorResource(Res.drawable.delete_24px),
                                contentDescription = stringResource(Res.string.a11y_delete),
                                tint = if (selectedCourseNames.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            if (isSelectionMode) {
                                exitSelectionMode()
                            } else {
                                isSelectionMode = true
                            }
                        },
                        enabled = uniqueCourseNames.isNotEmpty() || isSelectionMode
                    ) {
                        val descriptionRes = if (isSelectionMode) {
                            Res.string.a11y_exit_selection_mode
                        } else {
                            Res.string.a11y_enter_selection_mode
                        }
                        Icon(vectorResource(Res.drawable.menu_open_24px), contentDescription = stringResource(descriptionRes))
                    }
                }
            )
        },
        floatingActionButton = {
            if (!isSelectionMode) {
                FloatingActionButton(onClick = openAddCourse) {
                    Icon(vectorResource(Res.drawable.add_24px), contentDescription = stringResource(Res.string.action_add))
                }
            }
        }
    ) { paddingValues ->
        if (uniqueCourseNames.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = YouKeSpacing.pageHorizontal),
                contentAlignment = Alignment.Center
            ) {
                StatusPlaceholder(
                    title = stringResource(Res.string.text_no_unique_courses_hint),
                    icon = vectorResource(Res.drawable.class_24px),
                    primaryActionLabel = stringResource(Res.string.action_add),
                    onPrimaryAction = openAddCourse
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(
                    start = YouKeSpacing.pageHorizontal,
                    end = YouKeSpacing.pageHorizontal,
                    top = YouKeSpacing.md,
                    bottom = 88.dp + navBarsBottom
                ),
                horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md),
                verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
            ) {
                items(uniqueCourseNames, key = { it.name }) { item ->
                    val isSelected = item.name in selectedCourseNames

                    CourseNameCard(
                        name = item.name,
                        instanceCount = item.count,
                        isSelected = isSelected,
                        onCourseClick = { clickedName ->
                            if (isSelectionMode) {
                                if (selectedCourseNames.contains(clickedName)) {
                                    selectedCourseNames.remove(clickedName)
                                } else {
                                    selectedCourseNames.add(clickedName)
                                }
                            } else {
                                onNavigate(Destination.CourseManagementDetail(courseName = clickedName))
                            }
                        },
                        onCourseLongClick = { clickedName ->
                            if (!isSelectionMode) {
                                isSelectionMode = true
                                selectedCourseNames.add(clickedName)
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * 课程名称卡片 Composable
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CourseNameCard(
    name: String,
    instanceCount: Int,
    isSelected: Boolean,
    onCourseClick: (String) -> Unit,
    onCourseLongClick: (String) -> Unit
) {
    val cardShape = RoundedCornerShape(YouKeRadius.card)

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = if (isSelected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 104.dp)
            .clip(cardShape)
            .combinedClickable(
                onClick = { onCourseClick(name) },
                onLongClick = { onCourseLongClick(name) }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(YouKeSpacing.cardCompactPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 36.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Start
                )
            }

            StatusBadge(
                text = instanceCount.toString(),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }
}