package com.xingheyuzhuan.shiguangschedule.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamDiff
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamImportItem
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamMatcher
import com.xingheyuzhuan.shiguangschedule.data.api.exam.ExamSyncException
import com.xingheyuzhuan.shiguangschedule.data.api.exam.NjuptExamSyncClient
import com.xingheyuzhuan.shiguangschedule.data.api.exam.NjuptJwcExamClient
import com.xingheyuzhuan.shiguangschedule.data.api.exam.computeExamDiff
import com.xingheyuzhuan.shiguangschedule.data.db.main.Course
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseTableConfig
import com.xingheyuzhuan.shiguangschedule.data.db.main.CourseWithWeeks
import com.xingheyuzhuan.shiguangschedule.data.db.main.ScheduleEvent
import com.xingheyuzhuan.shiguangschedule.data.db.main.TimeSlot
import com.xingheyuzhuan.shiguangschedule.data.model.ScheduleGridStyle
import com.xingheyuzhuan.shiguangschedule.data.repository.AppSettingsRepository
import com.xingheyuzhuan.shiguangschedule.data.repository.CourseTableRepository
import com.xingheyuzhuan.shiguangschedule.data.repository.ScheduleEventRepository
import com.xingheyuzhuan.shiguangschedule.data.repository.StyleSettingsRepository
import com.xingheyuzhuan.shiguangschedule.data.repository.TimeScheduleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import org.koin.core.annotation.KoinViewModel
import kotlin.time.Clock
import kotlin.uuid.Uuid

@KoinViewModel
class TodayScheduleViewModel(
    private val appSettingsRepository: AppSettingsRepository,
    private val courseTableRepository: CourseTableRepository,
    private val styleSettingsRepository: StyleSettingsRepository,
    private val timeScheduleRepository: TimeScheduleRepository,
    private val scheduleEventRepository: ScheduleEventRepository,
    private val njuptExamSyncClient: NjuptExamSyncClient,
    private val njuptJwcExamClient: NjuptJwcExamClient
) : ViewModel() {

    companion object {
        const val DEFAULT_NJUPT_CLASS_CODE = "B000000"
        private const val DEFAULT_SEMESTER_TOTAL_WEEKS = 20
        private const val MAX_TIME_SORT_KEY = "99:99"
        private const val EXAM_SOURCE_JWC = "教务处"
        private const val EXAM_SOURCE_STUDEV = "StuDev"
        private const val EXAM_CHECK_INTERVAL_MILLIS = 6L * 60L * 60L * 1000L
    }

    val gridStyle: StateFlow<ScheduleGridStyle> = styleSettingsRepository.styleFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScheduleGridStyle())

    /** 上次使用的南邮考试同步班级代码；未保存过时展示通用示例。 */
    val njuptExamClassCode: StateFlow<String> = appSettingsRepository.getNjuptExamClassCode()
        .map { savedCode -> savedCode.ifBlank { DEFAULT_NJUPT_CLASS_CODE } }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            DEFAULT_NJUPT_CLASS_CODE
        )

    private val _njuptExamSyncState = MutableStateFlow(NjuptExamSyncUiState())
    val njuptExamSyncState: StateFlow<NjuptExamSyncUiState> = _njuptExamSyncState.asStateFlow()

    private var njuptExamSyncJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TodayUiState> = appSettingsRepository.getAppSettings()
        .flatMapLatest { settings ->
            val tableId = settings.currentCourseTableId
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val dayOfWeek = today.dayOfWeek.isoDayNumber

            combine(
                appSettingsRepository.calculateCurrentWeekFromDb(),
                appSettingsRepository.getCourseTableConfigFlow(tableId),
                timeScheduleRepository.observeEffectiveTimeSlots(tableId, today)
            ) { weekIndex: Int?, config: CourseTableConfig?, timeSlots: List<TimeSlot> ->

                val startDate = config?.semesterStartDate?.let {
                    try { LocalDate.parse(it) } catch (e: Exception) { null }
                }

                val totalWeeks = config?.semesterTotalWeeks ?: DEFAULT_SEMESTER_TOTAL_WEEKS
                val firstDayOfWeek = config?.firstDayOfWeek ?: DayOfWeek.MONDAY.isoDayNumber

                // 判定今天是否处于生效的假期中
                val isSkippedDay = settings.holidays.any { holiday ->
                    holiday.isHoliday && holiday.dates.contains(today)
                }

                val status = when {
                    config?.semesterStartDate == null -> TodayStatus.NoSemesterConfig
                    startDate != null && today < startDate -> TodayStatus.Vacation
                    weekIndex == null -> TodayStatus.SemesterEnded
                    else -> TodayStatus.Normal
                }

                // 记录状态与精准计算所需的物理配置
                DataSnapshot(
                    status = status,
                    weekIndex = weekIndex,
                    timeSlots = timeSlots,
                    startDate = startDate,
                    totalWeeks = totalWeeks,
                    firstDayOfWeek = firstDayOfWeek,
                    isSkippedDay = isSkippedDay
                )
            }.flatMapLatest { snapshot ->
                val coursesFlow = if (snapshot.status == TodayStatus.Normal && snapshot.weekIndex != null && !snapshot.isSkippedDay) {
                    courseTableRepository.getCoursesForDay(tableId, snapshot.weekIndex, dayOfWeek)
                } else {
                    flowOf(emptyList())
                }
                val eventsFlow = scheduleEventRepository.getEventsForDateFlow(tableId, today.toString())
                val upcomingExamsFlow = scheduleEventRepository.getUpcomingExamsFlow(tableId, today.toString())
                val upcomingMakeupsFlow = scheduleEventRepository.getUpcomingMakeupsFlow(tableId, today.toString())
                val upcomingTodosFlow = scheduleEventRepository.getUpcomingTodosFlow(tableId, today.toString())

                combine(
                    coursesFlow,
                    eventsFlow,
                    upcomingExamsFlow,
                    upcomingMakeupsFlow,
                    upcomingTodosFlow
                ) { courses, events, exams, makeups, todos ->
                    createSuccessState(courses, snapshot, today, events, exams, makeups, todos)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState.Loading)

    /**
     * 添加日程事件（每日日程、考试、补课）
     */
    fun addEvent(
        title: String,
        type: String,
        date: String,
        startTime: String? = null,
        endTime: String? = null,
        location: String? = null,
        detail: String? = null,
        teacher: String? = null
    ) {
        viewModelScope.launch {
            val settings = appSettingsRepository.getAppSettings().first()
            val event = ScheduleEvent(
                id = Uuid.random().toString(),
                courseTableId = settings.currentCourseTableId,
                title = title.trim(),
                type = type,
                date = date.trim(),
                startTime = startTime?.trim()?.takeIf { it.isNotBlank() },
                endTime = endTime?.trim()?.takeIf { it.isNotBlank() },
                location = location?.trim()?.takeIf { it.isNotBlank() },
                detail = detail?.trim()?.takeIf { it.isNotBlank() },
                teacher = teacher?.trim()?.takeIf { it.isNotBlank() }
            )
            scheduleEventRepository.insertEvent(event)
        }
    }

    /**
     * 更新一个已有的日程事件。
     */
    fun updateEvent(event: ScheduleEvent) {
        viewModelScope.launch {
            scheduleEventRepository.updateEvent(event)
        }
    }

    /**
     * 批量添加日程事件，自动补全当前课表 ID。
     */
    fun batchAddEvents(events: List<ScheduleEvent>) {
        if (events.isEmpty()) return
        viewModelScope.launch {
            val settings = appSettingsRepository.getAppSettings().first()
            val preparedEvents = events.map { event ->
                event.copy(
                    id = event.id.ifBlank { Uuid.random().toString() },
                    courseTableId = settings.currentCourseTableId
                )
            }
            scheduleEventRepository.insertEvents(preparedEvents)
        }
    }

    /**
     * 切换南邮考试列表是否只显示当前课表匹配到的课程。
     */
    fun setShowOnlyMyCourses(enabled: Boolean) {
        _njuptExamSyncState.value = _njuptExamSyncState.value.copy(showOnlyMyCourses = enabled)
    }

    /**
     * 导入选中的南邮考试安排到当前课表，按「归一化课程名 + 日期 + 开始时间」去重或增量更新。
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

            _njuptExamSyncState.value = _njuptExamSyncState.value.copy(
                importMessage = "导入 ${toInsert.size} 场，更新 $updatedCount 场，跳过 $skippedCount 场已存在"
            )
        }
    }

    /**
     * 查询并同步南邮考试安排（优先直连教务处，失败或结果为空时回退 StuDev）。
     */
    fun syncNjuptExams(classCode: String) {
        val normalizedCode = classCode.filterNot { it.isWhitespace() }.uppercase()
        if (normalizedCode.isEmpty()) {
            _njuptExamSyncState.value = _njuptExamSyncState.value.copy(
                isQuerying = false,
                hasQueried = true,
                errorMessage = "请输入班级代码"
            )
            return
        }

        njuptExamSyncJob?.cancel()
        njuptExamSyncJob = viewModelScope.launch {
            appSettingsRepository.saveNjuptExamClassCode(normalizedCode)
            _njuptExamSyncState.value = _njuptExamSyncState.value.copy(
                isQuerying = true,
                errorMessage = null,
                importMessage = null
            )

            try {
                val (exams, source) = fetchNjuptExamsWithFallback(normalizedCode)
                val nowMillis = Clock.System.now().toEpochMilliseconds()
                appSettingsRepository.saveNjuptExamLastCheckedAt(nowMillis)

                if (exams.isEmpty()) {
                    _njuptExamSyncState.value = _njuptExamSyncState.value.copy(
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
                    _njuptExamSyncState.value = _njuptExamSyncState.value.copy(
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
                _njuptExamSyncState.value = _njuptExamSyncState.value.copy(
                    isQuerying = false,
                    hasQueried = true,
                    errorMessage = (e as? ExamSyncException)?.message
                        ?: "网络连接失败，请检查网络后重试"
                )
            }
        }
    }

    /**
     * 检查南邮考试增量更新。
     *
     * 仅在已保存有效班级代码且距离上次检查超过 6 小时时发起真实网络请求；
     * 无变化或网络失败时仅静默刷新状态，不向界面报错。
     */
    fun checkNjuptExamUpdates() {
        if (njuptExamSyncJob?.isActive == true) return

        njuptExamSyncJob = viewModelScope.launch {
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

            _njuptExamSyncState.value = _njuptExamSyncState.value.copy(
                source = savedSource ?: _njuptExamSyncState.value.source,
                lastCheckedAt = lastCheckedAt.takeIf { it > 0L },
                exams = matchedCached?.first ?: _njuptExamSyncState.value.exams,
                hasQueried = cachedSnapshot != null || _njuptExamSyncState.value.hasQueried,
                myCoursesLoaded = matchedCached?.second ?: _njuptExamSyncState.value.myCoursesLoaded
            )

            if (savedCode.isEmpty() || savedCode == DEFAULT_NJUPT_CLASS_CODE) return@launch

            val nowMillis = Clock.System.now().toEpochMilliseconds()
            if (lastCheckedAt > 0L && nowMillis - lastCheckedAt <= EXAM_CHECK_INTERVAL_MILLIS) {
                return@launch
            }

            try {
                val (exams, source) = fetchNjuptExamsWithFallback(savedCode)
                appSettingsRepository.saveNjuptExamLastCheckedAt(nowMillis)

                if (exams.isEmpty()) {
                    _njuptExamSyncState.value = _njuptExamSyncState.value.copy(
                        source = source,
                        lastCheckedAt = nowMillis
                    )
                } else {
                    val diff = cachedSnapshot?.let { computeExamDiff(it, exams) }
                    appSettingsRepository.saveNjuptExamSnapshot(savedCode, exams)
                    appSettingsRepository.saveNjuptExamSource(source)
                    val (matchedExams, myCoursesLoaded) = matchExamsWithCurrentCourses(exams)

                    _njuptExamSyncState.value = _njuptExamSyncState.value.copy(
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
    private suspend fun fetchNjuptExamsWithFallback(normalizedCode: String): Pair<List<ExamImportItem>, String> {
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

    /**
     * 重置南邮考试同步状态并取消进行中的查询。
     */
    fun resetNjuptExamSyncState() {
        njuptExamSyncJob?.cancel()
        njuptExamSyncJob = null
        _njuptExamSyncState.value = NjuptExamSyncUiState()
    }

    /**
     * 切换每日待办的完成状态
     */
    fun toggleEventCompleted(event: ScheduleEvent) {
        viewModelScope.launch {
            scheduleEventRepository.updateEvent(event.copy(isCompleted = !event.isCompleted))
        }
    }

    /**
     * 删除指定事件
     */
    fun deleteEvent(event: ScheduleEvent) {
        viewModelScope.launch {
            scheduleEventRepository.deleteEvent(event)
        }
    }

    private data class ExamDedupKey(
        val normalizedCourseName: String,
        val date: String,
        val startTime: String
    )

    /**
     * 内部辅助快照类
     */
    private data class DataSnapshot(
        val status: TodayStatus,
        val weekIndex: Int?,
        val timeSlots: List<TimeSlot>,
        val startDate: LocalDate?,
        val totalWeeks: Int,
        val firstDayOfWeek: Int,
        val isSkippedDay: Boolean
    )

    private fun createSuccessState(
        courses: List<CourseWithWeeks>,
        snapshot: DataSnapshot,
        today: LocalDate,
        events: List<ScheduleEvent> = emptyList(),
        upcomingExams: List<ScheduleEvent> = emptyList(),
        upcomingMakeups: List<ScheduleEvent> = emptyList(),
        upcomingTodos: List<ScheduleEvent> = emptyList()
    ): TodayUiState.Success {
        val slotMap = snapshot.timeSlots.associateBy { it.number }

        val displayModels = courses.map { item ->
            val startSlot = slotMap[item.course.startSection]
            val endSlot = slotMap[item.course.endSection]
            CourseDisplayModel(
                course = item.course,
                startTime = item.course.customStartTime ?: startSlot?.startTime,
                endTime = item.course.customEndTime ?: endSlot?.endTime
            )
        }.sortedWith(
            compareBy<CourseDisplayModel> { it.startTime ?: MAX_TIME_SORT_KEY }
                .thenBy { it.endTime ?: MAX_TIME_SORT_KEY }
        )

        return TodayUiState.Success(
            courses = displayModels,
            weekIndex = snapshot.weekIndex ?: 0,
            today = today,
            status = snapshot.status,
            startDate = snapshot.startDate,
            totalWeeks = snapshot.totalWeeks,
            firstDayOfWeek = snapshot.firstDayOfWeek,
            events = events,
            upcomingExams = upcomingExams,
            upcomingMakeups = upcomingMakeups,
            upcomingTodos = upcomingTodos
        )
    }
}

/**
 * 南邮考试在线同步的界面状态。
 */
data class NjuptExamSyncUiState(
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

data class CourseDisplayModel(
    val course: Course,
    val startTime: String?,
    val endTime: String?
)

enum class TodayStatus { Normal, NoSemesterConfig, SemesterEnded, Vacation }

sealed class TodayUiState {
    data object Loading : TodayUiState()
    data class Success(
        val courses: List<CourseDisplayModel>,
        val weekIndex: Int,
        val today: LocalDate,
        val status: TodayStatus,
        val startDate: LocalDate?,
        val totalWeeks: Int,
        val firstDayOfWeek: Int,
        val events: List<ScheduleEvent> = emptyList(),
        val upcomingExams: List<ScheduleEvent> = emptyList(),
        val upcomingMakeups: List<ScheduleEvent> = emptyList(),
        val upcomingTodos: List<ScheduleEvent> = emptyList()
    ) : TodayUiState()
}