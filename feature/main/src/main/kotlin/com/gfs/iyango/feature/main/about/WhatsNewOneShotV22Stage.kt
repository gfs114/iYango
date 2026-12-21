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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.HorizontalDivider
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
import com.gfs.iyango.core.designsystem.tokens.BasaltRadii
import com.gfs.iyango.core.designsystem.tokens.BasaltTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val V22_SHOWCASE_SCENES = listOf(
    ShowcaseSceneMeta(title = "玄武岩界面语言"),
    ShowcaseSceneMeta(title = "精密数字与高对比"),
    ShowcaseSceneMeta(title = "实时材质与触感试玩"),
)

private val V22_MATERIALS = listOf("玄武岩", "珍珠玻璃", "地平暗夜")

/**
 * v2.2 实机操作「一镜到底」连续演示舞台（对齐 v1.6 范式）：
 * - 镜头 0 承接系统启动屏飞入的 App 图标落位微缩手机舞台，呈现 Basalt Period 玄武岩主碑与暖琥珀渐细进度光弧；
 * - 镜头 1 连续变形至细线分区标题、等宽精密数字与 WCAG AA 高对比校准胶囊；
 * - 镜头 2 为真实可交互材质与在课状态试玩，支持实时切换三种融合材质并触发状态步进与语义触感。
 */
@Composable
internal fun WhatsNewOneShotV22Stage(
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { V22_SHOWCASE_SCENES.size })
    val scope = rememberCoroutineScope()
    val brand = LocalBrand.current
    val haptics = rememberAppHaptics()

    var userInteracted by remember { mutableStateOf(false) }
    val isUserDragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) userInteracted = true
    }

    var slabInClass by remember { mutableStateOf(false) }
    var contrastCalibrated by remember { mutableStateOf(false) }
    // 0 = 玄武岩, 1 = 珍珠玻璃, 2 = 地平暗夜
    var trialMaterialIndex by remember { mutableIntStateOf(0) }
    // 0 = 即将上课, 1 = 正在上课, 2 = 今日已完结
    var trialStatusIndex by remember { mutableIntStateOf(0) }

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

        // 镜头 0：点击玄武岩主碑切换至正在上课 + 暖琥珀光轨
        tapAt(0.50f, yAtDp(256f), AppHaptic.CONFIRM)
        slabInClass = true
        delay(950)

        // 镜头 1：切换至高对比等宽数字与细线标题
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(1, animationSpec = tween(700, easing = ShowcaseEase))
        delay(340)
        tapAt(0.50f, yAtDp(210f), AppHaptic.SEGMENT_TICK)
        contrastCalibrated = true
        delay(950)

        // 镜头 2：材质切换 + 课表状态试玩
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(2, animationSpec = tween(700, easing = ShowcaseEase))
        delay(340)
        tapAt(0.50f, yAtDp(226f), AppHaptic.SEGMENT_TICK)
        trialMaterialIndex = 1
        delay(420)
        tapAt(0.80f, yAtDp(226f), AppHaptic.SEGMENT_TICK)
        trialMaterialIndex = 2
        delay(420)
        tapAt(0.50f, yAtDp(290f), AppHaptic.CONFIRM)
        trialStatusIndex = 1
        delay(480)
        cursorAlpha.animateTo(0f, tween(280))
    }

    LaunchedEffect(pagerState.settledPage, isUserDragging) {
        if (!userInteracted || isUserDragging) return@LaunchedEffect
        val page = pagerState.settledPage
        delay(240)
        when (page) {
            0 -> {
                slabInClass = false
                delay(280)
                tapAt(0.50f, yAtDp(256f), AppHaptic.CONFIRM)
                slabInClass = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }

            1 -> {
                contrastCalibrated = false
                delay(280)
                tapAt(0.50f, yAtDp(210f), AppHaptic.SEGMENT_TICK)
                contrastCalibrated = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }

            2 -> cursorAlpha.animateTo(0f, tween(160))
        }
    }

    val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, V22_SHOWCASE_SCENES.lastIndex.toFloat())
    val accent by animateColorAsState(
        targetValue = brand.accent,
        animationSpec = tween(320, easing = ShowcaseEase),
        label = "v22StageAccent",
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
                V22MiniPhoneStageFrame(
                    phoneWidth = phoneWidth,
                    phoneHeight = phoneHeight,
                    progress = continuousProgress,
                    accent = accent,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    slabInClass = slabInClass,
                    contrastCalibrated = contrastCalibrated,
                    trialMaterialIndex = trialMaterialIndex,
                    trialStatusIndex = trialStatusIndex,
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
                        V22Scene2InteractiveOverlay(
                            selectedMaterial = trialMaterialIndex,
                            onSelectMaterial = { idx ->
                                userInteracted = true
                                trialMaterialIndex = idx
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                            },
                            onAdvanceStatus = {
                                userInteracted = true
                                trialStatusIndex = (trialStatusIndex + 1) % 3
                                haptics.perform(AppHaptic.CONFIRM)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        val activeIndex = continuousProgress.roundToInt().coerceIn(0, V22_SHOWCASE_SCENES.lastIndex)
        val sceneMeta = V22_SHOWCASE_SCENES[activeIndex]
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
            V22_SHOWCASE_SCENES.indices.forEach { index ->
                val selected = index == activeIndex
                val pillWidth by animateDpAsState(
                    targetValue = if (selected) 24.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "v22IndicatorWidth",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                    animationSpec = tween(220),
                    label = "v22IndicatorColor",
                )
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .width(pillWidth)
                        .clip(CircleShape)
                        .background(pillColor)
                        .semantics { contentDescription = V22_SHOWCASE_SCENES[index].title }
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
private fun V22MiniPhoneStageFrame(
    phoneWidth: Dp,
    phoneHeight: Dp,
    progress: Float,
    accent: Color,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    slabInClass: Boolean,
    contrastCalibrated: Boolean,
    trialMaterialIndex: Int,
    trialStatusIndex: Int,
    cursorX: () -> Float,
    cursorY: () -> Float,
    cursorAlpha: () -> Float,
    cursorTapPulse: () -> Float,
) {
    val basalt = BasaltTheme.colors
    val scheme = MaterialTheme.colorScheme
    val shellShape = RoundedCornerShape(38.dp)

    Box(
        modifier = Modifier
            .size(width = phoneWidth, height = phoneHeight)
            .clip(shellShape),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) }
                .background(basalt.paper)
                .border(
                    width = 1.5.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            scheme.onSurface.copy(alpha = 0.24f),
                            scheme.onSurface.copy(alpha = 0.08f),
                        ),
                    ),
                    shape = shellShape,
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, start = 20.dp, end = 20.dp)
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
        ) {
            Text(
                text = "09:41",
                style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 10.sp),
                fontWeight = FontWeight.SemiBold,
                color = basalt.ink.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.CenterStart),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(width = 58.dp, height = 16.dp)
                    .clip(CircleShape)
                    .background(basalt.ink.copy(alpha = 0.88f)),
            )
            Text(
                text = "v2.2",
                style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 9.sp),
                color = basalt.ink,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(top = 48.dp, bottom = 22.dp),
        ) {
            val w0 = (1f - progress).coerceIn(0f, 1f)
            if (w0 > 0.01f) {
                V22Scene0BasaltSlab(
                    inClass = slabInClass,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = w0
                            scaleX = 1f + (1f - w0) * 0.08f
                            scaleY = 1f + (1f - w0) * 0.08f
                            translationX = -progress * 28.dp.toPx()
                        },
                )
            }

            val w1 = (1f - abs(progress - 1f)).coerceIn(0f, 1f)
            if (w1 > 0.01f) {
                V22Scene1PrecisionAndContrast(
                    calibrated = contrastCalibrated,
                    accent = accent,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = w1 * contentProgress().coerceIn(0f, 1f)
                            translationX = (1f - progress) * 28.dp.toPx()
                        },
                )
            }

            val w2 = (progress - 1f).coerceIn(0f, 1f)
            if (w2 > 0.01f) {
                V22Scene2MaterialPlayground(
                    selectedMaterial = trialMaterialIndex,
                    statusIndex = trialStatusIndex,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = w2 * contentProgress().coerceIn(0f, 1f)
                            translationX = (2f - progress) * 28.dp.toPx()
                        },
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
                .width(74.dp)
                .height(3.5.dp)
                .clip(CircleShape)
                .background(basalt.ink.copy(alpha = 0.28f))
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
        )

        DemoTouchCursor(
            xFraction = cursorX,
            yFraction = cursorY,
            alphaProvider = cursorAlpha,
            tapPulse = cursorTapPulse,
            accent = accent,
        )
    }
}

@Composable
private fun V22Scene0BasaltSlab(
    inClass: Boolean,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val basalt = BasaltTheme.colors
    val progressFraction by animateFloatAsState(
        targetValue = if (inClass) 0.64f else 0.12f,
        animationSpec = tween(420, easing = ShowcaseEase),
        label = "v22SlabProgress",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(10.dp))
        WhatsNewAppIcon(
            modifier = Modifier
                .size(60.dp)
                .onGloballyPositioned { onIconBoundsChanged(it.boundsInWindow()) }
                .graphicsLayer { alpha = iconAlpha() },
        )
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 微缩 Basalt Slab 34dp 主碑
            val slabShape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(slabShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(basalt.slabTop, basalt.slabMid, basalt.slabLow),
                            start = Offset(Float.POSITIVE_INFINITY, 0f),
                            end = Offset(0f, Float.POSITIVE_INFINITY),
                        ),
                    )
                    .border(1.dp, basalt.slabRim, slabShape)
                    .padding(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (inClass) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(basalt.liveDot),
                                )
                            }
                            Text(
                                text = if (inClass) "正在上课" else "即将上课",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f),
                            )
                        }
                        V22MiniEmblem(emblemGrey = basalt.emblemGrey, detailInk = basalt.slabMid)
                    }
                    Text(
                        text = "数据结构与算法",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (inClass) "24:18" else "08:30",
                            style = MaterialTheme.typography.headlineSmall.tabular(),
                            color = if (inClass) basalt.horizonCountdown else Color.White,
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(basalt.ctaOnSlabFill)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "查看详情",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = basalt.ctaOnSlabInk,
                            )
                        }
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                    ) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.16f),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                        val fillW = size.width * progressFraction
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                listOf(basalt.sliverAmber, basalt.sliverWhite, basalt.sliverBlue),
                                endX = fillW.coerceAtLeast(1f),
                            ),
                            size = Size(fillW, size.height),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                    }
                }
            }

            // 下方 22dp 鹅卵石课程行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(basalt.pebble)
                    .border(1.dp, basalt.hairline, RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "10:20",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = basalt.ink,
                )
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 18.dp)
                        .clip(CircleShape)
                        .background(basalt.ink),
                )
                Text(
                    text = "计算机组成原理",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = basalt.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun V22MiniEmblem(
    emblemGrey: Color,
    detailInk: Color,
) {
    Canvas(modifier = Modifier.size(width = 24.dp, height = 22.dp)) {
        drawRoundRect(
            color = emblemGrey,
            topLeft = Offset(size.width * 0.48f, size.height * 0.08f),
            size = Size(size.width * 0.44f, size.height * 0.84f),
            cornerRadius = CornerRadius(size.width * 0.22f, size.width * 0.22f),
        )
        val r = size.height * 0.35f
        val center = Offset(size.width * 0.36f, size.height * 0.56f)
        drawCircle(color = Color.White, radius = r, center = center)
        drawLine(
            color = detailInk,
            start = center,
            end = Offset(center.x + r * 0.45f, center.y - r * 0.36f),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun V22Scene1PrecisionAndContrast(
    calibrated: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val basalt = BasaltTheme.colors
    val brand = LocalBrand.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "成绩统计",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = basalt.ink,
            )
            HorizontalDivider(thickness = 1.dp, color = basalt.outline)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(basalt.pebble)
                .border(1.dp, basalt.hairline, RoundedCornerShape(22.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                V22MetricSlot("加权平均", if (calibrated) "91.40" else "89.20")
                V22MetricSlot("平均绩点", if (calibrated) "3.88" else "3.64")
                V22MetricSlot("统计学分", "28.5")
            }
            HorizontalDivider(thickness = 1.dp, color = basalt.hairline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (calibrated) "WCAG AA 已达标" else "浅底对比度校准",
                    style = MaterialTheme.typography.labelSmall,
                    color = basalt.secondary,
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (calibrated) basalt.successContainer else brand.brandSoft)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (calibrated) "≥ 4.5:1" else "校准中",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = if (calibrated) basalt.onSuccessContainer else brand.onBrandSoft,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(basalt.pebble)
                .border(1.dp, basalt.hairline, RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "顶栏与标题缩放",
                style = MaterialTheme.typography.labelMedium,
                color = basalt.ink,
            )
            Text(
                text = if (calibrated) "完整继承" else "检测中",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (calibrated) accent else basalt.secondary,
            )
        }
    }
}

@Composable
private fun V22MetricSlot(label: String, value: String) {
    val basalt = BasaltTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = basalt.secondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabular(),
            fontWeight = FontWeight.Bold,
            color = basalt.ink,
        )
    }
}

@Composable
private fun V22Scene2MaterialPlayground(
    selectedMaterial: Int,
    statusIndex: Int,
    modifier: Modifier = Modifier,
) {
    val basalt = BasaltTheme.colors
    val cardBg by animateColorAsState(
        targetValue = when (selectedMaterial) {
            0 -> BasaltLightColors.pebble
            1 -> Color(0xFFE6ECEC)
            else -> BasaltDarkColors.horizonSurface
        },
        animationSpec = tween(260),
        label = "v22TrialBg",
    )
    val cardInk by animateColorAsState(
        targetValue = if (selectedMaterial == 2) Color.White else BasaltLightColors.ink,
        animationSpec = tween(260),
        label = "v22TrialInk",
    )
    val cardBorder by animateColorAsState(
        targetValue = when (selectedMaterial) {
            0 -> BasaltLightColors.hairline
            1 -> Color.White.copy(alpha = 0.85f)
            else -> BasaltDarkColors.horizonRim
        },
        animationSpec = tween(260),
        label = "v22TrialBorder",
    )
    val statusText = when (statusIndex) {
        0 -> "即将上课 12:00"
        1 -> "正在上课 剩 24 分"
        else -> "今日课程已完结"
    }
    val actionText = when (statusIndex) {
        0 -> "开始上课"
        1 -> "结束课程"
        else -> "重新演练"
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = "点击材质与按钮试玩",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = basalt.secondary,
            modifier = Modifier.height(24.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
                .clip(RoundedCornerShape(BasaltRadii.card))
                .background(cardBg)
                .border(1.dp, cardBorder, RoundedCornerShape(BasaltRadii.card))
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = V22_MATERIALS[selectedMaterial],
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = cardInk,
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (statusIndex == 1) basalt.liveDot else cardInk.copy(alpha = 0.35f)),
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold,
                color = cardInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(cardInk.copy(alpha = 0.14f)),
            ) {
                val frac = when (statusIndex) {
                    0 -> 0.25f
                    1 -> 0.68f
                    else -> 1f
                }
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(frac)
                        .clip(CircleShape)
                        .background(
                            if (selectedMaterial == 2) basalt.horizonCountdown else cardInk,
                        ),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            V22_MATERIALS.forEachIndexed { index, label ->
                val active = index == selectedMaterial
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(if (active) basalt.basalt else basalt.chip)
                        .border(
                            width = 1.dp,
                            color = if (active) Color.Transparent else basalt.outline,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) basalt.onBasalt else basalt.ink,
                        maxLines = 1,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CircleShape)
                .background(basalt.basalt),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = actionText,
                style = MaterialTheme.typography.labelLarge,
                color = basalt.onBasalt,
            )
        }
    }
}

@Composable
private fun V22Scene2InteractiveOverlay(
    selectedMaterial: Int,
    onSelectMaterial: (Int) -> Unit,
    onAdvanceStatus: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.height(100.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            V22_MATERIALS.forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = if (index == selectedMaterial) "已选 $label" else "选择 $label"
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelectMaterial(index) },
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CircleShape)
                .semantics { contentDescription = "试玩状态切换" }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onAdvanceStatus() },
        )
    }
}
