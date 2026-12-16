package com.gfs.iyango.data.school.ygu

import com.gfs.iyango.core.domain.SchoolExamQueryOptions
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.ExamSource
import java.net.URLEncoder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class YguExamClientStatus {
    OK,
    LOGIN,
    RESTRICTED,
    INVALID,
    ERROR,
}

internal data class YguExamMetadataOutcome(
    val status: YguExamClientStatus,
    val options: SchoolExamQueryOptions? = null,
    val message: String = "",
    val cookieHeader: String = "",
)

internal data class YguExamListOutcome(
    val status: YguExamClientStatus,
    val exams: List<Exam> = emptyList(),
    val totalCount: Int = 0,
    val serverNotice: String = "",
    val warnings: List<String> = emptyList(),
    val message: String = "",
    val cookieHeader: String = "",
)

/**
 * 阳光学院考试安排 HTTP 客户端（`/jsxsd/xsks/xsksap_query` + `/jsxsd/xsks/xsksap_list`）。
 */
internal class YguExamClient(
    private val get: suspend (String, String, String, Boolean) -> YguHttpResponse = YguHttp::get,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {

    private val cookieJar = YguCookieJar()

    suspend fun fetchMetadata(cookieHeader: String): YguExamMetadataOutcome {
        cookieJar.clear()
        if (cookieJar.importHeader(cookieHeader).isNotEmpty() || !cookieJar.has("bzb_jsxsd")) {
            return YguExamMetadataOutcome(
                status = YguExamClientStatus.LOGIN,
                message = MESSAGE_LOGIN,
            )
        }
        return try {
            val response = followGet(YguConfig.EXAM_QUERY, YguConfig.HOME)
                ?: return finishMetadata(YguExamClientStatus.INVALID, message = "考试查询页跳转异常，请稍后重试")
            when (val guard = guardResponse(response)) {
                is GuardResult.Fail -> finishMetadata(guard.status, message = guard.message)
                GuardResult.Ok -> {
                    val options = YguExamParser.parseQueryMetadata(response.body)
                    if (options == null) {
                        if (YguSession.isLoginPage(response.body)) {
                            finishMetadata(YguExamClientStatus.LOGIN, message = MESSAGE_LOGIN)
                        } else {
                            finishMetadata(YguExamClientStatus.INVALID, message = "未能读取教务考试学期选项")
                        }
                    } else {
                        finishMetadata(YguExamClientStatus.OK, options = options)
                    }
                }
            }
        } finally {
            cookieJar.clear()
        }
    }

    suspend fun fetchExams(
        cookieHeader: String,
        termValue: String,
        categoryCode: String = "",
        connectionId: String = "",
    ): YguExamListOutcome {
        cookieJar.clear()
        if (cookieJar.importHeader(cookieHeader).isNotEmpty() || !cookieJar.has("bzb_jsxsd")) {
            return YguExamListOutcome(
                status = YguExamClientStatus.LOGIN,
                message = MESSAGE_LOGIN,
            )
        }
        val safeTerm = termValue.trim()
        if (safeTerm.isEmpty()) {
            return YguExamListOutcome(
                status = YguExamClientStatus.INVALID,
                message = "请先选择学年学期",
            )
        }
        val safeCat = categoryCode.trim()
        return try {
            val collected = mutableListOf<Exam>()
            val seenIds = HashSet<String>()
            val allWarnings = mutableListOf<String>()
            var totalCount = 0
            var serverNotice = ""
            var rawReceived = 0

            for (page in 1..MAX_PAGES) {
                currentCoroutineContext().ensureActive()
                val url = buildListUrl(pageNum = page, pageSize = PAGE_SIZE, term = safeTerm, category = safeCat)
                val response = followGet(url, YguConfig.EXAM_QUERY)
                    ?: return finishList(YguExamClientStatus.INVALID, message = "考试安排接口跳转异常，请稍后重试")
                when (val guard = guardResponse(response)) {
                    is GuardResult.Fail -> return finishList(guard.status, message = guard.message)
                    GuardResult.Ok -> Unit
                }
                val parsed = YguExamParser.parseExamListJson(
                    json = response.body,
                    semester = safeTerm,
                    categoryCode = safeCat,
                    connectionId = connectionId,
                    source = ExamSource.SCHOOL,
                    nowMillis = clockMillis(),
                )
                if (!parsed.valid) {
                    if (YguSession.isLoginPage(response.body)) {
                        return finishList(YguExamClientStatus.LOGIN, message = MESSAGE_LOGIN)
                    }
                    return finishList(
                        YguExamClientStatus.INVALID,
                        serverNotice = parsed.serverNotice,
                        message = parsed.message.ifBlank { "考试安排读取失败，请稍后重试" },
                    )
                }
                if (serverNotice.isEmpty() && parsed.serverNotice.isNotEmpty()) {
                    serverNotice = parsed.serverNotice
                }
                totalCount = maxOf(totalCount, parsed.totalCount)
                allWarnings += parsed.warnings
                for (exam in parsed.exams) {
                    if (seenIds.add(exam.sourceExamId)) {
                        collected += exam
                    }
                }
                rawReceived += parsed.rawRowCount
                if (parsed.rawRowCount < PAGE_SIZE || rawReceived >= totalCount) {
                    break
                }
            }
            val sorted = collected.sortedWith(
                compareBy({ it.date }, { it.startTime.ifEmpty { "99:99" } }, { it.subject }),
            )
            finishList(
                status = YguExamClientStatus.OK,
                exams = sorted,
                totalCount = maxOf(totalCount, sorted.size),
                serverNotice = serverNotice,
                warnings = allWarnings,
            )
        } finally {
            cookieJar.clear()
        }
    }

    private suspend fun followGet(initialUrl: String, initialReferer: String): YguHttpResponse? {
        var url = initialUrl
        var referer = initialReferer
        var hops = 0
        val visited = linkedSetOf<String>()
        while (true) {
            currentCoroutineContext().ensureActive()
            if (hops++ >= MAX_HOPS || !visited.add(url) || !YguConfig.allowedRequestUrl(url)) {
                return null
            }
            val response = get(url, cookieJar.header(), referer, false)
            cookieJar.absorb(response.setCookies)
            if (response.status in 300..399) {
                val location = response.location
                if (location.isEmpty()) return response
                if (YguGradesQuery.isLoginDestination(location)) {
                    return YguHttpResponse(
                        status = 401,
                        body = "",
                        setCookies = emptyList(),
                        location = location,
                    )
                }
                val resolved = YguSession.resolveUrl(location, url)
                if (resolved.isEmpty() || !YguConfig.allowedRequestUrl(resolved)) {
                    return null
                }
                referer = url
                url = resolved
                continue
            }
            return response
        }
    }

    private sealed interface GuardResult {
        data object Ok : GuardResult
        data class Fail(val status: YguExamClientStatus, val message: String) : GuardResult
    }

    private fun guardResponse(response: YguHttpResponse): GuardResult {
        if (!cookieJar.has("bzb_jsxsd") || response.status == 401 || YguSession.isLoginPage(response.body)) {
            return GuardResult.Fail(YguExamClientStatus.LOGIN, MESSAGE_LOGIN)
        }
        if (response.status == 403) {
            return GuardResult.Fail(YguExamClientStatus.RESTRICTED, "学校暂未开放考试安排查询，请稍后重试")
        }
        if (response.status == 0 || response.status >= 500) {
            return GuardResult.Fail(
                YguExamClientStatus.ERROR,
                response.errorMessage.ifEmpty { "考试查询网络暂不可用，请检查网络后重试" },
            )
        }
        if (response.status !in 200..299 || response.body.isEmpty()) {
            return GuardResult.Fail(YguExamClientStatus.INVALID, "考试安排页面暂不可读取，请稍后重试")
        }
        return GuardResult.Ok
    }

    private fun finishMetadata(
        status: YguExamClientStatus,
        options: SchoolExamQueryOptions? = null,
        message: String = "",
    ): YguExamMetadataOutcome = YguExamMetadataOutcome(
        status = status,
        options = options,
        message = message,
        cookieHeader = if (status == YguExamClientStatus.LOGIN) "" else cookieJar.header(),
    )

    private fun finishList(
        status: YguExamClientStatus,
        exams: List<Exam> = emptyList(),
        totalCount: Int = 0,
        serverNotice: String = "",
        warnings: List<String> = emptyList(),
        message: String = "",
    ): YguExamListOutcome = YguExamListOutcome(
        status = status,
        exams = exams,
        totalCount = totalCount,
        serverNotice = serverNotice,
        warnings = warnings,
        message = message,
        cookieHeader = if (status == YguExamClientStatus.LOGIN) "" else cookieJar.header(),
    )

    companion object {
        private const val MAX_HOPS = 6
        private const val MAX_PAGES = 5
        private const val PAGE_SIZE = 100
        private const val MESSAGE_LOGIN = "登录状态已失效，请返回教务登录后重试"

        internal fun buildListUrl(
            pageNum: Int,
            pageSize: Int,
            term: String,
            category: String,
        ): String {
            val encodedTerm = URLEncoder.encode(term, Charsets.UTF_8.name())
            val encodedCat = URLEncoder.encode(category, Charsets.UTF_8.name())
            return "${YguConfig.EXAM_LIST}?pageNum=$pageNum&pageSize=$pageSize&xnxqid=$encodedTerm&xqlb=$encodedCat"
        }
    }
}
