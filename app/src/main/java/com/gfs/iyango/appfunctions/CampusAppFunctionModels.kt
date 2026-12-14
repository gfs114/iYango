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

/** A continuous shared free time interval between the user and their paired partner timetable. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SharedFreeSlotItem(
    /** Interval start time in HH:mm format. */
    val startTime: String,
    /** Interval end time in HH:mm format. */
    val endTime: String,
    /** Interval duration in minutes (at least 30). */
    val durationMinutes: Int,
)

/** Shared free slots summary returned by `getSharedFreeSlots`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SharedFreeSlotsResponse(
    /** Resolved calendar date in YYYY-MM-DD format. */
    val date: String,
    /** True when a valid paired partner timetable is configured locally. */
    val configured: Boolean,
    /** Active user timetable display name; empty string if unavailable. */
    val myTimetableName: String,
    /** Paired partner timetable display name; empty string when not configured. */
    val partnerTimetableName: String,
    /** User-defined nickname for the paired partner (e.g. TA). */
    val partnerLabel: String,
    /** Ordered shared free time windows (08:00-22:00, >= 30 minutes each). */
    val freeSlots: List<SharedFreeSlotItem>,
)

/** One locally cached empty classroom entry returned by `getCachedEmptyClassrooms`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class CachedEmptyClassroomItem(
    /** Classroom name or room number. */
    val name: String,
    /** Classroom room type label if available; empty string otherwise. */
    val roomType: String,
    /** Seating capacity text if available; empty string otherwise. */
    val seatInfo: String,
    /** Period labels where this room is cached as free on the queried day. */
    val freePeriods: List<String>,
)

/** Read-only locally cached empty classroom result returned by `getCachedEmptyClassrooms`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class CachedEmptyClassroomsResponse(
    /** True if a locally cached classroom query snapshot is available. */
    val hasCache: Boolean,
    /** True if the cached snapshot is older than 4 hours or does not match the requested day/section. */
    val stale: Boolean,
    /** Epoch timestamp (milliseconds) when the cached classroom data was last fetched from the school portal. */
    val fetchedAtEpochMillis: Long,
    /** Term value associated with the cached snapshot; empty string if no cache. */
    val term: String,
    /** Building code recorded in the cached query; empty string if unfiltered or no cache. */
    val buildingCode: String,
    /** ISO day of week (1=Monday .. 7=Sunday) evaluated against the cache. */
    val dayOfWeek: Int,
    /** Requested section filter (1..11), or 0 when unfiltered. */
    val section: Int,
    /** Up to 40 classrooms cached as free for the evaluated day and section. */
    val rooms: List<CachedEmptyClassroomItem>,
)

/** One cached course grade entry returned by `getRecentGrades`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class RecentGradeItem(
    /** Course title. */
    val courseName: String,
    /** Academic semester label (e.g. 2026-2027-1). */
    val semester: String,
    /** Original grade text as published by the school (numeric or letter/level). */
    val scoreText: String,
    /** Course credit value. */
    val credit: Double,
    /** Grade point if reported by the school; null when absent. */
    val gradePoint: Double?,
    /** True if this grade was newly detected in the latest sync batch. */
    val isNew: Boolean,
)

/** Privacy-gated cached grades summary returned by `getRecentGrades`. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class RecentGradesResponse(
    /** True only when the user explicitly allowed system assistants to read grades and biometric grades lock is off. */
    val authorized: Boolean,
    /** Human-readable explanation when [authorized] is false; empty string when authorized. */
    val denialReason: String,
    /** Resolved semester filter applied; empty string means all cached semesters. */
    val semester: String,
    /** Cached grade items up to the requested limit; always empty when [authorized] is false. */
    val items: List<RecentGradeItem>,
)
