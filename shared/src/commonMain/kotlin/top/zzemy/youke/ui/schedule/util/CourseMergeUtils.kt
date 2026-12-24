package top.zzemy.youke.ui.schedule.util

import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.db.main.TimeSlot
import top.zzemy.youke.data.model.schedule_style.ScheduleModeProto
import top.zzemy.youke.ui.schedule.model.MergedCourseBlock
import top.zzemy.youke.ui.schedule.model.NormalizedCourse
import kotlinx.datetime.LocalTime

object CourseMergeUtils {

    /**
     * 最小冲突重叠阈值（分钟）：仅两门课程/事件真实时间重叠达到该阈值才视为有效冲突；
     * 尾端短暂擦边（如 12:00 考试与 12:15 下课的第 5 节仅重叠 15 分钟）不参与堆叠分组与分列挤压。
     */
    const val MIN_CONFLICT_OVERLAP_MINUTES = 20

    /**
     * 未提供真实分钟区间时的节次坐标回退阈值（按标准 45 分钟/节折算：20 / 45 ≈ 0.444 节）。
     */
    internal const val MIN_CONFLICT_OVERLAP_SECTIONS_FALLBACK = MIN_CONFLICT_OVERLAP_MINUTES / 45f - 0.001f

    /**
     * 判断两个时间块是否存在足够显著的冲突重叠。
     * 优先按真实分钟数判断，仅在手工构造测试块未携带分钟区间时回退到网格节次差值。
     */
    fun hasSignificantConflict(
        aStartSection: Float,
        aEndSection: Float,
        bStartSection: Float,
        bEndSection: Float,
        aStartMinutes: Int? = null,
        aEndMinutes: Int? = null,
        bStartMinutes: Int? = null,
        bEndMinutes: Int? = null
    ): Boolean {
        if (aStartMinutes != null && aEndMinutes != null && bStartMinutes != null && bEndMinutes != null) {
            val overlapMinutes = minOf(aEndMinutes, bEndMinutes) - maxOf(aStartMinutes, bStartMinutes)
            return overlapMinutes >= MIN_CONFLICT_OVERLAP_MINUTES
        }
        val overlapSections = minOf(aEndSection, bEndSection) - maxOf(aStartSection, bStartSection)
        return overlapSections >= MIN_CONFLICT_OVERLAP_SECTIONS_FALLBACK
    }

    internal fun hasSignificantConflict(a: MergedCourseBlock, b: MergedCourseBlock): Boolean {
        return hasSignificantConflict(
            aStartSection = a.startSection,
            aEndSection = a.endSection,
            bStartSection = b.startSection,
            bEndSection = b.endSection,
            aStartMinutes = a.startMinutes,
            aEndMinutes = a.endMinutes,
            bStartMinutes = b.startMinutes,
            bEndMinutes = b.endMinutes
        )
    }

    private fun hasSignificantConflict(a: NormalizedCourse, b: NormalizedCourse): Boolean {
        return hasSignificantConflict(
            aStartSection = a.start,
            aEndSection = a.end,
            bStartSection = b.start,
            bEndSection = b.end,
            aStartMinutes = a.startMinutes,
            aEndMinutes = a.endMinutes,
            bStartMinutes = b.startMinutes,
            bEndMinutes = b.endMinutes
        )
    }

    /**
     * 核心统一时间换算器：将任意 [LocalTime] 转化为网格上的 Float 纵坐标
     * @return 距离网格最顶部的浮点偏置量（1.0f 代表第 1 个格子的顶部起点）
     */
    fun timeToGridScale(
        time: LocalTime,
        timeSlots: List<TimeSlot>,
        mode: ScheduleModeProto
    ): Float {
        return when (mode) {
            ScheduleModeProto.TIME_24H_MODE -> {
                val currentMinutes = time.hour * 60 + time.minute
                val hourOffset = currentMinutes.toFloat() / 60f
                1.0f + hourOffset
            }
            ScheduleModeProto.SECTION_MODE -> {
                if (timeSlots.isEmpty()) return 1.0f
                val sortedSlots = timeSlots.sortedBy { it.number }

                val firstSlotStart = LocalTime.parse(sortedSlots.first().startTime)
                val lastSlotEnd = LocalTime.parse(sortedSlots.last().endTime)

                if (time <= firstSlotStart) return 1.0f
                if (time >= lastSlotEnd) return (sortedSlots.size + 1).toFloat()

                val currentSlot = sortedSlots.find {
                    val s = LocalTime.parse(it.startTime)
                    val e = LocalTime.parse(it.endTime)
                    time in s..e
                }

                if (currentSlot != null) {
                    val sTime = LocalTime.parse(currentSlot.startTime)
                    val eTime = LocalTime.parse(currentSlot.endTime)
                    val duration = (eTime.toSecondOfDay() - sTime.toSecondOfDay()) / 60
                    val safeDuration = if (duration <= 0) 1 else duration
                    val elapsedMinutes = (time.toSecondOfDay() - sTime.toSecondOfDay()) / 60
                    return currentSlot.number.toFloat() + (elapsedMinutes.toFloat() / safeDuration)
                }

                val nextSlot = sortedSlots.find { LocalTime.parse(it.startTime) > time }
                nextSlot?.number?.toFloat() ?: (sortedSlots.size + 1).toFloat()
            }
        }
    }

    /**
     * 反向坐标时间换算器
     * 将 Layout 的浮点偏移量 (0f..maxSection) 完美逆向转换为真实的物理 LocalTime
     */
    fun gridScaleToTime(
        gridSection: Float,
        timeSlots: List<TimeSlot>,
        mode: ScheduleModeProto
    ): LocalTime {
        return when (mode) {
            ScheduleModeProto.TIME_24H_MODE -> {
                val totalMinutes = (gridSection * 60f).toInt().coerceIn(0, 24 * 60 - 1)
                val hour = totalMinutes / 60
                val minute = totalMinutes % 60
                LocalTime(hour, minute)
            }
            ScheduleModeProto.SECTION_MODE -> {
                if (timeSlots.isEmpty()) return LocalTime(8, 0)
                val sortedSlots = timeSlots.sortedBy { it.number }

                val targetScale = gridSection + 1.0f
                val integerPart = targetScale.toInt()
                val fraction = targetScale - integerPart

                val matchedSlot = sortedSlots.find { it.number == integerPart }
                if (matchedSlot != null) {
                    val sTime = LocalTime.parse(matchedSlot.startTime)
                    val eTime = LocalTime.parse(matchedSlot.endTime)
                    val totalDuration = (eTime.toSecondOfDay() - sTime.toSecondOfDay()) / 60
                    val addedMinutes = (fraction * totalDuration).toInt()
                    val totalSeconds = sTime.toSecondOfDay() + addedMinutes * 60
                    val finalHour = (totalSeconds / 3600) % 24
                    val finalMinute = (totalSeconds % 3600) / 60
                    LocalTime(finalHour, finalMinute)
                } else {
                    if (integerPart < sortedSlots.first().number) {
                        LocalTime.parse(sortedSlots.first().startTime)
                    } else {
                        LocalTime.parse(sortedSlots.last().endTime)
                    }
                }
            }
        }
    }

    /**
     * 无损展平排版调度引擎
     */
    fun mergeCourses(
        courses: List<CourseWithWeeks>,
        timeSlots: List<TimeSlot>,
        currentWeek: Int,
        mode: ScheduleModeProto = ScheduleModeProto.SECTION_MODE
    ): List<MergedCourseBlock> {
        if (timeSlots.isEmpty() && mode == ScheduleModeProto.SECTION_MODE) return emptyList()

        val maxSection = if (mode == ScheduleModeProto.TIME_24H_MODE) 24f else timeSlots.size.toFloat()
        val limit = maxSection + 1.0f
        val minSafeHeight = if (mode == ScheduleModeProto.TIME_24H_MODE) 0.0f else 0.3f

        val normalizedList = courses.mapNotNull { cw ->
            try {
                val c = cw.course

                val (sTime, eTime) = if (c.isCustomTime) {
                    LocalTime.parse(c.customStartTime ?: return@mapNotNull null) to
                            LocalTime.parse(c.customEndTime ?: return@mapNotNull null)
                } else {
                    val startSlot = timeSlots.find { it.number == c.startSection } ?: return@mapNotNull null
                    val endSlot = timeSlots.find { it.number == c.endSection } ?: return@mapNotNull null
                    LocalTime.parse(startSlot.startTime) to LocalTime.parse(endSlot.endTime)
                }

                val s = timeToGridScale(sTime, timeSlots, mode)
                val e = timeToGridScale(eTime, timeSlots, mode)

                var finalStart = s
                var finalEnd = e
                if (finalStart >= limit) {
                    finalEnd = limit
                    finalStart = limit - minSafeHeight
                } else if (finalEnd <= 1.0f) {
                    finalStart = 1.0f
                    finalEnd = 1.0f + minSafeHeight
                }

                if (finalEnd - finalStart < minSafeHeight) {
                    if (finalEnd + minSafeHeight <= limit) {
                        finalEnd = finalStart + minSafeHeight
                    } else {
                        finalStart = finalEnd - minSafeHeight
                    }
                }

                val startMinutes = sTime.hour * 60 + sTime.minute
                val endMinutes = (eTime.hour * 60 + eTime.minute).coerceAtLeast(startMinutes)

                NormalizedCourse(
                    raw = cw,
                    start = finalStart.coerceIn(1.0f, limit - 0.1f),
                    end = finalEnd.coerceIn(1.0f + 0.1f, limit),
                    startMinutes = startMinutes,
                    endMinutes = endMinutes
                )
            } catch (e: Exception) { null }
        }

        val result = mutableListOf<MergedCourseBlock>()

        normalizedList.groupBy { it.raw.course.day }.forEach { (day, dailyCourses) ->
            if (dailyCourses.isEmpty()) return@forEach

            val sorted = dailyCourses.sortedWith(
                compareBy<NormalizedCourse> { it.startMinutes }
                    .thenBy { it.start }
                    .thenByDescending { it.endMinutes - it.startMinutes }
            )

            // 仅按“显著冲突（>= 20 分钟）”建边划分连通分量，避免短时擦边把无关课程串成一簇
            val visited = BooleanArray(sorted.size)
            val conflictComponents = mutableListOf<List<NormalizedCourse>>()

            for (i in sorted.indices) {
                if (visited[i]) continue
                val component = mutableListOf<NormalizedCourse>()
                val queue = ArrayDeque<Int>()
                queue.addLast(i)
                visited[i] = true
                while (queue.isNotEmpty()) {
                    val cur = queue.removeFirst()
                    component.add(sorted[cur])
                    for (next in sorted.indices) {
                        if (!visited[next] && hasSignificantConflict(sorted[cur], sorted[next])) {
                            visited[next] = true
                            queue.addLast(next)
                        }
                    }
                }
                component.sortWith(
                    compareBy<NormalizedCourse> { it.startMinutes }
                        .thenBy { it.start }
                        .thenByDescending { it.end - it.start }
                )
                conflictComponents.add(component)
            }

            for (component in conflictComponents) {
                val columnEnds = mutableListOf<Float>()
                val itemToColumnIndex = mutableMapOf<NormalizedCourse, Int>()

                for (item in component) {
                    var assignedIndex = -1
                    for (i in columnEnds.indices) {
                        if (columnEnds[i] <= item.start + 0.01f) {
                            assignedIndex = i
                            columnEnds[i] = item.end
                            break
                        }
                    }
                    if (assignedIndex == -1) {
                        columnEnds.add(item.end)
                        assignedIndex = columnEnds.size - 1
                    }
                    itemToColumnIndex[item] = assignedIndex
                }

                val totalSubColumns = columnEnds.size.coerceAtLeast(1)
                val directNeighborsMap = component.associateWith { item ->
                    component.filter { other -> other !== item && hasSignificantConflict(item, other) }
                }
                // 按直接冲突数降序为每个课程确定不与直接冲突邻居重叠的最小分列基数，避免传递簇放大列数导致窄列
                val resolvedTotalColumns = mutableMapOf<NormalizedCourse, Int>()
                val resolveOrder = component.sortedWith(
                    compareByDescending<NormalizedCourse> { directNeighborsMap[it]?.size ?: 0 }
                        .thenByDescending { it.end - it.start }
                )
                for (item in resolveOrder) {
                    val myCol = itemToColumnIndex[item] ?: 0
                    val directNeighbors = directNeighborsMap[item].orEmpty()
                    val minCandidateCols = (maxOf(
                        myCol,
                        directNeighbors.maxOfOrNull { itemToColumnIndex[it] ?: 0 } ?: 0
                    ) + 1).coerceAtLeast(1)

                    var chosenCols = totalSubColumns
                    for (candidateCols in minCandidateCols..totalSubColumns) {
                        val myLeft = myCol.toFloat() / candidateCols
                        val myRight = (myCol + 1).toFloat() / candidateCols
                        val overlapsDirectNeighbor = directNeighbors.any { neighbor ->
                            val nCol = itemToColumnIndex[neighbor] ?: 0
                            val nCols = resolvedTotalColumns[neighbor] ?: totalSubColumns
                            val nLeft = nCol.toFloat() / nCols
                            val nRight = (nCol + 1).toFloat() / nCols
                            myLeft < nRight - 0.001f && myRight > nLeft + 0.001f
                        }
                        if (!overlapsDirectNeighbor) {
                            chosenCols = candidateCols
                            break
                        }
                    }
                    resolvedTotalColumns[item] = chosenCols
                }

                for (item in component) {
                    val cw = item.raw
                    val isCurrentWeekActive = cw.weeks.any { it.weekNumber == currentWeek }
                    val myColumnIndex = itemToColumnIndex[item] ?: 0
                    val effectiveCols = resolvedTotalColumns[item] ?: totalSubColumns
                    val directOverlapCourses = (directNeighborsMap[item].orEmpty() + item)
                        .distinct()
                        .sortedWith(
                            compareBy<NormalizedCourse> { it.startMinutes }
                                .thenBy { itemToColumnIndex[it] ?: 0 }
                        )
                        .map { it.raw }
                        .ifEmpty { listOf(cw) }

                    result.add(
                        MergedCourseBlock(
                            day = day,
                            startSection = (item.start - 1f).coerceIn(0f, maxSection),
                            endSection = (item.end - 1f).coerceIn(0f, maxSection),
                            courses = listOf(cw),
                            needsProportionalRendering = (mode == ScheduleModeProto.TIME_24H_MODE) || cw.course.isCustomTime,
                            isVisualDemoted = !isCurrentWeekActive,
                            nonActiveRanges = listOf(myColumnIndex.toFloat() to effectiveCols.toFloat()),
                            clusterCourses = directOverlapCourses,
                            startMinutes = item.startMinutes,
                            endMinutes = item.endMinutes
                        )
                    )
                }
            }
        }
        return result
    }
}