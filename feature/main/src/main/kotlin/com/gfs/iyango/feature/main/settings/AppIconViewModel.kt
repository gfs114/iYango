package com.gfs.iyango.feature.main.settings

import androidx.lifecycle.ViewModel
import com.gfs.iyango.core.domain.AppIconPort
import com.gfs.iyango.core.domain.AppIconPreset
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AppIconUiState(
    val selected: AppIconPreset = AppIconPreset.DEFAULT,
    val notice: String? = null,
)

@HiltViewModel
class AppIconViewModel @Inject constructor(
    private val appIconPort: AppIconPort,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AppIconUiState(selected = appIconPort.currentIcon()),
    )
    val uiState: StateFlow<AppIconUiState> = _uiState.asStateFlow()

    fun refresh() {
        _uiState.update { it.copy(selected = appIconPort.currentIcon()) }
    }

    fun selectIcon(preset: AppIconPreset) {
        if (_uiState.value.selected == preset) return
        val ok = appIconPort.applyIcon(preset)
        _uiState.update {
            if (ok) {
                it.copy(
                    selected = preset,
                    notice = "已切换为「${preset.label}」",
                )
            } else {
                it.copy(notice = "切换图标失败")
            }
        }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }
}
