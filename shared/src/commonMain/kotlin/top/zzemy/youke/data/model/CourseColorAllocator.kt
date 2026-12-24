package top.zzemy.youke.data.model

import top.zzemy.youke.data.db.main.Course

/**
 * 确定性的课程配色分配器。
 *
 * 规则：
 * - 同名课程（按 `trim()` 归一化）复用同一颜色索引；
 * - 新课程优先分配尚未被其他课程使用的颜色索引；
 * - 当颜色池已全部被占用时，选择当前被不同课程使用次数最少的颜色索引（次数相同时取最小下标）。
 */
object CourseColorAllocator {

    /**
     * 从现有课程列表构建 `课程名 -> 颜色索引` 映射（仅保留合法区间 `0 until poolSize` 内的颜色）。
     */
    fun buildCourseColorMap(
        courses: List<Course>,
        poolSize: Int
    ): Map<String, Int> {
        val safePoolSize = poolSize.coerceAtLeast(1)
        val result = LinkedHashMap<String, Int>()
        for (course in courses) {
            val trimmedName = course.name.trim()
            if (trimmedName.isEmpty() || trimmedName in result) continue
            if (course.colorInt in 0 until safePoolSize) {
                result[trimmedName] = course.colorInt
            }
        }
        return result
    }

    /**
     * 基于已有 `课程名 -> 颜色索引` 映射，为单个课程名分配确定性的颜色索引。
     */
    fun allocateColor(
        existingNameToColor: Map<String, Int>,
        courseName: String,
        poolSize: Int
    ): Int {
        val safePoolSize = poolSize.coerceAtLeast(1)
        val trimmedName = courseName.trim()
        if (trimmedName.isNotEmpty()) {
            val existing = existingNameToColor[trimmedName]
            if (existing != null && existing in 0 until safePoolSize) {
                return existing
            }
        }

        val usageCounts = IntArray(safePoolSize)
        val seenNames = HashSet<String>()
        for ((name, colorInt) in existingNameToColor) {
            val key = name.trim()
            if (key.isEmpty() || !seenNames.add(key)) continue
            if (colorInt in 0 until safePoolSize) {
                usageCounts[colorInt]++
            }
        }

        var bestIndex = 0
        var bestCount = usageCounts[0]
        for (i in 1 until safePoolSize) {
            val count = usageCounts[i]
            if (count < bestCount) {
                bestCount = count
                bestIndex = i
            }
        }
        return bestIndex
    }

    /**
     * 基于已有 `课程名 -> 颜色索引` 映射，为一组待分配课程名依次分配颜色索引。
     * 返回 `归一化课程名 -> 分配的颜色索引` 映射。
     */
    fun allocateColors(
        existingNameToColor: Map<String, Int>,
        courseNames: List<String>,
        poolSize: Int
    ): Map<String, Int> {
        val safePoolSize = poolSize.coerceAtLeast(1)
        val workingMap = LinkedHashMap<String, Int>()
        for ((name, colorInt) in existingNameToColor) {
            val key = name.trim()
            if (key.isNotEmpty() && key !in workingMap && colorInt in 0 until safePoolSize) {
                workingMap[key] = colorInt
            }
        }

        val assigned = LinkedHashMap<String, Int>()
        for (rawName in courseNames) {
            val key = rawName.trim()
            if (key.isEmpty()) continue
            val color = workingMap[key] ?: allocateColor(workingMap, key, safePoolSize).also {
                workingMap[key] = it
            }
            assigned[key] = color
        }
        return assigned
    }

    /**
     * 检查课程列表中是否存在不同课程颜色重复、同名课程颜色不一致或越界颜色。
     */
    fun hasDuplicateCourseColors(
        courses: List<Course>,
        poolSize: Int
    ): Boolean {
        val safePoolSize = poolSize.coerceAtLeast(1)
        val usedColors = HashSet<Int>()
        val grouped = courses.groupBy { it.name.trim() }
        for ((name, items) in grouped) {
            if (name.isEmpty()) continue
            val distinctColors = items.map { it.colorInt }.distinct()
            if (distinctColors.size > 1) return true
            val color = distinctColors.first()
            if (color !in 0 until safePoolSize) return true
            if (!usedColors.add(color)) return true
        }
        return false
    }

    /**
     * 规划课表全量重排颜色的变更集。
     *
     * 按课程名分组：
     * 1. 若同一课程名下所有实例已有一致且合法的颜色，且该颜色尚未被其他课程名占用，则优先保留以减少对手动配色的改动；
     * 2. 对发生冲突、组内颜色不一致或越界的课程名，使用 [allocateColor] 重新分配互不重复（或最少使用）的颜色；
     * 3. 仅返回 `colorInt` 实际发生变化的 `courseId -> newColorInt` 映射。
     */
    fun planAutoAssignDistinctColors(
        courses: List<Course>,
        poolSize: Int
    ): Map<String, Int> {
        if (courses.isEmpty()) return emptyMap()
        val safePoolSize = poolSize.coerceAtLeast(1)

        val groups = LinkedHashMap<String, MutableList<Course>>()
        for (course in courses) {
            val key = course.name.trim().ifEmpty { "__unnamed__:${course.id}" }
            groups.getOrPut(key) { mutableListOf() }.add(course)
        }

        val assignedByGroup = LinkedHashMap<String, Int>()
        val claimedColors = HashSet<Int>()
        val pendingGroups = mutableListOf<String>()

        for ((groupKey, groupCourses) in groups) {
            val distinctColors = groupCourses.map { it.colorInt }.distinct()
            val singleColor = distinctColors.singleOrNull()
            if (singleColor != null && singleColor in 0 until safePoolSize && claimedColors.add(singleColor)) {
                assignedByGroup[groupKey] = singleColor
            } else {
                pendingGroups.add(groupKey)
            }
        }

        for (groupKey in pendingGroups) {
            val allocated = allocateColor(assignedByGroup, groupKey, safePoolSize)
            assignedByGroup[groupKey] = allocated
        }

        val updates = LinkedHashMap<String, Int>()
        for ((groupKey, groupCourses) in groups) {
            val targetColor = assignedByGroup.getValue(groupKey)
            for (course in groupCourses) {
                if (course.colorInt != targetColor) {
                    updates[course.id] = targetColor
                }
            }
        }
        return updates
    }
}
