package com.gfs.iyango.core.domain

/** 全局划词（ACTION_PROCESS_TEXT）的分流目标。 */
sealed interface ProcessTextDestination {
    data class ImportToken(val text: String) : ProcessTextDestination
    data class AskAi(val text: String) : ProcessTextDestination
}

/**
 * 全局划词纯分发逻辑：
 * - 丢弃纯空白输入；
 * - 限制最大字符长度防内存膨胀；
 * - 命中 iYango 课表分享口令时直达口令导入，其余文本带入 AI 助理草稿（不自动发送）。
 */
object ProcessTextDispatch {

    const val MAX_TEXT_LENGTH = 16_000

    fun classify(rawText: String?): ProcessTextDestination? {
        val trimmed = rawText?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val safeText = if (trimmed.length > MAX_TEXT_LENGTH) {
            trimmed.substring(0, MAX_TEXT_LENGTH)
        } else {
            trimmed
        }
        return if (ScheduleShareCodec.containsPotentialToken(safeText)) {
            ProcessTextDestination.ImportToken(safeText)
        } else {
            ProcessTextDestination.AskAi(safeText)
        }
    }
}
