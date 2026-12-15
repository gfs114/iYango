package com.gfs.iyango.core.domain

/** 支持动态切换的桌面图标预设（对应 AndroidManifest 中的互斥 launcher activity-alias）。 */
enum class AppIconPreset(
    val id: String,
    val label: String,
    val aliasClassName: String,
) {
    DEFAULT("default", "晴空蓝", "com.gfs.iyango.LauncherDefault"),
    MIDNIGHT("midnight", "午夜黑", "com.gfs.iyango.LauncherMidnight"),
    EMERALD("emerald", "翡翠绿", "com.gfs.iyango.LauncherEmerald"),
    SUNSET("sunset", "落日橙", "com.gfs.iyango.LauncherSunset"),
    ;

    companion object {
        fun fromId(id: String?): AppIconPreset =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** 桌面图标切换领域端口。 */
interface AppIconPort {
    fun currentIcon(): AppIconPreset = AppIconPreset.DEFAULT
    fun applyIcon(preset: AppIconPreset): Boolean = false
}
