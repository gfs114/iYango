package com.gfs.iyango.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gfs.iyango.core.designsystem.tokens.BasaltDarkColors
import com.gfs.iyango.core.designsystem.tokens.BasaltLightColors
import com.gfs.iyango.core.designsystem.tokens.BasaltShapes
import com.gfs.iyango.core.designsystem.tokens.Dimens
import com.gfs.iyango.core.designsystem.tokens.LocalBasaltColors

/** 染背景透明度：背景 = accent 与基底按 8% 混合。 */
private const val TintBackgroundAlpha = 0.08f

/** 三级文字覆盖色（用于灰字可读性增强，null 时走各端默认）。 */
val LocalTertiaryTextColor = staticCompositionLocalOf<Color?> { null }

/**
 * iYango 应用主题：基于 [BasaltLightColors] / [BasaltDarkColors] 统一令牌组装配色、形状与排版，
 * 并通过 [LocalBrand] 与 [LocalBasaltColors] 向全应用注入品牌与材质语义。
 */
@Composable
fun IYangoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentHex: String? = null,
    dynamicColor: Boolean = false,
    tintBackground: Boolean = false,
    fontFamily: FontFamily? = null,
    fontScaleFactor: Float = 1.0f,
    secondaryTextColorOverride: Color? = null,
    tertiaryTextColorOverride: Color? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dynamicAccent = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        runCatching {
            if (darkTheme) dynamicDarkColorScheme(context).primary
            else dynamicLightColorScheme(context).primary
        }.getOrNull()
    } else {
        null
    }
    val accent = dynamicAccent
        ?: accentHex?.let { parseHexColor(it) }
        ?: accentPresetColor(AccentPreset.CLASSIC, darkTheme)
    val basaltTokens = if (darkTheme) BasaltDarkColors else BasaltLightColors
    val brand = brandColorsOf(accent, darkTheme)
    val colorScheme = buildColorScheme(darkTheme, accent, brand, tintBackground, secondaryTextColorOverride)
    val typography = buildIYangoTypography(fontFamily, fontScaleFactor)
    CompositionLocalProvider(
        LocalBrand provides brand,
        LocalBasaltColors provides basaltTokens,
        LocalTertiaryTextColor provides tertiaryTextColorOverride,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = BasaltShapes,
            typography = typography,
            content = content,
        )
    }
}

/**
 * 组装配色方案：所有语义槽位与 5 级 surfaceContainer 均来自 [BasaltLightColors] / [BasaltDarkColors]，
 * 且 `onPrimaryContainer` 走 WCAG ≥ 4.5:1 校准后的 [BrandColors.onBrandSoft]。
 */
private fun buildColorScheme(
    darkTheme: Boolean,
    accent: Color,
    brand: BrandColors,
    tintBackground: Boolean,
    secondaryTextColorOverride: Color? = null,
): ColorScheme {
    val base = if (darkTheme) IYangoDarkColorScheme else IYangoLightColorScheme
    val tokens = if (darkTheme) BasaltDarkColors else BasaltLightColors
    val background = if (tintBackground) {
        accent.copy(alpha = TintBackgroundAlpha).compositeOver(tokens.paper)
    } else {
        tokens.paper
    }
    return base.copy(
        primary = accent,
        onPrimary = brand.onBrand,
        primaryContainer = brand.brandSoft,
        // 在 15% 洗色底上保证 WCAG ≥ 4.5:1（浅色自动加深同色相，不再出现 3.18:1 淡字）。
        onPrimaryContainer = brand.onBrandSoft,
        surfaceTint = Color.Transparent,
        background = background,
        onBackground = tokens.ink,
        surface = tokens.pebble,
        onSurface = tokens.ink,
        surfaceVariant = tokens.chip,
        onSurfaceVariant = secondaryTextColorOverride ?: tokens.secondary,
        surfaceContainerLowest = tokens.surfaceContainerLowest,
        surfaceContainerLow = tokens.surfaceContainerLow,
        surfaceContainer = tokens.surfaceContainer,
        surfaceContainerHigh = tokens.surfaceContainerHigh,
        surfaceContainerHighest = tokens.surfaceContainerHighest,
        outline = tokens.outline,
        outlineVariant = tokens.hairline,
        error = tokens.error,
        onError = tokens.onError,
        errorContainer = tokens.errorContainer,
        onErrorContainer = tokens.onErrorContainer,
    )
}

/** 预览专用主题：固定明/暗模式供 @Preview 包裹内容，不参与运行时。 */
@Composable
fun IYangoThemePreview(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    IYangoTheme(darkTheme = darkTheme, content = content)
}

@Preview(name = "色板 - 亮色", showBackground = true)
@Composable
private fun ThemePaletteLightPreview() {
    IYangoThemePreview(darkTheme = false) {
        Surface {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(Dimens.spacingL),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(CoursePalette.colors.size) { index ->
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(CoursePalette.paletteColor(index)),
                    )
                }
            }
        }
    }
}

@Preview(name = "色板 - 暗色", showBackground = true)
@Composable
private fun ThemePaletteDarkPreview() {
    IYangoThemePreview(darkTheme = true) {
        Surface {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(Dimens.spacingL),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(CoursePalette.colors.size) { index ->
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(CoursePalette.paletteColor(index)),
                    )
                }
            }
        }
    }
}

@Composable
private fun AccentPresetPreviewContent(darkTheme: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimens.spacingL),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingM),
    ) {
        AccentPreset.entries.forEach { preset ->
            IYangoTheme(
                darkTheme = darkTheme,
                accentHex = if (darkTheme) preset.dark else preset.light,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(LocalBrand.current.accent),
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacingS))
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(LocalBrand.current.brandSoft)
                            .padding(horizontal = Dimens.spacingS, vertical = Dimens.spacingXs),
                    ) {
                        Text(
                            text = "第 3 周",
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalBrand.current.onBrandSoft,
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "主题色预设 - 亮色", showBackground = true)
@Composable
private fun AccentPresetsLightPreview() {
    IYangoThemePreview(darkTheme = false) {
        Surface {
            AccentPresetPreviewContent(darkTheme = false)
        }
    }
}

@Preview(name = "主题色预设 - 暗色", showBackground = true)
@Composable
private fun AccentPresetsDarkPreview() {
    IYangoThemePreview(darkTheme = true) {
        Surface {
            AccentPresetPreviewContent(darkTheme = true)
        }
    }
}
