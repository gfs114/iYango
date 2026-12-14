package com.gfs.iyango.feature.main.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.QuickTileKind
import com.gfs.iyango.core.domain.QuickTilePinResult
import com.gfs.iyango.core.domain.SystemEntryPinPort
import com.gfs.iyango.core.domain.WidgetPinKind
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SystemEntriesUiState(
    val widgetPinSupported: Boolean = false,
    val tilePinSupported: Boolean = false,
    val busyTile: QuickTileKind? = null,
    val notice: String? = null,
)

@HiltViewModel
class SystemEntriesViewModel @Inject constructor(
    private val systemEntryPin: SystemEntryPinPort,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SystemEntriesUiState(
            widgetPinSupported = systemEntryPin.isWidgetPinSupported(),
            tilePinSupported = systemEntryPin.isTilePinSupported(),
        ),
    )
    val uiState: StateFlow<SystemEntriesUiState> = _uiState.asStateFlow()

    fun refreshSupport() {
        _uiState.update {
            it.copy(
                widgetPinSupported = systemEntryPin.isWidgetPinSupported(),
                tilePinSupported = systemEntryPin.isTilePinSupported(),
            )
        }
    }

    fun requestPinWidget(kind: WidgetPinKind) {
        if (!systemEntryPin.isWidgetPinSupported()) {
            _uiState.update { it.copy(notice = "当前桌面不支持应用内固定小组件") }
            return
        }
        val accepted = systemEntryPin.requestPinWidget(kind)
        _uiState.update {
            it.copy(
                notice = if (accepted) "已向桌面发起添加请求" else "当前桌面未接受固定请求",
            )
        }
    }

    fun requestAddTile(kind: QuickTileKind) {
        if (_uiState.value.busyTile != null) return
        if (!systemEntryPin.isTilePinSupported()) {
            _uiState.update { it.copy(notice = "需 Android 13 及以上支持直接添加磁贴") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busyTile = kind) }
            val result = systemEntryPin.requestAddTile(kind)
            val message = when (result) {
                QuickTilePinResult.ADDED -> "已添加到下拉快捷设置"
                QuickTilePinResult.ALREADY_ADDED -> "该快捷磁贴已在控制中心中"
                QuickTilePinResult.DISMISSED -> "已取消添加"
                QuickTilePinResult.UNSUPPORTED -> "当前系统不支持直接添加磁贴"
                QuickTilePinResult.FAILED -> "添加失败，请在下拉控制中心手动添加"
            }
            _uiState.update { it.copy(busyTile = null, notice = message) }
        }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }
}
