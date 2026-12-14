package com.xingheyuzhuan.shiguangschedule.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xingheyuzhuan.shiguangschedule.data.api.exam.GradeItem
import com.xingheyuzhuan.shiguangschedule.data.api.exam.GradeSemesterResult
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.core.annotation.Named
import org.koin.core.annotation.Single

/**
 * 教务系统成绩缓存快照。
 *
 * @property fetchedAt 缓存写入时间戳（Epoch 毫秒）
 * @property grades 已缓存的课程成绩列表
 */
@Serializable
data class GradeCacheSnapshot(
    val fetchedAt: Long,
    val grades: List<GradeItem>,
    val semesterResults: List<GradeSemesterResult> = emptyList(),
    val version: Int = 1
) {
    companion object {
        /** 当前缓存数据结构版本号；低于此版本的旧缓存触发一次刷新以补齐学期与新绩点口径。 */
        const val CURRENT_VERSION = 2
    }

    /**
     * 判断缓存在指定时间点是否仍在 4 小时有效期内。
     */
    fun isFresh(nowMillis: Long, ttlMillis: Long = JwglxtGradeRepository.CACHE_TTL_MILLIS): Boolean {
        return fetchedAt > 0L && nowMillis - fetchedAt <= ttlMillis
    }
}

/**
 * 教务系统成绩缓存仓库。
 *
 * 使用独立 DataStore 文件（`jwglxt_grade.preferences_pb`）保存成绩快照 JSON，
 * 不进入 `AppSettingsModel.BACKUP_KEYS`，避免混入通用配置备份或触发 Room 数据库迁移。
 */
@Single
class JwglxtGradeRepository(
    @Named("JwglxtGrade") private val dataStore: DataStore<Preferences>
) {
    companion object {
        /** 成绩缓存新鲜度阈值：4 小时。 */
        const val CACHE_TTL_MILLIS = 4L * 60L * 60L * 1000L
    }

    private val KEY_GRADE_CACHE_JSON = stringPreferencesKey("jwglxt_grade_cache_json")
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 保存成绩列表及抓取时间戳到本地缓存。
     */
    suspend fun save(
        grades: List<GradeItem>,
        fetchedAt: Long,
        semesterResults: List<GradeSemesterResult> = emptyList()
    ) {
        val snapshot = GradeCacheSnapshot(
            fetchedAt = fetchedAt,
            grades = grades,
            semesterResults = semesterResults,
            version = GradeCacheSnapshot.CURRENT_VERSION
        )
        val serialized = json.encodeToString(snapshot)
        dataStore.edit { prefs ->
            prefs[KEY_GRADE_CACHE_JSON] = serialized
        }
    }

    /**
     * 读取本地成绩缓存；不存在或解析失败时返回 null。
     */
    suspend fun load(): GradeCacheSnapshot? {
        val raw = dataStore.data.first()[KEY_GRADE_CACHE_JSON] ?: return null
        if (raw.isBlank()) return null
        return try {
            json.decodeFromString<GradeCacheSnapshot>(raw)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 清空本地成绩缓存。
     */
    suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_GRADE_CACHE_JSON)
        }
    }
}
