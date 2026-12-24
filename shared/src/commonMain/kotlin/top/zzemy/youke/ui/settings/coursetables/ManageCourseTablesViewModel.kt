package top.zzemy.youke.ui.settings.coursetables

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import top.zzemy.youke.data.db.main.CourseTable
import top.zzemy.youke.data.repository.AppSettingsRepository
import top.zzemy.youke.data.repository.CourseTableRepository
import top.zzemy.youke.data.repository.StyleSettingsRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.annotation.KoinViewModel

/**
 * 负责管理课表管理界面的所有状态和业务逻辑。
 */
@KoinViewModel
class ManageCourseTablesViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository,
    private val styleSettingsRepository: StyleSettingsRepository
) : ViewModel() {

    private val _isAutoAssigningColors = MutableStateFlow(false)
    private val _autoAssignResultChannel = Channel<Int>(Channel.BUFFERED)
    val autoAssignResultFlow = _autoAssignResultChannel.receiveAsFlow()

    // 组合数据流，提供一个包含课表列表、当前选中ID与重排状态的单一UI状态
    val uiState: StateFlow<ManageCourseTablesUiState> = combine(
        courseTableRepository.getAllCourseTables(),
        appSettingsRepository.getAppSettings(),
        _isAutoAssigningColors
    ) { courseTables, appSettings, isAutoAssigningColors ->
        ManageCourseTablesUiState(
            courseTables = courseTables,
            currentActiveTableId = appSettings.currentCourseTableId,
            isAutoAssigningColors = isAutoAssigningColors
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ManageCourseTablesUiState()
    )

    /**
     * 创建一个新的课表。
     * @param newTableName 新课表的名称。
     */
    fun createNewCourseTable(newTableName: String) {
        viewModelScope.launch {
            courseTableRepository.createNewCourseTable(newTableName)
        }
    }

    /**
     * 更新一个课表。
     * @param updatedCourseTable 包含新信息的课表对象。
     */
    fun updateCourseTable(updatedCourseTable: CourseTable) {
        viewModelScope.launch {
            courseTableRepository.updateCourseTable(updatedCourseTable)
        }
    }

    /**
     * 切换当前激活的课表。
     * @param tableId 要切换到的课表ID。
     */
    fun switchCourseTable(tableId: String) {
        viewModelScope.launch {
            val currentSettings = appSettingsRepository.getAppSettings().first()
            val newSettings = currentSettings.copy(currentCourseTableId = tableId)
            appSettingsRepository.insertOrUpdateAppSettings(newSettings)
        }
    }

    /**
     * 为当前激活课表自动分配尽量互不重复的课程颜色，并发送修改条数通知。
     */
    fun autoAssignDistinctColorsForCurrentTable() {
        val tableId = uiState.value.currentActiveTableId
        if (tableId.isNullOrBlank() || _isAutoAssigningColors.value) return
        viewModelScope.launch {
            _isAutoAssigningColors.value = true
            try {
                val poolSize = styleSettingsRepository.getStyleOnce().courseColorMaps.size.coerceAtLeast(1)
                val updatedCount = courseTableRepository.autoAssignDistinctColors(tableId, poolSize)
                _autoAssignResultChannel.send(updatedCount)
            } finally {
                _isAutoAssigningColors.value = false
            }
        }
    }

    /**
     * 删除一个课表。
     * @param courseTable 要删除的课表对象。
     */
    fun deleteCourseTable(courseTable: CourseTable) {
        viewModelScope.launch {
            val success = courseTableRepository.deleteCourseTable(courseTable)
            if (success) {
                // 如果删除的是当前激活的课表，自动切换到列表中的第一个课表
                if (courseTable.id == uiState.value.currentActiveTableId) {
                    val remainingTables = courseTableRepository.getAllCourseTables().first()
                    if (remainingTables.isNotEmpty()) {
                        switchCourseTable(remainingTables.first().id)
                    }
                }
            }
        }
    }
}

/**
 * 封装 UI 状态的数据类，减少 UI 层的复杂性。
 */
data class ManageCourseTablesUiState(
    val courseTables: List<CourseTable> = emptyList(),
    val currentActiveTableId: String? = null,
    val isAutoAssigningColors: Boolean = false
)