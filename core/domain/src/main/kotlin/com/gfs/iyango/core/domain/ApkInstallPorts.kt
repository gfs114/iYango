package com.gfs.iyango.core.domain

import kotlinx.coroutines.flow.StateFlow

/** 应用内 APK 安装会话状态。 */
sealed interface ApkInstallState {
    data object Idle : ApkInstallState
    data object Preparing : ApkInstallState
    data class Writing(val progress: Float) : ApkInstallState
    data object PendingUserAction : ApkInstallState
    data object PermissionRequired : ApkInstallState
    data object Succeeded : ApkInstallState
    data class Failed(
        val message: String,
        val fallbackAvailable: Boolean = false,
    ) : ApkInstallState
}

/** 应用内 APK 安装端口（优先 PackageInstaller.Session，支持系统安装器回退）。 */
interface ApkInstallPort {
    val state: StateFlow<ApkInstallState>
    suspend fun install(apkFilePath: String)
    suspend fun installWithSystemChooser(apkFilePath: String): Result<Unit>
    fun reset()
}
