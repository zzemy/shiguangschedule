package top.zzemy.youke.service

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.getSystemService
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import org.koin.android.annotation.KoinWorker
import top.zzemy.youke.MainActivity
import top.zzemy.youke.data.model.AutoModeOffset
import top.zzemy.youke.data.model.AutoModeScheduleCalculator
import top.zzemy.youke.data.model.TimeInterval
import top.zzemy.youke.data.model.resolveEffectiveAutoMode
import top.zzemy.youke.data.repository.AppSettingsRepository
import top.zzemy.youke.data.repository.WidgetRepository
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * WorkManager 用于调度上课时行为模式（勿扰/静音）开启/关闭闹钟与状态校准的 Worker。
 */
@KoinWorker
class DndSchedulerWorker(
    appContext: Context,
    workerParams: WorkerParameters,
    private val appSettingsRepository: AppSettingsRepository,
    private val widgetRepository: WidgetRepository
) : CoroutineWorker(appContext, workerParams) {

    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val notificationManager = appContext.getSystemService<NotificationManager>()
        ?: throw IllegalStateException("NotificationManager not available")

    companion object {
        const val DND_SCHEDULER_WORK_TAG = "dnd_scheduler_worker_tag"
        private const val TAG = "DndSchedulerWorker"
        private const val DND_SCHEDULER_CHECK_DAYS = 7L
        private const val KEY_MIN_REFERENCE_TIME_MILLIS = "min_reference_time_millis"
        private const val ACTIVE_GRACE_MILLIS = 5_000L
        private val DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

        // 50000 作为基准 ID
        private const val DND_ALARM_ID_BASE = 50000

        fun enqueueWork(
            context: Context,
            expedited: Boolean = false,
            minReferenceTimeMillis: Long = 0L
        ) {
            val builder = OneTimeWorkRequestBuilder<DndSchedulerWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                        .build()
                )
                .addTag(DND_SCHEDULER_WORK_TAG)

            if (minReferenceTimeMillis > 0L) {
                builder.setInputData(
                    Data.Builder()
                        .putLong(KEY_MIN_REFERENCE_TIME_MILLIS, minReferenceTimeMillis)
                        .build()
                )
            }
            if (expedited && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }

            WorkManager.getInstance(context).enqueueUniqueWork(
                DND_SCHEDULER_WORK_TAG,
                ExistingWorkPolicy.REPLACE,
                builder.build()
            )
            Log.d(TAG, "上课时自动模式调度器已重新排队 (expedited=$expedited)。")
        }
    }

    override suspend fun doWork(): Result {
        val appSettings = appSettingsRepository.getAppSettings().first()
        val configuredMode = resolveEffectiveAutoMode(
            autoModeEnabled = appSettings.autoModeEnabled,
            autoControlMode = appSettings.autoControlMode
        )

        if (configuredMode == null) {
            Log.d(TAG, "上课时自动模式开关已关闭，取消所有模式闹钟并清理残留状态。")
            cancelDndAlarms()
            AutoModeController.cleanupOnDisable(applicationContext)
            return Result.success()
        }

        if (!notificationManager.isNotificationPolicyAccessGranted) {
            Log.w(TAG, "勿扰模式权限未授予")
        }

        val zoneId = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val minRefMillis = inputData.getLong(KEY_MIN_REFERENCE_TIME_MILLIS, 0L)
        val referenceMillis = if (minRefMillis > nowMillis) minRefMillis else nowMillis
        val referenceTime = Instant.ofEpochMilli(referenceMillis).atZone(zoneId).toLocalDateTime()

        val offset = appSettings.autoModeOffset
        val blocks = loadOffsetBlocks(referenceTime, zoneId, offset)
        // 已处于对应激活态时，给予 5 秒提前容差
        val graceMillis = if (AutoModeController.getActiveMode(applicationContext) == configuredMode) {
            ACTIVE_GRACE_MILLIS
        } else {
            0L
        }
        val shouldBeModeOn = AutoModeScheduleCalculator.isInActiveBlock(
            blocks = blocks,
            referenceMillis = referenceMillis,
            earlyStartGraceMillis = graceMillis
        )
        Log.d(TAG, "当前模式状态校准：configured=$configuredMode, shouldBeModeOn=$shouldBeModeOn")

        // 校准当前自动模式状态
        AutoModeController.reconcileState(
            context = applicationContext,
            configuredMode = configuredMode,
            shouldBeModeOn = shouldBeModeOn
        )

        // 调度前先清理旧闹钟
        cancelDndAlarms()

        val (nextStartMillis, nextEndMillis) =
            AutoModeScheduleCalculator.findNextAlarmTimes(blocks, referenceMillis)

        if (nextStartMillis == null && nextEndMillis == null) {
            return Result.success()
        }

        nextStartMillis?.let { scheduleDndAlarm(it, zoneId, isStartAction = true) }
        nextEndMillis?.let { scheduleDndAlarm(it, zoneId, isStartAction = false) }

        return Result.success()
    }

    /** 加载参考日期前一天至未来数天的有效课程区间，并计算合并与偏移块。 */
    private suspend fun loadOffsetBlocks(
        referenceTime: LocalDateTime,
        zoneId: ZoneId,
        offset: AutoModeOffset
    ): List<TimeInterval> {
        val baseDate = referenceTime.toLocalDate()
        // 向前多取 1 天，兼容跨午夜或结束延后跨越零点的课程块
        val startDate = baseDate.minusDays(1).format(DATE_FORMATTER)
        val endDate = baseDate.plusDays(DND_SCHEDULER_CHECK_DAYS - 1).format(DATE_FORMATTER)

        val rawIntervals = widgetRepository.getWidgetCoursesByDateRange(startDate, endDate).first()
            .filter { !it.isSkipped }
            .mapNotNull { course ->
                runCatching {
                    val date = LocalDate.parse(course.date, DATE_FORMATTER)
                    val startMillis = date.atTime(LocalTime.parse(course.startTime))
                        .atZone(zoneId).toInstant().toEpochMilli()
                    val endMillis = date.atTime(LocalTime.parse(course.endTime))
                        .atZone(zoneId).toInstant().toEpochMilli()
                    TimeInterval(startMillis, endMillis)
                }.onFailure { e ->
                    Log.w(TAG, "忽略时间格式异常的课程区间: ${course.date} ${course.startTime}-${course.endTime}", e)
                }.getOrNull()
            }

        return AutoModeScheduleCalculator.buildOffsetBlocks(rawIntervals, offset)
    }

    /**
     * 设置一个精确的模式闹钟。
     */
    private fun scheduleDndAlarm(
        triggerTimeMillis: Long,
        zoneId: ZoneId,
        isStartAction: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Log.w(TAG, "无法设置精确闹钟：缺少权限")
            return
        }

        // 50001 为开启，50002 为关闭
        val dndActionValue = if (isStartAction) {
            CourseAlarmReceiver.DND_ACTION_START
        } else {
            CourseAlarmReceiver.DND_ACTION_END
        }
        val requestCode = DND_ALARM_ID_BASE + if (isStartAction) 1 else 2

        val intent = Intent(applicationContext, CourseAlarmReceiver::class.java).apply {
            this.action = CourseAlarmReceiver.ACTION_COURSE_REMIND
            putExtra(CourseAlarmReceiver.EXTRA_DND_ACTION, dndActionValue)
            putExtra(CourseAlarmReceiver.EXTRA_ALARM_SLOT_ID, requestCode)
            putExtra(CourseAlarmReceiver.EXTRA_ALARM_TRIGGER_TIME, triggerTimeMillis)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerTimeMillis, showIntent)
        alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)

        val triggerDateTime = Instant.ofEpochMilli(triggerTimeMillis).atZone(zoneId).toLocalDateTime()
        Log.i(TAG, "已调度模式闹钟 [${if (isStartAction) "开启" else "关闭"}]: $triggerDateTime (ID: $requestCode)")
    }

    /**
     * 取消所有由模式 Scheduler 设置的闹钟。
     */
    private fun cancelDndAlarms() {
        // 循环注销 50001 (开启) 和 50002 (关闭)
        listOf(1, 2).forEach { offset ->
            val requestCode = DND_ALARM_ID_BASE + offset
            val intent = Intent(applicationContext, CourseAlarmReceiver::class.java).apply {
                this.action = CourseAlarmReceiver.ACTION_COURSE_REMIND
            }
            val pendingIntent = PendingIntent.getBroadcast(
                applicationContext,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            pendingIntent?.let {
                alarmManager.cancel(it)
                it.cancel()
                val label = if (offset == 1) "开启" else "关闭"
                Log.d(TAG, "已从系统注销模式[$label]闹钟，ID: $requestCode")
            }
        }
    }
}
