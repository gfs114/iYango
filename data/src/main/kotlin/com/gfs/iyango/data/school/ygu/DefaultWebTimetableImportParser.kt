package com.gfs.iyango.data.school.ygu

import com.gfs.iyango.core.domain.WebTimetableImportPort
import com.gfs.iyango.core.domain.WebTimetableParseResult
import com.gfs.iyango.core.domain.YguWebConfig
import com.gfs.iyango.core.domain.YguWebNavigationPolicy
import com.gfs.iyango.core.domain.YguWebTimetableMetadata
import com.gfs.iyango.core.model.WeekType
import com.gfs.iyango.data.json.SCHEDULE_JSON_APP
import com.gfs.iyango.data.json.SCHEDULE_JSON_FORMAT
import com.gfs.iyango.data.json.SCHEDULE_JSON_VERSION
import com.gfs.iyango.data.json.ScheduleJsonCourse
import com.gfs.iyango.data.json.ScheduleJsonDocument
import com.gfs.iyango.data.json.ScheduleJsonMeta
import com.gfs.iyango.data.json.ScheduleJsonSemester
import com.gfs.iyango.data.json.ScheduleJsonTimeSlot
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

private const val MAX_SECTION = 20
private const val MAX_WEEK = 30
private const val DEFAULT_TOTAL_WEEKS = 18

private val EXPORT_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

private val PAYLOAD_JSON: Json = Json {
    ignoreUnknownKeys = true
    isLenient = false
}

private val WEB_COURSE_PALETTE = listOf(
    "#3E7BFA",
    "#2BB673",
    "#F2A03D",
    "#F2634E",
    "#8B6BF0",
    "#2BB2B2",
    "#EE5A96",
    "#5E6AD2",
    "#2E9FD9",
    "#7C9B3F",
)

/**
 * [WebTimetableImportPort] 的 YGU 本地解析实现：
 *
 * - 解码 Android `WebView.evaluateJavascript` 返回的单/双层 JSON 字符串；
 * - 逐条校验来源域名、载荷上限与 HTML 白名单；
 * - 复用 [YguTimetableParser] 与 [YguClassTimes] 转换为标准 [ScheduleJsonDocument]，
 *   不读取也不保存任何账号凭据或 Cookie。
 */
@Singleton
class DefaultWebTimetableImportParser @Inject constructor(
    private val clock: Clock,
) : WebTimetableImportPort {

    override fun decodeMetadataPayload(rawJsResult: String): YguWebTimetableMetadata {
        if (rawJsResult.isBlank() || rawJsResult.length > YguWebConfig.MAX_METADATA_JSON_CHARS) {
            return YguWebTimetableMetadata()
        }
        val obj = decodeJsJsonObject(rawJsResult, YguWebConfig.MAX_METADATA_JSON_CHARS)
            ?: return YguWebTimetableMetadata()
        val status = obj.stringOrNull("status") ?: return YguWebTimetableMetadata()
        val source = obj.stringOrNull("source") ?: return YguWebTimetableMetadata()
        if (status !in YguWebNavigationPolicy.ALLOWED_METADATA_STATUSES) {
            return YguWebTimetableMetadata()
        }
        if (!YguWebNavigationPolicy.allowsNavigation(source)) {
            return YguWebTimetableMetadata()
        }
        val currentWeek = (obj["currentWeek"] as? JsonPrimitive)
            ?.content
            ?.toIntOrNull()
            ?.takeIf { it in 1..MAX_WEEK }
            ?: 0
        if (status != "timetable") {
            return YguWebTimetableMetadata(
                status = status,
                source = source,
                currentWeek = currentWeek,
            )
        }
        val navigateUrl = obj.stringOrNull("navigateUrl") ?: return YguWebTimetableMetadata()
        val schoolTerm = obj.stringOrNull("schoolTerm") ?: return YguWebTimetableMetadata()
        val templateId = obj.stringOrNull("templateId") ?: return YguWebTimetableMetadata()
        val allWeeks = obj.booleanOrNull("allWeeks") ?: return YguWebTimetableMetadata()
        val semestersArray = obj["semesters"] as? JsonArray ?: return YguWebTimetableMetadata()
        if (
            !YguWebNavigationPolicy.isValidCourseEntryNavigateUrl(navigateUrl) ||
            !YguWebNavigationPolicy.isValidSchoolTerm(schoolTerm) ||
            !YguWebNavigationPolicy.isValidTemplateId(templateId) ||
            semestersArray.size > YguWebConfig.MAX_SEMESTERS
        ) {
            return YguWebTimetableMetadata()
        }
        val semesters = buildList(semestersArray.size) {
            for (item in semestersArray) {
                val prim = item as? JsonPrimitive ?: return YguWebTimetableMetadata()
                if (!prim.isString || !YguWebNavigationPolicy.isValidSchoolTerm(prim.content)) {
                    return YguWebTimetableMetadata()
                }
                add(prim.content)
            }
        }
        return YguWebTimetableMetadata(
            status = status,
            source = source,
            navigateUrl = navigateUrl,
            schoolTerm = schoolTerm,
            templateId = templateId,
            allWeeks = allWeeks,
            semesters = semesters,
            currentWeek = currentWeek,
        )
    }

    override fun parseCurrentPagePayload(
        rawJsResult: String,
        schoolTerm: String?,
        campusCode: String?,
    ): WebTimetableParseResult = parseCurrentPagePayload(
        rawJsResult = rawJsResult,
        schoolTerm = schoolTerm,
        campusCode = campusCode,
        currentWeek = null,
    )

    override fun parseCurrentPagePayload(
        rawJsResult: String,
        schoolTerm: String?,
        campusCode: String?,
        currentWeek: Int?,
    ): WebTimetableParseResult {
        if (rawJsResult.isBlank() || rawJsResult.length > YguWebConfig.MAX_PAGE_PAYLOAD_CHARS) {
            return WebTimetableParseResult.Failed("当前页面返回了无效的课表数据，请重新打开课表后重试")
        }
        val obj = decodeJsJsonObject(rawJsResult, YguWebConfig.MAX_PAGE_PAYLOAD_CHARS)
            ?: return WebTimetableParseResult.Failed("当前页面返回了无效的课表数据，请重新打开课表后重试")
        val status = obj.stringOrNull("status")
        val source = obj.stringOrNull("source")
        val html = obj.stringOrNull("html")
        if (status == null || source == null || html == null || !YguWebNavigationPolicy.allowsNavigation(source)) {
            return WebTimetableParseResult.Failed("当前页面返回了无效的课表数据，请重新打开课表后重试")
        }
        if (status != "ready") {
            val message = when (status) {
                "loading" -> "课表页面尚未加载完成，请等待后重试"
                "multiple" -> "当前页面显示了多张不同课表，请只打开要导入的课表后重试"
                "limit" -> "当前课表页面过大或结构过于复杂，请打开单张课表后重试"
                "none" -> "当前页面未找到可见课表，请先在教务页面打开课表再解析"
                else -> "无法识别当前页面的课表，请重新打开课表后重试"
            }
            return WebTimetableParseResult.Failed(message)
        }
        return parseSanitizedHtml(
            html = html,
            schoolTerm = schoolTerm,
            campusCode = campusCode,
            currentWeek = currentWeek,
        )
    }

    override fun parseSanitizedHtml(
        html: String,
        schoolTerm: String?,
        campusCode: String?,
    ): WebTimetableParseResult = parseSanitizedHtml(
        html = html,
        schoolTerm = schoolTerm,
        campusCode = campusCode,
        currentWeek = null,
    )

    override fun parseSanitizedHtml(
        html: String,
        schoolTerm: String?,
        campusCode: String?,
        currentWeek: Int?,
    ): WebTimetableParseResult {
        if (!YguWebNavigationPolicy.isSanitizedTable(html)) {
            return WebTimetableParseResult.Failed("当前页面返回了无效的课表数据，请重新打开课表后重试")
        }
        val parsed = YguTimetableParser.parse(html)
        if (parsed.courses.isEmpty()) {
            val hint = parsed.issues.firstOrNull()?.message ?: "页面中没有找到课程表格"
            return WebTimetableParseResult.Failed(
                message = "未能解析出课程：$hint",
                issues = parsed.issues.map(::formatIssue),
            )
        }

        val warnings = mutableListOf<String>()
        val validated = mutableListOf<YguEduCourse>()
        for (raw in parsed.courses) {
            val name = raw.name.trim()
            if (name.isEmpty()) {
                warnings += "跳过缺少课程名称的记录"
                continue
            }
            if (raw.dayOfWeek !in 1..7) {
                warnings += "跳过星期信息无效的课程：$name"
                continue
            }
            if (raw.startSection < 1 || raw.endSection > MAX_SECTION || raw.startSection > raw.endSection) {
                warnings += "跳过节次信息无效的课程：$name"
                continue
            }
            if (raw.startWeek < 1 || raw.endWeek > MAX_WEEK || raw.startWeek > raw.endWeek) {
                warnings += "跳过周次无效的课程：$name"
                continue
            }
            val safeWeekType = when (raw.weekType) {
                WeekType.ODD, WeekType.EVEN -> raw.weekType
                else -> WeekType.EVERY
            }
            validated += raw.copy(
                name = name,
                teacher = raw.teacher.trim(),
                classroom = raw.classroom.trim(),
                weekType = safeWeekType,
            )
        }
        for (issue in parsed.issues) {
            warnings += formatIssue(issue)
        }

        val sorted = validated.sortedWith(
            compareBy<YguEduCourse> { it.dayOfWeek }
                .thenBy { it.startSection }
                .thenBy { it.endSection }
                .thenBy { it.name },
        )
        val seen = HashSet<String>(sorted.size)
        val unique = mutableListOf<YguEduCourse>()
        for (course in sorted) {
            val key = "${course.name}|${course.dayOfWeek}|${course.startSection}|${course.endSection}|" +
                "${course.startWeek}|${course.endWeek}|${course.weekType.code}|${course.classroom}"
            if (seen.add(key)) {
                unique += course
            }
        }
        if (unique.isEmpty()) {
            return WebTimetableParseResult.Failed("解析结果中没有可用的课程", warnings)
        }

        val normalizedTerm = schoolTerm?.trim()?.takeIf { YguWebNavigationPolicy.isValidSchoolTerm(it) }
        val campusResult = inferCampusAndSlots(normalizedTerm, unique, campusCode)
        val semester = normalizedTerm?.let { term ->
            val maxEndWeek = unique.maxOfOrNull { it.endWeek } ?: DEFAULT_TOTAL_WEEKS
            val today = LocalDate.now(clock)
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val resolvedWeek = currentWeek?.takeIf { it in 1..MAX_WEEK } ?: 1
            val startDate = monday.minusWeeks((resolvedWeek - 1).toLong())
            ScheduleJsonSemester(
                name = "阳光学院 $term",
                startDate = startDate.toString(),
                totalWeeks = maxOf(DEFAULT_TOTAL_WEEKS, maxEndWeek, resolvedWeek).coerceAtMost(MAX_WEEK),
                isCurrent = true,
            )
        }

        val jsonCourses = unique.map { course ->
            val colorKey = "${course.name}|${course.teacher}"
            val color = WEB_COURSE_PALETTE[abs(colorKey.hashCode()) % WEB_COURSE_PALETTE.size]
            ScheduleJsonCourse(
                id = 0L,
                name = course.name,
                teacher = course.teacher,
                classroom = course.classroom,
                dayOfWeek = course.dayOfWeek,
                startSection = course.startSection,
                endSection = course.endSection,
                startWeek = course.startWeek,
                endWeek = course.endWeek,
                weekType = course.weekType.code,
                color = color,
                timeMode = 0,
            )
        }

        val document = ScheduleJsonDocument(
            meta = ScheduleJsonMeta(
                app = SCHEDULE_JSON_APP,
                version = SCHEDULE_JSON_VERSION,
                exportedAt = LocalDateTime.now(clock).format(EXPORT_TIME_FORMAT),
            ),
            courses = jsonCourses,
            semester = semester,
            timeSlots = campusResult.timeSlots,
            displayConfig = "",
        )
        val bytes = SCHEDULE_JSON_FORMAT
            .encodeToString(ScheduleJsonDocument.serializer(), document)
            .toByteArray(Charsets.UTF_8)

        return WebTimetableParseResult.Ready(
            scheduleJsonBytes = bytes,
            warnings = warnings,
            schoolTerm = normalizedTerm,
            campusCode = campusResult.campusCode,
            campusLabel = campusResult.campusLabel,
            isMixedCampus = campusResult.isMixedCampus,
        )
    }

    private data class InferredCampusSlots(
        val campusCode: String,
        val campusLabel: String,
        val isMixedCampus: Boolean,
        val timeSlots: List<ScheduleJsonTimeSlot>,
    )

    /**
     * 阳光学院网页课表始终生成完整 11 节官方作息，避免南北区跨楼或非内置学期时落库为空作息：
     * - 学期版本优先精确匹配 [YguClassTimes.versionOf]；未命中时按秋季（`-1`）/春季（`-2`）套用对应南北早晚作息；
     * - 若调用方指定 `campusOverride`（`S`/`N`）直接采用；否则按教室楼栋自动识别，南北跨区时取课程数更多的主校区，
     *   并标记 `isMixedCampus = true` 供预览页一键切换南/北区作息。
     */
    private fun inferCampusAndSlots(
        schoolTerm: String?,
        courses: List<YguEduCourse>,
        campusOverride: String?,
    ): InferredCampusSlots {
        val exactVersion = schoolTerm?.let { YguClassTimes.versionOf(it, "YGU") }.orEmpty()
        val effectiveVersion = when {
            exactVersion.isNotEmpty() -> exactVersion
            schoolTerm != null && schoolTerm.endsWith("-2") -> YguClassTimes.TERM_2025_2026_2
            else -> YguClassTimes.TERM_2026_2027_1
        }

        var southAll = 0
        var northAll = 0
        var southSplit = 0
        var northSplit = 0
        for (course in courses) {
            val campus = YguClassTimes.campusOf(course.classroom, effectiveVersion)
            val touchesSplit = course.startSection <= 4 && course.endSection >= 3
            when (campus) {
                YguClassTimes.CAMPUS_SOUTH -> {
                    southAll++
                    if (touchesSplit) southSplit++
                }
                YguClassTimes.CAMPUS_NORTH -> {
                    northAll++
                    if (touchesSplit) northSplit++
                }
            }
        }
        val isMixedCampus = southAll > 0 && northAll > 0
        val forced = campusOverride?.trim()?.uppercase()
        val resolvedCampus = when {
            forced == YguClassTimes.CAMPUS_SOUTH || forced == YguClassTimes.CAMPUS_NORTH -> forced
            southSplit > northSplit -> YguClassTimes.CAMPUS_SOUTH
            northSplit > southSplit -> YguClassTimes.CAMPUS_NORTH
            southAll > northAll -> YguClassTimes.CAMPUS_SOUTH
            northAll > southAll -> YguClassTimes.CAMPUS_NORTH
            else -> YguClassTimes.CAMPUS_NORTH
        }

        val slots = YguClassTimes.slotsFor(effectiveVersion, resolvedCampus)
            .filter { it.startTime.isNotEmpty() && it.endTime.isNotEmpty() }
            .map { slot ->
                ScheduleJsonTimeSlot(
                    section = slot.section,
                    startTime = slot.startTime,
                    endTime = slot.endTime,
                    name = slot.name,
                    kind = slot.kind,
                    sortOrder = slot.section.toDouble(),
                )
            }
        return InferredCampusSlots(
            campusCode = resolvedCampus,
            campusLabel = YguClassTimes.campusName(resolvedCampus),
            isMixedCampus = isMixedCampus,
            timeSlots = slots,
        )
    }

    private fun decodeJsJsonObject(raw: String, maxChars: Int): JsonObject? {
        val first = runCatching { PAYLOAD_JSON.parseToJsonElement(raw) }.getOrNull() ?: return null
        return when (first) {
            is JsonObject -> first
            is JsonPrimitive -> {
                if (!first.isString) return null
                val inner = first.content
                if (inner.isBlank() || inner.length > maxChars) return null
                runCatching { PAYLOAD_JSON.parseToJsonElement(inner) }.getOrNull() as? JsonObject
            }
            else -> null
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return if (prim.isString) prim.content else null
    }

    private fun JsonObject.booleanOrNull(key: String): Boolean? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return if (prim.isString) null else prim.booleanOrNull
    }

    private fun formatIssue(issue: YguIssue): String =
        if (issue.detail.isBlank()) issue.message else "${issue.message}：${issue.detail}"
}
