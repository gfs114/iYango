package com.gfs.iyango.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.gfs.iyango.core.designsystem.tokens.BasaltDarkColors
import com.gfs.iyango.core.designsystem.tokens.BasaltLightColors

// ---------------- Basalt Period 统一语义色（浅/深成对，唯一事实来源 [BasaltTokens]） ----------------

/** 应用背景（Basalt Fog Paper / Night Paper）。 */
internal val SemanticAppBackgroundLight = BasaltLightColors.paper
internal val SemanticAppBackgroundDark = BasaltDarkColors.paper

/** 卡片表面（Basalt Pebble / Night Pebble）。 */
internal val SemanticSurfaceLight = BasaltLightColors.pebble
internal val SemanticSurfaceDark = BasaltDarkColors.pebble

/** 次级表面（Basalt Chip / Night Chip）。 */
internal val SemanticSurfaceAltLight = BasaltLightColors.chip
internal val SemanticSurfaceAltDark = BasaltDarkColors.chip

/** 一级文字（Basalt Ink）。 */
internal val SemanticTextPrimaryLight = BasaltLightColors.ink
internal val SemanticTextPrimaryDark = BasaltDarkColors.ink

/** 二级文字（WCAG AA 校准）。 */
internal val SemanticTextSecondaryLight = BasaltLightColors.secondary
internal val SemanticTextSecondaryDark = BasaltDarkColors.secondary

/** 三级文字（WCAG AA 校准）。 */
internal val SemanticTextTertiaryLight = BasaltLightColors.tertiary
internal val SemanticTextTertiaryDark = BasaltDarkColors.tertiary

/** 边框（Basalt Outline）。 */
internal val SemanticBorderLight = BasaltLightColors.outline
internal val SemanticBorderDark = BasaltDarkColors.outline

/** 分隔线（Basalt Hairline）。 */
internal val SemanticDividerLight = BasaltLightColors.hairline
internal val SemanticDividerDark = BasaltDarkColors.hairline

/** 错误色（浅色 #C93520 配纯白 ≥ 5.2:1，深色 #FF6B5B 配深墨）。 */
internal val SemanticErrorLight = BasaltLightColors.error
internal val SemanticErrorDark = BasaltDarkColors.error
internal val SemanticOnErrorLight = BasaltLightColors.onError
internal val SemanticOnErrorDark = BasaltDarkColors.onError

/**
 * 亮色配色方案（Basalt Period 雾灰纸面 + 纯白鹅卵石 + 显式 5 级中性 surfaceContainer，
 * 杜绝 Material 3 默认薰衣草紫基底色渗出）。
 */
val IYangoLightColorScheme: ColorScheme = lightColorScheme(
    primary = BasaltLightColors.basalt,
    onPrimary = BasaltLightColors.onBasalt,
    primaryContainer = BasaltLightColors.chip,
    onPrimaryContainer = BasaltLightColors.ink,
    secondary = Color(0xFF4B4E52),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = BasaltLightColors.chip,
    onSecondaryContainer = BasaltLightColors.ink,
    tertiary = Color(0xFF6A589C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFECE6F8),
    onTertiaryContainer = Color(0xFF281A4A),
    error = SemanticErrorLight,
    onError = SemanticOnErrorLight,
    errorContainer = BasaltLightColors.errorContainer,
    onErrorContainer = BasaltLightColors.onErrorContainer,
    background = SemanticAppBackgroundLight,
    onBackground = SemanticTextPrimaryLight,
    surface = SemanticSurfaceLight,
    onSurface = SemanticTextPrimaryLight,
    surfaceVariant = SemanticSurfaceAltLight,
    onSurfaceVariant = SemanticTextSecondaryLight,
    surfaceContainerLowest = BasaltLightColors.surfaceContainerLowest,
    surfaceContainerLow = BasaltLightColors.surfaceContainerLow,
    surfaceContainer = BasaltLightColors.surfaceContainer,
    surfaceContainerHigh = BasaltLightColors.surfaceContainerHigh,
    surfaceContainerHighest = BasaltLightColors.surfaceContainerHighest,
    outline = SemanticBorderLight,
    outlineVariant = SemanticDividerLight,
    scrim = Color(0xFF000000),
    inverseSurface = BasaltLightColors.basalt,
    inverseOnSurface = BasaltLightColors.onBasalt,
    inversePrimary = BasaltDarkColors.ink,
    surfaceTint = Color.Transparent,
)

/**
 * 暗色配色方案（Basalt Night Paper #111213 + Night Pebble #1C1D1F + 显式 5 级中性 surfaceContainer）。
 */
val IYangoDarkColorScheme: ColorScheme = darkColorScheme(
    primary = BasaltDarkColors.basalt,
    onPrimary = BasaltDarkColors.onBasalt,
    primaryContainer = BasaltDarkColors.chip,
    onPrimaryContainer = BasaltDarkColors.ink,
    secondary = Color(0xFFC2C5C8),
    onSecondary = Color(0xFF161718),
    secondaryContainer = BasaltDarkColors.chip,
    onSecondaryContainer = BasaltDarkColors.ink,
    tertiary = Color(0xFFCBB8F5),
    onTertiary = Color(0xFF2A1952),
    tertiaryContainer = Color(0xFF3E3160),
    onTertiaryContainer = Color(0xFFECE6F8),
    error = SemanticErrorDark,
    onError = SemanticOnErrorDark,
    errorContainer = BasaltDarkColors.errorContainer,
    onErrorContainer = BasaltDarkColors.onErrorContainer,
    background = SemanticAppBackgroundDark,
    onBackground = SemanticTextPrimaryDark,
    surface = SemanticSurfaceDark,
    onSurface = SemanticTextPrimaryDark,
    surfaceVariant = SemanticSurfaceAltDark,
    onSurfaceVariant = SemanticTextSecondaryDark,
    surfaceContainerLowest = BasaltDarkColors.surfaceContainerLowest,
    surfaceContainerLow = BasaltDarkColors.surfaceContainerLow,
    surfaceContainer = BasaltDarkColors.surfaceContainer,
    surfaceContainerHigh = BasaltDarkColors.surfaceContainerHigh,
    surfaceContainerHighest = BasaltDarkColors.surfaceContainerHighest,
    outline = SemanticBorderDark,
    outlineVariant = SemanticDividerDark,
    scrim = Color(0xFF000000),
    inverseSurface = BasaltDarkColors.ink,
    inverseOnSurface = BasaltDarkColors.paper,
    inversePrimary = BasaltLightColors.basalt,
    surfaceTint = Color.Transparent,
)

/**
 * 课程色板：课程块与圆点标记从该色板取色（13 色顺序稳定）。
 */
object CoursePalette {

    /** 全部课程色，只读列表。 */
    val colors: List<Color> = listOf(
        Color(0xFF3E7BFA), // 蓝
        Color(0xFF0A59F7), // 亮蓝
        Color(0xFF2BB673), // 绿
        Color(0xFFF2A03D), // 橙
        Color(0xFFF2634E), // 红
        Color(0xFF8B6BF0), // 紫
        Color(0xFF2BB2B2), // 青绿
        Color(0xFF2E9FD9), // 天青
        Color(0xFFEE5A96), // 粉
        Color(0xFF5E6AD2), // 靛蓝
        Color(0xFF7C9B3F), // 橄榄绿
        Color(0xFFB08050), // 棕
        Color(0xFF7A8794), // 灰
    )

    /** 按下标循环取色。 */
    fun paletteColor(index: Int): Color {
        val size = colors.size
        return colors[((index % size) + size) % size]
    }
}
