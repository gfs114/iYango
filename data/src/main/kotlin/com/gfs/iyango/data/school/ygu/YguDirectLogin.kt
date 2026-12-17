package com.gfs.iyango.data.school.ygu

import java.net.URLEncoder
import java.security.SecureRandom
import java.security.Security
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 直接凭据登录的结果；rejected 表示学校明确拒绝账号密码，requiresWebLogin 表示需安全验证/网页登录。 */
internal sealed interface YguLoginOutcome {
    data class Success(val cookieHeader: String) : YguLoginOutcome
    data class Rejected(val message: String) : YguLoginOutcome
    data class RequiresWebLogin(val message: String) : YguLoginOutcome
    data class Failed(val message: String) : YguLoginOutcome
}

/** 直连登录 HTTP 传输缝；默认走 [YguHttp]，单测可注入本地桩实现。 */
internal data class YguLoginTransport(
    val getJwgl: suspend (url: String, cookieHeader: String, referer: String) -> YguHttpResponse =
        { url, cookie, referer -> YguHttp.get(url, cookie, referer) },
    val postJwgl: suspend (url: String, body: String, cookieHeader: String, referer: String) -> YguHttpResponse =
        { url, body, cookie, referer -> YguHttp.post(url, body, cookie, referer) },
    val getAuth: suspend (url: String, cookieHeader: String, referer: String, ajax: Boolean) -> YguHttpResponse =
        { url, cookie, referer, ajax -> YguHttp.getAuth(url, cookie, referer, ajax) },
    val postAuth: suspend (url: String, body: String, cookieHeader: String, referer: String) -> YguHttpResponse =
        { url, body, cookie, referer -> YguHttp.postAuth(url, body, cookie, referer) },
)

/**
 * 阳光学院教务双模式直连登录：
 *
 * 1. **统一身份认证（CAS：`auth.ygu.edu.cn`）**：识别 `/jsxsd/` 返回的 JS/3xx 跳转，
 *    隔离独立认证 Cookie 罐、检测 `checkNeedCaptcha.htl`、按官方 `encrypt.js` 规则以
 *    AES-CBC 加密密码提交，并在回调 `http(s)://jwgl.ygu.edu.cn/jsxsd/?ticket=...` 时自动升级 HTTPS
 *    建立教务会话；若服务端要求滑块/图形/动态验证码则立刻返回 [YguLoginOutcome.RequiresWebLogin]
 *    交由用户通过官方网页完成验证，绝不绕过人机校验。
 * 2. **强智原生登录页（`scode`/`sxh`）**：校内直出原生登录页时沿用原三次 Base64 交错编码流程。
 */
internal object YguDirectLogin {

    private const val SPLICE_LIMIT = 55
    private const val DOG_ENCODED = "IA=="
    private const val MAX_REDIRECTS = 8
    private const val CAS_AES_CHARS = "ABCDEFGHJKMNPQRSTWXYZabcdefhijkmnprstwxyz2345678"

    private val SECURE_RANDOM = SecureRandom()

    private val SCOPE = Regex("var\\s+scode\\s*=\\s*\"([A-Za-z0-9]{40,512})\"")
    private val SXH = Regex("var\\s+sxh\\s*=\\s*\"([0-9]{55})\"")
    private val SHOW_MSG = Regex("""\bid\s*=\s*["']showMsg["'][^>]*>([^<]{1,120})<""")
    private val CAS_ERROR_TIP = Regex(
        """\bid\s*=\s*["'](?:showErrorTip|formErrorTip|msg|showMsg)["'][^>]*>([\s\S]{1,240}?)</""",
        RegexOption.IGNORE_CASE,
    )
    private val HTML_TAGS = Regex("<[^>]+>")
    private val CAS_FORM_TAG = Regex("""<form\b[^>]*>[\s\S]*?</form\s*>""", RegexOption.IGNORE_CASE)
    private val CAS_INPUT_TAG = Regex("""<input\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val CAS_NEED_CAPTCHA_JSON = Regex("""["']isNeed["']\s*:\s*true\b""", RegexOption.IGNORE_CASE)
    private val CAS_NEED_CAPTCHA_VAR = Regex("""\bvar\s+needCaptcha\s*=\s*["']true["']""", RegexOption.IGNORE_CASE)
    private val CAS_JS_JWGL_REDIRECT = Regex(
        """(?:window|top|self)?\.?location(?:\.href)?\s*(?:=|\()\s*["'](https?://jwgl\.ygu\.edu\.cn/jsxsd[^"'<>\r\n]*)["']""",
        RegexOption.IGNORE_CASE,
    )

    private const val CREDENTIAL_FIELD = "(?:用户名|用户|[账帐][号户]|学号|工号|密码)"
    private val CREDENTIAL_REJECTION = Regex(
        """^(?:登录失败[：:，,]\s*)?(?:您输入的)?$CREDENTIAL_FIELD(?:[或和、/]$CREDENTIAL_FIELD)?""" +
            """(?:输入)?(?:错误|不正确|有误|不存在)(?=[\s！!。，,；;.]|$)""",
    )
    private val CAS_VERIFICATION_REQUIRED = Regex(
        """验证码|滑块|安全验证|人机|动态码|短信验证|二次验证|二次认证|扫码|风险|异常登录|请先完成验证""",
    )

    internal data class CasFormParams(
        val postUrl: String,
        val execution: String,
        val pwdEncryptSalt: String,
        val lt: String,
        val cllt: String,
        val dllt: String,
        val eventId: String,
        val htmlRequestsCaptcha: Boolean,
    )

    suspend fun login(
        accountInput: String,
        passwordInput: String,
        transport: YguLoginTransport = YguLoginTransport(),
    ): YguLoginOutcome {
        val account = normalizeHalfWidth(accountInput.trim())
        val password = normalizeHalfWidth(passwordInput)
        if (account.isEmpty() || password.isEmpty()) {
            return YguLoginOutcome.Failed("请输入教务账号和密码")
        }
        val jwglJar = YguCookieJar()

        val page = transport.getJwgl(YguConfig.LOGIN, "", YguConfig.LOGIN)
        jwglJar.absorb(page.setCookies)
        val settledPage = followJwglRedirects(jwglJar, page, YguConfig.LOGIN, transport, stopAtCas = true)

        val casUrl = YguSession.extractCasLoginUrl(settledPage.body, settledPage.location)
        if (casUrl != null) {
            return loginViaCas(account, password, casUrl, jwglJar, transport)
        }

        if (settledPage.status !in 200..299 || settledPage.body.isEmpty()) {
            val reason = settledPage.errorMessage.ifEmpty { "HTTP ${settledPage.status}" }
            return YguLoginOutcome.Failed("准备教务登录失败：$reason")
        }
        val scode = SCOPE.find(settledPage.body)?.groupValues?.get(1)
        val sxh = SXH.find(settledPage.body)?.groupValues?.get(1)
        if (scode == null || sxh == null) {
            return YguLoginOutcome.RequiresWebLogin("未能识别教务登录页，请改用网页登录")
        }

        val encoded = buildEncoded(account, password, scode, sxh)
        val form = buildLoginForm(account, password, encoded)
        val logon = transport.postJwgl(YguConfig.LOGON, form, jwglJar.header(), YguConfig.LOGIN)
        jwglJar.absorb(logon.setCookies)
        if (logon.status == 0 || logon.status >= 400) {
            val reason = logon.errorMessage.ifEmpty { "HTTP ${logon.status}" }
            return YguLoginOutcome.Failed("登录请求失败：$reason")
        }
        val settledLogon = followJwglRedirects(jwglJar, logon, YguConfig.LOGON, transport, stopAtCas = true)
        return confirmJwglSession(jwglJar, settledLogon, YguConfig.LOGON, transport)
    }

    private suspend fun loginViaCas(
        account: String,
        password: String,
        initialCasUrl: String,
        jwglJar: YguCookieJar,
        transport: YguLoginTransport,
    ): YguLoginOutcome {
        val authJar = YguCookieJar()
        var currentUrl = initialCasUrl
        var current = transport.getAuth(currentUrl, "", YguConfig.LOGIN, false)
        authJar.absorb(current.setCookies)

        // 跟随认证站内 3xx 重定向；若已直接携带票据跳回教务，立即交接至 jwglJar。
        repeat(MAX_REDIRECTS) {
            if (current.status !in 300..399) return@repeat
            val jwglTarget = YguSession.resolveJwglCallbackUrl(current.location, YguConfig.LOGIN)
            if (jwglTarget.isNotEmpty()) {
                val callback = transport.getJwgl(jwglTarget, jwglJar.header(), "${YguConfig.AUTH_ORIGIN}/")
                jwglJar.absorb(callback.setCookies)
                val settled = followJwglRedirects(jwglJar, callback, jwglTarget, transport, stopAtCas = true)
                return confirmJwglSession(jwglJar, settled, jwglTarget, transport)
            }
            val nextAuthUrl = YguSession.resolveAuthUrl(current.location, currentUrl)
            if (nextAuthUrl.isEmpty()) {
                return YguLoginOutcome.RequiresWebLogin("统一身份认证跳转异常，请改用网页登录")
            }
            current = transport.getAuth(nextAuthUrl, authJar.header(), currentUrl, false)
            authJar.absorb(current.setCookies)
            currentUrl = nextAuthUrl
        }
        if (current.status in 300..399) {
            return YguLoginOutcome.Failed("统一身份认证重定向次数过多")
        }
        if (current.status !in 200..299 || current.body.isEmpty()) {
            val reason = current.errorMessage.ifEmpty { "HTTP ${current.status}" }
            return YguLoginOutcome.Failed("连接统一身份认证失败：$reason")
        }

        val formParams = parseCasForm(current.body, currentUrl)
            ?: return YguLoginOutcome.RequiresWebLogin("未能识别统一身份认证页，请改用网页登录")

        if (formParams.htmlRequestsCaptcha) {
            return YguLoginOutcome.RequiresWebLogin("当前网络需要安全验证，请使用网页登录")
        }

        // 先按官方流程查询是否要求滑块/图形验证码；需要人工校验时直接引导网页登录。
        val checkCaptchaUrl = "${YguConfig.AUTH_CHECK_CAPTCHA}?username=${URLEncoder.encode(account, "UTF-8")}"
        val captchaResp = transport.getAuth(checkCaptchaUrl, authJar.header(), currentUrl, true)
        authJar.absorb(captchaResp.setCookies)
        if (captchaResp.status in 200..299 && CAS_NEED_CAPTCHA_JSON.containsMatchIn(captchaResp.body)) {
            return YguLoginOutcome.RequiresWebLogin("当前网络需要安全验证，请使用网页登录")
        }

        val encryptedPassword = encryptCasPassword(password, formParams.pwdEncryptSalt)
            ?: return YguLoginOutcome.RequiresWebLogin("统一身份认证加密参数异常，请改用网页登录")

        val postBody = buildCasLoginForm(account, encryptedPassword, formParams)
        var postResp = transport.postAuth(formParams.postUrl, postBody, authJar.header(), currentUrl)
        authJar.absorb(postResp.setCookies)
        if (postResp.status == 0 || postResp.status >= 500) {
            val reason = postResp.errorMessage.ifEmpty { "HTTP ${postResp.status}" }
            return YguLoginOutcome.Failed("统一身份认证请求失败：$reason")
        }

        var authStepUrl = formParams.postUrl
        repeat(MAX_REDIRECTS) {
            if (postResp.status !in 300..399) return@repeat
            val jwglTarget = YguSession.resolveJwglCallbackUrl(postResp.location, YguConfig.LOGIN)
            if (jwglTarget.isNotEmpty()) {
                val callback = transport.getJwgl(jwglTarget, jwglJar.header(), "${YguConfig.AUTH_ORIGIN}/")
                jwglJar.absorb(callback.setCookies)
                val settled = followJwglRedirects(jwglJar, callback, jwglTarget, transport, stopAtCas = true)
                return confirmJwglSession(jwglJar, settled, jwglTarget, transport)
            }
            val nextAuthUrl = YguSession.resolveAuthUrl(postResp.location, authStepUrl)
            if (nextAuthUrl.isEmpty()) {
                return YguLoginOutcome.RequiresWebLogin("认证回调超出允许范围，请改用网页登录")
            }
            postResp = transport.getAuth(nextAuthUrl, authJar.header(), authStepUrl, false)
            authJar.absorb(postResp.setCookies)
            authStepUrl = nextAuthUrl
        }
        if (postResp.status in 300..399) {
            return YguLoginOutcome.Failed("统一身份认证重定向次数过多")
        }

        // 兜底：少数节点用 JS 跳转携带 ticket 回教务。
        val jsCallback = CAS_JS_JWGL_REDIRECT.find(postResp.body)?.groupValues?.get(1)
            ?.let { YguSession.resolveJwglCallbackUrl(it, YguConfig.LOGIN) }
            .orEmpty()
        if (jsCallback.isNotEmpty()) {
            val callback = transport.getJwgl(jsCallback, jwglJar.header(), "${YguConfig.AUTH_ORIGIN}/")
            jwglJar.absorb(callback.setCookies)
            val settled = followJwglRedirects(jwglJar, callback, jsCallback, transport, stopAtCas = true)
            return confirmJwglSession(jwglJar, settled, jsCallback, transport)
        }

        return casLoginPageFailure(postResp.body)
    }

    private suspend fun confirmJwglSession(
        jwglJar: YguCookieJar,
        settledLogon: YguHttpResponse,
        referer: String,
        transport: YguLoginTransport,
    ): YguLoginOutcome {
        if (YguSession.extractCasLoginUrl(settledLogon.body, settledLogon.location) != null) {
            return YguLoginOutcome.RequiresWebLogin("统一身份认证未能建立教务会话，请改用网页登录")
        }
        if (YguSession.isLoginPage(settledLogon.body)) {
            return loginPageFailure(settledLogon.body)
        }
        if (settledLogon.status in 200..299 &&
            YguSession.isAuthenticated(settledLogon.body) &&
            jwglJar.has("bzb_jsxsd")
        ) {
            return YguLoginOutcome.Success(jwglJar.header())
        }

        val wrapper = transport.getJwgl(YguConfig.WRAPPER, jwglJar.header(), referer)
        jwglJar.absorb(wrapper.setCookies)
        val settledWrapper = followJwglRedirects(jwglJar, wrapper, YguConfig.WRAPPER, transport, stopAtCas = true)
        if (YguSession.extractCasLoginUrl(settledWrapper.body, settledWrapper.location) != null) {
            return YguLoginOutcome.RequiresWebLogin("教务会话未通过统一身份认证确认，请改用网页登录")
        }
        if (YguSession.isLoginPage(settledWrapper.body)) {
            return loginPageFailure(settledWrapper.body)
        }
        if (settledWrapper.status !in 200..299 || !YguSession.isAuthenticated(settledWrapper.body)) {
            return YguLoginOutcome.Failed("无法确认教务登录状态，请稍后重试")
        }
        if (!jwglJar.has("bzb_jsxsd")) {
            return YguLoginOutcome.Failed("教务会话未能建立，请稍后重试")
        }
        return YguLoginOutcome.Success(jwglJar.header())
    }

    /** 解析金智 IDS 统一身份认证页面的 `pwdFromId` 表单参数（不依赖可见性，兼容隐藏模板块）。 */
    internal fun parseCasForm(body: String, pageUrl: String): CasFormParams? {
        val forms = CAS_FORM_TAG.findAll(body).map { it.value }.toList()
        val targetForm = forms.firstOrNull { formHtml ->
            val opening = formHtml.substringBefore('>')
            extractAttr(opening, "id").equals("pwdFromId", ignoreCase = true)
        } ?: forms.firstOrNull { formHtml ->
            formHtml.contains("userNameLogin", ignoreCase = true) &&
                formHtml.contains("execution", ignoreCase = true)
        } ?: body

        val formOpening = targetForm.substringBefore('>')
        val rawAction = extractAttr(formOpening, "action")
        val resolvedAction = if (rawAction.isNotEmpty()) {
            YguSession.resolveAuthUrl(rawAction, pageUrl)
        } else {
            pageUrl
        }
        if (resolvedAction.isEmpty()) return null
        val pageQuery = pageUrl.substringAfter('?', "")
        val postUrl = if (pageQuery.isNotEmpty() && !resolvedAction.contains('?')) {
            "$resolvedAction?$pageQuery"
        } else {
            resolvedAction
        }

        var execution = ""
        var salt = ""
        var lt = ""
        var cllt = "userNameLogin"
        var dllt = "generalLogin"
        var eventId = "submit"

        for (match in CAS_INPUT_TAG.findAll(targetForm)) {
            val tag = match.value
            val id = extractAttr(tag, "id")
            val name = extractAttr(tag, "name")
            val value = extractAttr(tag, "value")
            when {
                name.equals("execution", ignoreCase = true) -> if (value.isNotEmpty()) execution = value
                id.equals("pwdEncryptSalt", ignoreCase = true) ||
                    name.equals("pwdEncryptSalt", ignoreCase = true) -> if (value.isNotEmpty()) salt = value
                name.equals("lt", ignoreCase = true) -> lt = value
                name.equals("cllt", ignoreCase = true) -> if (value.isNotEmpty()) cllt = value
                name.equals("dllt", ignoreCase = true) -> if (value.isNotEmpty()) dllt = value
                name.equals("_eventId", ignoreCase = true) -> if (value.isNotEmpty()) eventId = value
            }
        }
        if (salt.isEmpty()) {
            // 部分版本把 pwdEncryptSalt 放在页面外层或另一个模板块中。
            for (match in CAS_INPUT_TAG.findAll(body)) {
                val tag = match.value
                if (extractAttr(tag, "id").equals("pwdEncryptSalt", ignoreCase = true)) {
                    salt = extractAttr(tag, "value")
                    if (salt.isNotEmpty()) break
                }
            }
        }
        if (execution.isEmpty()) return null

        val htmlRequestsCaptcha = CAS_NEED_CAPTCHA_VAR.containsMatchIn(body)
        return CasFormParams(
            postUrl = postUrl,
            execution = execution,
            pwdEncryptSalt = salt.trim(),
            lt = lt,
            cllt = cllt,
            dllt = dllt,
            eventId = eventId,
            htmlRequestsCaptcha = htmlRequestsCaptcha,
        )
    }

    /**
     * 对齐官方 `encrypt.js` 的 `encryptPassword(password, salt)`：
     * AES-CBC-PKCS5Padding 加密 `randomString(64) + password`，密钥为 `salt`，IV 为 16 字节随机串，输出 Base64。
     */
    internal fun encryptCasPassword(
        password: String,
        salt: String,
        randomPrefix64: String = randomAesChars(64),
        iv16: String = randomAesChars(16),
    ): String? {
        val trimmedSalt = salt.trim()
        if (trimmedSalt.isEmpty()) return password
        val keyBytes = trimmedSalt.toByteArray(Charsets.UTF_8)
        val ivBytes = iv16.toByteArray(Charsets.UTF_8)
        if (keyBytes.size !in setOf(16, 24, 32) || ivBytes.size != 16) return null
        return runCatching {
            val cipher = acquireAesCbcCipher()
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                IvParameterSpec(ivBytes),
            )
            val plaintext = (randomPrefix64 + password).toByteArray(Charsets.UTF_8)
            Base64.getEncoder().encodeToString(cipher.doFinal(plaintext))
        }.getOrNull()
    }

    internal fun acquireAesCbcCipher(): Cipher {
        runCatching { Cipher.getInstance("AES/CBC/PKCS5Padding") }.getOrNull()?.let { return it }
        for (provider in Security.getProviders()) {
            runCatching { Cipher.getInstance("AES/CBC/PKCS5Padding", provider) }.getOrNull()?.let { return it }
        }
        for (provider in Security.getProviders()) {
            runCatching { Cipher.getInstance("AES/CBC/PKCS7Padding", provider) }.getOrNull()?.let { return it }
        }
        return Cipher.getInstance("AES/CBC/PKCS5Padding")
    }

    private fun randomAesChars(length: Int): String = buildString(length) {
        repeat(length) {
            append(CAS_AES_CHARS[SECURE_RANDOM.nextInt(CAS_AES_CHARS.length)])
        }
    }

    private fun buildCasLoginForm(
        account: String,
        encryptedPassword: String,
        params: CasFormParams,
    ): String = listOf(
        "username" to account,
        "password" to encryptedPassword,
        "captcha" to "",
        "_eventId" to params.eventId,
        "lt" to params.lt,
        "cllt" to params.cllt,
        "dllt" to params.dllt,
        "execution" to params.execution,
        "rmShown" to "1",
    ).joinToString("&") { (name, value) ->
        "$name=${URLEncoder.encode(value, "UTF-8")}"
    }

    internal fun casLoginPageFailure(body: String): YguLoginOutcome {
        val tip = CAS_ERROR_TIP.findAll(body)
            .map { match ->
                YguHtml.decode(HTML_TAGS.replace(match.groupValues[1], "")).trim()
            }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        return when {
            tip.isNotEmpty() && CAS_VERIFICATION_REQUIRED.containsMatchIn(tip) ->
                YguLoginOutcome.RequiresWebLogin(tip)
            tip.isNotEmpty() && CREDENTIAL_REJECTION.containsMatchIn(tip) ->
                YguLoginOutcome.Rejected(tip)
            CAS_NEED_CAPTCHA_VAR.containsMatchIn(body) ->
                YguLoginOutcome.RequiresWebLogin(tip.ifEmpty { "当前网络需要安全验证，请使用网页登录" })
            tip.isNotEmpty() ->
                YguLoginOutcome.Failed(tip)
            else ->
                YguLoginOutcome.RequiresWebLogin("统一身份认证未确认登录，请改用网页登录")
        }
    }

    private fun extractAttr(tag: String, name: String): String {
        val pattern = Regex(
            """(?:^|\s)${Regex.escape(name)}\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s/>]+))""",
            RegexOption.IGNORE_CASE,
        )
        val match = pattern.find(tag) ?: return ""
        return YguHtml.decode(
            match.groupValues[1].ifEmpty {
                match.groupValues[2].ifEmpty { match.groupValues[3] }
            },
        )
    }

    /**
     * 强智教务登录页的表单字段。字段名来自学校页面约定，值全部来自本次登录输入，
     * 逐个 URL 编码后以 & 连接。
     */
    private fun buildLoginForm(account: String, password: String, encoded: String): String =
        listOf(
            "loginMethod" to "LoginToXkLdap",
            "userlanguage" to "0",
            "userAccount" to account,
            "userPassword" to password,
            "encoded" to encoded,
        ).joinToString("&") { (name, value) ->
            "$name=${URLEncoder.encode(value, "UTF-8")}"
        }

    /** 页面的编码函数：三段 Base64 用 %%% 连接后按 sxh 数字插入 scode 片段。 */
    fun buildEncoded(account: String, password: String, scode: String, sxh: String): String {
        val code = base64(account) + "%%%" + base64(password) + "%%%" + DOG_ENCODED
        return interleave(code, scode, sxh)
    }

    fun base64(input: String): String =
        if (input.isEmpty()) "" else Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))

    fun interleave(code: String, scode: String, sxh: String): String {
        var rest = scode
        val encoded = StringBuilder()
        for (i in code.indices) {
            if (i < SPLICE_LIMIT) {
                val digit = if (i < sxh.length) sxh[i].toString() else ""
                val take = if (digit.isEmpty()) 0 else digit.toIntOrNull() ?: 0
                encoded.append(code[i])
                encoded.append(rest.take(take))
                rest = rest.substring(take.coerceAtMost(rest.length))
            } else {
                encoded.append(code.substring(i))
                break
            }
        }
        return encoded.toString()
    }

    fun normalizeHalfWidth(value: String): String {
        val result = StringBuilder(value.length)
        for (character in value) {
            val code = character.code
            when {
                code in 0xFF01..0xFF5E -> result.append((code - 0xFEE0).toChar())
                code == 0x3000 -> result.append(' ')
                else -> result.append(character)
            }
        }
        return result.toString()
    }

    fun loginPageFailure(body: String): YguLoginOutcome {
        val schoolMessage = SHOW_MSG.find(body)?.groupValues?.get(1)?.let(YguHtml::decode)?.trim().orEmpty()
        return if (CREDENTIAL_REJECTION.containsMatchIn(schoolMessage)) {
            YguLoginOutcome.Rejected(schoolMessage)
        } else {
            YguLoginOutcome.Failed(schoolMessage.ifEmpty { "教务系统未确认登录，请稍后重试" })
        }
    }

    private suspend fun followJwglRedirects(
        jar: YguCookieJar,
        response: YguHttpResponse,
        referer: String,
        transport: YguLoginTransport,
        stopAtCas: Boolean,
    ): YguHttpResponse {
        var current = response
        var currentUrl = referer
        repeat(MAX_REDIRECTS) {
            if (current.status !in 300..399) return current
            val location = current.location
            if (stopAtCas && YguSession.isAuthLoginDestination(location)) {
                return current
            }
            val target = if (location == "/" || location == "${YguConfig.ORIGIN}/") {
                "${YguConfig.ORIGIN}/"
            } else {
                YguSession.resolveJwglCallbackUrl(location, currentUrl)
            }
            if (target.isEmpty()) {
                return YguHttpResponse(0, "", emptyList(), "", "教务重定向地址无效")
            }
            val next = transport.getJwgl(target, jar.header(), currentUrl)
            jar.absorb(next.setCookies)
            current = next
            currentUrl = target
        }
        if (current.status in 300..399) {
            return YguHttpResponse(0, "", emptyList(), "", "教务重定向次数过多")
        }
        return current
    }
}
