package com.gfs.iyango.platform.android

import android.content.Context
import android.graphics.Color
import com.gfs.iyango.core.domain.CourseOccurrence
import com.gfs.iyango.core.domain.CourseRules
import com.gfs.iyango.core.domain.EffectiveSchedulePort
import com.gfs.iyango.core.domain.ExamRepositoryPort
import com.gfs.iyango.core.domain.ThemeSettingsPort
import com.gfs.iyango.core.domain.TimetableRepositoryPort
import com.gfs.iyango.core.domain.TodayCourseState
import com.gfs.iyango.core.domain.TodayCourseStateResolver
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.Semester
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.first

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AmbientCampusEntryPoint {
    fun timetableRepository(): TimetableRepositoryPort
    fun effectiveSchedule(): EffectiveSchedulePort
    fun examRepository(): ExamRepositoryPort
    fun themeSettings(): ThemeSettingsPort
    fun clock(): Clock
}

/** 屏保与动态课表壁纸共用的课程精简条目（无圆点分隔符）。 */
data class AmbientCourseItem(
    val name: String,
    val classroom: String,
    val timeRange: String,
    val inProgress: Boolean,
)

/** 屏保与系统动态课表壁纸共用的实时校园快照。 */
data class AmbientCampusSnapshot(
    val clockText: String,
    val dateLine: String,
    val heroBadge: String,
    val heroTitle: String,
    val heroDetail: String,
    val progress: Float?,
    val upcomingCourses: List<AmbientCourseItem>,
    val nextExamTitle: String,
    val nextExamCountdown: String,
    val accentColorInt: Int,
    val hourOfDay: Int,
    val minuteOfDay: Int,
)

object AmbientCampusSnapshotLoader {

    private val CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private const val DEFAULT_ACCENT = 0xFF4279FC.toInt()

    suspend fun load(context: Context): AmbientCampusSnapshot {
        val entry = EntryPointAccessors.fromApplication(
            context.applicationContext,
            AmbientCampusEntryPoint::class.java,
        )
        val now = LocalDateTime.now(entry.clock())
        val today = now.toLocalDate()
        val hasTimetable = runCatching {
            entry.timetableRepository().observeCurrent().first() != null ||
                entry.timetableRepository().observeAll().first().isNotEmpty()
        }.getOrDefault(false)
        val todayDay = runCatching { entry.effectiveSchedule().resolveDay(today) }.getOrNull()
        val tomorrowDay = runCatching { entry.effectiveSchedule().resolveDay(today.plusDays(1)) }.getOrNull()
        val exams = runCatching { entry.examRepository().observeAll().first() }.getOrDefault(emptyList())
        val accentHex = runCatching { entry.themeSettings().settings.first().accentHex }.getOrNull()

        return buildSnapshot(
            now = now,
            hasTimetable = hasTimetable,
            semester = todayDay?.semester,
            todayOccurrences = todayDay?.occurrences.orEmpty(),
            tomorrowOccurrences = tomorrowDay?.occurrences.orEmpty(),
            exams = exams,
            accentColorInt = parseAccentColor(accentHex),
        )
    }

    internal fun buildSnapshot(
        now: LocalDateTime,
        hasTimetable: Boolean,
        semester: Semester?,
        todayOccurrences: List<CourseOccurrence>,
        tomorrowOccurrences: List<CourseOccurrence>,
        exams: List<Exam>,
        accentColorInt: Int = DEFAULT_ACCENT,
    ): AmbientCampusSnapshot {
        val today = now.toLocalDate()
        val weekday = WEEKDAYS.getOrElse(today.dayOfWeek.value - 1) { "" }
        val weekNum = semester?.let { CourseRules.weekOfDate(it, today) } ?: 0
        val dateLine = buildList {
            add("${today.monthValue}月${today.dayOfMonth}日")
            if (weekday.isNotBlank()) add(weekday)
            if (weekNum > 0) add("第${weekNum}周")
        }.joinToString("  ")

        val todayState = if (hasTimetable) {
            TodayCourseStateResolver.resolve(todayOccurrences, now)
        } else {
            TodayCourseState.NoClass
        }
        val tomorrowFirst = TodayCourseStateResolver.timedOccurrences(tomorrowOccurrences).firstOrNull()
            ?: tomorrowOccurrences.firstOrNull()

        var heroBadge = ""
        var heroTitle = "今日无课"
        var heroDetail = ""
        var progress: Float? = null

        if (!hasTimetable) {
            heroTitle = "暂无课表"
            heroDetail = ""
        } else {
            when (todayState) {
                is TodayCourseState.InClass -> {
                    val cur = todayState.current
                    val startMin = cur.startMinute
                    val endMin = cur.endMinute
                    val nowMin = now.hour * 60 + now.minute
                    val remainMin = Duration.between(now, todayState.endAt).toMinutes().coerceAtLeast(1L)
                    heroBadge = "上课中  剩 ${remainMin} 分钟"
                    heroTitle = cur.course.name.ifBlank { "正在上课" }
                    heroDetail = listOfNotNull(
                        cur.course.classroom.trim().takeIf { it.isNotEmpty() },
                        formatRange(startMin, endMin).takeIf { it.isNotEmpty() },
                    ).joinToString("  ")
                    if (startMin != null && endMin != null && endMin > startMin) {
                        progress = ((nowMin - startMin).toFloat() / (endMin - startMin).toFloat()).coerceIn(0f, 1f)
                    }
                }

                is TodayCourseState.Upcoming -> {
                    val next = todayState.next
                    val startMin = next.startMinute
                    val endMin = next.endMinute
                    val nowMin = now.hour * 60 + now.minute
                    val untilMin = if (startMin != null) (startMin - nowMin).coerceAtLeast(1) else null
                    heroBadge = if (untilMin != null) {
                        if (untilMin >= 60) {
                            "${untilMin / 60} 小时 ${untilMin % 60} 分钟后"
                        } else {
                            "$untilMin 分钟后"
                        }
                    } else {
                        "下一节课"
                    }
                    heroTitle = next.course.name.ifBlank { "下一节课" }
                    heroDetail = listOfNotNull(
                        next.course.classroom.trim().takeIf { it.isNotEmpty() },
                        formatRange(startMin, endMin).takeIf { it.isNotEmpty() },
                    ).joinToString("  ")
                }

                is TodayCourseState.Finished,
                TodayCourseState.NoClass,
                -> {
                    if (tomorrowFirst != null) {
                        heroBadge = "明日首节"
                        heroTitle = tomorrowFirst.course.name.ifBlank { "明日课程" }
                        heroDetail = listOfNotNull(
                            tomorrowFirst.course.classroom.trim().takeIf { it.isNotEmpty() },
                            formatRange(tomorrowFirst.startMinute, tomorrowFirst.endMinute).takeIf { it.isNotEmpty() },
                        ).joinToString("  ")
                    } else {
                        heroBadge = if (todayState is TodayCourseState.Finished) "今日已结课" else ""
                        heroTitle = "今日无课"
                        heroDetail = ""
                    }
                }
            }
        }

        val nowMin = now.hour * 60 + now.minute
        val currentId = (todayState as? TodayCourseState.InClass)?.current?.occurrenceId
        val remainingList = TodayCourseStateResolver.timedOccurrences(todayOccurrences)
            .filter { occ ->
                occ.occurrenceId != currentId &&
                    (occ.endMinute == null || occ.endMinute!! > nowMin)
            }
            .take(3)
            .map { occ ->
                AmbientCourseItem(
                    name = occ.course.name,
                    classroom = occ.course.classroom.trim(),
                    timeRange = formatRange(occ.startMinute, occ.endMinute),
                    inProgress = false,
                )
            }

        val nextExam = WidgetPresentation.resolveUpcomingExams(exams, now, limit = 1).firstOrNull()

        return AmbientCampusSnapshot(
            clockText = CLOCK_FMT.format(now),
            dateLine = dateLine,
            heroBadge = heroBadge,
            heroTitle = heroTitle,
            heroDetail = heroDetail,
            progress = progress,
            upcomingCourses = remainingList,
            nextExamTitle = nextExam?.title.orEmpty(),
            nextExamCountdown = nextExam?.countdownChip.orEmpty(),
            accentColorInt = accentColorInt,
            hourOfDay = now.hour,
            minuteOfDay = now.hour * 60 + now.minute,
        )
    }

    /**
     * OLED 防烧屏坐标微移：按分钟沿闭合利萨如轨迹在 `[-maxShiftPx, +maxShiftPx]` 平滑移动，
     * 避免长时间桌面充电屏保烧屏。
     */
    fun computeBurnInOffset(minuteOfDay: Int, maxShiftPx: Float): Pair<Float, Float> {
        if (maxShiftPx <= 0f) return 0f to 0f
        val theta = (minuteOfDay % 60) / 60.0 * 2.0 * PI
        val dx = (sin(theta) * maxShiftPx).toFloat()
        val dy = (cos(theta * 2.0) * maxShiftPx * 0.75).toFloat()
        return dx to dy
    }

    /** 根据昼夜时段与用户轻触低亮状态计算屏保文字不透明度系数。 */
    fun ambientBrightnessAlpha(hour: Int, dimmed: Boolean): Float = when {
        dimmed -> 0.42f
        hour >= 23 || hour < 6 -> 0.62f
        else -> 1.0f
    }

    private fun formatRange(startMinute: Int?, endMinute: Int?): String {
        if (startMinute == null) return ""
        val start = formatClock(startMinute)
        return if (endMinute != null && endMinute > startMinute) {
            "$start - ${formatClock(endMinute)}"
        } else {
            start
        }
    }

    private fun formatClock(minuteOfDay: Int): String =
        String.format(Locale.ROOT, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

    private fun parseAccentColor(hex: String?): Int {
        if (hex.isNullOrBlank()) return DEFAULT_ACCENT
        return runCatching { Color.parseColor(hex) }.getOrDefault(DEFAULT_ACCENT)
    }
}
