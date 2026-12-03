package com.gfs.iyango.core.domain

/**
 * 免权限保存 PNG 到系统相册端口（P0-5.1）。
 *
 * Android 10+ 走 MediaStore（零存储权限）；低版本返回 [GalleryExportResult.Unsupported]，
 * 由调用方回退 SAF 流程。实现方负责内部捕获全部异常，不向调用方抛出。
 */
interface GalleryExportPort {

    /**
     * 把 PNG 字节保存到相册的 Pictures/iYango 目录。
     *
     * @param pngBytes PNG 图片字节。
     * @param displayName 展示名（不含扩展名）；实现方负责安全化与时间戳去重。
     * @return 保存结果；绝不以异常形式失败。
     */
    suspend fun saveToGallery(pngBytes: ByteArray, displayName: String): GalleryExportResult
}

/** 相册保存结果。 */
sealed interface GalleryExportResult {

    /** 保存成功；[uri] 为内容条目地址。 */
    data class Saved(val uri: String) : GalleryExportResult

    /** 保存失败；[reason] 为失败原因（用于极简反馈）。 */
    data class Failed(val reason: String) : GalleryExportResult

    /** 当前系统不支持免权限保存（API 26-28），调用方回退 SAF。 */
    data object Unsupported : GalleryExportResult
}