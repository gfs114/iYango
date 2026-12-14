package com.gfs.iyango.platform.android

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gfs.iyango.core.domain.AutoSilentCoordinatorPort
import com.gfs.iyango.core.domain.CalendarCoordinatorPort
import com.gfs.iyango.core.domain.GradeCheckOutcome
import com.gfs.iyango.core.domain.GradeCheckTrigger
import com.gfs.iyango.core.domain.GradeMonitorCoordinatorPort
import com.gfs.iyango.core.domain.ReminderCoordinatorPort
import com.gfs.iyango.core.domain.runSuspendCatching
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * 基于 WorkManager 的后台查分 Worker：
 * - 带 `NetworkType.CONNECTED` 约束与指数退避，进程被杀或设备重启后系统持久化续跑；
 * - 兼容短间隔冲刺模式与常规多小时间隔（每次完成后由协调器动态重排下一次延迟）。
 */
@HiltWorker
class GradeCheckWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val gradeMonitorCoordinator: GradeMonitorCoordinatorPort,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val raw = inputData.getString(KEY_TRIGGER)
        val trigger = GradeCheckTrigger.entries.firstOrNull { it.name == raw }
            ?: GradeCheckTrigger.BACKGROUND_PERIODIC
        val outcome = runSuspendCatching {
            gradeMonitorCoordinator.checkOnTrigger(trigger)
        }.getOrElse {
            return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
        return when (outcome) {
            GradeCheckOutcome.FAILED -> {
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.success()
            }
            else -> Result.success()
        }
    }

    companion object {
        const val KEY_TRIGGER = "grade_check_trigger"
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}

/**
 * 基于 WorkManager 的系统事件全量重同步 Worker：
 * 承接开机、时间/日期/时区变化、覆盖升级与精确闹钟授权变更，彻底消除广播接收器 10s ANR 风险。
 */
@HiltWorker
class SystemResyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val reminderCoordinator: ReminderCoordinatorPort,
    private val autoSilentCoordinator: AutoSilentCoordinatorPort,
    private val calendarCoordinator: CalendarCoordinatorPort,
    private val gradeMonitorCoordinator: GradeMonitorCoordinatorPort,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        runSuspendCatching { reminderCoordinator.refresh() }
        runSuspendCatching { autoSilentCoordinator.refresh() }
        runSuspendCatching { calendarCoordinator.refresh() }
        runSuspendCatching { gradeMonitorCoordinator.syncSchedule() }
        runSuspendCatching { WidgetRefreshAlarm.refreshAll(applicationContext) }
        return Result.success()
    }
}

/** 统一 WorkManager 入队辅助（安全容错，单元测试无 WorkManager 初始化时不崩）。 */
internal object CampusWorkScheduler {

    const val UNIQUE_GRADE_CHECK = "iyango_grade_check"
    const val UNIQUE_SYSTEM_RESYNC = "iyango_system_resync"

    private const val BACKOFF_DELAY_SECONDS = 30L

    fun buildGradeCheckRequest(
        delayMillis: Long,
        trigger: GradeCheckTrigger = GradeCheckTrigger.BACKGROUND_PERIODIC,
    ) = OneTimeWorkRequestBuilder<GradeCheckWorker>()
        .setInitialDelay(delayMillis.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build(),
        )
        .setBackoffCriteria(
            BackoffPolicy.EXPONENTIAL,
            BACKOFF_DELAY_SECONDS,
            TimeUnit.SECONDS,
        )
        .setInputData(workDataOf(GradeCheckWorker.KEY_TRIGGER to trigger.name))
        .build()

    fun enqueueGradeCheck(
        context: Context,
        delayMillis: Long,
        trigger: GradeCheckTrigger = GradeCheckTrigger.BACKGROUND_PERIODIC,
    ): Boolean = runCatching {
        val request = buildGradeCheckRequest(delayMillis, trigger)
        WorkManager.getInstance(context.applicationContext ?: context)
            .enqueueUniqueWork(UNIQUE_GRADE_CHECK, ExistingWorkPolicy.REPLACE, request)
        true
    }.getOrDefault(false)

    fun cancelGradeCheck(context: Context) {
        runCatching {
            WorkManager.getInstance(context.applicationContext ?: context)
                .cancelUniqueWork(UNIQUE_GRADE_CHECK)
        }
    }

    fun enqueueSystemResync(context: Context): Boolean = runCatching {
        val request = OneTimeWorkRequestBuilder<SystemResyncWorker>().build()
        WorkManager.getInstance(context.applicationContext ?: context)
            .enqueueUniqueWork(UNIQUE_SYSTEM_RESYNC, ExistingWorkPolicy.REPLACE, request)
        true
    }.getOrDefault(false)
}
