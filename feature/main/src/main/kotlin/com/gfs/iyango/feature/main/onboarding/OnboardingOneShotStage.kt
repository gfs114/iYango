package com.gfs.iyango.feature.main.onboarding

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidButton
import com.gfs.iyango.core.designsystem.liquidglass.LiquidOutlinedButton
import com.gfs.iyango.core.designsystem.liquidglass.LiquidTextField
import com.gfs.iyango.core.designsystem.liquidglass.LiquidToggle
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.LocalMotionEnabled
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.domain.ThemeMode
import com.gfs.iyango.core.domain.ThemeSettings
import com.gfs.iyango.core.model.BottomBarStyle
import com.gfs.iyango.feature.main.MainBottomBar
import com.gfs.iyango.feature.main.MainDestination
import com.gfs.iyango.feature.main.R
import com.gfs.iyango.feature.main.about.DemoTouchCursor
import com.gfs.iyango.feature.main.about.WhatsNewAppIcon
import com.gfs.iyango.feature.main.about.coroutineScopeMove
import com.gfs.iyango.feature.main.bottomBarStyleLabel
import com.gfs.iyango.feature.main.school.RememberPasswordRow
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val OnboardingEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

internal val ONBOARDING_SCENE_TITLES = listOf(
    "导入课表",
    "主题与默认页",
    "底部栏样式",
    "课前提醒与实时活动",
    "隐私与智能入口",
)

/**
 * 新用户 5 镜头一镜到底实操向导内容：
 * - 镜头 0：启动屏图标落位 + 课表填充动画 + 就地教务登录与「跳过登录」；
 * - 镜头 1：明暗模式 + 动态取色（Android 12+）+ 默认打开页面（今日/课表），当场换肤联动；
 * - 镜头 2：5 套底部栏样式实时预览并保存；
 * - 镜头 3：课前提醒与实时活动进度开关（应用内通知授权 + 精确闹钟可选入口）；
 * - 镜头 4：成绩生物识别锁与防截屏 + AI/搜索演示 + 落地动作。
 */
@Composable
internal fun OnboardingStageContent(
    uiState: OnboardingUiState,
    replayMode: Boolean,
    iconAlpha: () -> Float,
    contentProgress: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    onAccountChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRememberPasswordChange: (Boolean) -> Unit,
    onSubmitLogin: () -> Unit,
    onOpenWebImport: () -> Unit = {},
    onOpenWebLogin: () -> Unit = {},
    onOpenImport: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDefaultStartTabChange: (Int) -> Unit,
    onBottomBarStyleChange: (BottomBarStyle) -> Unit,
    onReminderEnabledChange: (Boolean) -> Unit,
    onOngoingProgressChange: (Boolean) -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onBiometricLockGradesChange: (Boolean) -> Unit,
    onPreventScreenshotsChange: (Boolean) -> Unit,
    onSkipAll: () -> Unit,
    onFinish: () -> Unit,
    onCurrentPageChanged: (Int) -> Unit = {},
    requestedBackToPage: Int? = null,
    onRequestedBackConsumed: () -> Unit = {},
    supportsDynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    supportsExactAlarmSettings: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { ONBOARDING_SCENE_TITLES.size })
    val scope = rememberCoroutineScope()
    val brand = LocalBrand.current
    val haptics = rememberAppHaptics()
    val motionEnabled = LocalMotionEnabled.current

    val showInlineLogin = !replayMode && !uiState.isConnected && !uiState.hasImportedTimetable

    var userInteracted by remember { mutableStateOf(false) }
    val isDragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isDragging) {
        if (isDragging) userInteracted = true
    }

    LaunchedEffect(pagerState.currentPage) {
        onCurrentPageChanged(pagerState.currentPage)
    }

    LaunchedEffect(requestedBackToPage) {
        val target = requestedBackToPage ?: return@LaunchedEffect
        onRequestedBackConsumed()
        if (target in 0 until ONBOARDING_SCENE_TITLES.size && target != pagerState.currentPage) {
            userInteracted = true
            pagerState.animateScrollToPage(target)
        }
    }

    // 镜头 0 就地登录成功后，展示已连接反馈并自动推进到镜头 1。
    LaunchedEffect(uiState.justLoggedIn) {
        if (uiState.justLoggedIn) {
            haptics.perform(AppHaptic.CONFIRM)
            delay(520)
            if (pagerState.currentPage == 0) {
                pagerState.animateScrollToPage(1)
            }
        }
    }

    // --- 各镜头内部微交互状态 ---
    var gridFilled by remember { mutableStateOf(false) }
    var livePulseFraction by remember { mutableFloatStateOf(0.36f) }
    var searchExpanded by remember { mutableStateOf(false) }
    var aiBriefingReady by remember { mutableStateOf(false) }

    val cursorX = remember { Animatable(0.50f) }
    val cursorY = remember { Animatable(0.50f) }
    val cursorAlpha = remember { Animatable(0f) }
    val cursorTapPulse = remember { Animatable(0f) }

    suspend fun moveCursorTo(x: Float, y: Float, durationMs: Int = 360) {
        coroutineScopeMove(cursorX, cursorY, x, y, durationMs)
    }

    suspend fun tapCursor() {
        cursorTapPulse.snapTo(0f)
        cursorTapPulse.animateTo(1f, tween(240, easing = OnboardingEase))
        cursorTapPulse.snapTo(0f)
    }

    LaunchedEffect(pagerState.currentPage, motionEnabled) {
        cursorAlpha.snapTo(0f)
        if (!motionEnabled) {
            gridFilled = true
            livePulseFraction = 0.72f
            searchExpanded = true
            aiBriefingReady = true
            return@LaunchedEffect
        }
        when (pagerState.currentPage) {
            0 -> {
                gridFilled = false
                delay(400)
                gridFilled = true
            }
            3 -> {
                livePulseFraction = 0.30f
                delay(260)
                cursorX.snapTo(0.76f)
                cursorY.snapTo(0.72f)
                cursorAlpha.animateTo(1f, tween(180))
                moveCursorTo(0.52f, 0.24f, 340)
                tapCursor()
                haptics.perform(AppHaptic.SEGMENT_TICK)
                livePulseFraction = 0.76f
                delay(220)
                cursorAlpha.animateTo(0f, tween(180))
            }
            4 -> {
                searchExpanded = false
                aiBriefingReady = false
                delay(240)
                cursorX.snapTo(0.72f)
                cursorY.snapTo(0.68f)
                cursorAlpha.animateTo(1f, tween(180))
                moveCursorTo(0.46f, 0.36f, 320)
                tapCursor()
                searchExpanded = true
                delay(380)
                moveCursorTo(0.50f, 0.74f, 340)
                tapCursor()
                haptics.perform(AppHaptic.SEGMENT_TICK)
                aiBriefingReady = true
                delay(220)
                cursorAlpha.animateTo(0f, tween(180))
            }
        }
    }

    val accent = brand.accent
    val onAccent = if (accent.luminance() > 0.52f) Color(0xFF0F172A) else Color.White
    val scrollState = rememberScrollState()
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 顶栏：5 段胶囊进度条 + 右上常驻「跳过 / 关闭」
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ONBOARDING_SCENE_TITLES.indices.forEach { index ->
                    val selected = index == pagerState.currentPage
                    val passed = index < pagerState.currentPage
                    val barColor by animateColorAsState(
                        targetValue = when {
                            selected -> accent
                            passed -> accent.copy(alpha = 0.45f)
                            else -> colors.outlineVariant.copy(alpha = 0.65f)
                        },
                        animationSpec = tween(220),
                        label = "stepBar$index",
                    )
                    val weight = if (selected) 1.5f else 1f
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .height(28.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                userInteracted = true
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                                scope.launch { pagerState.animateScrollToPage(index) }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(barColor),
                        )
                    }
                }
            }
            TextButton(
                onClick = {
                    haptics.perform(AppHaptic.SEGMENT_TICK)
                    onSkipAll()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = if (replayMode) "关闭" else "跳过",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // 极简短标题（无副标题、无标语）
        AnimatedContent(
            targetState = ONBOARDING_SCENE_TITLES[pagerState.currentPage],
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "onboardingTitle",
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 8.dp)
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
        ) { title ->
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                modifier = Modifier.semantics { heading() },
            )
        }

        // 主体区域：上方微缩手机连续舞台 + 下方当镜专属真实配置卡片
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, (ONBOARDING_SCENE_TITLES.size - 1).toFloat())

            val targetStageHeight by animateDpAsState(
                targetValue = when {
                    pagerState.currentPage == 0 && showInlineLogin -> 186.dp
                    pagerState.currentPage == 2 -> 252.dp
                    pagerState.currentPage == 4 -> 254.dp
                    else -> 252.dp
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.86f),
                label = "stageHeight",
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(targetStageHeight),
                contentAlignment = Alignment.Center,
            ) {
                val phoneHeight = maxHeight.coerceAtMost(260.dp)
                // 镜头 2 展示真实 4 Tab 底栏时，微缩机身平滑展宽以完整呈现全部 5 套底栏细节。
                val targetPhoneWidth by animateDpAsState(
                    targetValue = if (pagerState.currentPage == 2) {
                        maxWidth.coerceAtMost(316.dp)
                    } else {
                        (phoneHeight * 0.62f).coerceIn(146.dp, 198.dp)
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.86f),
                    label = "stageWidth",
                )

                OnboardingMiniPhoneFrame(
                    phoneWidth = targetPhoneWidth,
                    phoneHeight = phoneHeight,
                    progress = continuousProgress,
                    accent = accent,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    gridFilled = gridFilled || uiState.isConnected || uiState.hasImportedTimetable,
                    connected = uiState.isConnected || uiState.hasImportedTimetable,
                    themeMode = uiState.themeMode,
                    dynamicColor = uiState.dynamicColor,
                    defaultStartTab = uiState.defaultStartTab,
                    bottomBarStyle = uiState.bottomBarStyle,
                    reminderEnabled = uiState.reminderEnabled,
                    ongoingProgressEnabled = uiState.ongoingProgressEnabled,
                    livePulseFraction = livePulseFraction,
                    biometricLocked = uiState.biometricLockGrades,
                    searchExpanded = searchExpanded,
                    aiBriefingReady = aiBriefingReady,
                    cursorX = { cursorX.value },
                    cursorY = { cursorY.value },
                    cursorAlpha = { cursorAlpha.value },
                    cursorTapPulse = { cursorTapPulse.value },
                )

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = !uiState.submitting,
                ) {
                    Spacer(Modifier.fillMaxSize())
                }
            }

            // 当镜专属真实配置卡片
            when (pagerState.currentPage) {
                0 -> {
                    if (showInlineLogin) {
                        OnboardingInlineLoginCard(
                            uiState = uiState,
                            accent = accent,
                            onAccent = onAccent,
                            onAccountChange = onAccountChange,
                            onPasswordChange = onPasswordChange,
                            onRememberPasswordChange = onRememberPasswordChange,
                            onSubmitLogin = onSubmitLogin,
                            onOpenWebImport = {
                                userInteracted = true
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                                onOpenWebImport()
                            },
                            onOpenWebLogin = {
                                userInteracted = true
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                                onOpenWebLogin()
                            },
                            onOpenImport = {
                                userInteracted = true
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                                onOpenImport()
                            },
                            onSkipLogin = {
                                userInteracted = true
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                                scope.launch { pagerState.animateScrollToPage(1) }
                            },
                            modifier = Modifier
                                .widthIn(max = 460.dp)
                                .fillMaxWidth()
                                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
                        )
                    } else if (uiState.isConnected) {
                        ConnectedAccountPill(
                            label = "已连接 ${uiState.connectedLabel.orEmpty()}",
                            accent = accent,
                            modifier = Modifier
                                .widthIn(max = 460.dp)
                                .fillMaxWidth(),
                        )
                    } else if (uiState.hasImportedTimetable) {
                        ConnectedAccountPill(
                            label = "已导入 ${uiState.importedTimetableName.orEmpty()}",
                            accent = accent,
                            modifier = Modifier
                                .widthIn(max = 460.dp)
                                .fillMaxWidth(),
                        )
                    }
                }

                1 -> {
                    Scene1ThemeControls(
                        themeMode = uiState.themeMode,
                        dynamicColor = uiState.dynamicColor,
                        defaultStartTab = uiState.defaultStartTab,
                        supportsDynamicColor = supportsDynamicColor,
                        accent = accent,
                        onThemeModeChange = {
                            userInteracted = true
                            haptics.perform(AppHaptic.SEGMENT_TICK)
                            onThemeModeChange(it)
                        },
                        onDynamicColorChange = {
                            userInteracted = true
                            onDynamicColorChange(it)
                        },
                        onDefaultStartTabChange = {
                            userInteracted = true
                            haptics.perform(AppHaptic.SEGMENT_TICK)
                            onDefaultStartTabChange(it)
                        },
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxWidth(),
                    )
                }

                2 -> {
                    Scene2BottomBarControls(
                        selectedStyle = uiState.bottomBarStyle,
                        accent = accent,
                        onSelectStyle = {
                            userInteracted = true
                            haptics.perform(AppHaptic.SEGMENT_TICK)
                            onBottomBarStyleChange(it)
                        },
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxWidth(),
                    )
                }

                3 -> {
                    Scene3ReminderControls(
                        reminderEnabled = uiState.reminderEnabled,
                        ongoingProgressEnabled = uiState.ongoingProgressEnabled,
                        showExactAlarmShortcut = !replayMode &&
                            uiState.reminderEnabled &&
                            supportsExactAlarmSettings &&
                            !uiState.exactAlarmsAllowed,
                        permissionError = uiState.permissionError,
                        onReminderEnabledChange = {
                            userInteracted = true
                            onReminderEnabledChange(it)
                        },
                        onOngoingProgressChange = {
                            userInteracted = true
                            onOngoingProgressChange(it)
                        },
                        onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxWidth(),
                    )
                }

                4 -> {
                    Scene4PrivacyControls(
                        biometricLockGrades = uiState.biometricLockGrades,
                        biometricEnabled = replayMode || (uiState.biometricAvailable && !uiState.biometricBusy),
                        preventSensitiveScreenshots = uiState.preventSensitiveScreenshots,
                        privacyError = uiState.privacyError,
                        onBiometricLockGradesChange = {
                            userInteracted = true
                            onBiometricLockGradesChange(it)
                        },
                        onPreventScreenshotsChange = {
                            userInteracted = true
                            onPreventScreenshotsChange(it)
                        },
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxWidth(),
                    )
                }
            }
        }

        // 底部动作区：镜头 0 展开内嵌登录卡片时按钮已在卡片内，不重复渲染底栏。
        val showBottomBar = !(pagerState.currentPage == 0 && showInlineLogin)
        if (showBottomBar) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 14.dp)
                    .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val lastPage = ONBOARDING_SCENE_TITLES.lastIndex
                if (pagerState.currentPage < lastPage) {
                    LiquidButton(
                        onClick = {
                            userInteracted = true
                            haptics.perform(AppHaptic.SEGMENT_TICK)
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        },
                        tintColor = accent,
                        contentColor = onAccent,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                    ) {
                        Text("下一步", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    LiquidButton(
                        onClick = onFinish,
                        tintColor = accent,
                        contentColor = onAccent,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                    ) {
                        Text(if (replayMode) "完成" else "开始使用", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun OnboardingOptionPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.16f) else colors.surfaceContainerLow)
            .border(
                width = if (selected) 1.2.dp else 1.dp,
                color = if (selected) accent else colors.outlineVariant.copy(alpha = 0.7f),
                shape = shape,
            )
            .semantics { this.selected = selected }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) accent else colors.onSurface,
        )
    }
}

@Composable
private fun OnboardingSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            },
            modifier = Modifier.weight(1f),
        )
        LiquidToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Scene1ThemeControls(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    defaultStartTab: Int,
    supportsDynamicColor: Boolean,
    accent: Color,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDefaultStartTabChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    GlassSurface(
        material = GlassMaterial.CONTENT,
        shape = shape,
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("深浅色", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
                    OnboardingOptionPill(
                        label = mode.label,
                        selected = themeMode == mode,
                        accent = accent,
                        onClick = { onThemeModeChange(mode) },
                    )
                }
            }
            if (supportsDynamicColor) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                OnboardingSwitchRow(
                    title = "动态取色",
                    checked = dynamicColor,
                    enabled = true,
                    onCheckedChange = onDynamicColorChange,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Text("默认打开页面", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0 to "今日", 1 to "课表").forEach { (tabIndex, label) ->
                    OnboardingOptionPill(
                        label = label,
                        selected = defaultStartTab == tabIndex,
                        accent = accent,
                        onClick = { onDefaultStartTabChange(tabIndex) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Scene2BottomBarControls(
    selectedStyle: BottomBarStyle,
    accent: Color,
    onSelectStyle: (BottomBarStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    GlassSurface(
        material = GlassMaterial.CONTENT,
        shape = shape,
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BottomBarStyle.entries.forEach { style ->
                OnboardingOptionPill(
                    label = bottomBarStyleLabel(style),
                    selected = selectedStyle == style,
                    accent = accent,
                    onClick = { onSelectStyle(style) },
                )
            }
        }
    }
}

@Composable
private fun Scene3ReminderControls(
    reminderEnabled: Boolean,
    ongoingProgressEnabled: Boolean,
    showExactAlarmShortcut: Boolean,
    permissionError: String?,
    onReminderEnabledChange: (Boolean) -> Unit,
    onOngoingProgressChange: (Boolean) -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassSurface(
            material = GlassMaterial.CONTENT,
            shape = shape,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OnboardingSwitchRow(
                    title = "课前提醒",
                    checked = reminderEnabled,
                    enabled = true,
                    onCheckedChange = onReminderEnabledChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                OnboardingSwitchRow(
                    title = "实时活动进度",
                    checked = ongoingProgressEnabled,
                    enabled = reminderEnabled,
                    onCheckedChange = onOngoingProgressChange,
                )
                if (showExactAlarmShortcut) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(Modifier.height(4.dp))
                    LiquidOutlinedButton(
                        onClick = onOpenExactAlarmSettings,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                    ) {
                        Text("精确闹钟", fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
        permissionError?.let { errorMsg ->
            Text(
                text = errorMsg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun Scene4PrivacyControls(
    biometricLockGrades: Boolean,
    biometricEnabled: Boolean,
    preventSensitiveScreenshots: Boolean,
    privacyError: String?,
    onBiometricLockGradesChange: (Boolean) -> Unit,
    onPreventScreenshotsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassSurface(
            material = GlassMaterial.CONTENT,
            shape = shape,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OnboardingSwitchRow(
                    title = "成绩生物识别锁",
                    checked = biometricLockGrades,
                    enabled = biometricEnabled,
                    onCheckedChange = onBiometricLockGradesChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                OnboardingSwitchRow(
                    title = "敏感页防截屏",
                    checked = preventSensitiveScreenshots,
                    enabled = true,
                    onCheckedChange = onPreventScreenshotsChange,
                )
            }
        }
        privacyError?.let { errorMsg ->
            Text(
                text = errorMsg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun OnboardingInlineLoginCard(
    uiState: OnboardingUiState,
    accent: Color,
    onAccent: Color,
    onAccountChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRememberPasswordChange: (Boolean) -> Unit,
    onSubmitLogin: () -> Unit,
    onOpenWebImport: () -> Unit,
    onOpenWebLogin: () -> Unit = {},
    onOpenImport: () -> Unit,
    onSkipLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val passwordFocus = remember { FocusRequester() }
    var passwordVisible by remember(uiState.submitting) { mutableStateOf(false) }

    fun submit() {
        if (!uiState.canSubmit) return
        passwordVisible = false
        keyboard?.hide()
        focusManager.clearFocus()
        onSubmitLogin()
    }

    val colors = MaterialTheme.colorScheme
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        disabledContainerColor = Color.Transparent,
        errorContainerColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    )
    val formShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GlassSurface(
            material = GlassMaterial.CONTENT,
            shape = formShape,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, colors.outlineVariant, formShape),
        ) {
            Column {
                LiquidTextField(
                    value = uiState.account,
                    onValueChange = onAccountChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "学号" },
                    enabled = !uiState.submitting,
                    singleLine = true,
                    leadingIcon = {
                        Text(
                            text = "学号",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                        )
                    },
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                )
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = colors.outlineVariant)
                LiquidTextField(
                    value = uiState.password,
                    onValueChange = onPasswordChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(passwordFocus)
                        .semantics { contentDescription = "密码" },
                    enabled = !uiState.submitting,
                    singleLine = true,
                    leadingIcon = {
                        Text(
                            text = "密码",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                        )
                    },
                    colors = fieldColors,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (uiState.password.isNotEmpty()) {
                                IconButton(
                                    onClick = { onPasswordChange("") },
                                    enabled = !uiState.submitting,
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "清空密码")
                                }
                            }
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                enabled = !uiState.submitting,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (passwordVisible) {
                                            R.drawable.ic_school_password_hide
                                        } else {
                                            R.drawable.ic_school_password_show
                                        },
                                    ),
                                    contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                                )
                            }
                        }
                    },
                    isError = uiState.loginError != null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
            }
        }

        uiState.loginError?.let { errorMsg ->
            Text(
                text = errorMsg,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (uiState.suggestWebLogin) {
            LiquidOutlinedButton(
                onClick = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    onOpenWebLogin()
                },
                enabled = !uiState.submitting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp),
            ) {
                Text("使用网页登录", fontWeight = FontWeight.Medium)
            }
        }

        RememberPasswordRow(
            checked = uiState.rememberPassword,
            enabled = !uiState.submitting,
            label = "记住密码",
            round = true,
            onChange = onRememberPasswordChange,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LiquidOutlinedButton(
                onClick = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    onSkipLogin()
                },
                enabled = !uiState.submitting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Text("跳过登录", fontWeight = FontWeight.Medium)
            }
            LiquidButton(
                onClick = ::submit,
                enabled = uiState.canSubmit,
                tintColor = accent,
                contentColor = onAccent,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.35f)
                    .heightIn(min = 48.dp),
            ) {
                if (uiState.submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = LocalContentColor.current,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("登录中…", fontWeight = FontWeight.SemiBold)
                } else {
                    Text("登录", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidOutlinedButton(
                onClick = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    onOpenWebImport()
                },
                enabled = !uiState.submitting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 46.dp),
            ) {
                Text("官方网页导入", fontWeight = FontWeight.Medium, maxLines = 1)
            }
            LiquidOutlinedButton(
                onClick = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    onOpenImport()
                },
                enabled = !uiState.submitting,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 46.dp),
            ) {
                Text("文件 / AI 导入", fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ConnectedAccountPill(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    GlassSurface(
        material = GlassMaterial.CONTENT,
        shape = shape,
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.35f), shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OnboardingMiniPhoneFrame(
    phoneWidth: Dp,
    phoneHeight: Dp,
    progress: Float,
    accent: Color,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    gridFilled: Boolean,
    connected: Boolean,
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    defaultStartTab: Int,
    bottomBarStyle: BottomBarStyle,
    reminderEnabled: Boolean,
    ongoingProgressEnabled: Boolean,
    livePulseFraction: Float,
    biometricLocked: Boolean,
    searchExpanded: Boolean,
    aiBriefingReady: Boolean,
    cursorX: () -> Float,
    cursorY: () -> Float,
    cursorAlpha: () -> Float,
    cursorTapPulse: () -> Float,
) {
    val frameShape = RoundedCornerShape(28.dp)
    val screenShape = RoundedCornerShape(22.dp)
    val colors = MaterialTheme.colorScheme

    val scene0Alpha = (1f - abs(progress - 0f)).coerceIn(0f, 1f)
    val scene1Alpha = (1f - abs(progress - 1f)).coerceIn(0f, 1f)
    val scene2Alpha = (1f - abs(progress - 2f)).coerceIn(0f, 1f)
    val scene3Alpha = (1f - abs(progress - 3f)).coerceIn(0f, 1f)
    val scene4Alpha = (1f - abs(progress - 4f)).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .size(width = phoneWidth, height = phoneHeight)
            .graphicsLayer {
                val reveal = contentProgress().coerceIn(0f, 1f)
                val scale = 0.94f + 0.06f * reveal
                scaleX = scale
                scaleY = scale
                rotationY = ((progress - progress.toInt()) * -5f).coerceIn(-3.5f, 3.5f)
            }
            .clip(frameShape)
            .background(colors.surfaceContainerHigh)
            .border(1.5.dp, colors.outlineVariant.copy(alpha = 0.8f), frameShape)
            .padding(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(screenShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = 0.14f),
                            colors.surface,
                            colors.surfaceContainerLow,
                        ),
                    ),
                ),
        ) {
            // 顶部听筒/挖孔视觉锚点
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 7.dp)
                    .size(width = 36.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(colors.onSurface.copy(alpha = 0.16f)),
            )

            if (scene0Alpha > 0.01f) {
                Scene0ImportPreview(
                    accent = accent,
                    gridFilled = gridFilled,
                    connected = connected,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = scene0Alpha },
                )
            }

            if (scene1Alpha > 0.01f) {
                Scene1ThemeAndStartPreview(
                    accent = accent,
                    themeMode = themeMode,
                    dynamicColor = dynamicColor,
                    defaultStartTab = defaultStartTab,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = scene1Alpha },
                )
            }

            if (scene2Alpha > 0.01f) {
                Scene2BottomBarPreview(
                    accent = accent,
                    bottomBarStyle = bottomBarStyle,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = scene2Alpha },
                )
            }

            if (scene3Alpha > 0.01f) {
                Scene3ReminderLivePreview(
                    accent = accent,
                    active = reminderEnabled && ongoingProgressEnabled,
                    progressFraction = livePulseFraction,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = scene3Alpha },
                )
            }

            if (scene4Alpha > 0.01f) {
                Scene4PrivacyAndAiPreview(
                    accent = accent,
                    biometricLocked = biometricLocked,
                    searchExpanded = searchExpanded,
                    aiBriefingReady = aiBriefingReady,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = scene4Alpha },
                )
            }

            DemoTouchCursor(
                xFraction = cursorX,
                yFraction = cursorY,
                alphaProvider = cursorAlpha,
                tapPulse = cursorTapPulse,
                accent = accent,
            )
        }
    }
}

@Composable
private fun Scene0ImportPreview(
    accent: Color,
    gridFilled: Boolean,
    connected: Boolean,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val blockAlpha by animateFloatAsState(
        targetValue = if (gridFilled) 1f else 0.18f,
        animationSpec = tween(420, easing = OnboardingEase),
        label = "gridFill",
    )
    val palette = listOf(accent, Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFF8B5CF6))

    Column(
        modifier = modifier.padding(top = 18.dp, start = 10.dp, end = 10.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .onGloballyPositioned { coords ->
                    val bounds = coords.boundsInWindow()
                    if (bounds.width > 0f && bounds.height > 0f) {
                        onIconBoundsChanged(bounds)
                    }
                }
                .graphicsLayer { alpha = iconAlpha() },
            contentAlignment = Alignment.Center,
        ) {
            WhatsNewAppIcon(modifier = Modifier.fillMaxSize())
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("教务", "AI 拍图", "口令").forEachIndexed { idx, label ->
                val active = (idx == 0 && connected) || (idx == 0 && gridFilled)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (active) accent.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                        )
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 9.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(3) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(5) { col ->
                        val hasCourse = (row + col) % 2 == 0
                        val color = palette[(row * 2 + col) % palette.size]
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (hasCourse) color.copy(alpha = 0.28f * blockAlpha)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Scene1ThemeAndStartPreview(
    accent: Color,
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    defaultStartTab: Int,
    modifier: Modifier = Modifier,
) {
    val systemDark = isSystemInDarkTheme()
    val previewDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }
    val bgColor by animateColorAsState(
        targetValue = if (previewDark) Color(0xFF12151B) else Color(0xFFF6F8FC),
        animationSpec = tween(260),
        label = "miniThemeBg",
    )
    val cardColor by animateColorAsState(
        targetValue = if (previewDark) Color(0xFF1F242E) else Color.White,
        animationSpec = tween(260),
        label = "miniThemeCard",
    )
    val titleColor by animateColorAsState(
        targetValue = if (previewDark) Color(0xFFF1F5F9) else Color(0xFF0F172A),
        animationSpec = tween(260),
        label = "miniThemeText",
    )
    val effectiveAccent by animateColorAsState(
        targetValue = if (dynamicColor) Color(0xFF0EA5E9) else accent,
        animationSpec = tween(260),
        label = "miniDynamicAccent",
    )

    Column(
        modifier = modifier
            .background(bgColor)
            .padding(top = 20.dp, start = 10.dp, end = 10.dp, bottom = 10.dp)
            .clearAndSetSemantics { contentDescription = "主题与默认首页预览" },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (defaultStartTab == 0) "今日" else "周课表",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(effectiveAccent.copy(alpha = 0.22f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (dynamicColor) "动态色" else themeMode.label,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = effectiveAccent,
                )
            }
        }

        AnimatedContent(
            targetState = defaultStartTab,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            label = "miniStartTab",
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { tab ->
            if (tab == 0) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("高等数学" to "08:00", "大学英语" to "10:05", "数据结构" to "14:00").forEachIndexed { idx, (name, time) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (idx == 0) effectiveAccent.copy(alpha = 0.18f) else cardColor)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(name, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = titleColor, maxLines = 1)
                            Text(time, fontSize = 8.sp, color = effectiveAccent)
                        }
                    }
                }
            } else {
                val palette = listOf(effectiveAccent, Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFF8B5CF6))
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(4) { r ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            repeat(5) { c ->
                                val filled = (r + c) % 2 == 0
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(if (filled) palette[(r + c) % palette.size].copy(alpha = 0.34f) else cardColor),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Scene2BottomBarPreview(
    accent: Color,
    bottomBarStyle: BottomBarStyle,
    modifier: Modifier = Modifier,
) {
    val previewDestinations = remember {
        listOf(
            MainDestination(route = "today", label = "今日", icon = Icons.Filled.Home),
            MainDestination(route = "schedule", label = "课表", icon = Icons.Filled.DateRange),
            MainDestination(route = "grades", label = "成绩", icon = Icons.Filled.Star),
            MainDestination(route = "mine", label = "我的", icon = Icons.Filled.Person),
        )
    }
    var previewTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .padding(top = 20.dp)
            .clearAndSetSemantics { contentDescription = "底部栏样式微缩预览" },
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // 顶部简化内容卡片，凸显不同底栏形态与页面留白差异。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = bottomBarStyleLabel(bottomBarStyle),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    )
                }
            }
        }

        MainBottomBar(
            style = bottomBarStyle,
            destinations = previewDestinations,
            selectedTab = previewTab,
            selectedTabIndexGetter = { previewTab },
            interactive = true,
            onTabSelected = { previewTab = it },
            dockBackdrop = null,
            themeSettings = ThemeSettings(),
            applySystemInsets = false,
            modifier = Modifier.padding(
                bottom = if (bottomBarStyle == BottomBarStyle.MATERIAL_NATIVE || bottomBarStyle == BottomBarStyle.FROSTED_DOCKED) {
                    0.dp
                } else {
                    6.dp
                },
            ),
        )
    }
}

@Composable
private fun Scene3ReminderLivePreview(
    accent: Color,
    active: Boolean,
    progressFraction: Float,
    modifier: Modifier = Modifier,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = if (active) progressFraction else 0.25f,
        animationSpec = tween(460, easing = OnboardingEase),
        label = "liveCapsuleProgress",
    )
    val capsuleTint by animateColorAsState(
        targetValue = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(260),
        label = "liveCapsuleTint",
    )

    Column(
        modifier = modifier.padding(top = 20.dp, start = 10.dp, end = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(capsuleTint.copy(alpha = 0.16f))
                .border(1.dp, capsuleTint.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("高等数学", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("教3-201", fontSize = 8.sp, fontWeight = FontWeight.Medium, color = capsuleTint)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(capsuleTint.copy(alpha = 0.2f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(capsuleTint),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0EA5E9).copy(alpha = 0.14f))
                .padding(horizontal = 9.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("体育", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text("晴 22°", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF0284C7))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("大学英语" to "14:00", "数据结构" to "16:00").forEach { (name, meta) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, fontSize = 9.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                    Text(meta, fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Scene4PrivacyAndAiPreview(
    accent: Color,
    biometricLocked: Boolean,
    searchExpanded: Boolean,
    aiBriefingReady: Boolean,
    modifier: Modifier = Modifier,
) {
    val searchAlpha by animateFloatAsState(
        targetValue = if (searchExpanded) 1f else 0.35f,
        animationSpec = tween(320),
        label = "searchResultAlpha",
    )
    val briefingAlpha by animateFloatAsState(
        targetValue = if (aiBriefingReady) 1f else 0.25f,
        animationSpec = tween(360),
        label = "aiBriefingAlpha",
    )
    val lockColor by animateColorAsState(
        targetValue = if (biometricLocked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(260),
        label = "privacyLockTint",
    )

    Column(
        modifier = modifier.padding(top = 18.dp, start = 10.dp, end = 10.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 隐私锁徽标条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(lockColor.copy(alpha = 0.14f))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = lockColor, modifier = Modifier.size(12.dp))
            Text(
                text = if (biometricLocked) "成绩隐私已开启" else "原生生物识别保护",
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = lockColor,
                maxLines = 1,
            )
        }

        // 全局搜索栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
            Text(
                text = if (searchExpanded) "高数" else "搜索",
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = searchAlpha }
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("高等数学", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text("空教室 教3-204", fontSize = 8.sp, color = accent)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer { alpha = briefingAlpha }
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Filled.Star, contentDescription = null, tint = accent, modifier = Modifier.size(11.dp))
                Text("AI 助理", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent)
            }
            Spacer(Modifier.height(2.dp))
            Text("今日 2 节课", fontSize = 9.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}
