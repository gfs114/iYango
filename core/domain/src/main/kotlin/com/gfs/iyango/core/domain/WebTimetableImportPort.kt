package com.gfs.iyango.core.domain

import java.net.URI

/**
 * 阳光学院官方网页无痕课表导入配置（1:1 对齐鸿蒙 `YguConfig` 与采集安全上限）。
 */
object YguWebConfig {
    const val ORIGIN: String = "https://jwgl.ygu.edu.cn"
    const val BASE: String = "$ORIGIN/jsxsd"
    const val LOGIN: String = "$BASE/"
    const val AUTH_ORIGIN: String = "https://auth.ygu.edu.cn"
    const val AUTH_BASE: String = "$AUTH_ORIGIN/authserver"
    const val COURSE_ENTRY: String = "$BASE/xskb/xskb_list.do"
    const val COURSE_ENTRY_ALL_WEEKS: String = "$COURSE_ENTRY?viweType=0"
    const val EXAM_QUERY: String = "$BASE/xsks/xsksap_query"

    const val ASSET_METADATA_SCRIPT: String = "ygu-timetable-metadata.js"
    const val ASSET_CURRENT_TIMETABLE_SCRIPT: String = "ygu-current-timetable.js"
    const val ASSET_CURRENT_EXAMS_SCRIPT: String = "ygu-current-exams.js"

    const val MAX_SCRIPT_BYTES: Int = 65_536
    const val MAX_METADATA_JSON_CHARS: Int = 32_768
    const val MAX_PAGE_PAYLOAD_CHARS: Int = 12_582_912
    const val MAX_TABLE_HTML_CHARS: Int = 2_097_152
    const val MAX_SEMESTERS: Int = 64
    const val EXTRACT_TIMEOUT_MS: Long = 15_000L
    const val MAX_AUTO_NAVIGATIONS: Int = 3
    const val MAX_METADATA_RETRIES: Int = 8
    const val METADATA_RETRY_DELAY_MS: Long = 1_000L
}

/**
 * 阳光学院官方网页安全导航与净化 HTML 校验策略（纯 JVM，零 Android 依赖）。
 *
 * 与鸿蒙 `YguWebLoginSession` / `YguCurrentPageReader` / `YguMetadataReader` 保持同一套白名单边界。
 */
object YguWebNavigationPolicy {

    private val CONTROL_OR_SPACE_OR_BACKSLASH = Regex(
        """[\\\u0000-\u0020\u007F]|%(?:[01][0-9a-fA-F]|7[fF])""",
    )
    private val PATH_TRAVERSAL_OR_ENCODED = Regex(
        """/\.{1,2}(?:/|$)|%(?:2e|2f|5c|25)""",
        RegexOption.IGNORE_CASE,
    )
    private val SCHOOL_TERM = Regex("""^\d{4}-\d{4}-[1-3]$""")
    private val TEMPLATE_ID = Regex("""^[-A-Za-z0-9_]{1,128}$""")
    private val HTML_TAG = Regex("""<[^>]*>""")
    private val SAFE_TAG = Regex(
        """^</?(?:table|thead|tbody|tfoot|tr|th|td|div|span|font|p|br|hr|b|strong|em|i)""" +
            """(?: (?:rowspan|colspan)="[1-9][0-9]{0,2}"| class="kbcontent"|""" +
            """ title="(?:老师|教师|授课教师|教室|地点|上课地点|周次|课程名称)")*>$""",
    )

    val ALLOWED_METADATA_STATUSES: Set<String> = setOf(
        "unknown",
        "home",
        "login",
        "loading",
        "limit",
        "multiple",
        "timetable",
    )

    /** 仅允许 HTTPS `jwgl.ygu.edu.cn` 的 `/jsxsd` 与 `/jsxsd/...` 路径，拒绝穿越与控制字符。 */
    fun allowsNavigation(url: String): Boolean {
        if (url.isEmpty() || url != url.trim()) return false
        if (CONTROL_OR_SPACE_OR_BACKSLASH.containsMatchIn(url)) return false
        val matchesPrefix = url == YguWebConfig.BASE ||
            url == YguWebConfig.LOGIN ||
            url.startsWith(YguWebConfig.LOGIN)
        if (!matchesPrefix) return false
        val pathname = url.substringBefore('?').substringBefore('#')
        if (PATH_TRAVERSAL_OR_ENCODED.containsMatchIn(pathname)) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.host.equals("jwgl.ygu.edu.cn", ignoreCase = true)) return false
        if (uri.port != -1) return false
        if (uri.rawUserInfo != null) return false
        val rawPath = uri.rawPath.orEmpty()
        return rawPath == "/jsxsd" || rawPath.startsWith("/jsxsd/")
    }

    /** 仅允许 HTTPS `auth.ygu.edu.cn` 的 `/authserver` 与 `/authserver/...` 统一身份认证路径。 */
    fun allowsAuthNavigation(url: String): Boolean {
        if (url.isEmpty() || url != url.trim()) return false
        if (CONTROL_OR_SPACE_OR_BACKSLASH.containsMatchIn(url)) return false
        val matchesPrefix = url == YguWebConfig.AUTH_BASE ||
            url.startsWith("${YguWebConfig.AUTH_BASE}/") ||
            url.startsWith("${YguWebConfig.AUTH_BASE}?")
        if (!matchesPrefix) return false
        val pathname = url.substringBefore('?').substringBefore('#')
        if (PATH_TRAVERSAL_OR_ENCODED.containsMatchIn(pathname)) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.host.equals("auth.ygu.edu.cn", ignoreCase = true)) return false
        if (uri.port != -1) return false
        if (uri.rawUserInfo != null) return false
        val rawPath = uri.rawPath.orEmpty()
        return rawPath == "/authserver" || rawPath.startsWith("/authserver/")
    }

    /** 允许受控 WebView 在教务系统与学校统一身份认证之间往返跳转。 */
    fun allowsBrowserNavigation(url: String): Boolean =
        allowsNavigation(url) || allowsAuthNavigation(url)

    /**
     * 统一身份认证回调教务时后端常拼出 `http://jwgl.ygu.edu.cn/jsxsd/?ticket=...`；
     * 仅对严格匹配的教务 `/jsxsd` 路径升级为 `https://`，其余地址一律返回 null。
     */
    fun upgradeJwglHttpCallback(url: String): String? {
        if (!url.startsWith("http://", ignoreCase = true)) return null
        val candidate = "https://${url.substring("http://".length)}"
        return candidate.takeIf(::allowsNavigation)
    }

    /** 允许空子框架 `about:blank`（避免拦截学校框架初始化空白 iframe），主文档严格禁用。 */
    fun allowsSubframeNavigation(url: String): Boolean =
        url == "about:blank" || allowsNavigation(url)

    /** 受控 WebView 的子框架白名单（支持教务页与统一身份认证页）。 */
    fun allowsBrowserSubframeNavigation(url: String): Boolean =
        url == "about:blank" || allowsBrowserNavigation(url)

    fun isValidCourseEntryNavigateUrl(url: String): Boolean =
        allowsNavigation(url) && url.startsWith("${YguWebConfig.COURSE_ENTRY}?")

    fun isValidSchoolTerm(term: String): Boolean = SCHOOL_TERM.matches(term)

    fun isValidTemplateId(templateId: String): Boolean = TEMPLATE_ID.matches(templateId)

    /**
     * 校验只读 JS 脚本返回的净化课表 HTML：
     * 必须为单张 `<table>...</table>`，且全部标签与属性严格命中白名单、无未闭合 `<`。
     */
    fun isSanitizedTable(html: String): Boolean {
        if (html.isEmpty() || html.length > YguWebConfig.MAX_TABLE_HTML_CHARS) return false
        if (!html.startsWith("<table>") || !html.endsWith("</table>")) return false
        val tags = HTML_TAG.findAll(html).map { it.value }.toList()
        if (tags.isEmpty()) return false
        for (tag in tags) {
            if (!SAFE_TAG.matches(tag)) return false
        }
        return html.replace(HTML_TAG, "").indexOf('<') < 0
    }
}

/** 从当前网页只读采集到的课表页面元数据。 */
data class YguWebTimetableMetadata(
    val status: String = "unknown",
    val source: String = "",
    val navigateUrl: String = "",
    val schoolTerm: String = "",
    val templateId: String = "",
    val allWeeks: Boolean = false,
    val semesters: List<String> = emptyList(),
    /** 从教务页识别到的当前教学周（1..30），未识别为 0。 */
    val currentWeek: Int = 0,
)

/** 自动协同状态机对当前网页状态给出的下一步动作。 */
sealed interface YguWebSyncAction {
    data object Wait : YguWebSyncAction
    data object Login : YguWebSyncAction
    data object Manual : YguWebSyncAction
    data class Navigate(
        val url: String,
        val metadata: YguWebTimetableMetadata,
    ) : YguWebSyncAction

    data class Read(
        val metadata: YguWebTimetableMetadata,
    ) : YguWebSyncAction
}

/**
 * 网页课表自动协同状态机（1:1 对齐鸿蒙 `YguSyncCoordinator`）。
 *
 * - 登录页静默等待；
 * - 首页自动跳转课表入口（`viweType=0`）；
 * - 单周课表自动切到完整周次（`zc=`）；
 * - 完整学期课表就绪后触发一次自动采集，并记录完成态避免重复读取；
 * - 自动跳转有界去重（最多 3 跳），防止异常重定向循环。
 */
class YguWebSyncCoordinator {

    private val visitedDestinations = LinkedHashSet<String>()
    private var completed: Boolean = false

    fun reset() {
        visitedDestinations.clear()
        completed = false
    }

    fun decide(metadata: YguWebTimetableMetadata): YguWebSyncAction {
        if (completed) return YguWebSyncAction.Wait
        return when (metadata.status) {
            "login" -> YguWebSyncAction.Login
            "timetable" -> {
                if (metadata.allWeeks) {
                    completed = true
                    YguWebSyncAction.Read(metadata)
                } else {
                    val target = metadata.navigateUrl
                    if (
                        YguWebNavigationPolicy.isValidCourseEntryNavigateUrl(target) &&
                        visitedDestinations.size < YguWebConfig.MAX_AUTO_NAVIGATIONS &&
                        visitedDestinations.add(target)
                    ) {
                        YguWebSyncAction.Navigate(target, metadata)
                    } else {
                        YguWebSyncAction.Manual
                    }
                }
            }
            "home" -> {
                val target = YguWebConfig.COURSE_ENTRY_ALL_WEEKS
                if (
                    visitedDestinations.size < YguWebConfig.MAX_AUTO_NAVIGATIONS &&
                    visitedDestinations.add(target)
                ) {
                    YguWebSyncAction.Navigate(target, metadata)
                } else {
                    YguWebSyncAction.Manual
                }
            }
            "loading" -> YguWebSyncAction.Wait
            else -> YguWebSyncAction.Manual
        }
    }
}

/** 网页课表 HTML 本地解析结果；就绪后直接交由 [ScheduleTransferPort.read] 生成标准预览。 */
sealed interface WebTimetableParseResult {

    data class Ready(
        val scheduleJsonBytes: ByteArray,
        val warnings: List<String> = emptyList(),
        val schoolTerm: String? = null,
        val campusCode: String? = null,
        val campusLabel: String? = null,
        val isMixedCampus: Boolean = false,
    ) : WebTimetableParseResult {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Ready) return false
            return scheduleJsonBytes.contentEquals(other.scheduleJsonBytes) &&
                warnings == other.warnings &&
                schoolTerm == other.schoolTerm &&
                campusCode == other.campusCode &&
                campusLabel == other.campusLabel &&
                isMixedCampus == other.isMixedCampus
        }

        override fun hashCode(): Int {
            var result = scheduleJsonBytes.contentHashCode()
            result = 31 * result + warnings.hashCode()
            result = 31 * result + (schoolTerm?.hashCode() ?: 0)
            result = 31 * result + (campusCode?.hashCode() ?: 0)
            result = 31 * result + (campusLabel?.hashCode() ?: 0)
            result = 31 * result + isMixedCampus.hashCode()
            return result
        }
    }

    data class Failed(
        val message: String,
        val issues: List<String> = emptyList(),
    ) : WebTimetableParseResult
}

/**
 * 阳光学院官方网页无痕课表解析端口（纯本地解码与映射，不触碰网络与账号会话）。
 */
interface WebTimetableImportPort {

    /** 解析 `ygu-timetable-metadata.js` 通过 `evaluateJavascript` 返回的 JSON 载荷。 */
    fun decodeMetadataPayload(rawJsResult: String): YguWebTimetableMetadata

    /** 解析 `ygu-current-timetable.js` 返回的 JSON 载荷并转为标准交换 JSON 字节。 */
    fun parseCurrentPagePayload(
        rawJsResult: String,
        schoolTerm: String? = null,
        campusCode: String? = null,
    ): WebTimetableParseResult

    /** 带自动识别当前周次的载荷解析；默认回退到三参重载。 */
    fun parseCurrentPagePayload(
        rawJsResult: String,
        schoolTerm: String?,
        campusCode: String?,
        currentWeek: Int?,
    ): WebTimetableParseResult = parseCurrentPagePayload(rawJsResult, schoolTerm, campusCode)

    /** 直接解析已通过白名单净化的 `<table>...</table>` HTML 并转为标准交换 JSON 字节。 */
    fun parseSanitizedHtml(
        html: String,
        schoolTerm: String? = null,
        campusCode: String? = null,
    ): WebTimetableParseResult

    /** 带自动识别当前周次的净化 HTML 解析；默认回退到三参重载。 */
    fun parseSanitizedHtml(
        html: String,
        schoolTerm: String?,
        campusCode: String?,
        currentWeek: Int?,
    ): WebTimetableParseResult = parseSanitizedHtml(html, schoolTerm, campusCode)
}
