package com.gfs.iyango.platform.android

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.VisibleForTesting
import androidx.core.content.FileProvider
import com.gfs.iyango.core.domain.ApkInstallPort
import com.gfs.iyango.core.domain.ApkInstallState
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * 基于 `PackageInstaller.Session` 的应用内 APK 自更新安装器：
 * - 前置强制校验文件存在性、同包名与当前已安装应用的 SHA-256 签名血缘；
 * - 流式写入安装会话并实时上报写入进度，异常或取消时自动 `abandon` 防止临时文件泄漏；
 * - 收到 `STATUS_PENDING_USER_ACTION` 自动拉起系统确认窗；失败时返回精准中文原因并允许回退原 `ACTION_VIEW` 安装。
 */
@Singleton
class AndroidApkInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
) : ApkInstallPort {

    override val state: StateFlow<ApkInstallState> = ApkInstallStatusBus.state

    override fun reset() {
        ApkInstallStatusBus.emit(ApkInstallState.Idle)
    }

    override suspend fun install(apkFilePath: String) {
        val file = File(apkFilePath)
        if (!file.isFile || file.length() <= 0L) {
            ApkInstallStatusBus.emit(ApkInstallState.Failed("安装包文件不存在，请重新下载"))
            return
        }
        ApkInstallStatusBus.emit(ApkInstallState.Preparing)
        AndroidAppUpdateNotificationPlatform.cancelAll(context)
        val validationError = withContext(Dispatchers.IO) {
            validateDownloadedApk(context, file)
        }
        if (validationError != null) {
            ApkInstallStatusBus.emit(ApkInstallState.Failed(validationError))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val opened = openInstallPermissionSettings(context)
            ApkInstallStatusBus.emit(
                if (opened) {
                    ApkInstallState.PermissionRequired
                } else {
                    ApkInstallState.Failed("无法打开未知来源安装权限设置")
                },
            )
            return
        }

        val sessionError = withContext(Dispatchers.IO) {
            commitInstallSession(context, file)
        }
        if (sessionError != null) {
            ApkInstallStatusBus.emit(
                ApkInstallState.Failed(
                    message = sessionError,
                    fallbackAvailable = true,
                ),
            )
        }
    }

    override suspend fun installWithSystemChooser(apkFilePath: String): Result<Unit> {
        val file = File(apkFilePath)
        if (!file.isFile || file.length() <= 0L) {
            return Result.failure(IllegalArgumentException("安装包文件不存在，请重新下载"))
        }
        val validationError = withContext(Dispatchers.IO) { validateDownloadedApk(context, file) }
        if (validationError != null) {
            ApkInstallStatusBus.emit(ApkInstallState.Failed(validationError))
            return Result.failure(SecurityException(validationError))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            openInstallPermissionSettings(context)
            ApkInstallStatusBus.emit(ApkInstallState.PermissionRequired)
            return Result.failure(IllegalStateException("请在系统设置中允许安装未知来源应用后重试"))
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AndroidAppUpdateNotificationPlatform.cancelAll(context)
            ApkInstallStatusBus.emit(ApkInstallState.PendingUserAction)
        }.onFailure { err ->
            ApkInstallStatusBus.emit(
                ApkInstallState.Failed(err.message ?: "无法拉起系统安装器"),
            )
        }
    }

    private fun commitInstallSession(context: Context, file: File): String? {
        val installer = context.packageManager.packageInstaller
        val totalBytes = file.length().coerceAtLeast(1L)
        var sessionId = -1
        var session: PackageInstaller.Session? = null
        return try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setSize(totalBytes)
                setAppPackageName(context.packageName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    setPackageSource(PackageInstaller.PACKAGE_SOURCE_OTHER)
                }
            }
            sessionId = installer.createSession(params)
            session = installer.openSession(sessionId)
            session.openWrite(SESSION_ENTRY_NAME, 0L, totalBytes).use { output ->
                FileInputStream(file).use { input ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    var copied = 0L
                    var lastReported = -1f
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        val progress = (copied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        if (progress - lastReported >= 0.04f || progress >= 1f) {
                            lastReported = progress
                            ApkInstallStatusBus.emit(ApkInstallState.Writing(progress))
                        }
                    }
                    session.fsync(output)
                }
            }
            val callbackIntent = Intent(context, ApkInstallStatusReceiver::class.java).apply {
                action = ACTION_INSTALL_STATUS
                component = ComponentName(context, ApkInstallStatusReceiver::class.java)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val statusSender = PendingIntent.getBroadcast(
                context,
                STATUS_REQUEST_CODE,
                callbackIntent,
                flags,
            ).intentSender
            ApkInstallStatusBus.emit(ApkInstallState.PendingUserAction)
            session.commit(statusSender)
            session.close()
            session = null
            null
        } catch (t: Throwable) {
            runCatching { session?.abandon() }
            runCatching { session?.close() }
            if (sessionId >= 0) {
                runCatching { installer.abandonSession(sessionId) }
            }
            t.message?.takeIf { it.isNotBlank() } ?: "创建安装会话失败，请尝试切换系统安装器"
        }
    }

    companion object {
        internal const val ACTION_INSTALL_STATUS = "com.gfs.iyango.action.APK_INSTALL_STATUS"
        private const val SESSION_ENTRY_NAME = "iyango_update.apk"
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private const val STATUS_REQUEST_CODE = 24_915

        private fun openInstallPermissionSettings(context: Context): Boolean = runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)

        /** 在安装前校验安装包归属包名与当前应用签名证书血缘一致。 */
        internal fun validateDownloadedApk(context: Context, file: File): String? = runCatching {
            val flags = signingFlags()
            val archiveInfo = context.packageManager.getPackageArchiveInfo(file.absolutePath, flags)
                ?: return@runCatching "无法解析安装包，请重新下载"
            if (archiveInfo.packageName != context.packageName) {
                return@runCatching "安装包包名不一致，已阻止安装"
            }
            val currentInfo = context.packageManager.getPackageInfo(context.packageName, flags)
            val currentSigners = currentSigningFingerprints(currentInfo)
            val acceptedSigners = acceptedSigningFingerprints(archiveInfo)
            if (currentSigners.isEmpty() || acceptedSigners.isEmpty() || currentSigners.none(acceptedSigners::contains)) {
                return@runCatching "安装包签名与当前应用不一致，已阻止安装"
            }
            null
        }.getOrElse { "安装包安全校验失败，请重新下载" }

        private fun signingFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

        private fun currentSigningFingerprints(info: PackageInfo): Set<String> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return info.signingInfo?.apkContentsSigners.orEmpty()
                    .mapTo(linkedSetOf()) { signatureHash(it.toByteArray()) }
            }
            @Suppress("DEPRECATION")
            return info.signatures.orEmpty().mapTo(linkedSetOf()) { signatureHash(it.toByteArray()) }
        }

        private fun acceptedSigningFingerprints(info: PackageInfo): Set<String> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = info.signingInfo ?: return emptySet()
                val accepted = signingInfo.signingCertificateHistory.orEmpty().asList() +
                    signingInfo.apkContentsSigners.orEmpty().asList()
                return accepted.mapTo(linkedSetOf()) { signatureHash(it.toByteArray()) }
            }
            @Suppress("DEPRECATION")
            return info.signatures.orEmpty().mapTo(linkedSetOf()) { signatureHash(it.toByteArray()) }
        }

        private fun signatureHash(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }

        @VisibleForTesting
        internal fun mapStatusToState(status: Int, rawMessage: String?): ApkInstallState = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> ApkInstallState.PendingUserAction
            PackageInstaller.STATUS_SUCCESS -> ApkInstallState.Succeeded
            PackageInstaller.STATUS_FAILURE_ABORTED -> ApkInstallState.Failed("已取消安装", fallbackAvailable = false)
            PackageInstaller.STATUS_FAILURE_CONFLICT -> ApkInstallState.Failed("安装包签名或版本冲突，请确认渠道", fallbackAvailable = false)
            PackageInstaller.STATUS_FAILURE_STORAGE -> ApkInstallState.Failed("设备存储空间不足，清理后重试", fallbackAvailable = false)
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> ApkInstallState.Failed("当前设备不兼容此安装包", fallbackAvailable = false)
            PackageInstaller.STATUS_FAILURE_INVALID -> ApkInstallState.Failed("安装包无效或已损坏，请重新下载", fallbackAvailable = false)
            PackageInstaller.STATUS_FAILURE_BLOCKED -> ApkInstallState.Failed("安装已被系统安全策略拦截", fallbackAvailable = true)
            else -> ApkInstallState.Failed(
                message = rawMessage?.takeIf { it.isNotBlank() } ?: "安装未完成，可尝试系统安装器",
                fallbackAvailable = true,
            )
        }
    }
}

internal object ApkInstallStatusBus {
    private val _state = MutableStateFlow<ApkInstallState>(ApkInstallState.Idle)
    val state: StateFlow<ApkInstallState> = _state.asStateFlow()

    fun emit(next: ApkInstallState) {
        _state.value = next
    }
}

/** 接收 `PackageInstaller.Session` 安装结果与用户确认意图（`exported="false"`）。 */
class ApkInstallStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AndroidApkInstaller.ACTION_INSTALL_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
            }
            if (confirmIntent != null) {
                ApkInstallStatusBus.emit(ApkInstallState.PendingUserAction)
                runCatching {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(confirmIntent)
                }.onFailure {
                    ApkInstallStatusBus.emit(
                        ApkInstallState.Failed("无法拉起系统安装确认页", fallbackAvailable = true),
                    )
                }
            } else {
                ApkInstallStatusBus.emit(
                    ApkInstallState.Failed("未收到系统安装确认入口", fallbackAvailable = true),
                )
            }
            return
        }
        if (status == PackageInstaller.STATUS_SUCCESS) {
            AndroidAppUpdateNotificationPlatform.cancelAll(context)
        }
        ApkInstallStatusBus.emit(AndroidApkInstaller.mapStatusToState(status, statusMessage))
    }
}
