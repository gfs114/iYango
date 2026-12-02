package com.gfs.iyango.core.domain

/** WakeUp 粘贴/分享文本识别分类。 */
enum class WakeUpInputKind {
    /** WakeUp 离线 5 行 JSON（.wakeup_schedule 原文），可直接进入导入预览。 */
    WAKEUP_OFFLINE_JSON,

    /** WakeUp 在线云端分享口令，引导用户导出文件或截图给 AI 导入。 */
    WAKEUP_CLOUD_TOKEN,

    /** 非 WakeUp 格式，交由既有 iYango 口令解码或常规错误处理。 */
    OTHER,
}

/**
 * 纯领域 WakeUp 课程表分享文本/离线 5 行 JSON 识别器。
 *
 * 严格保持本地规则识别，不访问任何 WakeUp 私有服务端接口。
 */
object WakeUpShareDetector {

    private val CORNER_TOKEN_REGEX = Regex("「[A-Za-z0-9_=-]{10,48}」")
    private val HASH_WAKEUP_TOKEN_REGEX = Regex("#WAKEUP#[A-Za-z0-9_=-]{6,}", RegexOption.IGNORE_CASE)
    private val BARE_WAKEUP_TOKEN_REGEX = Regex("^WAKEUP[-_:][A-Za-z0-9_=-]{6,}$", RegexOption.IGNORE_CASE)
    private val SHORT_QUOTE_TOKEN_REGEX = Regex("「[A-Za-z0-9_=-]{12,40}」")

    fun detect(rawInput: String): WakeUpInputKind {
        val text = rawInput.removePrefix("\uFEFF").trim()
        if (text.isEmpty()) return WakeUpInputKind.OTHER
        if (ScheduleShareCodec.containsPotentialToken(text) || text.contains("IYANGO-GLASS-V")) {
            return WakeUpInputKind.OTHER
        }
        if (looksLikeOfflineJson(text)) {
            return WakeUpInputKind.WAKEUP_OFFLINE_JSON
        }
        if (looksLikeCloudToken(text)) {
            return WakeUpInputKind.WAKEUP_CLOUD_TOKEN
        }
        return WakeUpInputKind.OTHER
    }

    private fun looksLikeOfflineJson(text: String): Boolean {
        val lines = text.split(Regex("\r?\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.size < 5) return false
        val firstThree = lines.take(3)
        return firstThree.any { it.startsWith("{") } &&
            firstThree.any { it.startsWith("[") } &&
            lines[3].startsWith("[") &&
            lines[4].startsWith("[")
    }

    private fun looksLikeCloudToken(text: String): Boolean {
        if (HASH_WAKEUP_TOKEN_REGEX.containsMatchIn(text)) return true
        if (BARE_WAKEUP_TOKEN_REGEX.matches(text)) return true
        if (text.contains("share_schedule", ignoreCase = true) && text.contains("wakeup", ignoreCase = true)) {
            return true
        }
        val mentionsWakeUp = text.contains("wakeup", ignoreCase = true)
        if (mentionsWakeUp) {
            val hasShareCue = text.contains("分享口令") ||
                text.contains("复制整段") ||
                text.contains("复制这条") ||
                text.contains("口令") ||
                text.contains("分享") ||
                text.contains("课程表") ||
                CORNER_TOKEN_REGEX.containsMatchIn(text)
            if (hasShareCue) return true
        }
        if (SHORT_QUOTE_TOKEN_REGEX.containsMatchIn(text) &&
            (text.contains("课程表") || text.contains("分享口令"))
        ) {
            return true
        }
        return false
    }
}
