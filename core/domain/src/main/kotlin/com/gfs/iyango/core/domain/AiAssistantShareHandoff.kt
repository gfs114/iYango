package com.gfs.iyango.core.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 外部应用「发给 AI 助理」分享传入的待填内容载荷。 */
data class AiAssistantSharePayload(
    val text: String = "",
    val images: List<AiImagePayload> = emptyList(),
    val files: List<AiFileAttachment> = emptyList(),
)

/** AI 助理分享内容内存总线（一次性投递给助理页面预填，不落盘、不自动发送）。 */
object AiAssistantShareBus {
    private val _pendingFlow = MutableStateFlow<AiAssistantSharePayload?>(null)
    val pendingFlow: StateFlow<AiAssistantSharePayload?> = _pendingFlow.asStateFlow()

    fun offer(payload: AiAssistantSharePayload) {
        _pendingFlow.value = payload
    }

    fun consume(): AiAssistantSharePayload? {
        val current = _pendingFlow.value
        _pendingFlow.value = null
        return current
    }
}
