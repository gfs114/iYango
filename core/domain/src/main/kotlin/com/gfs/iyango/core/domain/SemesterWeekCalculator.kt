package com.gfs.iyango.core.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * 教学周与第 1 周开始日期的双向换算工具（纯 JVM，与 [CourseRules.weekOfDate] 同源）。
 *
 * - 任意日期所在周的周一按 ISO 周（周一为一周起点）对齐；
 * - 由「当前第 N 周」反推第 1 周周一：`mondayOfWeek(today).minusWeeks(N - 1)`，
 *   保证 `CourseRules.weekOfDate(Semester(startDate = result, totalWeeks = 30), today) == N`；
 * - 从学校教务 HTML 提取当前周次时只采信明确的 `zc` 预选值或官方周次标识，不误匹配课程正文里的周次区间。
 */
object SemesterWeekCalculator {

    const val MIN_WEEKS: Int = 1
    const val MAX_WEEKS: Int = 30
    const val DEFAULT_TOTAL_WEEKS: Int = 20

    private val HTML_WEEK_MARKERS = listOf(
        Regex(
            """\bid\s*=\s*["'](?:li_showWeek|dqzc|curWeek|zc_show|showWeek)["'][^>]*>[^<]{0,24}?第?\s*(\d{1,2})\s*周?""",
            RegexOption.IGNORE_CASE,
        ),
        Regex("""(?:当前(?:教学)?周[次]?|本周)\s*[：:为是]?\s*第?\s*(\d{1,2})\s*(?:教学)?周"""),
        Regex("""第\s*(\d{1,2})\s*教学周"""),
    )

    fun mondayOfWeek(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** 按「今天处于第 [currentWeek] 周」反推第 1 周周一日期。 */
    fun startDateForCurrentWeek(currentWeek: Int, today: LocalDate): LocalDate {
        val clamped = currentWeek.coerceIn(MIN_WEEKS, MAX_WEEKS)
        return mondayOfWeek(today).minusWeeks((clamped - 1).toLong())
    }

    /**
     * 计算 [date] 相对 [startDate] 的有符号教学周次（`1` 表示第 1 周，`<= 0` 表示未开学）。
     * 与 [CourseRules.weekOfDate] 采用完全一致的 `floorDiv(days, 7) + 1` 语义。
     */
    fun rawWeekOfDate(startDate: LocalDate, date: LocalDate): Int {
        val days = ChronoUnit.DAYS.between(startDate, date)
        return (Math.floorDiv(days, 7L) + 1L).toInt()
    }

    /** 若 [date] 落在 `1..totalWeeks` 内返回对应周次，否则返回 `null`。 */
    fun activeWeekOfDate(startDate: LocalDate, totalWeeks: Int, date: LocalDate): Int? {
        val clampedTotal = totalWeeks.coerceIn(MIN_WEEKS, MAX_WEEKS)
        val raw = rawWeekOfDate(startDate, date)
        return raw.takeIf { it in MIN_WEEKS..clampedTotal }
    }

    /** 生成简洁的当前周次展示文案。 */
    fun weekDisplayLabel(startDate: LocalDate, totalWeeks: Int, today: LocalDate): String {
        val clampedTotal = totalWeeks.coerceIn(MIN_WEEKS, MAX_WEEKS)
        val raw = rawWeekOfDate(startDate, today)
        return when {
            raw < MIN_WEEKS -> "未开学"
            raw > clampedTotal -> "已结课"
            else -> "第 $raw 周"
        }
    }

    /**
     * 从教务页面元数据/HTML 中识别当前教学周（1..30）；未识别返回 null。
     *
     * @param html 教务页面原始 HTML（可为空）
     * @param selectedZc 课表表单 `zc` 下拉框当前选中的值
     * @param urlZc URL 查询参数里显式指定的 `zc`（若 URL 显式指定了周次，不把 `selectedZc` 当作“当前周”）
     */
    fun extractCurrentWeekFromSchoolHtml(
        html: String,
        selectedZc: String? = null,
        urlZc: String? = null,
    ): Int? {
        if (urlZc.isNullOrBlank()) {
            val fromZc = selectedZc?.trim()?.toIntOrNull()
            if (fromZc != null && fromZc in MIN_WEEKS..MAX_WEEKS) {
                return fromZc
            }
        }
        if (html.isBlank()) return null
        for (pattern in HTML_WEEK_MARKERS) {
            val matched = pattern.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (matched != null && matched in MIN_WEEKS..MAX_WEEKS) {
                return matched
            }
        }
        return null
    }
}
