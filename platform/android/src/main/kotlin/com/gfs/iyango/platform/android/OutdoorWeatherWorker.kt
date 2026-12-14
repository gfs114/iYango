package com.gfs.iyango.platform.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gfs.iyango.core.domain.AppSettingsPort
import com.gfs.iyango.core.domain.EffectiveSchedulePort
import com.gfs.iyango.core.domain.OutdoorWeatherAlert
import com.gfs.iyango.core.domain.OutdoorWeatherEvaluator
import com.gfs.iyango.core.domain.OutdoorWeatherSchedulerPort
import com.gfs.iyango.core.domain.WeatherRepositoryPort
import com.gfs.iyango.core.domain.runSuspendCatching
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * 户外课恶劣天气后台周期检查 Worker（每 3 小时运行，零定位权限，仅联网时触发）。
 *
 * 仅在当日存在 `course.isOutdoor == true` 的未结束课程且命中降雨/雷暴/极端高低温时推送通知，
 * 并按 `yyyy-MM-dd|occurrenceId` 在本地去重，避免重复打扰。
 */
@HiltWorker
class OutdoorWeatherWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val appSettings: AppSettingsPort,
    private val effectiveSchedule: EffectiveSchedulePort,
    private val weatherRepository: WeatherRepositoryPort,
    private val clock: Clock,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = runSuspendCatching { appSettings.appPreferences.first() }.getOrNull()
            ?: return Result.success()
        if (!prefs.outdoorWeatherEnabled || !prefs.outdoorWeatherNotifyEnabled) {
            return Result.success()
        }
        val now = LocalDateTime.now(clock)
        val today = now.toLocalDate()
        val day = runSuspendCatching { effectiveSchedule.resolveDay(today) }.getOrNull()
            ?: return Result.success()
        if (day.occurrences.none { it.course.isOutdoor }) {
            return Result.success()
        }

        val forecast = runSuspendCatching {
            weatherRepository.fetchForecast(prefs.outdoorWeatherCityId, forceRefresh = false)
        }.getOrNull() ?: return Result.success()

        val alerts = OutdoorWeatherEvaluator.upcomingAdverseAlerts(day.occurrences, forecast, now)
        if (alerts.isEmpty()) return Result.success()

        val notifiedPrefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val todayPrefix = "$today|"
        val existingKeys = notifiedPrefs.getStringSet(KEY_NOTIFIED, emptySet()).orEmpty()
            .filter { it.startsWith(todayPrefix) }
            .toMutableSet()

        val fresh = alerts.filter { "$todayPrefix${it.occurrenceId}" !in existingKeys }
        if (fresh.isEmpty()) return Result.success()

        if (postWeatherAlertNotification(applicationContext, fresh)) {
            fresh.forEach { existingKeys += "$todayPrefix${it.occurrenceId}" }
            notifiedPrefs.edit().putStringSet(KEY_NOTIFIED, existingKeys).apply()
        }
        return Result.success()
    }

    companion object {
        internal const val CHANNEL_ID = "campus_outdoor_weather"
        private const val NOTIFICATION_ID = 74021
        private const val PREFS_NAME = "iyango_outdoor_weather_notified"
        private const val KEY_NOTIFIED = "notified_occurrences"

        internal fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "户外课天气预警",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "体育课或户外实验课时段遇到降雨或极端气温时提醒"
            }
            manager.createNotificationChannel(channel)
        }

        @SuppressLint("MissingPermission")
        internal fun postWeatherAlertNotification(
            context: Context,
            alerts: List<OutdoorWeatherAlert>,
        ): Boolean {
            if (alerts.isEmpty()) return false
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            ensureChannel(context)
            val first = alerts.first()
            val title = if (alerts.size == 1) {
                "户外课天气提醒 ${first.badgeText}"
            } else {
                "今日 ${alerts.size} 节户外课有天气预警"
            }
            val body = if (alerts.size == 1) {
                first.detailText
            } else {
                alerts.joinToString("\n") { it.detailText }
            }
            val launchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("iyango://open/today")).apply {
                setPackage(context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_course)
                .setContentTitle(title)
                .setContentText(first.detailText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            return runCatching {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
                true
            }.getOrDefault(false)
        }
    }
}

/** 户外课恶劣天气 WorkManager 周期调度器。 */
@Singleton
class AndroidOutdoorWeatherScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : OutdoorWeatherSchedulerPort {

    override fun syncSchedule(enabled: Boolean) {
        runCatching {
            val wm = WorkManager.getInstance(context.applicationContext ?: context)
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<OutdoorWeatherWorker>(
                    REPEAT_INTERVAL_HOURS,
                    TimeUnit.HOURS,
                )
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiredNetworkType(NetworkType.CONNECTED)
                            .build(),
                    )
                    .build()
                wm.enqueueUniquePeriodicWork(
                    UNIQUE_OUTDOOR_WEATHER,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request,
                )
            } else {
                wm.cancelUniqueWork(UNIQUE_OUTDOOR_WEATHER)
            }
        }
    }

    companion object {
        const val UNIQUE_OUTDOOR_WEATHER = "iyango_outdoor_weather"
        private const val REPEAT_INTERVAL_HOURS = 3L
    }
}
