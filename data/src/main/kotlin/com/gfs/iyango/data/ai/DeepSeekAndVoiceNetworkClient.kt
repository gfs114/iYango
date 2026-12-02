package com.gfs.iyango.data.ai

import com.gfs.iyango.core.domain.AiBalanceInfo
import com.gfs.iyango.core.domain.AiExtendedApiPort
import com.gfs.iyango.core.domain.AiProviderConfig
import com.gfs.iyango.core.domain.AiRecordedAudio
import com.gfs.iyango.core.domain.AiSpeechEndpointUnsupportedException
import com.gfs.iyango.core.domain.AiTtsStreamSession
import com.gfs.iyango.core.domain.AiVoiceNetworkPort
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

internal data class AiBinaryHttpResponse(
    val code: Int,
    val bytes: ByteArray,
)

internal fun interface AiRawGetTransport {
    suspend fun get(url: String, headers: Map<String, String>): AiHttpResponse
}

internal fun interface AiMultipartPostTransport {
    suspend fun postMultipart(
        url: String,
        headers: Map<String, String>,
        parts: List<AiMultipartPart>,
    ): AiHttpResponse
}

internal fun interface AiBinaryPostTransport {
    suspend fun postJsonForBytes(
        url: String,
        headers: Map<String, String>,
        bodyJson: String,
    ): AiBinaryHttpResponse
}

internal data class AiMultipartPart(
    val name: String,
    val value: String = "",
    val fileName: String? = null,
    val mimeType: String = "",
    val fileBytes: ByteArray? = null,
)

/**
 * DeepSeek 扩展接口（余额、Files 上传、ASR/TTS）与 OpenAI 兼容语音端点客户端。
 */
@Singleton
class DeepSeekAndVoiceNetworkClient internal constructor(
    private val getTransport: AiRawGetTransport,
    private val multipartPostTransport: AiMultipartPostTransport,
    private val binaryPostTransport: AiBinaryPostTransport,
    private val baseDeepSeekUrl: String = DEEPSEEK_ORIGIN,
    private val wsClient: OkHttpClient = defaultHttpClient,
) : AiExtendedApiPort, AiVoiceNetworkPort {

    @Inject
    constructor() : this(
        getTransport = AiRawGetTransport(::defaultGet),
        multipartPostTransport = AiMultipartPostTransport(::defaultPostMultipart),
        binaryPostTransport = AiBinaryPostTransport(::defaultPostJsonForBytes),
    )

    override suspend fun fetchDeepSeekBalance(apiKey: String): Result<AiBalanceInfo> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
            }
            try {
                val res = getTransport.get(
                    url = "$baseDeepSeekUrl/user/balance",
                    headers = mapOf(
                        "Authorization" to "Bearer $cleanKey",
                        "Accept" to "application/json",
                    ),
                )
                if (res.code !in 200..299) {
                    return@withContext Result.failure(
                        IOException(OpenAiScheduleImportClient.mapHttpError(res.code, res.body, cleanKey)),
                    )
                }
                val parsed = parseBalanceResponse(res.body)
                    ?: return@withContext Result.failure(IOException("余额响应格式无效"))
                Result.success(parsed)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Result.failure(IOException(sanitize(e.message, cleanKey)))
            }
        }

    override suspend fun uploadDeepSeekFile(
        apiKey: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        purpose: String,
        expiresSeconds: Int,
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
        }
        val cleanName = fileName.trim().ifEmpty { "document.bin" }
        val cleanPurpose = purpose.trim().ifEmpty { "text_recognition" }
        val cleanMime = mimeType.trim().ifEmpty { "application/octet-stream" }
        val safeExpires = expiresSeconds.coerceIn(3600, 2_592_000)

        // DeepSeek Files API requires `purpose` before `file` in multipart form data.
        val parts = listOf(
            AiMultipartPart(name = "purpose", value = cleanPurpose),
            AiMultipartPart(name = "expires_after[anchor]", value = "created_at"),
            AiMultipartPart(name = "expires_after[seconds]", value = safeExpires.toString()),
            AiMultipartPart(
                name = "file",
                fileName = cleanName,
                mimeType = cleanMime,
                fileBytes = bytes,
            ),
        )
        try {
            val res = multipartPostTransport.postMultipart(
                url = "$baseDeepSeekUrl/files",
                headers = mapOf(
                    "Authorization" to "Bearer $cleanKey",
                    "Accept" to "application/json",
                ),
                parts = parts,
            )
            if (res.code !in 200..299) {
                return@withContext Result.failure(
                    IOException(OpenAiScheduleImportClient.mapHttpError(res.code, res.body, cleanKey)),
                )
            }
            val obj = runCatching { JSON.parseToJsonElement(res.body) as? JsonObject }.getOrNull()
            val fileId = (obj?.get("id") as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
            if (fileId.isEmpty()) {
                return@withContext Result.failure(IOException("上传文件未返回有效 file_id"))
            }
            Result.success(fileId)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            Result.failure(IOException(sanitize(e.message, cleanKey)))
        }
    }

    override suspend fun transcribeDeepSeek(apiKey: String, audio: AiRecordedAudio): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
            }
            if (audio.bytes.size > MAX_ASR_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("语音文件过大（超过 8 MiB）"))
            }
            val parts = listOf(
                AiMultipartPart(
                    name = "file",
                    fileName = audio.fileName.ifBlank { "speech.ogg" },
                    mimeType = audio.mimeType.ifBlank { "audio/ogg" },
                    fileBytes = audio.bytes,
                ),
            )
            try {
                val res = multipartPostTransport.postMultipart(
                    url = "$baseDeepSeekUrl/v1/tools/asr",
                    headers = mapOf(
                        "Authorization" to "Bearer $cleanKey",
                        "Accept" to "application/json",
                    ),
                    parts = parts,
                )
                if (res.code !in 200..299) {
                    return@withContext Result.failure(
                        IOException(OpenAiScheduleImportClient.mapHttpError(res.code, res.body, cleanKey)),
                    )
                }
                val obj = runCatching { JSON.parseToJsonElement(res.body) as? JsonObject }.getOrNull()
                val text = (obj?.get("text") as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
                if (text.isEmpty()) {
                    return@withContext Result.failure(IOException("未识别出有效语音内容"))
                }
                Result.success(text)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Result.failure(IOException(sanitize(e.message, cleanKey)))
            }
        }

    override suspend fun transcribeOpenAi(config: AiProviderConfig, audio: AiRecordedAudio): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanKey = config.apiKey.trim()
            if (cleanKey.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
            }
            val url = resolveOpenAiSpeechUrl(config.baseUrl, "/audio/transcriptions").getOrElse {
                return@withContext Result.failure(it)
            }
            val modelName = config.asrModel.trim().ifEmpty { "whisper-1" }
            val parts = listOf(
                AiMultipartPart(name = "model", value = modelName),
                AiMultipartPart(
                    name = "file",
                    fileName = audio.fileName.ifBlank { "speech.ogg" },
                    mimeType = audio.mimeType.ifBlank { "audio/ogg" },
                    fileBytes = audio.bytes,
                ),
            )
            try {
                val res = multipartPostTransport.postMultipart(
                    url = url,
                    headers = mapOf(
                        "Authorization" to "Bearer $cleanKey",
                        "Accept" to "application/json",
                    ),
                    parts = parts,
                )
                if (res.code == 404 || res.code == 405) {
                    return@withContext Result.failure(
                        AiSpeechEndpointUnsupportedException("当前服务商不支持语音识别接口（HTTP ${res.code}）"),
                    )
                }
                if (res.code !in 200..299) {
                    return@withContext Result.failure(
                        IOException(OpenAiScheduleImportClient.mapHttpError(res.code, res.body, cleanKey)),
                    )
                }
                val obj = runCatching { JSON.parseToJsonElement(res.body) as? JsonObject }.getOrNull()
                val text = (obj?.get("text") as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
                if (text.isEmpty()) {
                    return@withContext Result.failure(IOException("未识别出有效语音内容"))
                }
                Result.success(text)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Result.failure(IOException(sanitize(e.message, cleanKey)))
            }
        }

    override suspend fun synthesizeDeepSeek(apiKey: String, text: String, voiceId: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
            }
            val segments = splitForTts(text.trim(), maxChars = DEEPSEEK_TTS_SEGMENT_LIMIT)
            if (segments.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("没有可朗读的文本"))
            }
            val safeVoice = voiceId.trim().ifEmpty { "stella" }
            try {
                val pcmSegments = mutableListOf<ByteArray>()
                var singleWavBytes: ByteArray? = null
                for (segment in segments) {
                    val format = if (segments.size == 1) "wav" else "pcm"
                    val body = buildJsonObject {
                        put("text", segment)
                        put("voice_id", safeVoice)
                        put("format", format)
                        put("filter_markdown", true)
                    }.toString()
                    val res = binaryPostTransport.postJsonForBytes(
                        url = "$baseDeepSeekUrl/v1/tools/tts",
                        headers = mapOf(
                            "Authorization" to "Bearer $cleanKey",
                            "Content-Type" to "application/json",
                        ),
                        bodyJson = body,
                    )
                    if (res.code !in 200..299) {
                        val errText = runCatching { res.bytes.toString(Charsets.UTF_8) }.getOrDefault("")
                        return@withContext Result.failure(
                            IOException(OpenAiScheduleImportClient.mapHttpError(res.code, errText, cleanKey)),
                        )
                    }
                    if (res.bytes.isEmpty()) {
                        return@withContext Result.failure(IOException("语音合成返回空数据"))
                    }
                    if (segments.size == 1) {
                        singleWavBytes = res.bytes
                    } else {
                        pcmSegments += res.bytes
                    }
                }
                val finalBytes = singleWavBytes ?: wrapPcmAsWav(pcmSegments, sampleRateHz = 24_000)
                Result.success(finalBytes)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Result.failure(IOException(sanitize(e.message, cleanKey)))
            }
        }

    override suspend fun synthesizeOpenAi(config: AiProviderConfig, text: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            val cleanKey = config.apiKey.trim()
            if (cleanKey.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
            }
            val cleanText = text.trim()
            if (cleanText.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("没有可朗读的文本"))
            }
            val url = resolveOpenAiSpeechUrl(config.baseUrl, "/audio/speech").getOrElse {
                return@withContext Result.failure(it)
            }
            val body = buildJsonObject {
                put("model", config.ttsModel.trim().ifEmpty { "tts-1" })
                put("input", cleanText.take(4096))
                put("voice", config.openAiVoice.trim().ifEmpty { "alloy" })
                put("response_format", "wav")
            }.toString()
            try {
                val res = binaryPostTransport.postJsonForBytes(
                    url = url,
                    headers = mapOf(
                        "Authorization" to "Bearer $cleanKey",
                        "Content-Type" to "application/json",
                    ),
                    bodyJson = body,
                )
                if (res.code == 404 || res.code == 405) {
                    return@withContext Result.failure(
                        AiSpeechEndpointUnsupportedException("当前服务商不支持语音合成接口（HTTP ${res.code}）"),
                    )
                }
                if (res.code !in 200..299) {
                    val errText = runCatching { res.bytes.toString(Charsets.UTF_8) }.getOrDefault("")
                    return@withContext Result.failure(
                        IOException(OpenAiScheduleImportClient.mapHttpError(res.code, errText, cleanKey)),
                    )
                }
                if (res.bytes.isEmpty()) {
                    return@withContext Result.failure(IOException("语音合成返回空数据"))
                }
                Result.success(res.bytes)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Result.failure(IOException(sanitize(e.message, cleanKey)))
            }
        }

    override fun openDeepSeekTtsStream(
        apiKey: String,
        voiceId: String,
        onAudioPcmChunk: (ByteArray) -> Unit,
        onClosed: (errorMessage: String?) -> Unit,
    ): AiTtsStreamSession {
        val cleanKey = apiKey.trim()
        val safeVoice = voiceId.trim().ifEmpty { "stella" }
        val wsBase = baseDeepSeekUrl.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
        val url = "$wsBase/v1/tools/tts?voice_id=$safeVoice&format=pcm&filter_markdown=true"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $cleanKey")
            .build()

        var finishedCleanly = false
        val ws = wsClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    onAudioPcmChunk(bytes.toByteArray())
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val obj = runCatching { JSON.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return
                    val event = (obj["event"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    if (event == "finish") {
                        val code = (obj["code"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
                        finishedCleanly = true
                        if (code == "success" || code.isEmpty()) {
                            onClosed(null)
                        } else {
                            val msg = (obj["message"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                                ?: "语音合成中断 ($code)"
                            onClosed(msg)
                        }
                        webSocket.close(1000, null)
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    if (!finishedCleanly) {
                        finishedCleanly = true
                        onClosed(null)
                    }
                    webSocket.close(1000, null)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (!finishedCleanly) {
                        finishedCleanly = true
                        onClosed(sanitize(t.message, cleanKey))
                    }
                }
            },
        )

        return object : AiTtsStreamSession {
            override fun sendText(text: String) {
                if (text.isEmpty()) return
                val payload = buildJsonObject {
                    put("event", "text")
                    put("text", text)
                }.toString()
                ws.send(payload)
            }

            override fun finishText() {
                ws.send(buildJsonObject { put("event", "finish_text") }.toString())
            }

            override fun close() {
                ws.cancel()
            }
        }
    }

    internal companion object {
        private const val DEEPSEEK_ORIGIN = "https://api.deepseek.com"
        private const val MAX_ASR_BYTES = 8 * 1024 * 1024
        private const val DEEPSEEK_TTS_SEGMENT_LIMIT = 3000
        private const val MAX_RESPONSE_BYTES = 24 * 1024 * 1024
        private val JSON = Json { ignoreUnknownKeys = true }

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }

        internal fun parseBalanceResponse(body: String): AiBalanceInfo? {
            val root = runCatching { JSON.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
            val available = (root["is_available"] as? JsonPrimitive)?.booleanOrNull ?: false
            val infos = root["balance_infos"] as? JsonArray
            val first = infos?.firstOrNull() as? JsonObject
            return AiBalanceInfo(
                isAvailable = available,
                currency = (first?.get("currency") as? JsonPrimitive)?.content ?: "CNY",
                totalBalance = (first?.get("total_balance") as? JsonPrimitive)?.content ?: "0.00",
                grantedBalance = (first?.get("granted_balance") as? JsonPrimitive)?.content ?: "0.00",
                toppedUpBalance = (first?.get("topped_up_balance") as? JsonPrimitive)?.content ?: "0.00",
            )
        }

        internal fun splitForTts(text: String, maxChars: Int): List<String> {
            val clean = text.trim()
            if (clean.isEmpty()) return emptyList()
            if (clean.length <= maxChars) return listOf(clean)
            val result = mutableListOf<String>()
            var cursor = 0
            while (cursor < clean.length) {
                val end = (cursor + maxChars).coerceAtMost(clean.length)
                if (end == clean.length) {
                    result += clean.substring(cursor).trim()
                    break
                }
                val slice = clean.substring(cursor, end)
                val breakIdx = slice.lastIndexOfAny(charArrayOf('\n', '。', '！', '？', '.', '!', '?'))
                val splitAt = if (breakIdx > maxChars / 2) cursor + breakIdx + 1 else end
                val part = clean.substring(cursor, splitAt).trim()
                if (part.isNotEmpty()) result += part
                cursor = splitAt
            }
            return result
        }

        internal fun wrapPcmAsWav(chunks: List<ByteArray>, sampleRateHz: Int): ByteArray {
            val dataSize = chunks.sumOf { it.size }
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
            chunks.forEach { out.write(it) }
            return out.toByteArray()
        }

        private fun sanitize(message: String?, apiKey: String): String {
            val clean = message?.trim().orEmpty().ifEmpty { "网络请求失败" }
            return if (apiKey.isNotBlank()) clean.replace(apiKey, "***") else clean
        }

        private suspend fun defaultGet(url: String, headers: Map<String, String>): AiHttpResponse {
            val builder = Request.Builder().url(url).get()
            headers.forEach { (k, v) -> builder.header(k, v) }
            val binary = executeBinary(builder.build())
            return AiHttpResponse(binary.code, binary.bytes.toString(Charsets.UTF_8))
        }

        private suspend fun defaultPostMultipart(
            url: String,
            headers: Map<String, String>,
            parts: List<AiMultipartPart>,
        ): AiHttpResponse {
            val bodyBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
            parts.forEach { part ->
                val bytes = part.fileBytes
                if (bytes != null) {
                    val media = part.mimeType.toMediaTypeOrNull()
                    bodyBuilder.addFormDataPart(
                        part.name,
                        part.fileName ?: "file.bin",
                        bytes.toRequestBody(media),
                    )
                } else {
                    bodyBuilder.addFormDataPart(part.name, part.value)
                }
            }
            val builder = Request.Builder().url(url).post(bodyBuilder.build())
            headers.forEach { (k, v) -> builder.header(k, v) }
            val binary = executeBinary(builder.build())
            return AiHttpResponse(binary.code, binary.bytes.toString(Charsets.UTF_8))
        }

        private suspend fun defaultPostJsonForBytes(
            url: String,
            headers: Map<String, String>,
            bodyJson: String,
        ): AiBinaryHttpResponse {
            val builder = Request.Builder()
                .url(url)
                .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            headers.forEach { (k, v) -> builder.header(k, v) }
            return executeBinary(builder.build())
        }

        private suspend fun executeBinary(request: Request): AiBinaryHttpResponse =
            suspendCancellableCoroutine { continuation ->
                val call = defaultHttpClient.newCall(request)
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use { res ->
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(16 * 1024)
                            res.body.byteStream().use { input ->
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    if (out.size() + n > MAX_RESPONSE_BYTES) {
                                        if (continuation.isActive) {
                                            continuation.resumeWithException(IOException("响应体积超出限制"))
                                        }
                                        return
                                    }
                                    out.write(buf, 0, n)
                                }
                            }
                            if (continuation.isActive) {
                                continuation.resume(AiBinaryHttpResponse(res.code, out.toByteArray()))
                            }
                        }
                    }
                })
            }
    }
}
