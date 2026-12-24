package top.zzemy.youke.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import top.zzemy.youke.data.model.DualColor
import top.zzemy.youke.ui.schedule.model.MergedCourseBlock
import top.zzemy.youke.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_color_selected
import youke.shared.generated.resources.a11y_edit
import youke.shared.generated.resources.action_double_week
import youke.shared.generated.resources.action_single_week
import youke.shared.generated.resources.award_star_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.check_24px
import youke.shared.generated.resources.class_24px
import youke.shared.generated.resources.edit_24px
import youke.shared.generated.resources.label_course_color
import youke.shared.generated.resources.label_section_range_suffix
import youke.shared.generated.resources.location_on_24px
import youke.shared.generated.resources.palette_24px
import youke.shared.generated.resources.person_24px
import youke.shared.generated.resources.schedule_24px
import youke.shared.generated.resources.sticky_note_2_24px
import youke.shared.generated.resources.week_days_full_names
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 课程详情 UI 数据模型
 */
@Immutable
private data class CourseDetailUIModel(
    val id: String,
    val name: String,
    val teacher: String,
    val position: String,
    val weeksDisplayStr: String,
    val dayStr: String,
    val timeStr: String,
    val credit: Float?,
    val remark: String?,
    val colorInt: Int
)

/**
 * 课程详情底部弹窗组件
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailBottomSheet(
    block: MergedCourseBlock,
    onDismissRequest: () -> Unit,
    onEditClick: (String) -> Unit,
    colorIndex: Int = block.courses.firstOrNull()?.course?.colorInt ?: 0,
    colorPalette: List<DualColor> = emptyList(),
    onColorChange: (courseId: String, colorIndex: Int) -> Unit = { _, _ -> }
) {
    val rawCoursesList = remember(block) {
        block.clusterCourses.ifEmpty { block.courses }
    }
    if (rawCoursesList.isEmpty()) return

    val weekDaysFullNames = stringArrayResource(Res.array.week_days_full_names)
    val sectionSuffix = stringResource(Res.string.label_section_range_suffix)
    val singleLabel = stringResource(Res.string.action_single_week)
    val doubleLabel = stringResource(Res.string.action_double_week)

    val uiModels = remember(block) {
        rawCoursesList.map { wrapper ->
            val course = wrapper.course
            val dayStr = weekDaysFullNames.getOrNull(course.day - 1) ?: ""
            val timeStr = if (course.isCustomTime) {
                "${course.customStartTime} - ${course.customEndTime}"
            } else {
                "${course.startSection ?: 0}-${course.endSection ?: 0} $sectionSuffix"
            }
            CourseDetailUIModel(
                id = course.id,
                name = course.name,
                teacher = course.teacher,
                position = course.position,
                weeksDisplayStr = formatWeeks(wrapper.weeks.map { it.weekNumber }, singleLabel, doubleLabel),
                dayStr = dayStr,
                timeStr = timeStr,
                credit = course.credit,
                remark = course.remark,
                colorInt = course.colorInt
            )
        }
    }

    val initialFirstColor = remember(block) { block.courses.firstOrNull()?.course?.colorInt ?: 0 }
    val localColorOverrides = remember(block) { mutableStateMapOf<String, Int>() }

    val clickedCourseId = block.courses.firstOrNull()?.course?.id
    val initialPageIndex = remember(block) {
        val index = uiModels.indexOfFirst { it.id == clickedCourseId }
        if (index >= 0) index else 0
    }

    val pagerState = key(block) {
        rememberPagerState(
            initialPage = initialPageIndex,
            pageCount = { uiModels.size }
        )
    }

    val density = LocalDensity.current
    val pageHeights = remember(block) { mutableStateMapOf<Int, Dp>() }

    val dynamicHeightModifier = Modifier
        .fillMaxWidth()
        .layout { measurable, constraints ->
            val currentPage = pagerState.currentPage
            val offset = pagerState.currentPageOffsetFraction
            val targetPage = when {
                offset > 0f -> currentPage + 1
                offset < 0f -> currentPage - 1
                else -> currentPage
            }.coerceIn(0, uiModels.size - 1)

            val currentHeight = pageHeights[currentPage]
            val targetHeight = pageHeights[targetPage] ?: currentHeight

            if (currentHeight != null && targetHeight != null) {
                val height = lerp(currentHeight, targetHeight, abs(offset))
                val heightPx = with(density) { height.roundToPx() }
                val placeable = measurable.measure(constraints.copy(minHeight = heightPx, maxHeight = heightPx))
                layout(placeable.width, placeable.height) {
                    placeable.placeRelative(0, 0)
                }
            } else {
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    placeable.placeRelative(0, 0)
                }
            }
        }

    val classIcon = vectorResource(Res.drawable.class_24px)
    val personIcon = vectorResource(Res.drawable.person_24px)
    val locationIcon = vectorResource(Res.drawable.location_on_24px)
    val calendarIcon = vectorResource(Res.drawable.calendar_today_24px)
    val scheduleIcon = vectorResource(Res.drawable.schedule_24px)
    val creditIcon = vectorResource(Res.drawable.award_star_24px)
    val noteIcon = vectorResource(Res.drawable.sticky_note_2_24px)
    val paletteIcon = vectorResource(Res.drawable.palette_24px)
    val checkIcon = vectorResource(Res.drawable.check_24px)
    val editIcon = vectorResource(Res.drawable.edit_24px)
    val editA11yText = stringResource(Res.string.a11y_edit)
    val colorLabelText = stringResource(Res.string.label_course_color)
    val colorSelectedA11yText = stringResource(Res.string.a11y_color_selected)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        ),
        sheetGesturesEnabled = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 36.dp)
        ) {
            Box(modifier = dynamicHeightModifier) {
                HorizontalPager(
                    state = pagerState,
                    key = { page -> uiModels[page].id },
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(unbounded = true)
                            .onGloballyPositioned { coordinates ->
                                val heightDp = with(density) { coordinates.size.height.toDp() }
                                if (pageHeights[page] != heightDp) {
                                    pageHeights[page] = heightDp
                                }
                            }
                    ) {
                        val pageModel = uiModels[page]
                        val selectedColorIndex = localColorOverrides[pageModel.id]
                            ?: if (uiModels.size == 1 && colorIndex != initialFirstColor) {
                                colorIndex
                            } else {
                                pageModel.colorInt
                            }
                        CourseDetailItemContent(
                            model = pageModel,
                            selectedColorIndex = selectedColorIndex,
                            colorPalette = colorPalette,
                            classIcon = classIcon,
                            personIcon = personIcon,
                            locationIcon = locationIcon,
                            calendarIcon = calendarIcon,
                            scheduleIcon = scheduleIcon,
                            creditIcon = creditIcon,
                            noteIcon = noteIcon,
                            paletteIcon = paletteIcon,
                            checkIcon = checkIcon,
                            editIcon = editIcon,
                            editA11yText = editA11yText,
                            colorLabelText = colorLabelText,
                            colorSelectedA11yText = colorSelectedA11yText,
                            onEditClick = onEditClick,
                            onColorSelect = { newIndex ->
                                localColorOverrides[pageModel.id] = newIndex
                                uiModels.filter { it.name == pageModel.name }.forEach { sibling ->
                                    localColorOverrides[sibling.id] = newIndex
                                }
                                onColorChange(pageModel.id, newIndex)
                            }
                        )
                    }
                }
            }
            if (uiModels.size > 1) {
                WormPagerIndicator(
                    pagerState = pagerState,
                    pageCount = uiModels.size,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp, bottom = 0.dp)
                )
            }
        }
    }
}

/**
 * 胶囊拉伸分页指示器组件
 * 支持手指滑动选择和点击跳转
 */
@Composable
private fun WormPagerIndicator(
    pagerState: PagerState,
    pageCount: Int,
    modifier: Modifier = Modifier,
    dotSize: Dp = 6.dp,
    spacing: Dp = 8.dp,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var dragSelectedPage by remember { mutableStateOf<Int?>(null) }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .drawWithContent {
                    drawContent()

                    val dotSizePx = dotSize.toPx()
                    val stepPx = dotSizePx + spacing.toPx()
                    val currentPage = dragSelectedPage ?: pagerState.currentPage
                    val fraction = if (dragSelectedPage != null) 0f else pagerState.currentPageOffsetFraction

                    val startDot = if (fraction >= 0) currentPage else currentPage - 1
                    val progress = if (fraction >= 0) fraction else 1f + fraction

                    val headProgress = (progress * 2f).coerceAtMost(1f)
                    val tailProgress = ((progress - 0.5f) * 2f).coerceAtLeast(0f)

                    val leftX = startDot * stepPx + tailProgress * stepPx
                    val rightX = startDot * stepPx + dotSizePx + headProgress * stepPx

                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(x = leftX, y = (size.height - dotSizePx) / 2f),
                        size = Size(width = (rightX - leftX).coerceAtLeast(dotSizePx), height = dotSizePx),
                        cornerRadius = CornerRadius(dotSizePx / 2f, dotSizePx / 2f)
                    )
                }
                .pointerInput(pageCount) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val stepPx = with(density) { (dotSize + spacing).toPx() }
                        val startPage = (down.position.x / stepPx).roundToInt().coerceIn(0, pageCount - 1)
                        dragSelectedPage = startPage

                        scope.launch {
                            pagerState.scrollToPage(startPage)
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val position = event.changes.firstOrNull()?.position ?: break

                            if (event.changes.firstOrNull()?.pressed != true) {
                                dragSelectedPage = null
                                break
                            }

                            val selectedPage = (position.x / stepPx).roundToInt().coerceIn(0, pageCount - 1)
                            if (selectedPage != dragSelectedPage) {
                                dragSelectedPage = selectedPage
                                scope.launch {
                                    pagerState.scrollToPage(selectedPage)
                                }
                            }
                        }
                    }
                }
        ) {
            repeat(pageCount) { _ ->
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(inactiveColor)
                )
            }
        }
    }
}

/**
 * 课程详情内容组件
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseDetailItemContent(
    model: CourseDetailUIModel,
    selectedColorIndex: Int,
    colorPalette: List<DualColor>,
    classIcon: ImageVector,
    personIcon: ImageVector,
    locationIcon: ImageVector,
    calendarIcon: ImageVector,
    scheduleIcon: ImageVector,
    creditIcon: ImageVector,
    noteIcon: ImageVector,
    paletteIcon: ImageVector,
    checkIcon: ImageVector,
    editIcon: ImageVector,
    editA11yText: String,
    colorLabelText: String,
    colorSelectedA11yText: String,
    onEditClick: (String) -> Unit,
    onColorSelect: (Int) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(classIcon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(model.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            }

            if (model.teacher.isNotBlank()) {
                DetailItem(personIcon, model.teacher)
            }

            if (model.position.isNotBlank()) {
                DetailItem(locationIcon, model.position)
            }

            if (model.weeksDisplayStr.isNotEmpty()) {
                DetailItem(calendarIcon, model.weeksDisplayStr)
            }

            DetailItem(scheduleIcon, model.dayStr) {
                Column {
                    Text(model.dayStr, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(model.timeStr, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                }
            }

            if (model.credit != null && model.credit > 0f) {
                val creditText = if (model.credit % 1f == 0f) {
                    "${model.credit.toInt()}"
                } else {
                    "${model.credit}"
                }
                DetailItem(creditIcon, creditText)
            }

            if (!model.remark.isNullOrBlank()) {
                DetailItem(noteIcon, model.remark)
            }

            if (colorPalette.isNotEmpty()) {
                DetailItem(paletteIcon, colorLabelText) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = colorLabelText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            colorPalette.forEachIndexed { index, dualColor ->
                                val swatchColor = if (isDark) dualColor.dark else dualColor.light
                                val isSelected = selectedColorIndex == index
                                val checkTint = if (swatchColor.luminance() < 0.45f) {
                                    Color.White
                                } else {
                                    Color.Black
                                }

                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(
                                                    width = 2.5.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = CircleShape
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable { onColorSelect(index) }
                                        .padding(if (isSelected) 3.dp else 1.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            shape = CircleShape
                                        )
                                        .semantics {
                                            if (isSelected) {
                                                contentDescription = colorSelectedA11yText
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = checkIcon,
                                            contentDescription = null,
                                            tint = checkTint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FilledIconButton(
            onClick = { onEditClick(model.id) },
            modifier = Modifier.align(Alignment.TopEnd).size(40.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        ) {
            Icon(editIcon, contentDescription = editA11yText, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * 详情项组件（带图标和文本）
 */
@Composable
private fun DetailItem(icon: ImageVector, text: String) {
    DetailItem(icon = icon, firstLineText = text) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * 详情项组件（带图标和自定义内容）
 */
@Composable
private fun DetailItem(icon: ImageVector, firstLineText: String, content: @Composable () -> Unit) {
    val textMeasurer = rememberTextMeasurer()
    val firstLineHeight = with(LocalDensity.current) {
        textMeasurer.measure(
            text = firstLineText.substringBefore('\n'),
            style = MaterialTheme.typography.bodyLarge,
            softWrap = false,
            maxLines = 1
        ).size.height.toDp()
    }
    val iconTopPadding = ((firstLineHeight - 24.dp) / 2).coerceAtLeast(0.dp)
    val contentTopPadding = ((24.dp - firstLineHeight) / 2).coerceAtLeast(0.dp)

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier.padding(top = iconTopPadding).size(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(modifier = Modifier.padding(top = contentTopPadding)) {
            content()
        }
    }
}

/**
 * 格式化周数显示
 * 支持单双周、连续周和混合周的显示
 */
private fun formatWeeks(weeks: List<Int>, singleLabel: String, doubleLabel: String): String {
    if (weeks.isEmpty()) return ""
    val sorted = weeks.distinct().sorted()
    val result = mutableListOf<String>()

    var i = 0
    while (i < sorted.size) {
        // 识别等差序列（单双周）
        if (i + 1 < sorted.size && sorted[i + 1] - sorted[i] == 2) {
            var k = i
            while (k + 1 < sorted.size && sorted[k + 1] - sorted[k] == 2) {
                k++
            }
            val suffix = if (sorted[i] % 2 != 0) singleLabel else doubleLabel
            result.add("${sorted[i]}-${sorted[k]}($suffix)")
            i = k + 1
        }
        // 识别连续区间
        else if (i + 1 < sorted.size && sorted[i + 1] == sorted[i] + 1) {
            val start = sorted[i]
            var k = i
            while (k + 1 < sorted.size && sorted[k + 1] == sorted[k] + 1) {
                k++
            }
            result.add("${start}-${sorted[k]}")
            i = k + 1
        }
        // 孤立的周次
        else {
            result.add("${sorted[i]}")
            i++
        }
    }
    return result.joinToString(", ")
}