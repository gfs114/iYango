package com.gfs.iyango.feature.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gfs.iyango.core.designsystem.liquidglass.LocalGlassHasWallpaper
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.LocalMotionEnabled
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.designsystem.tokens.BasaltTheme
import com.gfs.iyango.core.domain.ThemeSettings
import com.gfs.iyango.core.model.BottomBarStyle
import com.gfs.iyango.feature.main.liquidglass.LiquidBottomTab
import com.gfs.iyango.feature.main.liquidglass.LiquidBottomTabs
import com.kyant.backdrop.Backdrop

private val LiquidDockHeight = 56.dp
private val LiquidDockBreathing = 8.dp
private val LiquidDockHorizontalMargin = 20.dp

private val MaterialNativeBarHeight = 80.dp
private val ExpressiveFloatingBarHeight = 58.dp
private val ExpressiveFloatingBreathing = 10.dp
private val MinimalCompactBarHeight = 48.dp
private val MinimalCompactBreathing = 8.dp
private val FrostedDockedBarHeight = 62.dp

/** 返回不同底栏样式对应的中文展示名。 */
internal fun bottomBarStyleLabel(style: BottomBarStyle): String = when (style) {
    BottomBarStyle.LIQUID_GLASS -> "液态玻璃胶囊"
    BottomBarStyle.MATERIAL_NATIVE -> "Android 原生"
    BottomBarStyle.EXPRESSIVE_FLOATING -> "悬浮胶囊"
    BottomBarStyle.MINIMAL_COMPACT -> "极简紧凑"
    BottomBarStyle.FROSTED_DOCKED -> "贴底磨砂"
}

/** 按所选底栏样式精确计算页面底部避让高度，避免遮挡课表末行或留出多余空白。 */
internal fun bottomBarFootprint(style: BottomBarStyle, navBarBottom: Dp): Dp = when (style) {
    BottomBarStyle.LIQUID_GLASS -> LiquidDockHeight + navBarBottom + LiquidDockBreathing
    BottomBarStyle.MATERIAL_NATIVE -> MaterialNativeBarHeight + navBarBottom
    BottomBarStyle.EXPRESSIVE_FLOATING -> ExpressiveFloatingBarHeight + navBarBottom + ExpressiveFloatingBreathing
    BottomBarStyle.MINIMAL_COMPACT -> MinimalCompactBarHeight + navBarBottom + MinimalCompactBreathing
    BottomBarStyle.FROSTED_DOCKED -> FrostedDockedBarHeight + navBarBottom
}

/** 仅「液态玻璃」样式需要主壳离屏捕获 `layerBackdrop`，其余样式零离屏开销。 */
internal fun BottomBarStyle.requiresBackdropCapture(): Boolean = this == BottomBarStyle.LIQUID_GLASS

/**
 * 主页面底部导航栏统一调度器：支持 5 套原生/玻璃/极简样式实时热切换。
 */
@Composable
internal fun MainBottomBar(
    style: BottomBarStyle,
    destinations: List<MainDestination>,
    selectedTab: Int,
    selectedTabIndexGetter: () -> Int,
    interactive: Boolean,
    onTabSelected: (Int) -> Unit,
    dockBackdrop: Backdrop?,
    themeSettings: ThemeSettings,
    applySystemInsets: Boolean = true,
    modifier: Modifier = Modifier,
) {
    when (style) {
        BottomBarStyle.LIQUID_GLASS -> {
            if (dockBackdrop != null) {
                LiquidBottomTabs(
                    selectedTabIndex = selectedTabIndexGetter,
                    interactive = interactive,
                    onTabSelected = onTabSelected,
                    backdrop = dockBackdrop,
                    tabsCount = destinations.size,
                    surfaceAlphaLight = themeSettings.dockSurfaceAlphaLight,
                    surfaceAlphaDark = themeSettings.dockSurfaceAlphaDark,
                    glassSettings = themeSettings.dockGlass,
                    modifier = modifier
                        .padding(horizontal = LiquidDockHorizontalMargin)
                        .then(
                            if (applySystemInsets) {
                                Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    destinations.forEachIndexed { index, destination ->
                        LiquidBottomTab(
                            index = index,
                            selected = index == selectedTab,
                        ) {
                            DockTabContent(
                                label = destination.label,
                                icon = destination.icon,
                                selected = index == selectedTab,
                            )
                        }
                    }
                }
            } else {
                // 预览/无 Backdrop 宿主时的轻量化静态液态玻璃胶囊呈现。
                LiquidGlassStaticPreviewBar(
                    destinations = destinations,
                    selectedTab = selectedTab,
                    onTabSelected = onTabSelected,
                    modifier = modifier,
                )
            }
        }

        BottomBarStyle.MATERIAL_NATIVE -> MaterialNativeBottomBar(
            destinations = destinations,
            selectedTab = selectedTab,
            interactive = interactive,
            onTabSelected = onTabSelected,
            applySystemInsets = applySystemInsets,
            modifier = modifier,
        )

        BottomBarStyle.EXPRESSIVE_FLOATING -> ExpressiveFloatingBottomBar(
            destinations = destinations,
            selectedTab = selectedTab,
            interactive = interactive,
            onTabSelected = onTabSelected,
            applySystemInsets = applySystemInsets,
            modifier = modifier,
        )

        BottomBarStyle.MINIMAL_COMPACT -> MinimalCompactBottomBar(
            destinations = destinations,
            selectedTab = selectedTab,
            interactive = interactive,
            onTabSelected = onTabSelected,
            applySystemInsets = applySystemInsets,
            modifier = modifier,
        )

        BottomBarStyle.FROSTED_DOCKED -> FrostedDockedBottomBar(
            destinations = destinations,
            selectedTab = selectedTab,
            interactive = interactive,
            onTabSelected = onTabSelected,
            applySystemInsets = applySystemInsets,
            modifier = modifier,
        )
    }
}

/** 样式 2：Android 原生 Material 3 贴底导航栏。 */
@Composable
private fun MaterialNativeBottomBar(
    destinations: List<MainDestination>,
    selectedTab: Int,
    interactive: Boolean,
    onTabSelected: (Int) -> Unit,
    applySystemInsets: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = LocalBrand.current.accent
    val basalt = BasaltTheme.colors
    val colors = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()

    NavigationBar(
        modifier = modifier.fillMaxWidth(),
        containerColor = basalt.paper,
        tonalElevation = 0.dp,
        windowInsets = if (applySystemInsets) {
            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
        } else {
            WindowInsets(0, 0, 0, 0)
        },
    ) {
        destinations.forEachIndexed { index, destination ->
            val isSelected = index == selectedTab
            NavigationBarItem(
                selected = isSelected,
                enabled = interactive,
                onClick = {
                    if (!isSelected) haptics.perform(AppHaptic.SEGMENT_TICK)
                    onTabSelected(index)
                },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = accent,
                    selectedTextColor = accent,
                    indicatorColor = accent.copy(alpha = 0.16f),
                    unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant,
                ),
            )
        }
    }
}

/** 样式 3：Material 3 Expressive 悬浮纯色胶囊（弹簧滑动高亮胶囊，零模糊离屏开销）。 */
@Composable
private fun ExpressiveFloatingBottomBar(
    destinations: List<MainDestination>,
    selectedTab: Int,
    interactive: Boolean,
    onTabSelected: (Int) -> Unit,
    applySystemInsets: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = LocalBrand.current.accent
    val basalt = BasaltTheme.colors
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalMotionEnabled.current
    val haptics = rememberAppHaptics()
    val pillShape = RoundedCornerShape(29.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (applySystemInsets) {
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 20.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = pillShape,
            color = basalt.pebble,
            shadowElevation = if (basalt.isDark) 0.dp else 8.dp,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(ExpressiveFloatingBarHeight)
                .border(1.dp, basalt.outline.copy(alpha = 0.65f), pillShape),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .selectableGroup(),
            ) {
                val count = destinations.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val targetOffset = slotWidth * selectedTab.coerceIn(0, count - 1)
                val indicatorOffset by if (motionEnabled) {
                    animateDpAsState(
                        targetValue = targetOffset,
                        animationSpec = spring(
                            dampingRatio = 0.78f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "expressiveIndicator",
                    )
                } else {
                    remember(targetOffset) { androidx.compose.runtime.mutableStateOf(targetOffset) }
                }

                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(25.dp))
                        .background(accent.copy(alpha = 0.16f)),
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    destinations.forEachIndexed { index, destination ->
                        val isSelected = index == selectedTab
                        val tint = if (isSelected) accent else colors.onSurfaceVariant
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(25.dp))
                                .selectable(
                                    selected = isSelected,
                                    enabled = interactive,
                                    role = Role.Tab,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        if (!isSelected) haptics.perform(AppHaptic.SEGMENT_TICK)
                                        onTabSelected(index)
                                    },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(21.dp),
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = destination.label,
                                color = tint,
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 样式 4：极简紧凑胶囊（48dp 更矮高度，未选中仅图标、选中项平滑横向展开文字）。 */
@Composable
private fun MinimalCompactBottomBar(
    destinations: List<MainDestination>,
    selectedTab: Int,
    interactive: Boolean,
    onTabSelected: (Int) -> Unit,
    applySystemInsets: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = LocalBrand.current.accent
    val basalt = BasaltTheme.colors
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalMotionEnabled.current
    val haptics = rememberAppHaptics()
    val outerShape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (applySystemInsets) {
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 24.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = outerShape,
            color = basalt.pebble,
            shadowElevation = if (basalt.isDark) 0.dp else 6.dp,
            tonalElevation = 0.dp,
            modifier = Modifier
                .height(MinimalCompactBarHeight)
                .border(1.dp, basalt.outline.copy(alpha = 0.65f), outerShape),
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .selectableGroup()
                    .then(
                        if (motionEnabled) {
                            Modifier.animateContentSize(
                                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                            )
                        } else {
                            Modifier
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                destinations.forEachIndexed { index, destination ->
                    val isSelected = index == selectedTab
                    val tint = if (isSelected) accent else colors.onSurfaceVariant
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(if (isSelected) accent.copy(alpha = 0.16f) else Color.Transparent)
                            .semantics {
                                contentDescription = destination.label
                                selected = isSelected
                            }
                            .selectable(
                                selected = isSelected,
                                enabled = interactive,
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (!isSelected) haptics.perform(AppHaptic.SEGMENT_TICK)
                                    onTabSelected(index)
                                },
                            )
                            .padding(horizontal = if (isSelected) 16.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                        if (motionEnabled) {
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = expandHorizontally(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkHorizontally(tween(160)) + fadeOut(tween(120)),
                            ) {
                                Row {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = destination.label,
                                        color = tint,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        } else if (isSelected) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = destination.label,
                                color = tint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 样式 5：贴底半透明磨砂栏（iOS / MagicOS 风格全宽细顶线，与壁纸自然融合）。 */
@Composable
private fun FrostedDockedBottomBar(
    destinations: List<MainDestination>,
    selectedTab: Int,
    interactive: Boolean,
    onTabSelected: (Int) -> Unit,
    applySystemInsets: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = LocalBrand.current.accent
    val basalt = BasaltTheme.colors
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalMotionEnabled.current
    val hasWallpaper = LocalGlassHasWallpaper.current
    val haptics = rememberAppHaptics()
    val isLight = colors.background.luminance() >= 0.5f
    // 无壁纸时贴合 Basalt Period 纸面底栏；有壁纸时浅色取 Pearl Lagoon 白雾、深色取 Horizon Sliver 炭黑。
    val barBg = when {
        !hasWallpaper -> basalt.paper
        isLight -> Color.White.copy(alpha = 0.80f)
        else -> basalt.horizonSurface.copy(alpha = 0.84f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBg),
    ) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = if (hasWallpaper) basalt.hairline.copy(alpha = 0.65f) else Color.Transparent,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (applySystemInsets) {
                        Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    } else {
                        Modifier
                    },
                )
                .height(FrostedDockedBarHeight)
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEachIndexed { index, destination ->
                val isSelected = index == selectedTab
                val tint = if (isSelected) accent else colors.onSurfaceVariant
                val scale by if (motionEnabled) {
                    animateFloatAsState(
                        targetValue = if (isSelected) 1.06f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                        label = "frostedTabScale$index",
                    )
                } else {
                    remember(isSelected) { androidx.compose.runtime.mutableStateOf(1f) }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = isSelected,
                            enabled = interactive,
                            role = Role.Tab,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (!isSelected) haptics.perform(AppHaptic.SEGMENT_TICK)
                                onTabSelected(index)
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = destination.label,
                        color = tint,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassStaticPreviewBar(
    destinations: List<MainDestination>,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalBrand.current.accent
    val colors = MaterialTheme.colorScheme
    val isLight = colors.background.luminance() >= 0.5f
    val pillShape = RoundedCornerShape(28.dp)
    val haptics = rememberAppHaptics()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(LiquidDockHeight)
                .clip(pillShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            if (isLight) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.16f),
                            if (isLight) Color.White.copy(alpha = 0.52f) else Color.Black.copy(alpha = 0.34f),
                        ),
                    ),
                )
                .border(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = if (isLight) 0.9f else 0.45f),
                            accent.copy(alpha = 0.25f),
                            Color.White.copy(alpha = if (isLight) 0.35f else 0.14f),
                        ),
                    ),
                    shape = pillShape,
                )
                .padding(4.dp)
                .selectableGroup(),
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                destinations.forEachIndexed { index, destination ->
                    val isSelected = index == selectedTab
                    val tint = if (isSelected) accent else colors.onSurfaceVariant
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(if (isSelected) accent.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (!isSelected) haptics.perform(AppHaptic.SEGMENT_TICK)
                                onTabSelected(index)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(21.dp),
                        )
                        Text(
                            text = destination.label,
                            color = tint,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 外观与布局页内的实时可点击底部栏样式预览卡片（纯视觉呈现，零说明小字）。
 */
@Composable
internal fun BottomBarStyleLivePreview(
    style: BottomBarStyle,
    modifier: Modifier = Modifier,
) {
    val accent = LocalBrand.current.accent
    val colors = MaterialTheme.colorScheme
    val previewDestinations = remember {
        listOf(
            MainDestination(route = "today", label = "今日", icon = Icons.Filled.Home),
            MainDestination(route = "schedule", label = "课表", icon = Icons.Filled.DateRange),
            MainDestination(route = "grades", label = "成绩", icon = Icons.Filled.Star),
            MainDestination(route = "mine", label = "我的", icon = Icons.Filled.Person),
        )
    }
    var previewTab by remember { mutableIntStateOf(0) }
    val cardShape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = 0.16f),
                        colors.surfaceContainerLow,
                        accent.copy(alpha = 0.08f),
                    ),
                ),
            )
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), cardShape)
            .clearAndSetSemantics { contentDescription = "底部栏样式预览" },
        contentAlignment = Alignment.BottomCenter,
    ) {
        MainBottomBar(
            style = style,
            destinations = previewDestinations,
            selectedTab = previewTab,
            selectedTabIndexGetter = { previewTab },
            interactive = true,
            onTabSelected = { previewTab = it },
            dockBackdrop = null,
            themeSettings = ThemeSettings(),
            applySystemInsets = false,
            modifier = Modifier.padding(
                bottom = if (style == BottomBarStyle.MATERIAL_NATIVE || style == BottomBarStyle.FROSTED_DOCKED) 0.dp else 8.dp,
            ),
        )
    }
}
