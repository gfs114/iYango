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
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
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
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val V20_SHOWCASE_SCENES = listOf(
    ShowcaseSceneMeta(title = "官方网页无痕导课表"),
    ShowcaseSceneMeta(title = "考试查询与网页直导"),
    ShowcaseSceneMeta(title = "平行视界与新用户引导"),
    ShowcaseSceneMeta(title = "五套底部导航栏样式"),
)

private val V20_BAR_STYLES = listOf("液态悬浮", "原生底栏", "极简胶囊", "贴底磨砂", "紧凑图标")

/**
 * v2.0 实机操作「一镜到底」连续演示舞台（对齐 v1.6 范式）：
 * - 镜头 0 承接系统启动屏飞入的 App 图标落位微缩手机舞台；
 * - 4 个镜头由单个连续 `progress ∈ [0f, 3f]` 同机身无剪辑变形过渡；
 * - 内置 `DemoTouchCursor` 虚拟指尖演出与 `AppHaptics` 语义触感；
 * - 镜头 3 顶层叠加真实可点击底部栏样式切换叠层。
 */
@Composable
internal fun WhatsNewOneShotV20Stage(
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { V20_SHOWCASE_SCENES.size })
    val scope = rememberCoroutineScope()
    val brand = LocalBrand.current
    val haptics = rememberAppHaptics()

    var userInteracted by remember { mutableStateOf(false) }
    val isUserDragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) userInteracted = true
    }

    var southCampusSelected by remember { mutableStateOf(false) }
    var examFilterIndex by remember { mutableIntStateOf(0) }
    var examSynced by remember { mutableStateOf(false) }
    var splitActive by remember { mutableStateOf(false) }
    var selectedBarStyle by remember { mutableIntStateOf(0) }

    val cursorX = remember { Animatable(0.50f) }
    val cursorY = remember { Animatable(0.50f) }
    val cursorAlpha = remember { Animatable(0f) }
    val cursorTapPulse = remember { Animatable(0f) }
    var stagePhoneHeightDp by remember { mutableFloatStateOf(540f) }

    fun yAtDp(dpFromTop: Float): Float = (dpFromTop / stagePhoneHeightDp.coerceAtLeast(320f)).coerceIn(0.06f, 0.94f)

    suspend fun tapAt(x: Float, y: Float, haptic: AppHaptic? = null) {
        cursorAlpha.animateTo(1f, tween(200))
        coroutineScopeMove(cursorX, cursorY, x, y, durationMs = 480)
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
        delay(950)

        // 镜头 0：切换南北校区补全 11 节官方时间
        tapAt(0.68f, yAtDp(255f), AppHaptic.SEGMENT_TICK)
        southCampusSelected = true
        delay(950)

        // 镜头 1：考试时间筛选与同步
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(1, animationSpec = tween(720, easing = ShowcaseEase))
        delay(320)
        tapAt(0.52f, yAtDp(156f), AppHaptic.SEGMENT_TICK)
        examFilterIndex = 1
        delay(380)
        tapAt(0.50f, yAtDp(308f), AppHaptic.CONFIRM)
        examSynced = true
        delay(900)

        // 镜头 2：平行视界分栏演进
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(2, animationSpec = tween(720, easing = ShowcaseEase))
        delay(360)
        tapAt(0.50f, yAtDp(240f), AppHaptic.SEGMENT_TICK)
        splitActive = true
        delay(950)

        // 镜头 3：底部栏样式试玩
        cursorAlpha.animateTo(0f, tween(180))
        pagerState.animateScrollToPage(3, animationSpec = tween(720, easing = ShowcaseEase))
        delay(360)
        tapAt(0.50f, yAtDp(210f), AppHaptic.SEGMENT_TICK)
        selectedBarStyle = 1
        delay(520)
        tapAt(0.50f, yAtDp(268f), AppHaptic.SEGMENT_TICK)
        selectedBarStyle = 2
        delay(450)
        cursorAlpha.animateTo(0f, tween(280))
    }

    LaunchedEffect(pagerState.settledPage, isUserDragging) {
        if (!userInteracted || isUserDragging) return@LaunchedEffect
        val page = pagerState.settledPage
        delay(240)
        when (page) {
            0 -> {
                southCampusSelected = false
                delay(280)
                tapAt(0.68f, yAtDp(255f), AppHaptic.SEGMENT_TICK)
                southCampusSelected = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }
            1 -> {
                examFilterIndex = 0
                examSynced = false
                delay(260)
                tapAt(0.52f, yAtDp(156f), AppHaptic.SEGMENT_TICK)
                examFilterIndex = 1
                delay(280)
                tapAt(0.50f, yAtDp(308f), AppHaptic.CONFIRM)
                examSynced = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }
            2 -> {
                splitActive = false
                delay(260)
                tapAt(0.50f, yAtDp(240f), AppHaptic.SEGMENT_TICK)
                splitActive = true
                delay(320)
                cursorAlpha.animateTo(0f, tween(240))
            }
            3 -> cursorAlpha.animateTo(0f, tween(160))
        }
    }

    val continuousProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, V20_SHOWCASE_SCENES.lastIndex.toFloat())
    val accent by animateColorAsState(
        targetValue = brand.accent,
        animationSpec = tween(320, easing = ShowcaseEase),
        label = "v20StageAccent",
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
                V20MiniPhoneStageFrame(
                    phoneWidth = phoneWidth,
                    phoneHeight = phoneHeight,
                    progress = continuousProgress,
                    accent = accent,
                    contentProgress = contentProgress,
                    iconAlpha = iconAlpha,
                    onIconBoundsChanged = onIconBoundsChanged,
                    southCampusSelected = southCampusSelected,
                    examFilterIndex = examFilterIndex,
                    examSynced = examSynced,
                    splitActive = splitActive,
                    selectedBarStyle = selectedBarStyle,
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

                val scene3Focus = (1f - abs(continuousProgress - 3f)).coerceIn(0f, 1f)
                if (scene3Focus > 0.85f) {
                    Box(
                        modifier = Modifier
                            .size(width = phoneWidth, height = phoneHeight)
                            .clip(RoundedCornerShape(38.dp))
                            .padding(horizontal = 16.dp)
                            .padding(top = 48.dp, bottom = 22.dp),
                    ) {
                        V20Scene3InteractiveOverlay(
                            selectedIndex = selectedBarStyle,
                            onSelect = { index ->
                                userInteracted = true
                                selectedBarStyle = index
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        val activeIndex = continuousProgress.roundToInt().coerceIn(0, V20_SHOWCASE_SCENES.lastIndex)
        val sceneMeta = V20_SHOWCASE_SCENES[activeIndex]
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
            V20_SHOWCASE_SCENES.indices.forEach { index ->
                val selected = index == activeIndex
                val pillWidth by animateDpAsState(
                    targetValue = if (selected) 24.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "v20IndicatorWidth",
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                    animationSpec = tween(220),
                    label = "v20IndicatorColor",
                )
                Box(
                    modifier = Modifier
                        .height(7.dp)
                        .width(pillWidth)
                        .clip(CircleShape)
                        .background(pillColor)
                        .semantics { contentDescription = V20_SHOWCASE_SCENES[index].title }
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
private fun V20MiniPhoneStageFrame(
    phoneWidth: Dp,
    phoneHeight: Dp,
    progress: Float,
    accent: Color,
    contentProgress: () -> Float,
    iconAlpha: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    southCampusSelected: Boolean,
    examFilterIndex: Int,
    examSynced: Boolean,
    splitActive: Boolean,
    selectedBarStyle: Int,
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
        // 环境光背景与机身外壳（随 contentProgress 渐显）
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

        // 微缩状态栏与灵动挖孔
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
                text = "v2.0",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = accent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        // 内容舞台区（4 镜头连续变形过渡）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(top = 48.dp, bottom = 22.dp),
        ) {
            val w0 = (1f - progress).coerceIn(0f, 1f)
            if (w0 > 0.01f) {
                V20Scene0WebTimetable(
                    accent = accent,
                    southCampus = southCampusSelected,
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
                V20Scene1ExamImport(
                    accent = accent,
                    filterIndex = examFilterIndex,
                    synced = examSynced,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = w1 * contentProgress().coerceIn(0f, 1f)
                            translationX = (1f - progress) * 28.dp.toPx()
                        },
                )
            }

            val w2 = (1f - abs(progress - 2f)).coerceIn(0f, 1f)
            if (w2 > 0.01f) {
                V20Scene2ParallelAndOnboarding(
                    accent = accent,
                    splitActive = splitActive,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = w2 * contentProgress().coerceIn(0f, 1f)
                            translationX = (2f - progress) * 28.dp.toPx()
                        },
                )
            }

            val w3 = (progress - 2f).coerceIn(0f, 1f)
            if (w3 > 0.01f) {
                V20Scene3BottomBarStyles(
                    accent = accent,
                    selectedIndex = selectedBarStyle,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = w3 * contentProgress().coerceIn(0f, 1f)
                            translationX = (3f - progress) * 28.dp.toPx()
                        },
                )
            }
        }

        // 底部手势条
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

        // 虚拟指尖光标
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
private fun V20Scene0WebTimetable(
    accent: Color,
    southCampus: Boolean,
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
        // 镜头 0 承接系统启动屏图标落点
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
            // 模拟原生 WebView 地址栏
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
                    text = "jwgl.ygu.edu.cn",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 校区切换胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                V20Chip("北校区", !southCampus, accent, Modifier.weight(1f))
                V20Chip("南校区", southCampus, accent, Modifier.weight(1f))
            }

            // 解析出的 11 节作息预览卡
            val firstTime = if (southCampus) "08:30" else "08:00"
            val eveningTime = if (southCampus) "19:00" else "18:30"
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(scheme.surfaceContainer)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "已补全 11 节官方时间",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
                V20SlotRow("第 1-2 节", "$firstTime - 09:35", accent)
                V20SlotRow("第 5-6 节", "14:00 - 15:35", accent)
                V20SlotRow("第 9-11 节", "$eveningTime - 21:05", accent)
            }
        }
    }
}

@Composable
private fun V20Scene1ExamImport(
    accent: Color,
    filterIndex: Int,
    synced: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.DateRange,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "2026-2027-1",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            V20Chip("全部", filterIndex == 0, accent, Modifier.weight(1f))
            V20Chip("期末", filterIndex == 1, accent, Modifier.weight(1f))
            V20Chip("补考", filterIndex == 2, accent, Modifier.weight(1f))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = if (synced) accent.copy(alpha = 0.65f) else scheme.outlineVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(18.dp),
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "考研数学（一）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "2026-12-28 18:30",
                style = MaterialTheme.typography.labelSmall,
                color = accent,
            )
            Text(
                text = "博文楼 109",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(6.dp))

        val btnBg by animateColorAsState(
            targetValue = if (synced) accent.copy(alpha = 0.16f) else accent,
            animationSpec = tween(220),
            label = "v20ExamBtnBg",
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
                if (synced) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = if (synced) "已写入本地日程" else "一键同步考试",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (synced) accent else scheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun V20Scene2ParallelAndOnboarding(
    accent: Color,
    splitActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val rightWeight by animateFloatAsState(
        targetValue = if (splitActive) 0.55f else 0.08f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "v20SplitWeight",
    )
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        // 5 幕新用户引导进度条
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(5) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (idx <= if (splitActive) 3 else 1) accent else scheme.onSurface.copy(alpha = 0.14f)),
                )
            }
        }

        // 平行视界可拖拽双栏预览
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surfaceContainer)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight((1f - rightWeight).coerceAtLeast(0.42f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.75f)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.8f)),
                )
                repeat(4) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(scheme.onSurface.copy(alpha = 0.08f)),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(46.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (splitActive) 0.9f else 0.3f)),
            )
            if (rightWeight > 0.18f) {
                Column(
                    modifier = Modifier
                        .weight(rightWeight)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.12f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.6f)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                    repeat(3) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(scheme.surface.copy(alpha = 0.7f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun V20Scene3BottomBarStyles(
    accent: Color,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 6.dp),
        ) {
            V20_BAR_STYLES.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val bg by animateColorAsState(
                    targetValue = if (selected) accent.copy(alpha = 0.18f) else scheme.surfaceContainer,
                    animationSpec = tween(200),
                    label = "v20BarOptionBg",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .border(
                            width = 1.dp,
                            color = if (selected) accent else scheme.outlineVariant.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(14.dp),
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) accent else scheme.onSurface,
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // 实时预览底部导航栏形态
        val isFloating = selectedIndex == 0 || selectedIndex == 2
        val barCorner = if (selectedIndex == 1 || selectedIndex == 3) 8.dp else 24.dp
        val barBg = when (selectedIndex) {
            0 -> scheme.surfaceContainerHigh.copy(alpha = 0.85f)
            1 -> scheme.surfaceContainerHighest
            2 -> accent.copy(alpha = 0.14f)
            3 -> scheme.surfaceContainer.copy(alpha = 0.92f)
            else -> scheme.surfaceContainerLow
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isFloating) 8.dp else 0.dp)
                .height(if (selectedIndex == 4) 38.dp else 48.dp)
                .clip(RoundedCornerShape(barCorner))
                .background(barBg)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Home, null, tint = accent, modifier = Modifier.size(18.dp))
            Icon(Icons.Filled.DateRange, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Icon(Icons.Filled.Person, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun V20Scene3InteractiveOverlay(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        V20_BAR_STYLES.forEachIndexed { index, label ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .semantics { contentDescription = if (index == selectedIndex) "已选 $label" else label }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(index) },
            )
        }
    }
}

@Composable
private fun V20Chip(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.2f) else scheme.surfaceContainerHigh,
        animationSpec = tween(180),
        label = "v20ChipBg",
    )
    Box(
        modifier = modifier
            .height(30.dp)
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

@Composable
private fun V20SlotRow(
    section: String,
    time: String,
    accent: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = section,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = time,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
