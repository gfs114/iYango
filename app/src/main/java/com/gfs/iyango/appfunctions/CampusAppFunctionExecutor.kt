package com.gfs.iyango.appfunctions

import androidx.appfunctions.AppFunctionInvalidArgumentException
import com.gfs.iyango.core.domain.AppSettingsPort
import com.gfs.iyango.core.domain.ClassroomRepositoryPort
import com.gfs.iyango.core.domain.CourseOccurrence
import com.gfs.iyango.core.domain.EffectiveSchedulePort
import com.gfs.iyango.core.domain.ExamCountdown
import com.gfs.iyango.core.domain.ExamRepositoryPort
import com.gfs.iyango.core.domain.GradeRepositoryPort
import com.gfs.iyango.core.domain.PartnerScheduleCalculator
import com.gfs.iyango.core.domain.SchoolAuthPort
import com.gfs.iyango.core.domain.TimetableRepositoryPort
import com.gfs.iyango.core.model.ClassroomCellState
import com.gfs.iyango.core.model.ClassroomPeriodGroup
import com.gfs.iyango.core.model.EleventhSection
import com.gfs.iyango.core.model.GradeRecord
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
 * 承载 Android AppFunctions 只读校园查询的无状态执行器（可纯 JVM 单测，含成绩双重隐私闸门）。
 */
@Singleton
class CampusAppFunctionExecutor internal constructor(
    private val effectiveSchedule: EffectiveSchedulePort,
    private val timetableRepository: TimetableRepositoryPort,
    private val examRepository: ExamRepositoryPort,
    private val appSettings: AppSettingsPort,
    private val classroomRepository: ClassroomRepositoryPort,
    private val schoolAuth: SchoolAuthPort,
    private val gradeRepository: GradeRepositoryPort,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        effectiveSchedule: EffectiveSchedulePort,
        timetableRepository: TimetableRepositoryPort,
        examRepository: ExamRepositoryPort,
        appSettings: AppSettingsPort,
        classroomRepository: ClassroomRepositoryPort,
        schoolAuth: SchoolAuthPort,
        gradeRepository: GradeRepositoryPort,
        clock: Clock,
    ) : this(
        effectiveSchedule = effectiveSchedule,
        timetableRepository = timetableRepository,
        examRepository = examRepository,
        appSettings = appSettings,
        classroomRepository = classroomRepository,
        schoolAuth = schoolAuth,
        gradeRepository = gradeRepository,
        clock = clock,
        ioDispatcher = Dispatchers.IO,
    )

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

    suspend fun getSharedFreeSlots(dateIso: String? = null): SharedFreeSlotsResponse = withContext(ioDispatcher) {
        val targetDate = parseDateOrToday(dateIso)
        val prefs = appSettings.appPreferences.first()
        val partnerId = prefs.partnerTimetableId
        val partnerLabel = prefs.partnerLabel.ifBlank { "TA" }
        val myDay = effectiveSchedule.resolveDay(targetDate)
        val allTimetables = timetableRepository.observeAll().first()
        val partnerTable = allTimetables.firstOrNull { it.id == partnerId }
        if (partnerId <= 0L || partnerTable == null) {
            return@withContext SharedFreeSlotsResponse(
                date = targetDate.toString(),
                configured = false,
                myTimetableName = myDay.timetable?.name.orEmpty(),
                partnerTimetableName = "",
                partnerLabel = partnerLabel,
                freeSlots = emptyList(),
            )
        }
        val partnerOccurrences = effectiveSchedule.resolveTimetableRange(partnerId, targetDate..targetDate)
        val slots = PartnerScheduleCalculator.findAllCommonFreeSlots(
            myOccurrences = myDay.occurrences,
            partnerOccurrences = partnerOccurrences,
        ).map { range ->
            SharedFreeSlotItem(
                startTime = PartnerScheduleCalculator.formatMinute(range.startMinute),
                endTime = PartnerScheduleCalculator.formatMinute(range.endMinute),
                durationMinutes = (range.endMinute - range.startMinute).coerceAtLeast(0),
            )
        }
        SharedFreeSlotsResponse(
            date = targetDate.toString(),
            configured = true,
            myTimetableName = myDay.timetable?.name.orEmpty(),
            partnerTimetableName = partnerTable.name,
            partnerLabel = partnerLabel,
            freeSlots = slots,
        )
    }

    suspend fun getCachedEmptyClassrooms(
        dateIso: String? = null,
        section: Int = 0,
    ): CachedEmptyClassroomsResponse = withContext(ioDispatcher) {
        val targetDate = parseDateOrToday(dateIso)
        val targetDayOfWeek = targetDate.dayOfWeek.value
        if (section !in 0..MAX_SECTION_NUMBER) {
            throw AppFunctionInvalidArgumentException("Invalid section '$section'. Expected 0 (all) or 1..11.")
        }
        val snapshot = classroomRepository.latestCachedResult()
            ?: return@withContext CachedEmptyClassroomsResponse(
                hasCache = false,
                stale = true,
                fetchedAtEpochMillis = 0L,
                term = "",
                buildingCode = "",
                dayOfWeek = targetDayOfWeek,
                section = section,
                rooms = emptyList(),
            )

        val ageMillis = clock.millis() - snapshot.fetchedAtMillis
        val matchedGroupIndexes = if (section == 0) {
            snapshot.result.periodGroups.indices.toList()
        } else {
            snapshot.result.periodGroups.indices.filter { idx ->
                periodGroupMatchesSection(snapshot.result.periodGroups[idx], section)
            }
        }
        val dayMatches = snapshot.query.dayOfWeek == 0 || snapshot.query.dayOfWeek == targetDayOfWeek
        val stale = ageMillis < 0L || ageMillis > CLASSROOM_CACHE_FRESH_MS || !dayMatches ||
            (section > 0 && matchedGroupIndexes.isEmpty())

        val rooms = snapshot.result.rooms.mapNotNull { room ->
            val freePeriodLabels = matchedGroupIndexes.mapNotNull { groupIdx ->
                val cell = room.cell(targetDayOfWeek, groupIdx)
                if (cell?.state == ClassroomCellState.FREE) {
                    snapshot.result.periodGroups.getOrNull(groupIdx)?.label?.ifBlank {
                        snapshot.result.periodGroups.getOrNull(groupIdx)?.rawCode.orEmpty()
                    }
                } else {
                    null
                }
            }
            if (freePeriodLabels.isEmpty()) {
                null
            } else {
                CachedEmptyClassroomItem(
                    name = room.name,
                    roomType = room.roomType,
                    seatInfo = room.seatInfo,
                    freePeriods = freePeriodLabels,
                )
            }
        }.take(MAX_CACHED_CLASSROOMS)

        CachedEmptyClassroomsResponse(
            hasCache = true,
            stale = stale,
            fetchedAtEpochMillis = snapshot.fetchedAtMillis,
            term = snapshot.query.termValue,
            buildingCode = snapshot.query.buildingCode,
            dayOfWeek = targetDayOfWeek,
            section = section,
            rooms = rooms,
        )
    }

    suspend fun getRecentGrades(
        semester: String? = null,
        limit: Int = DEFAULT_GRADES_LIMIT,
    ): RecentGradesResponse = withContext(ioDispatcher) {
        val cleanSemester = semester?.trim().orEmpty()
        val prefs = appSettings.appPreferences.first()
        if (!prefs.allowAppFunctionsGrades) {
            return@withContext RecentGradesResponse(
                authorized = false,
                denialReason = DENIAL_GRADES_DISABLED,
                semester = cleanSemester,
                items = emptyList(),
            )
        }
        if (prefs.biometricLockGrades) {
            return@withContext RecentGradesResponse(
                authorized = false,
                denialReason = DENIAL_GRADES_LOCKED,
                semester = cleanSemester,
                items = emptyList(),
            )
        }
        val effectiveLimit = (if (limit <= 0) DEFAULT_GRADES_LIMIT else limit).coerceIn(1, MAX_GRADES_LIMIT)
        val active = schoolAuth.observeActiveConnection().first()
            ?: schoolAuth.observeConnections().first().firstOrNull()
        if (active == null) {
            return@withContext RecentGradesResponse(
                authorized = true,
                denialReason = "",
                semester = cleanSemester,
                items = emptyList(),
            )
        }
        val accountKey = active.accountSubject.ifEmpty { active.id }
        val records = loadLocalGrades(accountKey, cleanSemester)
            .sortedWith(
                compareByDescending<GradeRecord> { it.isNew }
                    .thenByDescending { it.semester }
                    .thenBy { it.rowOrder },
            )
            .take(effectiveLimit)
            .map { rec ->
                RecentGradeItem(
                    courseName = rec.courseName,
                    semester = rec.semester,
                    scoreText = rec.scoreText,
                    credit = rec.credit,
                    gradePoint = rec.gradePoint,
                    isNew = rec.isNew,
                )
            }
        RecentGradesResponse(
            authorized = true,
            denialReason = "",
            semester = cleanSemester,
            items = records,
        )
    }

    private suspend fun loadLocalGrades(accountKey: String, semesterFilter: String): List<GradeRecord> {
        if (semesterFilter.isNotEmpty()) {
            val direct = gradeRepository.observeRecords(accountKey, semesterFilter).first()
            if (direct.isNotEmpty()) return direct
            val fromAll = gradeRepository.observeRecords(accountKey, GradeRepositoryPort.ALL_SEMESTERS).first()
                .filter { it.semester == semesterFilter }
            if (fromAll.isNotEmpty()) return fromAll
            return emptyList()
        }
        val allPartition = gradeRepository.observeRecords(accountKey, GradeRepositoryPort.ALL_SEMESTERS).first()
        if (allPartition.isNotEmpty()) return allPartition
        val terms = gradeRepository.observeSemesters(accountKey).first()
        val merged = linkedMapOf<String, GradeRecord>()
        for (term in terms) {
            gradeRepository.observeRecords(accountKey, term).first().forEach { rec ->
                merged.putIfAbsent(rec.stableKey, rec)
            }
        }
        return merged.values.toList()
    }

    private fun periodGroupMatchesSection(group: ClassroomPeriodGroup, section: Int): Boolean {
        if (section == EleventhSection.SECTION && group.isEleventh) return true
        val raw = group.rawCode.trim()
        if (raw.length == 4 && raw.all { it.isDigit() }) {
            val start = raw.substring(0, 2).toIntOrNull()
            val end = raw.substring(2, 4).toIntOrNull()
            if (start != null && end != null) {
                val effectiveEnd = if (group.isEleventh) 11 else end
                return section in start..effectiveEnd
            }
        }
        val numbers = Regex("\\d+").findAll(group.label).mapNotNull { it.value.toIntOrNull() }.toList()
        return when {
            numbers.size >= 2 -> section in numbers.first()..numbers.last()
            numbers.size == 1 -> numbers.first() == section
            else -> false
        }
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
        private const val MAX_SECTION_NUMBER = 11
        private const val MAX_CACHED_CLASSROOMS = 40
        private const val CLASSROOM_CACHE_FRESH_MS = 4L * 60 * 60 * 1000
        private const val DEFAULT_GRADES_LIMIT = 10
        private const val MAX_GRADES_LIMIT = 30
        internal const val DENIAL_GRADES_DISABLED =
            "Grades access for system assistants is disabled in Privacy & Security settings."
        internal const val DENIAL_GRADES_LOCKED =
            "Grades are protected by biometric lock in iYango."
    }
}
