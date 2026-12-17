package com.gfs.iyango.feature.main.about

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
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
import com.gfs.iyango.core.domain.SemesterWeekCalculator
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val V201_SHOWCASE_SCENES = listOf(
    ShowcaseSceneMeta(title = "统一身份认证直连"),
    ShowcaseSceneMeta(title = "官方网页安全接力"),
    ShowcaseSceneMeta(title = "定位当前周与第 1 周"),
)

private val V201_DEMO_REFERENCE_DATE: LocalDate = LocalDate.of(2026, 10, 21)
private val V201_QUICK_WEEKS: List<Int> = (5..12).toList()

/**
 * v2.0.1 实机操作「一镜到底」连续演示舞台（对齐 v1.6 范式）：
 * - 镜头 0 承接系统启动屏飞入的 App 图标落位微缩手机舞台，演示教务 CAS 统一身份认证直连；
 * - 3 个镜头由单个连续 `progress ∈ [0f, 2f]` 同机身无剪辑变形过渡；
 * - 内置 `DemoTouchCursor` 虚拟指尖演出与 `AppHaptics` 语义触感；
 * - 镜头 2 顶层叠加真实可点击周次步进与速选格，实时按 [SemesterWeekCalculator] 反推第 1 周周一日期。
 */
@Composable
internal fun WhatsNewOneShotV201Stage(
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { V201_SHOWCASE_SCENES.size })
    val scope = rememberCoroutineScope()
    val brand = LocalBrand.current
    val haptics = rememberAppHaptics()

    var userInteracted by remember { mutableStateOf(false) }
    val isUserDragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) userInteracted = true
    }

    var casConnected by remember { mutableStateOf(false) }
    var webVerified by remember { mutableStateOf(false) }
    var webHandedOff by remember { mutableStateOf(false) }
    var selectedWeek by remember { mutableIntStateOf(7) }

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

        // 镜头 0：触发 CAS 统一身份认证直连
        tapAt(0.50f, yAtDp(308f), AppHaptic.CONFIRM)
        casConnected = true
        delay(950)

        // 镜头 1：官方网页验证与登录态接力
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(1, animationSpec = tween(700, easing = ShowcaseEase))
        delay(320)
        tapAt(0.50f, yAtDp(176f), AppHaptic.SEGMENT_TICK)
        webVerified = true
        delay(360)
        tapAt(0.50f, yAtDp(280f), AppHaptic.CONFIRM)
        webHandedOff = true
        delay(950)

        // 镜头 2：周次步进与第 1 周周一联动演示
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(2, animationSpec = tween(700, easing = ShowcaseEase))
        delay(360)
        tapAt(0.80f, yAtDp(120f), AppHaptic.SEGMENT_TICK)
        selectedWeek = 8
        delay(540)
        tapAt(0.62f, yAtDp(278f), AppHaptic.SEGMENT_TICK)
        selectedWeek = 11
        delay(450)
        cursorAlpha.animateTo(0f, tween(280))
    }

    LaunchedEffect(pagerState.settledPage, isUserDragging) {
        if (!userInteracted || isUserDragging) return@LaunchedEffect
        val page = pagerState.settledPage
        delay(240)
        when (page) {
            0 -> {
                casConnected = false
                delay(280)
                tapAt(0.50f, yAtDp(308f), AppHaptic.CONFIRM)
                casConnected = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }

            1 -> {
                webVerified = false
                webHandedOff = false
                delay(260)
                tapAt(0.50f, yAtDp(176f), AppHaptic.SEGMENT_TICK)
                webVerified = true
                delay(280)
                tapAt(0.50f, yAtDp(280f), AppHaptic.CONFIRM)
                webHandedOff = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }

            2 -> cursorAlpha.animateTo(0f, tween(160))
        }
    }

    val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, V201_SHOWCASE_SCENES.lastIndex.toFloat())
    val accent by animateColorAsState(
        targetValue = brand.accent,
        animationSpec = tween(320, easing = ShowcaseEase),
        label = "v201StageAccent",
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
                V201MiniPhoneStageFrame(
                    phoneWidth = phoneWidth,
                    phoneHeight = phoneHeight,
                    progress = continuousProgress,
                    accent = accent,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    casConnected = casConnected,
                    webVerified = webVerified,
                    webHandedOff = webHandedOff,
                    selectedWeek = selectedWeek,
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
                        V201Scene2InteractiveOverlay(
                            selectedWeek = selectedWeek,
                            onSelectWeek = { target ->
                                userInteracted = true
                                selectedWeek = target.coerceIn(
                                    SemesterWeekCalculator.MIN_WEEKS,
                                    SemesterWeekCalculator.MAX_WEEKS,
                                )
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        val activeIndex = continuousProgress.roundToInt().coerceIn(0, V201_SHOWCASE_SCENES.lastIndex)
        val sceneMeta = V201_SHOWCASE_SCENES[activeIndex]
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
            V201_SHOWCASE_SCENES.indices.forEach { index ->
                val selected = index == activeIndex
                val pillWidth by animateDpAsState(
                    targetValue = if (selected) 24.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "v201IndicatorWidth",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                    animationSpec = tween(220),
                    label = "v201IndicatorColor",
                )
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .width(pillWidth)
                        .clip(CircleShape)
                        .background(pillColor)
                        .semantics { contentDescription = V201_SHOWCASE_SCENES[index].title }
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
private fun V201MiniPhoneStageFrame(
    phoneWidth: Dp,
    phoneHeight: Dp,
    progress: Float,
    accent: Color,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    casConnected: Boolean,
    webVerified: Boolean,
    webHandedOff: Boolean,
    selectedWeek: Int,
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
                text = "v2.0.1",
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
                V201Scene0CasDirectLogin(
                    accent = accent,
                    connected = casConnected,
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
                V201Scene1WebHandoff(
                    accent = accent,
                    verified = webVerified,
                    handedOff = webHandedOff,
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
                V201Scene2WeekAdjuster(
                    accent = accent,
                    selectedWeek = selectedWeek,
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
private fun V201Scene0CasDirectLogin(
    accent: Color,
    connected: Boolean,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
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
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (connected) "jwgl.ygu.edu.cn" else "auth.ygu.edu.cn",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surfaceContainer)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                V201FieldPill(label = "学号", value = "2024****01")
                V201FieldPill(label = "密码", value = "••••••••")
            }

            val btnBg by animateColorAsState(
                targetValue = if (connected) accent.copy(alpha = 0.16f) else accent,
                animationSpec = tween(220),
                label = "v201CasBtnBg",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(btnBg),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (connected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Text(
                        text = if (connected) "教务已连接" else "登录教务",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (connected) accent else scheme.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun V201Scene1WebHandoff(
    accent: Color,
    verified: Boolean,
    handedOff: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surfaceContainerHigh)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "auth.ygu.edu.cn",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = if (verified) accent.copy(alpha = 0.65f) else scheme.outlineVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(18.dp),
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "统一身份认证网页",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (verified) accent.copy(alpha = 0.16f) else scheme.surfaceContainerHigh)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (verified) "验证通过" else "安全验证",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (verified) accent else scheme.onSurface,
                )
                if (verified) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        val btnBg by animateColorAsState(
            targetValue = if (handedOff) accent.copy(alpha = 0.16f) else accent,
            animationSpec = tween(220),
            label = "v201HandoffBtnBg",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(btnBg),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (handedOff) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = if (handedOff) "已同步登录态" else "接入教务会话",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (handedOff) accent else scheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun V201Scene2WeekAdjuster(
    accent: Color,
    selectedWeek: Int,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val weekOneStart = remember(selectedWeek) {
        SemesterWeekCalculator.startDateForCurrentWeek(selectedWeek, V201_DEMO_REFERENCE_DATE).toString()
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.DateRange,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "当前周次",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = "第 $selectedWeek 周",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }

        // 步进器卡片（高 56dp，与交互叠层像素对齐）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = accent.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp),
                )
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = scheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = "第 $selectedWeek 周",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // 反推的第 1 周开始日期卡（高 68dp）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surfaceContainer)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "第 1 周开始",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = weekOneStart,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
        }

        // 速选周次格（2 行 × 4 格，与交互叠层像素对齐）
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            V201_QUICK_WEEKS.chunked(4).forEach { rowWeeks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowWeeks.forEach { week ->
                        val selected = week == selectedWeek
                        val bg by animateColorAsState(
                            targetValue = if (selected) accent.copy(alpha = 0.2f) else scheme.surfaceContainerHigh,
                            animationSpec = tween(180),
                            label = "v201WeekPillBg",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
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
                                text = "$week",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun V201Scene2InteractiveOverlay(
    selectedWeek: Int,
    onSelectWeek: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Spacer(Modifier.height(28.dp))

        // 对应步进器左右点击热区
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = "上一周" }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelectWeek(selectedWeek - 1) },
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = "下一周" }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelectWeek(selectedWeek + 1) },
            )
        }

        Spacer(Modifier.height(68.dp))

        // 对应速选周次点击热区
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            V201_QUICK_WEEKS.chunked(4).forEach { rowWeeks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowWeeks.forEach { week ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .semantics {
                                    contentDescription = if (week == selectedWeek) "已选第 $week 周" else "选择第 $week 周"
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { onSelectWeek(week) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun V201FieldPill(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
