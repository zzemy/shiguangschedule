package top.zzemy.youke.data.model

import top.zzemy.youke.data.db.main.TimeSlot

/**
 * 南京邮电大学标准作息时间定义（1-12 节，无第 13 节）及历史错误默认作息签名。
 */
object NjuptTimeSlots {

    /**
     * 单个节次的标准签名（用于校验与迁移比对）。
     */
    data class SectionSignature(
        val number: Int,
        val startTime: String,
        val endTime: String
    )

    /**
     * 南邮标准 1-12 节分钟区间（0 点起算），索引 0 对应第 1 节。
     */
    val STANDARD_SECTION_RANGES: List<Pair<Int, Int>> = listOf(
        8 * 60 to 8 * 60 + 45,          // 第 1 节 08:00-08:45
        8 * 60 + 50 to 9 * 60 + 35,     // 第 2 节 08:50-09:35
        9 * 60 + 50 to 10 * 60 + 35,    // 第 3 节 09:50-10:35
        10 * 60 + 40 to 11 * 60 + 25,   // 第 4 节 10:40-11:25
        11 * 60 + 30 to 12 * 60 + 15,   // 第 5 节 11:30-12:15
        13 * 60 + 45 to 14 * 60 + 30,   // 第 6 节 13:45-14:30
        14 * 60 + 35 to 15 * 60 + 20,   // 第 7 节 14:35-15:20
        15 * 60 + 35 to 16 * 60 + 20,   // 第 8 节 15:35-16:20
        16 * 60 + 25 to 17 * 60 + 10,   // 第 9 节 16:25-17:10
        18 * 60 + 30 to 19 * 60 + 15,   // 第 10 节 18:30-19:15
        19 * 60 + 25 to 20 * 60 + 10,   // 第 11 节 19:25-20:10
        20 * 60 + 20 to 21 * 60 + 5     // 第 12 节 20:20-21:05
    )

    /**
     * 南邮标准 1-12 节时间签名。
     */
    val STANDARD_SECTION_SIGNATURES: List<SectionSignature> =
        STANDARD_SECTION_RANGES.mapIndexed { index, (startMin, endMin) ->
            SectionSignature(
                number = index + 1,
                startTime = formatMinutes(startMin),
                endTime = formatMinutes(endMin)
            )
        }

    /**
     * 旧版错误默认 13 节作息签名（1-5 节同标准，6-13 节为旧版错误默认时间）。
     */
    val LEGACY_13_SECTION_SIGNATURE: List<SectionSignature> = listOf(
        SectionSignature(1, "08:00", "08:45"),
        SectionSignature(2, "08:50", "09:35"),
        SectionSignature(3, "09:50", "10:35"),
        SectionSignature(4, "10:40", "11:25"),
        SectionSignature(5, "11:30", "12:15"),
        SectionSignature(6, "14:00", "14:45"),
        SectionSignature(7, "14:50", "15:35"),
        SectionSignature(8, "15:45", "16:30"),
        SectionSignature(9, "16:35", "17:20"),
        SectionSignature(10, "18:30", "19:15"),
        SectionSignature(11, "19:20", "20:05"),
        SectionSignature(12, "20:10", "20:55"),
        SectionSignature(13, "21:10", "21:55")
    )

    /**
     * 旧版错误默认 12 节作息签名（不含第 13 节，但 1-5 节同标准且 6-12 节为旧版错误默认时间）。
     */
    val LEGACY_12_SECTION_SIGNATURE: List<SectionSignature> = LEGACY_13_SECTION_SIGNATURE.take(12)

    /**
     * 生成绑定到指定 [timeTableId] 的南邮标准 1-12 节 [TimeSlot] 列表。
     */
    fun defaultTimeSlots(timeTableId: String): List<TimeSlot> =
        STANDARD_SECTION_SIGNATURES.map { sig ->
            TimeSlot(
                timeTableId = timeTableId,
                number = sig.number,
                startTime = sig.startTime,
                endTime = sig.endTime
            )
        }

    /**
     * 获取指定节次（1..12）的起止分钟区间（0 点起算）。
     */
    fun sectionMinuteRange(section: Int): Pair<Int, Int>? =
        STANDARD_SECTION_RANGES.getOrNull(section - 1)

    /**
     * 判断 [slots] 是否精确匹配旧版默认作息签名（13 节旧默认或 12 节旧默认）。
     * 只要任意一节被用户自定义修改（时间、节数或编号不一致），均返回 false。
     */
    fun matchesLegacyDefaultSignature(slots: List<TimeSlot>): Boolean {
        val sorted = slots.sortedBy { it.number }
        return matchesSignature(sorted, LEGACY_13_SECTION_SIGNATURE) ||
            matchesSignature(sorted, LEGACY_12_SECTION_SIGNATURE)
    }

    /**
     * 若 [slots] 精确匹配旧版默认作息签名，则返回迁移后的 12 节标准作息（保留原 1-12 节别名）；否则返回 null。
     */
    fun migrateLegacyTimeSlotsIfMatched(
        timeTableId: String,
        slots: List<TimeSlot>
    ): List<TimeSlot>? {
        if (!matchesLegacyDefaultSignature(slots)) return null
        val aliasByNumber = slots.associate { it.number to it.alias }
        return defaultTimeSlots(timeTableId).map { slot ->
            val existingAlias = aliasByNumber[slot.number]
            if (existingAlias != null) slot.copy(alias = existingAlias) else slot
        }
    }

    private fun matchesSignature(
        sortedSlots: List<TimeSlot>,
        expected: List<SectionSignature>
    ): Boolean {
        if (sortedSlots.size != expected.size) return false
        return sortedSlots.zip(expected).all { (slot, sig) ->
            slot.number == sig.number &&
                slot.startTime.trim() == sig.startTime &&
                slot.endTime.trim() == sig.endTime
        }
    }

    private fun formatMinutes(totalMinutes: Int): String {
        val h = (totalMinutes / 60).toString().padStart(2, '0')
        val m = (totalMinutes % 60).toString().padStart(2, '0')
        return "$h:$m"
    }
}
