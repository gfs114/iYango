package com.gfs.iyango.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/** Material3 默认排版，作为微调基准，不引入额外硬编码字体文件。 */
private val Default = Typography()

/** 等宽数字（Flight Deck / Basalt Period 精密时刻与统计数字通用，避免跳动与错位）。 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * iYango 排版规范（融合 Basalt Period 权重节奏 + Flight Deck 精密数字 + 中文清晰层级）：
 * - displaySmall：32sp Bold（Basalt Slab 焦点大标题）；
 * - headlineMedium：26sp Bold（成绩核心指标与强焦点数字）；
 * - headlineSmall：22sp Bold（卡片关键数据与倒计时）；
 * - titleLarge：21sp Bold（顶栏标题与 Basalt 区块标题）；
 * - titleMedium：17sp SemiBold（课程名 / 卡片子标题）；
 * - titleSmall：15sp SemiBold（小节与紧凑标题）；
 * - bodyLarge：16sp Regular（主要列表行标题）；
 * - bodyMedium：15sp / 22sp Regular（正文基线，保持单测缩放比例一致）；
 * - bodySmall：13.5sp / 19sp Regular（元信息与副行）；
 * - labelLarge：15sp SemiBold（胶囊主操作按钮）；
 * - labelMedium：12.5sp Medium（状态胶囊与标签）；
 * - labelSmall：11.5sp Medium（日期、次级元信息）。
 */
val IYangoTypography: Typography = Typography(
    displaySmall = Default.displaySmall.copy(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = Default.headlineMedium.copy(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = Default.headlineSmall.copy(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = Default.titleLarge.copy(
        fontSize = 21.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = Default.titleMedium.copy(
        fontSize = 17.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    titleSmall = Default.titleSmall.copy(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    bodyLarge = Default.bodyLarge.copy(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = Default.bodyMedium.copy(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    bodySmall = Default.bodySmall.copy(
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.sp,
    ),
    labelLarge = Default.labelLarge.copy(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    labelMedium = Default.labelMedium.copy(
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = Default.labelSmall.copy(
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp,
    ),
)

private fun TextStyle.applyFontAndScale(fontFamily: FontFamily?, scale: Float): TextStyle = copy(
    fontFamily = fontFamily ?: this.fontFamily,
    fontSize = if (fontSize.isSp) fontSize * scale else fontSize,
    lineHeight = if (lineHeight.isSp) lineHeight * scale else lineHeight,
)

/** 根据自定义字体与全局字号缩放生成 [Typography]，未 customization 时直接返回 [IYangoTypography]。 */
fun buildIYangoTypography(
    fontFamily: FontFamily? = null,
    fontScaleFactor: Float = 1.0f,
): Typography {
    if (fontFamily == null && abs(fontScaleFactor - 1.0f) < 0.001f) {
        return IYangoTypography
    }
    val scale = fontScaleFactor.coerceIn(0.85f, 1.30f)
    return Typography(
        displayLarge = IYangoTypography.displayLarge.applyFontAndScale(fontFamily, scale),
        displayMedium = IYangoTypography.displayMedium.applyFontAndScale(fontFamily, scale),
        displaySmall = IYangoTypography.displaySmall.applyFontAndScale(fontFamily, scale),
        headlineLarge = IYangoTypography.headlineLarge.applyFontAndScale(fontFamily, scale),
        headlineMedium = IYangoTypography.headlineMedium.applyFontAndScale(fontFamily, scale),
        headlineSmall = IYangoTypography.headlineSmall.applyFontAndScale(fontFamily, scale),
        titleLarge = IYangoTypography.titleLarge.applyFontAndScale(fontFamily, scale),
        titleMedium = IYangoTypography.titleMedium.applyFontAndScale(fontFamily, scale),
        titleSmall = IYangoTypography.titleSmall.applyFontAndScale(fontFamily, scale),
        bodyLarge = IYangoTypography.bodyLarge.applyFontAndScale(fontFamily, scale),
        bodyMedium = IYangoTypography.bodyMedium.applyFontAndScale(fontFamily, scale),
        bodySmall = IYangoTypography.bodySmall.applyFontAndScale(fontFamily, scale),
        labelLarge = IYangoTypography.labelLarge.applyFontAndScale(fontFamily, scale),
        labelMedium = IYangoTypography.labelMedium.applyFontAndScale(fontFamily, scale),
        labelSmall = IYangoTypography.labelSmall.applyFontAndScale(fontFamily, scale),
    )
}
