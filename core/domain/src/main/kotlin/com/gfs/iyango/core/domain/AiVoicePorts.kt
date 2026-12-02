package com.gfs.iyango.core.domain

/** 语音识别引擎选择结果（按 DeepSeek -> OpenAI 兼容 -> 系统 -> 不可用 顺序）。 */
enum class VoiceAsrEngine {
    DEEPSEEK,
    OPENAI_COMPAT,
    SYSTEM,
    NONE,
}

/** 语音朗读引擎选择结果（按 DeepSeek -> OpenAI 兼容 -> 系统 -> 不可用 顺序）。 */
enum class VoiceTtsEngine {
    DEEPSEEK,
    OPENAI_COMPAT,
    SYSTEM,
    NONE,
}

/** 本机录音完成的音频载荷。 */
data class AiRecordedAudio(
    val bytes: ByteArray,
    val mimeType: String,
    val fileName: String,
    val durationMs: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiRecordedAudio) return false
        return mimeType == other.mimeType &&
            fileName == other.fileName &&
            durationMs == other.durationMs &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + durationMs.hashCode()
        return result
    }
}

/** 服务商返回 404 / 405 等明确信号表示不支持 OpenAI 兼容语音接口时抛出，便于上层回落到系统引擎。 */
class AiSpeechEndpointUnsupportedException(message: String) : IllegalStateException(message)

/** DeepSeek WebSocket 流式语音合成发送控制会话。 */
interface AiTtsStreamSession {
    fun sendText(text: String)
    fun finishText()
    fun close()
}

/** 本机流式 PCM 播放会话。 */
interface AiPcmPlayerSession {
    fun write(pcmBytes: ByteArray)
    fun stopAndRelease()
}

/** 通用语音识别与朗读网络端口（实现位于 data 层）。 */
interface AiVoiceNetworkPort {
    suspend fun transcribeDeepSeek(apiKey: String, audio: AiRecordedAudio): Result<String>
    suspend fun transcribeOpenAi(config: AiProviderConfig, audio: AiRecordedAudio): Result<String>
    suspend fun synthesizeDeepSeek(apiKey: String, text: String, voiceId: String): Result<ByteArray>
    suspend fun synthesizeOpenAi(config: AiProviderConfig, text: String): Result<ByteArray>
    fun openDeepSeekTtsStream(
        apiKey: String,
        voiceId: String,
        onAudioPcmChunk: (ByteArray) -> Unit,
        onClosed: (errorMessage: String?) -> Unit,
    ): AiTtsStreamSession
}

/** No-op 网络实现，供无网络构造单测使用。 */
object NoopAiVoiceNetworkPort : AiVoiceNetworkPort {
    override suspend fun transcribeDeepSeek(apiKey: String, audio: AiRecordedAudio): Result<String> =
        Result.failure(UnsupportedOperationException("语音识别不可用"))

    override suspend fun transcribeOpenAi(config: AiProviderConfig, audio: AiRecordedAudio): Result<String> =
        Result.failure(UnsupportedOperationException("语音识别不可用"))

    override suspend fun synthesizeDeepSeek(apiKey: String, text: String, voiceId: String): Result<ByteArray> =
        Result.failure(UnsupportedOperationException("语音合成不可用"))

    override suspend fun synthesizeOpenAi(config: AiProviderConfig, text: String): Result<ByteArray> =
        Result.failure(UnsupportedOperationException("语音合成不可用"))

    override fun openDeepSeekTtsStream(
        apiKey: String,
        voiceId: String,
        onAudioPcmChunk: (ByteArray) -> Unit,
        onClosed: (errorMessage: String?) -> Unit,
    ): AiTtsStreamSession = object : AiTtsStreamSession {
        override fun sendText(text: String) = Unit
        override fun finishText() = Unit
        override fun close() = Unit
    }
}

/** Android 平台语音录音、系统识别与音频播放端口（实现位于 platform:android）。 */
interface VoicePlatformPort {
    fun isSystemAsrAvailable(): Boolean
    fun isSystemTtsAvailable(): Boolean
    fun hasRecordAudioPermission(): Boolean
    suspend fun startRecording(
        onMaxDurationReached: () -> Unit = {},
        autoStopOnSilence: Boolean = false,
        onSilenceAutoStop: () -> Unit = {},
    ): Result<Unit>
    suspend fun stopRecording(): Result<AiRecordedAudio>
    suspend fun cancelRecording()
    suspend fun recognizeWithSystem(): Result<String>
    fun cancelSystemRecognition()
    suspend fun playAudioBytes(bytes: ByteArray, speechRate: Float = 1.0f): Result<Unit>
    suspend fun speakWithSystemTts(text: String, speechRate: Float = 1.0f): Result<Unit>
    fun openPcmPlayer(sampleRateHz: Int = 24_000, speechRate: Float = 1.0f): Result<AiPcmPlayerSession>
    fun stopAllPlayback()
    fun openAppSettings()
}

/** No-op 平台语音实现，供纯 JVM/ViewModel 单元测试使用。 */
object NoopVoicePlatformPort : VoicePlatformPort {
    override fun isSystemAsrAvailable(): Boolean = false
    override fun isSystemTtsAvailable(): Boolean = false
    override fun hasRecordAudioPermission(): Boolean = false
    override suspend fun startRecording(
        onMaxDurationReached: () -> Unit,
        autoStopOnSilence: Boolean,
        onSilenceAutoStop: () -> Unit,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("录音不可用"))
    override suspend fun stopRecording(): Result<AiRecordedAudio> =
        Result.failure(UnsupportedOperationException("录音不可用"))
    override suspend fun cancelRecording() = Unit
    override suspend fun recognizeWithSystem(): Result<String> =
        Result.failure(UnsupportedOperationException("系统识别不可用"))
    override fun cancelSystemRecognition() = Unit
    override suspend fun playAudioBytes(bytes: ByteArray, speechRate: Float): Result<Unit> = Result.success(Unit)
    override suspend fun speakWithSystemTts(text: String, speechRate: Float): Result<Unit> = Result.success(Unit)
    override fun openPcmPlayer(sampleRateHz: Int, speechRate: Float): Result<AiPcmPlayerSession> =
        Result.failure(UnsupportedOperationException("PCM 播放不可用"))
    override fun stopAllPlayback() = Unit
    override fun openAppSettings() = Unit
}

/** 通用语音引擎选择器（严格按 DeepSeek -> OpenAI 兼容 -> 系统 -> NONE 选型）。 */
object VoiceEngineSelector {

    fun selectAsrEngine(
        config: AiProviderConfig,
        systemAsrAvailable: Boolean,
        openAiAsrFailed: Boolean = false,
    ): VoiceAsrEngine {
        val cap = AiProviderCapabilities.from(config)
        return when {
            cap.supportsDeepSeekAsr && config.isConfigured -> VoiceAsrEngine.DEEPSEEK
            cap.supportsOpenAiSpeech && !openAiAsrFailed -> VoiceAsrEngine.OPENAI_COMPAT
            systemAsrAvailable -> VoiceAsrEngine.SYSTEM
            else -> VoiceAsrEngine.NONE
        }
    }

    fun selectTtsEngine(
        config: AiProviderConfig,
        systemTtsAvailable: Boolean,
        openAiTtsFailed: Boolean = false,
    ): VoiceTtsEngine {
        val cap = AiProviderCapabilities.from(config)
        return when {
            cap.supportsDeepSeekTts && config.isConfigured -> VoiceTtsEngine.DEEPSEEK
            cap.supportsOpenAiSpeech && !openAiTtsFailed -> VoiceTtsEngine.OPENAI_COMPAT
            systemTtsAvailable -> VoiceTtsEngine.SYSTEM
            else -> VoiceTtsEngine.NONE
        }
    }
}
