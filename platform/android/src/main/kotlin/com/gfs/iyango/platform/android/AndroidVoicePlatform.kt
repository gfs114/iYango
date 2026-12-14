package com.gfs.iyango.platform.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.gfs.iyango.core.domain.AiPcmPlayerSession
import com.gfs.iyango.core.domain.AiRecordedAudio
import com.gfs.iyango.core.domain.VoicePlatformPort
import com.gfs.iyango.core.domain.VoiceSilenceDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Android 原生录音（OGG Opus / WAV 回退）、系统语音识别与音频/TTS 播放平台实现。
 */
@Singleton
class AndroidVoicePlatform @Inject constructor(
    @ApplicationContext private val context: Context,
) : VoicePlatformPort {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // MediaRecorder state (API 29+)
    private var mediaRecorder: MediaRecorder? = null
    private var mediaOutputFile: File? = null

    // AudioRecord WAV state (API 26-28)
    private var audioRecord: AudioRecord? = null
    private var audioRecordJob: Job? = null
    private var wavPcmStream: ByteArrayOutputStream? = null

    private var recordStartedAtMs: Long = 0L
    private var maxDurationJob: Job? = null
    private var vadJob: Job? = null
    private val latestAudioRms = AtomicInteger(0)

    // System SpeechRecognizer (Main thread)
    private var activeSpeechRecognizer: SpeechRecognizer? = null

    // Active playback handles
    private var activeMediaPlayer: MediaPlayer? = null
    private var activeTempPlayFile: File? = null
    private var activeSystemTts: TextToSpeech? = null
    private var activePcmSession: AiPcmPlayerSession? = null
    private var activeFocusRequest: AudioFocusRequest? = null
    /** 播放/识别会话的中断回调：被外部停止时立即唤醒挂起的协程，避免永久挂起。 */
    private var activePlaybackAbort: ((Throwable) -> Unit)? = null
    private var activeRecognitionAbort: ((Throwable) -> Unit)? = null

    override fun isSystemAsrAvailable(): Boolean =
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

    override fun isSystemTtsAvailable(): Boolean = runCatching {
        val services = context.packageManager.queryIntentServices(Intent("android.intent.action.TTS_SERVICE"), 0)
        if (services.isNotEmpty()) return@runCatching true
        context.packageManager.queryIntentActivities(Intent(TextToSpeech.Engine.ACTION_CHECK_TTS_DATA), 0).isNotEmpty()
    }.getOrDefault(false)

    override fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override suspend fun startRecording(
        onMaxDurationReached: () -> Unit,
        autoStopOnSilence: Boolean,
        onSilenceAutoStop: () -> Unit,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!hasRecordAudioPermission()) {
                return@withContext Result.failure(SecurityException("请先授予麦克风权限"))
            }
            cleanupRecordingResources()
            recordStartedAtMs = System.currentTimeMillis()
            latestAudioRms.set(0)
            try {
                val useMediaRecorder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                if (useMediaRecorder) {
                    val file = File(context.cacheDir, "ai_voice_${System.currentTimeMillis()}.ogg")
                    val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        MediaRecorder(context)
                    } else {
                        @Suppress("DEPRECATION")
                        MediaRecorder()
                    }
                    // 先登记再配置：prepare/start 抛异常时由 cleanup 兜底 release，避免原生句柄泄漏。
                    mediaRecorder = recorder
                    recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                    recorder.setOutputFormat(MediaRecorder.OutputFormat.OGG)
                    recorder.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                    recorder.setAudioChannels(1)
                    recorder.setAudioSamplingRate(SAMPLE_RATE_HZ)
                    recorder.setAudioEncodingBitRate(24_000)
                    recorder.setMaxDuration(MAX_RECORD_DURATION_MS)
                    recorder.setMaxFileSize(MAX_RECORD_FILE_BYTES)
                    recorder.setOutputFile(file.absolutePath)
                    recorder.setOnInfoListener { _, what, _ ->
                        if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                            what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED
                        ) {
                            onMaxDurationReached()
                        }
                    }
                    recorder.prepare()
                    recorder.start()
                    mediaOutputFile = file
                } else {
                    val minBuf = AudioRecord.getMinBufferSize(
                        SAMPLE_RATE_HZ,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ).coerceAtLeast(4096)
                    val recorder = AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        SAMPLE_RATE_HZ,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf,
                    )
                    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                        recorder.release()
                        return@withContext Result.failure(IllegalStateException("无法初始化麦克风录音"))
                    }
                    val bufferOut = ByteArrayOutputStream()
                    wavPcmStream = bufferOut
                    // 先登记再启动：startRecording 抛异常时同样由 cleanup 释放。
                    audioRecord = recorder
                    recorder.startRecording()
                    audioRecordJob = ioScope.launch {
                        val buf = ByteArray(minBuf)
                        while (isActive) {
                            val read = recorder.read(buf, 0, buf.size)
                            if (read < 0) break
                            if (read > 0) {
                                latestAudioRms.set(computePcm16Rms(buf, read))
                                synchronized(bufferOut) {
                                    if (bufferOut.size() + read <= MAX_RECORD_FILE_BYTES) {
                                        bufferOut.write(buf, 0, read)
                                    }
                                }
                            }
                        }
                    }
                }

                maxDurationJob = ioScope.launch {
                    delay(MAX_RECORD_DURATION_MS.toLong())
                    onMaxDurationReached()
                }
                if (autoStopOnSilence) {
                    val detector = VoiceSilenceDetector(
                        speechThreshold = if (useMediaRecorder) 1200 else 700,
                    )
                    vadJob = ioScope.launch {
                        while (isActive) {
                            delay(VAD_POLL_INTERVAL_MS)
                            val level = if (useMediaRecorder) {
                                runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                            } else {
                                latestAudioRms.get()
                            }
                            val elapsed = (System.currentTimeMillis() - recordStartedAtMs).coerceAtLeast(0L)
                            if (detector.onLevel(level, elapsed)) {
                                onSilenceAutoStop()
                                break
                            }
                        }
                    }
                }
                Result.success(Unit)
            } catch (c: CancellationException) {
                cleanupRecordingResources()
                throw c
            } catch (e: Exception) {
                cleanupRecordingResources()
                Result.failure(e)
            }
        }

    override suspend fun stopRecording(): Result<AiRecordedAudio> = withContext(Dispatchers.IO) {
        maxDurationJob?.cancel()
        maxDurationJob = null
        vadJob?.cancel()
        vadJob = null
        val durationMs = (System.currentTimeMillis() - recordStartedAtMs).coerceAtLeast(0L)
        if (durationMs < MIN_RECORD_DURATION_MS) {
            cleanupRecordingResources()
            return@withContext Result.failure(IllegalStateException("说话时间太短"))
        }
        try {
            val recorder = mediaRecorder
            val file = mediaOutputFile
            if (recorder != null && file != null) {
                mediaRecorder = null
                mediaOutputFile = null
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                val bytes = if (file.exists()) file.readBytes() else ByteArray(0)
                file.delete()
                if (bytes.isEmpty()) {
                    return@withContext Result.failure(IOException("未录到有效音频"))
                }
                return@withContext Result.success(
                    AiRecordedAudio(
                        bytes = bytes,
                        mimeType = "audio/ogg",
                        fileName = "speech.ogg",
                        durationMs = durationMs,
                    ),
                )
            }

            val pcmStream = releasePcmRecorder()
            if (pcmStream != null) {
                val pcmBytes = synchronized(pcmStream) { pcmStream.toByteArray() }
                if (pcmBytes.isEmpty()) {
                    return@withContext Result.failure(IOException("未录到有效音频"))
                }
                val wavBytes = wrapPcmAsWav(pcmBytes, SAMPLE_RATE_HZ)
                return@withContext Result.success(
                    AiRecordedAudio(
                        bytes = wavBytes,
                        mimeType = "audio/wav",
                        fileName = "speech.wav",
                        durationMs = durationMs,
                    ),
                )
            }
            Result.failure(IllegalStateException("当前未在录音"))
        } catch (c: CancellationException) {
            cleanupRecordingResources()
            throw c
        } catch (e: Exception) {
            cleanupRecordingResources()
            Result.failure(e)
        }
    }

    override suspend fun cancelRecording() {
        withContext(Dispatchers.IO) {
            cleanupRecordingResources()
        }
    }

    override suspend fun recognizeWithSystem(): Result<String> = withContext(Dispatchers.Main.immediate) {
        if (!hasRecordAudioPermission()) {
            return@withContext Result.failure(SecurityException("请先授予麦克风权限"))
        }
        if (!isSystemAsrAvailable()) {
            return@withContext Result.failure(UnsupportedOperationException("当前系统未内置语音识别服务"))
        }
        try {
            val recognized = suspendCancellableCoroutine<String> { continuation ->
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                activeSpeechRecognizer = recognizer
                val finished = AtomicBoolean(false)

                fun finishSuccess(text: String) {
                    if (finished.compareAndSet(false, true)) {
                        runCatching { recognizer.destroy() }
                        if (activeSpeechRecognizer === recognizer) activeSpeechRecognizer = null
                        if (continuation.isActive) continuation.resume(text)
                    }
                }

                fun finishFailure(error: Throwable) {
                    if (finished.compareAndSet(false, true)) {
                        runCatching { recognizer.destroy() }
                        if (activeSpeechRecognizer === recognizer) activeSpeechRecognizer = null
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit

                    override fun onError(error: Int) {
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                            -> "未识别到清晰语音"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "请先授予麦克风权限"
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                            -> "系统语音识别网络超时"
                            else -> "语音识别失败（$error）"
                        }
                        finishFailure(IOException(msg))
                    }

                    override fun onResults(results: Bundle?) {
                        val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = list?.firstOrNull()?.trim().orEmpty()
                        if (text.isEmpty()) {
                            finishFailure(IOException("未识别到有效语音内容"))
                        } else {
                            finishSuccess(text)
                        }
                    }
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                continuation.invokeOnCancellation {
                    if (finished.compareAndSet(false, true)) {
                        runCatching { recognizer.cancel() }
                        runCatching { recognizer.destroy() }
                        if (activeSpeechRecognizer === recognizer) activeSpeechRecognizer = null
                    }
                    if (activeRecognitionAbort != null) activeRecognitionAbort = null
                }
                activeRecognitionAbort = { error -> finishFailure(error) }
                recognizer.startListening(intent)
            }
            Result.success(recognized)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun cancelSystemRecognition() {
        // 不销毁原生对象就返回会让 recognizeWithSystem 永久挂起，先唤醒协程。
        activeRecognitionAbort?.let { abort ->
            runCatching { abort(IOException("语音识别已取消")) }
        }
        activeRecognitionAbort = null
        ioScope.launch(Dispatchers.Main.immediate) {
            activeSpeechRecognizer?.let { rec ->
                runCatching { rec.cancel() }
                runCatching { rec.destroy() }
                activeSpeechRecognizer = null
            }
        }
    }

    override suspend fun playAudioBytes(bytes: ByteArray, speechRate: Float): Result<Unit> = withContext(Dispatchers.IO) {
        if (bytes.isEmpty()) return@withContext Result.failure(IllegalArgumentException("音频数据为空"))
        val rate = normalizeSpeechRate(speechRate)
        stopAllPlayback()
        val tempFile = File(context.cacheDir, "ai_tts_${System.currentTimeMillis()}.wav")
        try {
            tempFile.writeBytes(bytes)
            activeTempPlayFile = tempFile
            requestAudioFocus()
            suspendCancellableCoroutine<Unit> { continuation ->
                val player = MediaPlayer()
                activeMediaPlayer = player
                val done = AtomicBoolean(false)

                fun cleanupAndFinish(error: Throwable? = null) {
                    if (done.compareAndSet(false, true)) {
                        if (activePlaybackAbort != null) activePlaybackAbort = null
                        runCatching {
                            if (player.isPlaying) player.stop()
                        }
                        runCatching { player.release() }
                        if (activeMediaPlayer === player) activeMediaPlayer = null
                        tempFile.delete()
                        if (activeTempPlayFile === tempFile) activeTempPlayFile = null
                        abandonAudioFocus()
                        if (continuation.isActive) {
                            if (error == null) continuation.resume(Unit)
                            else continuation.resumeWithException(error)
                        }
                    }
                }

                activePlaybackAbort = { error -> cleanupAndFinish(error) }
                player.setOnCompletionListener { cleanupAndFinish() }
                player.setOnErrorListener { _, what, extra ->
                    cleanupAndFinish(IOException("音频播放失败（$what/$extra）"))
                    true
                }
                continuation.invokeOnCancellation { cleanupAndFinish() }
                // prepare/start 抛异常时协程会直接崩掉，MediaPlayer 与焦点都留不释放，必须自己兜住。
                try {
                    player.setAudioAttributes(speechAudioAttributes())
                    player.setDataSource(tempFile.absolutePath)
                    player.prepare()
                    player.start()
                    if (rate != 1.0f) {
                        runCatching { player.playbackParams = player.playbackParams.setSpeed(rate) }
                    }
                } catch (error: Exception) {
                    cleanupAndFinish(IOException("音频准备失败：${error.message}", error))
                }
            }
            Result.success(Unit)
        } catch (c: CancellationException) {
            tempFile.delete()
            abandonAudioFocus()
            throw c
        } catch (e: Exception) {
            tempFile.delete()
            abandonAudioFocus()
            Result.failure(e)
        }
    }

    override suspend fun speakWithSystemTts(text: String, speechRate: Float): Result<Unit> = withContext(Dispatchers.Main.immediate) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("没有可朗读的文本"))
        val rate = normalizeSpeechRate(speechRate)
        stopAllPlayback()
        try {
            requestAudioFocus()
            suspendCancellableCoroutine<Unit> { continuation ->
                val done = AtomicBoolean(false)
                var tts: TextToSpeech? = null

                fun cleanup(error: Throwable? = null) {
                    if (done.compareAndSet(false, true)) {
                        if (activePlaybackAbort != null) activePlaybackAbort = null
                        tts?.let { engine ->
                            runCatching { engine.stop() }
                            runCatching { engine.shutdown() }
                            if (activeSystemTts === engine) activeSystemTts = null
                        }
                        abandonAudioFocus()
                        if (continuation.isActive) {
                            if (error == null) continuation.resume(Unit)
                            else continuation.resumeWithException(error)
                        }
                    }
                }

                val utteranceId = UUID.randomUUID().toString()
                tts = TextToSpeech(context) { status ->
                    val engine = tts ?: return@TextToSpeech
                    if (status != TextToSpeech.SUCCESS) {
                        cleanup(IOException("系统朗读初始化失败"))
                        return@TextToSpeech
                    }
                    val langRes = engine.setLanguage(Locale.CHINA)
                    if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.getDefault())
                    }
                    engine.setAudioAttributes(speechAudioAttributes())
                    engine.setSpeechRate(rate)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit
                        override fun onDone(id: String?) {
                            if (id == utteranceId) cleanup()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            if (id == utteranceId) cleanup(IOException("系统朗读失败"))
                        }

                        override fun onError(id: String?, errorCode: Int) {
                            if (id == utteranceId) cleanup(IOException("系统朗读失败（$errorCode）"))
                        }
                    })
                    val speakRes = engine.speak(clean.take(4000), TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                    if (speakRes != TextToSpeech.SUCCESS) {
                        cleanup(IOException("系统朗读启动失败"))
                    }
                }
                activeSystemTts = tts
                activePlaybackAbort = { error -> cleanup(error) }
                continuation.invokeOnCancellation { cleanup() }
            }
            Result.success(Unit)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun openPcmPlayer(sampleRateHz: Int, speechRate: Float): Result<AiPcmPlayerSession> = runCatching {
        val rate = normalizeSpeechRate(speechRate)
        stopAllPlayback()
        requestAudioFocus()
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)
        val track = AudioTrack.Builder()
            .setAudioAttributes(speechAudioAttributes())
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRateHz)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()
        if (rate != 1.0f) {
            runCatching { track.playbackParams = track.playbackParams.setSpeed(rate) }
        }
        val released = AtomicBoolean(false)
        val session = object : AiPcmPlayerSession {
            override fun write(pcmBytes: ByteArray) {
                if (released.get() || pcmBytes.isEmpty()) return
                runCatching { track.write(pcmBytes, 0, pcmBytes.size) }
            }

            override fun stopAndRelease() {
                if (released.compareAndSet(false, true)) {
                    runCatching { track.pause() }
                    runCatching { track.flush() }
                    runCatching { track.stop() }
                    runCatching { track.release() }
                    if (activePcmSession === this) activePcmSession = null
                    abandonAudioFocus()
                }
            }
        }
        activePcmSession = session
        session
    }

    override fun stopAllPlayback() {
        // 先唤醒挂起的播放协程（音频焦点丢失等场景），再由其自行释放原生对象。
        activePlaybackAbort?.let { abort -> runCatching { abort(IOException("播放已中断")) } }
        activePlaybackAbort = null
        activeMediaPlayer?.let { p ->
            runCatching { if (p.isPlaying) p.stop() }
            runCatching { p.release() }
            activeMediaPlayer = null
        }
        activeTempPlayFile?.let { f ->
            runCatching { f.delete() }
            activeTempPlayFile = null
        }
        activeSystemTts?.let { tts ->
            runCatching { tts.stop() }
            runCatching { tts.shutdown() }
            activeSystemTts = null
        }
        activePcmSession?.stopAndRelease()
        activePcmSession = null
        abandonAudioFocus()
    }

    override fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * 释放录音资源，必须整段在 [NonCancellable] 里跑：
     *
     * 调用方几乎都是取消路径，若继承已取消的上下文，`cancelAndJoin()` 会立刻抛
     * CancellationException 跳过下面的 `release()`，AudioRecord 的 native 句柄就泄漏了。
     */
    private suspend fun cleanupRecordingResources(): Unit = withContext(NonCancellable) {
        maxDurationJob?.cancel()
        maxDurationJob = null
        vadJob?.cancel()
        vadJob = null
        latestAudioRms.set(0)
        mediaRecorder?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.release() }
            mediaRecorder = null
        }
        mediaOutputFile?.let { file ->
            runCatching { file.delete() }
            mediaOutputFile = null
        }
        releasePcmRecorder()
        Unit
    }

    private suspend fun releasePcmRecorder(): ByteArrayOutputStream? = withContext(NonCancellable) {
        val recorder = audioRecord
        val reader = audioRecordJob
        val pcmStream = wavPcmStream
        audioRecord = null
        audioRecordJob = null
        wavPcmStream = null
        try {
            // 先停止原生读，再等待读线程退出。
            recorder?.let { runCatching { it.stop() } }
            reader?.cancelAndJoin()
        } finally {
            recorder?.let { runCatching { it.release() } }
        }
        pcmStream
    }

    private fun speechAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private fun requestAudioFocus() {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        abandonAudioFocus()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(speechAudioAttributes())
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    stopAllPlayback()
                }
            }
            .build()
        activeFocusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
    }

    private fun abandonAudioFocus() {
        val req = activeFocusRequest ?: return
        activeFocusRequest = null
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        runCatching { audioManager.abandonAudioFocusRequest(req) }
    }

    private fun wrapPcmAsWav(pcmBytes: ByteArray, sampleRateHz: Int): ByteArray {
        val dataSize = pcmBytes.size
        val out = ByteArrayOutputStream(44 + dataSize)
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRateHz * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeIntLE(36 + dataSize)
        out.write("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        writeIntLE(16)
        writeShortLE(1)
        writeShortLE(channels)
        writeIntLE(sampleRateHz)
        writeIntLE(byteRate)
        writeShortLE(blockAlign)
        writeShortLE(bitsPerSample)
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeIntLE(dataSize)
        out.write(pcmBytes)
        return out.toByteArray()
    }

    private fun computePcm16Rms(buf: ByteArray, length: Int): Int {
        val samples = length / 2
        if (samples <= 0) return 0
        var sumSq = 0.0
        var i = 0
        while (i + 1 < length) {
            val sample = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort().toDouble()
            sumSq += sample * sample
            i += 2
        }
        return kotlin.math.sqrt(sumSq / samples).toInt()
    }

    private fun normalizeSpeechRate(rate: Float): Float = when {
        kotlin.math.abs(rate - 1.25f) < 0.05f -> 1.25f
        kotlin.math.abs(rate - 1.5f) < 0.05f -> 1.5f
        else -> 1.0f
    }

    private companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val MIN_RECORD_DURATION_MS = 400L
        const val MAX_RECORD_DURATION_MS = 120_000
        const val MAX_RECORD_FILE_BYTES = 7_500_000L
        const val VAD_POLL_INTERVAL_MS = 100L
    }
}
