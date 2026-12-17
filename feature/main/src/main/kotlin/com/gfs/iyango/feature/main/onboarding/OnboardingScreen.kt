package com.gfs.iyango.feature.main.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.LocalMotionEnabled
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val OnboardingOverlayEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private const val OVERLAY_ENTER_MS = 280
private const val OVERLAY_EXIT_MS = 300
private const val OVERLAY_REDUCED_MS = 150

/**
 * 全新安装同窗口全屏 5 镜头新用户引导宿主：
 * - 入场复用系统启动屏一镜到底图标交接；
 * - 镜头 0～4 所有配置当场真实生效（镜头 3 仅在应用内请求通知权限，精确闹钟为可选入口不强跳）；
 * - 退场轻缩上浮淡出，同步回调 [onExitProgressChanged] 驱动底层主界面景深浮现，
 *   并通过 [onFinished] 同步落位至用户所选默认启动页。
 */
@Composable
fun OnboardingOverlayHost(
    splashHandoffArmed: Boolean,
    iconAlpha: () -> Float = { 1f },
    contentProgress: () -> Float = { 1f },
    onIconBoundsChanged: (Rect) -> Unit = {},
    onExitProgressChanged: (Float) -> Unit = {},
    onOpenWebImport: () -> Unit = {},
    onOpenWebLogin: () -> Unit = {},
    onOpenImport: () -> Unit = {},
    onFinished: (defaultStartTab: Int) -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val motionEnabled = LocalMotionEnabled.current
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted)
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val localEnter = remember(splashHandoffArmed) {
        Animatable(if (splashHandoffArmed) 1f else 0f)
    }
    val exitProgress = remember { Animatable(0f) }
    var dismissing by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(0) }
    var requestedBackToPage by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(splashHandoffArmed, motionEnabled) {
        if (!splashHandoffArmed) {
            localEnter.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (motionEnabled) OVERLAY_ENTER_MS else OVERLAY_REDUCED_MS,
                    easing = OnboardingOverlayEase,
                ),
            )
        }
    }

    LaunchedEffect(uiState.justLoggedIn) {
        if (uiState.justLoggedIn) {
            delay(700)
            viewModel.consumeJustLoggedIn()
        }
    }

    fun triggerDismiss() {
        if (dismissing) return
        dismissing = true
        val chosenStartTab = uiState.defaultStartTab
        haptics.perform(AppHaptic.CONFIRM)
        scope.launch {
            try {
                exitProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (motionEnabled) OVERLAY_EXIT_MS else OVERLAY_REDUCED_MS,
                        easing = OnboardingOverlayEase,
                    ),
                ) {
                    onExitProgressChanged(value)
                }
            } finally {
                onExitProgressChanged(1f)
                viewModel.markCompleted()
                onFinished(chosenStartTab)
            }
        }
    }

    val backEventState = rememberNavigationEventState<NavigationEventInfo>(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = true,
        onBackCompleted = {
            if (currentPage > 0 && !dismissing) {
                requestedBackToPage = currentPage - 1
            } else {
                triggerDismiss()
            }
        },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent() } } }
            .graphicsLayer {
                val exit = exitProgress.value
                val enter = localEnter.value
                alpha = (enter * (1f - exit)).coerceIn(0f, 1f)
                if (motionEnabled) {
                    val enterScale = 0.985f + 0.015f * enter
                    val exitScale = 1f - 0.04f * exit
                    val s = enterScale * exitScale
                    scaleX = s
                    scaleY = s
                    translationY = -16.dp.toPx() * exit
                }
            },
    ) {
        OnboardingStageContent(
            uiState = uiState,
            replayMode = false,
            iconAlpha = iconAlpha,
            contentProgress = contentProgress,
            onIconBoundsChanged = onIconBoundsChanged,
            onAccountChange = viewModel::onAccountChange,
            onPasswordChange = viewModel::onPasswordChange,
            onRememberPasswordChange = viewModel::onRememberPasswordChange,
            onSubmitLogin = viewModel::submitLogin,
            onOpenWebImport = onOpenWebImport,
            onOpenWebLogin = onOpenWebLogin,
            onOpenImport = onOpenImport,
            onThemeModeChange = viewModel::setThemeMode,
            onDynamicColorChange = viewModel::setDynamicColor,
            onDefaultStartTabChange = viewModel::setDefaultStartTab,
            onBottomBarStyleChange = viewModel::setBottomBarStyle,
            onReminderEnabledChange = { enabled ->
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.notificationsAllowed) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.setReminderEnabled(enabled)
                }
            },
            onOngoingProgressChange = viewModel::setOngoingProgressEnabled,
            onOpenExactAlarmSettings = { openExactAlarmSettings(context) },
            onBiometricLockGradesChange = viewModel::setBiometricLockGrades,
            onPreventScreenshotsChange = viewModel::setPreventSensitiveScreenshots,
            onSkipAll = { triggerDismiss() },
            onFinish = { triggerDismiss() },
            onCurrentPageChanged = { currentPage = it },
            requestedBackToPage = requestedBackToPage,
            onRequestedBackConsumed = { requestedBackToPage = null },
        )
    }
}

/**
 * 独立回看页（从「关于与反馈 → 功能引导」或全局搜索进入）：
 * 采用纯内存沙盒状态隔离，读取当前真实配置作为初始预览，所有点击仅在舞台内试看，
 * 物理上不调用任何持久化写回、不弹出系统权限窗或生物识别弹窗。
 */
@Composable
fun OnboardingReplayScreen(
    onBack: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val liveSnapshot by viewModel.uiState.collectAsStateWithLifecycle()
    OnboardingReplaySandbox(
        initialSnapshot = liveSnapshot,
        onBack = onBack,
    )
}

@Composable
internal fun OnboardingReplaySandbox(
    initialSnapshot: OnboardingUiState,
    onBack: () -> Unit,
) {
    var userTouchedSandbox by remember { mutableStateOf(false) }
    var sandboxState by remember { mutableStateOf(initialSnapshot) }

    LaunchedEffect(initialSnapshot) {
        if (!userTouchedSandbox) {
            sandboxState = initialSnapshot
        } else if (sandboxState.connectedLabel != initialSnapshot.connectedLabel) {
            sandboxState = sandboxState.copy(connectedLabel = initialSnapshot.connectedLabel)
        }
    }

    fun updateSandbox(transform: (OnboardingUiState) -> OnboardingUiState) {
        userTouchedSandbox = true
        sandboxState = transform(sandboxState)
    }

    var currentPage by remember { mutableIntStateOf(0) }
    var requestedBackToPage by remember { mutableStateOf<Int?>(null) }

    val backEventState = rememberNavigationEventState<NavigationEventInfo>(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = currentPage > 0,
        onBackCompleted = {
            if (currentPage > 0) {
                requestedBackToPage = currentPage - 1
            }
        },
    )

    OnboardingStageContent(
        uiState = sandboxState,
        replayMode = true,
        iconAlpha = { 1f },
        contentProgress = { 1f },
        onIconBoundsChanged = {},
        onAccountChange = {},
        onPasswordChange = {},
        onRememberPasswordChange = {},
        onSubmitLogin = {},
        onOpenWebImport = {},
        onOpenImport = {},
        onThemeModeChange = { mode -> updateSandbox { it.copy(themeMode = mode) } },
        onDynamicColorChange = { enabled -> updateSandbox { it.copy(dynamicColor = enabled) } },
        onDefaultStartTabChange = { tab -> updateSandbox { it.copy(defaultStartTab = tab) } },
        onBottomBarStyleChange = { style -> updateSandbox { it.copy(bottomBarStyle = style) } },
        onReminderEnabledChange = { enabled -> updateSandbox { it.copy(reminderEnabled = enabled) } },
        onOngoingProgressChange = { enabled -> updateSandbox { it.copy(ongoingProgressEnabled = enabled) } },
        onOpenExactAlarmSettings = {},
        onBiometricLockGradesChange = { enabled -> updateSandbox { it.copy(biometricLockGrades = enabled) } },
        onPreventScreenshotsChange = { enabled -> updateSandbox { it.copy(preventSensitiveScreenshots = enabled) } },
        onSkipAll = onBack,
        onFinish = onBack,
        onCurrentPageChanged = { currentPage = it },
        requestedBackToPage = requestedBackToPage,
        onRequestedBackConsumed = { requestedBackToPage = null },
    )
}

private fun openExactAlarmSettings(context: Context) {
    val launched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
            true
        }.getOrDefault(false)
    } else {
        false
    }
    if (!launched) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }
    }
}
