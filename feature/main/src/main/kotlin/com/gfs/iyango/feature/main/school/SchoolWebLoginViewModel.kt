package com.gfs.iyango.feature.main.school

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.RefreshCoordinatorPort
import com.gfs.iyango.core.domain.RefreshResource
import com.gfs.iyango.core.domain.SchoolAuthPort
import com.gfs.iyango.core.model.SchoolLoginResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class SchoolWebLoginUiState(
    val verifying: Boolean = false,
    val completed: Boolean = false,
    val completedLabel: String? = null,
    val errorMessage: String? = null,
)

/**
 * 受控官方网页登录状态管理：
 * 接收从官方教务页读取到的会话 Cookie，交由 [SchoolAuthPort.loginWithCookie] 向服务端二次校验并落库，
 * 成功后静默触发课表与资料同步。
 */
@HiltViewModel
class SchoolWebLoginViewModel @Inject constructor(
    private val auth: SchoolAuthPort,
    private val refreshCoordinator: RefreshCoordinatorPort,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SchoolWebLoginUiState())
    internal val uiState: StateFlow<SchoolWebLoginUiState> = _uiState.asStateFlow()

    private var verifySeq = 0L
    private var lastRejectedAutoCookie: String? = null

    fun onNavigationStarted() {
        _uiState.update { state ->
            if (state.verifying || state.completed) state else state.copy(errorMessage = null)
        }
    }

    fun onNavigationBlocked() {
        _uiState.update { state ->
            if (state.completed) state else state.copy(errorMessage = "已拦截非官方教务域跳转")
        }
    }

    fun onLoadError(message: String) {
        _uiState.update { state ->
            if (state.completed) state else state.copy(errorMessage = message)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    /**
     * 提交从 WebView 读取到的官方教务 Cookie。
     *
     * @param manual true 表示用户主动点击“完成”按钮；false 表示页面加载完成后的自动检测。
     */
    fun submitWebCookie(cookieHeader: String, manual: Boolean) {
        val trimmed = cookieHeader.trim()
        val current = _uiState.value
        if (current.verifying || current.completed) return
        if (trimmed.isEmpty() || !trimmed.contains("bzb_jsxsd=")) {
            if (manual) {
                _uiState.update { it.copy(errorMessage = "尚未检测到已登录状态，请先完成登录") }
            }
            return
        }
        if (!manual && trimmed == lastRejectedAutoCookie) return

        val seq = ++verifySeq
        _uiState.update { it.copy(verifying = true, errorMessage = null) }
        viewModelScope.launch {
            val result = try {
                auth.loginWithCookie(trimmed)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                SchoolLoginResult.Failed("验证教务会话失败，请稍后重试")
            }
            if (seq != verifySeq) return@launch
            when (result) {
                is SchoolLoginResult.Success -> {
                    lastRejectedAutoCookie = null
                    val label = result.connection.profile.displayName
                        .ifEmpty { result.connection.maskedAccount }
                    _uiState.value = SchoolWebLoginUiState(
                        verifying = false,
                        completed = true,
                        completedLabel = label,
                        errorMessage = null,
                    )
                    silentPostLoginSync()
                }
                is SchoolLoginResult.Rejected -> {
                    lastRejectedAutoCookie = trimmed
                    _uiState.update {
                        it.copy(
                            verifying = false,
                            errorMessage = if (manual) result.message else null,
                        )
                    }
                }
                is SchoolLoginResult.RequiresWebLogin -> {
                    lastRejectedAutoCookie = trimmed
                    _uiState.update {
                        it.copy(
                            verifying = false,
                            errorMessage = if (manual) result.message else null,
                        )
                    }
                }
                is SchoolLoginResult.Failed -> {
                    lastRejectedAutoCookie = trimmed
                    _uiState.update {
                        it.copy(
                            verifying = false,
                            errorMessage = if (manual) result.message else null,
                        )
                    }
                }
            }
        }
    }

    private fun silentPostLoginSync() {
        viewModelScope.launch { runCatching { refreshCoordinator.refresh(RefreshResource.TIMETABLE) } }
        viewModelScope.launch { runCatching { refreshCoordinator.refresh(RefreshResource.PROFILE) } }
    }
}
