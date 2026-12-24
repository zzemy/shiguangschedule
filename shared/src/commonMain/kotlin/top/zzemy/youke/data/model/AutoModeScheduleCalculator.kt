package top.zzemy.youke.data.model

/**
 * 毫秒级时间区间，表示 `[startMillis, endMillis)`。
 */
data class TimeInterval(
    val startMillis: Long,
    val endMillis: Long,
)

/**
 * 将开关状态与枚举映射为有效自动模式；关闭时返回 `null`。
 */
fun resolveEffectiveAutoMode(
    autoModeEnabled: Boolean,
    autoControlMode: AutoControlMode,
): AutoControlMode? = if (autoModeEnabled) autoControlMode else null

/**
 * 纯逻辑自动模式日程区间计算器，负责合并重叠/相邻课程、施加时间偏移并推算当前激活状态与下次闹钟时刻。
 */
object AutoModeScheduleCalculator {

    private const val MILLIS_PER_MINUTE = 60_000L

    /**
     * 合并重叠或相邻的原始课程区间，施加提前进入/延后退出偏移后再次合并。
     */
    fun buildOffsetBlocks(
        rawIntervals: List<TimeInterval>,
        offset: AutoModeOffset,
    ): List<TimeInterval> {
        val sorted = rawIntervals
            .filter { it.endMillis > it.startMillis }
            .sortedBy { it.startMillis }

        val merged = mergeIntervals(sorted)

        val startOffsetMillis = offset.start.toLong() * MILLIS_PER_MINUTE
        val endOffsetMillis = offset.end.toLong() * MILLIS_PER_MINUTE

        val offsetBlocks = merged.map { interval ->
            val alarmStart = interval.startMillis - startOffsetMillis
            val alarmEndRaw = interval.endMillis + endOffsetMillis
            val alarmEnd = if (alarmEndRaw < alarmStart) alarmStart else alarmEndRaw
            TimeInterval(alarmStart, alarmEnd)
        }.filter { it.endMillis > it.startMillis }
            .sortedBy { it.startMillis }

        return mergeIntervals(offsetBlocks)
    }

    private fun mergeIntervals(sorted: List<TimeInterval>): List<TimeInterval> {
        val result = mutableListOf<TimeInterval>()
        for (interval in sorted) {
            if (result.isEmpty() || interval.startMillis > result.last().endMillis) {
                result.add(interval)
            } else if (interval.endMillis > result.last().endMillis) {
                result[result.lastIndex] = result.last().copy(endMillis = interval.endMillis)
            }
        }
        return result
    }

    /**
     * 判断 [referenceMillis] 是否落任一区间内，支持可选的提前容差 [earlyStartGraceMillis]。
     */
    fun isInActiveBlock(
        blocks: List<TimeInterval>,
        referenceMillis: Long,
        earlyStartGraceMillis: Long = 0L,
    ): Boolean {
        return blocks.any { interval ->
            val effectiveStart = if (earlyStartGraceMillis > 0L) {
                interval.startMillis - earlyStartGraceMillis
            } else {
                interval.startMillis
            }
            referenceMillis >= effectiveStart && referenceMillis < interval.endMillis
        }
    }

    /**
     * 查找 [referenceMillis] 之后最近一次开启与最近一次关闭闹钟时刻。
     */
    fun findNextAlarmTimes(
        blocks: List<TimeInterval>,
        referenceMillis: Long,
    ): Pair<Long?, Long?> {
        var nextStartAlarm: Long? = null
        var nextEndAlarm: Long? = null
        for (interval in blocks) {
            if (interval.endMillis > referenceMillis) {
                if (interval.startMillis > referenceMillis &&
                    (nextStartAlarm == null || interval.startMillis < nextStartAlarm)
                ) {
                    nextStartAlarm = interval.startMillis
                }
                if (nextEndAlarm == null || interval.endMillis < nextEndAlarm) {
                    nextEndAlarm = interval.endMillis
                }
            }
        }
        return Pair(nextStartAlarm, nextEndAlarm)
    }
}
