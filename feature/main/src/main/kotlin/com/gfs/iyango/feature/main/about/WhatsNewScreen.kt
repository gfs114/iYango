@file:OptIn(ExperimentalMaterial3Api::class)

package com.gfs.iyango.feature.main.about

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gfs.iyango.core.designsystem.component.LoadingState
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidButton
import com.gfs.iyango.core.designsystem.liquidglass.LiquidModalBottomSheet
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.LocalMotionEnabled
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.domain.WhatsNewRelease
import com.gfs.iyango.core.domain.WhatsNewSection
import kotlinx.coroutines.launch

private val WhatsNewEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private const val WHATS_NEW_ENTER_MS = 280
private const val WHATS_NEW_EXIT_MS = 300
private const val WHATS_NEW_REDUCED_MS = 160

/**
 * 同窗口全屏「本次更新」覆盖层：
 * - 入场衔接启动屏一镜到底（[iconAlpha] / [contentProgress] 仅在 graphicsLayer 读取，零重组）；
 * - 退场轻缩上浮淡出，同步回调 [onExitProgressChanged] 让底层真实主界面由 0.97f 景深浮现。
 */
@Composable
fun WhatsNewOverlayHost(
    release: WhatsNewRelease,
    splashHandoffArmed: Boolean,
    iconAlpha: () -> Float = { 1f },
    contentProgress: () -> Float = { 1f },
    onIconBoundsChanged: (Rect) -> Unit = {},
    onExitProgressChanged: (Float) -> Unit = {},
    onFinished: () -> Unit,
) {
    val motionEnabled = LocalMotionEnabled.current
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()

    val localEnter = remember(release.versionCode, splashHandoffArmed) {
        Animatable(if (splashHandoffArmed) 1f else 0f)
    }
    val exitProgress = remember(release.versionCode) { Animatable(0f) }
    var dismissing by remember(release.versionCode) { mutableStateOf(false) }

    LaunchedEffect(release.versionCode, splashHandoffArmed, motionEnabled) {
        if (!splashHandoffArmed) {
            localEnter.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (motionEnabled) WHATS_NEW_ENTER_MS else WHATS_NEW_REDUCED_MS,
                    easing = WhatsNewEaseOut,
                ),
            )
        }
    }

    fun triggerDismiss() {
        if (dismissing) return
        dismissing = true
        haptics.perform(AppHaptic.CONFIRM)
        scope.launch {
            try {
                exitProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (motionEnabled) WHATS_NEW_EXIT_MS else WHATS_NEW_REDUCED_MS,
                        easing = WhatsNewEaseOut,
                    ),
                ) {
                    onExitProgressChanged(value)
                }
            } finally {
                onExitProgressChanged(1f)
                onFinished()
            }
        }
    }

    BackHandler(enabled = !dismissing) {
        triggerDismiss()
    }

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
        WhatsNewContent(
            release = release,
            primaryActionLabel = "开始使用",
            iconAlpha = iconAlpha,
            contentProgress = contentProgress,
            onIconBoundsChanged = onIconBoundsChanged,
            onPrimaryAction = ::triggerDismiss,
        )
    }
}

/**
 * 独立回看页（从「版本更新」进入）：复用同一套全屏更新说明与实机一镜到底演示舞台。
 */
@Composable
fun WhatsNewReplayScreen(
    onBack: () -> Unit,
    viewModel: WhatsNewViewModel = hiltViewModel(),
) {
    val release by viewModel.replayRelease.collectAsStateWithLifecycle()
    val loading by viewModel.replayLoading.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.loadForReplay()
    }

    when {
        loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState()
            }
        }

        release != null -> {
            WhatsNewContent(
                release = release!!,
                primaryActionLabel = "完成",
                onPrimaryAction = onBack,
            )
        }

        else -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "暂无当前版本更新说明",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                LiquidButton(
                    onClick = onBack,
                    modifier = Modifier
                        .widthIn(max = 240.dp)
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("返回")
                }
            }
        }
    }
}

/**
 * 全屏更新说明主体：
 * - 已编排实机演示舞台的版本（且开启「界面动画」）展示「微缩实机一镜到底舞台 + 完整日志抽屉」；
 * - 其他版本或关闭「界面动画」自动回退至分组液态玻璃变更卡片，零额外维护负担。
 */
@Composable
fun WhatsNewContent(
    release: WhatsNewRelease,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier,
    iconAlpha: () -> Float = { 1f },
    contentProgress: () -> Float = { 1f },
    onIconBoundsChanged: (Rect) -> Unit = {},
) {
    val motionEnabled = LocalMotionEnabled.current
    val useOneShotShowcase = motionEnabled && supportsOneShotShowcase(release)
    var showFullLogSheet by remember(release.versionCode) { mutableStateOf(false) }
    val brand = LocalBrand.current
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (useOneShotShowcase) {
            // 顶部极简版本头 + 完整日志入口
            Row(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 6.dp)
                    .graphicsLayer {
                        val p = contentProgress().coerceIn(0f, 1f)
                        alpha = p
                        translationY = 8.dp.toPx() * (1f - p)
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = release.displayVersion,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (release.displayDate.isNotBlank()) {
                        Text(
                            text = release.displayDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (release.sections.isNotEmpty()) {
                    TextButton(onClick = { showFullLogSheet = true }) {
                        Text("完整日志")
                    }
                }
            }

            // 中央实机操作一镜到底舞台（承接系统启动屏图标落点）
            WhatsNewOneShotStage(
                contentProgress = contentProgress,
                iconAlpha = iconAlpha,
                onIconBoundsChanged = onIconBoundsChanged,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 640.dp)
                    .padding(vertical = 8.dp),
            )
        } else {
            WhatsNewStaticSectionsBody(
                release = release,
                brandAccent = brand.accent,
                motionEnabled = motionEnabled,
                iconAlpha = iconAlpha,
                contentProgress = contentProgress,
                onIconBoundsChanged = onIconBoundsChanged,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
            )
        }

        // 吸底固定主操作栏（Mihon InfoScreen 范式，全程立即可点）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colorScheme.background)
                .graphicsLayer {
                    val p = contentProgress().coerceIn(0f, 1f)
                    alpha = p
                    if (motionEnabled) {
                        translationY = 10.dp.toPx() * (1f - p)
                    }
                },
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
                    onClick = onPrimaryAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp),
                ) {
                    Text(
                        text = primaryActionLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (showFullLogSheet) {
        LiquidModalBottomSheet(
            onDismissRequest = { showFullLogSheet = false },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = release.displayVersion,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                release.sections.forEach { section ->
                    WhatsNewSectionCard(
                        section = section,
                        accent = brand.accent,
                    )
                }
            }
        }
    }
}

@Composable
private fun WhatsNewStaticSectionsBody(
    release: WhatsNewRelease,
    brandAccent: androidx.compose.ui.graphics.Color,
    motionEnabled: Boolean,
    iconAlpha: () -> Float,
    contentProgress: () -> Float,
    onIconBoundsChanged: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 36.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        WhatsNewAppIcon(
            modifier = Modifier
                .size(84.dp)
                .onGloballyPositioned { coords ->
                    onIconBoundsChanged(coords.boundsInWindow())
                }
                .graphicsLayer {
                    alpha = iconAlpha().coerceIn(0f, 1f)
                },
        )

        Spacer(Modifier.height(14.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                val p = contentProgress().coerceIn(0f, 1f)
                alpha = p
                if (motionEnabled) {
                    translationY = 12.dp.toPx() * (1f - p)
                }
            },
        ) {
            Text(
                text = release.displayVersion,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            if (release.displayDate.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = release.displayDate,
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            release.sections.forEachIndexed { index, section ->
                WhatsNewSectionCard(
                    section = section,
                    accent = brandAccent,
                    modifier = Modifier.graphicsLayer {
                        val raw = contentProgress().coerceIn(0f, 1f)
                        val staggerStart = (index * 0.12f).coerceAtMost(0.36f)
                        val local = ((raw - staggerStart) / (1f - staggerStart)).coerceIn(0f, 1f)
                        alpha = local
                        if (motionEnabled) {
                            translationY = 16.dp.toPx() * (1f - local)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun WhatsNewSectionCard(
    section: WhatsNewSection,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val isPrimaryFeature = section.title.contains("新增")
    val headerTint = if (isPrimaryFeature) accent else MaterialTheme.colorScheme.onSurface
    val sectionIcon = sectionIconFor(section.title)

    GlassSurface(
        shape = RoundedCornerShape(18.dp),
        material = GlassMaterial.CONTENT,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = sectionIcon,
                    contentDescription = null,
                    tint = headerTint,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = headerTint,
                    modifier = Modifier.semantics { heading() },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                section.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .width(3.dp)
                                .height(12.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isPrimaryFeature) {
                                        accent.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    },
                                ),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private fun sectionIconFor(title: String): ImageVector = when {
    title.contains("新增") -> Icons.Filled.Star
    title.contains("修复") -> Icons.Filled.Build
    title.contains("优化") -> Icons.Filled.Check
    else -> Icons.Filled.Info
}
