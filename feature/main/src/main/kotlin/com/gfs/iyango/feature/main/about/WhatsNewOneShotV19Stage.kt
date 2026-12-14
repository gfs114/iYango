package com.gfs.iyango.feature.main.about

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidToggle
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val V19_SHOWCASE_SCENES = listOf(
    ShowcaseSceneMeta(
        title = "一键固定小组件与磁贴",
        detail = "应用内直接添加 7 套桌面组件与控制中心磁贴",
    ),
    ShowcaseSceneMeta(
        title = "划词直达 AI 与图片直贴",
        detail = "跨应用选词直达草稿，输入框直接粘贴截图",
    ),
    ShowcaseSceneMeta(
        title = "原生隐私锁与防窥",
        detail = "系统生物识别锁与防截屏保护成绩和密钥",
    ),
    ShowcaseSceneMeta(
        title = "后台可靠调度与安全闸门",
        detail = "WorkManager 查分、会话式更新与可试玩隐私开关",
    ),
    ShowcaseSceneMeta(
        title = "全局搜索、简报与天气",
        detail = "端内秒搜全量数据，户外课天气预警与今日简报",
    ),
)

/**
 * v1.9 实机操作「一镜到底」连续演示舞台（对齐 v1.6 范式）：
 * - 镜头 0 承接系统启动屏飞入的 App 图标直接落位微缩手机机身；
 * - 4 个镜头由单个连续 `progress ∈ [0f, 3f]` 同机身无剪辑变形过渡；
 * - 内置 `DemoTouchCursor` 虚拟指尖实机演出 + `AppHaptics` 语义触感；
 * - 镜头 3 顶层叠加真实可交互 `LiquidToggle`（展示成绩锁与系统助手读成绩的互斥联动）。
 */
@Composable
internal fun WhatsNewOneShotV19Stage(
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { V19_SHOWCASE_SCENES.size })
    val scope = rememberCoroutineScope()
    val brand = LocalBrand.current
    val haptics = rememberAppHaptics()

    var userInteracted by remember { mutableStateOf(false) }
    val isUserDragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) userInteracted = true
    }

    // --- 各镜头内部微交互状态 ---
    var widgetPinned by remember { mutableStateOf(false) }
    var processTextSent by remember { mutableStateOf(false) }
    var imagePasted by remember { mutableStateOf(false) }
    var privacyUnlocked by remember { mutableStateOf(false) }
    var demoGradesLock by remember { mutableStateOf(false) }
    var demoPreventShot by remember { mutableStateOf(true) }
    var demoAssistantGrades by remember { mutableStateOf(true) }
    var searchBriefingExpanded by remember { mutableStateOf(false) }

    // 虚拟指尖坐标（归一化 0..1 相对微缩屏幕宽高）、可见度与按压状态。
    val cursorX = remember { Animatable(0.50f) }
    val cursorY = remember { Animatable(0.50f) }
    val cursorAlpha = remember { Animatable(0f) }
    val cursorTapPulse = remember { Animatable(0f) }
    var stagePhoneHeightDp by remember { mutableFloatStateOf(540f) }

    fun yAtDp(dpFromTop: Float): Float = (dpFromTop / stagePhoneHeightDp.coerceAtLeast(320f)).coerceIn(0.06f, 0.94f)

    suspend fun moveCursorTo(x: Float, y: Float, durationMs: Int = 380) {
        coroutineScopeMove(cursorX, cursorY, x, y, durationMs)
    }

    suspend fun tapCursor() {
        cursorTapPulse.snapTo(0f)
        cursorTapPulse.animateTo(1f, tween(260, easing = ShowcaseEase))
        cursorTapPulse.snapTo(0f)
    }

    suspend fun playScene0Demo(initialDelayMs: Long = 680L) {
        widgetPinned = false
        cursorAlpha.snapTo(0f)
        delay(initialDelayMs)
        val btnY = yAtDp(stagePhoneHeightDp - 54f)
        cursorX.snapTo(0.68f)
        cursorY.snapTo((btnY - 0.14f).coerceAtLeast(0.52f))
        cursorAlpha.animateTo(1f, tween(200))
        moveCursorTo(0.50f, btnY, durationMs = 340)
        tapCursor()
        widgetPinned = true
        haptics.perform(AppHaptic.CONFIRM)
        delay(980)
        cursorAlpha.animateTo(0f, tween(180))
    }

    suspend fun playScene1Demo() {
        processTextSent = false
        imagePasted = false
        cursorAlpha.snapTo(0f)
        delay(240)
        val menuY = yAtDp(156f)
        val inputY = yAtDp(stagePhoneHeightDp - 82f)
        cursorX.snapTo(0.32f)
        cursorY.snapTo((menuY + 0.06f).coerceAtMost(0.45f))
        cursorAlpha.animateTo(1f, tween(200))
        moveCursorTo(0.62f, menuY, durationMs = 340)
        tapCursor()
        processTextSent = true
        haptics.perform(AppHaptic.SEGMENT_TICK)
        delay(420)
        moveCursorTo(0.50f, inputY, durationMs = 360)
        tapCursor()
        imagePasted = true
        haptics.perform(AppHaptic.CONFIRM)
        delay(920)
        cursorAlpha.animateTo(0f, tween(180))
    }

    suspend fun playScene2Demo() {
        privacyUnlocked = false
        cursorAlpha.snapTo(0f)
        delay(280)
        val lockBtnY = yAtDp(stagePhoneHeightDp * 0.56f)
        cursorX.snapTo(0.64f)
        cursorY.snapTo((lockBtnY + 0.12f).coerceAtMost(0.84f))
        cursorAlpha.animateTo(1f, tween(200))
        moveCursorTo(0.50f, lockBtnY, durationMs = 340)
        tapCursor()
        haptics.perform(AppHaptic.TOGGLE_ON)
        delay(180)
        privacyUnlocked = true
        haptics.perform(AppHaptic.CONFIRM)
        delay(1020)
        cursorAlpha.animateTo(0f, tween(180))
    }

    suspend fun playScene3Demo() {
        demoGradesLock = false
        demoPreventShot = false
        demoAssistantGrades = true
        cursorAlpha.snapTo(0f)
        delay(260)
        val row0Y = yAtDp(104f)
        val row1Y = yAtDp(172f)
        cursorX.snapTo(0.68f)
        cursorY.snapTo((row0Y + 0.08f).coerceAtMost(0.42f))
        cursorAlpha.animateTo(1f, tween(200))
        moveCursorTo(0.76f, row0Y, durationMs = 300)
        tapCursor()
        demoGradesLock = true
        haptics.perform(AppHaptic.TOGGLE_ON)
        delay(440)
        moveCursorTo(0.76f, row1Y, durationMs = 300)
        tapCursor()
        demoPreventShot = true
        haptics.perform(AppHaptic.TOGGLE_ON)
        delay(460)
        cursorAlpha.animateTo(0f, tween(220))
    }

    suspend fun playScene4Demo() {
        searchBriefingExpanded = false
        cursorAlpha.snapTo(0f)
        delay(240)
        val briefingY = yAtDp(stagePhoneHeightDp * 0.64f)
        cursorX.snapTo(0.68f)
        cursorY.snapTo((briefingY + 0.10f).coerceAtMost(0.84f))
        cursorAlpha.animateTo(1f, tween(200))
        moveCursorTo(0.50f, briefingY, durationMs = 340)
        tapCursor()
        searchBriefingExpanded = true
        haptics.perform(AppHaptic.CONFIRM)
        delay(960)
        cursorAlpha.animateTo(0f, tween(200))
    }

    LaunchedEffect(userInteracted) {
        if (userInteracted) {
            cursorAlpha.animateTo(0f, tween(140))
            return@LaunchedEffect
        }
        playScene0Demo()
        pagerState.animateScrollToPage(1, animationSpec = tween(720, easing = ShowcaseEase))
        playScene1Demo()
        pagerState.animateScrollToPage(2, animationSpec = tween(720, easing = ShowcaseEase))
        playScene2Demo()
        pagerState.animateScrollToPage(3, animationSpec = tween(720, easing = ShowcaseEase))
        playScene3Demo()
        pagerState.animateScrollToPage(4, animationSpec = tween(720, easing = ShowcaseEase))
        playScene4Demo()
    }

    LaunchedEffect(pagerState.settledPage, isUserDragging) {
        if (!userInteracted) return@LaunchedEffect
        if (isUserDragging) {
            cursorAlpha.animateTo(0f, tween(120))
            return@LaunchedEffect
        }
        when (pagerState.settledPage) {
            0 -> playScene0Demo(initialDelayMs = 240L)
            1 -> playScene1Demo()
            2 -> playScene2Demo()
            3 -> cursorAlpha.animateTo(0f, tween(120))
            4 -> playScene4Demo()
        }
    }

    val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, V19_SHOWCASE_SCENES.lastIndex.toFloat())

    val accent = brand.accent

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .heightIn(min = 320.dp),
            contentAlignment = Alignment.Center,
        ) {
            val maxPhoneWidth = (maxWidth - 48.dp).coerceIn(240.dp, 356.dp)
            val maxPhoneHeight = (maxHeight - 8.dp).coerceIn(320.dp, 596.dp)
            val aspect = 0.575f
            val phoneHeight = minOf(maxPhoneHeight, maxPhoneWidth / aspect)
            val phoneWidth = phoneHeight * aspect
            SideEffect { stagePhoneHeightDp = phoneHeight.value }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                V19MiniPhoneStageFrame(
                    phoneWidth = phoneWidth,
                    phoneHeight = phoneHeight,
                    progress = continuousProgress,
                    accent = accent,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    widgetPinned = widgetPinned,
                    processTextSent = processTextSent,
                    imagePasted = imagePasted,
                    privacyUnlocked = privacyUnlocked,
                    demoGradesLock = demoGradesLock,
                    demoPreventShot = demoPreventShot,
                    demoAssistantGrades = demoAssistantGrades,
                    searchBriefingExpanded = searchBriefingExpanded,
                    cursorX = { cursorX.value },
                    cursorY = { cursorY.value },
                    cursorAlpha = { cursorAlpha.value },
                    cursorTapPulse = { cursorTapPulse.value },
                )

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(Modifier.fillMaxSize())
                }

                // 镜头 3 顶层真实可交互控件叠层：用户可直接拨动原生隐私开关体验互斥联动与真机触感。
                val scene3Focus = (1f - abs(continuousProgress - 3f)).coerceIn(0f, 1f)
                if (scene3Focus > 0.85f) {
                    Box(
                        modifier = Modifier
                            .size(width = phoneWidth, height = phoneHeight)
                            .clip(RoundedCornerShape(38.dp))
                            .padding(horizontal = 18.dp)
                            .padding(top = 46.dp, bottom = 26.dp),
                    ) {
                        V19Scene3InteractiveOverlay(
                            gradesLock = demoGradesLock,
                            preventShot = demoPreventShot,
                            assistantGrades = demoAssistantGrades,
                            onGradesLockChange = {
                                userInteracted = true
                                demoGradesLock = it
                                haptics.perform(if (it) AppHaptic.TOGGLE_ON else AppHaptic.TOGGLE_OFF)
                            },
                            onPreventShotChange = {
                                userInteracted = true
                                demoPreventShot = it
                                haptics.perform(if (it) AppHaptic.TOGGLE_ON else AppHaptic.TOGGLE_OFF)
                            },
                            onAssistantGradesChange = {
                                userInteracted = true
                                demoAssistantGrades = it
                                haptics.perform(if (it) AppHaptic.TOGGLE_ON else AppHaptic.TOGGLE_OFF)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        val activeIndex = continuousProgress.roundToInt().coerceIn(0, V19_SHOWCASE_SCENES.lastIndex)
        val sceneMeta = V19_SHOWCASE_SCENES[activeIndex]
        val captionAlpha = (1f - abs(continuousProgress - activeIndex) * 2.1f).coerceIn(0f, 1f)

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    val p = contentProgress().coerceIn(0f, 1f)
                    alpha = p * captionAlpha
                    translationY = 10.dp.toPx() * (1f - p)
                },
        ) {
            Text(
                text = sceneMeta.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = sceneMeta.detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
        ) {
            V19_SHOWCASE_SCENES.indices.forEach { index ->
                val selected = index == activeIndex
                val pillWidth by animateDpAsState(
                    targetValue = if (selected) 24.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "v19IndicatorWidth",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                    animationSpec = tween(220),
                    label = "v19IndicatorColor",
                )
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .width(pillWidth)
                        .clip(CircleShape)
                        .background(pillColor)
                        .semantics { contentDescription = V19_SHOWCASE_SCENES[index].title }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            userInteracted = true
                            haptics.perform(AppHaptic.SEGMENT_TICK)
                            scope.launch {
                                pagerState.animateScrollToPage(index, animationSpec = tween(620, easing = ShowcaseEase))
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun V19MiniPhoneStageFrame(
    phoneWidth: Dp,
    phoneHeight: Dp,
    progress: Float,
    accent: Color,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    widgetPinned: Boolean,
    processTextSent: Boolean,
    imagePasted: Boolean,
    privacyUnlocked: Boolean,
    demoGradesLock: Boolean,
    demoPreventShot: Boolean,
    demoAssistantGrades: Boolean,
    searchBriefingExpanded: Boolean,
    cursorX: () -> Float,
    cursorY: () -> Float,
    cursorAlpha: () -> Float,
    cursorTapPulse: () -> Float,
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(38.dp)

    Box(
        modifier = Modifier
            .size(width = phoneWidth, height = phoneHeight)
            .clip(shape)
            .background(colorScheme.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.14f),
                            colorScheme.surface.copy(alpha = 0.92f),
                            colorScheme.background,
                        ),
                    ),
                )
                .border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.65f), shape),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "09:41",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface.copy(alpha = 0.72f),
            )
            Box(
                modifier = Modifier
                    .width(50.dp)
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(colorScheme.onSurface.copy(alpha = 0.16f)),
            )
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(9.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .border(1.dp, colorScheme.onSurface.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                    .padding(1.5.dp)
                    .background(colorScheme.onSurface.copy(alpha = 0.65f), RoundedCornerShape(1.5.dp)),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp)
                .padding(top = 46.dp, bottom = 26.dp),
        ) {
            val s0Alpha = (1f - progress * 1.85f).coerceIn(0f, 1f)
            if (s0Alpha > 0.001f || progress < 0.05f) {
                V19Scene0SystemEntries(
                    accent = accent,
                    pinned = widgetPinned,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val zoomOut = progress.coerceIn(0f, 1f)
                            val scale = 1f + 0.22f * zoomOut
                            scaleX = scale
                            scaleY = scale
                            alpha = s0Alpha
                        },
                )
            }

            val s1Weight = (1f - abs(progress - 1f) * 1.85f).coerceIn(0f, 1f)
            if (s1Weight > 0.001f) {
                V19Scene1ProcessTextAndPaste(
                    accent = accent,
                    sentToAi = processTextSent,
                    imagePasted = imagePasted,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val enterZoom = 0.88f + 0.12f * progress.coerceIn(0f, 1f)
                            val exitZoom = 1f - 0.06f * (progress - 1f).coerceIn(0f, 1f)
                            scaleX = enterZoom * exitZoom
                            scaleY = enterZoom * exitZoom
                            alpha = s1Weight * contentProgress().coerceIn(0f, 1f)
                        },
                )
            }

            val s2Weight = (1f - abs(progress - 2f) * 1.85f).coerceIn(0f, 1f)
            if (s2Weight > 0.001f) {
                V19Scene2BiometricAndSecure(
                    accent = accent,
                    unlocked = privacyUnlocked,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = progress - 2f
                            translationX = -offset * 34.dp.toPx()
                            val scale = 0.94f + 0.06f * s2Weight
                            scaleX = scale
                            scaleY = scale
                            alpha = s2Weight * contentProgress().coerceIn(0f, 1f)
                        },
                )
            }

            val s3Weight = (1f - abs(progress - 3f) * 1.85f).coerceIn(0f, 1f)
            if (s3Weight > 0.001f) {
                V19Scene3PrivacyControls(
                    accent = accent,
                    gradesLock = demoGradesLock,
                    preventShot = demoPreventShot,
                    assistantGrades = demoAssistantGrades,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = (progress - 3f)
                            translationX = -offset * 34.dp.toPx()
                            val scale = 0.95f + 0.05f * s3Weight
                            scaleX = scale
                            scaleY = scale
                            alpha = s3Weight * contentProgress().coerceIn(0f, 1f)
                        },
                )
            }

            val s4Weight = (1f - abs(progress - 4f) * 1.85f).coerceIn(0f, 1f)
            if (s4Weight > 0.001f) {
                V19Scene4SearchBriefingWeather(
                    accent = accent,
                    briefingExpanded = searchBriefingExpanded,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = (4f - progress).coerceIn(0f, 1f)
                            translationX = offset * 34.dp.toPx()
                            val scale = 0.95f + 0.05f * s4Weight
                            scaleX = scale
                            scaleY = scale
                            alpha = s4Weight * contentProgress().coerceIn(0f, 1f)
                        },
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
                .width(68.dp)
                .height(3.5.dp)
                .clip(CircleShape)
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) }
                .background(colorScheme.onSurface.copy(alpha = 0.25f)),
        )

        DemoTouchCursor(
            xFraction = cursorX,
            yFraction = cursorY,
            alphaProvider = { cursorAlpha() * contentProgress().coerceIn(0f, 1f) },
            tapPulse = cursorTapPulse,
            accent = accent,
        )
    }
}

@Composable
private fun V19Scene0SystemEntries(
    accent: Color,
    pinned: Boolean,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val widgetScale by animateFloatAsState(
        targetValue = if (pinned) 1f else 0.88f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "v19WidgetScale",
    )
    val widgetAlpha by animateFloatAsState(
        targetValue = if (pinned) 1f else 0.28f,
        animationSpec = tween(260),
        label = "v19WidgetAlpha",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.height(6.dp))

        // 启动屏图标飞入落位点
        Box(
            modifier = Modifier
                .size(66.dp)
                .onGloballyPositioned { coords -> onIconBoundsChanged(coords.boundsInWindow()) }
                .graphicsLayer { alpha = iconAlpha().coerceIn(0f, 1f) },
            contentAlignment = Alignment.Center,
        ) {
            WhatsNewAppIcon(modifier = Modifier.size(66.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlassSurface(
                shape = RoundedCornerShape(18.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = widgetScale
                        scaleY = widgetScale
                        alpha = widgetAlpha
                    },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "下一节课",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "高等数学",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "教3-201",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = if (pinned) Icons.Filled.Check else Icons.Filled.DateRange,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = widgetAlpha },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniTileChip(label = "下节课磁贴", active = pinned, accent = accent, modifier = Modifier.weight(1f))
                MiniTileChip(label = "AI 磁贴", active = pinned, accent = accent, modifier = Modifier.weight(1f))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(14.dp))
                .background(if (pinned) accent else accent.copy(alpha = 0.14f))
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (pinned) "已固定到桌面与控制中心" else "固定到桌面与控制中心",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (pinned) colorScheme.onPrimary else accent,
            )
        }
    }
}

@Composable
private fun MiniTileChip(
    label: String,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) accent.copy(alpha = 0.16f) else colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = if (active) Icons.Filled.Check else Icons.Filled.Add,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun V19Scene1ProcessTextAndPaste(
    accent: Color,
    sentToAi: Boolean,
    imagePasted: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val draftAlpha by animateFloatAsState(
        targetValue = if (sentToAi) 1f else 0.35f,
        animationSpec = tween(260),
        label = "v19DraftAlpha",
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "班级通知",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "周四第 3-4 节高数调至教三 302",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sentToAi) accent else colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = if (sentToAi) colorScheme.onPrimary else accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "交给 iYango AI",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (sentToAi) colorScheme.onPrimary else colorScheme.onSurface,
                    )
                }
            }
        }

        GlassSurface(
            shape = RoundedCornerShape(16.dp),
            material = GlassMaterial.CONTENT,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = draftAlpha },
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "AI 输入草稿",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                )
                if (imagePasted) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Star, null, tint = accent, modifier = Modifier.size(14.dp))
                        Text(
                            text = "已粘贴截图附件",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                    }
                }
                Text(
                    text = if (sentToAi) "周四第 3-4 节高数调至教三 302" else "等待选词或粘贴图片",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun V19Scene2BiometricAndSecure(
    accent: Color,
    unlocked: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val contentAlpha by animateFloatAsState(
        targetValue = if (unlocked) 1f else 0.18f,
        animationSpec = tween(280),
        label = "v19UnlockAlpha",
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(18.dp),
            material = GlassMaterial.CONTENT,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "本学期成绩",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "FLAG_SECURE",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                }
                Column(
                    modifier = Modifier.graphicsLayer { alpha = contentAlpha },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (unlocked) "数据结构  94" else "已由系统隐私锁保护",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = if (unlocked) "操作系统  91" else "退后台 30 秒自动重锁",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(if (unlocked) accent else accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (unlocked) Icons.Filled.Check else Icons.Filled.Lock,
                contentDescription = null,
                tint = if (unlocked) colorScheme.onPrimary else accent,
                modifier = Modifier.size(28.dp),
            )
        }

        Text(
            text = if (unlocked) "系统验证通过" else "指纹或系统锁屏验证",
            style = MaterialTheme.typography.labelMedium,
            color = if (unlocked) accent else colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun V19Scene3PrivacyControls(
    accent: Color,
    gradesLock: Boolean,
    preventShot: Boolean,
    assistantGrades: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "点击开关直接试玩",
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
        )
        V19DemoToggleCard(
            title = "成绩生物识别锁",
            subtitle = "开启后自动暂停助手读分",
            checked = gradesLock,
            enabled = true,
            onCheckedChange = {},
        )
        V19DemoToggleCard(
            title = "敏感页防截屏",
            subtitle = "系统窗口级防窥",
            checked = preventShot,
            enabled = true,
            onCheckedChange = {},
        )
        V19DemoToggleCard(
            title = "系统助手读成绩",
            subtitle = if (gradesLock) "已受成绩锁暂停" else "仅读本地缓存",
            checked = assistantGrades && !gradesLock,
            enabled = !gradesLock,
            onCheckedChange = {},
        )
    }
}

@Composable
private fun V19Scene3InteractiveOverlay(
    gradesLock: Boolean,
    preventShot: Boolean,
    assistantGrades: Boolean,
    onGradesLockChange: (Boolean) -> Unit,
    onPreventShotChange: (Boolean) -> Unit,
    onAssistantGradesChange: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 顶部透明占位与底层提示对齐
        Spacer(Modifier.height(16.dp))
        V19InteractiveToggleHitRow(
            checked = gradesLock,
            enabled = true,
            onCheckedChange = onGradesLockChange,
        )
        V19InteractiveToggleHitRow(
            checked = preventShot,
            enabled = true,
            onCheckedChange = onPreventShotChange,
        )
        V19InteractiveToggleHitRow(
            checked = assistantGrades && !gradesLock,
            enabled = !gradesLock,
            onCheckedChange = onAssistantGradesChange,
        )
    }
}

@Composable
private fun V19DemoToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    GlassSurface(
        shape = RoundedCornerShape(14.dp),
        material = GlassMaterial.CONTENT,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LiquidToggle(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun V19InteractiveToggleHitRow(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        LiquidToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun V19Scene4SearchBriefingWeather(
    accent: Color,
    briefingExpanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val cardFill by animateColorAsState(
        targetValue = if (briefingExpanded) accent.copy(alpha = 0.14f) else colorScheme.surfaceVariant.copy(alpha = 0.45f),
        animationSpec = tween(260),
        label = "v19s4Fill",
    )
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassSurface(
            material = GlassMaterial.CONTENT,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "体育 / 实验 DDL",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface,
                )
            }
        }

        GlassSurface(
            material = GlassMaterial.CONTENT,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "大学体育（室外）",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFFDC2626).copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "中雨 18°C",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFDC2626),
                        )
                    }
                }
                Text(
                    text = "操作系统实验报告 明日截止",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(cardFill)
                .border(1.dp, accent.copy(alpha = if (briefingExpanded) 0.55f else 0.18f), RoundedCornerShape(16.dp))
                .padding(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (briefingExpanded) "今日简报已生成" else "点按生成今日简报",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
                Text(
                    text = if (briefingExpanded) {
                        "共 4 节课  早八 1 天  户外降雨预警  临近 DDL 2 项"
                    } else {
                        "汇总课程、跨楼、天气与临近考试作业"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
