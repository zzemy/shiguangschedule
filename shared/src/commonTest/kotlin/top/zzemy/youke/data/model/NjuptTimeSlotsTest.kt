package top.zzemy.youke.data.model

import top.zzemy.youke.data.db.main.TimeSlot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NjuptTimeSlotsTest {

    @Test
    fun standardTimeSlotsContainExact12NjuptSectionsWithout13th() {
        assertEquals(12, NjuptTimeSlots.STANDARD_SECTION_RANGES.size)
        val slots = NjuptTimeSlots.defaultTimeSlots("table-1")
        assertEquals(12, slots.size)
        assertEquals((1..12).toList(), slots.map { it.number })
        assertNull(NjuptTimeSlots.sectionMinuteRange(13))

        val expected = listOf(
            "08:00" to "08:45",
            "08:50" to "09:35",
            "09:50" to "10:35",
            "10:40" to "11:25",
            "11:30" to "12:15",
            "13:45" to "14:30",
            "14:35" to "15:20",
            "15:35" to "16:20",
            "16:25" to "17:10",
            "18:30" to "19:15",
            "19:25" to "20:10",
            "20:20" to "21:05"
        )
        assertEquals(expected, slots.map { it.startTime to it.endTime })
    }

    @Test
    fun legacySignatureMatchesOnlyExactLegacy13Or12AndRejectsStandardOrCustom() {
        val legacy13 = NjuptTimeSlots.LEGACY_13_SECTION_SIGNATURE.map {
            TimeSlot(timeTableId = "t1", number = it.number, startTime = it.startTime, endTime = it.endTime)
        }
        val legacy12 = NjuptTimeSlots.LEGACY_12_SECTION_SIGNATURE.map {
            TimeSlot(timeTableId = "t2", number = it.number, startTime = it.startTime, endTime = it.endTime)
        }
        val standard12 = NjuptTimeSlots.defaultTimeSlots("t3")

        assertTrue(NjuptTimeSlots.matchesLegacyDefaultSignature(legacy13))
        assertTrue(NjuptTimeSlots.matchesLegacyDefaultSignature(legacy12))
        assertFalse(NjuptTimeSlots.matchesLegacyDefaultSignature(standard12))

        // 任意一节被用户自定义修改后都不再匹配
        val customizedOneSlot = legacy13.map {
            if (it.number == 6) it.copy(startTime = "14:05") else it
        }
        assertFalse(NjuptTimeSlots.matchesLegacyDefaultSignature(customizedOneSlot))

        // 缺失节次或多余第 14 节均不匹配
        assertFalse(NjuptTimeSlots.matchesLegacyDefaultSignature(legacy13.dropLast(2)))
        val with14 = legacy13 + TimeSlot(timeTableId = "t1", number = 14, startTime = "22:00", endTime = "22:45")
        assertFalse(NjuptTimeSlots.matchesLegacyDefaultSignature(with14))

        // 迁移输出保留 1-12 别名并移除第 13 节
        val legacyWithAlias = legacy13.map {
            if (it.number == 10) it.copy(alias = "晚课") else it
        }
        val migrated = NjuptTimeSlots.migrateLegacyTimeSlotsIfMatched("t1", legacyWithAlias)
        assertNotNull(migrated)
        assertEquals(12, migrated.size)
        assertEquals("13:45", migrated[5].startTime)
        assertEquals("20:20", migrated[11].startTime)
        assertEquals("21:05", migrated[11].endTime)
        assertEquals("晚课", migrated[9].alias)
        assertNull(NjuptTimeSlots.migrateLegacyTimeSlotsIfMatched("t3", standard12))
    }
}
