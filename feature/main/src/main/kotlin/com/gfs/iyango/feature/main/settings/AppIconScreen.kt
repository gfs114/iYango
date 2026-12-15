package com.gfs.iyango.feature.main.settings

import android.graphics.drawable.AdaptiveIconDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gfs.iyango.core.designsystem.component.GlassScaffold
import com.gfs.iyango.core.designsystem.component.GlassTopBar
import com.gfs.iyango.core.designsystem.component.GlassTopBarIconButton
import com.gfs.iyango.core.designsystem.component.RefreshNoticeCapsule
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.domain.AppIconPreset
import kotlinx.coroutines.delay

@Composable
fun AppIconScreen(
    onBack: () -> Unit,
    viewModel: AppIconViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()
    val foregroundBitmap = rememberAppIconForegroundBitmap()

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(2_200L)
            viewModel.consumeNotice()
        }
    }

    GlassScaffold(
        topBar = {
            GlassTopBar(
                title = "应用图标",
                navigationIcon = {
                    GlassTopBarIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                AppIconPreset.entries.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowPresets.forEach { preset ->
                            AppIconPresetCard(
                                preset = preset,
                                selected = state.selected == preset,
                                foregroundBitmap = foregroundBitmap,
                                onClick = {
                                    haptics.perform(AppHaptic.CONFIRM)
                                    viewModel.selectIcon(preset)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }

            RefreshNoticeCapsule(
                message = state.notice,
                onDismiss = viewModel::consumeNotice,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun AppIconPresetCard(
    preset: AppIconPreset,
    selected: Boolean,
    foregroundBitmap: ImageBitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalBrand.current.accent
    val shape = RoundedCornerShape(20.dp)
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent else Color.Transparent,
        animationSpec = tween(220),
        label = "appIconBorder",
    )

    GlassSurface(
        shape = shape,
        material = GlassMaterial.CONTENT,
        modifier = modifier
            .clip(shape)
            .border(width = if (selected) 2.dp else 0.dp, color = borderColor, shape = shape)
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 18.dp),
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIconBadgePreview(
                    preset = preset,
                    foregroundBitmap = foregroundBitmap,
                )
                Text(
                    text = preset.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun AppIconBadgePreview(
    preset: AppIconPreset,
    foregroundBitmap: ImageBitmap?,
) {
    val colors = remember(preset) { preset.gradientColors() }
    val badgeShape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(badgeShape)
            .background(
                Brush.radialGradient(
                    colors = colors,
                    center = Offset(14f, 14f),
                    radius = 180f,
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (foregroundBitmap != null) {
            Image(
                bitmap = foregroundBitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.28f
                        scaleY = 1.28f
                    },
            )
        } else {
            Icon(
                imageVector = Icons.Filled.DateRange,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

@Composable
private fun rememberAppIconForegroundBitmap(): ImageBitmap? {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { 96.dp.roundToPx() }
    return remember(context, pixels) {
        runCatching {
            val info = context.applicationInfo
            @Suppress("LocalContextGetResourceValueCall")
            val drawable = if (info.icon != 0) context.getDrawable(info.icon) else null
            val foreground = (drawable as? AdaptiveIconDrawable)?.foreground
            foreground?.toBitmap(pixels, pixels)?.asImageBitmap()
        }.getOrNull()
    }
}

private fun AppIconPreset.gradientColors(): List<Color> = when (this) {
    AppIconPreset.DEFAULT -> listOf(Color(0xFF4EA2FB), Color(0xFF4279FC))
    AppIconPreset.MIDNIGHT -> listOf(Color(0xFF28344B), Color(0xFF0E131E))
    AppIconPreset.EMERALD -> listOf(Color(0xFF34D399), Color(0xFF059669))
    AppIconPreset.SUNSET -> listOf(Color(0xFFFB923C), Color(0xFFEA580C))
}
