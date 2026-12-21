@file:OptIn(ExperimentalLayoutApi::class)

package com.gfs.iyango.feature.main.about

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidButton
import com.gfs.iyango.core.designsystem.liquidglass.LiquidFilterChip
import com.gfs.iyango.core.designsystem.liquidglass.LiquidOutlinedButton
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.LocalMotionEnabled
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.domain.ApkInstallState
import com.gfs.iyango.core.domain.AppUpdateDownloadState
import com.gfs.iyango.core.domain.AppUpdateRelease
import com.gfs.iyango.core.domain.AppUpdateReleaseNotesFormatter
import com.gfs.iyango.core.domain.UpdateDownloadMirror
import java.util.Locale
import kotlinx.coroutines.launch

private val NewUpdateEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private const val NEW_UPDATE_ENTER_MS = 260
private const val NEW_UPDATE_EXIT_MS = 240
private const val NEW_UPDATE_REDUCED_MS = 140

/**
 * 同窗口全屏更新覆盖层（Mihon `NewUpdateScreen` 范式，与 [WhatsNewOverlayHost] 视觉统一）：
 * - 发现新版本后直接在同页完成更新日志阅读、镜像选择、页内下载/进度追踪与安装；
 * - 下载中点击「后台下载」关闭全屏页，由系统通知栏持续接管进度与完成点击安装兜底；
 * - 强制更新状态下禁用返回键与稍后再说/忽略按钮。
 */
@Composable
fun NewUpdateOverlayHost(
    release: AppUpdateRelease,
    downloadState: AppUpdateDownloadState,
    installState: ApkInstallState,
    downloadMirror: UpdateDownloadMirror,
    onSelectMirror: (UpdateDownloadMirror) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (String) -> Unit,
    onInstallFallback: (String) -> Unit,
    onDismiss: () -> Unit,
    onIgnore: (String) -> Unit,
    onOpenBrowser: ((String) -> Unit)? = null,
) {
    val motionEnabled = LocalMotionEnabled.current
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()

    val enterProgress = remember(release.versionKey) { Animatable(0f) }
    val exitProgress = remember(release.versionKey) { Animatable(0f) }
    var dismissing by remember(release.versionKey) { mutableStateOf(false) }

    LaunchedEffect(release.versionKey, motionEnabled) {
        enterProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = if (motionEnabled) NEW_UPDATE_ENTER_MS else NEW_UPDATE_REDUCED_MS,
                easing = NewUpdateEaseOut,
            ),
        )
    }

    fun triggerDismiss(action: () -> Unit) {
        if (dismissing) return
        dismissing = true
        scope.launch {
            try {
                exitProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (motionEnabled) NEW_UPDATE_EXIT_MS else NEW_UPDATE_REDUCED_MS,
                        easing = NewUpdateEaseOut,
                    ),
                )
            } finally {
                action()
            }
        }
    }

    val backEventState = rememberNavigationEventState<NavigationEventInfo>(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = true,
        onBackCompleted = {
            if (!release.forceUpdate) {
                triggerDismiss(onDismiss)
            }
        },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent() } } }
            .graphicsLayer {
                val enter = enterProgress.value
                val exit = exitProgress.value
                alpha = (enter * (1f - exit)).coerceIn(0f, 1f)
                if (motionEnabled) {
                    val enterScale = 0.985f + 0.015f * enter
                    val exitScale = 1f - 0.035f * exit
                    val scale = enterScale * exitScale
                    scaleX = scale
                    scaleY = scale
                    translationY = -14.dp.toPx() * exit
                }
            },
    ) {
        NewUpdateFullScreen(
            release = release,
            downloadState = downloadState,
            installState = installState,
            downloadMirror = downloadMirror,
            onSelectMirror = onSelectMirror,
            onStartDownload = {
                haptics.perform(AppHaptic.CONFIRM)
                onStartDownload()
            },
            onCancelDownload = onCancelDownload,
            onInstall = { path ->
                haptics.perform(AppHaptic.CONFIRM)
                onInstall(path)
            },
            onInstallFallback = onInstallFallback,
            onDismiss = { triggerDismiss(onDismiss) },
            onIgnore = { key ->
                haptics.perform(AppHaptic.SEGMENT_TICK)
                triggerDismiss { onIgnore(key) }
            },
            onOpenBrowser = onOpenBrowser,
        )
    }
}

/**
 * 供二级页（关于页、版本更新页）手动检查命中新版时拉起的全屏更新对话框。
 */
@Composable
fun NewUpdateFullScreenDialog(
    release: AppUpdateRelease,
    downloadState: AppUpdateDownloadState,
    installState: ApkInstallState,
    downloadMirror: UpdateDownloadMirror,
    onSelectMirror: (UpdateDownloadMirror) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (String) -> Unit,
    onInstallFallback: (String) -> Unit,
    onDismiss: () -> Unit,
    onIgnore: (String) -> Unit,
    onOpenBrowser: ((String) -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = {
            if (!release.forceUpdate) onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !release.forceUpdate,
            dismissOnClickOutside = false,
        ),
    ) {
        NewUpdateFullScreen(
            release = release,
            downloadState = downloadState,
            installState = installState,
            downloadMirror = downloadMirror,
            onSelectMirror = onSelectMirror,
            onStartDownload = onStartDownload,
            onCancelDownload = onCancelDownload,
            onInstall = onInstall,
            onInstallFallback = onInstallFallback,
            onDismiss = onDismiss,
            onIgnore = onIgnore,
            onOpenBrowser = onOpenBrowser,
        )
    }
}

/**
 * Mihon `NewUpdateScreen` 风格全屏更新单页流：
 * 顶栏图标与版本号 + 可滚动结构化更新日志 + 镜像速切 + 吸底固定操作区（下载/进度/安装/稍后再说/忽略）。
 */
@Composable
fun NewUpdateFullScreen(
    release: AppUpdateRelease,
    downloadState: AppUpdateDownloadState,
    installState: ApkInstallState,
    downloadMirror: UpdateDownloadMirror,
    onSelectMirror: (UpdateDownloadMirror) -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (String) -> Unit,
    onInstallFallback: (String) -> Unit,
    onDismiss: () -> Unit,
    onIgnore: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenBrowser: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val versionLabel = remember(release.versionName, release.versionCode) {
        when {
            release.versionName.isNotBlank() -> "v${release.versionName.removePrefix("v").removePrefix("V")}"
            release.versionCode > 0L -> "Build ${release.versionCode}"
            else -> "最新版本"
        }
    }
    val headingText = if (release.forceUpdate) "需要更新 $versionLabel" else "发现新版本 $versionLabel"
    val displayNotes = remember(release.releaseNotes) {
        AppUpdateReleaseNotesFormatter.extractChangelog(release.releaseNotes)
    }
    val openExternal: (String) -> Unit = { url ->
        if (onOpenBrowser != null) {
            onOpenBrowser(url)
        } else if (url.isNotBlank()) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    val activeDownloading = (downloadState as? AppUpdateDownloadState.Downloading)
        ?.takeIf { it.versionKey == release.versionKey }
    val activeReady = (downloadState as? AppUpdateDownloadState.ReadyToInstall)
        ?.takeIf { it.versionKey == release.versionKey }
    val activeFailed = (downloadState as? AppUpdateDownloadState.Failed)
        ?.takeIf { it.versionKey == release.versionKey }
    val installing = installState is ApkInstallState.Preparing ||
        installState is ApkInstallState.Writing
    val installErrorMessage = when (installState) {
        ApkInstallState.PermissionRequired -> "请在系统设置中允许安装未知来源应用后重试"
        is ApkInstallState.Failed -> installState.message
        else -> null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 可滚动主体（对齐 WhatsNewScreen / Mihon InfoScreen 留白与视觉节奏）
        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 36.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            WhatsNewAppIcon(modifier = Modifier.size(72.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = headingText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                if (release.apkSizeBytes > 0L) {
                    Text(
                        text = formatUpdateBytes(release.apkSizeBytes),
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 结构化更新日志卡
            GlassSurface(
                material = GlassMaterial.CONTENT,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (displayNotes.isNotBlank()) {
                        val noteLines = remember(displayNotes) { displayNotes.lines() }
                        noteLines.forEach { raw ->
                            val cleaned = AppUpdateReleaseNotesFormatter.stripMarkdownLinks(raw.trim())
                            if (cleaned.isEmpty()) return@forEach
                            when {
                                cleaned.startsWith("### ") || cleaned.startsWith("## ") || cleaned.startsWith("# ") -> {
                                    val heading = cleaned.trimStart('#').trim()
                                    if (heading.isNotEmpty()) {
                                        Text(
                                            text = heading,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.primary,
                                        )
                                    }
                                }

                                else -> {
                                    Text(
                                        text = cleaned,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "暂无更新说明",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (release.downloadUrl.isNotBlank() && !installing) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    UpdateDownloadMirror.entries.forEach { mirror ->
                        LiquidFilterChip(
                            selected = mirror == downloadMirror,
                            onClick = { onSelectMirror(mirror) },
                            label = { Text(mirror.label) },
                        )
                    }
                }
            }

            if (release.actionUrl.isNotBlank()) {
                TextButton(onClick = { openExternal(release.actionUrl) }) {
                    Text("浏览器打开")
                }
            }
        }

        // 吸底固定主操作栏
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    activeDownloading != null -> {
                        val progress = activeDownloading.progress
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val leftLabel = if (activeDownloading.totalBytes > 0L) {
                                val percent = ((progress ?: 0f) * 100).toInt()
                                "$percent%  ${formatUpdateBytes(activeDownloading.downloadedBytes)} / ${formatUpdateBytes(activeDownloading.totalBytes)}"
                            } else {
                                formatUpdateBytes(activeDownloading.downloadedBytes)
                            }
                            Text(
                                text = leftLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.onSurfaceVariant,
                            )
                            val rightParts = buildList {
                                (activeDownloading.mirrorLabel ?: activeDownloading.mirror?.label)
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let(::add)
                                if (activeDownloading.bytesPerSecond > 0L) {
                                    add("${formatUpdateBytes(activeDownloading.bytesPerSecond)}/s")
                                }
                            }
                            if (rightParts.isNotEmpty()) {
                                Text(
                                    text = rightParts.joinToString("  "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val downloadingLabel = if (progress != null) {
                            "下载中 ${(progress * 100).toInt()}%"
                        } else {
                            "下载中"
                        }
                        LiquidButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp),
                        ) {
                            Text(
                                text = downloadingLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LiquidOutlinedButton(
                                onClick = onCancelDownload,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                            ) {
                                Text("取消下载")
                            }
                            if (!release.forceUpdate) {
                                LiquidOutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text("后台下载")
                                }
                            }
                        }
                    }

                    activeReady != null -> {
                        val fallbackAvailable = (installState as? ApkInstallState.Failed)?.fallbackAvailable == true
                        Text(
                            text = when (installState) {
                                ApkInstallState.Preparing -> "正在校验安装包签名"
                                is ApkInstallState.Writing -> "正在写入安装会话 ${(installState.progress * 100).toInt()}%"
                                ApkInstallState.PendingUserAction -> "请在系统弹窗中确认安装"
                                ApkInstallState.Succeeded -> "安装完成"
                                else -> "已就绪 ${formatUpdateBytes(activeReady.fileSizeBytes)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.primary,
                        )
                        if (installState is ApkInstallState.Writing) {
                            LinearProgressIndicator(
                                progress = { installState.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (!installErrorMessage.isNullOrBlank()) {
                            Text(
                                text = installErrorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.error,
                            )
                        }
                        LiquidButton(
                            onClick = { onInstall(activeReady.apkFilePath) },
                            enabled = !installing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp),
                        ) {
                            Text(
                                text = if (installing) "准备安装中" else "立即安装",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (fallbackAvailable) {
                            LiquidOutlinedButton(
                                onClick = { onInstallFallback(activeReady.apkFilePath) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text("切换系统安装器")
                            }
                        }
                        if (!release.forceUpdate) {
                            LiquidOutlinedButton(
                                onClick = onDismiss,
                                enabled = !installing,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text("稍后再说")
                            }
                        }
                    }

                    else -> {
                        if (activeFailed != null) {
                            Text(
                                text = activeFailed.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.error,
                            )
                        }
                        if (!installErrorMessage.isNullOrBlank()) {
                            Text(
                                text = installErrorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.error,
                            )
                        }
                        val hasDownload = release.downloadUrl.isNotBlank()
                        val hasPage = release.pageUrl.isNotBlank()
                        val browserFallbackUrl = remember(release, downloadMirror) {
                            when {
                                release.downloadUrl.isBlank() -> release.pageUrl
                                downloadMirror != UpdateDownloadMirror.DIRECT ->
                                    downloadMirror.resolveUrl(release.downloadUrl)
                                else ->
                                    release.downloadMirrors.firstOrNull { it.isNotBlank() }
                                        ?: UpdateDownloadMirror.GHPROXY.resolveUrl(release.downloadUrl)
                            }
                        }
                        if (hasDownload && activeFailed != null && browserFallbackUrl.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LiquidButton(
                                    onClick = onStartDownload,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp),
                                ) {
                                    Text(
                                        text = "重试下载",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                LiquidOutlinedButton(
                                    onClick = { openExternal(browserFallbackUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp),
                                ) {
                                    Text(
                                        text = "浏览器下载",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        } else {
                            LiquidButton(
                                onClick = {
                                    if (hasDownload) {
                                        onStartDownload()
                                    } else if (hasPage) {
                                        openExternal(release.pageUrl)
                                    }
                                },
                                enabled = hasDownload || hasPage,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp),
                            ) {
                                Text(
                                    text = when {
                                        hasDownload && activeFailed != null -> "重试下载"
                                        hasDownload -> "立即更新"
                                        else -> "前往下载页"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (!release.forceUpdate) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LiquidOutlinedButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text("稍后再说")
                                }
                                LiquidOutlinedButton(
                                    onClick = { onIgnore(release.versionKey) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text("忽略此版本")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatUpdateBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}
