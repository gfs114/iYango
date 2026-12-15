package com.gfs.iyango.feature.main.settings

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidButton
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.LocalMotionEnabled
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.domain.QuickTileKind
import com.gfs.iyango.feature.main.about.DemoTouchCursor
import com.gfs.iyango.feature.main.about.ShowcaseEase
import com.gfs.iyango.feature.main.about.WhatsNewAppIcon
import com.gfs.iyango.feature.main.about.coroutineScopeMove
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class QuickTileDemoSpec(
    val tileTitle: String,
    val tileLiveCaption: String?,
    val icon: ImageVector,
    val sceneTitles: List<String>,
)

private fun QuickTileKind.demoSpec(): QuickTileDemoSpec = when (this) {
    QuickTileKind.NEXT_CLASS -> QuickTileDemoSpec(
        tileTitle = "下节课",
        tileLiveCaption = "高等数学",
        icon = Icons.Filled.DateRange,
        sceneTitles = listOf(
            "下拉展开控制中心",
            "编辑并拖入「下节课」",
            "轻触磁贴直达课表",
        ),
    )

    QuickTileKind.AI_ASSISTANT -> QuickTileDemoSpec(
        tileTitle = "AI 助理",
        tileLiveCaption = null,
        icon = Icons.Filled.Star,
        sceneTitles = listOf(
            "下拉展开控制中心",
            "编辑并拖入「AI 助理」",
            "轻触磁贴直达 AI",
        ),
    )
}

/**
 * 下拉快捷磁贴实机一镜到底演示页（对齐更新动画舞台范式）：
 * - 单一微缩手机机身 + 3 个连续镜头无剪辑变形；
 * - 虚拟指尖完整演示「下拉控制中心 → 拖入磁贴 → 轻触直达」；
 * - 镜头 2 支持用户直接点击微缩磁贴与结果页进行真实交互试玩。
 */
@Composable
fun QuickTileShowcaseScreen(
    kind: QuickTileKind,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        QuickTileOneShotStage(
            kind = kind,
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 640.dp)
                .statusBarsPadding()
                .padding(top = 14.dp, bottom = 6.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Box(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                LiquidButton(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp),
                ) {
                    Text(
                        text = "完成",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickTileOneShotStage(
    kind: QuickTileKind,
    modifier: Modifier = Modifier,
) {
    val spec = remember(kind) { kind.demoSpec() }
    val brand = LocalBrand.current
    val haptics = rememberAppHaptics()
    val motionEnabled = LocalMotionEnabled.current
    val scope = rememberCoroutineScope()

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { spec.sceneTitles.size })
    val isUserDragging by pagerState.interactionSource.collectIsDraggedAsState()
    var userInteracted by remember { mutableStateOf(false) }
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) userInteracted = true
    }

    val shadeProgress = remember { Animatable(if (motionEnabled) 0f else 1f) }
    var editHighlighted by remember { mutableStateOf(false) }

    val tileDragProgress = remember { Animatable(0f) }
    var tileAdded by remember { mutableStateOf(!motionEnabled) }

    var tileOpened by remember { mutableStateOf(false) }

    val cursorX = remember { Animatable(0.55f) }
    val cursorY = remember { Animatable(0.10f) }
    val cursorAlpha = remember { Animatable(0f) }
    val cursorTapPulse = remember { Animatable(0f) }

    var stagePhoneHeightDp by remember { mutableFloatStateOf(460f) }
    fun yAtDp(dpFromTop: Float): Float = (dpFromTop / stagePhoneHeightDp.coerceAtLeast(320f)).coerceIn(0.06f, 0.94f)

    suspend fun moveCursorTo(x: Float, y: Float, durationMs: Int = 400) {
        coroutineScopeMove(cursorX, cursorY, x, y, durationMs)
    }

    suspend fun tapCursor() {
        cursorTapPulse.snapTo(0f)
        cursorTapPulse.animateTo(1f, tween(340))
        cursorTapPulse.snapTo(0f)
    }

    suspend fun playScene0Demo(initialDelayMs: Long = 320L) {
        if (!motionEnabled) {
            shadeProgress.snapTo(1f)
            editHighlighted = true
            cursorAlpha.snapTo(0f)
            return
        }
        shadeProgress.snapTo(0f)
        editHighlighted = false
        cursorAlpha.snapTo(0f)
        delay(initialDelayMs)

        cursorX.snapTo(0.54f)
        cursorY.snapTo(0.09f)
        cursorAlpha.animateTo(1f, tween(180))
        coroutineScope {
            launch { cursorY.animateTo(0.54f, tween(560, easing = ShowcaseEase)) }
            launch { shadeProgress.animateTo(1f, tween(560, easing = ShowcaseEase)) }
        }
        haptics.perform(AppHaptic.SEGMENT_TICK)
        delay(280)

        val editBtnY = yAtDp(217f)
        moveCursorTo(0.80f, editBtnY, durationMs = 340)
        tapCursor()
        editHighlighted = true
        haptics.perform(AppHaptic.TOGGLE_ON)
        delay(680)
        cursorAlpha.animateTo(0f, tween(200))
    }

    suspend fun playScene1Demo() {
        if (!motionEnabled) {
            tileDragProgress.snapTo(0f)
            tileAdded = true
            cursorAlpha.snapTo(0f)
            return
        }
        tileDragProgress.snapTo(0f)
        tileAdded = false
        cursorAlpha.snapTo(0f)
        delay(260)

        val trayY = yAtDp(248f)
        val slotY = yAtDp(167f)
        cursorX.snapTo(0.32f)
        cursorY.snapTo((trayY + 0.08f).coerceAtMost(0.84f))
        cursorAlpha.animateTo(1f, tween(180))

        moveCursorTo(0.30f, trayY, durationMs = 280)
        tapCursor()
        haptics.perform(AppHaptic.DRAG_START)

        coroutineScope {
            launch { cursorX.animateTo(0.70f, tween(640, easing = ShowcaseEase)) }
            launch { cursorY.animateTo(slotY, tween(640, easing = ShowcaseEase)) }
            launch { tileDragProgress.animateTo(1f, tween(640, easing = ShowcaseEase)) }
        }
        tileAdded = true
        tileDragProgress.snapTo(0f)
        haptics.perform(AppHaptic.DROP)
        delay(860)
        cursorAlpha.animateTo(0f, tween(200))
    }

    suspend fun playScene2Demo() {
        if (!motionEnabled) {
            tileOpened = false
            cursorAlpha.snapTo(0f)
            return
        }
        tileOpened = false
        cursorAlpha.snapTo(0f)
        delay(260)

        val tileY = yAtDp(139f)
        cursorX.snapTo(0.68f)
        cursorY.snapTo((tileY + 0.14f).coerceAtMost(0.78f))
        cursorAlpha.animateTo(1f, tween(180))

        moveCursorTo(0.70f, tileY, durationMs = 340)
        tapCursor()
        tileOpened = true
        haptics.perform(AppHaptic.CONFIRM)
        delay(1_100)
        cursorAlpha.animateTo(0f, tween(220))
    }

    LaunchedEffect(userInteracted, motionEnabled) {
        if (!motionEnabled) {
            shadeProgress.snapTo(1f)
            tileAdded = true
            cursorAlpha.snapTo(0f)
            return@LaunchedEffect
        }
        if (userInteracted) {
            cursorAlpha.animateTo(0f, tween(140))
            return@LaunchedEffect
        }
        playScene0Demo()
        pagerState.animateScrollToPage(1, animationSpec = tween(720, easing = ShowcaseEase))
        playScene1Demo()
        pagerState.animateScrollToPage(2, animationSpec = tween(720, easing = ShowcaseEase))
        playScene2Demo()
    }

    LaunchedEffect(pagerState.settledPage, isUserDragging, motionEnabled) {
        if (!motionEnabled || !userInteracted) return@LaunchedEffect
        if (isUserDragging) {
            cursorAlpha.animateTo(0f, tween(120))
            return@LaunchedEffect
        }
        when (pagerState.settledPage) {
            0 -> playScene0Demo(initialDelayMs = 200L)
            1 -> playScene1Demo()
            2 -> cursorAlpha.animateTo(0f, tween(120))
        }
    }

    val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, spec.sceneTitles.lastIndex.toFloat())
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
                QuickTileMiniPhoneFrame(
                    phoneWidth = phoneWidth,
                    phoneHeight = phoneHeight,
                    progress = continuousProgress,
                    accent = accent,
                    kind = kind,
                    spec = spec,
                    shadeProgress = { shadeProgress.value },
                    editHighlighted = editHighlighted,
                    tileDragProgress = { tileDragProgress.value },
                    tileAdded = tileAdded,
                    tileOpened = tileOpened,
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

                // 镜头 2 真实可交互层：用户可直接轻触演示磁贴或卡片体验直达效果
                val scene2Focus = (1f - abs(continuousProgress - 2f)).coerceIn(0f, 1f)
                if (scene2Focus > 0.85f) {
                    Box(
                        modifier = Modifier
                            .size(width = phoneWidth, height = phoneHeight)
                            .clip(RoundedCornerShape(38.dp))
                            .padding(horizontal = 18.dp)
                            .padding(top = 46.dp, bottom = 26.dp)
                            .semantics {
                                contentDescription = spec.tileTitle
                                role = Role.Button
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                userInteracted = true
                                tileOpened = !tileOpened
                                haptics.perform(
                                    if (tileOpened) AppHaptic.CONFIRM else AppHaptic.TOGGLE_OFF,
                                )
                            },
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        val activeIndex = continuousProgress.roundToInt().coerceIn(0, spec.sceneTitles.lastIndex)
        val captionAlpha = (1f - abs(continuousProgress - activeIndex) * 2.1f).coerceIn(0f, 1f)

        Text(
            text = spec.sceneTitles[activeIndex],
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer { alpha = captionAlpha }
                .semantics { heading() },
        )

        Spacer(Modifier.height(16.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            spec.sceneTitles.forEachIndexed { index, sceneTitle ->
                val selected = index == activeIndex
                val pillWidth by animateDpAsState(
                    targetValue = if (selected) 24.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "tileDemoIndicatorWidth",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                    animationSpec = tween(220),
                    label = "tileDemoIndicatorColor",
                )
                Box(
                    modifier = Modifier
                        .size(width = pillWidth, height = 7.dp)
                        .clip(CircleShape)
                        .background(pillColor)
                        .semantics {
                            contentDescription = sceneTitle
                            role = Role.Tab
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            userInteracted = true
                            haptics.perform(AppHaptic.SEGMENT_TICK)
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    index,
                                    animationSpec = tween(520, easing = ShowcaseEase),
                                )
                            }
                        },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun QuickTileMiniPhoneFrame(
    phoneWidth: Dp,
    phoneHeight: Dp,
    progress: Float,
    accent: Color,
    kind: QuickTileKind,
    spec: QuickTileDemoSpec,
    shadeProgress: () -> Float,
    editHighlighted: Boolean,
    tileDragProgress: () -> Float,
    tileAdded: Boolean,
    tileOpened: Boolean,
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
                .padding(horizontal = 24.dp, vertical = 14.dp),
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(top = 44.dp, bottom = 26.dp),
        ) {
            val s0Alpha = (1f - progress * 1.85f).coerceIn(0f, 1f)
            if (s0Alpha > 0.001f || progress < 0.05f) {
                TileScene0PullDownShade(
                    accent = accent,
                    shadeProgress = shadeProgress,
                    editHighlighted = editHighlighted,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val t = progress.coerceIn(0f, 1f)
                            val scale = 1f - 0.06f * t
                            scaleX = scale
                            scaleY = scale
                            alpha = s0Alpha
                        },
                )
            }

            val s1Weight = (1f - abs(progress - 1f) * 1.85f).coerceIn(0f, 1f)
            if (s1Weight > 0.001f) {
                TileScene1EditAndDrag(
                    accent = accent,
                    spec = spec,
                    dragProgress = tileDragProgress,
                    added = tileAdded,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = progress - 1f
                            translationX = -offset * 28.dp.toPx()
                            val scale = 0.94f + 0.06f * s1Weight
                            scaleX = scale
                            scaleY = scale
                            alpha = s1Weight
                        },
                )
            }

            val s2Weight = (1f - abs(progress - 2f) * 1.85f).coerceIn(0f, 1f)
            if (s2Weight > 0.001f) {
                TileScene2TapPreview(
                    accent = accent,
                    kind = kind,
                    spec = spec,
                    opened = tileOpened,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = (2f - progress).coerceIn(0f, 1f)
                            translationX = offset * 28.dp.toPx()
                            val scale = 0.94f + 0.06f * s2Weight
                            scaleX = scale
                            scaleY = scale
                            alpha = s2Weight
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
                .background(colorScheme.onSurface.copy(alpha = 0.25f)),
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
private fun TileScene0PullDownShade(
    accent: Color,
    shadeProgress: () -> Float,
    editHighlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val editBg by animateColorAsState(
        targetValue = if (editHighlighted) accent else colorScheme.surfaceVariant.copy(alpha = 0.85f),
        animationSpec = tween(220),
        label = "qsEditBg",
    )
    val editTint by animateColorAsState(
        targetValue = if (editHighlighted) colorScheme.onPrimary else colorScheme.onSurface,
        animationSpec = tween(220),
        label = "qsEditTint",
    )

    Box(modifier = modifier) {
        // 底层极简桌面图标，凸显下拉控制中心的景深关系
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 24.dp)
                .graphicsLayer {
                    val p = shadeProgress().coerceIn(0f, 1f)
                    alpha = (1f - p * 0.72f).coerceIn(0.22f, 1f)
                    val s = 1f - 0.05f * p
                    scaleX = s
                    scaleY = s
                },
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                WhatsNewAppIcon(modifier = Modifier.size(38.dp))
                GhostDesktopIcon()
                GhostDesktopIcon()
                GhostDesktopIcon()
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                GhostDesktopIcon()
                GhostDesktopIcon()
                GhostDesktopIcon()
                GhostDesktopIcon()
            }
        }

        // 下拉控制中心面板
        GlassSurface(
            shape = RoundedCornerShape(24.dp),
            material = GlassMaterial.CONTENT,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = shadeProgress().coerceIn(0f, 1f)
                    translationY = -(1f - p) * 180.dp.toPx()
                    alpha = (p * 1.45f).coerceIn(0f, 1f)
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SystemQuickTilePill(
                        label = "WLAN",
                        icon = Icons.Filled.Settings,
                        active = true,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                    )
                    SystemQuickTilePill(
                        label = "蓝牙",
                        icon = Icons.Filled.Notifications,
                        active = false,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SystemQuickTilePill(
                        label = "勿扰",
                        icon = Icons.Filled.Notifications,
                        active = false,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                    )
                    SystemQuickTilePill(
                        label = "亮度",
                        icon = Icons.Filled.Star,
                        active = false,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                    )
                }

                // 亮度滑条视觉
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.72f)),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(editBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = editTint,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TileScene1EditAndDrag(
    accent: Color,
    spec: QuickTileDemoSpec,
    dragProgress: () -> Float,
    added: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val addedScale by animateFloatAsState(
        targetValue = if (added) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "tileAddedScale",
    )

    BoxWithConstraints(modifier = modifier) {
        val maxW = constraints.maxWidth.toFloat()

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "编辑磁贴",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // 已启用控制中心区域
            GlassSurface(
                shape = RoundedCornerShape(20.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SystemQuickTilePill(
                            label = "WLAN",
                            icon = Icons.Filled.Settings,
                            active = true,
                            accent = accent,
                            modifier = Modifier.weight(1f),
                        )
                        SystemQuickTilePill(
                            label = "蓝牙",
                            icon = Icons.Filled.Notifications,
                            active = false,
                            accent = accent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SystemQuickTilePill(
                            label = "勿扰",
                            icon = Icons.Filled.Notifications,
                            active = false,
                            accent = accent,
                            modifier = Modifier.weight(1f),
                        )
                        if (added) {
                            SystemQuickTilePill(
                                label = spec.tileTitle,
                                icon = spec.icon,
                                active = true,
                                accent = accent,
                                modifier = Modifier
                                    .weight(1f)
                                    .graphicsLayer {
                                        scaleX = addedScale
                                        scaleY = addedScale
                                    },
                            )
                        } else {
                            val dragAlpha = dragProgress().coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(accent.copy(alpha = 0.08f + 0.14f * dragAlpha))
                                    .border(
                                        width = 1.2.dp,
                                        color = accent.copy(alpha = 0.42f + 0.48f * dragAlpha),
                                        shape = RoundedCornerShape(16.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.45f))

            // 待添加磁贴托盘
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val p = dragProgress().coerceIn(0f, 1f)
                if (added) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = accent.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    SystemQuickTilePill(
                        label = spec.tileTitle,
                        icon = spec.icon,
                        active = false,
                        accent = accent,
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer { alpha = if (p > 0.02f) 0.24f else 1f },
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colorScheme.surfaceVariant.copy(alpha = 0.42f)),
                )
            }
        }

        // 拖动中的悬浮磁贴
        val p = dragProgress().coerceIn(0f, 1f)
        if (!added && p > 0.005f) {
            val tileWidthDp = ((maxWidth - 28.dp) / 2f).coerceAtLeast(80.dp)
            val startX = 4.dp
            val endX = maxWidth - tileWidthDp - 10.dp
            val startY = 179.dp
            val endY = 98.dp
            val curX = startX + (endX - startX) * p
            val curY = startY + (endY - startY) * p
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = curX.roundToPx().coerceIn(0, maxW.roundToInt()),
                            y = curY.roundToPx(),
                        )
                    }
                    .width(tileWidthDp)
                    .graphicsLayer {
                        val lift = 1f + 0.07f * kotlin.math.sin(p * kotlin.math.PI).toFloat()
                        scaleX = lift
                        scaleY = lift
                        shadowElevation = 12.dp.toPx()
                    },
            ) {
                SystemQuickTilePill(
                    label = spec.tileTitle,
                    icon = spec.icon,
                    active = true,
                    accent = accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun TileScene2TapPreview(
    accent: Color,
    kind: QuickTileKind,
    spec: QuickTileDemoSpec,
    opened: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val openProgress by animateFloatAsState(
        targetValue = if (opened) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "tileOpenProgress",
    )

    Box(modifier = modifier) {
        // 控制中心态（未点开）
        GlassSurface(
            shape = RoundedCornerShape(24.dp),
            material = GlassMaterial.CONTENT,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = -openProgress * 120.dp.toPx()
                    alpha = (1f - openProgress * 1.4f).coerceIn(0f, 1f)
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SystemQuickTilePill(
                        label = "WLAN",
                        icon = Icons.Filled.Settings,
                        active = true,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                    )
                    SystemQuickTilePill(
                        label = "蓝牙",
                        icon = Icons.Filled.Notifications,
                        active = false,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SystemQuickTilePill(
                        label = "勿扰",
                        icon = Icons.Filled.Notifications,
                        active = false,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                    )
                    SystemQuickTilePill(
                        label = spec.tileLiveCaption ?: spec.tileTitle,
                        icon = spec.icon,
                        active = true,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 点击磁贴后的应用直达态
        if (openProgress > 0.02f) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 12.dp)
                    .graphicsLayer {
                        val s = 0.90f + 0.10f * openProgress
                        scaleX = s
                        scaleY = s
                        alpha = openProgress
                    },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (kind == QuickTileKind.NEXT_CLASS) {
                    GlassSurface(
                        shape = RoundedCornerShape(20.dp),
                        material = GlassMaterial.CONTENT,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "高等数学",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = "12 分钟后",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent,
                                    )
                                }
                            }
                            Text(
                                text = "教3-201",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "14:00 - 15:40",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = accent,
                            )
                        }
                    }
                } else {
                    GlassSurface(
                        shape = RoundedCornerShape(20.dp),
                        material = GlassMaterial.CONTENT,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "AI 助理",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "下午哪间教室空闲",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.onPrimary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent.copy(alpha = 0.12f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = "教三 201\n教三 305",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colorScheme.onSurface,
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
private fun SystemQuickTilePill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val bg = if (active) accent else colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val fg = if (active) colorScheme.onPrimary else colorScheme.onSurface

    Row(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GhostDesktopIcon() {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
    )
}
