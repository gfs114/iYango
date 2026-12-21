package com.gfs.iyango.platform.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.gfs.iyango.core.domain.AppUpdateNotificationPort
import com.gfs.iyango.core.domain.AppUpdatePort
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 应用更新后台下载通知栏进度与 Android 10+ 下载完成点击安装兜底（`platform:android`）。
 *
 * - 下载中在低打扰渠道 [CHANNEL_PROGRESS] 显示静默常驻进度条、速度与当前镜像，支持通知栏一键取消；
 * - 下载完成后立即撤下进度通知，并在默认提醒渠道 [CHANNEL_READY] 发送点击直达系统安装器的兜底通知
 *   （直接走 `PendingIntent.getActivity` + `FileProvider`，兼容 Android 10–16 后台跳转限制且无跳板违规）；
 * - 点击进度/失败通知或「查看详情」按钮直达「版本更新」页（`appupdate`）。
 */
@Singleton
class AndroidAppUpdateNotificationPlatform @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppUpdateNotificationPort {

    override fun showDownloadProgress(
        versionLabel: String,
        downloadedBytes: Long,
        totalBytes: Long,
        bytesPerSecond: Long,
        mirrorLabel: String?,
    ) {
        if (!notificationsAllowed(context)) return
        ensureChannels(context)
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(NOTIFICATION_ID_READY)

        val percent = if (totalBytes > 0L) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            -1
        }
        val contentText = buildProgressText(downloadedBytes, totalBytes, percent)
        val subText = buildProgressSubText(mirrorLabel, bytesPerSecond)
        val openUpdatePending = buildOpenUpdatePagePendingIntent(context, REQUEST_CODE_OPEN_PROGRESS)
        val cancelPending = buildCancelDownloadPendingIntent(context)

        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle("正在下载 iYango $versionLabel")
            .setContentText(contentText)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setColor(ACCENT_COLOR)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .addAction(0, "取消", cancelPending)
            .apply {
                if (!subText.isNullOrBlank()) setSubText(subText)
                if (openUpdatePending != null) setContentIntent(openUpdatePending)
            }

        notifySafely(manager, NOTIFICATION_ID_PROGRESS, builder.build())
    }

    override fun showDownloadComplete(
        versionLabel: String,
        apkFilePath: String,
    ) {
        if (!notificationsAllowed(context)) return
        ensureChannels(context)
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(NOTIFICATION_ID_PROGRESS)

        val openUpdatePending = buildOpenUpdatePagePendingIntent(context, REQUEST_CODE_OPEN_COMPLETE)
        val installPending = buildDirectInstallPendingIntent(context, apkFilePath) ?: openUpdatePending

        val builder = NotificationCompat.Builder(context, CHANNEL_READY)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle("iYango $versionLabel 已就绪")
            .setContentText("点击安装更新")
            .setOngoing(false)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setColor(ACCENT_COLOR)
            .apply {
                if (installPending != null) setContentIntent(installPending)
                if (openUpdatePending != null) {
                    addAction(0, "查看详情", openUpdatePending)
                }
            }

        notifySafely(manager, NOTIFICATION_ID_READY, builder.build())
    }

    override fun showDownloadFailed(
        versionLabel: String,
        message: String,
    ) {
        if (!notificationsAllowed(context)) return
        ensureChannels(context)
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(NOTIFICATION_ID_PROGRESS)

        val openUpdatePending = buildOpenUpdatePagePendingIntent(context, REQUEST_CODE_OPEN_FAILED)
        val builder = NotificationCompat.Builder(context, CHANNEL_READY)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle("iYango $versionLabel 下载失败")
            .setContentText(message.ifBlank { "点击重试或切换下载源" })
            .setOngoing(false)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setColor(ACCENT_COLOR)
            .apply {
                if (openUpdatePending != null) setContentIntent(openUpdatePending)
            }

        notifySafely(manager, NOTIFICATION_ID_READY, builder.build())
    }

    override fun cancelDownloadNotification() {
        cancelAll(context)
    }

    companion object {
        const val CHANNEL_PROGRESS = "app_update_progress"
        const val CHANNEL_READY = "app_update_ready"
        const val ACTION_CANCEL_DOWNLOAD = "com.gfs.iyango.action.CANCEL_APP_UPDATE_DOWNLOAD"
        internal const val NOTIFICATION_ID_PROGRESS = 249_160
        internal const val NOTIFICATION_ID_READY = 249_161
        private const val REQUEST_CODE_OPEN_PROGRESS = 24_920
        private const val REQUEST_CODE_OPEN_COMPLETE = 24_921
        private const val REQUEST_CODE_OPEN_FAILED = 24_922
        private const val REQUEST_CODE_INSTALL_APK = 24_923
        private const val REQUEST_CODE_CANCEL = 24_924
        private const val ACCENT_COLOR = 0xFF2563EB.toInt()
        private const val APK_MIME = "application/vnd.android.package-archive"

        fun cancelAll(context: Context) {
            runCatching {
                val manager = NotificationManagerCompat.from(context)
                manager.cancel(NOTIFICATION_ID_PROGRESS)
                manager.cancel(NOTIFICATION_ID_READY)
            }
        }

        internal fun notificationsAllowed(context: Context): Boolean {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        internal fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS,
                "应用更新进度",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            val readyChannel = NotificationChannel(
                CHANNEL_READY,
                "应用更新就绪",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                setShowBadge(true)
            }
            manager.createNotificationChannel(progressChannel)
            manager.createNotificationChannel(readyChannel)
        }

        internal fun buildProgressText(
            downloadedBytes: Long,
            totalBytes: Long,
            percent: Int,
        ): String = if (totalBytes > 0L && percent >= 0) {
            "$percent%  ${formatBytes(downloadedBytes)} / ${formatBytes(totalBytes)}"
        } else if (downloadedBytes > 0L) {
            "已下载 ${formatBytes(downloadedBytes)}"
        } else {
            "正在连接下载源"
        }

        internal fun buildProgressSubText(
            mirrorLabel: String?,
            bytesPerSecond: Long,
        ): String? {
            val parts = buildList {
                mirrorLabel?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                if (bytesPerSecond > 0L) add("${formatBytes(bytesPerSecond)}/s")
            }
            return parts.takeIf { it.isNotEmpty() }?.joinToString("  ")
        }

        internal fun buildDirectInstallIntent(context: Context, apkFilePath: String): Intent? {
            val file = File(apkFilePath)
            if (!file.isFile || file.length() <= 0L) return null
            val uri = runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrNull() ?: return null
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        private fun buildDirectInstallPendingIntent(context: Context, apkFilePath: String): PendingIntent? {
            val intent = buildDirectInstallIntent(context, apkFilePath) ?: return null
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_INSTALL_APK,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun buildOpenUpdatePagePendingIntent(context: Context, requestCode: Int): PendingIntent? {
            val intent = LaunchIntents.launchIntent(context, route = "appupdate") ?: return null
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun buildCancelDownloadPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, AppUpdateNotificationActionReceiver::class.java).apply {
                action = ACTION_CANCEL_DOWNLOAD
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_CANCEL,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        @SuppressLint("MissingPermission")
        private fun notifySafely(
            manager: NotificationManagerCompat,
            notificationId: Int,
            notification: android.app.Notification,
        ) {
            runCatching { manager.notify(notificationId, notification) }
        }

        private fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
            val mb = kb / 1024.0
            return String.format(Locale.US, "%.1f MB", mb)
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppUpdateNotificationEntryPoint {
    fun appUpdatePort(): AppUpdatePort
}

/** 接收应用更新下载进度通知上的「取消」动作（`exported="false"`）。 */
class AppUpdateNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AndroidAppUpdateNotificationPlatform.ACTION_CANCEL_DOWNLOAD) return
        AndroidAppUpdateNotificationPlatform.cancelAll(context)
        runCatching {
            val entryPoint = EntryPointAccessors.fromApplication(
                context.applicationContext,
                AppUpdateNotificationEntryPoint::class.java,
            )
            entryPoint.appUpdatePort().cancelDownload()
        }
    }
}
