package com.gfs.iyango.feature.main.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gfs.iyango.core.designsystem.component.GlassScaffold
import com.gfs.iyango.core.designsystem.component.GlassTopBar
import com.gfs.iyango.core.designsystem.component.GlassTopBarIconButton
import com.gfs.iyango.core.designsystem.component.RefreshNoticeCapsule
import com.gfs.iyango.core.designsystem.component.SectionHeader
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidOutlinedButton
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.domain.QuickTileKind
import com.gfs.iyango.core.domain.WidgetPinKind
import kotlinx.coroutines.delay

private data class WidgetEntryDescriptor(
    val kind: WidgetPinKind,
    val title: String,
    val sizeLabel: String,
)

private val WIDGET_ENTRIES = listOf(
    WidgetEntryDescriptor(WidgetPinKind.NEXT_CLASS_PILL, "下一节课胶囊", "4×1"),
    WidgetEntryDescriptor(WidgetPinKind.PREVIEW, "课程预览", "2×2"),
    WidgetEntryDescriptor(WidgetPinKind.TODAY_SMALL, "今日课程", "4×2"),
    WidgetEntryDescriptor(WidgetPinKind.TODAY_LARGE, "今日课程（大）", "4×4"),
    WidgetEntryDescriptor(WidgetPinKind.RULER, "今日标尺", "4×4"),
    WidgetEntryDescriptor(WidgetPinKind.WEEK, "周课表", "4×4"),
    WidgetEntryDescriptor(WidgetPinKind.EXAM_COUNTDOWN, "考试与倒计时", "4×2"),
)

private data class TileEntryDescriptor(
    val kind: QuickTileKind,
    val title: String,
)

private val TILE_ENTRIES = listOf(
    TileEntryDescriptor(QuickTileKind.NEXT_CLASS, "下节课"),
    TileEntryDescriptor(QuickTileKind.AI_ASSISTANT, "AI 助理"),
)

@Composable
fun SystemEntriesScreen(
    onBack: () -> Unit,
    viewModel: SystemEntriesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()

    LaunchedEffect(Unit) {
        viewModel.refreshSupport()
    }

    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(2_400L)
            viewModel.consumeNotice()
        }
    }

    GlassScaffold(
        topBar = {
            GlassTopBar(
                title = "小组件与快捷磁贴",
                navigationIcon = {
                    GlassTopBarIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        containerColor = Color.Transparent,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                SectionHeader(title = "桌面小组件")
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    material = GlassMaterial.CONTENT,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        WIDGET_ENTRIES.forEachIndexed { index, item ->
                            SystemEntryRow(
                                title = item.title,
                                secondary = item.sizeLabel,
                                actionLabel = if (state.widgetPinSupported) "添加" else "桌面长按",
                                enabled = state.widgetPinSupported,
                                showDivider = index < WIDGET_ENTRIES.lastIndex,
                                onClick = {
                                    haptics.perform(AppHaptic.CONFIRM)
                                    viewModel.requestPinWidget(item.kind)
                                },
                            )
                        }
                    }
                }

                if (state.tilePinSupported) {
                    SectionHeader(title = "下拉快捷磁贴")
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        material = GlassMaterial.CONTENT,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            TILE_ENTRIES.forEachIndexed { index, item ->
                                val busy = state.busyTile == item.kind
                                SystemEntryRow(
                                    title = item.title,
                                    secondary = null,
                                    actionLabel = if (busy) "添加中" else "添加",
                                    enabled = state.busyTile == null,
                                    showDivider = index < TILE_ENTRIES.lastIndex,
                                    onClick = {
                                        haptics.perform(AppHaptic.CONFIRM)
                                        viewModel.requestAddTile(item.kind)
                                    },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }

            RefreshNoticeCapsule(
                message = state.notice,
                onDismiss = viewModel::consumeNotice,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun SystemEntryRow(
    title: String,
    secondary: String?,
    actionLabel: String,
    enabled: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                if (!secondary.isNullOrBlank()) {
                    Text(
                        text = secondary,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LiquidOutlinedButton(
                onClick = onClick,
                enabled = enabled,
            ) {
                Text(actionLabel)
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )
        }
    }
}
