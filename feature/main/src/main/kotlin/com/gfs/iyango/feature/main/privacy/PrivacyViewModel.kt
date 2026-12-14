package com.gfs.iyango.feature.main.privacy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.AppSettingsPort
import com.gfs.iyango.core.domain.BiometricAuthResult
import com.gfs.iyango.core.domain.BiometricAvailability
import com.gfs.iyango.core.domain.BiometricPromptPort
import com.gfs.iyango.core.domain.PrivacyLockScope
import com.gfs.iyango.core.domain.PrivacyLockSessionPort
import com.gfs.iyango.core.domain.runSuspendCatching
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PrivacyUiState(
    val biometricLockGrades: Boolean = false,
    val biometricLockCredentials: Boolean = false,
    val preventSensitiveScreenshots: Boolean = false,
    val allowAppFunctionsGrades: Boolean = false,
    val biometricAvailability: BiometricAvailability = BiometricAvailability.UNAVAILABLE,
    val busy: Boolean = false,
    val notice: String? = null,
) {
    val canUseBiometric: Boolean
        get() = biometricAvailability == BiometricAvailability.AVAILABLE

    /** 系统助手读成绩实际生效状态：开启授权且未启用成绩生物识别锁。 */
    val appFunctionsGradesEffective: Boolean
        get() = allowAppFunctionsGrades && !biometricLockGrades
}

@HiltViewModel
class PrivacyViewModel @Inject constructor(
    private val appSettings: AppSettingsPort,
    private val biometricPrompt: BiometricPromptPort,
    private val lockSession: PrivacyLockSessionPort,
) : ViewModel() {

    private val availability = MutableStateFlow(biometricPrompt.availability())
    private val busy = MutableStateFlow(false)
    private val notice = MutableStateFlow<String?>(null)

    val uiState: StateFlow<PrivacyUiState> = combine(
        appSettings.appPreferences,
        availability,
        busy,
        notice,
    ) { prefs, avail, isBusy, message ->
        PrivacyUiState(
            biometricLockGrades = prefs.biometricLockGrades,
            biometricLockCredentials = prefs.biometricLockCredentials,
            preventSensitiveScreenshots = prefs.preventSensitiveScreenshots,
            allowAppFunctionsGrades = prefs.allowAppFunctionsGrades,
            biometricAvailability = avail,
            busy = isBusy,
            notice = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PrivacyUiState(biometricAvailability = availability.value),
    )

    fun refreshAvailability() {
        availability.value = biometricPrompt.availability()
    }

    fun setBiometricLockGrades(enabled: Boolean) {
        updateBiometricLock(
            scope = PrivacyLockScope.GRADES,
            enabled = enabled,
            title = if (enabled) "验证以开启成绩隐私锁" else "验证以关闭成绩隐私锁",
        ) { current, target ->
            current.copy(biometricLockGrades = target)
        }
    }

    fun setBiometricLockCredentials(enabled: Boolean) {
        updateBiometricLock(
            scope = PrivacyLockScope.CREDENTIALS,
            enabled = enabled,
            title = if (enabled) "验证以开启账号与密钥锁" else "验证以关闭账号与密钥锁",
        ) { current, target ->
            current.copy(biometricLockCredentials = target)
        }
    }

    fun setPreventSensitiveScreenshots(enabled: Boolean) {
        viewModelScope.launch {
            runSuspendCatching {
                appSettings.transformAppPreferences { it.copy(preventSensitiveScreenshots = enabled) }
            }.onFailure {
                notice.value = "保存失败，请重试"
            }
        }
    }

    fun setAllowAppFunctionsGrades(enabled: Boolean) {
        viewModelScope.launch {
            runSuspendCatching {
                appSettings.transformAppPreferences { it.copy(allowAppFunctionsGrades = enabled) }
            }.onFailure {
                notice.value = "保存失败，请重试"
            }
        }
    }

    fun consumeNotice() {
        notice.value = null
    }

    private fun updateBiometricLock(
        scope: PrivacyLockScope,
        enabled: Boolean,
        title: String,
        transform: (com.gfs.iyango.core.model.AppPreferences, Boolean) -> com.gfs.iyango.core.model.AppPreferences,
    ) {
        if (busy.value) return
        val currentAvailability = biometricPrompt.availability()
        availability.value = currentAvailability
        if (enabled && currentAvailability != BiometricAvailability.AVAILABLE) {
            notice.value = when (currentAvailability) {
                BiometricAvailability.NOT_ENROLLED -> "请先在系统设置中录入指纹或锁屏密码"
                BiometricAvailability.UNAVAILABLE -> "当前设备不支持系统生物识别或锁屏验证"
                BiometricAvailability.AVAILABLE -> null
            }
            return
        }
        viewModelScope.launch {
            busy.value = true
            try {
                if (currentAvailability == BiometricAvailability.AVAILABLE) {
                    when (val result = biometricPrompt.authenticate(title = title)) {
                        BiometricAuthResult.Succeeded -> Unit
                        BiometricAuthResult.Cancelled -> return@launch
                        is BiometricAuthResult.Failed -> {
                            notice.value = result.message
                            return@launch
                        }
                    }
                }
                runSuspendCatching {
                    appSettings.transformAppPreferences { transform(it, enabled) }
                }.onSuccess {
                    if (enabled) {
                        // 刚通过原生验证并开启锁，保持当前会话已解锁，退后台超 30 秒再重锁。
                        lockSession.markUnlocked(scope)
                    } else {
                        lockSession.lockScope(scope)
                    }
                }.onFailure {
                    notice.value = "保存失败，请重试"
                }
            } finally {
                busy.value = false
            }
        }
    }
}
