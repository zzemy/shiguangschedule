package com.xingheyuzhuan.shiguangschedule.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamArrangementChange
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamImportItem
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import org.koin.core.annotation.Named
import org.koin.core.annotation.Single

/**
 * 考试安排变更快照与未读变更记录仓库。
 *
 * 使用独立 DataStore 文件（`exam_change_snapshot.preferences_pb`）存储上一次同步快照与变更明细，
 * 不进入 `AppSettingsModel.BACKUP_KEYS` 且排除 Android 系统备份。
 */
@Single
class ExamChangeSnapshotRepository(
    @Named("ExamChangeSnapshot") private val dataStore: DataStore<Preferences>
) {
    private val KEY_SNAPSHOTS_JSON = stringPreferencesKey("exam_change_snapshots_json")
    private val KEY_PENDING_CHANGES_JSON = stringPreferencesKey("exam_pending_changes_json")

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * 读取指定数据源键对应的上一次考试快照（不存在时返回 null）。
     */
    suspend fun loadSnapshot(snapshotKey: String): List<ExamImportItem>? {
        val normalizedKey = snapshotKey.trim().uppercase()
        if (normalizedKey.isEmpty()) return null
        val raw = dataStore.data.first()[KEY_SNAPSHOTS_JSON] ?: return null
        val map = runCatching {
            json.decodeFromString<Map<String, List<ExamImportItem>>>(raw)
        }.getOrNull() ?: return null
        return map[normalizedKey]
    }

    /**
     * 保存指定数据源键对应的考试快照。
     */
    suspend fun saveSnapshot(snapshotKey: String, exams: List<ExamImportItem>) {
        val normalizedKey = snapshotKey.trim().uppercase()
        if (normalizedKey.isEmpty()) return
        dataStore.edit { prefs ->
            val currentMap = prefs[KEY_SNAPSHOTS_JSON]?.let { raw ->
                runCatching {
                    json.decodeFromString<Map<String, List<ExamImportItem>>>(raw)
                }.getOrNull()
            }.orEmpty().toMutableMap()
            currentMap[normalizedKey] = exams
            prefs[KEY_SNAPSHOTS_JSON] = json.encodeToString(currentMap)
        }
    }

    /**
     * 读取待展示的考试变更提醒列表。
     */
    suspend fun loadPendingChanges(): List<ExamArrangementChange> {
        val raw = dataStore.data.first()[KEY_PENDING_CHANGES_JSON] ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ExamArrangementChange>>(raw)
        }.getOrDefault(emptyList())
    }

    /**
     * 保存待展示的考试变更提醒列表。
     */
    suspend fun savePendingChanges(changes: List<ExamArrangementChange>) {
        dataStore.edit { prefs ->
            if (changes.isEmpty()) {
                prefs.remove(KEY_PENDING_CHANGES_JSON)
            } else {
                prefs[KEY_PENDING_CHANGES_JSON] = json.encodeToString(changes)
            }
        }
    }

    /**
     * 清除待展示的变更提示条，但保留快照以便下次同步继续对比。
     */
    suspend fun dismissPendingChanges() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_PENDING_CHANGES_JSON)
        }
    }

    /**
     * 清空所有考试变更快照与未读变更（如退出登录时）。
     */
    suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_SNAPSHOTS_JSON)
            prefs.remove(KEY_PENDING_CHANGES_JSON)
        }
    }
}
