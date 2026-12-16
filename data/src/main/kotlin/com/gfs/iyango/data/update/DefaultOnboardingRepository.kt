package com.gfs.iyango.data.update

import android.content.Context
import android.content.SharedPreferences
import com.gfs.iyango.core.domain.OnboardingCheckOutcome
import com.gfs.iyango.core.domain.OnboardingEvaluator
import com.gfs.iyango.core.domain.OnboardingPort
import com.gfs.iyango.core.domain.WhatsNewUpgradeEvaluator
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * 新用户一镜到底功能引导本地状态仓储。
 *
 * - 独立落盘于 `iyango_onboarding_prefs`，不污染业务设置备份；
 * - 需在 `WhatsNewPort.evaluateSyncOnLaunch` 之前评估，联合检查 `iyango_whats_new_prefs`
 *   与系统安装/更新时间差，确保仅全新安装自动弹出，存量老用户零打扰。
 */
@Singleton
class DefaultOnboardingRepository internal constructor(
    private val installTimestampsProvider: () -> Pair<Long, Long>,
    private val onboardingPrefsProvider: () -> SharedPreferences,
    private val whatsNewPrefsProvider: () -> SharedPreferences,
) : OnboardingPort {

    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(
        installTimestampsProvider = { readInstallTimestamps(context) },
        onboardingPrefsProvider = { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) },
        whatsNewPrefsProvider = { context.getSharedPreferences(WHATS_NEW_PREFS_NAME, Context.MODE_PRIVATE) },
    )

    private val _pendingOnboarding = MutableStateFlow(false)
    override val pendingOnboarding: StateFlow<Boolean> = _pendingOnboarding.asStateFlow()

    @Volatile
    private var evaluated = false

    override suspend fun evaluateSyncOnLaunch(hasExternalLaunchTarget: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            evaluateBlocking(hasExternalLaunchTarget)
        }

    private fun evaluateBlocking(hasExternalLaunchTarget: Boolean): Boolean {
        if (evaluated) return _pendingOnboarding.value
        synchronized(this) {
            if (evaluated) return _pendingOnboarding.value
            evaluated = true

            val onboardingPrefs = onboardingPrefsProvider()
            val whatsNewPrefs = whatsNewPrefsProvider()
            val (firstInstallMs, lastUpdateMs) = installTimestampsProvider()
            val outcome = OnboardingEvaluator.evaluate(
                completed = onboardingPrefs.getBoolean(KEY_COMPLETED, false),
                hasWhatsNewHistory = whatsNewPrefs.contains(KEY_WHATS_NEW_LAST_SEEN),
                isOverwriteInstall = WhatsNewUpgradeEvaluator.isOverwriteInstall(
                    firstInstallTimeMs = firstInstallMs,
                    lastUpdateTimeMs = lastUpdateMs,
                ),
                hasExternalLaunchTarget = hasExternalLaunchTarget,
                deferredFreshInstall = onboardingPrefs.getBoolean(KEY_DEFERRED_FRESH_INSTALL, false),
            )
            return when (outcome) {
                OnboardingCheckOutcome.SHOW_ONBOARDING -> {
                    _pendingOnboarding.value = true
                    true
                }

                OnboardingCheckOutcome.EXISTING_USER_SKIP -> {
                    onboardingPrefs.edit()
                        .putBoolean(KEY_COMPLETED, true)
                        .remove(KEY_DEFERRED_FRESH_INSTALL)
                        .apply()
                    _pendingOnboarding.value = false
                    false
                }

                OnboardingCheckOutcome.DEFER_FOR_EXTERNAL_TARGET -> {
                    onboardingPrefs.edit()
                        .putBoolean(KEY_DEFERRED_FRESH_INSTALL, true)
                        .apply()
                    _pendingOnboarding.value = false
                    false
                }

                OnboardingCheckOutcome.ALREADY_COMPLETED -> {
                    _pendingOnboarding.value = false
                    false
                }
            }
        }
    }

    override fun markCompleted() {
        _pendingOnboarding.value = false
        evaluated = true
        runCatching {
            onboardingPrefsProvider().edit()
                .putBoolean(KEY_COMPLETED, true)
                .remove(KEY_DEFERRED_FRESH_INSTALL)
                .apply()
        }
    }

    internal companion object {
        const val PREFS_NAME = "iyango_onboarding_prefs"
        const val KEY_COMPLETED = "onboarding_completed"
        const val KEY_DEFERRED_FRESH_INSTALL = "onboarding_deferred_fresh"
        const val WHATS_NEW_PREFS_NAME = "iyango_whats_new_prefs"
        const val KEY_WHATS_NEW_LAST_SEEN = "last_seen_version_code"

        private fun readInstallTimestamps(context: Context): Pair<Long, Long> {
            val info = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }.getOrNull()
            return (info?.firstInstallTime ?: 0L) to (info?.lastUpdateTime ?: 0L)
        }
    }
}
