package com.gfs.iyango.core.designsystem.tokens

import androidx.compose.ui.unit.dp

/**
 * 尺寸 token：间距与圆角统一取值，映射至 [BasaltRadii] 与 [BasaltSpacing]，避免魔法数字散落。
 */
object Dimens {

    /** 超小间距。 */
    val spacingXs = BasaltSpacing.xs

    /** 小间距。 */
    val spacingS = BasaltSpacing.s

    /** 行间距（Pebble Row 间隙）。 */
    val spacingRow = BasaltSpacing.rowGap

    /** 中等间距（卡片间隙）。 */
    val spacingM = BasaltSpacing.cardGap

    /** 大间距（页面边距）。 */
    val spacingL = BasaltSpacing.pageMargin

    /** 卡片内边距（Basalt Period Pebble Card）。 */
    val cardPadding = BasaltSpacing.cardPadding

    /** 超大间距（区块间隔）。 */
    val spacingXl = BasaltSpacing.sectionGap

    /** 卡片圆角（Basalt Period Pebble Card：28dp）。 */
    val cardCorner = BasaltRadii.card

    /** 列表行圆角（Basalt Period Pebble Row：22dp）。 */
    val rowCorner = BasaltRadii.row

    /** 描边面板圆角（Basalt Period Panel：26dp）。 */
    val panelCorner = BasaltRadii.panel

    /** 首页玄武岩主碑圆角（Basalt Period Slab：34dp）。 */
    val slabCorner = BasaltRadii.slab

    /** 课程块（课表格子）圆角。 */
    val courseCellCorner = BasaltRadii.courseCell
}
