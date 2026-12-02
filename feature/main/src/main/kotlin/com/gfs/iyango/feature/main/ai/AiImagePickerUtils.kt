package com.gfs.iyango.feature.main.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.gfs.iyango.core.domain.AiFileAttachment
import com.gfs.iyango.core.domain.AiImagePayload
import java.io.ByteArrayOutputStream
import java.util.Locale

private const val MAX_AI_IMAGE_DIMENSION_PX = 1600
private const val MAX_AI_IMAGE_BYTES = 4 * 1024 * 1024
private const val MAX_AI_RAW_URI_BYTES = 24 * 1024 * 1024
private const val MAX_AI_FILE_BYTES = 20 * 1024 * 1024

private val SUPPORTED_FILE_EXTENSIONS = setOf(
    "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx",
    "txt", "md", "csv", "json", "epub", "mobi",
)

internal fun decodeSelectedAiFiles(
    context: Context,
    uris: List<Uri>,
    maxFiles: Int = 3,
): Pair<List<AiFileAttachment>, Int> {
    val result = mutableListOf<AiFileAttachment>()
    var skipped = 0
    for (uri in uris.take(maxFiles)) {
        val file = readAiFileAttachment(context, uri)
        if (file != null) {
            result += file
        } else {
            skipped++
        }
    }
    return result to skipped
}

private fun readAiFileAttachment(context: Context, uri: Uri): AiFileAttachment? = runCatching {
    val resolver = context.contentResolver
    val name = queryAiImageDisplayName(context, uri).ifBlank { "document.txt" }
    val mime = resolver.getType(uri).orEmpty().ifBlank { guessMimeType(name) }
    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val supported = ext in SUPPORTED_FILE_EXTENSIONS || mime.startsWith("text/") || mime == "application/pdf"
    if (!supported) return@runCatching null

    val bytes = resolver.openInputStream(uri)?.use { stream ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            if (out.size() + read > MAX_AI_FILE_BYTES) return@runCatching null
            out.write(buf, 0, read)
        }
        out.toByteArray()
    } ?: return@runCatching null

    if (bytes.isEmpty()) return@runCatching null
    AiFileAttachment(
        localName = name,
        mimeType = mime,
        bytes = bytes,
        sizeBytes = bytes.size.toLong(),
    )
}.getOrNull()

private fun guessMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
    "pdf" -> "application/pdf"
    "doc" -> "application/msword"
    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    "ppt" -> "application/vnd.ms-powerpoint"
    "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    "xls" -> "application/vnd.ms-excel"
    "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    "csv" -> "text/csv"
    "json" -> "application/json"
    "md" -> "text/markdown"
    else -> "text/plain"
}

internal fun decodeSelectedAiImages(
    context: Context,
    uris: List<Uri>,
    maxImages: Int = 4,
): Pair<List<AiImagePayload>, Int> {
    val result = mutableListOf<AiImagePayload>()
    var skipped = 0
    for (uri in uris.take(maxImages)) {
        val payload = compressAiImageUri(context, uri)
        if (payload != null) {
            result += payload
        } else {
            skipped++
        }
    }
    return result to skipped
}

internal fun compressAiImageUri(
    context: Context,
    uri: Uri,
    displayNameOverride: String = "",
): AiImagePayload? = runCatching {
    val resolver = context.contentResolver
    val rawBytes = resolver.openInputStream(uri)?.use { stream ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            if (out.size() + read > MAX_AI_RAW_URI_BYTES) return@runCatching null
            out.write(buf, 0, read)
        }
        out.toByteArray()
    } ?: return@runCatching null

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

    var sample = 1
    while (bounds.outWidth / sample > MAX_AI_IMAGE_DIMENSION_PX ||
        bounds.outHeight / sample > MAX_AI_IMAGE_DIMENSION_PX
    ) {
        sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val sampled = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
        ?: return@runCatching null

    val scaled = try {
        val maxSide = maxOf(sampled.width, sampled.height)
        if (maxSide > MAX_AI_IMAGE_DIMENSION_PX) {
            val ratio = MAX_AI_IMAGE_DIMENSION_PX.toFloat() / maxSide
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
    if (jpegBytes.isEmpty() || jpegBytes.size > MAX_AI_IMAGE_BYTES) return@runCatching null

    val name = displayNameOverride.ifBlank { queryAiImageDisplayName(context, uri) }
    AiImagePayload(
        bytes = jpegBytes,
        mimeType = "image/jpeg",
        displayName = name,
    )
}.getOrNull()

private fun queryAiImageDisplayName(context: Context, uri: Uri): String {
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
