package com.gfs.iyango.core.domain

/**
 * 轻量本地语音振幅/RMS 静音判停检测器。
 *
 * 在预热期后先确认用户已开口发声且累计发声时长达到 [minSpokenMs]，
 * 随后若持续静音时间达到 [silenceTimeoutMs] 返回 true（单轮仅触发一次）。
 */
class VoiceSilenceDetector(
    private val speechThreshold: Int = 1200,
    private val warmupMs: Long = 350L,
    private val silenceTimeoutMs: Long = 1500L,
    private val minSpokenMs: Long = 300L,
) {
    private var speechStartedAtMs: Long? = null
    private var lastSpeechAtMs: Long? = null
    private var silenceStartedAtMs: Long? = null
    private var triggered: Boolean = false

    fun reset() {
        speechStartedAtMs = null
        lastSpeechAtMs = null
        silenceStartedAtMs = null
        triggered = false
    }

    /** 输入当前音量强度 [level] 与距开始录音的耗时 [elapsedMs]；命中静音停顿返回 true。 */
    fun onLevel(level: Int, elapsedMs: Long): Boolean {
        if (triggered || elapsedMs < warmupMs) return false
        if (level >= speechThreshold) {
            if (speechStartedAtMs == null) {
                speechStartedAtMs = elapsedMs
            }
            lastSpeechAtMs = elapsedMs
            silenceStartedAtMs = null
            return false
        }
        val firstSpeech = speechStartedAtMs ?: return false
        val lastSpeech = lastSpeechAtMs ?: return false
        if (lastSpeech - firstSpeech < minSpokenMs) {
            if (elapsedMs - lastSpeech >= silenceTimeoutMs) {
                speechStartedAtMs = null
                lastSpeechAtMs = null
                silenceStartedAtMs = null
            }
            return false
        }
        val silenceStart = silenceStartedAtMs
        if (silenceStart == null) {
            silenceStartedAtMs = elapsedMs
            return false
        }
        if (elapsedMs - silenceStart >= silenceTimeoutMs) {
            triggered = true
            return true
        }
        return false
    }
}
