package top.zzemy.youke.ui.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import top.zzemy.youke.data.api.exam.JwglxtClient
import top.zzemy.youke.data.api.exam.JwglxtSchedule
import top.zzemy.youke.data.api.exam.JwglxtScheduleEntry
import top.zzemy.youke.data.db.main.Course
import top.zzemy.youke.data.db.main.CourseWeek
import top.zzemy.youke.data.db.main.CourseWithWeeks
import top.zzemy.youke.data.model.CourseColorAllocator
import top.zzemy.youke.data.model.ScheduleGridStyle
import top.zzemy.youke.data.model.schedule_style.CourseTextColorModeProto
import top.zzemy.youke.data.nlp.SmartScheduleParser
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.schedule.components.rememberCourseBlockTextPlan
import top.zzemy.youke.ui.theme.LocalIsDarkTheme
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.rememberCourseTextColors
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.vectorResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.arrow_drop_down_24px
import youke.shared.generated.resources.award_star_24px
import youke.shared.generated.resources.calendar_today_24px
import youke.shared.generated.resources.check_circle_24px
import youke.shared.generated.resources.chevron_right_24px
import youke.shared.generated.resources.class_24px
import youke.shared.generated.resources.location_on_24px
import youke.shared.generated.resources.people_alt_24px
import youke.shared.generated.resources.person_24px
import youke.shared.generated.resources.refresh_24px
import youke.shared.generated.resources.schedule_24px
import youke.shared.generated.resources.school_24px
import kotlin.math.roundToInt

private val WEEKDAY_TITLES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val SCHEDULE_TIME_COLUMN_WIDTH = 36.dp
private val SCHEDULE_DAY_HEADER_HEIGHT = 36.dp
private val SCHEDULE_SECTION_HEIGHT = 48.dp
// 复用 SmartScheduleParser 的南邮标准 1-12 节作息，并补充第 13 节兜底作息（与 CourseTableRepository 一致）。
private val EXTRA_SECTION_13_RANGE = (21 * 60 + 10) to (21 * 60 + 55)

/**
 * 获取指定节次的开始/结束分钟数（0 点起算）。
 */
internal fun sectionTimeMinutes(section: Int): Pair<Int, Int>? = when {
    section in 1..SmartScheduleParser.SECTION_TIME_RANGES.size ->
        SmartScheduleParser.SECTION_TIME_RANGES[section - 1]
    section == SmartScheduleParser.SECTION_TIME_RANGES.size + 1 -> EXTRA_SECTION_13_RANGE
    else -> null
}

private fun formatMinutesOfDay(minutes: Int): String {
    val h = (minutes / 60).toString().padStart(2, '0')
    val m = (minutes % 60).toString().padStart(2, '0')
    return "$h:$m"
}

/**
 * 教务课表周视图中完成横向分列排版后的单个课程块定位信息。
 */
internal data class PlacedJwglxtCourse(
    val entry: JwglxtScheduleEntry,
    val columnIndex: Int,
    val subColumnIndex: Int,
    val subColumnCount: Int,
    val hasConflict: Boolean = false
)

/**
 * 今日下一节待上课程摘要，用于在本周周视图网格上方展示倒计时提示卡。
 */
internal data class NextJwglxtCourseInfo(
    val entry: JwglxtScheduleEntry,
    val startTimeText: String,
    val minutesUntilStart: Int
)

/**
 * 教务课表导入确认弹窗展示用的汇总信息。
 */
internal data class ScheduleImportSummary(
    val courseCount: Int,
    val slotCount: Int
)

/**
 * 规划写入本地课表的单条课程及其周次列表。
 */
internal data class PlannedCourseUpsert(
    val course: Course,
    val weeks: List<Int>
)

/**
 * 教务课表导入本地课表的差异规划结果。
 */
internal data class ScheduleImportPlan(
    val toInsert: List<PlannedCourseUpsert>,
    val toUpdate: List<PlannedCourseUpsert>,
    val skippedCount: Int
) {
    val insertedCount: Int get() = toInsert.size
    val updatedCount: Int get() = toUpdate.size
}

private data class ScheduleImportDedupKey(
    val courseName: String,
    val day: Int,
    val startSection: Int
)

private val LEGACY_TEACHING_CLASS_REGEX = Regex("""\(\d{4}-\d{4}-\d+\)-?""")
private val LEGACY_CAMPUS_PREFIX_REGEX = Regex("""^.+?\s*·\s*\(\d{4}-\d{4}-""")

/**
 * 判断课程备注是否为早期版本自动导入时生成的「校区 · 教学班代码」格式备注。
 */
internal fun isLegacyAutoScheduleRemark(remark: String): Boolean {
    val trimmed = remark.trim()
    if (trimmed.isEmpty()) return false
    return LEGACY_TEACHING_CLASS_REGEX.containsMatchIn(trimmed) ||
        LEGACY_CAMPUS_PREFIX_REGEX.containsMatchIn(trimmed)
}

/**
 * 汇总待导入教务课表的课程门数（按课程名去重）与排课时段总数。
 */
internal fun summarizeScheduleForImport(schedule: JwglxtSchedule): ScheduleImportSummary {
    val distinctCourseCount = schedule.entries
        .map { it.courseName.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .size
    return ScheduleImportSummary(
        courseCount = distinctCourseCount,
        slotCount = schedule.entries.size
    )
}

/**
 * 将教务课表条目与本地现有课程对比，生成新增 / 更新 / 跳过计划。
 *
 * - 判重键：`课程名 + 星期 + 起始节次`。
 * - 节次映射：本地 [Course.startSection] / [Course.endSection] 与教务一样以小节编号（对应 TimeSlot.number 1..13）存储，直接对齐映射。
 * - 周次映射：教务 `weeks` 集合逐周映射为本地 `course_weeks` 关联表所需的周次整数列表。
 * - 已存在且教室、教师、周次、结束节次一致时跳过；任一变化时更新原记录（保留颜色索引）。
 */
internal fun planJwglxtScheduleImport(
    entries: List<JwglxtScheduleEntry>,
    existingCourses: List<CourseWithWeeks>,
    courseTableId: String,
    colorPoolSize: Int = ScheduleGridStyle.DEFAULT_COLOR_MAPS.size,
    idGenerator: () -> String = { Uuid.random().toString() }
): ScheduleImportPlan {
    val safeColorSize = colorPoolSize.coerceAtLeast(1)
    val nameToColorMap = CourseColorAllocator.buildCourseColorMap(
        courses = existingCourses.map { it.course },
        poolSize = safeColorSize
    ).toMutableMap()

    val existingByKey = LinkedHashMap<ScheduleImportDedupKey, CourseWithWeeks>(existingCourses.size)
    for (item in existingCourses) {
        val startSec = item.course.startSection ?: continue
        val key = ScheduleImportDedupKey(
            courseName = item.course.name.trim(),
            day = item.course.day,
            startSection = startSec
        )
        if (key !in existingByKey) {
            existingByKey[key] = item
        }
    }

    val toInsertMap = LinkedHashMap<ScheduleImportDedupKey, PlannedCourseUpsert>()
    val toUpdateMap = LinkedHashMap<String, PlannedCourseUpsert>()
    var skippedCount = 0

    for (entry in entries) {
        val courseName = entry.courseName.trim()
        if (courseName.isEmpty() || entry.weekday !in 1..7) continue

        val startSec = minOf(entry.startSection, entry.endSection)
        val endSec = maxOf(entry.startSection, entry.endSection)
        if (startSec <= 0) continue

        val key = ScheduleImportDedupKey(
            courseName = courseName,
            day = entry.weekday,
            startSection = startSec
        )
        val newPosition = entry.classroom?.trim().orEmpty()
        val newTeacher = entry.teacher?.trim().orEmpty()
        val newWeeks = entry.weeks.filter { it > 0 }.distinct().sorted()
        val newWeeksSet = newWeeks.toSet()
        val newCredit = entry.credit?.trim()?.toFloatOrNull()
        val newCourseCode = entry.courseCode?.trim()?.takeIf { it.isNotEmpty() }
        val newRemark: String? = null

        val existing = existingByKey[key]
        if (existing != null) {
            val existingWeeksSet = existing.weeks.map { it.weekNumber }.filter { it > 0 }.toSet()
            val samePosition = existing.course.position.trim() == newPosition
            val sameTeacher = existing.course.teacher.trim() == newTeacher
            val sameWeeks = existingWeeksSet == newWeeksSet
            val sameSections = !existing.course.isCustomTime &&
                existing.course.startSection == startSec &&
                existing.course.endSection == endSec
            val resolvedCourseCode = newCourseCode ?: existing.course.courseCode
            val sameCourseCode = existing.course.courseCode == resolvedCourseCode
            val existingRemark = existing.course.remark?.trim()?.takeIf { it.isNotEmpty() }
            val legacyRemarkForEntry = listOfNotNull(
                entry.campus?.trim()?.takeIf { it.isNotEmpty() },
                entry.className?.trim()?.takeIf { it.isNotEmpty() }
            ).joinToString(" · ").take(300).ifBlank { null }
            val hasLegacyRemark = existingRemark != null && (
                isLegacyAutoScheduleRemark(existingRemark) ||
                    (legacyRemarkForEntry != null && existingRemark == legacyRemarkForEntry)
                )

            val existingColorValid = existing.course.colorInt in 0 until safeColorSize
            val resolvedExistingColor = if (existingColorValid) {
                existing.course.colorInt
            } else {
                nameToColorMap[courseName] ?: CourseColorAllocator.allocateColor(
                    existingNameToColor = nameToColorMap,
                    courseName = courseName,
                    poolSize = safeColorSize
                ).also { allocated ->
                    nameToColorMap[courseName] = allocated
                }
            }

            if (samePosition && sameTeacher && sameWeeks && sameSections && sameCourseCode && !hasLegacyRemark && existingColorValid) {
                skippedCount++
            } else {
                val resolvedRemark = newRemark ?: if (hasLegacyRemark) null else existing.course.remark
                val updatedCourse = existing.course.copy(
                    courseTableId = courseTableId,
                    name = courseName,
                    teacher = newTeacher,
                    position = newPosition,
                    day = entry.weekday,
                    startSection = startSec,
                    endSection = endSec,
                    isCustomTime = false,
                    customStartTime = null,
                    customEndTime = null,
                    colorInt = resolvedExistingColor,
                    remark = resolvedRemark,
                    credit = newCredit ?: existing.course.credit,
                    courseCode = resolvedCourseCode
                )
                val updatedPlan = PlannedCourseUpsert(course = updatedCourse, weeks = newWeeks)
                if (key in toInsertMap) {
                    toInsertMap[key] = updatedPlan
                } else {
                    toUpdateMap[updatedCourse.id] = updatedPlan
                }
                existingByKey[key] = CourseWithWeeks(
                    course = updatedCourse,
                    weeks = newWeeks.map { CourseWeek(courseId = updatedCourse.id, weekNumber = it) }
                )
            }
        } else {
            val assignedColor = nameToColorMap[courseName] ?: CourseColorAllocator.allocateColor(
                existingNameToColor = nameToColorMap,
                courseName = courseName,
                poolSize = safeColorSize
            ).also { allocated ->
                nameToColorMap[courseName] = allocated
            }
            val newCourse = Course(
                id = idGenerator(),
                courseTableId = courseTableId,
                name = courseName,
                teacher = newTeacher,
                position = newPosition,
                day = entry.weekday,
                startSection = startSec,
                endSection = endSec,
                isCustomTime = false,
                customStartTime = null,
                customEndTime = null,
                colorInt = assignedColor,
                remark = newRemark,
                credit = newCredit,
                courseCode = newCourseCode
            )
            val insertPlan = PlannedCourseUpsert(course = newCourse, weeks = newWeeks)
            toInsertMap[key] = insertPlan
            existingByKey[key] = CourseWithWeeks(
                course = newCourse,
                weeks = newWeeks.map { CourseWeek(courseId = newCourse.id, weekNumber = it) }
            )
        }
    }

    return ScheduleImportPlan(
        toInsert = toInsertMap.values.toList(),
        toUpdate = toUpdateMap.values.toList(),
        skippedCount = skippedCount
    )
}

/**
 * 统计指定教学周且指定星期有课的条目数。
 */
internal fun countTodayWeekCourses(
    entries: List<JwglxtScheduleEntry>,
    currentWeek: Int?,
    todayWeekday: Int
): Int {
    if (currentWeek == null) return 0
    return entries.count { currentWeek in it.weeks && it.weekday == todayWeekday }
}

/**
 * 查找本周今日尚未开始的最近一节课程。
 */
internal fun findNextUpcomingCourse(
    entries: List<JwglxtScheduleEntry>,
    currentWeek: Int,
    todayWeekday: Int,
    nowMinutes: Int
): NextJwglxtCourseInfo? {
    val candidates = entries
        .filter { currentWeek in it.weeks && it.weekday == todayWeekday }
        .mapNotNull { entry ->
            val startMin = sectionTimeMinutes(entry.startSection)?.first ?: return@mapNotNull null
            if (startMin > nowMinutes) entry to startMin else null
        }
        .sortedWith(
            compareBy<Pair<JwglxtScheduleEntry, Int>> { it.second }
                .thenBy { it.first.endSection }
                .thenBy { it.first.courseName }
        )
    val (entry, startMin) = candidates.firstOrNull() ?: return null
    return NextJwglxtCourseInfo(
        entry = entry,
        startTimeText = formatMinutesOfDay(startMin),
        minutesUntilStart = startMin - nowMinutes
    )
}

/**
 * 计算当前时间在周视图纵轴上的节次浮点位置（仅在作息时段内返回非空，0f 对应第 1 节顶部）。
 */
internal fun computeCurrentSectionLinePosition(
    nowMinutes: Int,
    maxSection: Int
): Float? {
    val totalSections = minOf(maxSection, SmartScheduleParser.SECTION_TIME_RANGES.size + 1)
    if (totalSections <= 0) return null
    val firstStart = sectionTimeMinutes(1)?.first ?: return null
    val lastEnd = sectionTimeMinutes(totalSections)?.second ?: return null
    if (nowMinutes < firstStart || nowMinutes > lastEnd) return null

    for (section in 1..totalSections) {
        val (start, end) = sectionTimeMinutes(section) ?: continue
        if (nowMinutes in start..end) {
            val fraction = if (end > start) {
                (nowMinutes - start).toFloat() / (end - start).toFloat()
            } else {
                0f
            }
            return (section - 1) + fraction
        }
        val nextStart = sectionTimeMinutes(section + 1)?.first
        if (nextStart != null && nowMinutes > end && nowMinutes < nextStart) {
            return section.toFloat()
        }
    }
    return null
}

/**
 * 过滤出 [week] 周有课的条目，并为同一天同一时段冲突重叠的课程分配并排子列。
 */
internal fun layoutJwglxtScheduleWeek(
    entries: List<JwglxtScheduleEntry>,
    week: Int
): List<PlacedJwglxtCourse> {
    val activeEntries = entries.filter { week in it.weeks && it.weekday in 1..7 }
    if (activeEntries.isEmpty()) return emptyList()

    val placed = mutableListOf<PlacedJwglxtCourse>()
    activeEntries.groupBy { it.weekday }.forEach { (weekday, dailyEntries) ->
        val sorted = dailyEntries.sortedWith(
            compareBy<JwglxtScheduleEntry> { it.startSection }
                .thenByDescending { it.endSection - it.startSection }
                .thenBy { it.courseName }
        )

        val clusters = mutableListOf<MutableList<JwglxtScheduleEntry>>()
        for (entry in sorted) {
            val targetCluster = clusters.find { cluster ->
                cluster.any { existing ->
                    entry.startSection <= existing.endSection &&
                        entry.endSection >= existing.startSection
                }
            }
            if (targetCluster != null) {
                targetCluster.add(entry)
            } else {
                clusters.add(mutableListOf(entry))
            }
        }

        for (cluster in clusters) {
            val columnEnds = mutableListOf<Int>()
            val entryToSubCol = LinkedHashMap<JwglxtScheduleEntry, Int>(cluster.size)

            for (entry in cluster) {
                var assignedIndex = -1
                for (i in columnEnds.indices) {
                    if (columnEnds[i] < entry.startSection) {
                        assignedIndex = i
                        columnEnds[i] = entry.endSection
                        break
                    }
                }
                if (assignedIndex == -1) {
                    columnEnds.add(entry.endSection)
                    assignedIndex = columnEnds.size - 1
                }
                entryToSubCol[entry] = assignedIndex
            }

            val subColCount = columnEnds.size.coerceAtLeast(1)
            for (idx in cluster.indices) {
                val entry = cluster[idx]
                val hasConflict = cluster.indices.any { otherIdx ->
                    otherIdx != idx &&
                        entry.startSection <= cluster[otherIdx].endSection &&
                        entry.endSection >= cluster[otherIdx].startSection
                }
                placed.add(
                    PlacedJwglxtCourse(
                        entry = entry,
                        columnIndex = weekday - 1,
                        subColumnIndex = entryToSubCol[entry] ?: 0,
                        subColumnCount = subColCount,
                        hasConflict = hasConflict
                    )
                )
            }
        }
    }
    return placed
}

/**
 * 未登录教务系统时的课表引导卡片。
 */
@Composable
internal fun ScheduleLoginGuideCard() {
    StatusPlaceholder(
        icon = vectorResource(Res.drawable.calendar_today_24px),
        title = "登录后查看教务课表",
        message = "请在上方输入学号和密码登录教务系统，登录后将自动同步个人课表并支持切换学期查看。"
    )
}

/**
 * 教务课表顶部概览卡片：展示学期选择、专业、班级、课程门数、刷新与「导入到本地课表」入口。
 */
@Composable
internal fun ScheduleOverviewCard(
    schedule: JwglxtSchedule?,
    selectedSemester: Pair<String, String>,
    availableSemesters: List<Pair<String, String>>,
    isCurrentSemester: Boolean,
    loading: Boolean,
    fetchedAt: Long?,
    updatedAtText: String?,
    todayCourseCount: Int? = null,
    importing: Boolean = false,
    imported: Boolean = false,
    importMessage: String? = null,
    onSelectSemester: (String, String) -> Unit,
    onRefresh: () -> Unit,
    onImportClick: () -> Unit
) {
    var semesterMenuExpanded by remember { mutableStateOf(false) }
    val activeXnm = schedule?.xnm?.takeIf { it.isNotBlank() } ?: selectedSemester.first
    val activeXqm = schedule?.xqm?.takeIf { it.isNotBlank() } ?: selectedSemester.second
    val semesterLabel = remember(activeXnm, activeXqm) {
        JwglxtClient.formatSemesterLabel(activeXnm, activeXqm)
    }
    val statusText = when {
        loading -> "正在刷新…"
        fetchedAt != null && updatedAtText != null -> "上次更新：$updatedAtText"
        else -> "尚未更新"
    }

    OutlinedCard(
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                            text = "教务课表",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (semesterLabel.isNotBlank()) {
                            Box {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            MaterialTheme.colorScheme.primaryContainer.copy(
                                                alpha = if (loading) 0.45f else 0.7f
                                            )
                                        )
                                        .clickable(enabled = !loading) {
                                            semesterMenuExpanded = true
                                        }
                                        .padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = semesterLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = if (loading) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        painter = painterResource(Res.drawable.arrow_drop_down_24px),
                                        contentDescription = "选择学期",
                                        modifier = Modifier.size(16.dp),
                                        tint = if (loading) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        }
                                    )
                                }

                                DropdownMenu(
                                    expanded = semesterMenuExpanded && !loading,
                                    onDismissRequest = { semesterMenuExpanded = false }
                                ) {
                                    availableSemesters.forEach { (xnm, xqm) ->
                                        val itemLabel = JwglxtClient.formatSemesterLabel(xnm, xqm)
                                        val isSelected = xnm == selectedSemester.first &&
                                            xqm == selectedSemester.second
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = itemLabel,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            },
                                            trailingIcon = if (isSelected) {
                                                {
                                                    Icon(
                                                        painter = painterResource(Res.drawable.check_circle_24px),
                                                        contentDescription = "当前学期",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                            onClick = {
                                                semesterMenuExpanded = false
                                                if (!isSelected) {
                                                    onSelectSemester(xnm, xqm)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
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
                            contentDescription = "刷新课表",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (schedule != null) {
                val majorText = schedule.major?.takeIf { it.isNotBlank() } ?: "--"
                val classText = schedule.className?.takeIf { it.isNotBlank() } ?: "--"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "专业：$majorText",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "班级：$classText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("${schedule.courseCount} 门课程")
                                if (isCurrentSemester && todayCourseCount != null) {
                                    append(" · 今天 $todayCourseCount 节课")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }

            val canImport = schedule != null && schedule.entries.isNotEmpty() && !loading && !importing
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onImportClick,
                        enabled = canImport,
                        shape = RoundedCornerShape(YouKeRadius.control),
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        if (importing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("正在导入…")
                        } else {
                            Text(if (imported) "重新导入" else "导入到本地课表")
                        }
                    }
                }
                if (!importMessage.isNullOrBlank()) {
                    Text(
                        text = importMessage,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/**
 * 点击「导入到本地课表」后的确认弹窗。
 */
@Composable
internal fun ScheduleImportConfirmDialog(
    summary: ScheduleImportSummary,
    semesterLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val targetLabel = semesterLabel.takeIf { it.isNotBlank() } ?: "所选学期"
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(YouKeRadius.dialog),
        title = {
            Text(
                text = "导入到本地课表",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "将把${targetLabel}的 ${summary.courseCount} 门课程（共 ${summary.slotCount} 个时段）导入本地课表；已存在的课程会跳过，时间/教室变化的会更新。",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("导入")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

/**
 * 周切换器：显示「第 N 周」、左右切换箭头、回到本周快捷入口，点击周次可弹出周选择器。
 */
@Composable
internal fun ScheduleWeekSwitcherCard(
    selectedWeek: Int,
    totalWeeks: Int,
    currentTeachingWeek: Int?,
    onSelectWeek: (Int) -> Unit,
    onOpenWeekPicker: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedCard(
            shape = RoundedCornerShape(YouKeRadius.card),
            colors = CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            border = BorderStroke(
                width = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (selectedWeek > 1) onSelectWeek(selectedWeek - 1) },
                    enabled = selectedWeek > 1
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.chevron_right_24px),
                        contentDescription = "上一周",
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(180f)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenWeekPicker)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "第 $selectedWeek 周",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            painter = painterResource(Res.drawable.arrow_drop_down_24px),
                            contentDescription = "选择周次",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (currentTeachingWeek != null) {
                        Text(
                            text = if (selectedWeek == currentTeachingWeek) {
                                "当前教学周"
                            } else {
                                "当前第${currentTeachingWeek}周"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selectedWeek == currentTeachingWeek) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (selectedWeek == currentTeachingWeek) {
                                FontWeight.Medium
                            } else {
                                FontWeight.Normal
                            }
                        )
                    }
                }

                IconButton(
                    onClick = { if (selectedWeek < totalWeeks) onSelectWeek(selectedWeek + 1) },
                    enabled = selectedWeek < totalWeeks
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.chevron_right_24px),
                        contentDescription = "下一周",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (currentTeachingWeek != null) {
            val isOnCurrentWeek = selectedWeek == currentTeachingWeek
            FilledTonalButton(
                onClick = { onSelectWeek(currentTeachingWeek.coerceIn(1, totalWeeks)) },
                enabled = !isOnCurrentWeek,
                shape = RoundedCornerShape(YouKeRadius.button),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Text(
                    text = "回到本周",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 本周今日下节课提醒小卡：展示课程名、开始节次、教室及距离开课分钟数。
 */
@Composable
internal fun NextCourseReminderCard(
    nextCourse: NextJwglxtCourseInfo,
    onClick: () -> Unit
) {
    val sectionLabel = if (nextCourse.entry.startSection == nextCourse.entry.endSection) {
        "第${nextCourse.entry.startSection}节"
    } else {
        "第${nextCourse.entry.startSection}-${nextCourse.entry.endSection}节"
    }
    val subLine = buildString {
        append("$sectionLabel（${nextCourse.startTimeText}）")
        nextCourse.entry.classroom?.takeIf { it.isNotBlank() }?.let { room ->
            append(" · $room")
        }
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "下节课",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Text(
                        text = nextCourse.entry.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = subLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "距开始还有 ${nextCourse.minutesUntilStart} 分钟",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

/**
 * 本周无课程时的空状态卡片。
 */
@Composable
internal fun ScheduleEmptyWeekCard(selectedWeek: Int) {
    StatusPlaceholder(
        icon = vectorResource(Res.drawable.calendar_today_24px),
        title = "本周没有课程",
        message = "第 $selectedWeek 周暂无排课，可点击上方切换其他周次查看"
    )
}

/**
 * 教务课表原生周视图网格。
 *
 * 左侧节次列按 1-2、3-4、5-6、7-8、9-10、11-12 归纳为大节时间段，
 * 顶部为周一至周日，同日同时段冲突课程按子列并排渲染。
 */
@Composable
internal fun JwglxtScheduleWeekGrid(
    placedCourses: List<PlacedJwglxtCourse>,
    maxSection: Int,
    todayWeekday: Int? = null,
    currentSectionPosition: Float? = null,
    onCourseClick: (JwglxtScheduleEntry) -> Unit
) {
    val effectiveMaxSection = remember(maxSection) {
        val normalized = maxOf(12, maxSection)
        if (normalized % 2 == 0) normalized else normalized + 1
    }
    val pairCount = effectiveMaxSection / 2
    val totalGridHeight = SCHEDULE_SECTION_HEIGHT * effectiveMaxSection
    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val todayColumnBgColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
    val currentSectionAccentColor = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val sectionHeightPx = with(density) { SCHEDULE_SECTION_HEIGHT.toPx() }
    val strokeWidthPx = 1f
    val accentLineWidthPx = with(density) { 1.5.dp.toPx() }
    val accentDotRadiusPx = with(density) { 3.dp.toPx() }

    OutlinedCard(
        shape = RoundedCornerShape(YouKeRadius.card),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 顶部星期标头：周一至周日
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SCHEDULE_DAY_HEADER_HEIGHT)
                    .drawBehind {
                        drawLine(
                            color = gridLineColor,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = strokeWidthPx
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .width(SCHEDULE_TIME_COLUMN_WIDTH)
                        .fillMaxHeight()
                        .drawBehind {
                            drawLine(
                                color = gridLineColor,
                                start = Offset(size.width, 0f),
                                end = Offset(size.width, size.height),
                                strokeWidth = strokeWidthPx
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "节次",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                WEEKDAY_TITLES.forEachIndexed { index, title ->
                    val isToday = todayWeekday == index + 1
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(
                                if (isToday) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .drawBehind {
                                if (index < WEEKDAY_TITLES.lastIndex) {
                                    drawLine(
                                        color = gridLineColor,
                                        start = Offset(size.width, 0f),
                                        end = Offset(size.width, size.height),
                                        strokeWidth = strokeWidthPx
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            fontSize = 12.sp,
                            fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isToday) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            // 网格主体：左侧大节时间段 + 右侧课程画布
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalGridHeight)
            ) {
                // 左侧节次列（1-2, 3-4, 5-6, 7-8, 9-10, 11-12）
                Column(
                    modifier = Modifier
                        .width(SCHEDULE_TIME_COLUMN_WIDTH)
                        .fillMaxHeight()
                ) {
                    for (pairIndex in 0 until pairCount) {
                        val startSec = pairIndex * 2 + 1
                        val endSec = startSec + 1
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(SCHEDULE_SECTION_HEIGHT * 2)
                                .drawBehind {
                                    drawLine(
                                        color = gridLineColor,
                                        start = Offset(size.width, 0f),
                                        end = Offset(size.width, size.height),
                                        strokeWidth = strokeWidthPx
                                    )
                                    if (pairIndex < pairCount - 1) {
                                        drawLine(
                                            color = gridLineColor,
                                            start = Offset(0f, size.height),
                                            end = Offset(size.width, size.height),
                                            strokeWidth = strokeWidthPx
                                        )
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$startSec-$endSec",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }

                // 右侧 7 天课程网格
                Layout(
                    content = {
                        placedCourses.forEach { item ->
                            JwglxtScheduleCourseBlock(
                                entry = item.entry,
                                hasConflict = item.hasConflict,
                                onClick = { onCourseClick(item.entry) }
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .drawBehind {
                            val cellWidth = size.width / 7f
                            if (todayWeekday != null && todayWeekday in 1..7) {
                                val todayIndex = todayWeekday - 1
                                drawRect(
                                    color = todayColumnBgColor,
                                    topLeft = Offset(todayIndex * cellWidth, 0f),
                                    size = Size(cellWidth, size.height)
                                )
                            }
                            for (day in 1..6) {
                                val x = day * cellWidth
                                drawLine(
                                    color = gridLineColor,
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = strokeWidthPx
                                )
                            }
                            for (pair in 1 until pairCount) {
                                val y = pair * 2 * sectionHeightPx
                                drawLine(
                                    color = gridLineColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = strokeWidthPx
                                )
                            }
                            if (todayWeekday != null && currentSectionPosition != null) {
                                val y = (currentSectionPosition * sectionHeightPx)
                                    .coerceIn(0f, size.height)
                                drawLine(
                                    color = currentSectionAccentColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = accentLineWidthPx
                                )
                                if (todayWeekday in 1..7) {
                                    val dotX = (todayWeekday - 1) * cellWidth
                                    drawCircle(
                                        color = currentSectionAccentColor,
                                        radius = accentDotRadiusPx,
                                        center = Offset(dotX, y)
                                    )
                                }
                            }
                        }
                ) { measurables, constraints ->
                    val cellWidth = constraints.maxWidth / 7f
                    val placeables = measurables.mapIndexed { index, measurable ->
                        val item = placedCourses[index]
                        val colStart = (item.columnIndex * cellWidth).roundToInt()
                        val colWidth = ((item.columnIndex + 1) * cellWidth).roundToInt() - colStart
                        val subWidth = colWidth.toFloat() / item.subColumnCount
                        val subStart = (item.subColumnIndex * subWidth).roundToInt()
                        val subEnd = ((item.subColumnIndex + 1) * subWidth).roundToInt()
                        val widthPx = (subEnd - subStart).coerceAtLeast(1)

                        val topPx = ((item.entry.startSection - 1) * sectionHeightPx).roundToInt()
                        val bottomPx = (item.entry.endSection * sectionHeightPx).roundToInt()
                        val heightPx = (bottomPx - topPx).coerceAtLeast(1)

                        measurable.measure(Constraints.fixed(widthPx, heightPx))
                    }

                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeables.forEachIndexed { index, placeable ->
                            val item = placedCourses[index]
                            val colStart = (item.columnIndex * cellWidth).roundToInt()
                            val colWidth = ((item.columnIndex + 1) * cellWidth).roundToInt() - colStart
                            val subWidth = colWidth.toFloat() / item.subColumnCount
                            val subStart = (item.subColumnIndex * subWidth).roundToInt()
                            val x = colStart + subStart
                            val y = ((item.entry.startSection - 1) * sectionHeightPx).roundToInt()
                            placeable.placeRelative(x, y)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 单个教务课表课程色块：展示课程名、教室与教师，点击查看完整详情。
 */
@Composable
private fun JwglxtScheduleCourseBlock(
    entry: JwglxtScheduleEntry,
    hasConflict: Boolean = false,
    onClick: () -> Unit
) {
    val isDarkTheme = LocalIsDarkTheme.current
    val colorMaps = ScheduleGridStyle.DEFAULT_COLOR_MAPS
    val colorIndex = remember(entry.courseCode, entry.courseName) {
        val key = entry.courseCode?.takeIf { it.isNotBlank() } ?: entry.courseName
        (key.hashCode() and 0x7FFFFFFF) % colorMaps.size
    }
    val baseDual = colorMaps[colorIndex]
    val blockColor = if (isDarkTheme) baseDual.dark else baseDual.light
    val effectiveBackground = blockColor.compositeOver(MaterialTheme.colorScheme.surface)
    val textColors = rememberCourseTextColors(
        background = effectiveBackground,
        mode = CourseTextColorModeProto.COURSE_TEXT_COLOR_TONAL,
        globalColor = null,
        tintStrength = 0.8f,
        contrastTarget = 6.0f,
        sourceColor = blockColor
    )

    val shape = RoundedCornerShape(6.dp)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(1.5.dp)
            .clip(shape)
            .background(blockColor)
            .clickable(onClick = onClick)
    ) {
        val density = LocalDensity.current
        val baseTextStyle = LocalTextStyle.current

        val courseNameStyle = baseTextStyle.merge(
            TextStyle(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 1.15.em,
                lineBreak = LineBreak.Simple
            )
        )
        val roomStyle = baseTextStyle.merge(
            TextStyle(
                fontSize = 9.5.sp,
                lineHeight = 1.1.em
            )
        )
        val teacherStyle = baseTextStyle.merge(
            TextStyle(
                fontSize = 9.sp,
                lineHeight = 1.1.em
            )
        )

        val horizontalPaddingPx = with(density) { 3.dp.roundToPx() * 2 }
        val verticalPaddingPx = with(density) { 4.dp.roundToPx() * 2 }
        val contentWidthPx = (constraints.maxWidth - horizontalPaddingPx).coerceAtLeast(1)
        val contentHeightPx = (constraints.maxHeight - verticalPaddingPx).coerceAtLeast(0)
        val contentWidthDp = with(density) { contentWidthPx.toDp() }
        val allowSecondary = maxHeight >= 40.dp && maxWidth >= 26.dp && contentWidthDp >= 18.dp
        val itemSpacingPx = with(density) { 2.dp.toPx() }

        val roomCandidate = entry.classroom?.takeIf { it.isNotBlank() }
        val teacherCandidate = entry.teacher?.takeIf { it.isNotBlank() }

        val textPlan = rememberCourseBlockTextPlan(
            courseName = entry.courseName,
            courseNameStyle = courseNameStyle,
            contentWidthPx = contentWidthPx,
            contentHeightPx = contentHeightPx.toFloat(),
            allowSecondary = allowSecondary,
            locationStyle = roomStyle,
            hasLocation = roomCandidate != null,
            teacherStyle = teacherStyle,
            hasTeacher = teacherCandidate != null,
            itemSpacingPx = itemSpacingPx
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = entry.courseName,
                color = textColors.primary,
                maxLines = textPlan.courseNameMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                style = courseNameStyle
            )
            if (textPlan.showLocation && roomCandidate != null) {
                Text(
                    text = roomCandidate,
                    color = textColors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = roomStyle
                )
            }
            if (textPlan.showTeacher && teacherCandidate != null) {
                Text(
                    text = teacherCandidate,
                    color = textColors.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = teacherStyle
                )
            }
        }

        if (hasConflict) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(2.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )
        }
    }
}

/**
 * 点击教务课表课程块后弹出的底部详情面板。
 *
 * 展示课程名、教师、教室、校区、周次、学分与教学班。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JwglxtScheduleDetailBottomSheet(
    entry: JwglxtScheduleEntry,
    onDismissRequest: () -> Unit
) {
    val classIcon = vectorResource(Res.drawable.class_24px)
    val personIcon = vectorResource(Res.drawable.person_24px)
    val locationIcon = vectorResource(Res.drawable.location_on_24px)
    val campusIcon = vectorResource(Res.drawable.school_24px)
    val calendarIcon = vectorResource(Res.drawable.calendar_today_24px)
    val scheduleIcon = vectorResource(Res.drawable.schedule_24px)
    val creditIcon = vectorResource(Res.drawable.award_star_24px)
    val classGroupIcon = vectorResource(Res.drawable.people_alt_24px)

    val weekdayName = WEEKDAY_TITLES.getOrNull(entry.weekday - 1) ?: "第${entry.weekday}天"
    val sectionText = if (entry.startSection == entry.endSection) {
        "第${entry.startSection}节"
    } else {
        "第${entry.startSection}-${entry.endSection}节"
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(topStart = YouKeRadius.sheet, topEnd = YouKeRadius.sheet),
        dragHandle = { BottomSheetDefaults.DragHandle() },
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = classIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = entry.courseName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            ScheduleDetailRow(
                icon = personIcon,
                label = "教师",
                value = entry.teacher?.takeIf { it.isNotBlank() } ?: "—"
            )
            ScheduleDetailRow(
                icon = locationIcon,
                label = "教室",
                value = entry.classroom?.takeIf { it.isNotBlank() } ?: "—"
            )
            ScheduleDetailRow(
                icon = campusIcon,
                label = "校区",
                value = entry.campus?.takeIf { it.isNotBlank() } ?: "—"
            )
            ScheduleDetailRow(
                icon = calendarIcon,
                label = "周次",
                value = entry.weekText.takeIf { it.isNotBlank() } ?: "—"
            )
            ScheduleDetailRow(
                icon = scheduleIcon,
                label = "节次",
                value = "$weekdayName $sectionText"
            )
            ScheduleDetailRow(
                icon = creditIcon,
                label = "学分",
                value = entry.credit?.takeIf { it.isNotBlank() } ?: "—"
            )
            ScheduleDetailRow(
                icon = classGroupIcon,
                label = "教学班",
                value = entry.className?.takeIf { it.isNotBlank() } ?: "—"
            )
        }
    }
}

@Composable
private fun ScheduleDetailRow(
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
