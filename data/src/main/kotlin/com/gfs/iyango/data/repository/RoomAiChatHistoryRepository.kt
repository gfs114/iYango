package com.gfs.iyango.data.repository

import androidx.room.withTransaction
import com.gfs.iyango.core.domain.AiChatHistoryPort
import com.gfs.iyango.core.domain.AiChatRole
import com.gfs.iyango.core.domain.AiChatSessionSummary
import com.gfs.iyango.core.domain.AiSourceCitation
import com.gfs.iyango.core.domain.AssistantActionStatus
import com.gfs.iyango.core.domain.AssistantPendingAction
import com.gfs.iyango.core.domain.AssistantToolTrace
import com.gfs.iyango.core.domain.AssistantUndoSnapshot
import com.gfs.iyango.core.domain.AssistantWritePayload
import com.gfs.iyango.core.domain.PersistedAiChatMessage
import com.gfs.iyango.core.model.AdjustmentType
import com.gfs.iyango.core.model.AutoSilentMode
import com.gfs.iyango.core.model.Course
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.ExamSource
import com.gfs.iyango.core.model.ExamStatus
import com.gfs.iyango.core.model.WeekType
import com.gfs.iyango.data.db.AiChatMessageEntity
import com.gfs.iyango.data.db.AiChatSessionEntity
import com.gfs.iyango.data.db.IYangoDatabase
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 基于 Room 的 AI 助理多会话与消息历史持久化实现。
 */
@Singleton
class RoomAiChatHistoryRepository @Inject constructor(
    private val db: IYangoDatabase,
    private val clock: Clock,
) : AiChatHistoryPort {

    private val dao get() = db.aiChatDao()

    override fun observeSessions(): Flow<List<AiChatSessionSummary>> =
        dao.observeSessionsWithCount().map { rows ->
            rows.map { row ->
                AiChatSessionSummary(
                    id = row.id,
                    title = row.title,
                    createdAt = row.createdAt,
                    updatedAt = row.updatedAt,
                    messageCount = row.messageCount,
                )
            }
        }

    override fun observeMessages(sessionId: String): Flow<List<PersistedAiChatMessage>> =
        dao.observeMessages(sessionId).map { rows ->
            rows.map { it.toDomain() }
        }

    override suspend fun searchSessions(query: String): List<AiChatSessionSummary> {
        val clean = query.trim()
        val rows = if (clean.isEmpty()) {
            dao.getAllSessionsWithCountSync()
        } else {
            val escaped = clean
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
            dao.searchSessionsWithCount("%$escaped%")
        }
        return rows.map { row ->
            AiChatSessionSummary(
                id = row.id,
                title = row.title,
                createdAt = row.createdAt,
                updatedAt = row.updatedAt,
                messageCount = row.messageCount,
            )
        }
    }

    override suspend fun createSession(title: String): AiChatSessionSummary {
        val now = clock.millis()
        val id = UUID.randomUUID().toString()
        val cleanTitle = title.trim().ifEmpty { "新对话" }.take(40)
        val entity = AiChatSessionEntity(
            id = id,
            title = cleanTitle,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertSession(entity)
        return AiChatSessionSummary(
            id = id,
            title = cleanTitle,
            createdAt = now,
            updatedAt = now,
            messageCount = 0,
        )
    }

    override suspend fun renameSession(sessionId: String, title: String) {
        val cleanTitle = title.trim().ifEmpty { return }.take(40)
        dao.updateSessionTitle(sessionId, cleanTitle, clock.millis())
    }

    override suspend fun appendMessage(message: PersistedAiChatMessage) {
        db.withTransaction {
            val existing = dao.getSession(message.sessionId)
            val createdAt = message.createdAt.takeIf { it > 0L } ?: clock.millis()
            if (existing == null) {
                dao.upsertSession(
                    AiChatSessionEntity(
                        id = message.sessionId,
                        title = "新对话",
                        createdAt = createdAt,
                        updatedAt = createdAt,
                    ),
                )
            } else {
                dao.touchSession(message.sessionId, maxOf(existing.updatedAt, createdAt))
            }
            dao.upsertMessage(message.copy(createdAt = createdAt).toEntity())
        }
    }

    override suspend fun updateActionStatus(
        messageId: String,
        actionId: String,
        status: AssistantActionStatus,
        resultMessage: String,
    ) {
        updateAction(
            messageId = messageId,
            actionId = actionId,
            status = status,
            resultMessage = resultMessage,
            undoSnapshot = null,
        )
    }

    override suspend fun updateAction(
        messageId: String,
        actionId: String,
        status: AssistantActionStatus,
        resultMessage: String,
        undoSnapshot: AssistantUndoSnapshot?,
    ) {
        db.withTransaction {
            val entity = dao.getMessage(messageId) ?: return@withTransaction
            val actions = decodeActions(entity.pendingActionsJson)
            if (actions.none { it.id == actionId }) return@withTransaction
            val updated = actions.map { action ->
                if (action.id == actionId) {
                    action.copy(
                        status = status,
                        resultMessage = resultMessage,
                        undoSnapshot = undoSnapshot,
                    )
                } else {
                    action
                }
            }
            dao.upsertMessage(entity.copy(pendingActionsJson = encodeActions(updated)))
        }
    }

    override suspend fun deleteMessagesFrom(sessionId: String, fromMessageId: String) {
        db.withTransaction {
            val ordered = dao.getMessagesSync(sessionId)
            val idx = ordered.indexOfFirst { it.id == fromMessageId }
            if (idx < 0) return@withTransaction
            val idsToDelete = ordered.drop(idx).map { it.id }
            idsToDelete.chunked(500).forEach { chunk ->
                dao.deleteMessagesByIds(sessionId, chunk)
            }
        }
    }

    override suspend fun clearSessionMessages(sessionId: String) {
        dao.deleteMessagesForSession(sessionId)
    }

    override suspend fun deleteSession(sessionId: String) {
        dao.deleteSession(sessionId)
    }

    private fun PersistedAiChatMessage.toEntity(): AiChatMessageEntity = AiChatMessageEntity(
        id = id,
        sessionId = sessionId,
        role = role.name,
        text = text,
        toolTracesJson = encodeTraces(toolTraces),
        pendingActionsJson = encodeActions(pendingActions),
        isError = isError,
        imageCount = imageCount,
        createdAt = createdAt,
        reasoningText = reasoning,
        reasoningSignature = reasoningSignature,
        sourcesJson = encodeSources(sources),
        latestReminder = latestReminder,
    )

    private fun AiChatMessageEntity.toDomain(): PersistedAiChatMessage = PersistedAiChatMessage(
        id = id,
        sessionId = sessionId,
        role = runCatching { AiChatRole.valueOf(role) }.getOrDefault(AiChatRole.ASSISTANT),
        text = text,
        toolTraces = decodeTraces(toolTracesJson),
        pendingActions = decodeActions(pendingActionsJson),
        isError = isError,
        imageCount = imageCount,
        createdAt = createdAt,
        reasoning = reasoningText,
        reasoningSignature = reasoningSignature,
        sources = decodeSources(sourcesJson),
        latestReminder = latestReminder,
    )

    @Serializable
    private data class ToolTraceDto(
        val toolName: String = "",
        val label: String = "",
        val success: Boolean = false,
    )

    @Serializable
    private data class SourceCitationDto(
        val title: String = "",
        val url: String = "",
        val siteName: String = "",
    )

    @Serializable
    private data class CourseDto(
        val id: Long = 0,
        val timetableId: Long = 0,
        val name: String = "",
        val teacher: String = "",
        val classroom: String = "",
        val abbreviation: String = "",
        val remark: String = "",
        val dayOfWeek: Int = 1,
        val startSection: Int = 1,
        val endSection: Int = 1,
        val sourceStartSection: Int = 0,
        val sourceEndSection: Int = 0,
        val startWeek: Int = 1,
        val endWeek: Int = 1,
        val weekType: String = WeekType.EVERY.name,
        val selectedWeeks: List<Int> = emptyList(),
        val color: String = "#3E7BFA",
        val credit: Double = 0.0,
        val isOutdoor: Boolean = false,
        val enabled: Boolean = true,
        val timeMode: Int = 0,
        val startTime: String = "",
        val endTime: String = "",
        val date: String = "",
        val timeUnconfirmed: Boolean = false,
        val cycleLength: Int = 1,
        val cycleWeek: Int = 0,
        val overrideOfId: Long = 0,
        val overrideWeek: Int = 0,
        val groupKey: String = "",
        val sourceKey: String = "",
    )

    @Serializable
    private data class ExamDto(
        val id: Long = 0,
        val source: String = ExamSource.MANUAL.name,
        val connectionId: String = "",
        val semester: String = "",
        val subject: String = "",
        val type: String = "",
        val date: String = "",
        val endDate: String = "",
        val startTime: String = "",
        val endTime: String = "",
        val timeZone: String = "Asia/Shanghai",
        val location: String = "",
        val seat: String = "",
        val note: String = "",
        val status: String = ExamStatus.SCHEDULED.name,
        val sourceExamId: String = "",
        val updatedAt: Long = 0,
    )

    @Serializable
    private data class UndoSnapshotDto(
        val kind: String = "",
        val timetableId: Long = 0L,
        val courseId: Long = 0L,
        val examId: Long = 0L,
        val operationGroupId: String = "",
        val isDeleted: Boolean = false,
        val expectedUpdatedAt: Long = 0L,
        val course: CourseDto? = null,
        val exam: ExamDto? = null,
        val prevEnabled: Boolean = false,
        val prevLeadMinutes: Int = 10,
        val prevSkipHolidays: Boolean = true,
        val courseKey: String = "",
        val prevCourseEnabled: Boolean? = null,
        val prevTimetableId: Long = 0L,
        val prevTimetableName: String = "",
        val prevAutoSilentMode: String = AutoSilentMode.OFF.name,
        val prevCourseExempt: Boolean? = null,
    )

    @Serializable
    private data class PendingActionDto(
        val id: String = "",
        val title: String = "",
        val summaryLines: List<String> = emptyList(),
        val status: String = AssistantActionStatus.PENDING.name,
        val resultMessage: String = "",
        val kind: String = "",
        val courseId: Long = 0L,
        val timetableId: Long = 0L,
        val sourceCourseId: Long = 0L,
        val examId: Long = 0L,
        val name: String = "",
        val teacher: String = "",
        val classroom: String = "",
        val dayOfWeek: Int = 1,
        val startSection: Int = 1,
        val endSection: Int = 1,
        val startWeek: Int = 1,
        val endWeek: Int = 16,
        val weekType: String = WeekType.EVERY.name,
        val timeMode: Int = 0,
        val startTime: String = "",
        val endTime: String = "",
        val date: String = "",
        val remark: String = "",
        val sourceDate: String = "",
        val adjustmentType: String = AdjustmentType.MOVE.name,
        val targetDate: String = "",
        val targetStartSection: Int = 0,
        val targetEndSection: Int = 0,
        val targetClassroom: String = "",
        val note: String = "",
        val subject: String = "",
        val location: String = "",
        val seat: String = "",
        val examType: String = "",
        val optEnabled: Boolean? = null,
        val leadMinutes: Int? = null,
        val courseKey: String = "",
        val courseEnabled: Boolean? = null,
        val skipHolidays: Boolean? = null,
        val forceSync: Boolean = true,
        val autoSilentMode: String? = null,
        val courseExempt: Boolean? = null,
        val undoSnapshotJson: String = "",
    )

    private companion object {
        private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun encodeTraces(traces: List<AssistantToolTrace>): String =
            if (traces.isEmpty()) "[]"
            else JSON.encodeToString(traces.map { ToolTraceDto(it.toolName, it.label, it.success) })

        fun decodeTraces(raw: String): List<AssistantToolTrace> =
            if (raw.isBlank() || raw == "[]") emptyList()
            else runCatching {
                JSON.decodeFromString<List<ToolTraceDto>>(raw).map {
                    AssistantToolTrace(toolName = it.toolName, label = it.label, success = it.success)
                }
            }.getOrDefault(emptyList())

        fun encodeSources(sources: List<AiSourceCitation>): String =
            if (sources.isEmpty()) "[]"
            else JSON.encodeToString(sources.map { SourceCitationDto(it.title, it.url, it.siteName) })

        fun decodeSources(raw: String): List<AiSourceCitation> =
            if (raw.isBlank() || raw == "[]") emptyList()
            else runCatching {
                JSON.decodeFromString<List<SourceCitationDto>>(raw).mapNotNull {
                    val url = it.url.trim()
                    if (url.isEmpty()) null
                    else AiSourceCitation(title = it.title.ifBlank { url }, url = url, siteName = it.siteName)
                }
            }.getOrDefault(emptyList())

        fun encodeActions(actions: List<AssistantPendingAction>): String =
            if (actions.isEmpty()) "[]"
            else JSON.encodeToString(actions.map { it.toDto() })

        fun decodeActions(raw: String): List<AssistantPendingAction> =
            if (raw.isBlank() || raw == "[]") emptyList()
            else runCatching {
                JSON.decodeFromString<List<PendingActionDto>>(raw).mapNotNull { it.toDomainOrNull() }
            }.getOrDefault(emptyList())

        private fun Course.toDto(): CourseDto = CourseDto(
            id = id,
            timetableId = timetableId,
            name = name,
            teacher = teacher,
            classroom = classroom,
            abbreviation = abbreviation,
            remark = remark,
            dayOfWeek = dayOfWeek,
            startSection = startSection,
            endSection = endSection,
            sourceStartSection = sourceStartSection,
            sourceEndSection = sourceEndSection,
            startWeek = startWeek,
            endWeek = endWeek,
            weekType = weekType.name,
            selectedWeeks = selectedWeeks,
            color = color,
            credit = credit,
            isOutdoor = isOutdoor,
            enabled = enabled,
            timeMode = timeMode,
            startTime = startTime,
            endTime = endTime,
            date = date,
            timeUnconfirmed = timeUnconfirmed,
            cycleLength = cycleLength,
            cycleWeek = cycleWeek,
            overrideOfId = overrideOfId,
            overrideWeek = overrideWeek,
            groupKey = groupKey,
            sourceKey = sourceKey,
        )

        private fun CourseDto.toModel(): Course = Course(
            id = id,
            timetableId = timetableId,
            name = name,
            teacher = teacher,
            classroom = classroom,
            abbreviation = abbreviation,
            remark = remark,
            dayOfWeek = dayOfWeek,
            startSection = startSection,
            endSection = endSection,
            sourceStartSection = sourceStartSection,
            sourceEndSection = sourceEndSection,
            startWeek = startWeek,
            endWeek = endWeek,
            weekType = runCatching { WeekType.valueOf(weekType) }.getOrDefault(WeekType.EVERY),
            selectedWeeks = selectedWeeks,
            color = color,
            credit = credit,
            isOutdoor = isOutdoor,
            enabled = enabled,
            timeMode = timeMode,
            startTime = startTime,
            endTime = endTime,
            date = date,
            timeUnconfirmed = timeUnconfirmed,
            cycleLength = cycleLength,
            cycleWeek = cycleWeek,
            overrideOfId = overrideOfId,
            overrideWeek = overrideWeek,
            groupKey = groupKey,
            sourceKey = sourceKey,
        )

        private fun Exam.toDto(): ExamDto = ExamDto(
            id = id,
            source = source.name,
            connectionId = connectionId,
            semester = semester,
            subject = subject,
            type = type,
            date = date,
            endDate = endDate,
            startTime = startTime,
            endTime = endTime,
            timeZone = timeZone,
            location = location,
            seat = seat,
            note = note,
            status = status.name,
            sourceExamId = sourceExamId,
            updatedAt = updatedAt,
        )

        private fun ExamDto.toModel(): Exam = Exam(
            id = id,
            source = runCatching { ExamSource.valueOf(source) }.getOrDefault(ExamSource.MANUAL),
            connectionId = connectionId,
            semester = semester,
            subject = subject,
            type = type,
            date = date,
            endDate = endDate,
            startTime = startTime,
            endTime = endTime,
            timeZone = timeZone,
            location = location,
            seat = seat,
            note = note,
            status = runCatching { ExamStatus.valueOf(status) }.getOrDefault(ExamStatus.SCHEDULED),
            sourceExamId = sourceExamId,
            updatedAt = updatedAt,
        )

        private fun encodeUndoSnapshot(snapshot: AssistantUndoSnapshot?): String {
            if (snapshot == null) return ""
            val dto = when (snapshot) {
                is AssistantUndoSnapshot.DeleteAddedCourse -> UndoSnapshotDto(
                    kind = "DELETE_ADDED_COURSE",
                    timetableId = snapshot.timetableId,
                    courseId = snapshot.courseId,
                )
                is AssistantUndoSnapshot.RestoreCourse -> UndoSnapshotDto(
                    kind = "RESTORE_COURSE",
                    isDeleted = snapshot.isDeletedCourse,
                    course = snapshot.course.toDto(),
                )
                is AssistantUndoSnapshot.DeleteAdjustment -> UndoSnapshotDto(
                    kind = "DELETE_ADJUSTMENT",
                    timetableId = snapshot.timetableId,
                    operationGroupId = snapshot.operationGroupId,
                )
                is AssistantUndoSnapshot.DeleteAddedExam -> UndoSnapshotDto(
                    kind = "DELETE_ADDED_EXAM",
                    examId = snapshot.examId,
                )
                is AssistantUndoSnapshot.RestoreExam -> UndoSnapshotDto(
                    kind = "RESTORE_EXAM",
                    isDeleted = snapshot.isDeletedExam,
                    expectedUpdatedAt = snapshot.expectedUpdatedAt,
                    exam = snapshot.exam.toDto(),
                )
                is AssistantUndoSnapshot.RestoreReminderSettings -> UndoSnapshotDto(
                    kind = "RESTORE_REMINDER",
                    prevEnabled = snapshot.prevEnabled,
                    prevLeadMinutes = snapshot.prevLeadMinutes,
                    prevSkipHolidays = snapshot.prevSkipHolidays,
                    courseKey = snapshot.courseKey,
                    prevCourseEnabled = snapshot.prevCourseEnabled,
                )
                is AssistantUndoSnapshot.RestoreCalendarSettings -> UndoSnapshotDto(
                    kind = "RESTORE_CALENDAR",
                    prevEnabled = snapshot.prevEnabled,
                )
                is AssistantUndoSnapshot.RestoreAutoSilent -> UndoSnapshotDto(
                    kind = "RESTORE_AUTO_SILENT",
                    prevAutoSilentMode = snapshot.prevMode.name,
                    prevSkipHolidays = snapshot.prevSkipHolidays,
                    courseKey = snapshot.courseKey,
                    prevCourseExempt = snapshot.prevCourseExempt,
                )
                is AssistantUndoSnapshot.RestoreTimetable -> UndoSnapshotDto(
                    kind = "RESTORE_TIMETABLE",
                    prevTimetableId = snapshot.prevTimetableId,
                    prevTimetableName = snapshot.prevTimetableName,
                )
            }
            return JSON.encodeToString(dto)
        }

        private fun decodeUndoSnapshot(raw: String): AssistantUndoSnapshot? {
            if (raw.isBlank()) return null
            val dto = runCatching { JSON.decodeFromString<UndoSnapshotDto>(raw) }.getOrNull() ?: return null
            return when (dto.kind) {
                "DELETE_ADDED_COURSE" -> AssistantUndoSnapshot.DeleteAddedCourse(
                    timetableId = dto.timetableId,
                    courseId = dto.courseId,
                )
                "RESTORE_COURSE" -> dto.course?.let {
                    AssistantUndoSnapshot.RestoreCourse(course = it.toModel(), isDeletedCourse = dto.isDeleted)
                }
                "DELETE_ADJUSTMENT" -> AssistantUndoSnapshot.DeleteAdjustment(
                    timetableId = dto.timetableId,
                    operationGroupId = dto.operationGroupId,
                )
                "DELETE_ADDED_EXAM" -> AssistantUndoSnapshot.DeleteAddedExam(examId = dto.examId)
                "RESTORE_EXAM" -> dto.exam?.let {
                    AssistantUndoSnapshot.RestoreExam(
                        exam = it.toModel(),
                        expectedUpdatedAt = dto.expectedUpdatedAt,
                        isDeletedExam = dto.isDeleted,
                    )
                }
                "RESTORE_REMINDER" -> AssistantUndoSnapshot.RestoreReminderSettings(
                    prevEnabled = dto.prevEnabled,
                    prevLeadMinutes = dto.prevLeadMinutes,
                    prevSkipHolidays = dto.prevSkipHolidays,
                    courseKey = dto.courseKey,
                    prevCourseEnabled = dto.prevCourseEnabled,
                )
                "RESTORE_CALENDAR" -> AssistantUndoSnapshot.RestoreCalendarSettings(
                    prevEnabled = dto.prevEnabled,
                )
                "RESTORE_AUTO_SILENT" -> AssistantUndoSnapshot.RestoreAutoSilent(
                    prevMode = runCatching { AutoSilentMode.valueOf(dto.prevAutoSilentMode) }
                        .getOrDefault(AutoSilentMode.OFF),
                    prevSkipHolidays = dto.prevSkipHolidays,
                    courseKey = dto.courseKey,
                    prevCourseExempt = dto.prevCourseExempt,
                )
                "RESTORE_TIMETABLE" -> AssistantUndoSnapshot.RestoreTimetable(
                    prevTimetableId = dto.prevTimetableId,
                    prevTimetableName = dto.prevTimetableName,
                )
                else -> null
            }
        }

        private fun AssistantPendingAction.toDto(): PendingActionDto {
            val undoJson = encodeUndoSnapshot(undoSnapshot)
            return when (val p = payload) {
                is AssistantWritePayload.AddCourse -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "ADD_COURSE",
                    name = p.name,
                    teacher = p.teacher,
                    classroom = p.classroom,
                    dayOfWeek = p.dayOfWeek,
                    startSection = p.startSection,
                    endSection = p.endSection,
                    startWeek = p.startWeek,
                    endWeek = p.endWeek,
                    weekType = p.weekType.name,
                    timeMode = p.timeMode,
                    startTime = p.startTime,
                    endTime = p.endTime,
                    date = p.date,
                    remark = p.remark,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.EditCourse -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "EDIT_COURSE",
                    courseId = p.courseId,
                    timetableId = p.timetableId,
                    name = p.name,
                    teacher = p.teacher,
                    classroom = p.classroom,
                    dayOfWeek = p.dayOfWeek,
                    startSection = p.startSection,
                    endSection = p.endSection,
                    startWeek = p.startWeek,
                    endWeek = p.endWeek,
                    weekType = p.weekType.name,
                    remark = p.remark,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.DeleteCourse -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "DELETE_COURSE",
                    courseId = p.courseId,
                    timetableId = p.timetableId,
                    name = p.courseName,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.AdjustCourse -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "ADJUST_COURSE",
                    timetableId = p.timetableId,
                    sourceCourseId = p.sourceCourseId,
                    name = p.courseName,
                    sourceDate = p.sourceDate,
                    adjustmentType = p.type.name,
                    targetDate = p.targetDate,
                    targetStartSection = p.targetStartSection,
                    targetEndSection = p.targetEndSection,
                    targetClassroom = p.targetClassroom,
                    note = p.note,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.AddExam -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "ADD_EXAM",
                    subject = p.subject,
                    date = p.date,
                    startTime = p.startTime,
                    endTime = p.endTime,
                    location = p.location,
                    seat = p.seat,
                    note = p.note,
                    examType = p.type,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.EditExam -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "EDIT_EXAM",
                    examId = p.examId,
                    subject = p.subject,
                    date = p.date,
                    startTime = p.startTime,
                    endTime = p.endTime,
                    location = p.location,
                    seat = p.seat,
                    note = p.note,
                    examType = p.type,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.DeleteExam -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "DELETE_EXAM",
                    examId = p.examId,
                    subject = p.subject,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.SetReminder -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "SET_REMINDER",
                    optEnabled = p.enabled,
                    leadMinutes = p.leadMinutes,
                    courseKey = p.courseKey,
                    name = p.courseName,
                    courseEnabled = p.courseEnabled,
                    skipHolidays = p.skipHolidays,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.SyncCalendar -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "SYNC_CALENDAR",
                    optEnabled = p.enabled,
                    forceSync = p.forceSync,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.SetAutoSilent -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "SET_AUTO_SILENT",
                    autoSilentMode = p.mode?.name,
                    skipHolidays = p.skipHolidays,
                    courseKey = p.courseKey,
                    name = p.courseName,
                    courseExempt = p.courseExempt,
                    undoSnapshotJson = undoJson,
                )
                is AssistantWritePayload.SwitchTimetable -> PendingActionDto(
                    id = id,
                    title = title,
                    summaryLines = summaryLines,
                    status = status.name,
                    resultMessage = resultMessage,
                    kind = "SWITCH_TIMETABLE",
                    timetableId = p.timetableId,
                    name = p.timetableName,
                    undoSnapshotJson = undoJson,
                )
            }
        }

        private fun PendingActionDto.toDomainOrNull(): AssistantPendingAction? {
            val payload = when (kind) {
                "ADD_COURSE" -> AssistantWritePayload.AddCourse(
                    name = name,
                    teacher = teacher,
                    classroom = classroom,
                    dayOfWeek = dayOfWeek,
                    startSection = startSection,
                    endSection = endSection,
                    startWeek = startWeek,
                    endWeek = endWeek,
                    weekType = runCatching { WeekType.valueOf(weekType) }.getOrDefault(WeekType.EVERY),
                    timeMode = timeMode,
                    startTime = startTime,
                    endTime = endTime,
                    date = date,
                    remark = remark,
                )
                "EDIT_COURSE" -> AssistantWritePayload.EditCourse(
                    courseId = courseId,
                    timetableId = timetableId,
                    name = name,
                    teacher = teacher,
                    classroom = classroom,
                    dayOfWeek = dayOfWeek,
                    startSection = startSection,
                    endSection = endSection,
                    startWeek = startWeek,
                    endWeek = endWeek,
                    weekType = runCatching { WeekType.valueOf(weekType) }.getOrDefault(WeekType.EVERY),
                    remark = remark,
                )
                "DELETE_COURSE" -> AssistantWritePayload.DeleteCourse(
                    courseId = courseId,
                    timetableId = timetableId,
                    courseName = name,
                )
                "ADJUST_COURSE" -> AssistantWritePayload.AdjustCourse(
                    timetableId = timetableId,
                    sourceCourseId = sourceCourseId,
                    courseName = name,
                    sourceDate = sourceDate,
                    type = runCatching { AdjustmentType.valueOf(adjustmentType) }.getOrDefault(AdjustmentType.MOVE),
                    targetDate = targetDate,
                    targetStartSection = targetStartSection,
                    targetEndSection = targetEndSection,
                    targetClassroom = targetClassroom,
                    note = note,
                )
                "ADD_EXAM" -> AssistantWritePayload.AddExam(
                    subject = subject,
                    date = date,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    seat = seat,
                    note = note,
                    type = examType,
                )
                "EDIT_EXAM" -> AssistantWritePayload.EditExam(
                    examId = examId,
                    subject = subject,
                    date = date,
                    startTime = startTime,
                    endTime = endTime,
                    location = location,
                    seat = seat,
                    note = note,
                    type = examType,
                )
                "DELETE_EXAM" -> AssistantWritePayload.DeleteExam(
                    examId = examId,
                    subject = subject,
                )
                "SET_REMINDER" -> AssistantWritePayload.SetReminder(
                    enabled = optEnabled,
                    leadMinutes = leadMinutes,
                    courseKey = courseKey,
                    courseName = name,
                    courseEnabled = courseEnabled,
                    skipHolidays = skipHolidays,
                )
                "SYNC_CALENDAR" -> AssistantWritePayload.SyncCalendar(
                    enabled = optEnabled ?: true,
                    forceSync = forceSync,
                )
                "SET_AUTO_SILENT" -> AssistantWritePayload.SetAutoSilent(
                    mode = autoSilentMode?.let { raw -> runCatching { AutoSilentMode.valueOf(raw) }.getOrNull() },
                    skipHolidays = skipHolidays,
                    courseKey = courseKey,
                    courseName = name,
                    courseExempt = courseExempt,
                )
                "SWITCH_TIMETABLE" -> AssistantWritePayload.SwitchTimetable(
                    timetableId = timetableId,
                    timetableName = name,
                )
                else -> return null
            }
            return AssistantPendingAction(
                id = id,
                title = title,
                summaryLines = summaryLines,
                payload = payload,
                status = runCatching { AssistantActionStatus.valueOf(status) }.getOrDefault(AssistantActionStatus.PENDING),
                resultMessage = resultMessage,
                undoSnapshot = decodeUndoSnapshot(undoSnapshotJson),
            )
        }
    }
}
