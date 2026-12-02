package com.gfs.iyango.appfunctions

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Android 16+ 系统级只读校园 AppFunction 入口服务（由 KSP 生成具体 Service 与 Schema XML）。
 */
@RequiresApi(36)
@AndroidEntryPoint
@AppFunctionServiceEntryPoint(
    serviceName = "CampusAppFunctionService",
    appFunctionXmlFileName = "campus_app_function_service",
)
abstract class BaseCampusAppFunctionService : AppFunctionService() {

    @Inject
    internal lateinit var executor: CampusAppFunctionExecutor

    /**
     * Retrieve the user's effective class schedule for a given calendar date.
     *
     * @param dateIso Target date in YYYY-MM-DD format; pass null or empty string to query today's classes.
     * @return Daily schedule response containing the resolved date, timetable name, and ordered classes.
     * @throws androidx.appfunctions.AppFunctionInvalidArgumentException If [dateIso] is not a valid YYYY-MM-DD date; ask the user for a valid date such as 2026-12-01.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getDaySchedule(dateIso: String? = null): DayScheduleResponse =
        executor.getDaySchedule(dateIso)

    /**
     * Retrieve the next upcoming or currently ongoing class within the next 7 days.
     *
     * @return Next class response containing whether a class was found, minutes until start, and class details.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getNextClass(): NextClassResponse =
        executor.getNextClass()

    /**
     * Query upcoming exams and custom countdown events such as CET exams, deadlines, or holidays.
     *
     * @param daysAhead Search horizon in days (1 to 365); pass 0 to default to 60 days ahead.
     * @return Upcoming countdowns response ordered from nearest to farthest event date.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getUpcomingCountdowns(daysAhead: Int = 0): UpcomingCountdownsResponse =
        executor.getUpcomingCountdowns(daysAhead)

    /**
     * List all locally stored timetables and identify which timetable is currently active.
     *
     * @return Timetable directory containing the active timetable ID and metadata for all stored timetables.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun listTimetables(): TimetableListResponse =
        executor.listTimetables()
}
