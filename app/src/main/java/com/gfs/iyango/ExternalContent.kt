package com.gfs.iyango

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.gfs.iyango.core.domain.AiImagePayload

internal val SHARE_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")

internal fun Context.isExternalContentUri(uri: Uri): Boolean =
    uri.scheme == ContentResolver.SCHEME_CONTENT && !uri.authority.isNullOrBlank() &&
        uri.authority?.substringAfterLast('@') != "$packageName.fileprovider"

internal fun Context.resolveDisplayName(uri: Uri, fallback: String): String {
    val queried = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx)?.trim() else null
            } else {
                null
            }
        }
    }.getOrNull().orEmpty()
    return queried.ifBlank {
        uri.lastPathSegment.orEmpty().substringAfterLast('/').ifBlank { fallback }
    }
}

internal fun Context.compressSharedImageUri(uri: Uri, resolvedName: String = ""): AiImagePayload? = runCatching {
    val raw = readCappedBytes(uri, maxBytes = 24 * 1024 * 1024) ?: return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    val maxDim = 1600
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
        sample *= 2
    }
    val sampled = BitmapFactory.decodeByteArray(
        raw,
        0,
        raw.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return@runCatching null
    val scaled = try {
        val maxSide = maxOf(sampled.width, sampled.height)
        if (maxSide > maxDim) {
            val ratio = maxDim.toFloat() / maxSide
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
        val out = java.io.ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        out.toByteArray()
    } finally {
        scaled.recycle()
    }
    if (jpegBytes.isEmpty() || jpegBytes.size > 4 * 1024 * 1024) return@runCatching null
    val name = resolvedName.ifBlank { uri.lastPathSegment.orEmpty().substringAfterLast('/') }
    AiImagePayload(bytes = jpegBytes, mimeType = "image/jpeg", displayName = name)
}.getOrNull()

internal fun Context.readCappedBytes(uri: Uri, maxBytes: Int = 5 * 1024 * 1024): ByteArray? = runCatching {
    if (!isExternalContentUri(uri)) return null
    contentResolver.openInputStream(uri)?.use { stream ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        out.toByteArray()
    }
}.getOrNull()
