package com.gfs.iyango.feature.main.about

import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidSlider
import com.gfs.iyango.core.designsystem.liquidglass.LiquidToggle
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.domain.WhatsNewRelease
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class ShowcaseSceneMeta(
    val title: String,
)

private val V16_SHOWCASE_SCENES = listOf(
    ShowcaseSceneMeta(title = "单色图标与启动屏"),
    ShowcaseSceneMeta(title = "Material You 动态取色"),
    ShowcaseSceneMeta(title = "免权限直存相册"),
    ShowcaseSceneMeta(title = "全局语义触感"),
)

internal val ShowcaseEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

internal fun isV16Showcase(release: WhatsNewRelease): Boolean {
    if (release.versionCode == 10L) return true
    val clean = release.versionName.trim().removePrefix("v").removePrefix("V")
    return clean == "1.6" || clean.startsWith("1.6-")
}

internal fun isV19Showcase(release: WhatsNewRelease): Boolean {
    if (release.versionCode == 13L) return true
    val clean = release.versionName.trim().removePrefix("v").removePrefix("V")
    return clean == "1.9" || clean.startsWith("1.9-")
}

internal fun isV20Showcase(release: WhatsNewRelease): Boolean {
    if (release.versionCode == 14L) return true
    val clean = release.versionName.trim().removePrefix("v").removePrefix("V")
    return clean == "2.0" || clean.startsWith("2.0-")
}

internal fun isV201Showcase(release: WhatsNewRelease): Boolean {
    if (release.versionCode == 15L) return true
    val clean = release.versionName.trim().removePrefix("v").removePrefix("V")
    return clean == "2.0.1" || clean.startsWith("2.0.1-")
}

internal fun isV21Showcase(release: WhatsNewRelease): Boolean {
    if (release.versionCode == 16L) return true
    val clean = release.versionName.trim().removePrefix("v").removePrefix("V")
    return clean == "2.1" || clean.startsWith("2.1-")
}

internal fun isV22Showcase(release: WhatsNewRelease): Boolean {
    if (release.versionCode == 17L) return true
    val clean = release.versionName.trim().removePrefix("v").removePrefix("V")
    return clean == "2.2" || clean.startsWith("2.2-")
}

internal fun isV221Showcase(release: WhatsNewRelease): Boolean {
    if (release.versionCode == 18L) return true
    val clean = release.versionName.trim().removePrefix("v").removePrefix("V")
    return clean == "2.2.1" || clean.startsWith("2.2.1-")
}

/** 仅已编排实机一镜到底舞台的版本启用演示舞台；其余版本自动回退分组文字更新页。 */
internal fun supportsOneShotShowcase(release: WhatsNewRelease): Boolean =
    isV16Showcase(release) ||
        isV19Showcase(release) ||
        isV20Showcase(release) ||
        isV201Showcase(release) ||
        isV21Showcase(release) ||
        isV22Showcase(release) ||
        isV221Showcase(release)

/** 按目标版本分发对应的更新后一镜到底实机演示舞台。 */
@Composable
internal fun WhatsNewOneShotStage(
    release: WhatsNewRelease,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        isV221Showcase(release) -> WhatsNewOneShotV221Stage(
            contentProgress = contentProgress,
            iconAlpha = iconAlpha,
            onIconBoundsChanged = onIconBoundsChanged,
            modifier = modifier,
        )
        isV22Showcase(release) -> WhatsNewOneShotV22Stage(
            contentProgress = contentProgress,
            iconAlpha = iconAlpha,
            onIconBoundsChanged = onIconBoundsChanged,
            modifier = modifier,
        )
        isV21Showcase(release) -> WhatsNewOneShotV21Stage(
            contentProgress = contentProgress,
            iconAlpha = iconAlpha,
            onIconBoundsChanged = onIconBoundsChanged,
            modifier = modifier,
        )
        isV201Showcase(release) -> WhatsNewOneShotV201Stage(
            contentProgress = contentProgress,
            iconAlpha = iconAlpha,
            onIconBoundsChanged = onIconBoundsChanged,
            modifier = modifier,
        )
        isV20Showcase(release) -> WhatsNewOneShotV20Stage(
            contentProgress = contentProgress,
            iconAlpha = iconAlpha,
            onIconBoundsChanged = onIconBoundsChanged,
            modifier = modifier,
        )
        isV19Showcase(release) -> WhatsNewOneShotV19Stage(
            contentProgress = contentProgress,
            iconAlpha = iconAlpha,
            onIconBoundsChanged = onIconBoundsChanged,
            modifier = modifier,
        )
        else -> WhatsNewOneShotV16Stage(
            contentProgress = contentProgress,
            iconAlpha = iconAlpha,
            onIconBoundsChanged = onIconBoundsChanged,
            modifier = modifier,
        )
    }
}

/**
 * v1.6 实机操作「一镜到底」连续演示舞台：
 * - 承接系统启动屏飞入的 App 图标直接落入微缩手机桌面（镜头 0）；
 * - 四个镜头由单个连续 `progress ∈ [0f, 3f]` 驱动，自动平滑演进且随时支持手指左右滑动实时拖镜；
 * - 镜头 3 嵌入真实 `LiquidToggle` / `LiquidSlider` 与卡片拖拽，同步触发真机 `AppHaptics` 触感并可直接上手试玩。
 */
@Composable
private fun WhatsNewOneShotV16Stage(
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { V16_SHOWCASE_SCENES.size })
    val scope = rememberCoroutineScope()
    val brand = LocalBrand.current
    val haptics = rememberAppHaptics()

    // 仅在用户手指真实拖拽或点按指示条/控件时停止自动轮播（避免程序化翻页误触发）。
    var userInteracted by remember { mutableStateOf(false) }
    val isUserDragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) {
            userInteracted = true
        }
    }

    // --- 各镜头内部微交互状态（均由虚拟指尖或用户真实操作驱动） ---
    var monochromeEnabled by remember { mutableStateOf(false) }
    var dynamicPaletteIndex by remember { mutableIntStateOf(0) }
    val rippleProgress = remember { Animatable(1f) }
    var gallerySaved by remember { mutableStateOf(false) }
    val flyCardProgress = remember { Animatable(0f) }
    var demoToggleChecked by remember { mutableStateOf(false) }
    var demoSliderValue by remember { mutableFloatStateOf(0.28f) }
    var demoCardsSwapped by remember { mutableStateOf(false) }
    var demoDraggingCard by remember { mutableStateOf(false) }

    // 虚拟指尖坐标（归一化 0..1 相对微缩屏幕宽高）、可见度与按压状态。
    val cursorX = remember { Animatable(0.50f) }
    val cursorY = remember { Animatable(0.50f) }
    val cursorAlpha = remember { Animatable(0f) }
    val cursorTapPulse = remember { Animatable(0f) }
    // 动态记录当前微缩机身高度（dp），确保虚拟指尖在不同屏幕高度下均精准落在目标控件正中。
    var stagePhoneHeightDp by remember { mutableFloatStateOf(540f) }

    fun yAtDp(dpFromTop: Float): Float = (dpFromTop / stagePhoneHeightDp.coerceAtLeast(320f)).coerceIn(0.06f, 0.94f)

    suspend fun moveCursorTo(x: Float, y: Float, durationMs: Int = 420) {
        coroutineScopeMove(cursorX, cursorY, x, y, durationMs)
    }

    suspend fun tapCursor() {
        cursorTapPulse.snapTo(0f)
        cursorTapPulse.animateTo(1f, tween(280, easing = ShowcaseEase))
        cursorTapPulse.snapTo(0f)
    }

    suspend fun playScene0Demo(initialDelayMs: Long = 680L) {
        monochromeEnabled = false
        cursorAlpha.snapTo(0f)
        delay(initialDelayMs)
        val pillY = yAtDp(stagePhoneHeightDp - 52f)
        cursorX.snapTo(0.68f)
        cursorY.snapTo((pillY - 0.14f).coerceAtLeast(0.52f))
        cursorAlpha.animateTo(1f, tween(220))
        moveCursorTo(0.50f, pillY, durationMs = 360)
        tapCursor()
        monochromeEnabled = true
        haptics.perform(AppHaptic.TOGGLE_ON)
        delay(1050)
        cursorAlpha.animateTo(0f, tween(180))
    }

    suspend fun playScene1Demo() {
        dynamicPaletteIndex = 0
        rippleProgress.snapTo(1f)
        cursorAlpha.snapTo(0f)
        delay(240)
        val orbY = yAtDp(101f)
        cursorX.snapTo(0.24f)
        cursorY.snapTo((orbY + 0.04f).coerceAtMost(0.35f))
        cursorAlpha.animateTo(1f, tween(200))
        val orbXs = listOf(0.41f, 0.59f, 0.77f)
        for ((step, targetX) in orbXs.withIndex()) {
            moveCursorTo(targetX, orbY, durationMs = 320)
            tapCursor()
            dynamicPaletteIndex = step + 1
            haptics.perform(AppHaptic.SEGMENT_TICK)
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(1f, tween(460, easing = ShowcaseEase))
            delay(240)
        }
        cursorAlpha.animateTo(0f, tween(180))
        delay(260)
    }

    suspend fun playScene2Demo() {
        gallerySaved = false
        flyCardProgress.snapTo(0f)
        cursorAlpha.snapTo(0f)
        delay(260)
        val saveBtnY = yAtDp(stagePhoneHeightDp - 51f)
        cursorX.snapTo(0.60f)
        cursorY.snapTo((saveBtnY - 0.14f).coerceAtLeast(0.52f))
        cursorAlpha.animateTo(1f, tween(200))
        moveCursorTo(0.50f, saveBtnY, durationMs = 340)
        tapCursor()
        flyCardProgress.animateTo(1f, tween(520, easing = ShowcaseEase))
        gallerySaved = true
        haptics.perform(AppHaptic.CONFIRM)
        cursorAlpha.animateTo(0f, tween(180))
        delay(1050)
    }

    suspend fun playScene3Demo() {
        demoToggleChecked = false
        demoSliderValue = 0.28f
        demoCardsSwapped = false
        demoDraggingCard = false
        cursorAlpha.snapTo(0f)
        delay(280)
        val toggleY = yAtDp(79f)
        val sliderY = yAtDp(188f)
        val row1Y = yAtDp(254f)
        val row2Y = yAtDp(312f)
        // 1) 拨动真实 LiquidToggle
        cursorX.snapTo(0.70f)
        cursorY.snapTo((toggleY + 0.08f).coerceAtMost(0.40f))
        cursorAlpha.animateTo(1f, tween(200))
        moveCursorTo(0.77f, toggleY, durationMs = 280)
        tapCursor()
        demoToggleChecked = true
        haptics.perform(AppHaptic.TOGGLE_ON)
        delay(360)

        // 2) 拖动真实 LiquidSlider 跨刻度
        moveCursorTo(0.32f, sliderY, durationMs = 320)
        haptics.perform(AppHaptic.DRAG_START)
        val stops = listOf(0.45f, 0.62f, 0.78f)
        for (stop in stops) {
            moveCursorTo(0.18f + stop * 0.64f, sliderY, durationMs = 210)
            demoSliderValue = stop
            haptics.perform(AppHaptic.SEGMENT_TICK)
        }
        delay(340)

        // 3) 长按拖拽微缩卡片换位
        moveCursorTo(0.50f, row1Y, durationMs = 300)
        demoDraggingCard = true
        haptics.perform(AppHaptic.DRAG_START)
        delay(180)
        moveCursorTo(0.50f, row2Y, durationMs = 340)
        demoCardsSwapped = true
        haptics.perform(AppHaptic.SEGMENT_TICK)
        delay(180)
        demoDraggingCard = false
        haptics.perform(AppHaptic.DROP)
        delay(340)
        cursorAlpha.animateTo(0f, tween(220))
    }

    // 主编排协程：仅绑定 userInteracted，避免 animateScrollToPage 跨过 0.5 时因 currentPage 变化被中途取消。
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
    }

    // 手动接管后，切到任意完整停靠镜头（0..2）时单镜回放当前实机交互；镜头 3 保持用户操作状态不重置。
    LaunchedEffect(pagerState.settledPage, isUserDragging) {
        if (!userInteracted) return@LaunchedEffect
        if (isUserDragging) {
            cursorAlpha.animateTo(0f, tween(120))
            return@LaunchedEffect
        }
        when (pagerState.settledPage) {
            0 -> playScene0Demo(initialDelayMs = 260L)
            1 -> playScene1Demo()
            2 -> playScene2Demo()
            3 -> cursorAlpha.animateTo(0f, tween(120))
        }
    }

    val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, (V16_SHOWCASE_SCENES.lastIndex).toFloat())

    val demoPalette = remember(brand.accent) {
        listOf(
            Color(0xFF0A59F7),
            Color(0xFFD97B34),
            Color(0xFF2D9A6B),
            brand.accent,
        )
    }
    val targetStageAccent = if (continuousProgress in 0.4f..2.2f) {
        demoPalette[dynamicPaletteIndex.coerceIn(0, demoPalette.lastIndex)]
    } else {
        brand.accent
    }
    val animatedAccent by animateColorAsState(
        targetValue = targetStageAccent,
        animationSpec = tween(360, easing = ShowcaseEase),
        label = "showcaseAccent",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // --- 连续微缩实机舞台 + 手势层 ---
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
            SideEffect {
                stagePhoneHeightDp = phoneHeight.value
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                // 底层一镜到底微缩手机机身
                MiniPhoneStageFrame(
                    phoneWidth = phoneWidth,
                    phoneHeight = phoneHeight,
                    progress = continuousProgress,
                    accent = animatedAccent,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    monochromeEnabled = monochromeEnabled,
                    dynamicPalette = demoPalette,
                    dynamicPaletteIndex = dynamicPaletteIndex,
                    rippleProgress = { rippleProgress.value },
                    gallerySaved = gallerySaved,
                    flyCardProgress = { flyCardProgress.value },
                    demoToggleChecked = demoToggleChecked,
                    demoSliderValue = demoSliderValue,
                    demoCardsSwapped = demoCardsSwapped,
                    demoDraggingCard = demoDraggingCard,
                    onUserToggle = {
                        userInteracted = true
                        demoToggleChecked = it
                    },
                    onUserSlider = {
                        userInteracted = true
                        demoSliderValue = it
                    },
                    cursorX = { cursorX.value },
                    cursorY = { cursorY.value },
                    cursorAlpha = { cursorAlpha.value },
                    cursorTapPulse = { cursorTapPulse.value },
                )

                // 透明全宽 HorizontalPager 承接丝滑横划拖镜；镜头 3 留出中段真实控件触控窗。
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 3) {
                        // 镜头 3 允许用户直接点按微缩手机内的真实 LiquidToggle / LiquidSlider。
                        Box(Modifier.fillMaxSize())
                    } else {
                        Box(Modifier.fillMaxSize())
                    }
                }

                // 镜头 3 居于顶层的真实可交互控件叠层（位于 HorizontalPager 之上，触控直达）。
                val scene3Focus = (1f - abs(continuousProgress - 3f)).coerceIn(0f, 1f)
                if (scene3Focus > 0.85f) {
                    Box(
                        modifier = Modifier
                            .size(width = phoneWidth, height = phoneHeight)
                            .clip(RoundedCornerShape(38.dp))
                            .padding(horizontal = 18.dp)
                            .padding(top = 46.dp, bottom = 26.dp),
                    ) {
                        Scene3InteractiveHitOverlay(
                            accent = animatedAccent,
                            toggleChecked = demoToggleChecked,
                            sliderValue = demoSliderValue,
                            onToggleChange = {
                                userInteracted = true
                                demoToggleChecked = it
                            },
                            onSliderChange = {
                                userInteracted = true
                                demoSliderValue = it
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // --- 当前镜头极简标题与说明（随 progress 平滑切换） ---
        val activeIndex = continuousProgress.roundToInt().coerceIn(0, V16_SHOWCASE_SCENES.lastIndex)
        val sceneMeta = V16_SHOWCASE_SCENES[activeIndex]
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
        }

        Spacer(Modifier.height(16.dp))

        // --- 4 段动态胶囊进度指示器（支持点击直达任意镜头） ---
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer {
                alpha = contentProgress().coerceIn(0f, 1f)
            },
        ) {
            V16_SHOWCASE_SCENES.indices.forEach { index ->
                val selected = index == activeIndex
                val pillWidth by animateDpAsState(
                    targetValue = if (selected) 24.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "indicatorWidth",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) animatedAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                    animationSpec = tween(220),
                    label = "indicatorColor",
                )
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .width(pillWidth)
                        .clip(CircleShape)
                        .background(pillColor)
                        .semantics { contentDescription = V16_SHOWCASE_SCENES[index].title }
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

internal suspend fun coroutineScopeMove(
    animX: Animatable<Float, *>,
    animY: Animatable<Float, *>,
    targetX: Float,
    targetY: Float,
    durationMs: Int,
) {
    kotlinx.coroutines.coroutineScope {
        launch { animX.animateTo(targetX, tween(durationMs, easing = ShowcaseEase)) }
        launch { animY.animateTo(targetY, tween(durationMs, easing = ShowcaseEase)) }
    }
}

@Composable
private fun MiniPhoneStageFrame(
    phoneWidth: androidx.compose.ui.unit.Dp,
    phoneHeight: androidx.compose.ui.unit.Dp,
    progress: Float,
    accent: Color,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    monochromeEnabled: Boolean,
    dynamicPalette: List<Color>,
    dynamicPaletteIndex: Int,
    rippleProgress: () -> Float,
    gallerySaved: Boolean,
    flyCardProgress: () -> Float,
    demoToggleChecked: Boolean,
    demoSliderValue: Float,
    demoCardsSwapped: Boolean,
    demoDraggingCard: Boolean,
    onUserToggle: (Boolean) -> Unit,
    onUserSlider: (Float) -> Unit,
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
            // 机身外壳随启动屏背景淡出温和显露，中心 App 图标独立由 iconAlpha() 承接一镜到底飞行。
            .clip(shape)
            .background(colorScheme.background),
    ) {
        // 机身环境光 + 金属细边（由 contentProgress 控制渐入，避免飞行首帧抢镜）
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

        // 微缩状态栏与灵动挖孔
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "18:20",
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

        // --- 4 个连续变形镜头（按 progress ∈ [0f, 3f] 同舞台无剪辑过渡） ---
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp)
                .padding(top = 46.dp, bottom = 26.dp),
        ) {
            // 镜头 0：桌面单色主题图标（progress: 0 -> 1 推镜放大淡出进入应用内）
            val s0Alpha = (1f - progress * 1.85f).coerceIn(0f, 1f)
            if (s0Alpha > 0.001f || progress < 0.05f) {
                Scene0LauncherDesktop(
                    accent = accent,
                    monochromeEnabled = monochromeEnabled,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val zoomOut = progress.coerceIn(0f, 1f)
                            val scale = 1f + 0.24f * zoomOut
                            scaleX = scale
                            scaleY = scale
                            alpha = s0Alpha
                        },
                )
            }

            // 镜头 1：Material You 动态取色（progress: 0 -> 1 由小放大进场；1 -> 2 柔和收束进海报）
            val s1Weight = (1f - abs(progress - 1f) * 1.85f).coerceIn(0f, 1f)
            if (s1Weight > 0.001f) {
                Scene1DynamicColor(
                    accent = accent,
                    palette = dynamicPalette,
                    selectedIndex = dynamicPaletteIndex,
                    rippleProgress = rippleProgress,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val enterZoom = (0.86f + 0.14f * progress.coerceIn(0f, 1f))
                            val exitZoom = 1f - 0.06f * (progress - 1f).coerceIn(0f, 1f)
                            scaleX = enterZoom * exitZoom
                            scaleY = enterZoom * exitZoom
                            alpha = s1Weight * contentProgress().coerceIn(0f, 1f)
                        },
                )
            }

            // 镜头 2：免权限直存相册（progress: 1 -> 2 卡片展开定格；2 -> 3 左移让位）
            val s2Weight = (1f - abs(progress - 2f) * 1.85f).coerceIn(0f, 1f)
            if (s2Weight > 0.001f) {
                Scene2GalleryExport(
                    accent = accent,
                    saved = gallerySaved,
                    flyProgress = flyCardProgress,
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

            // 镜头 3：语义触感与液态控件（progress: 2 -> 3 从右滑入）
            val s3Weight = (1f - abs(progress - 3f) * 1.85f).coerceIn(0f, 1f)
            if (s3Weight > 0.001f) {
                Scene3HapticsAndControls(
                    accent = accent,
                    toggleChecked = demoToggleChecked,
                    sliderValue = demoSliderValue,
                    cardsSwapped = demoCardsSwapped,
                    draggingCard = demoDraggingCard,
                    onToggleChange = onUserToggle,
                    onSliderChange = onUserSlider,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = (3f - progress).coerceIn(0f, 1f)
                            translationX = offset * 34.dp.toPx()
                            val scale = 0.95f + 0.05f * s3Weight
                            scaleX = scale
                            scaleY = scale
                            alpha = s3Weight * contentProgress().coerceIn(0f, 1f)
                        },
                )
            }
        }

        // 底部微缩手势条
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

        // 虚拟指尖触控光标（实时指示实机操作落点与按压波纹）
        DemoTouchCursor(
            xFraction = cursorX,
            yFraction = cursorY,
            alphaProvider = { cursorAlpha() * contentProgress().coerceIn(0f, 1f) },
            tapPulse = cursorTapPulse,
            accent = accent,
        )
    }
}

/** 镜头 0：微缩桌面网格 + 真实启动屏图标落点 + 单色主题图标形态切换。 */
@Composable
private fun Scene0LauncherDesktop(
    accent: Color,
    monochromeEnabled: Boolean,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoBlend by animateFloatAsState(
        targetValue = if (monochromeEnabled) 1f else 0f,
        animationSpec = tween(420, easing = ShowcaseEase),
        label = "monoIconBlend",
    )
    val ghostTileBg by animateColorAsState(
        targetValue = if (monochromeEnabled) {
            accent.copy(alpha = 0.16f)
        } else {
            colorScheme.onSurface.copy(alpha = 0.08f)
        },
        animationSpec = tween(420),
        label = "ghostTileBg",
    )
    val ghostInnerTint by animateColorAsState(
        targetValue = if (monochromeEnabled) {
            accent.copy(alpha = 0.72f)
        } else {
            colorScheme.onSurface.copy(alpha = 0.22f)
        },
        animationSpec = tween(420),
        label = "ghostInnerTint",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.height(6.dp))

        // 3x3 微缩桌面，正中为 iYango 图标（直接承接系统 SplashScreen 图标飞入落位）
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
            ) {
                repeat(3) { GhostLauncherTile(ghostTileBg, ghostInnerTint, RoundedCornerShape(16.dp)) }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) }) {
                    GhostLauncherTile(ghostTileBg, ghostInnerTint, RoundedCornerShape(16.dp))
                }

                // 中心英雄图标锚点：严格匹配启动屏前景图标比例
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .onGloballyPositioned { coords ->
                            onIconBoundsChanged(coords.boundsInWindow())
                        }
                        .graphicsLayer {
                            alpha = iconAlpha().coerceIn(0f, 1f)
                            val pop = 1f + 0.06f * sin(monoBlend * PI).toFloat()
                            scaleX = pop
                            scaleY = pop
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // 彩色前景层
                    WhatsNewAppIcon(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 1f - monoBlend },
                    )
                    // 单色主题图标层（Android 13+ Themed Icon 风格）
                    if (monoBlend > 0.01f) {
                        MonochromeThemedIconPreview(
                            accent = accent,
                            modifier = Modifier
                                .size(62.dp)
                                .graphicsLayer { alpha = monoBlend },
                        )
                    }
                }

                Box(Modifier.graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) }) {
                    GhostLauncherTile(ghostTileBg, ghostInnerTint, RoundedCornerShape(16.dp))
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
            ) {
                repeat(3) { GhostLauncherTile(ghostTileBg, ghostInnerTint, RoundedCornerShape(16.dp)) }
            }
        }

        // 底部系统「主题图标」切换胶囊
        GlassSurface(
            shape = RoundedCornerShape(999.dp),
            material = GlassMaterial.CONTENT,
            modifier = Modifier
                .padding(bottom = 8.dp)
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (monochromeEnabled) accent else colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                )
                Text(
                    text = if (monochromeEnabled) "主题图标已开启" else "开启主题图标",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun GhostLauncherTile(bg: Color, inner: Color, shape: RoundedCornerShape) {
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(shape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(inner),
        )
    }
}

/** 复刻 ic_launcher_monochrome 的单色太阳日历轮廓，用于实时预览主题图标着色效果。 */
@Composable
private fun MonochromeThemedIconPreview(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val bgTint = accent.copy(alpha = 0.22f)
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bgTint),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize(0.68f)) {
            val w = size.width
            val h = size.height
            // 太阳半圆
            drawArc(
                color = accent,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(w * 0.26f, h * 0.14f),
                size = Size(w * 0.48f, h * 0.40f),
            )
            // 3 道主光芒
            drawLine(accent, Offset(w * 0.50f, h * 0.02f), Offset(w * 0.50f, h * 0.10f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
            drawLine(accent, Offset(w * 0.26f, h * 0.11f), Offset(w * 0.31f, h * 0.17f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
            drawLine(accent, Offset(w * 0.74f, h * 0.11f), Offset(w * 0.69f, h * 0.17f), strokeWidth = w * 0.055f, cap = StrokeCap.Round)
            // 日历外框
            val topY = h * 0.35f
            drawRoundRect(
                color = accent,
                topLeft = Offset(w * 0.08f, topY),
                size = Size(w * 0.84f, h * 0.58f),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                style = Stroke(width = w * 0.075f),
            )
            // 顶栏横条
            drawLine(
                color = accent,
                start = Offset(w * 0.12f, h * 0.52f),
                end = Offset(w * 0.88f, h * 0.52f),
                strokeWidth = w * 0.07f,
            )
            // 3x5 课程圆点格
            val cols = 5
            val rows = 3
            val startX = w * 0.20f
            val endX = w * 0.80f
            val startY = h * 0.61f
            val endY = h * 0.83f
            val dx = (endX - startX) / (cols - 1)
            val dy = (endY - startY) / (rows - 1)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    drawCircle(
                        color = accent,
                        radius = w * 0.038f,
                        center = Offset(startX + c * dx, startY + r * dy),
                    )
                }
            }
        }
    }
}

/** 镜头 1：壁纸色盘波纹扩散 + 课表卡片与液态底栏实时换色。 */
@Composable
private fun Scene1DynamicColor(
    accent: Color,
    palette: List<Color>,
    selectedIndex: Int,
    rippleProgress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(modifier = modifier) {
        // 壁纸取色波纹层
        Canvas(modifier = Modifier.fillMaxSize()) {
            val rp = rippleProgress().coerceIn(0f, 1f)
            if (rp < 0.99f) {
                val centerX = size.width * (0.24f + selectedIndex * 0.175f)
                val centerY = size.height * 0.14f
                val maxR = size.maxDimension * 0.95f
                drawCircle(
                    color = accent.copy(alpha = (1f - rp) * 0.28f),
                    radius = maxR * rp,
                    center = Offset(centerX, centerY),
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 壁纸动态取色圆点排
            GlassSurface(
                shape = RoundedCornerShape(18.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "动态取色",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        palette.forEachIndexed { idx, color ->
                            val isSelected = idx == selectedIndex
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 0.dp,
                                        color = if (isSelected) colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape,
                                    ),
                            )
                        }
                    }
                }
            }

            // 联动变色的微缩课表卡片组
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    material = GlassMaterial.CONTENT,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(60.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "高等数学",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = "明理楼 A204",
                                fontSize = 12.sp,
                                color = colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "08:00-09:40",
                                fontSize = 11.sp,
                                color = accent,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    material = GlassMaterial.CONTENT,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(42.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent.copy(alpha = 0.55f)),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "大学物理",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = "实验楼 B302",
                                fontSize = 11.sp,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "10:10",
                            fontSize = 11.sp,
                            color = accent,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            // 联动变色的微缩液态玻璃底栏
            GlassSurface(
                shape = RoundedCornerShape(999.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tabs = listOf(
                        Icons.Filled.Home to true,
                        Icons.Filled.DateRange to false,
                        Icons.Filled.Star to false,
                        Icons.Filled.Person to false,
                    )
                    tabs.forEach { (icon, active) ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) accent.copy(alpha = 0.18f) else Color.Transparent)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (active) accent else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 镜头 2：微缩周课表海报 → 卡片弧线飞入相册徽章 → 弹出「已保存到相册」。 */
@Composable
private fun Scene2GalleryExport(
    accent: Color,
    saved: Boolean,
    flyProgress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val badgePop by animateFloatAsState(
        targetValue = if (saved) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "galleryBadgePop",
    )
    val toastAlpha by animateFloatAsState(
        targetValue = if (saved) 1f else 0f,
        animationSpec = tween(240, easing = ShowcaseEase),
        label = "galleryToastAlpha",
    )

    Box(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 右上角系统相册目录徽章
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(999.dp),
                    material = GlassMaterial.CONTENT,
                    modifier = Modifier.graphicsLayer {
                        val s = 1f + 0.12f * sin(badgePop * PI).toFloat()
                        scaleX = s
                        scaleY = s
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (saved) accent else colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                        )
                        Text(
                            text = if (saved) "相册 +1" else "Pictures/iYango",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (saved) accent else colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 中央微缩周课表导出卡片
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                MiniWeekPosterCard(accent = accent, modifier = Modifier.fillMaxSize())

                // 飞行缩略副本（点击保存后弧线飞入右上角相册徽章）
                val fp = flyProgress().coerceIn(0f, 1f)
                if (fp in 0.01f..0.99f) {
                    MiniWeekPosterCard(
                        accent = accent,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = size.width * 0.36f * fp
                                translationY = -size.height * 0.56f * fp
                                val s = 1f - 0.76f * fp
                                scaleX = s
                                scaleY = s
                                alpha = (1f - fp * 0.85f).coerceIn(0f, 1f)
                            },
                    )
                }
            }

            // 底部保存主按钮 + 保存成功提示胶囊
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (saved) accent.copy(alpha = 0.16f) else accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (saved) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier
                                    .size(15.dp)
                                    .graphicsLayer { alpha = toastAlpha },
                            )
                        }
                        Text(
                            text = if (saved) "已保存到相册" else "保存到相册",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (saved) accent else Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniWeekPosterCard(
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val blockColors = remember(accent) {
        listOf(
            accent.copy(alpha = 0.78f),
            Color(0xFF34A853).copy(alpha = 0.72f),
            Color(0xFFFB8C00).copy(alpha = 0.72f),
            Color(0xFF8E24AA).copy(alpha = 0.70f),
        )
    }
    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        material = GlassMaterial.CONTENT,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("一", "二", "三", "四", "五").forEach { d ->
                    Text(
                        text = d,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(5) { col ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val pattern = (col % 3)
                        if (pattern == 0) {
                            MiniCourseBlock(blockColors[0], Modifier.weight(1.2f))
                            Spacer(Modifier.weight(0.5f))
                            MiniCourseBlock(blockColors[1], Modifier.weight(1f))
                        } else if (pattern == 1) {
                            Spacer(Modifier.weight(0.4f))
                            MiniCourseBlock(blockColors[2], Modifier.weight(1.3f))
                            MiniCourseBlock(blockColors[3], Modifier.weight(0.9f))
                        } else {
                            MiniCourseBlock(blockColors[1], Modifier.weight(1f))
                            MiniCourseBlock(blockColors[0], Modifier.weight(1f))
                            Spacer(Modifier.weight(0.6f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniCourseBlock(color: Color, modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(color),
    )
}

/** 镜头 3：视觉渲染真实 LiquidToggle、LiquidSlider 与拖拽换位微缩卡片。 */
@Composable
private fun Scene3HapticsAndControls(
    accent: Color,
    toggleChecked: Boolean,
    sliderValue: Float,
    cardsSwapped: Boolean,
    draggingCard: Boolean,
    onToggleChange: (Boolean) -> Unit,
    onSliderChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val swapOffset by animateFloatAsState(
        targetValue = if (cardsSwapped) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "demoCardSwap",
    )
    val liftScale by animateFloatAsState(
        targetValue = if (draggingCard) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "demoCardLift",
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        GlassSurface(
            shape = RoundedCornerShape(18.dp),
            material = GlassMaterial.CONTENT,
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "开关触感",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface,
                )
                LiquidToggle(
                    checked = toggleChecked,
                    onCheckedChange = onToggleChange,
                    accentColor = accent,
                )
            }
        }

        GlassSurface(
            shape = RoundedCornerShape(18.dp),
            material = GlassMaterial.CONTENT,
            modifier = Modifier
                .fillMaxWidth()
                .height(90.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "刻度滑杆",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = "${(sliderValue * 100).roundToInt()}%",
                        fontSize = 13.sp,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                LiquidSlider(
                    value = sliderValue,
                    onValueChange = onSliderChange,
                    accentColor = accent,
                )
            }
        }

        // 三张可重排微缩卡片（实时演示起手提拉 + 跨位交换 + 落位震感）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(166.dp),
        ) {
            val rowPitchPx = with(LocalDensity.current) { 58.dp.toPx() }
            MiniDraggableRow(
                title = "今日课程",
                accent = accent,
                highlighted = draggingCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = swapOffset * rowPitchPx
                        scaleX = liftScale
                        scaleY = liftScale
                    },
            )
            MiniDraggableRow(
                title = "快捷入口",
                accent = colorScheme.onSurfaceVariant,
                highlighted = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = (1f - swapOffset) * rowPitchPx
                    },
            )
            MiniDraggableRow(
                title = "考试倒计时",
                accent = colorScheme.onSurfaceVariant,
                highlighted = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = 2f * rowPitchPx
                    },
            )
        }
    }
}

/** 镜头 3 顶层透明交互承接层：用户可直接拨动微缩手机内的真实开关与滑杆体验触感。 */
@Composable
private fun Scene3InteractiveHitOverlay(
    accent: Color,
    toggleChecked: Boolean,
    sliderValue: Float,
    onToggleChange: (Boolean) -> Unit,
    onSliderChange: (Float) -> Unit,
) {
    val haptics = rememberAppHaptics()
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    val next = !toggleChecked
                    haptics.perform(if (next) AppHaptic.TOGGLE_ON else AppHaptic.TOGGLE_OFF)
                    onToggleChange(next)
                },
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(90.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            LiquidSlider(
                value = sliderValue,
                onValueChange = onSliderChange,
                accentColor = accent,
                modifier = Modifier.graphicsLayer { alpha = 0f },
            )
        }
    }
}

@Composable
private fun MiniDraggableRow(
    title: String,
    accent: Color,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    GlassSurface(
        shape = RoundedCornerShape(14.dp),
        material = GlassMaterial.CONTENT,
        modifier = modifier
            .height(48.dp)
            .border(
                width = if (highlighted) 1.dp else 0.dp,
                color = if (highlighted) accent.copy(alpha = 0.7f) else Color.Transparent,
                shape = RoundedCornerShape(14.dp),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Menu,
                contentDescription = null,
                tint = if (highlighted) accent else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
            )
        }
    }
}

/** 虚拟实机操作指尖（半透明光点 + 按压扩散环）。 */
@Composable
internal fun DemoTouchCursor(
    xFraction: () -> Float,
    yFraction: () -> Float,
    alphaProvider: () -> Float,
    tapPulse: () -> Float,
    accent: Color,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val halfCursor = with(LocalDensity.current) { 14.dp.toPx() }

        Canvas(
            modifier = Modifier
                .size(28.dp)
                .offset {
                    IntOffset(
                        x = (xFraction() * maxW - halfCursor).roundToInt(),
                        y = (yFraction() * maxH - halfCursor).roundToInt(),
                    )
                }
                .graphicsLayer {
                    alpha = alphaProvider().coerceIn(0f, 1f)
                },
        ) {
            val pulse = tapPulse().coerceIn(0f, 1f)
            if (pulse > 0.01f) {
                drawCircle(
                    color = accent.copy(alpha = (1f - pulse) * 0.45f),
                    radius = size.minDimension * (0.45f + 0.65f * pulse),
                )
            }
            val pressScale = 1f - 0.16f * sin(pulse * PI).toFloat()
            drawCircle(
                color = Color.White.copy(alpha = 0.88f),
                radius = size.minDimension * 0.30f * pressScale,
            )
            drawCircle(
                color = accent.copy(alpha = 0.72f),
                radius = size.minDimension * 0.30f * pressScale,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

/**
 * 渲染与应用启动屏同源的前景图标（AdaptiveIconDrawable.foreground）；
 * 施加 1.26x 视觉缩放以对齐 Android 12–17 SplashScreen 图标视口比例，消除交接瞬间的大小跳变。
 */
@Composable
internal fun WhatsNewAppIcon(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { 96.dp.roundToPx() }
    val bitmap = remember(context, pixels) {
        runCatching {
            val info = context.applicationInfo
            val launchDrawable = runCatching {
                val component = context.packageManager
                    .getLaunchIntentForPackage(context.packageName)
                    ?.component
                if (component != null) context.packageManager.getActivityIcon(component) else null
            }.getOrNull()
            @Suppress("LocalContextGetResourceValueCall")
            val drawable = launchDrawable ?: if (info.icon != 0) context.getDrawable(info.icon) else null
            val foreground = (drawable as? AdaptiveIconDrawable)?.foreground
            (foreground ?: drawable)?.toBitmap(pixels, pixels)?.asImageBitmap()
        }.getOrNull()
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "iYango",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // 对齐 Android SplashScreen 自适应前景的 1.5x 安全区裁切倍率。
                        scaleX = 1.28f
                        scaleY = 1.28f
                    },
            )
        } else {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(LocalBrand.current.brandSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = "iYango",
                    tint = LocalBrand.current.accent,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}
