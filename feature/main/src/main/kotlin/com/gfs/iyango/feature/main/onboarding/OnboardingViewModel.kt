package com.gfs.iyango.feature.main.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.AppSettingsPort
import com.gfs.iyango.core.domain.BiometricAuthResult
import com.gfs.iyango.core.domain.BiometricAvailability
import com.gfs.iyango.core.domain.BiometricPromptPort
import com.gfs.iyango.core.domain.OnboardingPort
import com.gfs.iyango.core.domain.RefreshCoordinatorPort
import com.gfs.iyango.core.domain.RefreshResource
import com.gfs.iyango.core.domain.ReminderCoordinatorPort
import com.gfs.iyango.core.domain.ReminderPlatformPort
import com.gfs.iyango.core.domain.SchoolAuthPort
import com.gfs.iyango.core.domain.ThemeMode
import com.gfs.iyango.core.domain.ThemeSettings
import com.gfs.iyango.core.domain.ThemeSettingsPort
import com.gfs.iyango.core.domain.TimetableRepositoryPort
import com.gfs.iyango.core.domain.runSuspendCatching
import com.gfs.iyango.core.model.AppPreferences
import com.gfs.iyango.core.model.BottomBarStyle
import com.gfs.iyango.core.model.ReminderSettings
import com.gfs.iyango.core.model.SchoolLoginResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 新用户 5 镜头一镜到底实操向导状态（支持首次当场真生效与重看纯沙盒隔离）。 */
data class OnboardingUiState(
    val account: String = "",
    val password: String = "",
    val rememberPassword: Boolean = true,
    val submitting: Boolean = false,
    val loginError: String? = null,
    val suggestWebLogin: Boolean = false,
    val connectedLabel: String? = null,
    val importedTimetableName: String? = null,
    val justLoggedIn: Boolean = false,
    // 镜头 1：主题与默认页
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val defaultStartTab: Int = 0,
    // 镜头 2：底部栏样式
    val bottomBarStyle: BottomBarStyle = BottomBarStyle.LIQUID_GLASS,
    // 镜头 3：课前提醒与实时活动
    val reminderEnabled: Boolean = false,
    val ongoingProgressEnabled: Boolean = true,
    val notificationsAllowed: Boolean = true,
    val exactAlarmsAllowed: Boolean = true,
    val permissionError: String? = null,
    // 镜头 4：隐私保护
    val biometricAvailable: Boolean = false,
    val biometricLockGrades: Boolean = false,
    val preventSensitiveScreenshots: Boolean = false,
    val biometricBusy: Boolean = false,
    val privacyError: String? = null,
) {
    val isConnected: Boolean get() = !connectedLabel.isNullOrBlank()
    val hasImportedTimetable: Boolean get() = !importedTimetableName.isNullOrBlank()
    val canSubmit: Boolean get() = account.trim().isNotEmpty() && password.isNotEmpty() && !submitting
}

private data class LoginFormSlice(
    val account: String,
    val password: String,
    val rememberPassword: Boolean,
    val submitting: Boolean,
    val loginError: String?,
    val suggestWebLogin: Boolean,
)

private data class RuntimeCheckSlice(
    val notificationsAllowed: Boolean,
    val exactAlarmsAllowed: Boolean,
    val biometricAvailable: Boolean,
    val permissionError: String?,
    val biometricBusy: Boolean,
    val privacyError: String?,
)

private data class PersistedSettingsSlice(
    val theme: ThemeSettings,
    val prefs: AppPreferences,
    val reminder: ReminderSettings,
    val importedTimetableName: String?,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val onboardingPort: OnboardingPort,
    private val schoolAuth: SchoolAuthPort,
    private val refreshCoordinator: RefreshCoordinatorPort,
    private val timetableRepository: TimetableRepositoryPort,
    private val themeSettingsPort: ThemeSettingsPort,
    private val appSettings: AppSettingsPort,
    private val reminderCoordinator: ReminderCoordinatorPort,
    private val reminderPlatform: ReminderPlatformPort,
    private val biometricPrompt: BiometricPromptPort,
) : ViewModel() {

    val pendingOnboarding: StateFlow<Boolean> = onboardingPort.pendingOnboarding

    private val account = MutableStateFlow("")
    private val password = MutableStateFlow("")
    private val rememberPassword = MutableStateFlow(true)
    private val submitting = MutableStateFlow(false)
    private val loginError = MutableStateFlow<String?>(null)
    private val suggestWebLogin = MutableStateFlow(false)
    private val justLoggedIn = MutableStateFlow(false)

    private val notificationsAllowed = MutableStateFlow(readNotificationsAllowed())
    private val exactAlarmsAllowed = MutableStateFlow(readExactAlarmsAllowed())
    private val biometricAvailable = MutableStateFlow(readBiometricAvailable())
    private val permissionError = MutableStateFlow<String?>(null)
    private val biometricBusy = MutableStateFlow(false)
    private val privacyError = MutableStateFlow<String?>(null)

    private var requestSeq = 0L

    private val loginFormFlow = combine(
        combine(account, password, rememberPassword) { acc, pwd, remember -> Triple(acc, pwd, remember) },
        combine(submitting, loginError, suggestWebLogin) { busy, error, web -> Triple(busy, error, web) },
    ) { (acc, pwd, remember), (busy, error, web) ->
        LoginFormSlice(acc, pwd, remember, busy, error, web)
    }

    private val runtimeCheckFlow = combine(
        combine(notificationsAllowed, exactAlarmsAllowed, biometricAvailable) { n, e, b -> Triple(n, e, b) },
        combine(permissionError, biometricBusy, privacyError) { pe, bb, pr -> Triple(pe, bb, pr) },
    ) { (n, e, b), (pe, bb, pr) ->
        RuntimeCheckSlice(
            notificationsAllowed = n,
            exactAlarmsAllowed = e,
            biometricAvailable = b,
            permissionError = pe,
            biometricBusy = bb,
            privacyError = pr,
        )
    }

    private val persistedFlow = combine(
        themeSettingsPort.settings,
        appSettings.appPreferences,
        appSettings.reminderSettings,
        timetableRepository.observeAll(),
    ) { theme, prefs, reminder, timetables ->
        val importedName = (timetables.firstOrNull { it.isCurrent } ?: timetables.firstOrNull())
            ?.name
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: if (timetables.isNotEmpty()) "已导入课表" else null
        PersistedSettingsSlice(theme, prefs, reminder, importedName)
    }

    val uiState: StateFlow<OnboardingUiState> = combine(
        loginFormFlow,
        schoolAuth.observeActiveConnection(),
        justLoggedIn,
        persistedFlow,
        runtimeCheckFlow,
    ) { form, connection, loggedInNow, persisted, runtime ->
        val label = connection?.let { conn ->
            conn.profile.displayName.ifBlank { conn.maskedAccount }
        }
        OnboardingUiState(
            account = form.account,
            password = form.password,
            rememberPassword = form.rememberPassword,
            submitting = form.submitting,
            loginError = form.loginError,
            suggestWebLogin = form.suggestWebLogin,
            connectedLabel = label,
            importedTimetableName = persisted.importedTimetableName,
            justLoggedIn = loggedInNow,
            themeMode = persisted.theme.themeMode,
            dynamicColor = persisted.theme.dynamicColor,
            defaultStartTab = persisted.prefs.defaultStartTab.coerceIn(0, 1),
            bottomBarStyle = persisted.prefs.bottomBarStyle,
            reminderEnabled = persisted.reminder.enabled,
            ongoingProgressEnabled = persisted.reminder.ongoingProgressEnabled,
            notificationsAllowed = runtime.notificationsAllowed,
            exactAlarmsAllowed = runtime.exactAlarmsAllowed,
            permissionError = runtime.permissionError,
            biometricAvailable = runtime.biometricAvailable,
            biometricLockGrades = persisted.prefs.biometricLockGrades,
            preventSensitiveScreenshots = persisted.prefs.preventSensitiveScreenshots,
            biometricBusy = runtime.biometricBusy,
            privacyError = runtime.privacyError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OnboardingUiState(
            notificationsAllowed = notificationsAllowed.value,
            exactAlarmsAllowed = exactAlarmsAllowed.value,
            biometricAvailable = biometricAvailable.value,
        ),
    )

    fun refreshSystemPermissions() {
        notificationsAllowed.value = readNotificationsAllowed()
        exactAlarmsAllowed.value = readExactAlarmsAllowed()
        biometricAvailable.value = readBiometricAvailable()
    }

    fun onAccountChange(value: String) {
        if (submitting.value) return
        account.value = value
        loginError.value = null
        suggestWebLogin.value = false
    }

    fun onPasswordChange(value: String) {
        if (submitting.value) return
        password.value = value
        loginError.value = null
        suggestWebLogin.value = false
    }

    fun onRememberPasswordChange(value: Boolean) {
        if (submitting.value) return
        rememberPassword.value = value
    }

    fun submitLogin() {
        if (submitting.value) return
        val accountValue = account.value.trim()
        val passwordValue = password.value
        if (accountValue.isEmpty() || passwordValue.isEmpty()) {
            loginError.value = "请输入学号和密码"
            return
        }
        val seq = ++requestSeq
        submitting.value = true
        loginError.value = null
        suggestWebLogin.value = false
        viewModelScope.launch {
            val result = try {
                schoolAuth.login(accountValue, passwordValue, rememberPassword.value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                SchoolLoginResult.Failed("登录失败，请稍后重试")
            }
            if (seq != requestSeq) return@launch
            submitting.value = false
            // 无论成功或失败立刻清空内存中的密码明文。
            password.value = ""
            when (result) {
                is SchoolLoginResult.Success -> {
                    account.value = ""
                    loginError.value = null
                    suggestWebLogin.value = false
                    justLoggedIn.value = true
                    silentPostLoginSync()
                }
                is SchoolLoginResult.Rejected -> {
                    loginError.value = result.message
                    suggestWebLogin.value = false
                }
                is SchoolLoginResult.RequiresWebLogin -> {
                    loginError.value = result.message
                    suggestWebLogin.value = true
                }
                is SchoolLoginResult.Failed -> {
                    loginError.value = result.message
                    suggestWebLogin.value = false
                }
            }
        }
    }

    fun consumeJustLoggedIn() {
        justLoggedIn.value = false
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            runSuspendCatching {
                val current = themeSettingsPort.settings.first()
                if (current.themeMode != mode) {
                    themeSettingsPort.update(current.copy(themeMode = mode))
                }
            }
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            runSuspendCatching {
                val current = themeSettingsPort.settings.first()
                if (current.dynamicColor != enabled) {
                    themeSettingsPort.update(current.copy(dynamicColor = enabled))
                }
            }
        }
    }

    fun setDefaultStartTab(tab: Int) {
        val target = tab.coerceIn(0, 1)
        viewModelScope.launch {
            runSuspendCatching {
                appSettings.transformAppPreferences { it.copy(defaultStartTab = target) }
            }
        }
    }

    fun setBottomBarStyle(style: BottomBarStyle) {
        viewModelScope.launch {
            runSuspendCatching {
                appSettings.transformAppPreferences { it.copy(bottomBarStyle = style) }
            }
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        permissionError.value = null
        viewModelScope.launch {
            runSuspendCatching {
                reminderCoordinator.setEnabled(enabled)
                if (enabled) {
                    reminderCoordinator.refresh()
                }
            }
            refreshSystemPermissions()
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        refreshSystemPermissions()
        if (granted) {
            permissionError.value = null
            setReminderEnabled(true)
        } else {
            permissionError.value = "未授予通知权限"
        }
    }

    fun setOngoingProgressEnabled(enabled: Boolean) {
        viewModelScope.launch {
            runSuspendCatching {
                reminderCoordinator.setOngoingProgressEnabled(enabled)
            }
        }
    }

    fun setBiometricLockGrades(enabled: Boolean) {
        if (biometricBusy.value) return
        privacyError.value = null
        val availability = runCatching { biometricPrompt.availability() }
            .getOrDefault(BiometricAvailability.UNAVAILABLE)
        biometricAvailable.value = availability == BiometricAvailability.AVAILABLE

        if (enabled && availability != BiometricAvailability.AVAILABLE) {
            privacyError.value = when (availability) {
                BiometricAvailability.NOT_ENROLLED -> "请先在系统设置中录入锁屏或生物识别"
                BiometricAvailability.UNAVAILABLE -> "当前设备不支持生物识别"
                BiometricAvailability.AVAILABLE -> null
            }
            return
        }

        biometricBusy.value = true
        viewModelScope.launch {
            try {
                if (enabled) {
                    when (val result = biometricPrompt.authenticate(title = "启用成绩隐私锁")) {
                        BiometricAuthResult.Succeeded -> Unit
                        BiometricAuthResult.Cancelled -> return@launch
                        is BiometricAuthResult.Failed -> {
                            privacyError.value = result.message
                            return@launch
                        }
                    }
                }
                runSuspendCatching {
                    appSettings.transformAppPreferences { it.copy(biometricLockGrades = enabled) }
                }.onFailure {
                    privacyError.value = "保存失败，请重试"
                }
            } finally {
                biometricBusy.value = false
            }
        }
    }

    fun setPreventSensitiveScreenshots(enabled: Boolean) {
        privacyError.value = null
        viewModelScope.launch {
            runSuspendCatching {
                appSettings.transformAppPreferences { it.copy(preventSensitiveScreenshots = enabled) }
            }
        }
    }

    fun markCompleted() {
        password.value = ""
        onboardingPort.markCompleted()
    }

    private fun silentPostLoginSync() {
        viewModelScope.launch { runCatching { refreshCoordinator.refresh(RefreshResource.TIMETABLE) } }
        viewModelScope.launch { runCatching { refreshCoordinator.refresh(RefreshResource.PROFILE) } }
    }

    private fun readNotificationsAllowed(): Boolean =
        runCatching { reminderPlatform.notificationsAllowed() }.getOrDefault(true)

    private fun readExactAlarmsAllowed(): Boolean =
        runCatching { reminderPlatform.exactAlarmsAllowed() }.getOrDefault(true)

    private fun readBiometricAvailable(): Boolean =
        runCatching { biometricPrompt.availability() == BiometricAvailability.AVAILABLE }.getOrDefault(false)
}
