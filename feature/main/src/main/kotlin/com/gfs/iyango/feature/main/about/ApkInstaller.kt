package com.gfs.iyango.feature.main.about

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

sealed interface InstallApkResult {
    data object Launched : InstallApkResult
    data object PermissionRequired : InstallApkResult
    data class Failed(val message: String) : InstallApkResult
}

internal fun installDownloadedApk(context: Context, apkFilePath: String): InstallApkResult {
    val file = File(apkFilePath)
    if (!file.isFile || file.length() <= 0L) {
        return InstallApkResult.Failed("安装包文件不存在，请重新下载")
    }
    validateDownloadedApk(context, file)?.let { return InstallApkResult.Failed(it) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        return runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallApkResult.PermissionRequired
        }.getOrElse { error ->
            InstallApkResult.Failed(error.message ?: "无法打开安装权限设置")
        }
    }
    return runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        InstallApkResult.Launched
    }.getOrElse { error ->
        InstallApkResult.Failed(error.message ?: "无法拉起系统安装器")
    }
}

/** 在拉起系统安装器前完成包名与当前应用签名血缘校验。 */
private fun validateDownloadedApk(context: Context, file: File): String? = runCatching {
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
        return info.signingInfo?.apkContentsSigners.orEmpty().mapTo(linkedSetOf()) { signatureHash(it.toByteArray()) }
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
