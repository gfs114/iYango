package com.gfs.iyango.data.school.ygu

import java.net.URI

/** 阳光学院强智教务与统一身份认证的固定端点。 */
internal object YguConfig {
    const val ID: String = "ygu"
    const val NAME: String = "阳光学院教务系统"
    const val ORIGIN: String = "https://jwgl.ygu.edu.cn"
    const val BASE: String = "$ORIGIN/jsxsd"
    const val LOGIN: String = "$BASE/"
    const val LOGON: String = "$BASE/xk/LoginToXkLdap"
    const val HOME: String = "$BASE/framework/xsMainV.htmlx"
    const val PROFILE_HOME: String = "$BASE/framework/xsMainV_new.htmlx?t1=1&ggflag=&jumpid="
    const val COURSE_ENTRY: String = "$BASE/xskb/xskb_list.do"
    const val WRAPPER: String = "$BASE/framework/xsMainV.htmlx?jumpUrl=/view/kbxx/kbcx/kbxx_xzb_ljjy.jsp"
    const val TIMETABLE: String = "$BASE/view/kbxx/kbcx/kbxx_xzb_ljjy.jsp"
    const val CURRICULUM_PROGRESS: String = "$BASE/xxwcqk/xxwcqkOnkclb.do?isdb=0"
    const val EXAM_QUERY: String = "$BASE/xsks/xsksap_query"
    const val EXAM_LIST: String = "$BASE/xsks/xsksap_list"

    const val AUTH_ORIGIN: String = "https://auth.ygu.edu.cn"
    const val AUTH_BASE: String = "$AUTH_ORIGIN/authserver"
    const val AUTH_LOGIN: String = "$AUTH_BASE/login"
    const val AUTH_CHECK_CAPTCHA: String = "$AUTH_BASE/checkNeedCaptcha.htl"

    private val UNSAFE_URL_CHARS = Regex("""[\\\r\n\u0000-\u0020\u007F]|%(?:[01][0-9a-fA-F]|7[fF])""")
    private val PATH_TRAVERSAL = Regex("""/\.{1,2}(?:/|$)|%(?:2e|2f|5c|25)""", RegexOption.IGNORE_CASE)

    /** 只允许访问学校站点下的 jsxsd 路径；登录重定向额外允许站点根。 */
    fun allowedRequestUrl(url: String): Boolean {
        if (url == ORIGIN || url == "$ORIGIN/") return true
        return url.startsWith("$ORIGIN/jsxsd/")
    }

    /** 只允许访问阳光学院统一身份认证（CAS）的 `/authserver` 路径。 */
    fun allowedAuthRequestUrl(url: String): Boolean {
        if (url.isEmpty() || url != url.trim()) return false
        if (UNSAFE_URL_CHARS.containsMatchIn(url)) return false
        val matchesPrefix = url == AUTH_BASE ||
            url.startsWith("$AUTH_BASE/") ||
            url.startsWith("$AUTH_BASE?")
        if (!matchesPrefix) return false
        val pathname = url.substringBefore('?').substringBefore('#')
        if (PATH_TRAVERSAL.containsMatchIn(pathname)) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.host.equals("auth.ygu.edu.cn", ignoreCase = true)) return false
        if (uri.port != -1 || uri.rawUserInfo != null) return false
        val rawPath = uri.rawPath.orEmpty()
        return rawPath == "/authserver" || rawPath.startsWith("/authserver/")
    }
}
