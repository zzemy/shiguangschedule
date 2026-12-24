package top.zzemy.youke.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.schedule_style.BorderTypeProto
import top.zzemy.youke.data.model.schedule_style.ScheduleModeProto
import top.zzemy.youke.ui.theme.rememberCourseTextColors
import top.zzemy.youke.ui.theme.LocalIsDarkTheme
import org.jetbrains.compose.resources.stringResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_stacked_hidden_courses

@Composable
fun CourseBlock(
    courseWrapper: CourseWithWeeks,
    isVisualDemoted: Boolean,
    style: ScheduleGridStyleComposed,
    timeSlots: List<TimeSlot>,
    modifier: Modifier = Modifier,
    isFloating: Boolean = false, // 标记当前块是否处于长按选中/悬浮状态
    stackCount: Int = 1,
    conflictCount: Int = stackCount, // 本周实际冲突课程数，不含非本周课程
    isStackTop: Boolean = false,
    onStackBadgeClick: (() -> Unit)? = null
) {
    val course = courseWrapper.course
    val isDarkTheme = LocalIsDarkTheme.current

    // 颜色适配
    val colorIndex = course.colorInt.takeIf { it in style.courseColorMaps.indices }
    val courseColorAdapted: Color? = colorIndex?.let { index ->
        val baseColorMap = style.courseColorMaps[index]
        if (isDarkTheme) baseColorMap.dark else baseColorMap.light
    }
    val fallbackColorAdapted: Color = if (isDarkTheme) style.courseColorMaps.first().dark else style.courseColorMaps.first().light

    val currentAlpha = if (isFloating) 0.95f else style.courseBlockAlpha
    val blockColor = (courseColorAdapted ?: fallbackColorAdapted).copy(alpha = currentAlpha)
    val effectiveBackground = blockColor.compositeOver(MaterialTheme.colorScheme.surface)
    val textColors = rememberCourseTextColors(
        background = effectiveBackground,
        mode = style.courseTextColorMode,
        globalColor = style.courseTextColor,
        tintStrength = style.courseTextTintStrength,
        contrastTarget = style.courseTextContrastRatio,
        sourceColor = courseColorAdapted ?: fallbackColorAdapted
    )
    val textColor = textColors.primary
    val secondaryTextColor = textColors.secondary

    // 字体大小保持原设计
    val s13 = (13 * style.fontScale).sp
    val s10 = (10 * style.fontScale).sp

    // 核心分支逻辑：判断 24小时模式 与 节次模式 的时间文本渲染
    val customStartTime = course.customStartTime
    val customEndTime = course.customEndTime
    val customTimeString = if (customStartTime != null && customEndTime != null) "$customStartTime - $customEndTime" else null
    val isCustomTimeCourse = customTimeString != null

    val timeTextToShow = if (style.scheduleMode == ScheduleModeProto.TIME_24H_MODE) {
        // 24小时绝对时间轴模式：全部课程都显示起止时间
        if (isCustomTimeCourse) {
            customTimeString
        } else {
            val startSlot = timeSlots.find { it.number == course.startSection }
            val endSlot = timeSlots.find { it.number == course.endSection }
            if (startSlot != null && endSlot != null) "${startSlot.startTime} - ${endSlot.endTime}" else null
        }
    } else {
        // 传统节次模式：只有自定义课程显示起止时间；普通节次课程只有在开启展示开始时间时才显示开始时间
        if (isCustomTimeCourse) {
            customTimeString
        } else if (style.showStartTime) {
            timeSlots.find { it.number == course.startSection }?.startTime
        } else {
            null
        }
    }

    // 边框样式配置
    val borderColor = if (isFloating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val borderWidth = if (isFloating) 1.5.dp else 0.75.dp
    val borderAlpha = if (isFloating) 0.9f else style.courseBlockAlpha
    val shape = RoundedCornerShape(style.courseBlockCornerRadius)

    val borderModifier = when (style.borderType) {
        BorderTypeProto.BORDER_TYPE_SOLID -> {
            Modifier.border(borderWidth, borderColor.copy(alpha = borderAlpha), shape)
        }
        BorderTypeProto.BORDER_TYPE_DASHED -> {
            Modifier.drawBehind {
                val strokeWidth = borderWidth.toPx()
                val dashPathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 10f), 0f)
                drawOutline(
                    outline = shape.createOutline(size, layoutDirection, this),
                    color = borderColor.copy(alpha = borderAlpha),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth, pathEffect = dashPathEffect)
                )
            }
        }
        else -> {
            if (isFloating) Modifier.border(borderWidth, borderColor, shape) else Modifier
        }
    }

    val horizontalAlignment = if (style.textAlignCenterHorizontal) Alignment.CenterHorizontally else Alignment.Start
    val verticalArrangement = if (style.textAlignCenterVertical) Arrangement.Center else Arrangement.Top
    val textAlign = if (style.textAlignCenterHorizontal) TextAlign.Center else TextAlign.Start

    val showStackBadge = isStackTop && conflictCount > 1
    val showCourseContent = stackCount <= 1 || isStackTop || isFloating

    // 选中捏起时，使用轻缩放与高亮描边代替厚重投影
    val floatingModifier = if (isFloating) {
        Modifier.graphicsLayer {
            scaleX = 1.02f
            scaleY = 1.02f
        }
    } else {
        Modifier
    }

    // 堆叠格先铺一层不透明底色，避免课程块透明度把下层课程透出来
    val stackOpacityBacking = if (stackCount > 1 && (isStackTop || isFloating)) {
        Modifier.background(MaterialTheme.colorScheme.surface)
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .then(floatingModifier)
            .fillMaxSize()
            .then(borderModifier)
            .clip(shape)
            .then(stackOpacityBacking)
            .background(color = blockColor)
    ) {
        val compactBlock = maxHeight < 50.dp
        val badgeTopPadding = when {
            !showStackBadge -> 0.dp
            compactBlock -> 10.dp
            else -> 12.dp
        }

        if (showCourseContent) {
            val density = LocalDensity.current
            val baseTextStyle = LocalTextStyle.current

            val courseNameStyle = baseTextStyle.merge(
                TextStyle(
                    fontSize = s13,
                    fontWeight = FontWeight.Bold,
                    textAlign = textAlign,
                    lineHeight = 1.2.em,
                    lineBreak = LineBreak.Simple
                )
            )
            val timeStyle = baseTextStyle.merge(
                TextStyle(
                    fontSize = s10,
                    fontWeight = FontWeight.Medium,
                    textAlign = textAlign,
                    lineHeight = 1.05.em
                )
            )
            val teacherStyle = baseTextStyle.merge(
                TextStyle(
                    fontSize = s10,
                    textAlign = textAlign,
                    lineHeight = 1.05.em
                )
            )
            val locationStyle = baseTextStyle.merge(
                TextStyle(
                    fontSize = s10,
                    textAlign = textAlign,
                    lineHeight = 1.08.em
                )
            )

            val innerPaddingPx = with(density) { style.courseBlockInnerPadding.coerceAtLeast(0.dp).roundToPx() }
            val badgeTopPaddingPx = with(density) { badgeTopPadding.roundToPx() }
            val contentWidthPx = (constraints.maxWidth - innerPaddingPx * 2).coerceAtLeast(1)
            val contentHeightPx = (constraints.maxHeight - innerPaddingPx * 2 - badgeTopPaddingPx).coerceAtLeast(0)
            val contentWidthDp = with(density) { contentWidthPx.toDp() }
            val allowSecondary = !compactBlock && maxWidth >= 30.dp && contentWidthDp >= 20.dp

            val timeCandidate = timeTextToShow?.takeIf { it.isNotBlank() }
            val teacherCandidate = course.teacher.takeIf { !style.hideTeacher && it.isNotBlank() }
            val locationCandidate = course.position.takeIf { !style.hideLocation && it.isNotBlank() }
                ?.let { pos -> if (style.removeLocationAt) pos else "@$pos" }

            val textPlan = rememberCourseBlockTextPlan(
                courseName = course.name,
                courseNameStyle = courseNameStyle,
                contentWidthPx = contentWidthPx,
                contentHeightPx = contentHeightPx.toFloat(),
                allowSecondary = allowSecondary,
                timeStyle = timeStyle,
                hasTime = timeCandidate != null,
                locationStyle = locationStyle,
                hasLocation = locationCandidate != null,
                teacherStyle = teacherStyle,
                hasTeacher = teacherCandidate != null
            )

            // 课程文字内容容器：课名优先占满可用高度，次要信息仅在剩余空间足够时显示
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(style.courseBlockInnerPadding)
                    .padding(top = badgeTopPadding),
                horizontalAlignment = horizontalAlignment,
                verticalArrangement = verticalArrangement
            ) {
                if (textPlan.showTime && timeCandidate != null) {
                    Text(
                        text = timeCandidate,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = timeStyle
                    )
                }

                Text(
                    text = course.name,
                    color = textColor,
                    maxLines = textPlan.courseNameMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    style = courseNameStyle
                )

                if (textPlan.showTeacher && teacherCandidate != null) {
                    Text(
                        text = teacherCandidate,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = teacherStyle
                    )
                }

                if (textPlan.showLocation && locationCandidate != null) {
                    Text(
                        text = locationCandidate,
                        color = secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = locationStyle
                    )
                }
            }
        }

        // 当单课不是当前周时，进行柔和的全局遮罩与虚化斜线绘制
        if (isVisualDemoted && !isFloating) {
            val demoteTint = MaterialTheme.colorScheme.surface.copy(
                alpha = if (isDarkTheme) 0.52f else 0.50f
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color = demoteTint)
                    .drawBehind {
                        val stripeWidth = 6.dp.toPx()
                        val stripeColor = (if (isDarkTheme) Color.White else Color.Black).copy(alpha = 0.042f)
                        val brush = Brush.linearGradient(
                            0.0f to stripeColor, 0.4f to stripeColor,
                            0.6f to Color.Transparent, 1.0f to Color.Transparent,
                            start = Offset(0f, 0f), end = Offset(stripeWidth, stripeWidth), tileMode = TileMode.Repeated
                        )
                        drawRect(brush = brush)
                    }
            )
        }

        if (showStackBadge) {
            StackBadge(
                hiddenCount = conflictCount - 1,
                textColor = textColor,
                onClick = onStackBadgeClick
            )
        }
    }
}

@Composable
private fun BoxScope.StackBadge(
    hiddenCount: Int,
    textColor: Color,
    onClick: (() -> Unit)?
) {
    val interactionSource = androidx.compose.runtime.remember { MutableInteractionSource() }
    val description = stringResource(Res.string.a11y_stacked_hidden_courses, hiddenCount)

    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .size(26.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = onClick != null
            ) {
                onClick?.invoke()
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.TopEnd
    ) {
        Box(
            modifier = Modifier
                .padding(top = 3.dp, end = 3.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(textColor.copy(alpha = 0.11f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+$hiddenCount",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                style = TextStyle(lineHeight = 1.em),
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

/**
 * 课程块文字排布决策结果：保证课名优先获得最大可见行数，次要信息仅在剩余高度充足时显示。
 */
internal data class CourseBlockTextPlan(
    val courseNameMaxLines: Int,
    val showTime: Boolean,
    val showLocation: Boolean,
    val showTeacher: Boolean
)

/**
 * 测量课程名实际换行高度，并按可用空间动态规划课名最大行数与次要信息显示状态。
 */
@Composable
internal fun rememberCourseBlockTextPlan(
    courseName: String,
    courseNameStyle: TextStyle,
    contentWidthPx: Int,
    contentHeightPx: Float,
    allowSecondary: Boolean,
    timeStyle: TextStyle? = null,
    hasTime: Boolean = false,
    locationStyle: TextStyle? = null,
    hasLocation: Boolean = false,
    teacherStyle: TextStyle? = null,
    hasTeacher: Boolean = false,
    itemSpacingPx: Float = 0f
): CourseBlockTextPlan {
    val textMeasurer = rememberTextMeasurer(cacheSize = 16)

    val fullNameResult = remember(courseName, courseNameStyle, contentWidthPx) {
        textMeasurer.measure(
            text = courseName,
            style = courseNameStyle,
            overflow = TextOverflow.Clip,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            constraints = Constraints(maxWidth = contentWidthPx)
        )
    }
    val lineBottomsPx = remember(fullNameResult) {
        List(fullNameResult.lineCount) { index -> fullNameResult.getLineBottom(index) }
    }

    val timeHeightPx = if (hasTime && timeStyle != null) {
        rememberSingleLineHeightPx(textMeasurer, timeStyle, contentWidthPx)
    } else {
        null
    }
    val locationHeightPx = if (hasLocation && locationStyle != null) {
        rememberSingleLineHeightPx(textMeasurer, locationStyle, contentWidthPx)
    } else {
        null
    }
    val teacherHeightPx = if (hasTeacher && teacherStyle != null) {
        rememberSingleLineHeightPx(textMeasurer, teacherStyle, contentWidthPx)
    } else {
        null
    }

    return planCourseBlockText(
        lineBottomsPx = lineBottomsPx,
        contentHeightPx = contentHeightPx,
        allowSecondary = allowSecondary,
        timeHeightPx = timeHeightPx,
        locationHeightPx = locationHeightPx,
        teacherHeightPx = teacherHeightPx,
        itemSpacingPx = itemSpacingPx
    )
}

@Composable
private fun rememberSingleLineHeightPx(
    textMeasurer: TextMeasurer,
    style: TextStyle,
    contentWidthPx: Int
): Float = remember(style, contentWidthPx) {
    textMeasurer.measure(
        text = "Ag中",
        style = style,
        maxLines = 1,
        softWrap = false,
        constraints = Constraints(maxWidth = contentWidthPx)
    ).size.height.toFloat()
}

/**
 * 根据完整课名各行底边位置与可用高度，动态计算课名最大行数及可展示的次要信息。
 */
internal fun planCourseBlockText(
    lineBottomsPx: List<Float>,
    contentHeightPx: Float,
    allowSecondary: Boolean,
    timeHeightPx: Float?,
    locationHeightPx: Float?,
    teacherHeightPx: Float?,
    itemSpacingPx: Float = 0f,
    safetyPx: Float = 1f
): CourseBlockTextPlan {
    if (lineBottomsPx.isEmpty()) {
        return CourseBlockTextPlan(
            courseNameMaxLines = 1,
            showTime = false,
            showLocation = false,
            showTeacher = false
        )
    }

    var fittingLines = 0
    for (bottomPx in lineBottomsPx) {
        if (bottomPx <= contentHeightPx + safetyPx) {
            fittingLines++
        } else {
            break
        }
    }

    val courseNameMaxLines = fittingLines.coerceAtLeast(1)
    val nameFitsCompletely = fittingLines >= lineBottomsPx.size
    if (!allowSecondary || !nameFitsCompletely) {
        return CourseBlockTextPlan(
            courseNameMaxLines = courseNameMaxLines,
            showTime = false,
            showLocation = false,
            showTeacher = false
        )
    }

    val usedByNamePx = lineBottomsPx[(courseNameMaxLines - 1).coerceAtMost(lineBottomsPx.lastIndex)]
    var remainingPx = (contentHeightPx - usedByNamePx).coerceAtLeast(0f)

    var showLocation = false
    if (locationHeightPx != null && remainingPx >= locationHeightPx + itemSpacingPx + safetyPx) {
        showLocation = true
        remainingPx -= (locationHeightPx + itemSpacingPx)
    }

    var showTime = false
    if (timeHeightPx != null && remainingPx >= timeHeightPx + itemSpacingPx + safetyPx) {
        showTime = true
        remainingPx -= (timeHeightPx + itemSpacingPx)
    }

    var showTeacher = false
    if (teacherHeightPx != null && remainingPx >= teacherHeightPx + itemSpacingPx + safetyPx) {
        showTeacher = true
    }

    return CourseBlockTextPlan(
        courseNameMaxLines = courseNameMaxLines,
        showTime = showTime,
        showLocation = showLocation,
        showTeacher = showTeacher
    )
}
