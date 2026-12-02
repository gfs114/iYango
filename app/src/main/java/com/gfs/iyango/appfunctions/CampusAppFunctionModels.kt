package com.gfs.iyango.appfunctions

import androidx.appfunctions.AppFunctionSerializable

/** Represents a single scheduled class occurrence returned by iYango AppFunctions. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class CampusCourseItem(
    /** Course title. */
    val name: String,
    /** Classroom or teaching building location; empty string if unspecified. */
    val classroom: String,
    /** Instructor name; empty string if unspecified. */
    val teacher: String,
    /** Starting period number (1-based). */
    val startSection: Int,
    /** Ending period number (inclusive). */
    val endSection: Int,
    /** Start clock time in HH:mm format; empty string if time is not configured. */
    val startTime: String,
    /** End clock time in HH:mm format; empty string if time is not configured. */
    val endTime: String,
)

/** Daily class schedule summary returned by `getDaySchedule`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class DayScheduleResponse(
    /** Resolved calendar date in YYYY-MM-DD format. */
    val date: String,
    /** Active timetable name for this date; empty string if no timetable exists. */
    val timetableName: String,
    /** Ordered list of classes occurring on this date. */
    val courses: List<CampusCourseItem>,
)

/** Next upcoming or ongoing class summary returned by `getNextClass`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class NextClassResponse(
    /** True when an upcoming or in-progress class exists within the next 7 days. */
    val hasNextClass: Boolean,
    /** Calendar date (YYYY-MM-DD) of the next class; empty string if none found. */
    val date: String,
    /** True if the returned class has already started and is currently in progress. */
    val isInProgress: Boolean,
    /** Minutes remaining until class starts (0 when already in progress or unknown time). */
    val minutesUntilStart: Int,
    /** Details of the next class; null when [hasNextClass] is false. */
    val course: CampusCourseItem?,
)

/** Single upcoming exam or custom countdown item returned by `getUpcomingCountdowns`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class CountdownEventItem(
    /** Subject or countdown event title. */
    val title: String,
    /** Event category such as exam, certificate test, deadline, or holiday. */
    val category: String,
    /** Target date in YYYY-MM-DD format. */
    val date: String,
    /** Start time in HH:mm format; empty string when all-day or unscheduled. */
    val startTime: String,
    /** Exam venue or event location; empty string if unspecified. */
    val location: String,
    /** Seat label if assigned; empty string otherwise. */
    val seat: String,
    /** Non-negative number of days remaining until [date]. */
    val daysRemaining: Int,
    /** Human-readable countdown status label (e.g. today, in progress, or remaining days). */
    val countdownLabel: String,
)

/** Collection of upcoming exams and countdown events returned by `getUpcomingCountdowns`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class UpcomingCountdownsResponse(
    /** Reference date (YYYY-MM-DD) when the query executed. */
    val referenceDate: String,
    /** Ordered list of upcoming or ongoing events sorted by nearest date first. */
    val events: List<CountdownEventItem>,
)

/** Brief metadata for one locally stored timetable returned by `listTimetables`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class TimetableBriefItem(
    /** Unique local timetable identifier. */
    val id: Long,
    /** Timetable display name. */
    val name: String,
    /** Origin source tag such as LOCAL or SCHOOL. */
    val source: String,
    /** True if this timetable is currently active. */
    val isCurrent: Boolean,
)

/** Local timetable directory returned by `listTimetables`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class TimetableListResponse(
    /** Currently active timetable ID (0 if no timetable is active). */
    val currentTimetableId: Long,
    /** All locally stored timetables. */
    val timetables: List<TimetableBriefItem>,
)
