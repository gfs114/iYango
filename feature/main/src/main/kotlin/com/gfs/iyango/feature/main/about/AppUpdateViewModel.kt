package com.gfs.iyango.feature.main.about

import androidx.annotation.VisibleForTesting
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.ApkInstallPort
import com.gfs.iyango.core.domain.ApkInstallState
import com.gfs.iyango.core.domain.AppUpdateCheckState
import com.gfs.iyango.core.domain.AppUpdateDownloadState
import com.gfs.iyango.core.domain.AppUpdatePort
import com.gfs.iyango.core.domain.AppUpdateRelease
import com.gfs.iyango.core.domain.UpdateDownloadMirror
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 根级更新弹窗与版本更新页 ViewModel。
 */
@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val appUpdate: AppUpdatePort,
    private val apkInstaller: ApkInstallPort,
) : ViewModel() {

    @VisibleForTesting
    constructor(appUpdate: AppUpdatePort) : this(appUpdate, NoOpApkInstallPort)

    val promptRelease: StateFlow<AppUpdateRelease?> = appUpdate.promptRelease
    val checkState: StateFlow<AppUpdateCheckState> = appUpdate.state
    val downloadState: StateFlow<AppUpdateDownloadState> = appUpdate.downloadState
    val installState: StateFlow<ApkInstallState> = apkInstaller.state
    val downloadMirror: StateFlow<UpdateDownloadMirror> = appUpdate.downloadMirror
    val autoCheckEnabled: StateFlow<Boolean> = appUpdate.autoCheckEnabled
    val releaseHistory: StateFlow<List<AppUpdateRelease>> = appUpdate.releaseHistory
    val historyLoading: StateFlow<Boolean> = appUpdate.historyLoading

    private val _manualUpdateDialogRelease = MutableStateFlow<AppUpdateRelease?>(null)
    val manualUpdateDialogRelease: StateFlow<AppUpdateRelease?> = _manualUpdateDialogRelease.asStateFlow()

    val currentVersionName: String get() = appUpdate.currentVersionName
    val currentVersionCode: Long get() = appUpdate.currentVersionCode

    fun loadInitial() {
        viewModelScope.launch {
            if (checkState.value is AppUpdateCheckState.Idle) {
                appUpdate.checkManually()
            }
            appUpdate.loadReleaseHistory(force = false)
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            val result = appUpdate.checkManually()
            if (result is AppUpdateCheckState.Available) {
                _manualUpdateDialogRelease.value = result.release
            }
            appUpdate.loadReleaseHistory(force = true)
        }
    }

    fun dismissManualUpdateDialog() {
        _manualUpdateDialogRelease.value = null
        appUpdate.dismissPrompt()
    }

    fun clearManualUpdateDialogOnly() {
        _manualUpdateDialogRelease.value = null
    }

    fun startDownload(release: AppUpdateRelease) {
        apkInstaller.reset()
        appUpdate.startDownload(release)
    }

    fun cancelDownload() {
        appUpdate.cancelDownload()
    }

    fun resetDownloadState() {
        apkInstaller.reset()
        appUpdate.resetDownloadState()
    }

    fun installApk(apkFilePath: String) {
        viewModelScope.launch {
            apkInstaller.install(apkFilePath)
        }
    }

    fun installApkWithSystemChooser(apkFilePath: String) {
        viewModelScope.launch {
            apkInstaller.installWithSystemChooser(apkFilePath)
        }
    }

    fun resetInstallState() {
        apkInstaller.reset()
    }

    fun setDownloadMirror(mirror: UpdateDownloadMirror) {
        viewModelScope.launch {
            appUpdate.setDownloadMirror(mirror)
        }
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appUpdate.setAutoCheckEnabled(enabled)
        }
    }

    fun dismissPrompt() {
        appUpdate.dismissPrompt()
    }

    fun ignoreVersion(versionKey: String) {
        _manualUpdateDialogRelease.value = null
        appUpdate.cancelDownload()
        viewModelScope.launch {
            appUpdate.ignoreVersion(versionKey)
        }
    }

    private object NoOpApkInstallPort : ApkInstallPort {
        override val state: StateFlow<ApkInstallState> = MutableStateFlow(ApkInstallState.Idle)
        override suspend fun install(apkFilePath: String) = Unit
        override suspend fun installWithSystemChooser(apkFilePath: String): Result<Unit> = Result.success(Unit)
        override fun reset() = Unit
    }
}
