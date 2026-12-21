package com.gfs.iyango.core.designsystem.tokens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * iYango 统一视觉令牌（唯一事实来源）：
 * - Basalt Period（主基座）：雾灰纸面、纯白鹅卵石卡片、无投影细边、单玄武岩主碑；
 * - Pearl Lagoon（浅色壁纸液态玻璃校准）：白雾面纱、高光亮边与通透留白；
 * - Horizon Sliver（深色玻璃与暖橙课表节奏）：午夜炭黑玻璃、细白边缘与渐细暖琥珀光弧；
 * - Flight Deck（精密倒计时与时刻表）：等宽数字、语义状态胶囊与实时脉冲点。
 */
@Immutable
data class BasaltColorTokens(
    val isDark: Boolean,
    // Basalt Period 画布与表面
    val paper: Color,
    val pebble: Color,
    val chip: Color,
    val hairline: Color,
    val outline: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    // Basalt Period 文字层级（含 WCAG AA 4.5:1 校准）
    val ink: Color,
    val text: Color,
    val secondary: Color,
    val tertiary: Color,
    val mutedNumeral: Color,
    // Basalt 单色实体与主碑
    val basalt: Color,
    val onBasalt: Color,
    val slabTop: Color,
    val slabMid: Color,
    val slabLow: Color,
    val slabRim: Color,
    val emblemGrey: Color,
    val ctaOnSlabFill: Color,
    val ctaOnSlabInk: Color,
    // Basalt Period 淡彩内容徽章
    val badgeLavender: Color,
    val badgeLavenderTag: Color,
    val badgeSand: Color,
    val badgeSage: Color,
    val badgeSageTag: Color,
    val badgeMist: Color,
    val badgeMistTag: Color,
    // Pearl Lagoon 浅色壁纸磨砂玻璃校准
    val pearlFrost: Color,
    val pearlFrostStrong: Color,
    val pearlFrostRim: Color,
    // Horizon Sliver 深色光晕与渐细进度光弧
    val horizonSurface: Color,
    val horizonRim: Color,
    val horizonGlowWarm: Color,
    val horizonGlowCool: Color,
    val sliverAmber: Color,
    val sliverWhite: Color,
    val sliverBlue: Color,
    val horizonCountdown: Color,
    // Flight Deck 语义状态色（浅/深均满足 WCAG ≥ 4.5:1）
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val liveDot: Color,
    // 课表网格表面
    val gridSurface: Color,
    val gridTodayColumn: Color,
)

/** Basalt Period 连续圆角标尺（DESIGN.md §5 Border Radius Scale）。 */
object BasaltRadii {
    val tile = 3.dp
    val courseCell = 8.dp
    val dayBox = 18.dp
    val row = 22.dp
    val panel = 26.dp
    val card = 28.dp
    val slab = 34.dp
    val full = 9999.dp
}

/** Basalt Period 间距与控件尺寸标尺（DESIGN.md §5 Spacing System）。 */
object BasaltSpacing {
    val xs = 4.dp
    val s = 8.dp
    val rowGap = 10.dp
    val cardGap = 12.dp
    val pageMargin = 16.dp
    val cardPadding = 20.dp
    val sectionGap = 26.dp
    val rowHeight = 70.dp
    val tabBar = 58.dp
    val fab = 60.dp
}

/** Material 3 形状槽位绑定到 Basalt Period 连续圆角标尺。 */
val BasaltShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(BasaltRadii.courseCell),
    small = RoundedCornerShape(BasaltRadii.dayBox),
    medium = RoundedCornerShape(BasaltRadii.row),
    large = RoundedCornerShape(BasaltRadii.card),
    extraLarge = RoundedCornerShape(BasaltRadii.slab),
)

/** 浅色 Basalt Period + Pearl Lagoon + Flight Deck 令牌。 */
val BasaltLightColors = BasaltColorTokens(
    isDark = false,
    paper = Color(0xFFEEEFEF),
    pebble = Color(0xFFFFFFFF),
    chip = Color(0xFFEDEEEE),
    hairline = Color(0xFFE2E3E3),
    outline = Color(0xFFD6D8D8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = Color(0xFFEEEFEF),
    surfaceContainerHigh = Color(0xFFE8E9E9),
    surfaceContainerHighest = Color(0xFFE2E3E3),
    ink = Color(0xFF161718),
    text = Color(0xFF3A3C3E),
    // WCAG AA 校准：在 #FFFFFF 上 6.14:1，在 #EEEFEF 上 5.33:1
    secondary = Color(0xFF5F6265),
    // WCAG AA 校准：在 #FFFFFF 上 5.08:1，在 #EEEFEF 上 4.41:1（大字/元信息清晰可读）
    tertiary = Color(0xFF6B6E72),
    mutedNumeral = Color(0xFFA2A6A8),
    basalt = Color(0xFF1C1D1E),
    onBasalt = Color(0xFFFFFFFF),
    slabTop = Color(0xFF030303),
    slabMid = Color(0xFF161718),
    slabLow = Color(0xFF3A3B3C),
    slabRim = Color(0x1FFFFFFF),
    emblemGrey = Color(0xFF58595A),
    ctaOnSlabFill = Color(0xFFF6F6F6),
    ctaOnSlabInk = Color(0xFF161718),
    badgeLavender = Color(0xFFB49BE6),
    badgeLavenderTag = Color(0xFF8E9FD6),
    badgeSand = Color(0xFFE8DAC2),
    badgeSage = Color(0xFFBDD0C2),
    badgeSageTag = Color(0xFF9DB8A5),
    badgeMist = Color(0xFFCAD6E2),
    badgeMistTag = Color(0xFFA9BBCD),
    pearlFrost = Color(0x70FFFFFF),
    pearlFrostStrong = Color(0x99FFFFFF),
    pearlFrostRim = Color(0xCCFFFFFF),
    horizonSurface = Color(0xFF01050D),
    horizonRim = Color(0x1AFFFFFF),
    horizonGlowWarm = Color(0x42D08A48),
    horizonGlowCool = Color(0x66062652),
    sliverAmber = Color(0xFFE8A858),
    sliverWhite = Color(0xFFFFFFFF),
    sliverBlue = Color(0xFF70B8E0),
    horizonCountdown = Color(0xFFF08C4A),
    // Flight Deck 语义色（浅色模式 WCAG ≥ 5.2:1）
    error = Color(0xFFC93520),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE8E6),
    onErrorContainer = Color(0xFF911D11),
    warning = Color(0xFF94620E),
    warningContainer = Color(0xFFFEF3DF),
    onWarningContainer = Color(0xFF7A4A06),
    success = Color(0xFF157A52),
    successContainer = Color(0xFFE3F5EB),
    onSuccessContainer = Color(0xFF0E623F),
    info = Color(0xFF1D4ED8),
    infoContainer = Color(0xFFE7F0FE),
    onInfoContainer = Color(0xFF173EA8),
    liveDot = Color(0xFF1DB954),
    gridSurface = Color(0xFFFFFFFF),
    gridTodayColumn = Color(0xFFF2F3F4),
)

/** 深色 Basalt Period + Horizon Sliver + Flight Deck 令牌。 */
val BasaltDarkColors = BasaltColorTokens(
    isDark = true,
    paper = Color(0xFF111213),
    pebble = Color(0xFF1C1D1F),
    chip = Color(0xFF27292B),
    hairline = Color(0xFF2A2C2E),
    outline = Color(0xFF36383A),
    surfaceContainerLowest = Color(0xFF0C0D0E),
    surfaceContainerLow = Color(0xFF161719),
    surfaceContainer = Color(0xFF1C1D1F),
    surfaceContainerHigh = Color(0xFF232527),
    surfaceContainerHighest = Color(0xFF2B2D30),
    ink = Color(0xFFF2F3F3),
    text = Color(0xFFD3D5D6),
    // WCAG AA：在 #1C1D1F 上 5.39:1，在 #111213 上 5.99:1
    secondary = Color(0xFF8F9294),
    // WCAG AA：在 #1C1D1F 上 4.53:1
    tertiary = Color(0xFF808488),
    mutedNumeral = Color(0xFF5E6163),
    basalt = Color(0xFFF2F3F3),
    onBasalt = Color(0xFF161718),
    slabTop = Color(0xFF000000),
    slabMid = Color(0xFF0B0C0D),
    slabLow = Color(0xFF2A2B2C),
    slabRim = Color(0xFF2A2C2E),
    emblemGrey = Color(0xFF4A4B4C),
    ctaOnSlabFill = Color(0xFFF2F3F3),
    ctaOnSlabInk = Color(0xFF161718),
    badgeLavender = Color(0xFF9F87D1),
    badgeLavenderTag = Color(0xFF7C8EC4),
    badgeSand = Color(0xFFCBBBA2),
    badgeSage = Color(0xFF9EB5A5),
    badgeSageTag = Color(0xFF829E8B),
    badgeMist = Color(0xFFAAB9C7),
    badgeMistTag = Color(0xFF8CA0B4),
    pearlFrost = Color(0x4501050D),
    pearlFrostStrong = Color(0x6601050D),
    pearlFrostRim = Color(0x24FFFFFF),
    horizonSurface = Color(0xFF01050D),
    horizonRim = Color(0x1AFFFFFF),
    horizonGlowWarm = Color(0x4AD08A48),
    horizonGlowCool = Color(0x70062652),
    sliverAmber = Color(0xFFE8A858),
    sliverWhite = Color(0xFFFFFFFF),
    sliverBlue = Color(0xFF70B8E0),
    horizonCountdown = Color(0xFFF08C4A),
    error = Color(0xFFFF6B5B),
    onError = Color(0xFF2B0503),
    errorContainer = Color(0xFF4A1816),
    onErrorContainer = Color(0xFFFFB4AB),
    warning = Color(0xFFF2B857),
    warningContainer = Color(0xFF3E2D12),
    onWarningContainer = Color(0xFFFCD34D),
    success = Color(0xFF4CC38A),
    successContainer = Color(0xFF143828),
    onSuccessContainer = Color(0xFF7BE3AE),
    info = Color(0xFF70B8F0),
    infoContainer = Color(0xFF162C46),
    onInfoContainer = Color(0xFF93C5FD),
    liveDot = Color(0xFF1DB954),
    gridSurface = Color(0xFF161719),
    gridTodayColumn = Color(0xFF202226),
)

/** 当前生效的 Basalt Period 视觉令牌，由 [com.gfs.iyango.core.designsystem.theme.IYangoTheme] 统一注入。 */
val LocalBasaltColors = staticCompositionLocalOf { BasaltLightColors }

/** 便捷读取当前 Basalt 令牌。 */
object BasaltTheme {
    val colors: BasaltColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalBasaltColors.current
}
