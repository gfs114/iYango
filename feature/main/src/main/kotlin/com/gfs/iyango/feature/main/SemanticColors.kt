package com.gfs.iyango.feature.main

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.gfs.iyango.core.designsystem.theme.LocalTertiaryTextColor
import com.gfs.iyango.core.designsystem.tokens.BasaltTheme
import com.gfs.iyango.core.model.GrayTextMode

/** 浅色模式判定阈值：surface 相对亮度低于它视为深色主题。 */
private const val DarkLuminanceThreshold = 0.5f

/** 当前主题是否为深色模式。 */
@Composable
@ReadOnlyComposable
fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.surface.luminance() < DarkLuminanceThreshold

/** warning 语义色（统一来自 [BasaltTheme.colors]，浅/深均满足 WCAG AA ≥ 4.5:1）。 */
@Composable
@ReadOnlyComposable
fun warningColor(): Color = BasaltTheme.colors.warning

/** success 语义色（统一来自 [BasaltTheme.colors]，浅/深均满足 WCAG AA ≥ 4.5:1）。 */
@Composable
@ReadOnlyComposable
fun successColor(): Color = BasaltTheme.colors.success

/** 三级文字语义色（统一来自 [BasaltTheme.colors]；受灰字增强模式覆盖）。 */
@Composable
@ReadOnlyComposable
fun textTertiaryColor(): Color = LocalTertiaryTextColor.current ?: BasaltTheme.colors.tertiary

internal fun parseCustomHexColor(hex: String): Color? {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or rgb)
}

/** 根据灰字可读性模式解析 (secondaryTextOverride, tertiaryTextOverride)。 */
fun resolveGrayTextColors(
    mode: GrayTextMode,
    customHex: String,
    darkTheme: Boolean,
): Pair<Color?, Color?> = when (mode) {
    GrayTextMode.DEFAULT -> null to null
    GrayTextMode.AUTO_ENHANCED -> if (darkTheme) {
        Color(0xFFC8D0D8) to Color(0xFFA8B2BD)
    } else {
        Color(0xFF3A434D) to Color(0xFF4E5863)
    }
    GrayTextMode.HIGH_CONTRAST_DARK -> Color(0xFF111418) to Color(0xFF262C33)
    GrayTextMode.HIGH_CONTRAST_LIGHT -> Color(0xFFF5F7FA) to Color(0xFFDCE2E8)
    GrayTextMode.CUSTOM -> parseCustomHexColor(customHex)?.let { it to it.copy(alpha = 0.85f) }
        ?: (null to null)
}

/** 网格面板底色（统一来自 [BasaltTheme.colors.gridSurface]）。 */
@Composable
@ReadOnlyComposable
fun gridSurfaceColor(): Color = BasaltTheme.colors.gridSurface

/** 今日列洗色（统一来自 [BasaltTheme.colors.gridTodayColumn]）。 */
@Composable
@ReadOnlyComposable
fun gridTodayColumnColor(): Color = BasaltTheme.colors.gridTodayColumn
