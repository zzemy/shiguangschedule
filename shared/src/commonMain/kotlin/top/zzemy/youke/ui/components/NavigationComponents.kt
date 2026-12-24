package top.zzemy.youke.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import top.zzemy.youke.Destination
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.account_circle_24px
import youke.shared.generated.resources.account_circle_filled_24px
import youke.shared.generated.resources.auto_awesome_24px
import youke.shared.generated.resources.nav_ai
import youke.shared.generated.resources.nav_course_schedule
import youke.shared.generated.resources.nav_exam_center
import youke.shared.generated.resources.nav_settings
import youke.shared.generated.resources.nav_today_schedule
import youke.shared.generated.resources.school_24px
import youke.shared.generated.resources.view_agenda_24px
import youke.shared.generated.resources.view_agenda_filled_24px
import youke.shared.generated.resources.view_week_24px
import youke.shared.generated.resources.view_week_filled_24px

@Immutable
private data class NavItemData(
    val label: String,
    val destination: Destination,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val isAccent: Boolean = false
)

/**
 * 自适应导航栏组件（窄屏悬浮胶囊 NavigationBar / 宽屏 NavigationRail）
 */
@Composable
fun AdaptiveNavigationScaffold(
    currentDestination: Destination,
    onTabSelected: (Destination) -> Unit,
    modifier: Modifier = Modifier,
    showNavigation: Boolean = true,
    navHideFractionProvider: () -> Float = { 0f },
    navigationModifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    val courseLabel = stringResource(Res.string.nav_course_schedule)
    val todayLabel = stringResource(Res.string.nav_today_schedule)
    val aiLabel = stringResource(Res.string.nav_ai)
    val examLabel = stringResource(Res.string.nav_exam_center)
    val settingsLabel = stringResource(Res.string.nav_settings)

    val courseSelectedIcon = vectorResource(Res.drawable.view_week_filled_24px)
    val courseUnselectedIcon = vectorResource(Res.drawable.view_week_24px)
    val todaySelectedIcon = vectorResource(Res.drawable.view_agenda_filled_24px)
    val todayUnselectedIcon = vectorResource(Res.drawable.view_agenda_24px)
    val aiIcon = vectorResource(Res.drawable.auto_awesome_24px)
    val examIcon = vectorResource(Res.drawable.school_24px)
    val settingsSelectedIcon = vectorResource(Res.drawable.account_circle_filled_24px)
    val settingsUnselectedIcon = vectorResource(Res.drawable.account_circle_24px)

    val navItems = remember(
        courseLabel, todayLabel, aiLabel, examLabel, settingsLabel,
        courseSelectedIcon, courseUnselectedIcon,
        todaySelectedIcon, todayUnselectedIcon,
        aiIcon,
        examIcon,
        settingsSelectedIcon, settingsUnselectedIcon
    ) {
        listOf(
            NavItemData(
                label = courseLabel,
                destination = Destination.CourseSchedule,
                selectedIcon = courseSelectedIcon,
                unselectedIcon = courseUnselectedIcon
            ),
            NavItemData(
                label = todayLabel,
                destination = Destination.TodaySchedule,
                selectedIcon = todaySelectedIcon,
                unselectedIcon = todayUnselectedIcon
            ),
            NavItemData(
                label = aiLabel,
                destination = Destination.AiAssistant,
                selectedIcon = aiIcon,
                unselectedIcon = aiIcon,
                isAccent = true
            ),
            NavItemData(
                label = examLabel,
                destination = Destination.ExamCenter,
                selectedIcon = examIcon,
                unselectedIcon = examIcon
            ),
            NavItemData(
                label = settingsLabel,
                destination = Destination.Settings,
                selectedIcon = settingsSelectedIcon,
                unselectedIcon = settingsUnselectedIcon
            )
        )
    }

    val layoutType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfoV2())

    Box(modifier = modifier.fillMaxSize()) {
        when (layoutType) {
            NavigationSuiteType.NavigationRail -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(
                        visible = showNavigation,
                        enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(tween(300)),
                        exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(tween(300))
                    ) {
                        Row(modifier = Modifier.fillMaxHeight()) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                Spacer(modifier = Modifier.height(12.dp))
                                navItems.forEach { item ->
                                    key(item.destination) {
                                        val isSelected = currentDestination::class == item.destination::class
                                        NavigationRailItem(
                                            selected = isSelected,
                                            onClick = { if (!isSelected) onTabSelected(item.destination) },
                                            alwaysShowLabel = true,
                                            icon = {
                                                Icon(
                                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label,
                                                    tint = if (!isSelected && item.isAccent) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        LocalContentColor.current
                                                    },
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = item.label,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                            VerticalDivider(
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        content(PaddingValues(0.dp))
                    }
                }
            }

            NavigationSuiteType.NavigationBar -> {
                val density = LocalDensity.current
                val navBarBottomInsetPx = with(density) {
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx()
                }
                val navBarTotalHeightPx = with(density) { 88.dp.toPx() } + navBarBottomInsetPx

                Box(modifier = Modifier.fillMaxSize()) {
                    content(PaddingValues(0.dp))

                    AnimatedVisibility(
                        visible = showNavigation,
                        enter = slideInHorizontally(initialOffsetX = { -it / 3 }, animationSpec = tween(300)) + fadeIn(tween(300)),
                        exit = slideOutHorizontally(targetOffsetX = { -it / 3 }, animationSpec = tween(300)) + fadeOut(tween(300)),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        Box(
                            modifier = Modifier
                                .wrapContentSize()
                                .then(navigationModifier)
                                .graphicsLayer {
                                    val fraction = navHideFractionProvider()
                                    translationY = navBarTotalHeightPx * fraction
                                    alpha = (1f - fraction).coerceIn(0f, 1f)
                                }
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shadowElevation = 4.dp,
                                tonalElevation = 3.dp,
                                border = BorderStroke(
                                    width = 0.75.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            ) {
                                FixedWidthNavBarContainer(
                                    navItems = navItems,
                                    currentDestination = currentDestination,
                                    onTabSelected = onTabSelected,
                                    minSpacing = 4.dp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                content(PaddingValues(0.dp))
            }
        }
    }
}

/**
 * 保持总宽度稳定且适配窄屏的导航栏容器布局
 */
@Composable
private fun FixedWidthNavBarContainer(
    navItems: List<NavItemData>,
    currentDestination: Destination,
    onTabSelected: (Destination) -> Unit,
    modifier: Modifier = Modifier,
    minSpacing: Dp = 4.dp
) {
    SubcomposeLayout(modifier = modifier) { constraints ->
        val minSpacingPx = minSpacing.roundToPx()
        val minTouchWidthPx = 44.dp.roundToPx()
        val maxAvailableWidth = constraints.maxWidth.takeIf { it > 0 && it < Int.MAX_VALUE } ?: Int.MAX_VALUE

        val rawUnselectedWidths = navItems.mapIndexed { index, item ->
            subcompose("measure_unselected_$index") {
                TabContent(item = item, isSelected = false, textAlpha = 0f)
            }.first().measure(constraints.copy(minWidth = 0)).width.coerceAtLeast(minTouchWidthPx)
        }

        val rawSelectedWidths = navItems.mapIndexed { index, item ->
            subcompose("measure_selected_$index") {
                TabContent(item = item, isSelected = true, textAlpha = 1f)
            }.first().measure(constraints.copy(minWidth = 0)).width.coerceAtLeast(minTouchWidthPx)
        }

        var desiredCapsuleWidth = 0
        navItems.indices.forEach { selectedIndex ->
            val comboWidth = navItems.indices.sumOf { i ->
                if (i == selectedIndex) rawSelectedWidths[i] else rawUnselectedWidths[i]
            } + (navItems.size - 1) * minSpacingPx
            if (comboWidth > desiredCapsuleWidth) {
                desiredCapsuleWidth = comboWidth
            }
        }

        val capsuleWidth = desiredCapsuleWidth.coerceAtMost(maxAvailableWidth)

        // 若屏幕极窄导致目标宽度超出可用宽度，按比例压缩选中态额外宽度与未选中宽度，避免裁切
        val maxCollapsedSum = rawUnselectedWidths.sum()
        val selectedIndex = navItems.indexOfFirst { currentDestination::class == it.destination::class }
        val maxDeltaNeeded = navItems.indices.maxOfOrNull { i ->
            (rawSelectedWidths[i] - rawUnselectedWidths[i]).coerceAtLeast(0)
        } ?: 0
        val availableForTabs = (capsuleWidth - (navItems.size - 1) * minSpacingPx).coerceAtLeast(navItems.size * 36.dp.roundToPx())

        val collapsedWidths = if (maxCollapsedSum + maxDeltaNeeded <= availableForTabs) {
            rawUnselectedWidths
        } else {
            val scale = ((availableForTabs - maxDeltaNeeded * 0.6f).coerceAtLeast(navItems.size * 34.dp.roundToPx().toFloat())) / maxCollapsedSum.coerceAtLeast(1)
            rawUnselectedWidths.map { (it * scale).toInt().coerceAtLeast(36.dp.roundToPx()) }
        }

        val expandedWidths = navItems.indices.map { i ->
            val othersCollapsed = collapsedWidths.sum() - collapsedWidths[i]
            val maxAllowedForSelected = (availableForTabs - othersCollapsed).coerceAtLeast(collapsedWidths[i])
            rawSelectedWidths[i].coerceIn(collapsedWidths[i], maxAllowedForSelected)
        }

        val placeables = navItems.mapIndexed { index, item ->
            val isSelected = index == selectedIndex
            val collapsedDp = collapsedWidths[index].toDp()
            val expandedDp = expandedWidths[index].toDp()
            val targetMaxWidthPx = if (isSelected) expandedWidths[index] else collapsedWidths[index]
            subcompose("real_$index") {
                key(item.destination) {
                    AnimatedTabItem(
                        item = item,
                        isSelected = isSelected,
                        collapsedWidth = collapsedDp,
                        expandedWidth = expandedDp,
                        onSelect = { onTabSelected(item.destination) }
                    )
                }
            }.first().measure(constraints.copy(minWidth = 0, maxWidth = maxAvailableWidth.coerceAtLeast(targetMaxWidthPx)))
        }

        val maxHeight = placeables.maxOfOrNull { it.height } ?: 0
        val sumTabWidths = placeables.sumOf { it.width }
        val remainingSpace = (capsuleWidth - sumTabWidths).coerceAtLeast(0)
        val gapCount = (placeables.size - 1).coerceAtLeast(1)
        val dynamicGap = remainingSpace.toFloat() / gapCount

        layout(capsuleWidth, maxHeight) {
            var xCursor = 0f
            placeables.forEach { placeable ->
                placeable.placeRelative(xCursor.toInt(), 0)
                xCursor += placeable.width + dynamicGap
            }
        }
    }
}

/**
 * 动画 Tab 项容器（外层 48dp 触控高度，内层 40dp 视觉胶囊）
 */
@Composable
private fun AnimatedTabItem(
    item: NavItemData,
    isSelected: Boolean,
    collapsedWidth: Dp,
    expandedWidth: Dp,
    onSelect: () -> Unit
) {
    val animatedWidth by animateDpAsState(
        targetValue = if (isSelected) expandedWidth else collapsedWidth,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "TabWidthAnimation"
    )

    val totalDelta = (expandedWidth - collapsedWidth).value
    val currentDelta = (animatedWidth - collapsedWidth).value
    val progress = if (totalDelta > 0f) {
        (currentDelta / totalDelta).coerceIn(0f, 1f)
    } else {
        if (isSelected) 1f else 0f
    }

    val pillBgColor = when {
        isSelected && item.isAccent -> MaterialTheme.colorScheme.primaryContainer
        isSelected -> MaterialTheme.colorScheme.secondaryContainer
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .width(animatedWidth)
            .height(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { if (!isSelected) onSelect() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(animatedWidth)
                .height(40.dp)
                .clip(CircleShape)
                .background(pillBgColor),
            contentAlignment = Alignment.Center
        ) {
            TabContent(
                item = item,
                isSelected = isSelected,
                textAlpha = progress
            )
        }
    }
}

/**
 * Tab 内部图标和文本组件
 */
@Composable
private fun TabContent(
    item: NavItemData,
    isSelected: Boolean,
    textAlpha: Float
) {
    val contentColor = when {
        isSelected && item.isAccent -> MaterialTheme.colorScheme.onPrimaryContainer
        isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
        item.isAccent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier.padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
            contentDescription = item.label,
            tint = Color.Unspecified,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    colorFilter = ColorFilter.tint(contentColor)
                }
        )

        if (textAlpha > 0f) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = item.label,
                color = contentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha
                }
            )
        }
    }
}
