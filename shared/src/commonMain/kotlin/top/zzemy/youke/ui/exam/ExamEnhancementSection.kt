package top.zzemy.youke.ui.exam

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.zzemy.youke.ui.theme.YouKeElevation
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeStroke
import top.zzemy.youke.data.api.exam.ExamArrangementChange
import top.zzemy.youke.data.api.exam.ExamImportItem
import top.zzemy.youke.data.api.exam.ExamMatcher
import top.zzemy.youke.data.api.exam.JwglxtSchedule
import top.zzemy.youke.data.db.main.ScheduleEvent
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.painterResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.arrow_drop_down_24px
import youke.shared.generated.resources.close_24px
import youke.shared.generated.resources.person_24px

/**
 * 教务页顶部个人信息摘要模型。
 */
internal data class StudentProfileInfo(
    val name: String? = null,
    val studentId: String? = null,
    val college: String? = null,
    val major: String? = null,
    val className: String? = null,
    val grade: String? = null
) {
    val hasAnyField: Boolean
        get() = listOfNotNull(name, studentId, college, major, className, grade)
            .any { it.isNotBlank() }

    /** 收起态展示标题，优先「姓名 · 专业」。 */
    val collapsedTitle: String
        get() {
            val primary = listOfNotNull(
                name?.takeIf { it.isNotBlank() },
                major?.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            if (primary.isNotBlank()) return primary
            return studentId?.takeIf { it.isNotBlank() }?.let { "学号 $it" }
                ?: className?.takeIf { it.isNotBlank() }
                ?: college?.takeIf { it.isNotBlank() }
                ?: ""
        }
}

/**
 * 按优先级合并课表 `xsxx` 与已保存的登录学号，生成个人信息模型。
 */
internal fun resolveStudentProfile(
    loggedIn: Boolean,
    schedule: JwglxtSchedule?,
    savedStudentId: String?
): StudentProfileInfo? {
    if (!loggedIn) return null
    val rawGrade = schedule?.grade?.trim()?.takeIf { it.isNotEmpty() }
    val formattedGrade = rawGrade?.let { value ->
        if (value.all { it.isDigit() } && value.length == 4) "${value}级" else value
    }
    val profile = StudentProfileInfo(
        name = schedule?.studentName?.trim()?.takeIf { it.isNotEmpty() },
        studentId = schedule?.studentId?.trim()?.takeIf { it.isNotEmpty() }
            ?: savedStudentId?.trim()?.takeIf { it.isNotEmpty() },
        college = schedule?.college?.trim()?.takeIf { it.isNotEmpty() },
        major = schedule?.major?.trim()?.takeIf { it.isNotEmpty() },
        className = schedule?.className?.trim()?.takeIf { it.isNotEmpty() },
        grade = formattedGrade
    )
    return profile.takeIf { it.hasAnyField }
}

/**
 * 教务页顶部个人信息卡：点击可展开/收起，收起时仅展示「姓名 · 专业」。
 */
@Composable
internal fun StudentProfileCard(
    profile: StudentProfileInfo,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    OutlinedCard(
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.person_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = profile.collapsedTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painter = painterResource(Res.drawable.arrow_drop_down_24px),
                    contentDescription = if (expanded) "收起个人信息" else "展开个人信息",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(if (expanded) 180f else 0f)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    profile.name?.let { ProfileFieldRow(label = "姓名", value = it) }
                    profile.studentId?.let { ProfileFieldRow(label = "学号", value = it) }
                    profile.college?.let { ProfileFieldRow(label = "学院", value = it) }
                    profile.major?.let { ProfileFieldRow(label = "专业", value = it) }
                    profile.className?.let { ProfileFieldRow(label = "班级", value = it) }
                    profile.grade?.let { ProfileFieldRow(label = "年级", value = it) }
                }
            }
        }
    }
}

@Composable
private fun ProfileFieldRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(40.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * 考试倒计时候选条目的统一轻量模型（合并在线列表与本地已导入考试）。
 */
internal data class ExamCountdownCandidate(
    val courseName: String,
    val date: String,
    val startTime: String?,
    val endTime: String?,
    val location: String?
)

/**
 * 下一场考试摘要与倒计时信息。
 */
internal data class NextExamCountdownInfo(
    val courseName: String,
    val formattedDateTime: String,
    val location: String,
    val remainingText: String
)

/**
 * 列表项左侧倒计时标签信息（例如 `D-3`、`今天`）。
 */
internal data class ExamDayBadgeInfo(
    val label: String,
    val daysUntil: Int
)

/**
 * 合并同步列表与本地已导入考试列表，去重后返回候选考试集合。
 */
internal fun mergeCountdownCandidates(
    syncedExams: List<ExamImportItem>,
    importedExams: List<ScheduleEvent>
): List<ExamCountdownCandidate> {
    val result = mutableListOf<ExamCountdownCandidate>()
    val seenKeys = HashSet<String>()

    fun dedupKey(name: String, date: String, startTime: String?): String =
        "${ExamMatcher.normalizeCourseName(name)}|${date.trim()}|${startTime?.trim().orEmpty()}"

    for (exam in syncedExams) {
        val key = dedupKey(exam.courseName, exam.date, exam.startTime)
        if (seenKeys.add(key)) {
            val room = listOfNotNull(
                exam.campus?.trim()?.takeIf { it.isNotEmpty() },
                exam.location?.trim()?.takeIf { it.isNotEmpty() }
            ).distinct().joinToString(" ").ifBlank { null }
            result += ExamCountdownCandidate(
                courseName = exam.courseName.trim(),
                date = exam.date.trim(),
                startTime = exam.startTime?.trim()?.takeIf { it.isNotEmpty() },
                endTime = exam.endTime?.trim()?.takeIf { it.isNotEmpty() },
                location = room
            )
        }
    }

    for (event in importedExams) {
        val key = dedupKey(event.title, event.date, event.startTime)
        if (seenKeys.add(key)) {
            result += ExamCountdownCandidate(
                courseName = event.title.trim(),
                date = event.date.trim(),
                startTime = event.startTime?.trim()?.takeIf { it.isNotEmpty() },
                endTime = event.endTime?.trim()?.takeIf { it.isNotEmpty() },
                location = event.location?.trim()?.takeIf { it.isNotEmpty() }
            )
        }
    }

    return result
}

/**
 * 查找尚未开考的最近一场考试，并计算倒计时展示文案。
 */
internal fun findNextUpcomingExam(
    candidates: List<ExamCountdownCandidate>,
    nowDateTime: LocalDateTime,
    timeZone: TimeZone = TimeZone.currentSystemDefault()
): NextExamCountdownInfo? {
    if (candidates.isEmpty()) return null
    val nowMillis = nowDateTime.toInstant(timeZone).toEpochMilliseconds()

    var nearest: Triple<ExamCountdownCandidate, LocalDateTime, Long>? = null
    for (candidate in candidates) {
        val parsedDate = parseIsoLocalDateOrNull(candidate.date) ?: continue
        val parsedTime = parseLocalTimeOrNull(candidate.startTime) ?: LocalTime(0, 0)
        val examDateTime = LocalDateTime(parsedDate, parsedTime)
        val examMillis = examDateTime.toInstant(timeZone).toEpochMilliseconds()
        val diffMillis = examMillis - nowMillis
        if (diffMillis <= 0L) continue

        if (nearest == null || diffMillis < nearest.third) {
            nearest = Triple(candidate, examDateTime, diffMillis)
        }
    }

    val (exam, examDateTime, diffMillis) = nearest ?: return null
    val monthDay = "${examDateTime.month.number}月${examDateTime.day}日"
    val timeText = exam.startTime?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()

    return NextExamCountdownInfo(
        courseName = exam.courseName,
        formattedDateTime = "$monthDay$timeText",
        location = exam.location?.takeIf { it.isNotBlank() } ?: "考场待定",
        remainingText = formatExamCountdownRemaining(diffMillis)
    )
}

/**
 * 格式化距开考剩余时间：
 * - `>= 1 天`：距开考还有 X 天 Y 小时
 * - `< 1 天 && >= 1 小时`：距开考还有 X 小时
 * - `< 1 小时`：距开考还有 X 分钟
 */
internal fun formatExamCountdownRemaining(diffMillis: Long): String {
    val totalMinutes = (diffMillis / 60_000L).coerceAtLeast(1L)
    val totalHours = totalMinutes / 60L
    val days = totalHours / 24L
    val hours = totalHours % 24L
    return when {
        days >= 1L -> "距开考还有 ${days} 天 ${hours} 小时"
        totalHours >= 1L -> "距开考还有 ${totalHours} 小时"
        else -> "距开考还有 ${totalMinutes} 分钟"
    }
}

/**
 * 计算考试日期相对今天的列表左侧倒计时小标签（如 `D-3`、`今天`、`已结束`）。
 */
internal fun computeExamDayBadge(dateStr: String, today: LocalDate): ExamDayBadgeInfo? {
    val examDate = parseIsoLocalDateOrNull(dateStr) ?: return null
    val daysDiff = (examDate.toEpochDays() - today.toEpochDays()).toInt()
    val label = when {
        daysDiff > 0 -> "D-$daysDiff"
        daysDiff == 0 -> "今天"
        else -> "已结束"
    }
    return ExamDayBadgeInfo(label = label, daysUntil = daysDiff)
}

private fun parseIsoLocalDateOrNull(raw: String): LocalDate? {
    val trimmed = raw.trim()
    if (trimmed.length < 10) return null
    return runCatching { LocalDate.parse(trimmed.take(10)) }.getOrNull()
}

private fun parseLocalTimeOrNull(raw: String?): LocalTime? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val parts = trimmed.split(':')
    if (parts.size < 2) return null
    val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return LocalTime(hour, minute)
}

/**
 * 考试 Tab 顶部「下一场考试」倒计时卡片。
 */
@Composable
internal fun NextExamCountdownCard(
    info: NextExamCountdownInfo,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = YouKeElevation.none),
        border = BorderStroke(
            width = YouKeStroke.hairline,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = YouKeStroke.borderAlpha)
        ),
        shape = RoundedCornerShape(YouKeRadius.cardLarge),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "下一场考试",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = info.remainingText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }

            Text(
                text = info.courseName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "时间：${info.formattedDateTime}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = "考场：${info.location}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * 考试列表项左侧的倒计时小标签（例如 `D-3`、`今天`）。
 */
@Composable
internal fun ExamCountdownBadge(
    badge: ExamDayBadgeInfo,
    modifier: Modifier = Modifier
) {
    val (bgColor, fgColor) = when {
        badge.daysUntil in 0..2 ->
            MaterialTheme.colorScheme.error.copy(alpha = 0.10f) to MaterialTheme.colorScheme.error
        badge.daysUntil in 3..7 ->
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) to MaterialTheme.colorScheme.primary
        badge.daysUntil > 7 ->
            MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
        else ->
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f) to MaterialTheme.colorScheme.outline
    }

    Box(
        modifier = modifier
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = badge.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fgColor,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

/**
 * 考试 Tab 顶部醒目的考试安排变更提示条，支持点击展开查看每项「旧 -> 新」明细。
 */
@Composable
internal fun ExamArrangementChangeBanner(
    changes: List<ExamArrangementChange>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (changes.isEmpty()) return
    var expanded by rememberSaveable(changes.size) { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${changes.size} 场考试安排有变更",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (expanded) "点击收起变更详情" else "点击展开查看变更前后对比",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                    )
                }
                Icon(
                    painter = painterResource(Res.drawable.arrow_drop_down_24px),
                    contentDescription = if (expanded) "收起" else "展开",
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(if (expanded) 180f else 0f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(Res.drawable.close_24px),
                        contentDescription = "关闭变更提示",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.2f)
                    )
                    changes.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val title = buildString {
                                append(item.courseName)
                                item.courseCode?.takeIf { it.isNotBlank() }?.let { code ->
                                    append("（$code）")
                                }
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            item.fieldChanges.forEach { field ->
                                Text(
                                    text = "${field.fieldLabel}：${field.oldValue} → ${field.newValue}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
