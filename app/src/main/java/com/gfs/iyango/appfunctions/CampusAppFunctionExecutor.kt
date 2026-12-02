package com.gfs.iyango.appfunctions

import androidx.appfunctions.AppFunctionInvalidArgumentException
import com.gfs.iyango.core.domain.CourseOccurrence
import com.gfs.iyango.core.domain.EffectiveSchedulePort
import com.gfs.iyango.core.domain.ExamCountdown
import com.gfs.iyango.core.domain.ExamPhase
import com.gfs.iyango.core.domain.ExamRepositoryPort
import com.gfs.iyango.core.domain.TimetableRepositoryPort
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * 承载 Android AppFunctions 只读校园查询的无状态执行器（可纯 JVM 单测，无敏感信息外泄）。
 */
@Singleton
class CampusAppFunctionExecutor internal constructor(
    private val effectiveSchedule: EffectiveSchedulePort,
    private val timetableRepository: TimetableRepositoryPort,
    private val examRepository: ExamRepositoryPort,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        effectiveSchedule: EffectiveSchedulePort,
        timetableRepository: TimetableRepositoryPort,
        examRepository: ExamRepositoryPort,
        clock: Clock,
    ) : this(effectiveSchedule, timetableRepository, examRepository, clock, Dispatchers.IO)
    suspend fun getDaySchedule(dateIso: String? = null): DayScheduleResponse = withContext(ioDispatcher) {
        val targetDate = parseDateOrToday(dateIso)
        val day = effectiveSchedule.resolveDay(targetDate)
        val items = day.occurrences
            .sortedWith(compareBy({ it.startMinute ?: Int.MAX_VALUE }, { it.course.startSection }))
            .map { it.toCampusCourseItem() }
        DayScheduleResponse(
            date = targetDate.toString(),
            timetableName = day.timetable?.name.orEmpty(),
            courses = items,
        )
    }

    suspend fun getNextClass(): NextClassResponse = withContext(ioDispatcher) {
        val now = LocalDateTime.now(clock)
        val today = now.toLocalDate()
        val nowMinute = now.hour * 60 + now.minute

        for (offset in 0L until NEXT_CLASS_LOOKAHEAD_DAYS) {
            val date = today.plusDays(offset)
            val occurrences = effectiveSchedule.resolveDay(date).occurrences
                .sortedWith(compareBy({ it.startMinute ?: Int.MAX_VALUE }, { it.course.startSection }))
            for (occ in occurrences) {
                val startMin = occ.startMinute
                val endMin = occ.endMinute
                if (offset == 0L) {
                    if (endMin != null && endMin <= nowMinute) continue
                    if (startMin != null && endMin == null && startMin < nowMinute) continue
                }
                val inProgress = offset == 0L &&
                    startMin != null &&
                    endMin != null &&
                    nowMinute in startMin until endMin
                val minutesUntil = if (offset == 0L && startMin != null) {
                    (startMin - nowMinute).coerceAtLeast(0)
                } else if (offset > 0L && startMin != null) {
                    ChronoUnit.MINUTES.between(now, date.atStartOfDay().plusMinutes(startMin.toLong()))
                        .coerceAtLeast(0L)
                        .toInt()
                } else {
                    0
                }
                return@withContext NextClassResponse(
                    hasNextClass = true,
                    date = date.toString(),
                    isInProgress = inProgress,
                    minutesUntilStart = minutesUntil,
                    course = occ.toCampusCourseItem(),
                )
            }
        }
        NextClassResponse(
            hasNextClass = false,
            date = "",
            isInProgress = false,
            minutesUntilStart = 0,
            course = null,
        )
    }

    suspend fun getUpcomingCountdowns(daysAhead: Int = 0): UpcomingCountdownsResponse = withContext(ioDispatcher) {
        val effectiveHorizon = if (daysAhead <= 0) DEFAULT_COUNTDOWN_DAYS else daysAhead.coerceIn(1, 365)
        val now = LocalDateTime.now(clock)
        val today = now.toLocalDate()
        val cutoff = today.plusDays(effectiveHorizon.toLong())

        val events = examRepository.observeAll().first()
            .filter { ExamCountdown.isUpcoming(it, now) }
            .filter { exam ->
                val start = exam.startDateOrNull() ?: return@filter false
                !start.isAfter(cutoff)
            }
            .sortedWith(
                compareBy(
                    { it.startDateOrNull() ?: LocalDate.MAX },
                    { it.startTime },
                    { it.subject },
                ),
            )
            .take(30)
            .map { exam ->
                val start = exam.startDateOrNull() ?: today
                val daysLeft = ChronoUnit.DAYS.between(today, start).coerceAtLeast(0L).toInt()
                val label = ExamCountdown.label(exam, now)
                CountdownEventItem(
                    title = exam.subject,
                    category = exam.type,
                    date = exam.date,
                    startTime = exam.startTime,
                    location = exam.location,
                    seat = exam.seat,
                    daysRemaining = daysLeft,
                    countdownLabel = label,
                )
            }

        UpcomingCountdownsResponse(
            referenceDate = today.toString(),
            events = events,
        )
    }

    suspend fun listTimetables(): TimetableListResponse = withContext(ioDispatcher) {
        val all = timetableRepository.observeAll().first()
        val current = timetableRepository.observeCurrent().first()
        TimetableListResponse(
            currentTimetableId = current?.id ?: 0L,
            timetables = all.map { table ->
                TimetableBriefItem(
                    id = table.id,
                    name = table.name,
                    source = table.source,
                    isCurrent = table.id == current?.id,
                )
            },
        )
    }

    private fun parseDateOrToday(raw: String?): LocalDate {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return LocalDate.now(clock)
        return runCatching { LocalDate.parse(clean) }.getOrElse {
            throw AppFunctionInvalidArgumentException("Invalid date format '$clean'. Expected YYYY-MM-DD.")
        }
    }

    private fun CourseOccurrence.toCampusCourseItem(): CampusCourseItem = CampusCourseItem(
        name = course.name,
        classroom = course.classroom,
        teacher = course.teacher,
        startSection = course.startSection,
        endSection = course.endSection,
        startTime = startMinute?.let(::formatMinute).orEmpty(),
        endTime = endMinute?.let(::formatMinute).orEmpty(),
    )

    private fun formatMinute(totalMinutes: Int): String {
        val h = (totalMinutes / 60).coerceIn(0, 23)
        val m = (totalMinutes % 60).coerceIn(0, 59)
        return String.format(Locale.ROOT, "%02d:%02d", h, m)
    }

    companion object {
        private const val NEXT_CLASS_LOOKAHEAD_DAYS = 7L
        private const val DEFAULT_COUNTDOWN_DAYS = 60
    }
}
