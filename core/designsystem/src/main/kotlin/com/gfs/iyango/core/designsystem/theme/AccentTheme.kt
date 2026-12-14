package com.gfs.iyango.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 主题色预设：6 组浅/深成对的强调色（对应 ui-baseline §1.3）。
 *
 * @param label 中文展示名，供设置页直接展示。
 * @param light 浅色模式下的 #RRGGBB 强调色。
 * @param dark 深色模式下的 #RRGGBB 强调色。
 */
enum class AccentPreset(val label: String, val light: String, val dark: String) {
    CLASSIC("经典橙", "#C2410C", "#F08C4A"),
    AZURE("远峰蓝", "#2563EB", "#5B9BFF"),
    FOREST("松石绿", "#0F8A5F", "#3DD68C"),
    VIOLET("暮山紫", "#6D4AE0", "#A78BFA"),
    SAKURA("樱语粉", "#DB2777", "#F472B6"),
    LAKE("湖光青", "#0E8FA8", "#2AC9DB");
}

/**
 * 品牌色三元组：强调色 + 强调色上的文字墨色 + 15% 洗色底。
 *
 * 派生规则（ui-baseline §1.3）：
 * - onBrand：按 WCAG 相对亮度比较黑墨与白墨，取对比度更高的一个
 *   （黑墨浅色 #182431 / 深色 #0D0D0D，白墨 #FFFFFF）；
 * - brandSoft：accent 以 15% 透明度洗色。
 */
data class BrandColors(val accent: Color, val onBrand: Color, val brandSoft: Color)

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

/** 浅色模式黑墨。 */
private val InkOnBrandLight = Color(0xFF182431)

/** 深色模式黑墨。 */
private val InkOnBrandDark = Color(0xFF0D0D0D)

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
 *
 * 预设常量必然合法，末级兜底仅防手改常量导致的意外。
 */
internal fun accentPresetColor(preset: AccentPreset, darkTheme: Boolean): Color =
    parseHexColor(if (darkTheme) preset.dark else preset.light)
        ?: parseHexColor(preset.light)
        ?: Color(0xFFC2410C)

/**
 * 在任意底色上选取高对比墨色（按 WCAG 相对亮度比较黑墨与白字）。
 *
 * 用于自定义强调色染色的按钮、顶栏文字按钮与选中芯片：这些位置无法依赖
 * Material 的 `onPrimary` 槽位，硬编码白色在高亮度强调色上只有 1.9:1 左右。
 *
 * 早期用 YIQ 亮度阈值判定，在暗色 AZURE/SAKURA/ERROR 一类中低亮强调色上会误选白字
 * （实测仅 2.65–2.80:1），改用真实 WCAG 对比度比较即可根治。
 */
fun inkOnColor(background: Color, darkTheme: Boolean): Color {
    val ink = if (darkTheme) InkOnBrandDark else InkOnBrandLight
    return if (contrastRatio(background, ink) >= contrastRatio(background, Color.White)) {
        ink
    } else {
        Color.White
    }
}

/** WCAG 2.x 对比度（1:1 ~ 21:1）。 */
private fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    val lighter = maxOf(la, lb)
    val darker = minOf(la, lb)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * 由强调色派生品牌色三元组（WCAG 选墨 + 15% 洗色底）。
 */
internal fun brandColorsOf(accent: Color, darkTheme: Boolean): BrandColors {
    val onBrand = inkOnColor(accent, darkTheme)
    return BrandColors(
        accent = accent,
        onBrand = onBrand,
        brandSoft = accent.copy(alpha = BrandSoftAlpha),
    )
}
