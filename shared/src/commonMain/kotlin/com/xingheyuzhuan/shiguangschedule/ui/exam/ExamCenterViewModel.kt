package com.xingheyuzhuan.shiguangschedule.ui.exam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamDiff
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamImportItem
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamMatcher
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamSyncException
import com.xingheyuzhuan.shiguangschedule.data.api.exam.NjuptExamSyncClient
import com.xingheyuzhuan.shiguangschedule.data.api.exam.NjuptJwcExamClient
import com.xingheyuzhuan.shiguangschedule.data.api.exam.computeExamDiff
import com.xingheyuzhuan.shiguangschedule.data.db.main.ScheduleEvent
import com.xingheyuzhuan.shiguangschedule.data.repository.AppSettingsRepository
import com.xingheyuzhuan.shiguangschedule.data.repository.CourseTableRepository
import com.xingheyuzhuan.shiguangschedule.data.repository.ScheduleEventRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.koin.core.annotation.KoinViewModel
import kotlin.time.Clock
import kotlin.uuid.Uuid

/**
 * 独立「考试」一级页面的 ViewModel。
 *
 * 负责班级代码读写、南邮考试直连与兜底同步、6 小时节流增量检查、
 * 课表课程匹配、去重导入以及已导入考试列表的管理与删除。
 */
@KoinViewModel
class ExamCenterViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository,
    private val scheduleEventRepository: ScheduleEventRepository,
    private val njuptJwcExamClient: NjuptJwcExamClient,
    private val njuptExamSyncClient: NjuptExamSyncClient
) : ViewModel() {

    companion object {
        const val DEFAULT_NJUPT_CLASS_CODE = "B000000"
        private const val EXAM_SOURCE_JWC = "教务处"
        private const val EXAM_SOURCE_STUDEV = "StuDev"
        private const val EXAM_CHECK_INTERVAL_MILLIS = 6L * 60L * 60L * 1000L
    }

    /** 上次使用的南邮考试同步班级代码；未保存过时展示通用示例。 */
    val njuptExamClassCode: StateFlow<String> = appSettingsRepository.getNjuptExamClassCode()
        .map { savedCode -> savedCode.ifBlank { DEFAULT_NJUPT_CLASS_CODE } }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            DEFAULT_NJUPT_CLASS_CODE
        )

    private val _syncState = MutableStateFlow(ExamCenterSyncUiState())
    val syncState: StateFlow<ExamCenterSyncUiState> = _syncState.asStateFlow()

    /** 当前课表今天及之后已导入的考试列表。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    val importedExams: StateFlow<List<ScheduleEvent>> = appSettingsRepository.getAppSettings()
        .flatMapLatest { settings ->
            val tableId = settings.currentCourseTableId
            if (tableId.isBlank()) {
                flowOf(emptyList())
            } else {
                val today = Clock.System.now()
                    .toLocalDateTime(TimeZone.currentSystemDefault())
                    .date
                    .toString()
                scheduleEventRepository.getUpcomingExamsFlow(tableId, today)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var syncJob: Job? = null

    /**
     * 切换考试列表是否只显示当前课表匹配到的课程。
     */
    fun setShowOnlyMyCourses(enabled: Boolean) {
        _syncState.value = _syncState.value.copy(showOnlyMyCourses = enabled)
    }

    /**
     * 查询并同步考试安排（优先直连教务处，失败或结果为空时回退 StuDev）。
     */
    fun syncExams(classCode: String) {
        val normalizedCode = classCode.filterNot { it.isWhitespace() }.uppercase()
        if (normalizedCode.isEmpty()) {
            _syncState.value = _syncState.value.copy(
                isQuerying = false,
                hasQueried = true,
                errorMessage = "请输入班级代码"
            )
            return
        }

        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            appSettingsRepository.saveNjuptExamClassCode(normalizedCode)
            _syncState.value = _syncState.value.copy(
                isQuerying = true,
                errorMessage = null,
                importMessage = null
            )

            try {
                val (exams, source) = fetchExamsWithFallback(normalizedCode)
                val nowMillis = Clock.System.now().toEpochMilliseconds()
                appSettingsRepository.saveNjuptExamLastCheckedAt(nowMillis)

                if (exams.isEmpty()) {
                    _syncState.value = _syncState.value.copy(
                        isQuerying = false,
                        hasQueried = true,
                        exams = emptyList(),
                        errorMessage = "未查询到该班级的考试安排",
                        source = source,
                        lastCheckedAt = nowMillis,
                        diff = null,
                        importMessage = null,
                        myCoursesLoaded = false
                    )
                } else {
                    val previousSnapshot = appSettingsRepository.getNjuptExamSnapshot(normalizedCode)
                    val diff = previousSnapshot?.let { computeExamDiff(it, exams) }
                    appSettingsRepository.saveNjuptExamSnapshot(normalizedCode, exams)
                    appSettingsRepository.saveNjuptExamSource(source)

                    val (matchedExams, myCoursesLoaded) = matchExamsWithCurrentCourses(exams)
                    _syncState.value = _syncState.value.copy(
                        isQuerying = false,
                        hasQueried = true,
                        exams = matchedExams,
                        errorMessage = null,
                        source = source,
                        lastCheckedAt = nowMillis,
                        diff = diff,
                        importMessage = null,
                        myCoursesLoaded = myCoursesLoaded
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _syncState.value = _syncState.value.copy(
                    isQuerying = false,
                    hasQueried = true,
                    errorMessage = (e as? ExamSyncException)?.message
                        ?: "网络连接失败，请检查网络后重试"
                )
            }
        }
    }

    /**
     * 检查考试增量更新。
     *
     * 仅在已保存有效班级代码且距离上次检查超过 6 小时时发起真实网络请求；
     * 无变化或网络失败时仅静默刷新状态，不向界面报错。
     */
    fun checkUpdates() {
        if (syncJob?.isActive == true) return

        syncJob = viewModelScope.launch {
            val savedCode = appSettingsRepository.getNjuptExamClassCode()
                .first()
                .filterNot { it.isWhitespace() }
                .uppercase()
            val lastCheckedAt = appSettingsRepository.getNjuptExamLastCheckedAt().first()
            val savedSource = appSettingsRepository.getNjuptExamSourceOnce()
            val cachedSnapshot = if (savedCode.isNotEmpty() && savedCode != DEFAULT_NJUPT_CLASS_CODE) {
                appSettingsRepository.getNjuptExamSnapshot(savedCode)
            } else {
                null
            }
            val matchedCached = cachedSnapshot?.let { matchExamsWithCurrentCourses(it) }

            _syncState.value = _syncState.value.copy(
                source = savedSource ?: _syncState.value.source,
                lastCheckedAt = lastCheckedAt.takeIf { it > 0L },
                exams = matchedCached?.first ?: _syncState.value.exams,
                hasQueried = cachedSnapshot != null || _syncState.value.hasQueried,
                myCoursesLoaded = matchedCached?.second ?: _syncState.value.myCoursesLoaded
            )

            if (savedCode.isEmpty() || savedCode == DEFAULT_NJUPT_CLASS_CODE) return@launch

            val nowMillis = Clock.System.now().toEpochMilliseconds()
            if (lastCheckedAt > 0L && nowMillis - lastCheckedAt <= EXAM_CHECK_INTERVAL_MILLIS) {
                return@launch
            }

            try {
                val (exams, source) = fetchExamsWithFallback(savedCode)
                appSettingsRepository.saveNjuptExamLastCheckedAt(nowMillis)

                if (exams.isEmpty()) {
                    _syncState.value = _syncState.value.copy(
                        source = source,
                        lastCheckedAt = nowMillis
                    )
                } else {
                    val diff = cachedSnapshot?.let { computeExamDiff(it, exams) }
                    appSettingsRepository.saveNjuptExamSnapshot(savedCode, exams)
                    appSettingsRepository.saveNjuptExamSource(source)
                    val (matchedExams, myCoursesLoaded) = matchExamsWithCurrentCourses(exams)

                    _syncState.value = _syncState.value.copy(
                        hasQueried = true,
                        exams = matchedExams,
                        errorMessage = null,
                        source = source,
                        lastCheckedAt = nowMillis,
                        diff = diff,
                        myCoursesLoaded = myCoursesLoaded
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 自动更新检查失败或无变化时不报错打扰用户
            }
        }
    }

    /**
     * 导入选中的考试安排到当前课表，按「归一化课程名 + 日期 + 开始时间」去重或增量更新。
     */
    fun importExamEvents(items: List<ExamImportItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val settings = appSettingsRepository.getAppSettings().first()
            val tableId = settings.currentCourseTableId
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
            val existingExams = scheduleEventRepository.getUpcomingExamsFlow(tableId, today).first()
            val existingByKey = existingExams.associateBy { event ->
                ExamDedupKey(
                    normalizedCourseName = ExamMatcher.normalizeCourseName(event.title),
                    date = event.date.trim(),
                    startTime = event.startTime?.trim().orEmpty()
                )
            }.toMutableMap()

            val toInsert = mutableListOf<ScheduleEvent>()
            var updatedCount = 0
            var skippedCount = 0

            for (item in items) {
                val key = ExamDedupKey(
                    normalizedCourseName = ExamMatcher.normalizeCourseName(item.courseName),
                    date = item.date.trim(),
                    startTime = item.startTime?.trim().orEmpty()
                )
                val newLocation = listOfNotNull(item.campus, item.location)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                    .ifBlank { null }
                val newStartTime = item.startTime?.trim()?.takeIf { it.isNotEmpty() }
                val newEndTime = item.endTime?.trim()?.takeIf { it.isNotEmpty() }
                val newTeacher = item.teacher?.trim()?.takeIf { it.isNotEmpty() }
                val newDetail = listOfNotNull(
                    item.students?.let { "人数 $it" },
                    item.college?.trim()?.takeIf { it.isNotEmpty() },
                    item.courseCode?.trim()?.takeIf { it.isNotEmpty() },
                    item.note?.trim()?.takeIf { it.isNotEmpty() }
                ).joinToString(" · ").ifBlank { null }

                val existing = existingByKey[key]
                if (existing != null) {
                    val existingLocation = existing.location?.trim()?.takeIf { it.isNotEmpty() }
                    val existingEndTime = existing.endTime?.trim()?.takeIf { it.isNotEmpty() }
                    if (existingLocation == newLocation && existingEndTime == newEndTime) {
                        skippedCount++
                    } else {
                        val updatedEvent = existing.copy(
                            title = item.courseName.trim(),
                            date = item.date.trim(),
                            startTime = newStartTime,
                            endTime = newEndTime,
                            location = newLocation,
                            detail = newDetail ?: existing.detail,
                            teacher = newTeacher ?: existing.teacher
                        )
                        scheduleEventRepository.updateEvent(updatedEvent)
                        existingByKey[key] = updatedEvent
                        updatedCount++
                    }
                } else {
                    val insertedEvent = ScheduleEvent(
                        id = Uuid.random().toString(),
                        courseTableId = tableId,
                        title = item.courseName.trim(),
                        type = "EXAM",
                        date = item.date.trim(),
                        startTime = newStartTime,
                        endTime = newEndTime,
                        location = newLocation,
                        detail = newDetail,
                        teacher = newTeacher
                    )
                    toInsert += insertedEvent
                    existingByKey[key] = insertedEvent
                }
            }

            if (toInsert.isNotEmpty()) {
                scheduleEventRepository.insertEvents(toInsert)
            }

            _syncState.value = _syncState.value.copy(
                importMessage = "导入 ${toInsert.size} 场，更新 $updatedCount 场，跳过 $skippedCount 场已存在"
            )
        }
    }

    /**
     * 删除一条已导入的考试事件。
     */
    fun deleteExamEvent(event: ScheduleEvent) {
        viewModelScope.launch {
            scheduleEventRepository.deleteEvent(event)
        }
    }

    /**
     * 读取当前课表课程并与考试列表进行匹配，同时返回匹配的考试列表与是否已加载到课表课程。
     */
    private suspend fun matchExamsWithCurrentCourses(
        exams: List<ExamImportItem>
    ): Pair<List<ExamImportItem>, Boolean> {
        if (exams.isEmpty()) return emptyList<ExamImportItem>() to false
        val tableId = appSettingsRepository.getAppSettings().first().currentCourseTableId
        val myCourses = if (tableId.isNotBlank()) {
            courseTableRepository.getCoursesWithWeeksByTableId(tableId)
                .first()
                .map { ExamMatcher.MyCourse(name = it.course.name, teacher = it.course.teacher) }
                .distinct()
        } else {
            emptyList()
        }
        return ExamMatcher.match(exams, myCourses) to myCourses.isNotEmpty()
    }

    /**
     * 优先从教务处直连获取考试数据；失败或结果为空时自动回退 StuDev。
     */
    private suspend fun fetchExamsWithFallback(normalizedCode: String): Pair<List<ExamImportItem>, String> {
        val jwcExams = try {
            njuptJwcExamClient.fetchExams(normalizedCode)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        if (jwcExams.isNotEmpty()) {
            return jwcExams to EXAM_SOURCE_JWC
        }

        val studevExams = njuptExamSyncClient.fetchExams(normalizedCode)
        return studevExams to EXAM_SOURCE_STUDEV
    }

    private data class ExamDedupKey(
        val normalizedCourseName: String,
        val date: String,
        val startTime: String
    )
}

/**
 * 「考试」页面在线同步的界面状态。
 */
data class ExamCenterSyncUiState(
    val isQuerying: Boolean = false,
    val hasQueried: Boolean = false,
    val exams: List<ExamImportItem> = emptyList(),
    val errorMessage: String? = null,
    val source: String? = null,
    val lastCheckedAt: Long? = null,
    val diff: ExamDiff? = null,
    val showOnlyMyCourses: Boolean = true,
    val importMessage: String? = null,
    val myCoursesLoaded: Boolean = false
)
