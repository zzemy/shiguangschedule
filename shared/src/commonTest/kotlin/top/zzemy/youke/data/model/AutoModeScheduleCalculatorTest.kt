package top.zzemy.youke.data.model

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutoModeScheduleCalculatorTest {

    private fun minutes(min: Long): Long = min * 60_000L

    @Test
    fun resolveEffectiveAutoMode_mapsDisabledToNullAndEnabledToConfiguredMode() {
        assertNull(resolveEffectiveAutoMode(autoModeEnabled = false, autoControlMode = AutoControlMode.DND))
        assertNull(resolveEffectiveAutoMode(autoModeEnabled = false, autoControlMode = AutoControlMode.SILENT))
        assertEquals(
            AutoControlMode.DND,
            resolveEffectiveAutoMode(autoModeEnabled = true, autoControlMode = AutoControlMode.DND)
        )
        assertEquals(
            AutoControlMode.SILENT,
            resolveEffectiveAutoMode(autoModeEnabled = true, autoControlMode = AutoControlMode.SILENT)
        )
    }

    @Test
    fun fromPreferences_providesSafeDefaultsWhenAutoModeStateKeysAbsent() {
        val model = AppSettingsModel.fromPreferences(emptyPreferences(), fallbackTableId = "t1")
        assertEquals("t1", model.currentCourseTableId)
        assertNull(model.autoModeState.ringerModeBeforeSilent)
        assertFalse(model.autoModeState.autoDndActive)
    }

    @Test
    fun fromPreferences_parsesPersistedAutoModeStateKeys() {
        val prefs = mutablePreferencesOf(
            AppSettingsModel.KEY_AUTO_MODE_ENABLED to true,
            AppSettingsModel.KEY_AUTO_CONTROL_MODE to AutoControlMode.SILENT.value,
            AppSettingsModel.KEY_RINGER_MODE_BEFORE_SILENT to 2,
            AppSettingsModel.KEY_AUTO_DND_ACTIVE to true
        )
        val model = AppSettingsModel.fromPreferences(prefs, fallbackTableId = "")
        assertTrue(model.autoModeEnabled)
        assertEquals(AutoControlMode.SILENT, model.autoControlMode)
        assertEquals(2, model.autoModeState.ringerModeBeforeSilent)
        assertTrue(model.autoModeState.autoDndActive)
    }

    @Test
    fun buildOffsetBlocks_mergesOverlappingAndAdjacentAndReMergesAfterOffsets() {
        val raw = listOf(
            // 10:00-10:45 与 10:45-11:30 相邻，08:00-09:00 与 08:30-09:30 重叠
            TimeInterval(minutes(600), minutes(645)),
            TimeInterval(minutes(645), minutes(690)),
            TimeInterval(minutes(480), minutes(540)),
            TimeInterval(minutes(510), minutes(570)),
            // 09:40-09:50：无偏移时独立，加上前后各 10 分钟偏移后应与 08:00-09:30 和 10:00-11:30 合并
            TimeInterval(minutes(580), minutes(590)),
            // 无效/零长度区间应被过滤
            TimeInterval(minutes(700), minutes(700)),
            TimeInterval(minutes(750), minutes(720)),
        )

        val blocksNoOffset = AutoModeScheduleCalculator.buildOffsetBlocks(raw, AutoModeOffset(0, 0))
        assertEquals(
            listOf(
                TimeInterval(minutes(480), minutes(570)),
                TimeInterval(minutes(580), minutes(590)),
                TimeInterval(minutes(600), minutes(690)),
            ),
            blocksNoOffset
        )

        val blocksWithOffset = AutoModeScheduleCalculator.buildOffsetBlocks(
            raw,
            AutoModeOffset(start = 10, end = 10)
        )
        assertEquals(
            listOf(TimeInterval(minutes(470), minutes(700))),
            blocksWithOffset
        )
    }

    @Test
    fun buildOffsetBlocks_dropsBlockWhenNegativeOffsetsInvertInterval() {
        val raw = listOf(TimeInterval(minutes(100), minutes(110)))
        val blocks = AutoModeScheduleCalculator.buildOffsetBlocks(
            raw,
            AutoModeOffset(start = -10, end = -10)
        )
        assertTrue(blocks.isEmpty())
    }

    @Test
    fun isInActiveBlock_respectsBoundariesAndGraceWindow() {
        val blocks = listOf(
            TimeInterval(minutes(480), minutes(570)),
            TimeInterval(minutes(600), minutes(690)),
        )

        assertFalse(AutoModeScheduleCalculator.isInActiveBlock(blocks, minutes(480) - 1_000L))
        assertTrue(
            AutoModeScheduleCalculator.isInActiveBlock(
                blocks,
                minutes(480) - 3_000L,
                earlyStartGraceMillis = 5_000L
            )
        )
        assertTrue(AutoModeScheduleCalculator.isInActiveBlock(blocks, minutes(480)))
        assertTrue(AutoModeScheduleCalculator.isInActiveBlock(blocks, minutes(570) - 1L))
        assertFalse(AutoModeScheduleCalculator.isInActiveBlock(blocks, minutes(570)))
        assertFalse(AutoModeScheduleCalculator.isInActiveBlock(blocks, minutes(580)))
        assertTrue(AutoModeScheduleCalculator.isInActiveBlock(blocks, minutes(600)))
    }

    @Test
    fun findNextAlarmTimes_findsNearestStartAndEndAfterReference() {
        val blocks = listOf(
            TimeInterval(minutes(480), minutes(570)),
            TimeInterval(minutes(600), minutes(690)),
        )

        // 第一节课之前：下次开启 480，下次关闭 570
        assertEquals(
            minutes(480) to minutes(570),
            AutoModeScheduleCalculator.findNextAlarmTimes(blocks, minutes(450))
        )

        // 第一节课之中：下次开启 600，下次关闭 570
        assertEquals(
            minutes(600) to minutes(570),
            AutoModeScheduleCalculator.findNextAlarmTimes(blocks, minutes(500))
        )

        // 课间：下次开启 600，下次关闭 690
        assertEquals(
            minutes(600) to minutes(690),
            AutoModeScheduleCalculator.findNextAlarmTimes(blocks, minutes(570))
        )

        // 最后一节课之中：无后续开启，下次关闭 690
        assertEquals(
            null to minutes(690),
            AutoModeScheduleCalculator.findNextAlarmTimes(blocks, minutes(620))
        )

        // 全部结束：均为 null
        assertEquals(
            null to null,
            AutoModeScheduleCalculator.findNextAlarmTimes(blocks, minutes(690))
        )
    }
}
