package com.gfs.iyango.feature.main.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.NfcAvailability
import com.gfs.iyango.core.domain.NfcQuickTarget
import com.gfs.iyango.core.domain.NfcTagPayloads
import com.gfs.iyango.core.domain.NfcTagPort
import com.gfs.iyango.core.domain.NfcWritePayload
import com.gfs.iyango.core.domain.NfcWriteResult
import com.gfs.iyango.core.domain.ScheduleTransferPort
import com.gfs.iyango.core.domain.TimetableRepositoryPort
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class NfcWriteMode(val label: String) {
    OPEN_TARGET("直达功能"),
    SHARE_SCHEDULE("课表分享"),
}

data class NfcTagUiState(
    val availability: NfcAvailability = NfcAvailability.UNSUPPORTED,
    val mode: NfcWriteMode = NfcWriteMode.OPEN_TARGET,
    val selectedTarget: NfcQuickTarget = NfcQuickTarget.TODAY,
    val timetableName: String = "",
    val shareToken: String = "",
    val shareBytes: Int = 0,
    val loadingShare: Boolean = false,
    val writing: Boolean = false,
    val notice: String? = null,
) {
    val estimatedBytes: Int
        get() = when (mode) {
            NfcWriteMode.OPEN_TARGET ->
                NfcTagPayloads.estimateNdefBytes(NfcWritePayload.OpenTarget(selectedTarget))
            NfcWriteMode.SHARE_SCHEDULE -> shareBytes
        }

    val canWrite: Boolean
        get() = availability == NfcAvailability.AVAILABLE && when (mode) {
            NfcWriteMode.OPEN_TARGET -> true
            NfcWriteMode.SHARE_SCHEDULE -> shareToken.isNotBlank() && !loadingShare
        }
}

@HiltViewModel
class NfcTagViewModel @Inject constructor(
    private val nfcTagPort: NfcTagPort,
    private val timetableRepository: TimetableRepositoryPort,
    private val scheduleTransfer: ScheduleTransferPort,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        NfcTagUiState(availability = nfcTagPort.availability()),
    )
    val uiState: StateFlow<NfcTagUiState> = _uiState.asStateFlow()

    private var writeJob: Job? = null

    fun refresh() {
        _uiState.update { it.copy(availability = nfcTagPort.availability()) }
        if (_uiState.value.mode == NfcWriteMode.SHARE_SCHEDULE && _uiState.value.shareToken.isBlank()) {
            loadCurrentScheduleShareToken()
        }
    }

    fun selectMode(mode: NfcWriteMode) {
        if (_uiState.value.writing) cancelWrite()
        _uiState.update { it.copy(mode = mode) }
        if (mode == NfcWriteMode.SHARE_SCHEDULE && _uiState.value.shareToken.isBlank()) {
            loadCurrentScheduleShareToken()
        }
    }

    fun selectTarget(target: NfcQuickTarget) {
        if (_uiState.value.writing) cancelWrite()
        _uiState.update { it.copy(selectedTarget = target) }
    }

    fun startWrite() {
        val current = _uiState.value
        if (current.writing) {
            cancelWrite()
            return
        }
        val avail = nfcTagPort.availability()
        _uiState.update { it.copy(availability = avail) }
        if (avail != NfcAvailability.AVAILABLE) {
            val msg = when (avail) {
                NfcAvailability.DISABLED -> "请先开启系统 NFC"
                NfcAvailability.UNSUPPORTED -> "当前设备不支持 NFC"
                NfcAvailability.AVAILABLE -> ""
            }
            _uiState.update { it.copy(notice = msg) }
            return
        }
        val payload = when (current.mode) {
            NfcWriteMode.OPEN_TARGET -> NfcWritePayload.OpenTarget(current.selectedTarget)
            NfcWriteMode.SHARE_SCHEDULE -> {
                if (current.shareToken.isBlank()) {
                    _uiState.update { it.copy(notice = "暂无可分享的当前课表") }
                    return
                }
                NfcWritePayload.ShareScheduleToken(current.shareToken, current.timetableName)
            }
        }
        writeJob?.cancel()
        writeJob = viewModelScope.launch {
            _uiState.update { it.copy(writing = true, notice = "将 NFC 贴纸贴近手机背面") }
            val result = nfcTagPort.writeTag(payload)
            val message = when (result) {
                NfcWriteResult.Success -> "写入完成"
                is NfcWriteResult.TooLarge -> "贴纸容量不足（需 ${result.requiredBytes}B，上限 ${result.maxBytes}B）"
                NfcWriteResult.ReadOnly -> "该贴纸为只读，无法写入"
                NfcWriteResult.Cancelled -> "已取消写入"
                is NfcWriteResult.Failed -> result.message
            }
            _uiState.update { it.copy(writing = false, notice = message) }
        }
    }

    fun cancelWrite() {
        nfcTagPort.cancelPendingWrite()
        writeJob?.cancel()
        writeJob = null
        _uiState.update { it.copy(writing = false) }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    private fun loadCurrentScheduleShareToken() {
        viewModelScope.launch {
            _uiState.update { it.copy(loadingShare = true) }
            val result = runCatching {
                val currentTable = timetableRepository.observeCurrent().first()
                    ?: timetableRepository.observeAll().first().firstOrNull()
                    ?: return@runCatching null
                scheduleTransfer.exportShareCode(currentTable.id)
            }.getOrNull()
            _uiState.update { state ->
                if (result != null && result.shareCode.isNotBlank()) {
                    val bytes = NfcTagPayloads.estimateNdefBytes(
                        NfcWritePayload.ShareScheduleToken(result.shareCode, result.timetableName),
                    )
                    state.copy(
                        loadingShare = false,
                        timetableName = result.timetableName,
                        shareToken = result.shareCode,
                        shareBytes = bytes,
                    )
                } else {
                    state.copy(
                        loadingShare = false,
                        timetableName = "",
                        shareToken = "",
                        shareBytes = 0,
                    )
                }
            }
        }
    }

    override fun onCleared() {
        nfcTagPort.cancelPendingWrite()
        super.onCleared()
    }
}
