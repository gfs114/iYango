package com.gfs.iyango.feature.main.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.TransferableContent
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.gfs.iyango.core.domain.AiImagePayload
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_PASTED_IMAGE_RAW_BYTES = 10 * 1024 * 1024
private const val MAX_PASTED_IMAGE_DIMENSION_PX = 1600
private const val MAX_PASTED_IMAGE_OUTPUT_BYTES = 4 * 1024 * 1024

/**
 * 为 AI 输入框挂载系统级富媒体粘贴（Compose Foundation `Modifier.contentReceiver`）：
 * - 在 `onReceive` 同步消费图片 URI 并立刻读取字节（避免临时 ClipData URI 授权失效）；
 * - 随后在 IO 线程压缩至 1600px JPEG 并追加至附件列表；
 * - 未消费的纯文本原样放行给输入框正常插入。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.aiRichImagePasteReceiver(
    enabled: Boolean,
    maxRemainingImages: Int,
    onImagesAdded: (List<AiImagePayload>, skipped: Int) -> Unit,
): Modifier {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestEnabled by rememberUpdatedState(enabled)
    val latestRemaining by rememberUpdatedState(maxRemainingImages)
    val latestOnImagesAdded by rememberUpdatedState(onImagesAdded)

    val listener = remember(context, scope) {
        ReceiveContentListener { transferableContent: TransferableContent ->
            if (!latestEnabled || !transferableContent.hasMediaType(MediaType.Image)) {
                return@ReceiveContentListener transferableContent
            }
            val remaining = latestRemaining.coerceAtLeast(0)
            val snapshots = mutableListOf<PastedRawImage>()
            var skipped = 0
            val unconsumed = transferableContent.consume { item ->
                val uri = item.uri ?: return@consume false
                if (!isSupportedImageUri(context, uri)) return@consume false
                if (snapshots.size >= remaining) {
                    skipped++
                    return@consume true
                }
                val raw = readRawPastedImage(context, uri)
                if (raw != null) {
                    snapshots += raw
                } else {
                    skipped++
                }
                true
            }
            if (snapshots.isNotEmpty() || skipped > 0) {
                scope.launch {
                    val (compressed, decodeSkipped) = withContext(Dispatchers.IO) {
                        val list = mutableListOf<AiImagePayload>()
                        var failed = 0
                        for (item in snapshots) {
                            val payload = compressRawPastedImage(item)
                            if (payload != null) list += payload else failed++
                        }
                        list to failed
                    }
                    latestOnImagesAdded(compressed, skipped + decodeSkipped)
                }
            }
            unconsumed
        }
    }
    return this.contentReceiver(listener)
}

private data class PastedRawImage(
    val bytes: ByteArray,
    val displayName: String,
)

private fun isSupportedImageUri(context: Context, uri: Uri): Boolean {
    if (uri.scheme != "content") return false
    val mime = runCatching { context.contentResolver.getType(uri).orEmpty() }.getOrDefault("")
    return mime.isEmpty() || mime.startsWith("image/")
}

private fun readRawPastedImage(context: Context, uri: Uri): PastedRawImage? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            if (out.size() + read > MAX_PASTED_IMAGE_RAW_BYTES) return@runCatching null
            out.write(buf, 0, read)
        }
        out.toByteArray()
    } ?: return@runCatching null
    if (bytes.isEmpty()) return@runCatching null
    val name = queryPastedDisplayName(context, uri).ifBlank { "pasted_image.jpg" }
    PastedRawImage(bytes = bytes, displayName = name)
}.getOrNull()

private fun queryPastedDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val value = cursor.getString(idx)
                    if (!value.isNullOrBlank()) return value
                }
            }
        }
    }
    return uri.lastPathSegment.orEmpty().substringAfterLast('/')
}

private fun compressRawPastedImage(raw: PastedRawImage): AiImagePayload? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(raw.bytes, 0, raw.bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

    var sample = 1
    while (bounds.outWidth / sample > MAX_PASTED_IMAGE_DIMENSION_PX ||
        bounds.outHeight / sample > MAX_PASTED_IMAGE_DIMENSION_PX
    ) {
        sample *= 2
    }
    val sampled = BitmapFactory.decodeByteArray(
        raw.bytes,
        0,
        raw.bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return@runCatching null

    val scaled = try {
        val maxSide = maxOf(sampled.width, sampled.height)
        if (maxSide > MAX_PASTED_IMAGE_DIMENSION_PX) {
            val ratio = MAX_PASTED_IMAGE_DIMENSION_PX.toFloat() / maxSide
            val w = (sampled.width * ratio).toInt().coerceAtLeast(1)
            val h = (sampled.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(sampled, w, h, true).also {
                if (it !== sampled) sampled.recycle()
            }
        } else {
            sampled
        }
    } catch (t: Throwable) {
        sampled.recycle()
        throw t
    }

    val jpegBytes = try {
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        out.toByteArray()
    } finally {
        scaled.recycle()
    }
    if (jpegBytes.isEmpty() || jpegBytes.size > MAX_PASTED_IMAGE_OUTPUT_BYTES) return@runCatching null
    AiImagePayload(
        bytes = jpegBytes,
        mimeType = "image/jpeg",
        displayName = raw.displayName,
    )
}.getOrNull()
