package com.gfs.iyango.feature.main.about

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.WhatsNewPort
import com.gfs.iyango.core.domain.WhatsNewRelease
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 全屏「本次更新」页 ViewModel：
 * - 主壳覆盖层观察 [pendingRelease]，用户确认后通过 [markSeen] 持久化已读；
 * - 版本更新页回看入口调用 [loadForReplay] 加载当前版本说明（离线优先、远端兜底）。
 */
@HiltViewModel
class WhatsNewViewModel @Inject constructor(
    private val whatsNew: WhatsNewPort,
) : ViewModel() {

    val pendingRelease: StateFlow<WhatsNewRelease?> = whatsNew.pendingRelease

    private val _replayRelease = MutableStateFlow<WhatsNewRelease?>(null)
    val replayRelease: StateFlow<WhatsNewRelease?> = _replayRelease.asStateFlow()

    private val _replayLoading = MutableStateFlow(false)
    val replayLoading: StateFlow<Boolean> = _replayLoading.asStateFlow()

    fun markSeen() {
        whatsNew.markCurrentVersionSeen()
    }

    fun loadForReplay() {
        if (_replayLoading.value) return
        viewModelScope.launch {
            _replayLoading.value = true
            try {
                _replayRelease.value = whatsNew.loadCurrentReleaseForReplay()
            } finally {
                _replayLoading.value = false
            }
        }
    }
}
