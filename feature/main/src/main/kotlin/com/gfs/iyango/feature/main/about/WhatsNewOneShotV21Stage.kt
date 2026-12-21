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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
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
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val V21_SHOWCASE_SCENES = listOf(
    ShowcaseSceneMeta(title = "多镜像自动接力下载"),
    ShowcaseSceneMeta(title = "后台进度与直装通知"),
    ShowcaseSceneMeta(title = "全屏沉浸式更新流"),
)

private val V21_MIRRORS = listOf("直连", "镜像 1", "镜像 2")

/**
 * v2.1 实机操作「一镜到底」连续演示舞台（对齐 v1.6 范式）：
 * - 镜头 0 承接系统启动屏飞入的 App 图标落位微缩手机舞台，演示多镜像自动故障切换与旧包清理；
 * - 镜头 1 连续变形至通知栏后台进度与下载完成直装兜底通知；
 * - 镜头 2 为真实可交互全屏更新流试玩，支持点选下载源并实时切换更新阶段。
 */
@Composable
internal fun WhatsNewOneShotV21Stage(
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { V21_SHOWCASE_SCENES.size })
    val scope = rememberCoroutineScope()
    val brand = LocalBrand.current
    val haptics = rememberAppHaptics()

    var userInteracted by remember { mutableStateOf(false) }
    val isUserDragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) userInteracted = true
    }

    var mirrorFailedOver by remember { mutableStateOf(false) }
    var notifCompleted by remember { mutableStateOf(false) }
    var trialMirrorIndex by remember { mutableIntStateOf(1) }
    // 0 = 立即更新, 1 = 下载中, 2 = 立即安装
    var trialStage by remember { mutableIntStateOf(0) }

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

        // 镜头 0：主源超时自动切镜像 1 接力下载
        tapAt(0.50f, yAtDp(246f), AppHaptic.SEGMENT_TICK)
        mirrorFailedOver = true
        delay(950)

        // 镜头 1：后台进度条演进至下载完成直装通知
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(1, animationSpec = tween(700, easing = ShowcaseEase))
        delay(340)
        tapAt(0.50f, yAtDp(192f), AppHaptic.CONFIRM)
        notifCompleted = true
        delay(950)

        // 镜头 2：全屏更新流试玩
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(2, animationSpec = tween(700, easing = ShowcaseEase))
        delay(340)
        tapAt(0.80f, yAtDp(224f), AppHaptic.SEGMENT_TICK)
        trialMirrorIndex = 2
        delay(420)
        tapAt(0.50f, yAtDp(286f), AppHaptic.CONFIRM)
        trialStage = 1
        delay(560)
        trialStage = 2
        delay(420)
        cursorAlpha.animateTo(0f, tween(280))
    }

    LaunchedEffect(pagerState.settledPage, isUserDragging) {
        if (!userInteracted || isUserDragging) return@LaunchedEffect
        val page = pagerState.settledPage
        delay(240)
        when (page) {
            0 -> {
                mirrorFailedOver = false
                delay(280)
                tapAt(0.50f, yAtDp(246f), AppHaptic.SEGMENT_TICK)
                mirrorFailedOver = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }

            1 -> {
                notifCompleted = false
                delay(280)
                tapAt(0.50f, yAtDp(192f), AppHaptic.CONFIRM)
                notifCompleted = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }

            2 -> cursorAlpha.animateTo(0f, tween(160))
        }
    }

    val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, V21_SHOWCASE_SCENES.lastIndex.toFloat())
    val accent by animateColorAsState(
        targetValue = brand.accent,
        animationSpec = tween(320, easing = ShowcaseEase),
        label = "v21StageAccent",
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
                V21MiniPhoneStageFrame(
                    phoneWidth = phoneWidth,
                    phoneHeight = phoneHeight,
                    progress = continuousProgress,
                    accent = accent,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    mirrorFailedOver = mirrorFailedOver,
                    notifCompleted = notifCompleted,
                    trialMirrorIndex = trialMirrorIndex,
                    trialStage = trialStage,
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
                        V21Scene2InteractiveOverlay(
                            selectedMirror = trialMirrorIndex,
                            onSelectMirror = { idx ->
                                userInteracted = true
                                trialMirrorIndex = idx
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                            },
                            onAdvanceStage = {
                                userInteracted = true
                                trialStage = (trialStage + 1) % 3
                                haptics.perform(AppHaptic.CONFIRM)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        val activeIndex = continuousProgress.roundToInt().coerceIn(0, V21_SHOWCASE_SCENES.lastIndex)
        val sceneMeta = V21_SHOWCASE_SCENES[activeIndex]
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
            V21_SHOWCASE_SCENES.indices.forEach { index ->
                val selected = index == activeIndex
                val pillWidth by animateDpAsState(
                    targetValue = if (selected) 24.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "v21IndicatorWidth",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                    animationSpec = tween(220),
                    label = "v21IndicatorColor",
                )
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .width(pillWidth)
                        .clip(CircleShape)
                        .background(pillColor)
                        .semantics { contentDescription = V21_SHOWCASE_SCENES[index].title }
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
private fun V21MiniPhoneStageFrame(
    phoneWidth: Dp,
    phoneHeight: Dp,
    progress: Float,
    accent: Color,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    mirrorFailedOver: Boolean,
    notifCompleted: Boolean,
    trialMirrorIndex: Int,
    trialStage: Int,
    cursorX: () -> Float,
    cursorY: () -> Float,
    cursorAlpha: () -> Float,
    cursorTapPulse: () -> Float,
) {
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
                .background(
                    Brush.verticalGradient(
                        listOf(
                            scheme.surfaceContainerLowest,
                            accent.copy(alpha = 0.08f),
                            scheme.surfaceContainerLow,
                        ),
                    ),
                )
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
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.CenterStart),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(width = 58.dp, height = 16.dp)
                    .clip(CircleShape)
                    .background(scheme.onSurface.copy(alpha = 0.88f)),
            )
            Text(
                text = "v2.1",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = accent,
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
                V21Scene0MirrorFailover(
                    accent = accent,
                    failedOver = mirrorFailedOver,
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
                V21Scene1BackgroundNotification(
                    accent = accent,
                    completed = notifCompleted,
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
                V21Scene2FullScreenUpdate(
                    accent = accent,
                    selectedMirror = trialMirrorIndex,
                    stage = trialStage,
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
                .background(scheme.onSurface.copy(alpha = 0.28f))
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
private fun V21Scene0MirrorFailover(
    accent: Color,
    failedOver: Boolean,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val barFraction by animateFloatAsState(
        targetValue = if (failedOver) 1f else 0.34f,
        animationSpec = tween(420, easing = ShowcaseEase),
        label = "v21FailoverBar",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(14.dp))
        WhatsNewAppIcon(
            modifier = Modifier
                .size(64.dp)
                .onGloballyPositioned { onIconBoundsChanged(it.boundsInWindow()) }
                .graphicsLayer { alpha = iconAlpha() },
        )
        Spacer(Modifier.height(14.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = contentProgress().coerceIn(0f, 1f) },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                V21MirrorBadge("直连", selected = !failedOver, accent = accent, modifier = Modifier.weight(1f))
                V21MirrorBadge("镜像 1", selected = failedOver, accent = accent, modifier = Modifier.weight(1f))
                V21MirrorBadge("镜像 2", selected = false, accent = accent, modifier = Modifier.weight(1f))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surfaceContainer)
                    .border(
                        width = 1.dp,
                        color = if (failedOver) accent.copy(alpha = 0.55f) else scheme.outlineVariant.copy(alpha = 0.3f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (failedOver) "已切换镜像 1" else "主源连接超时",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (failedOver) accent else scheme.onSurface,
                    )
                    Text(
                        text = if (failedOver) "100%" else "34%",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHigh),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(barFraction)
                            .clip(CircleShape)
                            .background(accent),
                    )
                }
                Text(
                    text = if (failedOver) "SHA-256 校验通过" else "断点续传准备中",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "过期安装包缓存",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = if (failedOver) "已自动清理" else "启动自动检测",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
        }
    }
}

@Composable
private fun V21Scene1BackgroundNotification(
    accent: Color,
    completed: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val barFraction by animateFloatAsState(
        targetValue = if (completed) 1f else 0.64f,
        animationSpec = tween(420, easing = ShowcaseEase),
        label = "v21NotifBar",
    )
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "系统通知栏",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = if (completed) accent.copy(alpha = 0.65f) else scheme.outlineVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(18.dp),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (completed) "iYango v2.1 已就绪" else "正在下载 iYango v2.1",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (completed) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                text = if (completed) "点击安装更新" else "64%  5.2 MB / 8.1 MB",
                style = MaterialTheme.typography.labelSmall,
                color = if (completed) accent else scheme.onSurfaceVariant,
            )
            if (!completed) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHigh),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(barFraction)
                            .clip(CircleShape)
                            .background(accent),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = if (completed) "查看详情" else "取消",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
        }
    }
}

@Composable
private fun V21Scene2FullScreenUpdate(
    accent: Color,
    selectedMirror: Int,
    stage: Int,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(4.dp))

        // 标题行（高 28dp）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "发现新版本 v2.1",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = V21_MIRRORS[selectedMirror.coerceIn(0, V21_MIRRORS.lastIndex)],
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }

        // 精简更新日志卡（高 96dp）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surfaceContainer)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "优化",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Text(
                text = "- 多镜像自动故障切换与续传",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "- 后台通知栏进度与直装兜底",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 镜像速切行（高 32dp，与交互叠层像素对齐）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            V21_MIRRORS.forEachIndexed { index, label ->
                V21MirrorBadge(
                    label = label,
                    selected = index == selectedMirror,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 主操作按钮（高 44dp，与交互叠层像素对齐）
        val btnBg by animateColorAsState(
            targetValue = if (stage == 1) accent.copy(alpha = 0.2f) else accent,
            animationSpec = tween(220),
            label = "v21TrialBtnBg",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(btnBg),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (stage == 1) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp),
                    )
                } else if (stage == 2) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = when (stage) {
                        1 -> "下载中 68%"
                        2 -> "立即安装"
                        else -> "立即更新"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (stage == 1) accent else scheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun V21Scene2InteractiveOverlay(
    selectedMirror: Int,
    onSelectMirror: (Int) -> Unit,
    onAdvanceStage: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Spacer(Modifier.height(28.dp))
        Spacer(Modifier.height(96.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            V21_MIRRORS.forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .semantics {
                            contentDescription = if (index == selectedMirror) "已选 $label" else "选择 $label"
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelectMirror(index) },
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .semantics { contentDescription = "试玩更新动作" }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onAdvanceStage() },
        )
    }
}

@Composable
private fun V21MirrorBadge(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.2f) else scheme.surfaceContainerHigh,
        animationSpec = tween(180),
        label = "v21MirrorBg",
    )
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (selected) accent else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
