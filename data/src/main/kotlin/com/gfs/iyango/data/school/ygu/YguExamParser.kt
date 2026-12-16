package com.gfs.iyango.data.school.ygu

import com.gfs.iyango.core.domain.SchoolExamCategoryOption
import com.gfs.iyango.core.domain.SchoolExamQueryOptions
import com.gfs.iyango.core.domain.SchoolExamTermOption
import com.gfs.iyango.core.domain.WebExamExtractResult
import com.gfs.iyango.core.domain.YguWebConfig
import com.gfs.iyango.core.domain.YguWebNavigationPolicy
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.ExamSource
import com.gfs.iyango.core.model.ExamStatus
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal data class YguExamTimeParsed(
    val date: String,
    val endDate: String = "",
    val startTime: String = "",
    val endTime: String = "",
)

internal data class YguExamListParsed(
    val valid: Boolean,
    val code: Int = -1,
    val message: String = "",
    val serverNotice: String = "",
    val totalCount: Int = 0,
    val rawRowCount: Int = 0,
    val exams: List<Exam> = emptyList(),
    val warnings: List<String> = emptyList(),
)

/**
 * 阳光学院考试安排解析器（`/jsxsd/xsks/xsksap_query` 与 `/jsxsd/xsks/xsksap_list`）。
 *
 * 供已登录 HTTP 直连查询与免登录原生 WebView 无痕提取共用，确保字段映射与时间解析完全一致。
 */
internal object YguExamParser {

    private val JSON = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val DATE_PART = """(\d{4})[-/.年](\d{1,2})[-/.月](\d{1,2})日?"""
    private val TIME_PART = """(\d{1,2})[:：](\d{2})"""
    private val RANGE_SEP = """\s*[~\-～至—－]\s*"""

    private val SAME_DAY_RANGE = Regex("$DATE_PART\\s+$TIME_PART$RANGE_SEP$TIME_PART")
    private val MULTI_DAY_RANGE = Regex("$DATE_PART\\s+$TIME_PART$RANGE_SEP$DATE_PART\\s+$TIME_PART")
    private val DATE_AND_START = Regex("$DATE_PART\\s+$TIME_PART")
    private val DATE_ONLY = Regex(DATE_PART)

    private val DEFAULT_CATEGORIES = listOf(
        SchoolExamCategoryOption("", "全部"),
        SchoolExamCategoryOption("3", "期末"),
        SchoolExamCategoryOption("1", "补考"),
    )

    /** 解析 `/jsxsd/xsks/xsksap_query` HTML 中的学年学期与考试类别下拉选项。 */
    fun parseQueryMetadata(html: String): SchoolExamQueryOptions? {
        if (html.isBlank()) return null
        val root = YguHtml.parse(html)
        val selects = root.descendants("select")
        val termSelect = selects.firstOrNull {
            it.attribute("name").equals("xnxqid", ignoreCase = true) ||
                it.attribute("id").equals("xnxqid", ignoreCase = true)
        } ?: return null

        val terms = mutableListOf<SchoolExamTermOption>()
        var defaultTerm = ""
        val seenTerms = HashSet<String>()
        for (option in termSelect.descendants("option")) {
            val value = option.attribute("value").trim()
            if (value.isEmpty() || !seenTerms.add(value)) continue
            val label = option.text().trim().ifEmpty { value }
            val selected = option.hasAttribute("selected")
            if (selected && defaultTerm.isEmpty()) {
                defaultTerm = value
            }
            terms += SchoolExamTermOption(value = value, label = label, selected = selected)
        }
        if (terms.isEmpty()) return null
        if (defaultTerm.isEmpty()) {
            defaultTerm = terms.first().value
        }

        val catSelect = selects.firstOrNull {
            it.attribute("name").equals("xqlb", ignoreCase = true) ||
                it.attribute("id").equals("xqlb", ignoreCase = true)
        }
        val categories = buildList {
            add(SchoolExamCategoryOption("", "全部"))
            val seenCats = hashSetOf("")
            if (catSelect != null) {
                for (option in catSelect.descendants("option")) {
                    val value = option.attribute("value").trim()
                    if (value.isEmpty() || !seenCats.add(value)) continue
                    val label = option.text().trim().ifEmpty { categoryLabel(value) }
                    add(SchoolExamCategoryOption(value = value, label = label))
                }
            }
        }.let { parsed ->
            if (parsed.size <= 1) DEFAULT_CATEGORIES else parsed
        }

        return SchoolExamQueryOptions(
            terms = terms,
            defaultTerm = defaultTerm,
            categories = categories,
        )
    }

    /** 解析 `/jsxsd/xsks/xsksap_list` 返回的标准 JSON。 */
    fun parseExamListJson(
        json: String,
        semester: String,
        categoryCode: String = "",
        connectionId: String = "",
        source: ExamSource = ExamSource.SCHOOL,
        nowMillis: Long = System.currentTimeMillis(),
    ): YguExamListParsed {
        if (json.isBlank()) {
            return YguExamListParsed(valid = false, message = "未收到考试安排数据")
        }
        val root = runCatching { JSON.parseToJsonElement(json) }.getOrNull() as? JsonObject
            ?: return YguExamListParsed(valid = false, message = "考试安排数据格式异常")

        val code = root.intValue("code") ?: -1
        val msg = root.string("msg")
        val demo = root.string("demo")
        val count = root.intValue("count") ?: 0
        if (code != 0) {
            return YguExamListParsed(
                valid = false,
                code = code,
                message = msg.ifBlank { demo.ifBlank { "考试安排查询失败（状态码 $code）" } },
                serverNotice = demo,
            )
        }
        val dataArray = root["data"] as? JsonArray ?: JsonArray(emptyList())
        val warnings = mutableListOf<String>()
        val mapped = mapExamRows(
            rows = dataArray,
            semester = semester,
            categoryCode = categoryCode,
            connectionId = connectionId,
            source = source,
            nowMillis = nowMillis,
            warnings = warnings,
        )
        return YguExamListParsed(
            valid = true,
            code = 0,
            message = msg,
            serverNotice = demo,
            totalCount = maxOf(count, dataArray.size),
            rawRowCount = dataArray.size,
            exams = mapped,
            warnings = warnings,
        )
    }

    /** 解析 `ygu-current-exams.js` 通过 `evaluateJavascript` 返回的同步 JSON 载荷。 */
    fun parseWebExamPayload(
        rawJsResult: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): WebExamExtractResult {
        if (rawJsResult.isBlank() || rawJsResult.length > YguWebConfig.MAX_PAGE_PAYLOAD_CHARS) {
            return WebExamExtractResult.Failed("当前页面返回了无效的考试数据，请重试")
        }
        val obj = decodeJsJsonObject(rawJsResult)
            ?: return WebExamExtractResult.Failed("当前页面返回了无效的考试数据，请重试")
        val status = obj.string("status")
        val source = obj.string("source")
        if (status.isEmpty() || !YguWebNavigationPolicy.allowsNavigation(source)) {
            return WebExamExtractResult.Failed("请在阳光学院教务系统打开考试安排后重试")
        }
        return when (status) {
            "login", "home", "loading", "unknown" ->
                WebExamExtractResult.NavigationState(status = status, source = source)
            "empty" -> WebExamExtractResult.Ready(
                status = "empty",
                semester = obj.string("semester"),
                categoryCode = obj.string("category"),
                exams = emptyList(),
            )
            "ready" -> {
                val semester = obj.string("semester")
                val category = obj.string("category")
                val rows = obj["rows"] as? JsonArray ?: JsonArray(emptyList())
                val warnings = mutableListOf<String>()
                val exams = mapExamRows(
                    rows = rows,
                    semester = semester,
                    categoryCode = category,
                    connectionId = "",
                    source = ExamSource.MANUAL,
                    nowMillis = nowMillis,
                    warnings = warnings,
                )
                WebExamExtractResult.Ready(
                    status = if (exams.isEmpty()) "empty" else "ready",
                    semester = semester,
                    categoryCode = category,
                    exams = exams,
                    warnings = warnings,
                )
            }
            else -> WebExamExtractResult.Failed("无法识别当前页面的考试安排，请打开考试安排页后重试")
        }
    }

    /** 解析 `kssj`（如 `"2026-12-28 18:30~20:30"`）；无法识别有效日期返回 null。 */
    fun parseExamTime(raw: String): YguExamTimeParsed? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        MULTI_DAY_RANGE.find(text)?.let { m ->
            val g = m.groupValues
            val startDate = safeDate(g[1], g[2], g[3]) ?: return null
            val startTime = safeTime(g[4], g[5])
            val endDate = safeDate(g[6], g[7], g[8])
            val endTime = safeTime(g[9], g[10])
            val validEndDate = endDate?.takeIf { !it.isBefore(startDate) }
            return YguExamTimeParsed(
                date = startDate.toString(),
                endDate = validEndDate?.takeIf { it != startDate }?.toString().orEmpty(),
                startTime = startTime.orEmpty(),
                endTime = endTime.orEmpty(),
            )
        }

        SAME_DAY_RANGE.find(text)?.let { m ->
            val g = m.groupValues
            val date = safeDate(g[1], g[2], g[3]) ?: return null
            val start = safeTime(g[4], g[5])
            val end = safeTime(g[6], g[7])
            return if (start != null && end != null && start < end) {
                YguExamTimeParsed(date = date.toString(), startTime = start, endTime = end)
            } else {
                YguExamTimeParsed(date = date.toString(), startTime = start.orEmpty())
            }
        }

        DATE_AND_START.find(text)?.let { m ->
            val g = m.groupValues
            val date = safeDate(g[1], g[2], g[3]) ?: return null
            val start = safeTime(g[4], g[5]).orEmpty()
            return YguExamTimeParsed(date = date.toString(), startTime = start)
        }

        DATE_ONLY.find(text)?.let { m ->
            val g = m.groupValues
            val date = safeDate(g[1], g[2], g[3]) ?: return null
            return YguExamTimeParsed(date = date.toString())
        }

        return null
    }

    private fun mapExamRows(
        rows: JsonArray,
        semester: String,
        categoryCode: String,
        connectionId: String,
        source: ExamSource,
        nowMillis: Long,
        warnings: MutableList<String>,
    ): List<Exam> {
        val seenIds = HashSet<String>()
        val result = mutableListOf<Exam>()
        for (element in rows) {
            val row = element as? JsonObject ?: continue
            val subject = row.string("kskcmc")
            if (subject.isEmpty()) {
                warnings += "跳过缺少课程名称的考试记录"
                continue
            }
            val rawTime = row.string("kssj")
            val parsedTime = parseExamTime(rawTime)
            if (parsedTime == null) {
                warnings += "跳过时间未确定或格式无法识别的考试：$subject"
                continue
            }
            val room = row.string("js_mc")
            val examCampus = row.string("ksxq")
            val campus = row.string("xqmc")
            val location = room.ifEmpty { examCampus.ifEmpty { campus } }
            val seat = row.string("zwh")
            val teacher = row.string("jsxm")
            val sessionName = row.string("ksccmc")
            val ticketNo = row.string("zkzh")
            val remark = row.string("bzywmc")
            val courseCode = row.string("kch")

            val noteLines = buildList {
                if (teacher.isNotEmpty()) add("授课教师：$teacher")
                if (sessionName.isNotEmpty()) add("场次：$sessionName")
                if (ticketNo.isNotEmpty()) add("准考证号：$ticketNo")
                if (examCampus.isNotEmpty() && !location.contains(examCampus)) add("校区：$examCampus")
                if (remark.isNotEmpty()) add("备注：$remark")
            }

            val rawId = row.string("kw0410id").ifEmpty { row.string("kw0413id") }
            val sourceExamId = rawId.ifEmpty {
                "ygu-exam:" + sha256Hex16("$semester|$courseCode|$subject|${parsedTime.date}|${parsedTime.startTime}")
            }
            if (!seenIds.add(sourceExamId)) continue

            result += Exam(
                id = 0L,
                source = source,
                connectionId = if (source == ExamSource.SCHOOL) connectionId else "",
                semester = semester,
                subject = subject,
                type = examTypeForCategory(categoryCode),
                date = parsedTime.date,
                endDate = parsedTime.endDate,
                startTime = parsedTime.startTime,
                endTime = parsedTime.endTime,
                location = location,
                seat = seat,
                note = noteLines.joinToString("\n"),
                status = ExamStatus.SCHEDULED,
                sourceExamId = sourceExamId,
                updatedAt = nowMillis,
            )
        }
        return result.sortedWith(compareBy({ it.date }, { it.startTime.ifEmpty { "99:99" } }, { it.subject }))
    }

    private fun examTypeForCategory(categoryCode: String): String = when (categoryCode.trim()) {
        "1" -> "补考"
        "3" -> "期末考试"
        else -> "考试"
    }

    private fun categoryLabel(categoryCode: String): String = when (categoryCode.trim()) {
        "1" -> "补考"
        "3" -> "期末"
        else -> "全部"
    }

    private fun safeDate(y: String, m: String, d: String): LocalDate? = runCatching {
        LocalDate.of(y.toInt(), m.toInt(), d.toInt())
    }.getOrNull()

    private fun safeTime(h: String, m: String): String? = runCatching {
        val time = LocalTime.of(h.toInt(), m.toInt())
        "%02d:%02d".format(time.hour, time.minute)
    }.getOrNull()

    private fun decodeJsJsonObject(raw: String): JsonObject? {
        val first = runCatching { JSON.parseToJsonElement(raw) }.getOrNull() ?: return null
        return when (first) {
            is JsonObject -> first
            is JsonPrimitive -> {
                if (!first.isString) return null
                val inner = first.content
                if (inner.isBlank() || inner.length > YguWebConfig.MAX_PAGE_PAYLOAD_CHARS) return null
                runCatching { JSON.parseToJsonElement(inner) }.getOrNull() as? JsonObject
            }
            else -> null
        }
    }

    private fun JsonObject.string(key: String): String {
        val prim = this[key] as? JsonPrimitive ?: return ""
        if (prim.content == "null" && !prim.isString) return ""
        return prim.content.trim()
    }

    private fun JsonObject.intValue(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun sha256Hex16(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
