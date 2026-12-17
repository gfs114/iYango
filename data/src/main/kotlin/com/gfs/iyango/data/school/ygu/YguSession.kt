package com.gfs.iyango.data.school.ygu

/** 学校会话判定与同站 URL 归一化。 */
internal object YguSession {

    private val LOGIN_PAGE = Regex(
        "<title[^>]*>\\s*登录\\s*</title>|LoginToXkLdap|请先登录系统|name\\s*=\\s*[\"']?userPassword|" +
            "auth\\.ygu\\.edu\\.cn/authserver/login|统一身份认证平台|id\\s*=\\s*[\"']pwdFromId[\"']",
        RegexOption.IGNORE_CASE,
    )
    private val AUTHENTICATED = Regex(
        "(?:href|src)\\s*=\\s*[\"'][^\"']*(?:method=exit|logout|Logout|kbxx_xzb_ljjy\\.jsp)",
        RegexOption.IGNORE_CASE,
    )
    private val CONTENT_CLASS = Regex("class\\s*=\\s*[\"'][^\"']*\\bkbcontent\\b", RegexOption.IGNORE_CASE)
    private val JS_CAS_REDIRECT = Regex(
        """(?:window|top|self)?\.?location(?:\.href)?\s*(?:=|\()\s*["'](https://auth\.ygu\.edu\.cn/authserver/login[^"'<>\r\n]*)["']""",
        RegexOption.IGNORE_CASE,
    )
    private val JWGL_HTTP_CALLBACK = Regex(
        """^http://jwgl\.ygu\.edu\.cn(/jsxsd(?:/.*|\?.*|#.*)?)$""",
        RegexOption.IGNORE_CASE,
    )

    fun isLoginPage(body: String): Boolean = LOGIN_PAGE.containsMatchIn(body)

    fun isAuthenticated(body: String): Boolean {
        if (isLoginPage(body)) return false
        return AUTHENTICATED.containsMatchIn(body) || CONTENT_CLASS.containsMatchIn(body)
    }

    /** 判断 URL 是否指向统一身份认证登录地址。 */
    fun isAuthLoginDestination(url: String): Boolean {
        val decoded = YguHtml.decode(url).trim()
        if (!YguConfig.allowedAuthRequestUrl(decoded)) return false
        val path = decoded.removePrefix(YguConfig.AUTH_ORIGIN).substringBefore('?').substringBefore('#')
        return path == "/authserver/login" || path.startsWith("/authserver/login/")
    }

    /** 从 3xx Location 或强智 CAS 过滤器的 JS 跳转脚本中提取受信任的统一身份认证登录地址。 */
    fun extractCasLoginUrl(body: String, location: String = ""): String? {
        if (location.isNotBlank()) {
            val candidate = YguHtml.decode(location).trim()
            if (isAuthLoginDestination(candidate)) return candidate
        }
        val match = JS_CAS_REDIRECT.find(body) ?: return null
        val candidate = YguHtml.decode(match.groupValues[1]).trim()
        return candidate.takeIf(::isAuthLoginDestination)
    }

    /** 把统一身份认证站内的相对/绝对链接规范成受信任的 `/authserver/...` 绝对地址。 */
    fun resolveAuthUrl(link: String, fromUrl: String): String {
        val input = YguHtml.decode(link).trim()
        if (input.isEmpty() || Regex("[\\\\\\r\\n\\u0000-\\u0020]").containsMatchIn(input)) return ""
        val absolute: String = when {
            input.startsWith("https://") -> input
            input.startsWith("//") -> "https:$input"
            Regex("^[A-Za-z][A-Za-z0-9+.-]*:").containsMatchIn(input) -> return ""
            input.startsWith("/") -> YguConfig.AUTH_ORIGIN + input
            else -> {
                val path = fromUrl.substringBefore('?').substringBefore('#')
                path.substring(0, path.lastIndexOf('/') + 1) + input
            }
        }
        return absolute.takeIf(YguConfig::allowedAuthRequestUrl).orEmpty()
    }

    /**
     * 解析 CAS 回调到教务系统的地址：后端常拼出 `http://jwgl.ygu.edu.cn/jsxsd/?ticket=...`，
     * 仅对严格匹配的教务 `/jsxsd` 路径升级为 HTTPS 并走原有同源校验。
     */
    fun resolveJwglCallbackUrl(location: String, fromUrl: String): String {
        val decoded = YguHtml.decode(location).trim()
        val match = JWGL_HTTP_CALLBACK.matchEntire(decoded)
        val raw = if (match != null) {
            "${YguConfig.ORIGIN}${match.groupValues[1]}"
        } else {
            decoded
        }
        val normalized = when {
            raw == "${YguConfig.ORIGIN}/jsxsd" -> "${YguConfig.ORIGIN}/jsxsd/"
            raw.startsWith("${YguConfig.ORIGIN}/jsxsd?") ->
                "${YguConfig.ORIGIN}/jsxsd/?${raw.substringAfter("${YguConfig.ORIGIN}/jsxsd?")}"
            raw.startsWith("${YguConfig.ORIGIN}/jsxsd#") ->
                "${YguConfig.ORIGIN}/jsxsd/#${raw.substringAfter("${YguConfig.ORIGIN}/jsxsd#")}"
            else -> raw
        }
        return resolveUrl(normalized, fromUrl)
    }

    /**
     * 把页面里的链接规范成学校站点内的绝对地址；任何越界/编码绕过都返回空串。
     */
    fun resolveUrl(link: String, fromUrl: String): String {
        val input = YguHtml.decode(link).trim()
        if (input.isEmpty() || Regex("[\\\\\\r\\n\\u0000-\\u0020]").containsMatchIn(input)) return ""
        val absolute: String = when {
            input.startsWith("https://") -> input
            input.startsWith("//") -> "https:$input"
            Regex("^[A-Za-z][A-Za-z0-9+.-]*:").containsMatchIn(input) -> return ""
            input.startsWith("/") -> YguConfig.ORIGIN + input
            else -> {
                val path = fromUrl.substringBefore('?').substringBefore('#')
                path.substring(0, path.lastIndexOf('/') + 1) + input
            }
        }
        if (!absolute.startsWith("${YguConfig.ORIGIN}/jsxsd/")) return ""
        val tail = absolute.substring(YguConfig.ORIGIN.length)
        val queryIndex = tail.indexOfFirst { it == '?' || it == '#' }
        val pathname = if (queryIndex < 0) tail else tail.substring(0, queryIndex)
        val suffix = if (queryIndex < 0) "" else tail.substring(queryIndex)
        if (Regex("%(?:2e|2f|5c|25|[01][0-9a-f]|7f)", RegexOption.IGNORE_CASE).containsMatchIn(pathname)) {
            return ""
        }
        val segments = ArrayDeque<String>()
        for (part in pathname.split('/')) {
            if (part == "..") {
                segments.removeLastOrNull()
            } else if (part.isNotEmpty() && part != ".") {
                segments.addLast(part)
            }
        }
        val trailingSlash = if (pathname.endsWith('/') && segments.isNotEmpty()) "/" else ""
        val normalized = "${YguConfig.ORIGIN}/${segments.joinToString("/")}$trailingSlash$suffix"
        return if (normalized.startsWith("${YguConfig.ORIGIN}/jsxsd/")) normalized else ""
    }

    fun contentLinks(body: String, fromUrl: String): List<String> {
        val root = YguHtml.parse(body)
        val nodes = root.descendants("iframe") + root.descendants("frame") + root.descendants("a")
        val links = mutableListOf<String>()
        for (node in nodes) {
            val raw = node.attribute(if (node.tag == "a") "href" else "src")
            if (!raw.contains("kbxx") && !raw.contains("/kbcx/")) continue
            val url = resolveUrl(raw, fromUrl)
            if (url.isNotEmpty() && url !in links) links.add(url)
        }
        return links.take(3)
    }
}
