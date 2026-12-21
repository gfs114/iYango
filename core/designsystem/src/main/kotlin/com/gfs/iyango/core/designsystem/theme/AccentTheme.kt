package com.gfs.iyango.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.gfs.iyango.core.designsystem.tokens.BasaltDarkColors
import com.gfs.iyango.core.designsystem.tokens.BasaltLightColors

/**
 * 主题色预设：6 组浅/深成对的强调色（含 WCAG AA 4.5:1 明度校准）。
 *
 * @param label 中文展示名，供设置页直接展示。
 * @param light 浅色模式下的 #RRGGBB 强调色（白底及实心白字均 ≥ 4.5:1）。
 * @param dark 深色模式下的 #RRGGBB 强调色（深底及实心黑墨均 ≥ 4.5:1）。
 */
enum class AccentPreset(val label: String, val light: String, val dark: String) {
    CLASSIC("经典橙", "#C2410C", "#F08C4A"),
    AZURE("远峰蓝", "#2563EB", "#5B9BFF"),
    FOREST("松石绿", "#0B7A53", "#3DD68C"),
    VIOLET("暮山紫", "#6D4AE0", "#A78BFA"),
    SAKURA("樱语粉", "#D1206E", "#F472B6"),
    LAKE("湖光青", "#0B748A", "#2AC9DB");
}

/**
 * 品牌色四元组：
 * - [accent]：强调色本身；
 * - [onBrand]：实心强调色底上的高对比墨色；
 * - [brandSoft]：15% 洗色底（胶囊/浅底容器）；
 * - [onBrandSoft]：在 [brandSoft] 浅底容器上保证 WCAG ≥ 4.5:1 的文字/图标色。
 */
data class BrandColors(
    val accent: Color,
    val onBrand: Color,
    val brandSoft: Color,
    val onBrandSoft: Color = accent,
)

/**
 * 品牌色 CompositionLocal：由 [IYangoTheme] 统一提供。
 *
 * 默认值取经典橙浅色派生，保证未包主题时读值不崩溃（预览/工具场景兜底）。
 */
val LocalBrand: ProvidableCompositionLocal<BrandColors> = staticCompositionLocalOf {
    brandColorsOf(accentPresetColor(AccentPreset.CLASSIC, darkTheme = false), darkTheme = false)
}

/** 便捷读取当前品牌色，等价于 `LocalBrand.current`。 */
@Composable
fun rememberBrand(): BrandColors = LocalBrand.current

// ---------------- 内部派生逻辑（同包内使用，不对外承诺） ----------------

/** brandSoft 洗色透明度（≈ 0x26 / 255）。 */
private const val BrandSoftAlpha = 0.15f

/** WCAG AA 正文最小对比度门槛（留 0.1 余量防浮点误差）。 */
private const val WcagMinNormalTextContrast = 4.6f

/** 浅色模式黑墨（对齐 Basalt Period Ink）。 */
private val InkOnBrandLight = BasaltLightColors.ink

/** 深色模式黑墨（对齐 Basalt Period Night Paper）。 */
private val InkOnBrandDark = BasaltDarkColors.paper

/**
 * 解析 #RRGGBB 颜色，容忍大小写与 # 前缀缺失；非法输入返回 null。
 */
internal fun parseHexColor(hex: String): Color? {
    val normalized = hex.trim().removePrefix("#").uppercase()
    if (normalized.length != 6) return null
    val value = normalized.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or value)
}

/**
 * 取预设强调色：深色用 preset.dark，浅色用 preset.light。
 */
internal fun accentPresetColor(preset: AccentPreset, darkTheme: Boolean): Color =
    parseHexColor(if (darkTheme) preset.dark else preset.light)
        ?: parseHexColor(preset.light)
        ?: Color(0xFFC2410C)

/**
 * 在任意底色上选取高对比墨色（按 WCAG 相对亮度比较黑墨与白字）。
 */
fun inkOnColor(background: Color, darkTheme: Boolean): Color {
    val ink = if (darkTheme) InkOnBrandDark else InkOnBrandLight
    return if (contrastRatio(background, ink) >= contrastRatio(background, Color.White)) {
        ink
    } else {
        Color.White
    }
}

/**
 * 在 15% 洗色底（`brandSoft` 叠加在卡片表面上）计算满足 WCAG AA（≥ 4.5:1）的文字/图标色。
 *
 * 若原强调色已达标则直接保留原色；若未达标，则沿原色相向深墨（浅色模式）或浅白（深色模式）
 * 线性收敛至刚好越过 4.6:1，兼顾品牌色相与可读性。
 */
fun accentOnSoftContainer(
    accent: Color,
    darkTheme: Boolean,
    surface: Color = if (darkTheme) BasaltDarkColors.pebble else BasaltLightColors.pebble,
    softAlpha: Float = BrandSoftAlpha,
): Color {
    val effectiveBg = accent.copy(alpha = softAlpha).compositeOver(surface)
    if (contrastRatio(accent, effectiveBg) >= WcagMinNormalTextContrast) {
        return accent
    }
    val target = if (darkTheme) BasaltDarkColors.ink else BasaltLightColors.ink
    var low = 0f
    var high = 1f
    repeat(10) {
        val mid = (low + high) * 0.5f
        val candidate = lerp(accent, target, mid)
        if (contrastRatio(candidate, effectiveBg) >= WcagMinNormalTextContrast) {
            high = mid
        } else {
            low = mid
        }
    }
    return lerp(accent, target, high)
}

/** WCAG 2.x 对比度（1:1 ~ 21:1）。 */
internal fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    val lighter = maxOf(la, lb)
    val darker = minOf(la, lb)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * 由强调色派生品牌色四元组（WCAG 选墨 + 15% 洗色底 + 洗色底高对比文字色）。
 */
internal fun brandColorsOf(accent: Color, darkTheme: Boolean): BrandColors {
    val onBrand = inkOnColor(accent, darkTheme)
    val onBrandSoft = accentOnSoftContainer(accent, darkTheme)
    return BrandColors(
        accent = accent,
        onBrand = onBrand,
        brandSoft = accent.copy(alpha = BrandSoftAlpha),
        onBrandSoft = onBrandSoft,
    )
}
