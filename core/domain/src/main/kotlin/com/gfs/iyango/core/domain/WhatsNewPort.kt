package com.gfs.iyango.core.domain

import kotlinx.coroutines.flow.StateFlow

/**
 * 更新说明页分组条目（如「新增」「修复」「优化」）。
 */
data class WhatsNewSection(
    val title: String,
    val items: List<String>,
)

/**
 * 更新后首次打开展示的版本说明模型。
 */
data class WhatsNewRelease(
    val versionCode: Long,
    val versionName: String,
    val publishedAt: String = "",
    val sections: List<WhatsNewSection>,
    val rawNotes: String = "",
) {
    val displayVersion: String
        get() {
            val clean = versionName.trim().removePrefix("v").removePrefix("V")
            return if (clean.isNotEmpty()) "v$clean" else "Build $versionCode"
        }

    val displayDate: String
        get() = publishedAt.trim().take(10)
}

/** 启动期版本升级判定结果。 */
enum class UpgradeCheckOutcome {
    /** 覆盖升级首次打开，应展示全屏更新页。 */
    SHOW_WHATS_NEW,

    /** 全新安装，静默记录当前版本号并跳过。 */
    FRESH_INSTALL_SKIP,

    /** 当前版本已展示过或版本号未变化，跳过。 */
    ALREADY_SEEN,
}

/**
 * 纯 JVM 升级判定器：
 * - 有历史已读版本号：`current > lastSeen` 触发更新页，否则跳过；
 * - 无历史已读版本号（首次引入本功能的老用户升级或全新安装）：
 *   依据系统安装/更新时间差或存量安装痕迹判定为旧版升级则展示，否则按全新安装静默跳过。
 */
object WhatsNewUpgradeEvaluator {

    /** 系统 `lastUpdateTime - firstInstallTime` 超过该阈值即视为覆盖升级而非首次安装。 */
    const val OVERWRITE_INSTALL_DELTA_MS = 60_000L

    fun evaluate(
        currentVersionCode: Long,
        lastSeenVersionCode: Long?,
        isLegacyUpgrade: Boolean,
    ): UpgradeCheckOutcome {
        if (currentVersionCode <= 0L) return UpgradeCheckOutcome.ALREADY_SEEN
        if (lastSeenVersionCode != null) {
            return if (currentVersionCode > lastSeenVersionCode) {
                UpgradeCheckOutcome.SHOW_WHATS_NEW
            } else {
                UpgradeCheckOutcome.ALREADY_SEEN
            }
        }
        return if (isLegacyUpgrade) {
            UpgradeCheckOutcome.SHOW_WHATS_NEW
        } else {
            UpgradeCheckOutcome.FRESH_INSTALL_SKIP
        }
    }

    fun isOverwriteInstall(firstInstallTimeMs: Long, lastUpdateTimeMs: Long): Boolean =
        firstInstallTimeMs > 0L && lastUpdateTimeMs - firstInstallTimeMs > OVERWRITE_INSTALL_DELTA_MS
}

/**
 * 将 Markdown 变更日志解析为分组结构，自动复用 [AppUpdateReleaseNotesFormatter] 清洗下载表格与校验信息。
 */
object WhatsNewNotesParser {

    private val HEADING_REGEX = Regex("^#{1,3}\\s+(.+)$")
    private val BULLET_PREFIX_REGEX = Regex("^[-*•·]\\s+")
    private val BOLD_WRAP_REGEX = Regex("\\*\\*(.+?)\\*\\*")
    private val INLINE_CODE_REGEX = Regex("`([^`]+)`")

    fun parseSections(rawNotes: String): List<WhatsNewSection> {
        val cleanedBody = AppUpdateReleaseNotesFormatter.extractChangelog(rawNotes)
        if (cleanedBody.isBlank()) return emptyList()

        val result = mutableListOf<WhatsNewSection>()
        var currentTitle: String? = null
        var currentItems = mutableListOf<String>()

        fun flush() {
            if (currentItems.isNotEmpty()) {
                result += WhatsNewSection(
                    title = currentTitle?.takeIf { it.isNotBlank() } ?: "更新内容",
                    items = currentItems.toList(),
                )
                currentItems = mutableListOf()
            }
        }

        for (rawLine in cleanedBody.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            val heading = HEADING_REGEX.matchEntire(trimmed)
            if (heading != null) {
                flush()
                currentTitle = cleanInlineMarkdown(heading.groupValues[1].trim())
                continue
            }
            val itemText = cleanInlineMarkdown(BULLET_PREFIX_REGEX.replaceFirst(trimmed, "").trim())
            if (itemText.isNotEmpty()) {
                currentItems += itemText
            }
        }
        flush()
        return result
    }

    private fun cleanInlineMarkdown(text: String): String {
        val noLinks = AppUpdateReleaseNotesFormatter.stripMarkdownLinks(text)
        val noBold = BOLD_WRAP_REGEX.replace(noLinks, "$1")
        return INLINE_CODE_REGEX.replace(noBold, "$1").trim()
    }
}

/**
 * 更新后首次打开全屏更新页端口（离线内置 + 安装前缓存 + GitHub Tag 远端兜底）。
 */
interface WhatsNewPort {
    /** 待展示的本次更新说明；非 null 时由主壳在同窗口顶层渲染全屏更新页。 */
    val pendingRelease: StateFlow<WhatsNewRelease?>

    /**
     * 在 IO 调度器评估是否需要展示本次更新页，主线程不接触 PackageManager、偏好或资产文件。
     */
    suspend fun evaluateSyncOnLaunch(): WhatsNewRelease?

    /** 若本地离线资产与缓存均未命中当前版本，异步按当前版本 Tag 拉取 GitHub 更新清单兜底。 */
    suspend fun resolveRemoteFallbackIfNeeded()

    /** 用户关闭更新页，持久化当前版本为已读。 */
    fun markCurrentVersionSeen()

    /** 应用内下载新版 APK 前缓存目标版本更新说明，离线安装完后可直接展示。 */
    fun cachePendingReleaseNotes(
        versionCode: Long,
        versionName: String,
        releaseNotes: String,
        publishedAt: String = "",
    )

    /** 供「版本更新」页手动回看当前版本更新内容。 */
    suspend fun loadCurrentReleaseForReplay(): WhatsNewRelease?
}
