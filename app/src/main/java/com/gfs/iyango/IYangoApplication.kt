package com.gfs.iyango

import android.app.Activity
import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.gfs.iyango.core.domain.AppSettingsPort
import com.gfs.iyango.core.domain.AppUpdatePort
import com.gfs.iyango.core.domain.AutoSilentCoordinatorPort
import com.gfs.iyango.core.domain.CalendarCoordinatorPort
import com.gfs.iyango.core.domain.GradeCheckTrigger
import com.gfs.iyango.core.domain.GradeMonitorCoordinatorPort
import com.gfs.iyango.core.domain.OutdoorWeatherSchedulerPort
import com.gfs.iyango.core.domain.PrivacyLockSessionPort
import com.gfs.iyango.core.domain.RefreshCoordinatorPort
import com.gfs.iyango.core.domain.RefreshResource
import com.gfs.iyango.core.domain.ReminderCoordinatorPort
import com.gfs.iyango.core.domain.WebDavSyncPort
import com.gfs.iyango.core.domain.runSuspendCatching
import com.gfs.iyango.data.repository.GradeRefreshHandler
import com.gfs.iyango.data.repository.ProfileRefreshHandler
import com.gfs.iyango.data.repository.RefreshHandlerRegistry
import com.gfs.iyango.data.repository.SchoolTimetableRefreshHandler
import com.gfs.iyango.data.seed.DemoSeeder
import com.gfs.iyango.feature.main.settings.WallpaperBitmapCache
import com.gfs.iyango.platform.android.AndroidBiometricPromptManager
import com.gfs.iyango.platform.android.AndroidCampusPrintManager
import com.gfs.iyango.platform.android.AndroidNfcTagManager
import com.gfs.iyango.platform.android.AndroidWidgetUpdater
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 应用入口：主线程只注册轻量生命周期回调，数据库、偏好与后台协调器均在 IO 线程按需创建。
 *
 * 多 Activity 架构（P1）：回前台刷新 / 提醒复核 / 自动检查更新从 MainActivity.onStart
 * 迁到进程级生命周期——[AppForegroundTracker] 统计非配置变更的 startedActivityCount，
 * 仅当应用真正进入前台（计数 0→1）时触发；从二级页退回 MainActivity 不再误触发。
 */
@HiltAndroidApp
class IYangoApplication : Application(), Configuration.Provider {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var demoSeeder: Lazy<DemoSeeder>
    @Inject lateinit var widgetUpdater: Lazy<AndroidWidgetUpdater>
    @Inject lateinit var refreshHandlers: Lazy<RefreshHandlerRegistry>
    @Inject lateinit var timetableRefreshHandler: Lazy<SchoolTimetableRefreshHandler>
    @Inject lateinit var gradeRefreshHandler: Lazy<GradeRefreshHandler>
    @Inject lateinit var profileRefreshHandler: Lazy<ProfileRefreshHandler>
    @Inject lateinit var refreshCoordinator: Lazy<RefreshCoordinatorPort>
    @Inject lateinit var reminderCoordinator: Lazy<ReminderCoordinatorPort>
    @Inject lateinit var calendarCoordinator: Lazy<CalendarCoordinatorPort>
    @Inject lateinit var gradeMonitorCoordinator: Lazy<GradeMonitorCoordinatorPort>
    @Inject lateinit var appUpdate: Lazy<AppUpdatePort>
    @Inject lateinit var autoSilentCoordinator: Lazy<AutoSilentCoordinatorPort>
    @Inject lateinit var webDavSync: Lazy<WebDavSyncPort>
    @Inject lateinit var privacyLockSession: Lazy<PrivacyLockSessionPort>
    @Inject lateinit var biometricPromptManager: Lazy<AndroidBiometricPromptManager>
    @Inject lateinit var campusPrintManager: Lazy<AndroidCampusPrintManager>
    @Inject lateinit var nfcTagManager: Lazy<AndroidNfcTagManager>
    @Inject lateinit var appSettings: Lazy<AppSettingsPort>
    @Inject lateinit var outdoorWeatherScheduler: Lazy<OutdoorWeatherSchedulerPort>

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    private lateinit var foregroundTracker: AppForegroundTracker
    private var hasEnteredForeground = false

    override fun onCreate() {
        super.onCreate()
        // 惰性登记刷新处理器：后台进程（成绩闹钟）不经过前台回调，也能按需创建 handler。
        refreshHandlers.get().apply {
            registerFactory(RefreshResource.TIMETABLE) { timetableRefreshHandler.get() }
            registerFactory(RefreshResource.GRADES) { gradeRefreshHandler.get() }
            registerFactory(RefreshResource.PROFILE) { profileRefreshHandler.get() }
        }
        foregroundTracker = AppForegroundTracker(
            onEnterForeground = { onAppEnteredForeground() },
            onEnterBackground = { privacyLockSession.get().onAppBackgrounded(SystemClock.elapsedRealtime()) },
        )
        registerActivityLifecycleCallbacks(ForegroundLifecycleBridge())
    }

    /** 冷启动依赖各协调器自身的首次流发射；后续回前台才主动复核，避免双倍全量刷新。 */
    private fun onAppEnteredForeground() {
        privacyLockSession.get().onAppForegrounded(SystemClock.elapsedRealtime())
        val isColdStart = !hasEnteredForeground
        hasEnteredForeground = true
        applicationScope.launch {
            if (isColdStart) {
                runSuspendCatching { seedDemoDataOnce() }.onFailure { Log.e(TAG, "演示数据播种失败", it) }
                // 创建即启动各自的防抖观察流，勿再追加一次 refresh/updateAll。
                reminderCoordinator.get()
                autoSilentCoordinator.get()
                calendarCoordinator.get()
                widgetUpdater.get()
                runSuspendCatching { gradeMonitorCoordinator.get().syncSchedule() }
                runSuspendCatching {
                    val prefs = appSettings.get().appPreferences.first()
                    outdoorWeatherScheduler.get().syncSchedule(
                        prefs.outdoorWeatherEnabled && prefs.outdoorWeatherNotifyEnabled,
                    )
                }
            } else {
                runSuspendCatching { reminderCoordinator.get().refresh() }
                runSuspendCatching { autoSilentCoordinator.get().refresh() }
                runSuspendCatching { calendarCoordinator.get().refresh() }
            }
            runSuspendCatching { refreshCoordinator.get().onForeground() }
            runSuspendCatching {
                gradeMonitorCoordinator.get().checkOnTrigger(GradeCheckTrigger.FOREGROUND_SILENT)
            }
            runSuspendCatching { webDavSync.get().syncIfDue() }
        }
        applicationScope.launch {
            runSuspendCatching { appUpdate.get().checkOnLaunch() }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) WallpaperBitmapCache.trim()
    }

    /** 跨冷启动记录初始化结果；展示课程只允许进入 Debug 包。 */
    private suspend fun seedDemoDataOnce() {
        val prefs = getSharedPreferences(DEMO_PREFS, MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_DEMO_SEEDED, false)) {
            demoSeeder.get().seedDemoIfEmpty()
            prefs.edit().putBoolean(KEY_DEMO_SEEDED, true).apply()
        }
        val isDebug = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebug && !prefs.getBoolean(KEY_SHOWCASE_SEEDED, false)) {
            demoSeeder.get().ensureTestShowcaseCourses()
            prefs.edit().putBoolean(KEY_SHOWCASE_SEEDED, true).apply()
        }
    }

    private inner class ForegroundLifecycleBridge : ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            foregroundTracker.onActivityStarted()
        }

        override fun onActivityStopped(activity: Activity) {
            foregroundTracker.onActivityStopped(activity.isChangingConfigurations)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) {
            biometricPromptManager.get().onActivityResumed(activity)
            campusPrintManager.get().onActivityResumed(activity)
            nfcTagManager.get().onActivityResumed(activity)
        }

        override fun onActivityPaused(activity: Activity) {
            biometricPromptManager.get().onActivityPaused(activity)
            campusPrintManager.get().onActivityPaused(activity)
            nfcTagManager.get().onActivityPaused(activity)
        }
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private companion object {
        private const val TAG = "IYangoApplication"
        private const val DEMO_PREFS = "demo_seed"
        private const val KEY_DEMO_SEEDED = "demo_seeded"
        private const val KEY_SHOWCASE_SEEDED = "showcase_seeded"
    }
}
