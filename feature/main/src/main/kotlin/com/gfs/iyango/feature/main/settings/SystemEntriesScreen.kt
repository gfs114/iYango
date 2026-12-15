package com.gfs.iyango.feature.main.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.platform.LocalContext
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
)

private val WIDGET_ENTRIES = listOf(
    WidgetEntryDescriptor(WidgetPinKind.NEXT_CLASS_PILL, "下一节课胶囊"),
    WidgetEntryDescriptor(WidgetPinKind.PREVIEW, "课程预览"),
    WidgetEntryDescriptor(WidgetPinKind.TODAY_SMALL, "今日课程"),
    WidgetEntryDescriptor(WidgetPinKind.TODAY_LARGE, "今日课程（大）"),
    WidgetEntryDescriptor(WidgetPinKind.RULER, "今日标尺"),
    WidgetEntryDescriptor(WidgetPinKind.WEEK, "周课表"),
    WidgetEntryDescriptor(WidgetPinKind.EXAM_COUNTDOWN, "考试与倒计时"),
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
    onOpenTileDemo: (QuickTileKind) -> Unit = {},
    onOpenNfcTag: () -> Unit = {},
    viewModel: SystemEntriesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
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

                SectionHeader(title = "下拉快捷磁贴")
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    material = GlassMaterial.CONTENT,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        TILE_ENTRIES.forEachIndexed { index, item ->
                            TileDemoEntryRow(
                                title = item.title,
                                showDivider = index < TILE_ENTRIES.lastIndex,
                                onClick = {
                                    haptics.perform(AppHaptic.SEGMENT_TICK)
                                    onOpenTileDemo(item.kind)
                                },
                            )
                        }
                    }
                }

                SectionHeader(title = "屏保与 NFC")
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    material = GlassMaterial.CONTENT,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        TileDemoEntryRow(
                            title = "充电屏保",
                            showDivider = true,
                            onClick = {
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                                openSystemDreamSettings(context)
                            },
                        )
                        TileDemoEntryRow(
                            title = "NFC 贴纸",
                            showDivider = false,
                            onClick = {
                                haptics.perform(AppHaptic.SEGMENT_TICK)
                                onOpenNfcTag()
                            },
                        )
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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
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

@Composable
private fun TileDemoEntryRow(
    title: String,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )
        }
    }
}

private fun openSystemDreamSettings(context: Context) {
    val dreamIntent = Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(dreamIntent) }.isSuccess) return
    val fallback = Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(fallback) }
}
