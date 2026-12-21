package com.gfs.iyango.feature.main.about

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.designsystem.theme.tabular
import com.gfs.iyango.core.designsystem.tokens.BasaltDarkColors
import com.gfs.iyango.core.designsystem.tokens.BasaltLightColors
import com.gfs.iyango.core.designsystem.tokens.BasaltTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val V221_SHOWCASE_SCENES = listOf(
    ShowcaseSceneMeta(title = "壁纸聚焦卡玻璃回归"),
    ShowcaseSceneMeta(title = "课表假调高对比校准"),
    ShowcaseSceneMeta(title = "壁纸明暗实时试玩"),
)

private val V221_SURFACE_MODES = listOf("深色壁纸", "浅色壁纸", "玄武岩碑")

/**
 * v2.2.1 实机操作「一镜到底」连续演示舞台（对齐 v1.6 范式）：
 * - 镜头 0 承接系统启动屏飞入的 App 图标落位微缩手机舞台，呈现首页聚焦卡与简报胶囊在自定义壁纸下回归通透液态玻璃；
 * - 镜头 1 连续变形至课表周视图与时间轴「假／调」语义标签 WCAG AA 高对比校准及中文标题字距归零；
 * - 镜头 2 为真实可交互试玩层，支持自由切换深色壁纸玻璃、浅色壁纸玻璃与无壁纸玄武岩主碑，并实时切换假调语义标签。
 */
@Composable
internal fun WhatsNewOneShotV221Stage(
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { V221_SHOWCASE_SCENES.size })
    val scope = rememberCoroutineScope()
    val brand = LocalBrand.current
    val haptics = rememberAppHaptics()

    var userInteracted by remember { mutableStateOf(false) }
    val isUserDragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) userInteracted = true
    }

    var glassRestored by remember { mutableStateOf(false) }
    var badgesCalibrated by remember { mutableStateOf(false) }
    // 0 = 深色壁纸, 1 = 浅色壁纸, 2 = 玄武岩碑
    var trialSurfaceMode by remember { mutableIntStateOf(0) }
    // false = 假（节假日）, true = 调（调休补课）
    var trialAdjustMode by remember { mutableStateOf(false) }

    val cursorX = remember { Animatable(0.50f) }
    val cursorY = remember { Animatable(0.50f) }
    val cursorAlpha = remember { Animatable(0f) }
    val cursorTapPulse = remember { Animatable(0f) }
    var stagePhoneHeightDp by remember { mutableFloatStateOf(540f) }

    fun yAtDp(dpFromTop: Float): Float =
        (dpFromTop / stagePhoneHeightDp.coerceAtLeast(320f)).coerceIn(0.06f, 0.94f)

    suspend fun tapAt(x: Float, y: Float, haptic: AppHaptic? = null) {
        cursorAlpha.animateTo(1f, tween(200))
        coroutineScopeMove(cursorX, cursorY, x, y, durationMs = 460)
        cursorTapPulse.animateTo(1f, tween(110))
        haptic?.let { haptics.perform(it) }
        delay(120)
        cursorTapPulse.animateTo(0f, tween(220))
    }

    LaunchedEffect(userInteracted) {
        if (userInteracted) {
            cursorAlpha.animateTo(0f, tween(180))
            return@LaunchedEffect
        }
        delay(900)

        // 镜头 0：点击聚焦卡将实心黑块还原为壁纸液态玻璃
        tapAt(0.50f, yAtDp(258f), AppHaptic.CONFIRM)
        glassRestored = true
        delay(950)

        // 镜头 1：切换周视图与时间轴「假」「调」标签至 Basalt 高对比语义色
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(1, animationSpec = tween(700, easing = ShowcaseEase))
        delay(340)
        tapAt(0.50f, yAtDp(214f), AppHaptic.SEGMENT_TICK)
        badgesCalibrated = true
        delay(950)

        // 镜头 2：依次试玩浅色壁纸玻璃、深色壁纸玻璃与假调标签切换
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(2, animationSpec = tween(700, easing = ShowcaseEase))
        delay(340)
        tapAt(0.50f, yAtDp(226f), AppHaptic.SEGMENT_TICK)
        trialSurfaceMode = 1
        delay(420)
        tapAt(0.20f, yAtDp(226f), AppHaptic.SEGMENT_TICK)
        trialSurfaceMode = 0
        delay(420)
        tapAt(0.50f, yAtDp(290f), AppHaptic.CONFIRM)
        trialAdjustMode = true
        delay(480)
        cursorAlpha.animateTo(0f, tween(280))
    }

    LaunchedEffect(pagerState.settledPage, isUserDragging) {
        if (!userInteracted || isUserDragging) return@LaunchedEffect
        val page = pagerState.settledPage
        delay(240)
        when (page) {
            0 -> {
                glassRestored = false
                delay(280)
                tapAt(0.50f, yAtDp(258f), AppHaptic.CONFIRM)
                glassRestored = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }

            1 -> {
                badgesCalibrated = false
                delay(280)
                tapAt(0.50f, yAtDp(214f), AppHaptic.SEGMENT_TICK)
                badgesCalibrated = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }

            2 -> cursorAlpha.animateTo(0f, tween(160))
        }
    }

    val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, V221_SHOWCASE_SCENES.lastIndex.toFloat())
    val accent by animateColorAsState(
        targetValue = brand.accent,
        animationSpec = tween(320, easing = ShowcaseEase),
        label = "v221StageAccent",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            val maxPhoneHeight = (maxHeight - 8.dp).coerceIn(320.dp, 596.dp)
            val maxPhoneWidth = (maxWidth - 28.dp).coerceIn(240.dp, 356.dp)
            val aspect = 0.575f
            val phoneWidth: Dp
            val phoneHeight: Dp
            if (maxPhoneWidth / maxPhoneHeight > aspect) {
                phoneHeight = maxPhoneHeight
                phoneWidth = phoneHeight * aspect
            } else {
                phoneWidth = maxPhoneWidth
                phoneHeight = phoneWidth / aspect
            }
            SideEffect { stagePhoneHeightDp = phoneHeight.value }

            Box(contentAlignment = Alignment.Center) {
                V221MiniPhoneStageFrame(
                    phoneWidth = phoneWidth,
                    phoneHeight = phoneHeight,
                    progress = continuousProgress,
                    accent = accent,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    glassRestored = glassRestored,
                    badgesCalibrated = badgesCalibrated,
                    trialSurfaceMode = trialSurfaceMode,
                    trialAdjustMode = trialAdjustMode,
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

                val scene2Focus = (1f - abs(continuousProgress - 2f)).coerceIn(0f, 1f)
                if (scene2Focus > 0.85f) {
                    Box(
                        modifier = Modifier
                            .size(width = phoneWidth, height = phoneHeight)
                            .clip(RoundedCornerShape(38.dp))
                            .padding(horizontal = 16.dp)
                            .padding(top = 48.dp, bottom = 22.dp),
                    ) {
                        V221Scene2InteractiveOverlay(
                            selectedMode = trialSurfaceMode,
                            onSelectMode = { idx ->
                                userInteracted = true
                                trialSurfaceMode = idx
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                            },
                            onToggleHoliday = {
                                userInteracted = true
                                trialAdjustMode = !trialAdjustMode
                                haptics.perform(AppHaptic.CONFIRM)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        val activeIndex = continuousProgress.roundToInt().coerceIn(0, V221_SHOWCASE_SCENES.lastIndex)
        val sceneMeta = V221_SHOWCASE_SCENES[activeIndex]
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

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
        ) {
            V221_SHOWCASE_SCENES.indices.forEach { index ->
                val selected = index == activeIndex
                val pillWidth by animateDpAsState(
                    targetValue = if (selected) 24.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "v221IndicatorWidth",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                    animationSpec = tween(220),
                    label = "v221IndicatorColor",
                )
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .width(pillWidth)
                        .clip(CircleShape)
                        .background(pillColor)
                        .semantics { contentDescription = V221_SHOWCASE_SCENES[index].title }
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
private fun V221MiniPhoneStageFrame(
    phoneWidth: Dp,
    phoneHeight: Dp,
    progress: Float,
    accent: Color,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    glassRestored: Boolean,
    badgesCalibrated: Boolean,
    trialSurfaceMode: Int,
    trialAdjustMode: Boolean,
    cursorX: () -> Float,
    cursorY: () -> Float,
    cursorAlpha: () -> Float,
    cursorTapPulse: () -> Float,
) {
    val basalt = BasaltTheme.colors
    val phoneShape = RoundedCornerShape(38.dp)
    val frameBg = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface

    val scene0Weight = (1f - progress).coerceIn(0f, 1f)
    val scene1Weight = (1f - abs(progress - 1f)).coerceIn(0f, 1f)
    val scene2Weight = (progress - 1f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier.size(width = phoneWidth, height = phoneHeight),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) }
                .clip(phoneShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            basalt.paper,
                            frameBg,
                            basalt.surfaceContainerLow,
                        ),
                    ),
                )
                .border(
                    width = 1.25.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            onSurface.copy(alpha = 0.24f),
                            onSurface.copy(alpha = 0.08f),
                            accent.copy(alpha = 0.24f),
                        ),
                    ),
                    shape = phoneShape,
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(phoneShape),
        ) {
            // 微缩状态栏与灵动挖孔
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .align(Alignment.TopCenter)
                    .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "21:14",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface.copy(alpha = 0.72f),
                )
                Box(
                    modifier = Modifier
                        .size(width = 46.dp, height = 13.dp)
                        .clip(CircleShape)
                        .background(onSurface.copy(alpha = 0.14f)),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(onSurface.copy(alpha = 0.55f)))
                    Box(Modifier.size(width = 14.dp, height = 6.dp).clip(CircleShape).background(onSurface.copy(alpha = 0.55f)))
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .padding(top = 48.dp, bottom = 22.dp),
            ) {
                if (scene0Weight > 0.005f) {
                    V221Scene0WallpaperHeroGlass(
                        glassRestored = glassRestored,
                        contentProgress = contentProgress,
                        iconAlpha = iconAlpha,
                        onIconBoundsChanged = onIconBoundsChanged,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = scene0Weight
                                val zoom = 1f + (1f - scene0Weight) * 0.14f
                                scaleX = zoom
                                scaleY = zoom
                                translationY = -(1f - scene0Weight) * 26.dp.toPx()
                            },
                    )
                }

                if (scene1Weight > 0.005f) {
                    val slideOffset = (1f - progress).coerceIn(-1f, 1f)
                    V221Scene1ScheduleBadges(
                        calibrated = badgesCalibrated,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = scene1Weight * contentProgress().coerceIn(0f, 1f)
                                translationX = slideOffset * 34.dp.toPx()
                                val scale = 0.94f + 0.06f * scene1Weight
                                scaleX = scale
                                scaleY = scale
                            },
                    )
                }

                if (scene2Weight > 0.005f) {
                    V221Scene2SurfacePlayground(
                        surfaceMode = trialSurfaceMode,
                        adjustMode = trialAdjustMode,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = scene2Weight * contentProgress().coerceIn(0f, 1f)
                                translationX = (1f - scene2Weight) * 34.dp.toPx()
                                val scale = 0.94f + 0.06f * scene2Weight
                                scaleX = scale
                                scaleY = scale
                            },
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .size(width = 76.dp, height = 4.dp)
                    .clip(CircleShape)
                    .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) * 0.32f }
                    .background(onSurface),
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
}

@Composable
private fun V221Scene0WallpaperHeroGlass(
    glassRestored: Boolean,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val basalt = BasaltTheme.colors
    val cardAlpha by animateFloatAsState(
        targetValue = if (glassRestored) 0.42f else 0.98f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "v221HeroGlassAlpha",
    )
    val rimAlpha by animateFloatAsState(
        targetValue = if (glassRestored) 0.36f else 0.12f,
        animationSpec = tween(260),
        label = "v221HeroRimAlpha",
    )
    val pillAlpha by animateFloatAsState(
        targetValue = if (glassRestored) 0.36f else 0.96f,
        animationSpec = tween(260),
        label = "v221BriefingAlpha",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .size(60.dp)
                .onGloballyPositioned { onIconBoundsChanged(it.boundsInWindow()) }
                .graphicsLayer { alpha = iconAlpha() },
            contentAlignment = Alignment.Center,
        ) {
            WhatsNewAppIcon(modifier = Modifier.fillMaxSize())
        }

        // 模拟极光壁纸底板，直觉展示从实心黑块到液态玻璃的折射透出
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF0A4B3C),
                            Color(0xFF177E58),
                            Color(0xFF16324F),
                            Color(0xFF5D3C27),
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(480f, 520f),
                    ),
                )
                .padding(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "今日课程",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF020408).copy(alpha = pillAlpha))
                            .border(0.75.dp, Color.White.copy(alpha = rimAlpha), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "今日简报",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF020408).copy(alpha = cardAlpha))
                        .border(1.dp, Color.White.copy(alpha = rimAlpha), RoundedCornerShape(20.dp))
                        .padding(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "下一门课程",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                            V221MiniEmblem(
                                emblemGrey = basalt.emblemGrey,
                                dialFill = Color.White,
                                detailInk = basalt.slabMid,
                            )
                        }
                        Text(
                            text = "单片机原理与应用",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "启智楼 405",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Text(
                                text = "10小时55分钟",
                                style = MaterialTheme.typography.titleLarge.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFF2F3F3))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "查看详情",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF161718),
                                )
                            }
                        }
                    }
                }

                // 下方微缩玻璃课程行呼应通透统一感
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF020408).copy(alpha = 0.42f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (glassRestored) "已同步壁纸液态玻璃" else "实心黑块遮挡壁纸",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                    Text(
                        text = if (glassRestored) "通透" else "实心",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (glassRestored) BasaltDarkColors.onSuccessContainer else BasaltDarkColors.onWarningContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun V221MiniEmblem(
    emblemGrey: Color,
    dialFill: Color,
    detailInk: Color,
) {
    Canvas(modifier = Modifier.size(width = 24.dp, height = 20.dp)) {
        drawRoundRect(
            color = emblemGrey,
            topLeft = Offset(size.width * 0.48f, size.height * 0.06f),
            size = Size(size.width * 0.44f, size.height * 0.88f),
            cornerRadius = CornerRadius(size.width * 0.22f, size.width * 0.22f),
        )
        val r = size.height * 0.36f
        val center = Offset(size.width * 0.36f, size.height * 0.56f)
        drawCircle(color = dialFill, radius = r, center = center)
        drawLine(
            color = detailInk,
            start = center,
            end = Offset(center.x + r * 0.45f, center.y - r * 0.38f),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun V221Scene1ScheduleBadges(
    calibrated: Boolean,
    modifier: Modifier = Modifier,
) {
    val basalt = BasaltTheme.colors
    val light = BasaltLightColors
    val offBg by animateColorAsState(
        targetValue = if (calibrated) light.successContainer else Color(0xFF16A34A).copy(alpha = 0.16f),
        animationSpec = tween(260),
        label = "v221OffBg",
    )
    val offInk by animateColorAsState(
        targetValue = if (calibrated) light.onSuccessContainer else Color(0xFF16A34A),
        animationSpec = tween(260),
        label = "v221OffInk",
    )
    val adjustBg by animateColorAsState(
        targetValue = if (calibrated) light.warningContainer else Color(0xFFD97706).copy(alpha = 0.16f),
        animationSpec = tween(260),
        label = "v221AdjustBg",
    )
    val adjustInk by animateColorAsState(
        targetValue = if (calibrated) light.onWarningContainer else Color(0xFFD97706),
        animationSpec = tween(260),
        label = "v221AdjustInk",
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = "周视图与时间轴",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = basalt.ink,
        )

        // 模拟白底课表表头对比，直观呈现假／调高对比校准
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White)
                .border(1.dp, light.hairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                V221MiniDayHeader(
                    weekday = "周四",
                    date = "10/1",
                    badgeText = "假",
                    badgeBg = offBg,
                    badgeInk = offInk,
                    ratioText = if (calibrated) "6.53:1" else "2.75:1",
                    passed = calibrated,
                )
                V221MiniDayHeader(
                    weekday = "周日",
                    date = "10/10",
                    badgeText = "调",
                    badgeBg = adjustBg,
                    badgeInk = adjustInk,
                    ratioText = if (calibrated) "6.80:1" else "2.68:1",
                    passed = calibrated,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (calibrated) light.successContainer else light.warningContainer)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "WCAG AA",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (calibrated) light.onSuccessContainer else light.onWarningContainer,
                )
                Text(
                    text = if (calibrated) "已达标 ≥ 4.5:1" else "低于 4.5:1",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = if (calibrated) light.onSuccessContainer else light.onWarningContainer,
                )
            }
        }

        // 中文标题字距归零预览卡
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(basalt.pebble)
                .border(1.dp, basalt.hairline, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "中文标题字距",
                    style = MaterialTheme.typography.labelMedium,
                    color = basalt.secondary,
                )
                Text(
                    text = if (calibrated) "0 sp" else "-0.4 sp",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = basalt.ink,
                )
            }
            Text(
                text = "单片机原理与应用",
                style = MaterialTheme.typography.titleMedium,
                letterSpacing = if (calibrated) 0.sp else (-0.4).sp,
                fontWeight = FontWeight.Bold,
                color = basalt.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun V221MiniDayHeader(
    weekday: String,
    date: String,
    badgeText: String,
    badgeBg: Color,
    badgeInk: Color,
    ratioText: String,
    passed: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = weekday,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = BasaltLightColors.ink,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = date,
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = BasaltLightColors.secondary,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeBg)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(
                    text = badgeText,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeInk,
                )
            }
        }
        Text(
            text = ratioText,
            style = MaterialTheme.typography.labelSmall.tabular(),
            fontWeight = FontWeight.Bold,
            color = if (passed) BasaltLightColors.success else BasaltLightColors.warning,
        )
    }
}

@Composable
private fun V221Scene2SurfacePlayground(
    surfaceMode: Int,
    adjustMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val basalt = BasaltTheme.colors
    val light = BasaltLightColors
    val dark = BasaltDarkColors

    val isLightGlass = surfaceMode == 1
    val isDarkGlass = surfaceMode == 0
    val previewBg = when (surfaceMode) {
        0 -> Brush.linearGradient(listOf(Color(0xFF0A4B3C), Color(0xFF16324F)))
        1 -> Brush.linearGradient(listOf(Color(0xFFCDE9E4), Color(0xFFE7EFF7)))
        else -> Brush.linearGradient(listOf(basalt.paper, basalt.surfaceContainerHigh))
    }
    val cardFill = when (surfaceMode) {
        0 -> Color(0xFF020408).copy(alpha = 0.44f)
        1 -> Color.White.copy(alpha = 0.56f)
        else -> dark.slabMid
    }
    val cardBorder = when (surfaceMode) {
        0 -> Color.White.copy(alpha = 0.34f)
        1 -> Color.White.copy(alpha = 0.85f)
        else -> dark.slabRim
    }
    val primaryInk = if (isLightGlass) light.ink else Color.White
    val secondaryInk = if (isLightGlass) light.secondary else Color.White.copy(alpha = 0.72f)
    val ctaFill = if (isLightGlass) light.basalt else Color(0xFFF2F3F3)
    val ctaInk = if (isLightGlass) light.onBasalt else light.ink

    val badgePalette = if (isLightGlass) light else dark
    val badgeBg = if (adjustMode) badgePalette.warningContainer else badgePalette.successContainer
    val badgeInk = if (adjustMode) badgePalette.onWarningContainer else badgePalette.onSuccessContainer
    val badgeChar = if (adjustMode) "调" else "假"
    val badgeTitle = if (adjustMode) "调休补课 6.80:1" else "法定节假 6.53:1"

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = "点击切换预览",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = basalt.ink,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(118.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(previewBg)
                .padding(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cardFill)
                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isDarkGlass) "深色壁纸玻璃" else if (isLightGlass) "浅色壁纸玻璃" else "无壁纸玄武岩",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryInk,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeBg)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = badgeChar,
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeInk,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "单片机原理与应用",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = primaryInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ctaFill)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "详情",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ctaInk,
                            )
                        }
                    }
                    Text(
                        text = badgeTitle,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = secondaryInk,
                    )
                }
            }
        }

        // 三模式切换胶囊
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            V221_SURFACE_MODES.forEachIndexed { index, label ->
                val selected = index == surfaceMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(if (selected) basalt.basalt else basalt.chip)
                        .border(1.dp, if (selected) basalt.basalt else basalt.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) basalt.onBasalt else basalt.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 底部切换假／调标签试玩按钮
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CircleShape)
                .background(basalt.basalt),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (adjustMode) "切换为「假」标签" else "切换为「调」标签",
                style = MaterialTheme.typography.labelLarge,
                color = basalt.onBasalt,
            )
        }
    }
}

@Composable
private fun V221Scene2InteractiveOverlay(
    selectedMode: Int,
    onSelectMode: (Int) -> Unit,
    onToggleHoliday: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.height(118.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            V221_SURFACE_MODES.forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = if (index == selectedMode) "已选 $label" else "选择 $label"
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelectMode(index) },
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CircleShape)
                .semantics { contentDescription = "试玩假调标签" }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onToggleHoliday() },
        )
    }
}
