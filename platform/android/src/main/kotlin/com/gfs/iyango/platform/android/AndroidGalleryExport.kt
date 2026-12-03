package com.gfs.iyango.platform.android

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.gfs.iyango.core.domain.GalleryExportPort
import com.gfs.iyango.core.domain.GalleryExportResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [GalleryExportPort] 的 MediaStore 实现（P0-5.1）。
 *
 * API 29+ 通过 `IS_PENDING` 两段式写入免权限落盘 Pictures/iYango；
 * 任一步失败立即回收半成品条目，相册不残留 0 字节损坏图；
 * API 26-28 返回 [GalleryExportResult.Unsupported] 由 UI 回退 SAF。
 */
@Singleton
class AndroidGalleryExport @Inject constructor(
    @ApplicationContext private val context: Context,
) : GalleryExportPort {

    override suspend fun saveToGallery(
        pngBytes: ByteArray,
        displayName: String,
    ): GalleryExportResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext GalleryExportResult.Unsupported
        }
        if (pngBytes.isEmpty()) {
            return@withContext GalleryExportResult.Failed("图片内容为空")
        }
        val safeName = displayName.replace(Regex("[\\\\/:*?\"<>|]"), "-").ifBlank { "iYango" }
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val resolver = context.contentResolver
        val uri = runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$safeName-$stamp.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, RELATIVE_PATH)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return@withContext GalleryExportResult.Failed("无法创建相册条目")

        val written = runCatching {
            resolver.openOutputStream(uri)?.use { stream ->
                stream.write(pngBytes)
                stream.flush()
                true
            } ?: false
        }.getOrDefault(false)

        if (!written) {
            runCatching { resolver.delete(uri, null, null) }
            return@withContext GalleryExportResult.Failed("写入图片失败")
        }

        val published = runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, values, null, null) > 0
        }.getOrDefault(false)

        if (!published) {
            runCatching { resolver.delete(uri, null, null) }
            GalleryExportResult.Failed("发布图片失败")
        } else {
            GalleryExportResult.Saved(uri.toString())
        }
    }

    private companion object {
        const val RELATIVE_PATH = "Pictures/iYango"
    }
}