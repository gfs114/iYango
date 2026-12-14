package com.gfs.iyango.core.domain

/** 支持应用内一键固定到桌面的小组件类型。 */
enum class WidgetPinKind {
    PREVIEW,
    TODAY_SMALL,
    TODAY_LARGE,
    RULER,
    WEEK,
    NEXT_CLASS_PILL,
    EXAM_COUNTDOWN,
}

/** 支持应用内一键添加到下拉控制中心的快捷设置磁贴。 */
enum class QuickTileKind {
    NEXT_CLASS,
    AI_ASSISTANT,
}

/** 请求添加系统快捷磁贴的结果。 */
enum class QuickTilePinResult {
    ADDED,
    ALREADY_ADDED,
    DISMISSED,
    UNSUPPORTED,
    FAILED,
}

/** 应用内一键固定桌面小组件与系统快捷磁贴的平台端口。 */
interface SystemEntryPinPort {
    fun isWidgetPinSupported(): Boolean
    fun requestPinWidget(kind: WidgetPinKind): Boolean
    fun isTilePinSupported(): Boolean
    suspend fun requestAddTile(kind: QuickTileKind): QuickTilePinResult
}
