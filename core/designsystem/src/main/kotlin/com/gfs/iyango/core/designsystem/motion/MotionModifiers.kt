package com.gfs.iyango.core.designsystem.motion

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Draws spring-based press feedback from the existing click target's interaction source. */
@Composable
fun Modifier.motionPress(source: InteractionSource, enabled: Boolean = true): Modifier {
    if (!enabled) return this
    val pressed by source.collectIsPressedAsState()
    if (!LocalMotionEnabled.current) {
        val focused by source.collectIsFocusedAsState()
        return if (pressed || focused) graphicsLayer { alpha = if (pressed) 0.88f else 0.92f } else this
    }
    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = if (pressed) Spring.StiffnessMedium else Spring.StiffnessMediumLow,
        ),
        label = "press",
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}
