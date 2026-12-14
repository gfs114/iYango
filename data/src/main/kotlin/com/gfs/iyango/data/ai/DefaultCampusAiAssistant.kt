package com.gfs.iyango.data.ai

import com.gfs.iyango.core.domain.runSuspendCatching
import com.gfs.iyango.core.domain.AdjustmentRepositoryPort
import com.gfs.iyango.core.domain.AiChatMessage
import com.gfs.iyango.core.domain.AiChatPort
import com.gfs.iyango.core.domain.AiChatRole
import com.gfs.iyango.core.domain.AiChatTurnResult
import com.gfs.iyango.core.domain.AiExtendedApiPort
import com.gfs.iyango.core.domain.AiFileAttachment
import com.gfs.iyango.core.domain.AiImagePayload
import com.gfs.iyango.core.domain.AiProviderCapabilities
import com.gfs.iyango.core.domain.AiProviderConfig
import com.gfs.iyango.core.domain.AiSourceCitation
import com.gfs.iyango.core.domain.AiTokenUsage
import com.gfs.iyango.core.domain.AiToolCall
import com.gfs.iyango.core.domain.AiToolDefinition
import com.gfs.iyango.core.domain.AiTurnRequestOptions
import com.gfs.iyango.core.domain.AiUsageStorePort
import com.gfs.iyango.core.domain.AppSettingsPort
import com.gfs.iyango.core.domain.AssistantActionExecutionResult
import com.gfs.iyango.core.domain.AssistantActionStatus
import com.gfs.iyango.core.domain.AssistantPendingAction
import com.gfs.iyango.core.domain.AssistantToolTrace
import com.gfs.iyango.core.domain.AssistantTurnOutput
import com.gfs.iyango.core.domain.AssistantUndoSnapshot
import com.gfs.iyango.core.domain.AssistantWritePayload
import com.gfs.iyango.core.domain.AutoSilentCoordinatorPort
import com.gfs.iyango.core.domain.BuildingTransferDetector
import com.gfs.iyango.core.domain.BuiltInHolidayData
import com.gfs.iyango.core.domain.CalendarClearResult
import com.gfs.iyango.core.domain.CalendarCoordinatorPort
import com.gfs.iyango.core.domain.CalendarEventPlan
import com.gfs.iyango.core.domain.CalendarPlatformPort
import com.gfs.iyango.core.domain.CalendarSyncStatus
import com.gfs.iyango.core.domain.CalendarWriteResult
import com.gfs.iyango.core.domain.CampusAiAssistantPort
import com.gfs.iyango.core.domain.CampusBriefingGenerator
import com.gfs.iyango.core.domain.CampusBriefingScope
import com.gfs.iyango.core.domain.CancelOccurrence
import com.gfs.iyango.core.domain.ClassroomQuickFilter
import com.gfs.iyango.core.domain.ClassroomQuickFilterEngine
import com.gfs.iyango.core.domain.ClassroomRepositoryPort
import com.gfs.iyango.core.domain.ConflictDetector
import com.gfs.iyango.core.domain.CourseOccurrence
import com.gfs.iyango.core.domain.CourseReminderPlanner
import com.gfs.iyango.core.domain.CourseRules
import com.gfs.iyango.core.domain.CreditProgressCalculator
import com.gfs.iyango.core.domain.CreditProgressPort
import com.gfs.iyango.core.domain.EffectiveScheduleDay
import com.gfs.iyango.core.domain.EffectiveSchedulePort
import com.gfs.iyango.core.domain.ExamRepositoryPort
import com.gfs.iyango.core.domain.GradeRepositoryPort
import com.gfs.iyango.core.domain.GradeStatisticsCalculator
import com.gfs.iyango.core.domain.HolidayRepositoryPort
import com.gfs.iyango.core.domain.MoveOccurrence
import com.gfs.iyango.core.domain.NoopAiExtendedApiPort
import com.gfs.iyango.core.domain.NoopAiUsageStorePort
import com.gfs.iyango.core.domain.NoopAutoSilentCoordinator
import com.gfs.iyango.core.domain.NoopCreditProgressPort
import com.gfs.iyango.core.domain.NoopHolidayRepository
import com.gfs.iyango.core.domain.NoopWeatherRepository
import com.gfs.iyango.core.domain.OutdoorWeatherEvaluator
import com.gfs.iyango.core.domain.PartnerScheduleCalculator
import com.gfs.iyango.core.domain.WeatherRepositoryPort
import com.gfs.iyango.core.domain.RefreshCoordinatorPort
import com.gfs.iyango.core.domain.RefreshOutcome
import com.gfs.iyango.core.domain.RefreshResource
import com.gfs.iyango.core.domain.RefreshState
import com.gfs.iyango.core.domain.RefreshTaskState
import com.gfs.iyango.core.domain.ReminderCoordinatorPort
import com.gfs.iyango.core.domain.ScheduleDataPort
import com.gfs.iyango.core.domain.SchoolAuthPort
import com.gfs.iyango.core.domain.SemesterSummaryCalculator
import com.gfs.iyango.core.domain.SystemCalendar
import com.gfs.iyango.core.domain.TimetableRepositoryPort
import com.gfs.iyango.core.model.AdjustmentType
import com.gfs.iyango.core.model.AppPreferences
import com.gfs.iyango.core.model.AutoSilentMode
import com.gfs.iyango.core.model.CalendarSettings
import com.gfs.iyango.core.model.ClassroomCellState
import com.gfs.iyango.core.model.ClassroomQuery
import com.gfs.iyango.core.model.Course
import com.gfs.iyango.core.model.CourseValidator
import com.gfs.iyango.core.model.DisplaySettingsBundle
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.ExamSource
import com.gfs.iyango.core.model.ExamStatus
import com.gfs.iyango.core.model.ExamValidator
import com.gfs.iyango.core.model.GradeRecord
import com.gfs.iyango.core.model.ReminderSettings
import com.gfs.iyango.core.model.ScheduleDisplaySettings
import com.gfs.iyango.core.model.SchoolConnection
import com.gfs.iyango.core.model.SchoolConnectionStatus
import com.gfs.iyango.core.model.WeekType
import com.gfs.iyango.core.model.formatCreditBigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * 本地 Tool-Calling 校园 AI 助理实现。
 *
 * - 只读工具自动执行，受对应数据外发开关保护；
 * - 写入工具仅生成 [AssistantPendingAction] 确认卡片，确认后写入并记录可撤销快照。
 */
@Singleton
class DefaultCampusAiAssistant @Inject constructor(
    private val aiChat: AiChatPort,
    private val effectiveSchedule: EffectiveSchedulePort,
    private val timetableRepository: TimetableRepositoryPort,
    private val scheduleData: ScheduleDataPort,
    private val adjustmentRepository: AdjustmentRepositoryPort,
    private val schoolAuth: SchoolAuthPort,
    private val gradeRepository: GradeRepositoryPort,
    private val examRepository: ExamRepositoryPort,
    private val classroomRepository: ClassroomRepositoryPort,
    private val reminderCoordinator: ReminderCoordinatorPort,
    private val clock: Clock,
    private val creditProgress: CreditProgressPort,
    private val refreshCoordinator: RefreshCoordinatorPort,
    private val holidayRepository: HolidayRepositoryPort,
    private val appSettings: AppSettingsPort,
    private val calendarCoordinator: CalendarCoordinatorPort,
    private val calendarPlatform: CalendarPlatformPort,
    private val extendedApi: AiExtendedApiPort,
    private val usageStore: AiUsageStorePort,
    private val autoSilentCoordinator: AutoSilentCoordinatorPort,
    private val weatherRepository: WeatherRepositoryPort = NoopWeatherRepository,
) : CampusAiAssistantPort {

    internal constructor(
        aiChat: AiChatPort,
        effectiveSchedule: EffectiveSchedulePort,
        timetableRepository: TimetableRepositoryPort,
        scheduleData: ScheduleDataPort,
        adjustmentRepository: AdjustmentRepositoryPort,
        schoolAuth: SchoolAuthPort,
        gradeRepository: GradeRepositoryPort,
        examRepository: ExamRepositoryPort,
        classroomRepository: ClassroomRepositoryPort,
        reminderCoordinator: ReminderCoordinatorPort,
        clock: Clock,
        creditProgress: CreditProgressPort = NoopCreditProgressPort,
    ) : this(
        aiChat = aiChat,
        effectiveSchedule = effectiveSchedule,
        timetableRepository = timetableRepository,
        scheduleData = scheduleData,
        adjustmentRepository = adjustmentRepository,
        schoolAuth = schoolAuth,
        gradeRepository = gradeRepository,
        examRepository = examRepository,
        classroomRepository = classroomRepository,
        reminderCoordinator = reminderCoordinator,
        clock = clock,
        creditProgress = creditProgress,
        refreshCoordinator = NoopRefreshCoordinator,
        holidayRepository = NoopHolidayRepository,
        appSettings = NoopAppSettingsPort,
        calendarCoordinator = NoopCalendarCoordinator,
        calendarPlatform = NoopCalendarPlatform,
        extendedApi = NoopAiExtendedApiPort,
        usageStore = NoopAiUsageStorePort,
        autoSilentCoordinator = NoopAutoSilentCoordinator,
    )

    internal constructor(
        aiChat: AiChatPort,
        effectiveSchedule: EffectiveSchedulePort,
        timetableRepository: TimetableRepositoryPort,
        scheduleData: ScheduleDataPort,
        adjustmentRepository: AdjustmentRepositoryPort,
        schoolAuth: SchoolAuthPort,
        gradeRepository: GradeRepositoryPort,
        examRepository: ExamRepositoryPort,
        classroomRepository: ClassroomRepositoryPort,
        reminderCoordinator: ReminderCoordinatorPort,
        clock: Clock,
        creditProgress: CreditProgressPort,
        refreshCoordinator: RefreshCoordinatorPort,
        holidayRepository: HolidayRepositoryPort,
        appSettings: AppSettingsPort,
        calendarCoordinator: CalendarCoordinatorPort,
        calendarPlatform: CalendarPlatformPort,
        extendedApi: AiExtendedApiPort,
        usageStore: AiUsageStorePort,
    ) : this(
        aiChat = aiChat,
        effectiveSchedule = effectiveSchedule,
        timetableRepository = timetableRepository,
        scheduleData = scheduleData,
        adjustmentRepository = adjustmentRepository,
        schoolAuth = schoolAuth,
        gradeRepository = gradeRepository,
        examRepository = examRepository,
        classroomRepository = classroomRepository,
        reminderCoordinator = reminderCoordinator,
        clock = clock,
        creditProgress = creditProgress,
        refreshCoordinator = refreshCoordinator,
        holidayRepository = holidayRepository,
        appSettings = appSettings,
        calendarCoordinator = calendarCoordinator,
        calendarPlatform = calendarPlatform,
        extendedApi = extendedApi,
        usageStore = usageStore,
        autoSilentCoordinator = NoopAutoSilentCoordinator,
    )

    override suspend fun sendMessage(
        config: AiProviderConfig,
        history: List<AiChatMessage>,
        userText: String,
        onToolProgress: (String) -> Unit,
    ): AssistantTurnOutput = sendMessageStreamEx(
        config = config,
        profileId = "",
        history = history,
        userText = userText,
        images = emptyList(),
        files = emptyList(),
        requestTitle = false,
        onToolProgress = onToolProgress,
        onTextDelta = {},
        onReasoningDelta = {},
    )

    override suspend fun sendMessageStream(
        config: AiProviderConfig,
        history: List<AiChatMessage>,
        userText: String,
        images: List<AiImagePayload>,
        onToolProgress: (String) -> Unit,
        onTextDelta: (String) -> Unit,
    ): AssistantTurnOutput = sendMessageStreamEx(
        config = config,
        profileId = "",
        history = history,
        userText = userText,
        images = images,
        files = emptyList(),
        requestTitle = false,
        onToolProgress = onToolProgress,
        onTextDelta = onTextDelta,
        onReasoningDelta = {},
    )

    override suspend fun sendMessageStreamEx(
        config: AiProviderConfig,
        profileId: String,
        history: List<AiChatMessage>,
        userText: String,
        images: List<AiImagePayload>,
        files: List<AiFileAttachment>,
        requestTitle: Boolean,
        onToolProgress: (String) -> Unit,
        onTextDelta: (String) -> Unit,
        onReasoningDelta: (String) -> Unit,
    ): AssistantTurnOutput {
        val cleanUserText = userText.trim().ifEmpty {
            when {
                images.isNotEmpty() -> "请识别图片内容并协助处理。"
                files.isNotEmpty() -> "请解析附件文档内容并协助处理。"
                else -> ""
            }
        }
        if (cleanUserText.isEmpty() && images.isEmpty() && files.isEmpty()) {
            return AssistantTurnOutput(replyText = "", errorMessage = "请输入问题或指令")
        }
        if (!config.isConfigured) {
            return AssistantTurnOutput(replyText = "", errorMessage = "请先配置 AI 接口与 API Key")
        }

        val capabilities = AiProviderCapabilities.from(config)
        val uploadedFiles = if (files.isNotEmpty()) {
            if (!capabilities.supportsFilesApi) {
                return AssistantTurnOutput(
                    replyText = "",
                    errorMessage = "当前接口暂不支持文件附件，请切换到 DeepSeek 接口",
                )
            }
            onToolProgress("上传文件")
            val uploaded = mutableListOf<AiFileAttachment>()
            for (file in files) {
                if (file.uploadedFileId.isNotBlank()) {
                    uploaded += file
                } else {
                    val purpose = resolveDeepSeekFilePurpose(file.localName)
                    val res = extendedApi.uploadDeepSeekFile(
                        apiKey = config.apiKey.trim(),
                        fileName = file.localName,
                        mimeType = file.mimeType,
                        bytes = file.bytes,
                        purpose = purpose,
                        expiresSeconds = 3600,
                    )
                    val fileId = res.getOrElse { err ->
                        return AssistantTurnOutput(
                            replyText = "",
                            errorMessage = err.message ?: "上传文件失败",
                        )
                    }
                    uploaded += file.copy(uploadedFileId = fileId)
                }
            }
            uploaded
        } else {
            emptyList()
        }

        val today = LocalDate.now(clock)
        val nowTime = LocalTime.now(clock).format(TIME_FORMATTER)
        val currentTable = runSuspendCatching { timetableRepository.observeCurrent().first() }.getOrNull()
        val semester = currentTable?.let {
            runSuspendCatching { scheduleData.observeSemester(it.id).first() }.getOrNull()
        }
        val currentWeek = CourseRules.weekOfDate(semester, today)
        val weekLabel = if (currentWeek > 0) "第${currentWeek}周" else "非教学周"
        val fullWeekday = fullWeekdayLabel(today.dayOfWeek.value)

        val systemPrompt = buildSystemPrompt(currentTable?.name)
        val latestReminderValue = if (capabilities.supportsLatestReminder) {
            "$today,$fullWeekday,,App,中文"
        } else {
            ""
        }
        val outgoingUserContent = if (capabilities.supportsLatestReminder) {
            "[时间 $nowTime $weekLabel]\n$cleanUserText"
        } else {
            "[日期 $today $fullWeekday $nowTime $weekLabel]\n$cleanUserText"
        }

        val workingMessages = (
            history + AiChatMessage(
                role = AiChatRole.USER,
                content = outgoingUserContent,
                images = images,
                latestReminder = latestReminderValue,
                files = uploadedFiles,
            )
        ).toMutableList()

        val traces = mutableListOf<AssistantToolTrace>()
        val pendingActions = mutableListOf<AssistantPendingAction>()
        val reasoningParts = mutableListOf<String>()
        var lastSignature = ""
        var generatedTitle = ""
        val mergedSources = linkedMapOf<String, AiSourceCitation>()
        var accumulatedUsage = AiTokenUsage()
        var hasUsage = false

        suspend fun finishTurnAndRecordUsage(
            replyText: String,
            hitLimit: Boolean = false,
            errorMessage: String? = null,
        ): AssistantTurnOutput {
            if (hasUsage && profileId.isNotBlank()) {
                runSuspendCatching { usageStore.recordUsage(profileId, accumulatedUsage) }
            }
            val normalizedText = stripForbiddenBullets(replyText)
            val finalText = if (hitLimit && normalizedText.isNotEmpty()) {
                "$normalizedText\n\n（已达到单轮工具调用上限）"
            } else if (hitLimit) {
                "已达到单轮工具调用上限"
            } else {
                normalizedText
            }
            return AssistantTurnOutput(
                replyText = finalText,
                toolTraces = traces,
                pendingActions = pendingActions,
                errorMessage = errorMessage,
                reasoning = reasoningParts.joinToString("\n\n").trim(),
                reasoningSignature = lastSignature,
                generatedTitle = generatedTitle,
                sources = mergedSources.values.toList(),
                usage = if (hasUsage) accumulatedUsage else null,
                hitToolRoundLimit = hitLimit,
            )
        }

        for (round in 0 until MAX_TOOL_ROUNDS) {
            val options = AiTurnRequestOptions(
                requestTitle = requestTitle && round == 0 && capabilities.supportsTitle,
                enableWebSearch = true,
            )
            when (
                val turn = aiChat.streamTurn(
                    config = config,
                    systemPrompt = systemPrompt,
                    messages = workingMessages,
                    tools = TOOL_DEFINITIONS,
                    options = options,
                    onTextDelta = onTextDelta,
                    onReasoningDelta = onReasoningDelta,
                    onServerToolProgress = onToolProgress,
                )
            ) {
                is AiChatTurnResult.Failed -> {
                    return finishTurnAndRecordUsage(replyText = "", errorMessage = turn.message)
                }
                is AiChatTurnResult.Reply -> {
                    if (turn.reasoning.isNotBlank()) reasoningParts += turn.reasoning
                    if (turn.reasoningSignature.isNotBlank()) lastSignature = turn.reasoningSignature
                    if (generatedTitle.isBlank() && turn.title.isNotBlank()) generatedTitle = turn.title
                    turn.sources.forEach { mergedSources.putIfAbsent(it.url, it) }
                    turn.usage?.let {
                        accumulatedUsage += it
                        hasUsage = true
                    }

                    if (turn.toolCalls.isEmpty()) {
                        return finishTurnAndRecordUsage(replyText = turn.text)
                    }

                    workingMessages += AiChatMessage(
                        role = AiChatRole.ASSISTANT,
                        content = turn.text,
                        toolCalls = turn.toolCalls,
                        reasoning = turn.reasoning,
                        reasoningSignature = turn.reasoningSignature,
                    )
                    for (call in turn.toolCalls) {
                        val label = toolProgressLabel(call.name)
                        onToolProgress(label)
                        val execution = runSuspendCatching { executeToolCall(call, config, pendingActions) }
                        val resultJson = execution.getOrElse { error ->
                            buildJsonObject {
                                put("error", error.message ?: "工具执行失败")
                            }.toString()
                        }
                        val ok = execution.isSuccess && !resultJson.contains("\"error\"")
                        traces += AssistantToolTrace(
                            toolName = call.name,
                            label = label,
                            success = ok,
                        )
                        workingMessages += AiChatMessage(
                            role = AiChatRole.TOOL,
                            content = resultJson,
                            toolCallId = call.id,
                            toolName = call.name,
                        )
                    }
                }
            }
        }

        val finalTurn = aiChat.streamTurn(
            config = config,
            systemPrompt = systemPrompt,
            messages = workingMessages,
            tools = emptyList(),
            options = AiTurnRequestOptions(requestTitle = false, enableWebSearch = false),
            onTextDelta = onTextDelta,
            onReasoningDelta = onReasoningDelta,
            onServerToolProgress = onToolProgress,
        )
        return when (finalTurn) {
            is AiChatTurnResult.Reply -> {
                if (finalTurn.reasoning.isNotBlank()) reasoningParts += finalTurn.reasoning
                if (finalTurn.reasoningSignature.isNotBlank()) lastSignature = finalTurn.reasoningSignature
                if (generatedTitle.isBlank() && finalTurn.title.isNotBlank()) generatedTitle = finalTurn.title
                finalTurn.sources.forEach { mergedSources.putIfAbsent(it.url, it) }
                finalTurn.usage?.let {
                    accumulatedUsage += it
                    hasUsage = true
                }
                finishTurnAndRecordUsage(replyText = finalTurn.text, hitLimit = true)
            }
            is AiChatTurnResult.Failed -> {
                finishTurnAndRecordUsage(replyText = "", errorMessage = finalTurn.message)
            }
        }
    }

    override suspend fun executePendingAction(action: AssistantPendingAction): Result<String> =
        executePendingActionWithUndo(action).map { it.message }

    override suspend fun executePendingActionWithUndo(
        action: AssistantPendingAction,
    ): Result<AssistantActionExecutionResult> = when (val payload = action.payload) {
        is AssistantWritePayload.AddCourse -> executeAddCourse(payload)
        is AssistantWritePayload.EditCourse -> executeEditCourse(payload)
        is AssistantWritePayload.DeleteCourse -> executeDeleteCourse(payload)
        is AssistantWritePayload.AdjustCourse -> executeAdjustCourse(payload)
        is AssistantWritePayload.AddExam -> executeAddExam(payload)
        is AssistantWritePayload.EditExam -> executeEditExam(payload)
        is AssistantWritePayload.DeleteExam -> executeDeleteExam(payload)
        is AssistantWritePayload.SetReminder -> executeSetReminder(payload)
        is AssistantWritePayload.SyncCalendar -> executeSyncCalendar(payload)
        is AssistantWritePayload.SetAutoSilent -> executeSetAutoSilent(payload)
        is AssistantWritePayload.SwitchTimetable -> executeSwitchTimetable(payload)
    }

    override suspend fun undoPendingAction(action: AssistantPendingAction): Result<String> {
        val snapshot = action.undoSnapshot
            ?: return Result.failure(IllegalStateException("该操作无撤销快照"))
        return when (snapshot) {
            is AssistantUndoSnapshot.DeleteAddedCourse -> {
                val existing = scheduleData.observeCourses(snapshot.timetableId).first()
                    .firstOrNull { it.id == snapshot.courseId }
                    ?: return Result.failure(IllegalStateException("课程已不存在，无法撤销"))
                scheduleData.deleteCourses(snapshot.timetableId, setOf(existing.id))
                runSuspendCatching { reminderCoordinator.refresh() }
                Result.success("已撤销添加课程 ${existing.name}")
            }
            is AssistantUndoSnapshot.RestoreCourse -> {
                val courses = scheduleData.observeCourses(snapshot.course.timetableId).first()
                if (snapshot.isDeletedCourse) {
                    if (courses.any { it.id == snapshot.course.id }) {
                        return Result.failure(IllegalStateException("课程编号已存在，无法恢复原记录"))
                    }
                    scheduleData.saveCourse(snapshot.course)
                    runSuspendCatching { reminderCoordinator.refresh() }
                    Result.success("已恢复课程 ${snapshot.course.name}")
                } else {
                    val current = courses.firstOrNull { it.id == snapshot.course.id }
                        ?: return Result.failure(IllegalStateException("原课程已被删除，无法撤销"))
                    val editPayload = action.payload as? AssistantWritePayload.EditCourse
                    if (editPayload != null && !courseMatchesEditPayload(current, editPayload)) {
                        return Result.failure(IllegalStateException("该课程已被其他操作修改，无法撤销"))
                    }
                    scheduleData.saveCourse(snapshot.course)
                    runSuspendCatching { reminderCoordinator.refresh() }
                    Result.success("已还原课程 ${snapshot.course.name}")
                }
            }
            is AssistantUndoSnapshot.DeleteAdjustment -> {
                val exists = adjustmentRepository.observeAdjustments(snapshot.timetableId).first()
                    .any { it.operationGroupId == snapshot.operationGroupId }
                if (!exists) {
                    return Result.failure(IllegalStateException("调课记录已不存在或已恢复"))
                }
                adjustmentRepository.deleteGroup(snapshot.operationGroupId)
                runSuspendCatching { reminderCoordinator.refresh() }
                Result.success("已撤销单次调课")
            }
            is AssistantUndoSnapshot.DeleteAddedExam -> {
                val existing = examRepository.get(snapshot.examId)
                    ?: return Result.failure(IllegalStateException("考试已不存在，无法撤销"))
                examRepository.delete(existing.id)
                runSuspendCatching { reminderCoordinator.refresh() }
                Result.success("已撤销添加考试 ${existing.subject}")
            }
            is AssistantUndoSnapshot.RestoreExam -> {
                if (snapshot.isDeletedExam) {
                    if (examRepository.get(snapshot.exam.id) != null) {
                        return Result.failure(IllegalStateException("原考试编号已存在，无法恢复"))
                    }
                    examRepository.save(snapshot.exam)
                    runSuspendCatching { reminderCoordinator.refresh() }
                    Result.success("已恢复考试 ${snapshot.exam.subject}")
                } else {
                    val current = examRepository.get(snapshot.exam.id)
                        ?: return Result.failure(IllegalStateException("原考试已被删除，无法撤销"))
                    if (snapshot.expectedUpdatedAt > 0L && current.updatedAt != snapshot.expectedUpdatedAt) {
                        return Result.failure(IllegalStateException("该考试记录已被其他操作修改，无法撤销"))
                    }
                    examRepository.save(snapshot.exam.copy(updatedAt = clock.millis()))
                    runSuspendCatching { reminderCoordinator.refresh() }
                    Result.success("已还原考试 ${snapshot.exam.subject}")
                }
            }
            is AssistantUndoSnapshot.RestoreReminderSettings -> {
                reminderCoordinator.setEnabled(snapshot.prevEnabled)
                reminderCoordinator.setLeadMinutes(snapshot.prevLeadMinutes)
                reminderCoordinator.setSkipRemindersOnHolidays(snapshot.prevSkipHolidays)
                val prevCourseEnabled = snapshot.prevCourseEnabled
                if (snapshot.courseKey.isNotEmpty() && prevCourseEnabled != null) {
                    reminderCoordinator.setCourseEnabled(snapshot.courseKey, prevCourseEnabled)
                }
                Result.success("已撤销提醒设置修改")
            }
            is AssistantUndoSnapshot.RestoreCalendarSettings -> {
                calendarCoordinator.setEnabled(snapshot.prevEnabled)
                Result.success("已撤销日历同步修改")
            }
            is AssistantUndoSnapshot.RestoreAutoSilent -> {
                autoSilentCoordinator.setMode(snapshot.prevMode)
                autoSilentCoordinator.setSkipOnHolidays(snapshot.prevSkipHolidays)
                val prevCourseExempt = snapshot.prevCourseExempt
                if (snapshot.courseKey.isNotEmpty() && prevCourseExempt != null) {
                    autoSilentCoordinator.setCourseExempt(snapshot.courseKey, prevCourseExempt)
                }
                autoSilentCoordinator.refresh()
                Result.success("已撤销上课自动静音设置修改")
            }
            is AssistantUndoSnapshot.RestoreTimetable -> {
                if (snapshot.prevTimetableId <= 0L) {
                    return Result.failure(IllegalStateException("无原课表记录，无法撤销"))
                }
                val exists = timetableRepository.observeAll().first().any { it.id == snapshot.prevTimetableId }
                if (!exists) {
                    return Result.failure(IllegalStateException("原课表已不存在，无法撤销"))
                }
                timetableRepository.setCurrent(snapshot.prevTimetableId)
                runSuspendCatching { reminderCoordinator.refresh() }
                runSuspendCatching { autoSilentCoordinator.refresh() }
                val label = snapshot.prevTimetableName.ifBlank { "原课表" }
                Result.success("已切回课表 $label")
            }
        }
    }

    private fun courseMatchesEditPayload(
        current: Course,
        payload: AssistantWritePayload.EditCourse,
    ): Boolean = current.name == payload.name.trim() &&
        current.teacher == payload.teacher.trim() &&
        current.classroom == payload.classroom.trim() &&
        current.dayOfWeek == payload.dayOfWeek &&
        current.startSection == payload.startSection &&
        current.endSection == payload.endSection &&
        current.startWeek == payload.startWeek &&
        current.endWeek == payload.endWeek &&
        current.weekType == payload.weekType &&
        current.remark == payload.remark.trim()

    private suspend fun executeAddCourse(
        payload: AssistantWritePayload.AddCourse,
    ): Result<AssistantActionExecutionResult> {
        val currentTable = timetableRepository.observeCurrent().first()
            ?: return Result.failure(IllegalStateException("当前没有可用课表，请先创建课表"))
        val course = Course(
            timetableId = currentTable.id,
            name = payload.name.trim(),
            teacher = payload.teacher.trim(),
            classroom = payload.classroom.trim(),
            dayOfWeek = payload.dayOfWeek,
            startSection = payload.startSection,
            endSection = payload.endSection,
            startWeek = payload.startWeek,
            endWeek = payload.endWeek,
            weekType = payload.weekType,
            timeMode = payload.timeMode,
            startTime = payload.startTime.trim(),
            endTime = payload.endTime.trim(),
            date = payload.date.trim(),
            remark = payload.remark.trim(),
            enabled = true,
        )
        CourseValidator.validate(course)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }
        val newId = scheduleData.saveCourse(course)
        runSuspendCatching { reminderCoordinator.refresh() }
        return Result.success(
            AssistantActionExecutionResult(
                message = "已添加课程 ${course.name}",
                undoSnapshot = AssistantUndoSnapshot.DeleteAddedCourse(
                    timetableId = currentTable.id,
                    courseId = newId,
                ),
            ),
        )
    }

    private suspend fun executeAdjustCourse(
        payload: AssistantWritePayload.AdjustCourse,
    ): Result<AssistantActionExecutionResult> {
        val adjustment = when (payload.type) {
            AdjustmentType.MOVE -> {
                val targetDate = runSuspendCatching { LocalDate.parse(payload.targetDate) }.getOrNull()
                    ?: return Result.failure(IllegalArgumentException("目标日期无效"))
                MoveOccurrence.create(
                    timetableId = payload.timetableId,
                    sourceCourseId = payload.sourceCourseId,
                    sourceDate = payload.sourceDate,
                    targetDate = targetDate,
                    targetStartSection = payload.targetStartSection,
                    targetEndSection = payload.targetEndSection,
                    targetClassroom = payload.targetClassroom,
                    note = payload.note,
                    now = clock.millis(),
                )
            }
            AdjustmentType.CANCEL -> {
                CancelOccurrence.create(
                    timetableId = payload.timetableId,
                    sourceCourseId = payload.sourceCourseId,
                    sourceDate = payload.sourceDate,
                    note = payload.note,
                    now = clock.millis(),
                )
            }
            AdjustmentType.TEMPORARY_DAY -> {
                return Result.failure(IllegalArgumentException("暂不支持该调整类型"))
            }
        }
        adjustmentRepository.insert(adjustment)
        runSuspendCatching { reminderCoordinator.refresh() }
        val verb = if (payload.type == AdjustmentType.CANCEL) "已停课" else "已调整"
        return Result.success(
            AssistantActionExecutionResult(
                message = "$verb ${payload.courseName}",
                undoSnapshot = AssistantUndoSnapshot.DeleteAdjustment(
                    timetableId = payload.timetableId,
                    operationGroupId = adjustment.operationGroupId,
                ),
            ),
        )
    }

    private suspend fun executeAddExam(
        payload: AssistantWritePayload.AddExam,
    ): Result<AssistantActionExecutionResult> {
        val cleanType = payload.type.trim()
        val exam = Exam(
            source = ExamSource.MANUAL,
            subject = payload.subject.trim(),
            type = cleanType,
            date = payload.date.trim(),
            startTime = payload.startTime.trim(),
            endTime = payload.endTime.trim(),
            location = payload.location.trim(),
            seat = payload.seat.trim(),
            note = payload.note.trim(),
            status = ExamStatus.SCHEDULED,
            updatedAt = clock.millis(),
        )
        ExamValidator.validate(exam)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }
        val examId = examRepository.save(exam)
        runSuspendCatching { reminderCoordinator.refresh() }
        val noun = if (Exam.isExamLikeCategory(cleanType)) "考试" else "倒数日"
        return Result.success(
            AssistantActionExecutionResult(
                message = "已添加$noun ${exam.subject}",
                undoSnapshot = AssistantUndoSnapshot.DeleteAddedExam(examId = examId),
            ),
        )
    }

    private suspend fun executeEditCourse(
        payload: AssistantWritePayload.EditCourse,
    ): Result<AssistantActionExecutionResult> {
        val existing = scheduleData.observeCourses(payload.timetableId).first()
            .firstOrNull { it.id == payload.courseId }
            ?: return Result.failure(IllegalStateException("未找到原课程，可能已被删除"))
        val updated = existing.copy(
            name = payload.name.trim(),
            teacher = payload.teacher.trim(),
            classroom = payload.classroom.trim(),
            dayOfWeek = payload.dayOfWeek,
            startSection = payload.startSection,
            endSection = payload.endSection,
            startWeek = payload.startWeek,
            endWeek = payload.endWeek,
            weekType = payload.weekType,
            remark = payload.remark.trim(),
        )
        CourseValidator.validate(updated)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }
        scheduleData.saveCourse(updated)
        runSuspendCatching { reminderCoordinator.refresh() }
        return Result.success(
            AssistantActionExecutionResult(
                message = "已更新课程 ${updated.name}",
                undoSnapshot = AssistantUndoSnapshot.RestoreCourse(
                    course = existing,
                    isDeletedCourse = false,
                ),
            ),
        )
    }

    private suspend fun executeDeleteCourse(
        payload: AssistantWritePayload.DeleteCourse,
    ): Result<AssistantActionExecutionResult> {
        val existing = scheduleData.observeCourses(payload.timetableId).first()
            .firstOrNull { it.id == payload.courseId }
        scheduleData.deleteCourses(payload.timetableId, setOf(payload.courseId))
        runSuspendCatching { reminderCoordinator.refresh() }
        return Result.success(
            AssistantActionExecutionResult(
                message = "已删除课程 ${payload.courseName}",
                undoSnapshot = existing?.let {
                    AssistantUndoSnapshot.RestoreCourse(course = it, isDeletedCourse = true)
                },
            ),
        )
    }

    private suspend fun executeEditExam(
        payload: AssistantWritePayload.EditExam,
    ): Result<AssistantActionExecutionResult> {
        val existing = examRepository.get(payload.examId)
            ?: return Result.failure(IllegalStateException("未找到原考试记录，可能已被删除"))
        val updatedAt = clock.millis()
        val updated = existing.copy(
            subject = payload.subject.trim(),
            type = payload.type.trim().ifBlank { existing.type },
            date = payload.date.trim(),
            startTime = payload.startTime.trim(),
            endTime = payload.endTime.trim(),
            location = payload.location.trim(),
            seat = payload.seat.trim(),
            note = payload.note.trim(),
            updatedAt = updatedAt,
        )
        ExamValidator.validate(updated)?.let { msg ->
            return Result.failure(IllegalArgumentException(msg))
        }
        examRepository.save(updated)
        runSuspendCatching { reminderCoordinator.refresh() }
        val noun = if (Exam.isExamLikeCategory(updated.type)) "考试" else "倒数日"
        return Result.success(
            AssistantActionExecutionResult(
                message = "已更新$noun ${updated.subject}",
                undoSnapshot = AssistantUndoSnapshot.RestoreExam(
                    exam = existing,
                    expectedUpdatedAt = updatedAt,
                    isDeletedExam = false,
                ),
            ),
        )
    }

    private suspend fun executeDeleteExam(
        payload: AssistantWritePayload.DeleteExam,
    ): Result<AssistantActionExecutionResult> {
        val existing = examRepository.get(payload.examId)
        examRepository.delete(payload.examId)
        runSuspendCatching { reminderCoordinator.refresh() }
        return Result.success(
            AssistantActionExecutionResult(
                message = "已删除考试 ${payload.subject}",
                undoSnapshot = existing?.let {
                    AssistantUndoSnapshot.RestoreExam(exam = it, isDeletedExam = true)
                },
            ),
        )
    }

    private suspend fun executeSetReminder(
        payload: AssistantWritePayload.SetReminder,
    ): Result<AssistantActionExecutionResult> {
        val prev = runSuspendCatching { appSettings.reminderSettings.first() }.getOrDefault(ReminderSettings())
        val prevCourseEnabled = if (payload.courseKey.isNotEmpty() && payload.courseEnabled != null) {
            payload.courseKey !in prev.disabledCourseKeys
        } else {
            null
        }
        payload.enabled?.let { reminderCoordinator.setEnabled(it) }
        payload.leadMinutes?.let { reminderCoordinator.setLeadMinutes(it) }
        payload.skipHolidays?.let { reminderCoordinator.setSkipRemindersOnHolidays(it) }
        val courseEnabled = payload.courseEnabled
        if (payload.courseKey.isNotEmpty() && courseEnabled != null) {
            reminderCoordinator.setCourseEnabled(payload.courseKey, courseEnabled)
        }
        reminderCoordinator.refresh()
        return Result.success(
            AssistantActionExecutionResult(
                message = "已更新课前提醒设置",
                undoSnapshot = AssistantUndoSnapshot.RestoreReminderSettings(
                    prevEnabled = prev.enabled,
                    prevLeadMinutes = prev.leadMinutes,
                    prevSkipHolidays = prev.skipRemindersOnHolidays,
                    courseKey = payload.courseKey,
                    prevCourseEnabled = prevCourseEnabled,
                ),
            ),
        )
    }

    private suspend fun executeSyncCalendar(
        payload: AssistantWritePayload.SyncCalendar,
    ): Result<AssistantActionExecutionResult> {
        if (!calendarPlatform.hasPermission()) {
            return Result.failure(IllegalStateException("尚未授予系统日历权限，请先在提醒与日历设置中授权"))
        }
        val prev = runSuspendCatching { appSettings.calendarSettings.first() }.getOrDefault(CalendarSettings())
        calendarCoordinator.setEnabled(payload.enabled)
        if (payload.forceSync || payload.enabled) {
            calendarCoordinator.refresh()
        }
        val label = if (payload.enabled) "已开启并同步系统日历" else "已关闭系统日历自动同步"
        return Result.success(
            AssistantActionExecutionResult(
                message = label,
                undoSnapshot = AssistantUndoSnapshot.RestoreCalendarSettings(prevEnabled = prev.enabled),
            ),
        )
    }

    private suspend fun executeSetAutoSilent(
        payload: AssistantWritePayload.SetAutoSilent,
    ): Result<AssistantActionExecutionResult> {
        val prev = runSuspendCatching { appSettings.reminderSettings.first() }.getOrDefault(ReminderSettings())
        val prevCourseExempt = if (payload.courseKey.isNotEmpty() && payload.courseExempt != null) {
            payload.courseKey in prev.autoSilentExemptCourseKeys
        } else {
            null
        }
        payload.mode?.let { autoSilentCoordinator.setMode(it) }
        payload.skipHolidays?.let { autoSilentCoordinator.setSkipOnHolidays(it) }
        val courseExempt = payload.courseExempt
        if (payload.courseKey.isNotEmpty() && courseExempt != null) {
            autoSilentCoordinator.setCourseExempt(payload.courseKey, courseExempt)
        }
        autoSilentCoordinator.refresh()
        val needsDndGrant = payload.mode in setOf(AutoSilentMode.SILENT, AutoSilentMode.DND) &&
            !autoSilentCoordinator.status.value.policyAccessGranted
        val msg = if (needsDndGrant) {
            "已保存自动静音设置，请前往「提醒设置」授予勿扰权限以生效"
        } else {
            "已更新上课自动静音设置"
        }
        return Result.success(
            AssistantActionExecutionResult(
                message = msg,
                undoSnapshot = AssistantUndoSnapshot.RestoreAutoSilent(
                    prevMode = prev.autoSilentMode,
                    prevSkipHolidays = prev.autoSilentSkipOnHolidays,
                    courseKey = payload.courseKey,
                    prevCourseExempt = prevCourseExempt,
                ),
            ),
        )
    }

    private suspend fun executeSwitchTimetable(
        payload: AssistantWritePayload.SwitchTimetable,
    ): Result<AssistantActionExecutionResult> {
        val all = timetableRepository.observeAll().first()
        val target = all.firstOrNull { it.id == payload.timetableId }
            ?: return Result.failure(IllegalStateException("目标课表已不存在"))
        val prev = timetableRepository.observeCurrent().first()
        timetableRepository.setCurrent(target.id)
        runSuspendCatching { reminderCoordinator.refresh() }
        runSuspendCatching { autoSilentCoordinator.refresh() }
        return Result.success(
            AssistantActionExecutionResult(
                message = "已切换到课表 ${target.name}",
                undoSnapshot = if (prev != null && prev.id != target.id) {
                    AssistantUndoSnapshot.RestoreTimetable(
                        prevTimetableId = prev.id,
                        prevTimetableName = prev.name,
                    )
                } else {
                    null
                },
            ),
        )
    }

    private suspend fun buildSystemPrompt(tableNameRaw: String?): String {
        val tableName = tableNameRaw?.ifBlank { "默认课表" } ?: "未选中课表"
        val profile = runSuspendCatching { appSettings.appPreferences.first().aiCampusProfile.sanitized() }.getOrNull()
        val profileSection = if (profile != null && !profile.isEmpty) {
            buildString {
                append("\n\n用户本机校园档案：\n")
                if (profile.campus.isNotEmpty()) append("- 校区：").append(profile.campus).append('\n')
                if (profile.major.isNotEmpty()) append("- 学院专业：").append(profile.major).append('\n')
                if (profile.targetGpa.isNotEmpty()) append("- 目标绩点：").append(profile.targetGpa).append('\n')
                if (profile.preferredBuildings.isNotEmpty()) append("- 偏好教学楼：").append(profile.preferredBuildings).append('\n')
                if (profile.note.isNotEmpty()) append("- 补充备注：").append(profile.note).append('\n')
            }.trimEnd()
        } else {
            ""
        }
        return """
            你是 iYango 校园助手，运行在用户手机本地，通过工具直接读取与维护用户的课表、多课表、成绩、学分进度、考试与倒数日、假期、提醒、上课自动静音、日历和教室数据。
            当前课表：$tableName$profileSection

            工作准则：
            1. 回答课表、多课表列表、课程、冲突、学期总结、共同空闲、成绩、绩点、学分进度、考试、倒数日、假期、空教室或教务最新数据时，必须先调用对应工具获取真实数据，严禁凭空编造。
            2. 新增/修改/删除课程、单次调课/停课、切换当前课表、新增/修改/删除考试或倒数日、修改课前提醒、上课自动静音或系统日历同步时，必须调用对应 propose_* 工具生成待确认卡片，并在回复中提示用户在下方确认卡片中点击「确认执行」。
            3. 当用户发送群通知、考表、调课截图或文档时，提取核心信息后主动调用 propose_add_course / propose_adjust_course / propose_add_exam 生成确认卡片。
            4. 回复简洁清晰，可以使用 **加粗** 和 Markdown 表格整理课程或成绩，列出条目时直接换行，禁止使用圆点分隔符「·」或「•」。
        """.trimIndent()
    }

    private suspend fun executeToolCall(
        call: AiToolCall,
        config: AiProviderConfig,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val sharing = config.dataSharing
        val args = parseArgsObject(call.argumentsJson)
        return when (call.name) {
            "get_schedule" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleGetSchedule(args)
            }
            "search_courses" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleSearchCourses(args)
            }
            "check_schedule_conflicts" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleCheckScheduleConflicts(args)
            }
            "get_semester_summary" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleGetSemesterSummary(includeGrades = sharing.shareGrades)
            }
            "get_campus_briefing" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleGetCampusBriefing(args, includeExams = sharing.shareExams)
            }
            "find_common_free_time" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleFindCommonFreeTime(args)
            }
            "get_holidays" -> handleGetHolidays(args)
            "get_grades_summary" -> {
                if (!sharing.shareGrades) return jsonError(DENIED_DATA_MSG)
                handleGetGradesSummary(args)
            }
            "simulate_gpa" -> {
                if (!sharing.shareGrades) return jsonError(DENIED_DATA_MSG)
                handleSimulateGpa(args)
            }
            "get_credit_progress" -> {
                if (!sharing.shareGrades) return jsonError(DENIED_DATA_MSG)
                handleGetCreditProgress(args)
            }
            "get_upcoming_exams" -> {
                if (!sharing.shareExams) return jsonError(DENIED_DATA_MSG)
                handleGetUpcomingExams(args)
            }
            "find_free_classrooms" -> {
                if (!sharing.shareClassroom) return jsonError(DENIED_DATA_MSG)
                handleFindFreeClassrooms(args)
            }
            "refresh_school_data" -> handleRefreshSchoolData(args, config)
            "propose_add_course" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleProposeAddCourse(args, pendingActions)
            }
            "propose_edit_course" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleProposeEditCourse(args, pendingActions)
            }
            "propose_delete_course" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleProposeDeleteCourse(args, pendingActions)
            }
            "propose_adjust_course" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleProposeAdjustCourse(args, pendingActions)
            }
            "propose_add_exam" -> {
                if (!sharing.shareExams) return jsonError(DENIED_DATA_MSG)
                handleProposeAddExam(args, pendingActions)
            }
            "propose_edit_exam" -> {
                if (!sharing.shareExams) return jsonError(DENIED_DATA_MSG)
                handleProposeEditExam(args, pendingActions)
            }
            "propose_delete_exam" -> {
                if (!sharing.shareExams) return jsonError(DENIED_DATA_MSG)
                handleProposeDeleteExam(args, pendingActions)
            }
            "propose_set_reminder" -> handleProposeSetReminder(args, pendingActions)
            "propose_sync_calendar" -> handleProposeSyncCalendar(args, pendingActions)
            "list_timetables" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleListTimetables()
            }
            "propose_switch_timetable" -> {
                if (!sharing.shareSchedule) return jsonError(DENIED_DATA_MSG)
                handleProposeSwitchTimetable(args, pendingActions)
            }
            "propose_set_auto_silent" -> handleProposeSetAutoSilent(args, pendingActions)
            else -> jsonError("未知工具: ${call.name}")
        }
    }

    private suspend fun handleRefreshSchoolData(
        args: JsonObject,
        config: AiProviderConfig,
    ): String {
        val resourceArg = args.stringArg("resource").lowercase(Locale.ROOT).ifBlank { "all" }
        val wantTimetable = resourceArg == "timetable" || resourceArg == "all"
        val wantGrades = resourceArg == "grades" || resourceArg == "all"
        if (!wantTimetable && !wantGrades) {
            return jsonError("resource 必须为 timetable、grades 或 all")
        }
        val active = resolveGradeConnection()
            ?: return jsonError("当前未登录教务账号，请先在「我的」中登录教务账号")

        val allowedTimetable = wantTimetable && config.dataSharing.shareSchedule
        val allowedGrades = wantGrades && config.dataSharing.shareGrades
        if (!allowedTimetable && !allowedGrades) {
            return jsonError(DENIED_DATA_MSG)
        }

        val results = mutableMapOf<String, RefreshTaskState>()
        if (allowedTimetable) {
            results["timetable"] = refreshCoordinator.refresh(RefreshResource.TIMETABLE)
        }
        if (allowedGrades) {
            results["grades"] = refreshCoordinator.refresh(
                resource = RefreshResource.GRADES,
                queryFingerprint = GradeRepositoryPort.ALL_SEMESTERS,
            )
        }

        val sessionExpired = results.values.any { it.sessionExpired }
        val newGradesCount = if (allowedGrades) {
            val accountKey = active.accountSubject.ifEmpty { active.id }
            runSuspendCatching { gradeRepository.observeRecords(accountKey, GradeRepositoryPort.ALL_SEMESTERS).first().count { it.isNew } }
                .getOrDefault(0)
        } else {
            0
        }

        return buildJsonObject {
            put("sessionExpired", sessionExpired)
            if (sessionExpired) {
                put("hint", "教务登录已过期，请引导用户前往「教务账号」重新登录")
            }
            results["timetable"]?.let { st ->
                putJsonObject("timetable") {
                    put("outcome", st.outcome.name)
                    put("message", st.message)
                }
            }
            results["grades"]?.let { st ->
                putJsonObject("grades") {
                    put("outcome", st.outcome.name)
                    put("message", st.message)
                    put("newGradeCount", newGradesCount)
                }
            }
        }.toString()
    }

    private suspend fun handleCheckScheduleConflicts(args: JsonObject): String {
        val includeTransfers = args.boolArg("include_transfers") ?: true
        val dateStr = args.stringArg("date")
        val weekArg = args.intArg("week")

        val conflictsOut = mutableListOf<Triple<String, String, String>>() // desc, courseA, courseB
        val transfersOut = mutableListOf<Pair<LocalDate, com.gfs.iyango.core.domain.BuildingTransferWarning>>()

        if (weekArg != null && weekArg > 0) {
            val currentTable = timetableRepository.observeCurrent().first()
                ?: return jsonError("当前没有选中课表")
            val semester = scheduleData.observeSemester(currentTable.id).first()
            val allCourses = scheduleData.observeCourses(currentTable.id).first()
                .filter { it.enabled && it.overrideOfId == 0L && CourseRules.occursInWeek(it, weekArg) }
            for (i in allCourses.indices) {
                val left = allCourses[i]
                val found = ConflictDetector.findConflicts(left, allCourses.drop(i + 1), ignoreId = 0L)
                found.forEach { c ->
                    conflictsOut += Triple(
                        "${weekdayLabel(c.existing.dayOfWeek)} 第${c.existing.startSection}-${c.existing.endSection}节重叠",
                        left.name,
                        c.existing.name,
                    )
                }
            }
            if (includeTransfers && semester != null) {
                val weekStart = semester.startDate.plusWeeks((weekArg - 1).toLong())
                val days = effectiveSchedule.resolveSelectedRange(weekStart..weekStart.plusDays(6))
                days.forEach { day ->
                    BuildingTransferDetector.detectForDay(day.occurrences).values.forEach { w ->
                        transfersOut += day.date to w
                    }
                }
            }
        } else {
            val targetDate = if (dateStr.isNotBlank()) {
                runSuspendCatching { LocalDate.parse(dateStr) }.getOrElse {
                    return jsonError("date 格式需为 yyyy-MM-dd")
                }
            } else {
                LocalDate.now(clock)
            }
            val day = effectiveSchedule.resolveDay(targetDate)
            val occs = day.occurrences.filter { it.course.enabled }
            for (i in occs.indices) {
                for (j in i + 1 until occs.size) {
                    val a = occs[i]
                    val b = occs[j]
                    val aStart = a.startMinute
                    val aEnd = a.endMinute
                    val bStart = b.startMinute
                    val bEnd = b.endMinute
                    val timeOverlap = if (aStart != null && aEnd != null &&
                        bStart != null && bEnd != null
                    ) {
                        aStart < bEnd && bStart < aEnd
                    } else {
                        a.course.startSection <= b.course.endSection && b.course.startSection <= a.course.endSection
                    }
                    if (timeOverlap) {
                        conflictsOut += Triple(
                            "$targetDate 时间冲突",
                            "${a.course.name}(第${a.course.startSection}-${a.course.endSection}节)",
                            "${b.course.name}(第${b.course.startSection}-${b.course.endSection}节)",
                        )
                    }
                }
            }
            if (includeTransfers) {
                BuildingTransferDetector.detectForDay(occs).values.forEach { w ->
                    transfersOut += targetDate to w
                }
            }
        }

        return buildJsonObject {
            put("conflictCount", conflictsOut.size)
            putJsonArray("conflicts") {
                conflictsOut.forEach { (reason, a, b) ->
                    addJsonObject {
                        put("reason", reason)
                        put("courseA", a)
                        put("courseB", b)
                    }
                }
            }
            put("transferWarningCount", transfersOut.size)
            putJsonArray("buildingTransfers") {
                transfersOut.forEach { (d, w) ->
                    addJsonObject {
                        put("date", d.toString())
                        put("fromBuilding", w.fromBuilding)
                        put("toBuilding", w.toBuilding)
                        put("gapMinutes", w.gapMinutes)
                    }
                }
            }
        }.toString()
    }

    private fun handleGetHolidays(args: JsonObject): String {
        val today = LocalDate.now(clock)
        val year = args.intArg("year") ?: today.year
        val month = args.intArg("month")?.takeIf { it in 1..12 }
        val all = holidayRepository.holidays.value.ifEmpty { BuiltInHolidayData.all() }
        val filtered = all.entries
            .filter { (date, _) ->
                date.year == year && (month == null || date.monthValue == month)
            }
            .sortedBy { it.key }
        return buildJsonObject {
            put("year", year)
            month?.let { put("month", it) }
            put("count", filtered.size)
            putJsonArray("entries") {
                filtered.forEach { (date, info) ->
                    addJsonObject {
                        put("date", date.toString())
                        put("weekday", weekdayLabel(date.dayOfWeek.value))
                        put("name", info.name)
                        put("isOffDay", info.isOffDay)
                        put("isWorkday", !info.isOffDay)
                        info.makeupWeekday?.let { put("makeupWeekday", weekdayLabel(it)) }
                    }
                }
            }
        }.toString()
    }

    private suspend fun handleGetSemesterSummary(includeGrades: Boolean): String {
        val currentTable = timetableRepository.observeCurrent().first()
            ?: return jsonError("当前没有选中课表")
        val semester = scheduleData.observeSemester(currentTable.id).first()
        val courses = scheduleData.observeCourses(currentTable.id).first()
        val timeSlots = scheduleData.observeTimeSlots(currentTable.id).first()
        val grades = if (includeGrades) {
            val conn = resolveGradeConnection()
            if (conn != null) {
                loadCachedGrades(conn.accountSubject.ifEmpty { conn.id }, "").records
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }
        val report = SemesterSummaryCalculator.calculate(
            timetableName = currentTable.name,
            semester = semester,
            courses = courses,
            timeSlots = timeSlots,
            gradeRecords = grades,
            schoolTerm = semester?.name.orEmpty(),
        )
        return buildJsonObject {
            put("semesterTitle", report.semesterTitle)
            put("totalWeeks", report.totalWeeks)
            put("distinctCourseCount", report.distinctCourseCount)
            put("totalSessions", report.totalSessions)
            put("totalSections", report.totalSections)
            put("earlyEightDays", report.earlyEightDays)
            put("fullClassDays", report.fullClassDays)
            put("maxSessionsInOneDay", report.maxSessionsInOneDay)
            put("busiestWeekday", report.busiestWeekdayLabel)
            put("topBuilding", report.topBuilding)
            put("topBuildingVisits", report.topBuildingVisits)
            report.earnedCredits?.let { put("earnedCredits", round2(it)) }
            report.averageGpa?.let { put("averageGpa", round2(it)) }
            report.weightedAverage?.let { put("weightedAverage", round2(it)) }
            putJsonArray("topCourses") {
                report.topCourses.forEach { c ->
                    addJsonObject {
                        put("name", c.name)
                        put("sessions", c.sessions)
                        put("sections", c.sections)
                    }
                }
            }
        }.toString()
    }

    private suspend fun handleGetCampusBriefing(args: JsonObject, includeExams: Boolean): String {
        val now = LocalDateTime.now(clock)
        val today = now.toLocalDate()
        val rawScope = args.stringArg("scope").lowercase()
        val scope = if (rawScope == "week" || rawScope == "this_week") {
            CampusBriefingScope.THIS_WEEK
        } else {
            CampusBriefingScope.TODAY
        }
        val endDate = if (scope == CampusBriefingScope.TODAY) today else today.plusDays(6)
        val days = runSuspendCatching { effectiveSchedule.resolveSelectedRange(today..endDate) }
            .getOrDefault(emptyList())
        val exams = if (includeExams) {
            runSuspendCatching { examRepository.observeAll().first() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val prefs = runSuspendCatching { appSettings.appPreferences.first() }.getOrDefault(AppPreferences())
        val allOccurrences = days.flatMap { it.occurrences }
        val alerts = if (prefs.outdoorWeatherEnabled && allOccurrences.any { it.course.isOutdoor }) {
            val forecast = runSuspendCatching {
                weatherRepository.fetchForecast(prefs.outdoorWeatherCityId)
            }.getOrNull()
            OutdoorWeatherEvaluator.evaluateAll(allOccurrences, forecast)
        } else {
            emptyMap()
        }
        val briefing = CampusBriefingGenerator.generate(
            scope = scope,
            days = days,
            exams = exams,
            outdoorWeatherByOccurrenceId = alerts,
            now = now,
        )
        return buildJsonObject {
            put("scope", scope.name.lowercase())
            put("startDate", briefing.startDate.toString())
            put("endDate", briefing.endDate.toString())
            put("totalClasses", briefing.totalClasses)
            put("earlyMorningCount", briefing.earlyMorningCount)
            put("transferWarningCount", briefing.transferWarningCount)
            put("outdoorAdverseCount", briefing.outdoorAdverseCount)
            put("upcomingExamOrTaskCount", briefing.upcomingExamOrTaskCount)
            putJsonArray("highlights") {
                briefing.highlights.forEach { item ->
                    addJsonObject {
                        put("title", item.title)
                        put("detail", item.detail)
                        put("urgent", item.urgent)
                    }
                }
            }
        }.toString()
    }

    private suspend fun handleFindCommonFreeTime(args: JsonObject): String {
        val today = LocalDate.now(clock)
        val dateStr = args.stringArg("date")
        val targetDate = if (dateStr.isBlank()) {
            today
        } else {
            runSuspendCatching { LocalDate.parse(dateStr) }.getOrElse {
                return jsonError("date 格式需为 yyyy-MM-dd")
            }
        }
        val prefs = runSuspendCatching { appSettings.appPreferences.first() }.getOrDefault(AppPreferences())
        if (prefs.partnerTimetableId <= 0L) {
            return jsonError("尚未绑定对方课表，请先在「课表对比」中绑定对方课表")
        }
        val myOccurrences = effectiveSchedule.resolveDay(targetDate).occurrences
        val partnerOccurrences = effectiveSchedule.resolveTimetableRange(
            prefs.partnerTimetableId,
            targetDate..targetDate,
        )
        val freeWindows = computeCommonFreeWindows(myOccurrences, partnerOccurrences)
        val partnerName = prefs.partnerLabel.ifBlank { "TA" }

        return buildJsonObject {
            put("date", targetDate.toString())
            put("weekday", weekdayLabel(targetDate.dayOfWeek.value))
            put("partnerName", partnerName)
            put("myCourseCount", myOccurrences.size)
            put("partnerCourseCount", partnerOccurrences.size)
            putJsonArray("commonFreeWindows") {
                freeWindows.forEach { (startMin, endMin) ->
                    addJsonObject {
                        put("start", formatMinute(startMin))
                        put("end", formatMinute(endMin))
                        put("durationMinutes", endMin - startMin)
                    }
                }
            }
            if (targetDate == today) {
                val summary = PartnerScheduleCalculator.projectToday(
                    myOccurrences = myOccurrences,
                    partnerOccurrences = partnerOccurrences,
                    now = LocalDateTime.now(clock),
                    partnerTimetableId = prefs.partnerTimetableId,
                    partnerName = partnerName,
                )
                summary.syncEndMinute?.let { put("syncFinishTime", formatMinute(it)) }
                summary.nextCommonFree?.let { put("nextCommonFree", it.format()) }
            }
        }.toString()
    }

    private suspend fun handleProposeSetReminder(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val enabled = args.boolArg("enabled")
        val leadMinutes = args.intArg("lead_minutes")?.coerceIn(1, 60)
        val skipHolidays = args.boolArg("skip_holidays")
        val courseName = args.stringArg("course_name")
        val courseEnabled = args.boolArg("course_enabled")
        if (enabled == null && leadMinutes == null && skipHolidays == null && courseName.isBlank()) {
            return jsonError("请至少指定一项需要修改的提醒设置")
        }

        var resolvedCourseKey = ""
        var resolvedCourseName = courseName
        if (courseName.isNotBlank()) {
            val currentTable = timetableRepository.observeCurrent().first()
            val courses = currentTable?.let { scheduleData.observeCourses(it.id).first() }.orEmpty()
            val matched = courses.firstOrNull { it.name.contains(courseName, ignoreCase = true) }
            if (matched != null) {
                resolvedCourseKey = CourseReminderPlanner.reminderKey(matched)
                resolvedCourseName = matched.name
            } else {
                resolvedCourseKey = courseName
            }
        }

        val payload = AssistantWritePayload.SetReminder(
            enabled = enabled,
            leadMinutes = leadMinutes,
            courseKey = resolvedCourseKey,
            courseName = resolvedCourseName,
            courseEnabled = courseEnabled,
            skipHolidays = skipHolidays,
        )
        val summary = buildList {
            enabled?.let { add(if (it) "总开关：开启课前提醒" else "总开关：关闭课前提醒") }
            leadMinutes?.let { add("提前时间：${it} 分钟") }
            skipHolidays?.let { add(if (it) "节假日：自动跳过提醒" else "节假日：正常提醒") }
            if (resolvedCourseName.isNotBlank() && courseEnabled != null) {
                add("课程提醒：$resolvedCourseName（${if (courseEnabled) "开启" else "关闭"}）")
            }
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = "修改课前提醒",
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("message", "已生成提醒设置确认卡片，等待用户点击确认")
        }.toString()
    }

    private fun handleProposeSyncCalendar(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val enabled = args.boolArg("enabled") ?: true
        val forceSync = args.boolArg("force_sync") ?: true
        val hasPerm = calendarPlatform.hasPermission()
        val payload = AssistantWritePayload.SyncCalendar(enabled = enabled, forceSync = forceSync)
        val summary = buildList {
            add(if (enabled) "操作：开启并同步课表到系统日历" else "操作：关闭系统日历自动同步")
            if (!hasPerm) {
                add("提示：当前未授予系统日历权限，请先在系统中授权")
            }
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = "同步系统日历",
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("hasCalendarPermission", hasPerm)
            put("message", "已生成日历同步确认卡片，等待用户点击确认")
        }.toString()
    }

    private suspend fun handleListTimetables(): String {
        val all = timetableRepository.observeAll().first()
        val current = timetableRepository.observeCurrent().first()
        val partnerId = runSuspendCatching { appSettings.appPreferences.first().partnerTimetableId }.getOrDefault(0L)
        return buildJsonObject {
            put("currentTimetableId", current?.id ?: 0L)
            put("count", all.size)
            putJsonArray("timetables") {
                all.forEach { table ->
                    addJsonObject {
                        put("id", table.id)
                        put("name", table.name)
                        put("source", table.source)
                        put("isCurrent", table.id == current?.id)
                        put("isPartner", partnerId > 0L && table.id == partnerId)
                    }
                }
            }
        }.toString()
    }

    private suspend fun handleProposeSwitchTimetable(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val targetId = args.intArg("timetable_id")?.toLong()
        val targetName = args.stringArg("timetable_name")
        if ((targetId == null || targetId <= 0L) && targetName.isBlank()) {
            return jsonError("请指定目标课表编号或名称")
        }
        val all = timetableRepository.observeAll().first()
        val target = when {
            targetId != null && targetId > 0L -> all.firstOrNull { it.id == targetId }
            else -> all.firstOrNull { it.name.equals(targetName, ignoreCase = true) }
                ?: all.firstOrNull { it.name.contains(targetName, ignoreCase = true) }
        } ?: return jsonError("未找到匹配课表，可先调用 list_timetables 查看")

        val current = timetableRepository.observeCurrent().first()
        if (current?.id == target.id) {
            return buildJsonObject {
                put("status", "already_current")
                put("timetableId", target.id)
                put("timetableName", target.name)
                put("message", "「${target.name}」已经是当前激活课表")
            }.toString()
        }

        val payload = AssistantWritePayload.SwitchTimetable(
            timetableId = target.id,
            timetableName = target.name,
        )
        val summary = buildList {
            current?.let { add("当前课表：${it.name}") }
            add("切换为：${target.name}")
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = "切换当前课表",
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("message", "已生成切换课表确认卡片，等待用户点击确认")
        }.toString()
    }

    private suspend fun handleProposeSetAutoSilent(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val rawMode = args.stringArg("mode")
        val mode = if (rawMode.isNotEmpty()) {
            when (rawMode.uppercase(Locale.ROOT)) {
                "OFF", "关闭", "停用" -> AutoSilentMode.OFF
                "VIBRATE", "震动", "振动" -> AutoSilentMode.VIBRATE
                "SILENT", "静音" -> AutoSilentMode.SILENT
                "DND", "勿扰", "免打扰" -> AutoSilentMode.DND
                else -> return jsonError("mode 必须为 OFF、VIBRATE、SILENT 或 DND")
            }
        } else {
            null
        }
        val skipHolidays = args.boolArg("skip_holidays")
        val courseName = args.stringArg("course_name")
        val courseExempt = args.boolArg("course_exempt")
        if (mode == null && skipHolidays == null && (courseName.isBlank() || courseExempt == null)) {
            return jsonError("请至少指定一项上课自动静音设置")
        }

        var resolvedCourseKey = ""
        var resolvedCourseName = courseName
        if (courseName.isNotBlank()) {
            val currentTable = timetableRepository.observeCurrent().first()
            val courses = currentTable?.let { scheduleData.observeCourses(it.id).first() }.orEmpty()
            val matched = courses.firstOrNull { it.name.contains(courseName, ignoreCase = true) }
            if (matched != null) {
                resolvedCourseKey = CourseReminderPlanner.reminderKey(matched)
                resolvedCourseName = matched.name
            } else {
                resolvedCourseKey = courseName
            }
        }

        val status = autoSilentCoordinator.status.value
        val needsDndPermission = mode in setOf(AutoSilentMode.SILENT, AutoSilentMode.DND) &&
            !status.policyAccessGranted

        val payload = AssistantWritePayload.SetAutoSilent(
            mode = mode,
            skipHolidays = skipHolidays,
            courseKey = resolvedCourseKey,
            courseName = resolvedCourseName,
            courseExempt = courseExempt,
        )
        val summary = buildList {
            mode?.let { add("静音模式：${autoSilentModeLabel(it)}") }
            skipHolidays?.let { add(if (it) "节假日：跳过自动静音" else "节假日：照常自动静音") }
            if (resolvedCourseName.isNotBlank() && courseExempt != null) {
                add("课程豁免：$resolvedCourseName（${if (courseExempt) "不静音" else "恢复静音"}）")
            }
            if (needsDndPermission) {
                add("提示：当前未授予勿扰权限，执行后请前往提醒设置开启")
            }
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = "修改上课自动静音",
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("policyAccessGranted", status.policyAccessGranted)
            put("message", "已生成上课自动静音确认卡片，等待用户点击确认")
        }.toString()
    }

    private suspend fun handleGetSchedule(args: JsonObject): String {
        val today = LocalDate.now(clock)
        val startStr = args.stringArg("start_date")
        val startDate = if (startStr.isBlank()) {
            today
        } else {
            runSuspendCatching { LocalDate.parse(startStr) }.getOrElse {
                return jsonError("start_date 格式需为 yyyy-MM-dd")
            }
        }
        val days = (args.intArg("days") ?: 1).coerceIn(1, 14)
        val endDate = startDate.plusDays((days - 1).toLong())
        val resolvedDays = effectiveSchedule.resolveSelectedRange(startDate..endDate)

        return buildJsonObject {
            put("startDate", startDate.toString())
            put("endDate", endDate.toString())
            putJsonArray("days") {
                resolvedDays.forEach { day ->
                    val week = CourseRules.weekOfDate(day.semester, day.date)
                    addJsonObject {
                        put("date", day.date.toString())
                        put("weekday", weekdayLabel(day.date.dayOfWeek.value))
                        put("dayOfWeek", day.date.dayOfWeek.value)
                        put("teachingWeek", week)
                        put("timetable", day.timetable?.name.orEmpty())
                        put("isTemporaryDay", day.isTemporaryDay)
                        putJsonArray("courses") {
                            day.occurrences.forEach { occ ->
                                addJsonObject {
                                    put("courseId", occ.course.id)
                                    put("name", occ.course.name)
                                    put("teacher", occ.course.teacher)
                                    put("classroom", occ.course.classroom)
                                    put("startSection", occ.course.startSection)
                                    put("endSection", occ.course.endSection)
                                    put("startTime", occ.startMinute?.let(::formatMinute).orEmpty())
                                    put("endTime", occ.endMinute?.let(::formatMinute).orEmpty())
                                    put("anchorDate", occ.anchorDate.toString())
                                    put("isOverride", occ.isOverride)
                                    put("isMoved", occ.isMoved)
                                }
                            }
                        }
                    }
                }
            }
        }.toString()
    }

    private suspend fun handleSearchCourses(args: JsonObject): String {
        val currentTable = timetableRepository.observeCurrent().first()
            ?: return jsonError("当前没有选中课表")
        val query = args.stringArg("query")
        val courses = scheduleData.observeCourses(currentTable.id).first()
            .filter { course ->
                if (query.isEmpty()) true
                else {
                    course.name.contains(query, ignoreCase = true) ||
                        course.teacher.contains(query, ignoreCase = true) ||
                        course.classroom.contains(query, ignoreCase = true)
                }
            }
            .take(40)

        return buildJsonObject {
            put("timetable", currentTable.name)
            put("totalMatched", courses.size)
            putJsonArray("courses") {
                courses.forEach { course ->
                    addJsonObject {
                        put("id", course.id)
                        put("name", course.name)
                        put("teacher", course.teacher)
                        put("classroom", course.classroom)
                        put("dayOfWeek", course.dayOfWeek)
                        put("weekday", weekdayLabel(course.dayOfWeek))
                        put("startSection", course.startSection)
                        put("endSection", course.endSection)
                        put("startWeek", course.startWeek)
                        put("endWeek", course.endWeek)
                        put("weekType", course.weekType.name)
                        put("credit", course.credit)
                        put("enabled", course.enabled)
                    }
                }
            }
        }.toString()
    }

    private suspend fun handleGetGradesSummary(args: JsonObject): String {
        val semesterFilter = args.stringArg("semester")
        val includeOptional = args.boolArg("include_optional") ?: false
        val connection = resolveGradeConnection()
            ?: return jsonError("未找到教务账号或暂无成绩缓存，请先在「我的」登录教务账号并同步成绩")
        val accountKey = connection.accountSubject.ifEmpty { connection.id }
        val loaded = loadCachedGrades(accountKey, semesterFilter)
        val stats = GradeStatisticsCalculator.calculate(loaded.records, includeOptional = includeOptional)

        return buildJsonObject {
            put("semester", semesterFilter.ifBlank { "全部学期" })
            put("availableSemesters", JsonArray(loaded.availableSemesters.map { JsonPrimitive(it) }))
            put("recordCount", loaded.records.size)
            put("includedCount", stats.includedCount)
            put("excludedCount", stats.excludedCount)
            put("totalCredits", round2(stats.totalCredits))
            stats.averageGradePoint?.let { put("averageGradePoint", round2(it)) }
            stats.weightedAverage?.let { put("weightedAverage", round2(it)) }
            putJsonArray("records") {
                loaded.records.take(50).forEach { rec ->
                    addJsonObject {
                        put("courseName", rec.courseName)
                        put("semester", rec.semester)
                        put("credit", rec.credit)
                        put("scoreText", rec.scoreText)
                        GradeStatisticsCalculator.resolvedScore(rec)?.let { put("scoreValue", round2(it)) }
                        GradeStatisticsCalculator.resolvedGradePoint(rec)?.let { put("gradePoint", round2(it)) }
                        put("attribute", rec.attribute)
                        put("isNew", rec.isNew)
                    }
                }
            }
        }.toString()
    }

    private suspend fun handleSimulateGpa(args: JsonObject): String {
        val semesterFilter = args.stringArg("semester")
        val includeOptional = args.boolArg("include_optional") ?: false
        val connection = resolveGradeConnection()
        val existingRecords = if (connection != null) {
            val accountKey = connection.accountSubject.ifEmpty { connection.id }
            loadCachedGrades(accountKey, semesterFilter).records
        } else {
            emptyList()
        }
        val baseStats = GradeStatisticsCalculator.calculate(existingRecords, includeOptional = includeOptional)

        var baseCredit = 0.0
        var baseScoreSum = 0.0
        var baseGpaCredit = 0.0
        var baseGpaSum = 0.0
        existingRecords.forEach { rec ->
            val score = GradeStatisticsCalculator.resolvedScore(rec)
            if (rec.credit > 0.0 && score != null && (includeOptional || !GradeStatisticsCalculator.isPublicElective(rec))) {
                baseCredit += rec.credit
                baseScoreSum += score * rec.credit
                GradeStatisticsCalculator.resolvedGradePoint(rec)?.let { gp ->
                    baseGpaCredit += rec.credit
                    baseGpaSum += gp * rec.credit
                }
            }
        }

        var simCredit = baseCredit
        var simScoreSum = baseScoreSum
        var simGpaCredit = baseGpaCredit
        var simGpaSum = baseGpaSum
        val addedCount: Int

        val hypothetical = args["hypothetical_courses"] as? JsonArray
        var validHypothetical = 0
        hypothetical?.forEach { elem ->
            val obj = elem as? JsonObject ?: return@forEach
            val credit = obj.doubleArg("credit") ?: return@forEach
            if (credit <= 0.0) return@forEach
            val score = obj.doubleArg("score")
            val explicitGp = obj.doubleArg("grade_point") ?: obj.doubleArg("gradePoint")
            val gp = explicitGp ?: score?.let(::scoreToDefaultGradePoint) ?: return@forEach
            validHypothetical++
            simGpaCredit += credit
            simGpaSum += gp * credit
            if (score != null) {
                simCredit += credit
                simScoreSum += score * credit
            }
        }
        addedCount = validHypothetical

        val currentGpa = baseStats.averageGradePoint
        val simulatedGpa = if (simGpaCredit > 0.0) simGpaSum / simGpaCredit else null
        val simulatedWeightedScore = if (simCredit > 0.0) simScoreSum / simCredit else null
        val deltaGpa = if (currentGpa != null && simulatedGpa != null) simulatedGpa - currentGpa else null

        val targetGpa = args.doubleArg("target_gpa")
        val remainingCredits = args.doubleArg("remaining_credits")

        return buildJsonObject {
            put("baseIncludedCount", baseStats.includedCount)
            put("baseCredits", round2(baseStats.totalCredits))
            currentGpa?.let { put("currentGpa", round2(it)) }
            put("hypotheticalCount", addedCount)
            put("simulatedGpaCredits", round2(simGpaCredit))
            simulatedGpa?.let { put("simulatedGpa", round2(it)) }
            deltaGpa?.let { put("deltaGpa", round2(it)) }
            simulatedWeightedScore?.let { put("simulatedWeightedAverage", round2(it)) }
            if (targetGpa != null && remainingCredits != null && remainingCredits > 0.0) {
                val needed = (targetGpa * (simGpaCredit + remainingCredits) - simGpaSum) / remainingCredits
                put("targetGpa", round2(targetGpa))
                put("remainingCredits", round2(remainingCredits))
                put("requiredAverageGpa", round2(needed))
                put("achievableOn5PointScale", needed <= 5.0)
                put("achievableOn4PointScale", needed <= 4.0)
            }
        }.toString()
    }

    private suspend fun handleGetUpcomingExams(args: JsonObject): String {
        val today = LocalDate.now(clock)
        val daysAhead = (args.intArg("days_ahead") ?: 60).coerceIn(1, 365)
        val includePast = args.boolArg("include_past") ?: false
        val cutoff = today.plusDays(daysAhead.toLong())

        val exams = examRepository.observeAll().first()
            .filter { exam -> exam.status != ExamStatus.CANCELLED }
            .filter { exam ->
                val start = exam.startDateOrNull() ?: return@filter true
                val end = exam.resolvedEndDateOrNull() ?: start
                (includePast || !end.isBefore(today)) && !start.isAfter(cutoff)
            }
            .take(30)

        return buildJsonObject {
            put("today", today.toString())
            put("count", exams.size)
            putJsonArray("exams") {
                exams.forEach { exam ->
                    val start = exam.startDateOrNull()
                    addJsonObject {
                        put("id", exam.id)
                        put("subject", exam.subject)
                        put("type", exam.type)
                        put("date", exam.date)
                        put("endDate", exam.endDate)
                        put("startTime", exam.startTime)
                        put("endTime", exam.endTime)
                        put("location", exam.location)
                        put("seat", exam.seat)
                        put("status", exam.status.name)
                        if (start != null) {
                            put("daysLeft", ChronoUnit.DAYS.between(today, start))
                        }
                    }
                }
            }
        }.toString()
    }

    private suspend fun handleFindFreeClassrooms(args: JsonObject): String {
        val active = schoolAuth.observeActiveConnection().first()
            ?.takeIf { it.status == SchoolConnectionStatus.ACTIVE }
            ?: return jsonError("查询空教室需要先登录有效的教务账号（当前未登录或会话已过期）")

        val metadata = classroomRepository.metadata(active.id).getOrElse { err ->
            return jsonError(err.message ?: "获取教室筛选条件失败")
        }
        val term = metadata.terms.firstOrNull { it.selected }?.value
            ?: metadata.terms.firstOrNull()?.value.orEmpty()
        val timeMode = metadata.timeModes.firstOrNull { it.selected }?.value
            ?: metadata.timeModes.firstOrNull()?.value.orEmpty()
        val campus = metadata.campuses.firstOrNull { it.selected }?.value
            ?: metadata.campuses.firstOrNull()?.value.orEmpty()
        val selectedWeek = args.intArg("week")
            ?: metadata.weeks.firstOrNull { it.selected }?.value?.toIntOrNull()
            ?: resolveCurrentTeachingWeek()
            ?: 1
        val today = LocalDate.now(clock)
        val dayOfWeek = (args.intArg("day_of_week") ?: today.dayOfWeek.value).coerceIn(1, 7)
        val buildingKeyword = args.stringArg("building_keyword")
        val buildings = if (metadata.buildings.isNotEmpty()) {
            metadata.buildings.map { com.gfs.iyango.core.model.ClassroomBuilding(it.value, it.label) }
        } else if (campus.isNotBlank()) {
            classroomRepository.buildings(active.id, campus).getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val matchedBuilding = if (buildingKeyword.isNotBlank()) {
            buildings.firstOrNull { it.name.contains(buildingKeyword, ignoreCase = true) }
        } else {
            null
        }
        val query = ClassroomQuery(
            termValue = term,
            timeModeId = timeMode,
            campusCode = campus,
            buildingCode = matchedBuilding?.code.orEmpty(),
            roomType = "",
            week = selectedWeek,
            dayOfWeek = dayOfWeek,
            sectionCode = "",
            allSectionCodes = metadata.sections.map { it.value },
        )
        val result = classroomRepository.query(active.id, query).getOrElse { err ->
            return jsonError(err.message ?: "查询空教室失败")
        }
        val minConsecutive = (args.intArg("min_consecutive") ?: 1).coerceIn(1, 4)
        val availableNowOnly = args.boolArg("available_now_only") ?: false
        val filter = ClassroomQuickFilter(
            availableNowOnly = availableNowOnly,
            minConsecutiveFreeGroups = minConsecutive,
        )
        val filtered = if (filter.active) {
            ClassroomQuickFilterEngine.project(result, filter, LocalTime.now(clock))
        } else {
            null
        }

        val periodLabels = result.periodGroups.map { group ->
            group.label.ifBlank { group.rawCode }
        }

        return buildJsonObject {
            put("week", selectedWeek)
            put("dayOfWeek", dayOfWeek)
            put("weekday", weekdayLabel(dayOfWeek))
            put("building", matchedBuilding?.name ?: "全部教学楼")
            put("availableBuildings", JsonArray(buildings.take(20).map { JsonPrimitive(it.name) }))
            if (filtered != null) {
                put("emptyReason", filtered.emptyReason)
                put("matchedCount", filtered.rooms.size)
                putJsonArray("rooms") {
                    filtered.rooms.take(15).forEach { proj ->
                        addJsonObject {
                            put("name", proj.room.name)
                            put("seatInfo", proj.room.seatInfo)
                            put("roomType", proj.room.roomType)
                            put("badge", proj.badgeText)
                            put("consecutiveFreeCount", proj.consecutiveFreeCount)
                            put("freeUntilTime", proj.freeUntilTime)
                        }
                    }
                }
            } else {
                val roomsWithFree = result.rooms.mapNotNull { room ->
                    val freeLabels = result.periodGroups.indices.mapNotNull { gIdx ->
                        if (room.cell(dayOfWeek, gIdx)?.state == ClassroomCellState.FREE) {
                            periodLabels.getOrNull(gIdx)
                        } else {
                            null
                        }
                    }
                    if (freeLabels.isEmpty()) null else room to freeLabels
                }
                put("matchedCount", roomsWithFree.size)
                putJsonArray("rooms") {
                    roomsWithFree.take(15).forEach { (room, freeLabels) ->
                        addJsonObject {
                            put("name", room.name)
                            put("seatInfo", room.seatInfo)
                            put("roomType", room.roomType)
                            put("freeSlots", JsonArray(freeLabels.map { JsonPrimitive(it) }))
                        }
                    }
                }
            }
        }.toString()
    }

    private fun handleProposeAddCourse(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val name = args.stringArg("name")
        if (name.isEmpty()) return jsonError("课程名称不能为空")
        val date = args.stringArg("date")
        val startTime = args.stringArg("start_time")
        val endTime = args.stringArg("end_time")
        val explicitDay = args.intArg("day_of_week")
        val parsedDate = date.takeIf { it.isNotEmpty() }?.let { runSuspendCatching { LocalDate.parse(it) }.getOrNull() }
        if (date.isNotEmpty() && parsedDate == null) {
            return jsonError("date 格式需为 yyyy-MM-dd")
        }
        val dayOfWeek = explicitDay ?: parsedDate?.dayOfWeek?.value ?: 1
        val timeMode = when {
            date.isNotEmpty() && startTime.isNotEmpty() && endTime.isNotEmpty() -> 2
            startTime.isNotEmpty() && endTime.isNotEmpty() -> 1
            else -> 0
        }
        val startSection = (args.intArg("start_section") ?: 1).coerceIn(1, 20)
        val endSection = (args.intArg("end_section") ?: startSection).coerceIn(startSection, 20)
        val startWeek = (args.intArg("start_week") ?: 1).coerceIn(1, 30)
        val endWeek = (args.intArg("end_week") ?: 16).coerceIn(startWeek, 30)
        val weekType = when (args.stringArg("week_type").uppercase(Locale.ROOT)) {
            "ODD", "1", "单周" -> WeekType.ODD
            "EVEN", "2", "双周" -> WeekType.EVEN
            else -> WeekType.EVERY
        }
        val teacher = args.stringArg("teacher")
        val classroom = args.stringArg("classroom")
        val remark = args.stringArg("remark")

        val testCourse = Course(
            name = name,
            teacher = teacher,
            classroom = classroom,
            dayOfWeek = dayOfWeek,
            startSection = startSection,
            endSection = endSection,
            startWeek = startWeek,
            endWeek = endWeek,
            weekType = weekType,
            timeMode = timeMode,
            startTime = startTime,
            endTime = endTime,
            date = date,
            remark = remark,
        )
        CourseValidator.validate(testCourse)?.let { msg -> return jsonError(msg) }

        val payload = AssistantWritePayload.AddCourse(
            name = name,
            teacher = teacher,
            classroom = classroom,
            dayOfWeek = dayOfWeek,
            startSection = startSection,
            endSection = endSection,
            startWeek = startWeek,
            endWeek = endWeek,
            weekType = weekType,
            timeMode = timeMode,
            startTime = startTime,
            endTime = endTime,
            date = date,
            remark = remark,
        )
        val summary = buildList {
            add("课程：$name")
            if (timeMode == 2) {
                add("时间：$date $startTime-$endTime")
            } else {
                val weekSuffix = when (weekType) {
                    WeekType.ODD -> "（单周）"
                    WeekType.EVEN -> "（双周）"
                    WeekType.EVERY -> ""
                }
                add("时间：${weekdayLabel(dayOfWeek)} 第${startSection}-${endSection}节")
                add("周次：第${startWeek}-${endWeek}周$weekSuffix")
                if (startTime.isNotEmpty() && endTime.isNotEmpty()) {
                    add("钟点：$startTime-$endTime")
                }
            }
            if (classroom.isNotEmpty()) add("地点：$classroom")
            if (teacher.isNotEmpty()) add("教师：$teacher")
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = "添加课程",
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("message", "已生成添加课程确认卡片，等待用户点击确认")
        }.toString()
    }

    private suspend fun handleProposeAdjustCourse(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val courseName = args.stringArg("course_name")
        val sourceDateStr = args.stringArg("source_date")
        val actionTypeRaw = args.stringArg("action_type").uppercase(Locale.ROOT)
        if (courseName.isEmpty() || sourceDateStr.isEmpty()) {
            return jsonError("course_name 与 source_date 不能为空")
        }
        val sourceDate = runSuspendCatching { LocalDate.parse(sourceDateStr) }.getOrElse {
            return jsonError("source_date 格式需为 yyyy-MM-dd")
        }
        val daySchedule = effectiveSchedule.resolveDay(sourceDate)
        val timetable = daySchedule.timetable
            ?: return jsonError("当天没有有效课表")
        val matched = daySchedule.occurrences.firstOrNull {
            it.course.name.contains(courseName, ignoreCase = true)
        } ?: return buildJsonObject {
            put("error", "未在 $sourceDateStr 找到名称包含「$courseName」的课程")
            putJsonArray("availableCourses") {
                daySchedule.occurrences.forEach { add(it.course.name) }
            }
        }.toString()

        val sourceCourseId = if (matched.course.overrideOfId > 0) {
            matched.course.overrideOfId
        } else {
            matched.course.id
        }
        if (sourceCourseId <= 0L) {
            return jsonError("该课程缺少有效课程 ID，无法创建单次调课")
        }

        val type = if (actionTypeRaw == "CANCEL") AdjustmentType.CANCEL else AdjustmentType.MOVE
        val targetDateStr = args.stringArg("target_date").ifBlank { sourceDateStr }
        if (type == AdjustmentType.MOVE) {
            runSuspendCatching { LocalDate.parse(targetDateStr) }.getOrElse {
                return jsonError("target_date 格式需为 yyyy-MM-dd")
            }
        }
        val targetStartSection = (args.intArg("target_start_section") ?: matched.course.startSection).coerceIn(1, 20)
        val targetEndSection = (args.intArg("target_end_section") ?: matched.course.endSection)
            .coerceIn(targetStartSection, 20)
        val targetClassroom = args.stringArg("target_classroom").ifBlank { matched.course.classroom }
        val note = args.stringArg("note")

        val payload = AssistantWritePayload.AdjustCourse(
            timetableId = timetable.id,
            sourceCourseId = sourceCourseId,
            courseName = matched.course.name,
            sourceDate = matched.anchorDate.toString(),
            type = type,
            targetDate = if (type == AdjustmentType.MOVE) targetDateStr else "",
            targetStartSection = if (type == AdjustmentType.MOVE) targetStartSection else 0,
            targetEndSection = if (type == AdjustmentType.MOVE) targetEndSection else 0,
            targetClassroom = if (type == AdjustmentType.MOVE) targetClassroom else "",
            note = note,
        )
        val summary = buildList {
            add("课程：${matched.course.name}")
            add("原安排：${matched.anchorDate} 第${matched.course.startSection}-${matched.course.endSection}节")
            if (type == AdjustmentType.CANCEL) {
                add("操作：单次停课")
            } else {
                add("调整为：$targetDateStr 第${targetStartSection}-${targetEndSection}节")
                if (targetClassroom.isNotEmpty()) add("教室：$targetClassroom")
            }
            if (note.isNotEmpty()) add("备注：$note")
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = if (type == AdjustmentType.CANCEL) "单次停课" else "单次调课",
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("message", "已生成调课确认卡片，等待用户点击确认")
        }.toString()
    }

    private fun handleProposeAddExam(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val subject = args.stringArg("subject")
        val type = args.stringArg("type")
        val date = args.stringArg("date")
        val startTime = args.stringArg("start_time")
        val endTime = args.stringArg("end_time")
        val location = args.stringArg("location")
        val seat = args.stringArg("seat")
        val note = args.stringArg("note")

        val candidate = Exam(
            source = ExamSource.MANUAL,
            subject = subject,
            type = type,
            date = date,
            startTime = startTime,
            endTime = endTime,
            location = location,
            seat = seat,
            note = note,
        )
        ExamValidator.validate(candidate)?.let { msg -> return jsonError(msg) }

        val payload = AssistantWritePayload.AddExam(
            subject = subject,
            date = date,
            startTime = startTime,
            endTime = endTime,
            location = location,
            seat = seat,
            note = note,
            type = type,
        )
        val isExam = Exam.isExamLikeCategory(type)
        val subjectLabel = if (isExam) "科目" else "事项"
        val cardTitle = if (isExam) "添加考试" else "添加倒数日"
        val summary = buildList {
            if (type.isNotEmpty()) add("分类：$type")
            add("$subjectLabel：$subject")
            val timePart = if (startTime.isNotEmpty() && endTime.isNotEmpty()) " $startTime-$endTime" else ""
            add("时间：$date$timePart")
            if (location.isNotEmpty()) add("地点：$location")
            if (seat.isNotEmpty()) add("座位：$seat")
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = cardTitle,
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("message", "已生成${cardTitle}确认卡片，等待用户点击确认")
        }.toString()
    }

    private suspend fun handleGetCreditProgress(args: JsonObject): String {
        val connection = resolveGradeConnection()
            ?: return jsonError("当前未绑定教务账号，暂无学分进度数据")
        val accountKey = connection.accountSubject.ifEmpty { connection.id }
        val source = gradeRepository.observeCreditProgressSource(accountKey).first()
        val plan = creditProgress.getAccountPlan(accountKey)
        val report = CreditProgressCalculator.calculate(source, plan)
        val categoryKeyword = args.stringArg("category")
        val categories = if (categoryKeyword.isNotEmpty()) {
            report.categoryProgressList.filter {
                it.category.displayName.contains(categoryKeyword, ignoreCase = true)
            }
        } else {
            report.categoryProgressList
        }
        return buildJsonObject {
            put("coverageStatus", report.coverageStatus.name)
            put("coveredSemesterCount", report.coveredSemesterCount)
            put("targetSemesterCount", report.targetSemesterCount)
            put("earnedTotalCredits", formatCreditBigDecimal(report.earnedTotalCredits))
            report.totalTargetCredits?.let { put("totalTargetCredits", formatCreditBigDecimal(it)) }
            report.remainingTotalCredits?.let { put("remainingTotalCredits", formatCreditBigDecimal(it)) }
            put("pendingCourseCount", report.pendingCourses.size)
            put("notCountedCourseCount", report.notCountedCourses.size)
            putJsonArray("categories") {
                categories.forEach { cat ->
                    addJsonObject {
                        put("id", cat.category.categoryId)
                        put("name", cat.category.displayName)
                        put("earnedCredits", formatCreditBigDecimal(cat.earnedCredits))
                        cat.targetCredits?.let { put("targetCredits", formatCreditBigDecimal(it)) }
                        cat.remainingCredits?.let { put("remainingCredits", formatCreditBigDecimal(it)) }
                        put("pendingCount", cat.pendingCount)
                    }
                }
            }
        }.toString()
    }

    private suspend fun handleProposeEditCourse(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val currentTable = timetableRepository.observeCurrent().first()
            ?: return jsonError("当前没有可用课表")
        val baseCourses = scheduleData.observeCourses(currentTable.id).first()
            .filter { it.overrideOfId == 0L }
        val courseId = args.intArg("course_id")?.toLong()
        val courseName = args.stringArg("course_name")
        val target = when {
            courseId != null && courseId > 0L -> baseCourses.firstOrNull { it.id == courseId }
            courseName.isNotEmpty() -> baseCourses.firstOrNull { it.name.contains(courseName, ignoreCase = true) }
            else -> null
        } ?: return jsonError("未在当前课表中找到匹配课程")

        val newName = args.stringArg("new_name").ifBlank { target.name }
        val newTeacher = args.stringArg("teacher").ifBlank { target.teacher }
        val newClassroom = args.stringArg("classroom").ifBlank { target.classroom }
        val newDay = args.intArg("day_of_week") ?: target.dayOfWeek
        val newStartSection = (args.intArg("start_section") ?: target.startSection).coerceIn(1, 20)
        val newEndSection = (args.intArg("end_section") ?: target.endSection).coerceIn(newStartSection, 20)
        val newStartWeek = (args.intArg("start_week") ?: target.startWeek).coerceIn(1, 30)
        val newEndWeek = (args.intArg("end_week") ?: target.endWeek).coerceIn(newStartWeek, 30)
        val newWeekType = when (args.stringArg("week_type").uppercase(Locale.ROOT)) {
            "ODD", "1", "单周" -> WeekType.ODD
            "EVEN", "2", "双周" -> WeekType.EVEN
            "EVERY", "0", "每周" -> WeekType.EVERY
            else -> target.weekType
        }
        val newRemark = args.stringArg("remark").ifBlank { target.remark }

        val candidate = target.copy(
            name = newName,
            teacher = newTeacher,
            classroom = newClassroom,
            dayOfWeek = newDay,
            startSection = newStartSection,
            endSection = newEndSection,
            startWeek = newStartWeek,
            endWeek = newEndWeek,
            weekType = newWeekType,
            remark = newRemark,
        )
        CourseValidator.validate(candidate)?.let { msg -> return jsonError(msg) }

        val payload = AssistantWritePayload.EditCourse(
            courseId = target.id,
            timetableId = currentTable.id,
            name = newName,
            teacher = newTeacher,
            classroom = newClassroom,
            dayOfWeek = newDay,
            startSection = newStartSection,
            endSection = newEndSection,
            startWeek = newStartWeek,
            endWeek = newEndWeek,
            weekType = newWeekType,
            remark = newRemark,
        )
        val summary = buildList {
            add("课程：$newName")
            add("时间：${weekdayLabel(newDay)} 第${newStartSection}-${newEndSection}节")
            add("周次：第${newStartWeek}-${newEndWeek}周")
            if (newClassroom.isNotEmpty()) add("地点：$newClassroom")
            if (newTeacher.isNotEmpty()) add("教师：$newTeacher")
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = "修改课程",
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("message", "已生成修改课程确认卡片，等待用户点击确认")
        }.toString()
    }

    private suspend fun handleProposeDeleteCourse(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val currentTable = timetableRepository.observeCurrent().first()
            ?: return jsonError("当前没有可用课表")
        val baseCourses = scheduleData.observeCourses(currentTable.id).first()
            .filter { it.overrideOfId == 0L }
        val courseId = args.intArg("course_id")?.toLong()
        val courseName = args.stringArg("course_name")
        val target = when {
            courseId != null && courseId > 0L -> baseCourses.firstOrNull { it.id == courseId }
            courseName.isNotEmpty() -> baseCourses.firstOrNull { it.name.contains(courseName, ignoreCase = true) }
            else -> null
        } ?: return jsonError("未在当前课表中找到要删除的课程")

        val payload = AssistantWritePayload.DeleteCourse(
            courseId = target.id,
            timetableId = currentTable.id,
            courseName = target.name,
        )
        val summary = buildList {
            add("课程：${target.name}")
            add("时间：${weekdayLabel(target.dayOfWeek)} 第${target.startSection}-${target.endSection}节")
            if (target.classroom.isNotEmpty()) add("地点：${target.classroom}")
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = "删除课程",
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("message", "已生成删除课程确认卡片，等待用户点击确认")
        }.toString()
    }

    private suspend fun handleProposeEditExam(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val exams = examRepository.observeAll().first()
        val examId = args.intArg("exam_id")?.toLong()
        val subjectQuery = args.stringArg("subject")
        val target = when {
            examId != null && examId > 0L -> exams.firstOrNull { it.id == examId }
            subjectQuery.isNotEmpty() -> exams.firstOrNull { it.subject.contains(subjectQuery, ignoreCase = true) }
            else -> null
        } ?: return jsonError("未找到要修改的考试记录")

        val newSubject = args.stringArg("new_subject").ifBlank { target.subject }
        val newType = args.stringArg("type").ifBlank { target.type }
        val newDate = args.stringArg("date").ifBlank { target.date }
        val newStartTime = args.stringArg("start_time").ifBlank { target.startTime }
        val newEndTime = args.stringArg("end_time").ifBlank { target.endTime }
        val newLocation = args.stringArg("location").ifBlank { target.location }
        val newSeat = args.stringArg("seat").ifBlank { target.seat }
        val newNote = args.stringArg("note").ifBlank { target.note }

        val candidate = target.copy(
            subject = newSubject,
            type = newType,
            date = newDate,
            startTime = newStartTime,
            endTime = newEndTime,
            location = newLocation,
            seat = newSeat,
            note = newNote,
        )
        ExamValidator.validate(candidate)?.let { msg -> return jsonError(msg) }

        val payload = AssistantWritePayload.EditExam(
            examId = target.id,
            subject = newSubject,
            date = newDate,
            startTime = newStartTime,
            endTime = newEndTime,
            location = newLocation,
            seat = newSeat,
            note = newNote,
            type = newType,
        )
        val isExam = Exam.isExamLikeCategory(newType)
        val subjectLabel = if (isExam) "科目" else "事项"
        val cardTitle = if (isExam) "修改考试" else "修改倒数日"
        val summary = buildList {
            if (newType.isNotEmpty()) add("分类：$newType")
            add("$subjectLabel：$newSubject")
            val timePart = if (newStartTime.isNotEmpty() && newEndTime.isNotEmpty()) " $newStartTime-$newEndTime" else ""
            add("时间：$newDate$timePart")
            if (newLocation.isNotEmpty()) add("地点：$newLocation")
            if (newSeat.isNotEmpty()) add("座位：$newSeat")
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = cardTitle,
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("message", "已生成修改考试确认卡片，等待用户点击确认")
        }.toString()
    }

    private suspend fun handleProposeDeleteExam(
        args: JsonObject,
        pendingActions: MutableList<AssistantPendingAction>,
    ): String {
        val exams = examRepository.observeAll().first()
        val examId = args.intArg("exam_id")?.toLong()
        val subjectQuery = args.stringArg("subject")
        val target = when {
            examId != null && examId > 0L -> exams.firstOrNull { it.id == examId }
            subjectQuery.isNotEmpty() -> exams.firstOrNull { it.subject.contains(subjectQuery, ignoreCase = true) }
            else -> null
        } ?: return jsonError("未找到要删除的考试记录")

        val payload = AssistantWritePayload.DeleteExam(
            examId = target.id,
            subject = target.subject,
        )
        val summary = buildList {
            add("科目：${target.subject}")
            add("日期：${target.date}")
            if (target.location.isNotEmpty()) add("考场：${target.location}")
        }
        val actionId = UUID.randomUUID().toString()
        pendingActions += AssistantPendingAction(
            id = actionId,
            title = "删除考试",
            summaryLines = summary,
            payload = payload,
            status = AssistantActionStatus.PENDING,
        )
        return buildJsonObject {
            put("status", "pending_confirmation")
            put("actionId", actionId)
            put("message", "已生成删除考试确认卡片，等待用户点击确认")
        }.toString()
    }

    private suspend fun resolveGradeConnection(): SchoolConnection? {
        val active = schoolAuth.observeActiveConnection().first()
        if (active != null && active.status != SchoolConnectionStatus.LOGGED_OUT) return active
        return schoolAuth.observeConnections().first()
            .firstOrNull { it.status != SchoolConnectionStatus.LOGGED_OUT }
    }

    private data class LoadedGrades(
        val records: List<GradeRecord>,
        val availableSemesters: List<String>,
    )

    private suspend fun loadCachedGrades(accountKey: String, semesterFilter: String): LoadedGrades {
        val semesters = gradeRepository.observeSemesters(accountKey).first()
            .filter { it.isNotBlank() && it != GradeRepositoryPort.ALL_SEMESTERS }
        if (semesterFilter.isNotEmpty()) {
            val direct = gradeRepository.observeRecords(accountKey, semesterFilter).first()
            if (direct.isNotEmpty()) {
                return LoadedGrades(direct, semesters)
            }
            val fromAll = gradeRepository.observeRecords(accountKey, GradeRepositoryPort.ALL_SEMESTERS).first()
                .filter { it.semester == semesterFilter }
            return LoadedGrades(fromAll, semesters)
        }
        val allPartition = gradeRepository.observeRecords(accountKey, GradeRepositoryPort.ALL_SEMESTERS).first()
        if (allPartition.isNotEmpty()) {
            return LoadedGrades(allPartition, semesters)
        }
        val merged = LinkedHashMap<String, GradeRecord>()
        for (term in semesters) {
            gradeRepository.observeRecords(accountKey, term).first().forEach { rec ->
                merged.putIfAbsent(rec.stableKey, rec)
            }
        }
        return LoadedGrades(merged.values.toList(), semesters)
    }

    private suspend fun resolveCurrentTeachingWeek(): Int? {
        val currentTable = timetableRepository.observeCurrent().first() ?: return null
        val semester = scheduleData.observeSemester(currentTable.id).first() ?: return null
        val week = CourseRules.weekOfDate(semester, LocalDate.now(clock))
        return week.takeIf { it > 0 }
    }

    private object NoopRefreshCoordinator : RefreshCoordinatorPort {
        override val state: StateFlow<RefreshState> = MutableStateFlow(RefreshState())
        override fun onForeground() = Unit
        override fun onSessionChanged() = Unit
        override suspend fun refresh(resource: RefreshResource, queryFingerprint: String): RefreshTaskState =
            RefreshTaskState(resource = resource, outcome = RefreshOutcome.IDLE)
        override fun onLocalDataChanged(resource: RefreshResource) = Unit
    }

    private object NoopAppSettingsPort : AppSettingsPort {
        override val displaySettings: Flow<DisplaySettingsBundle> = flowOf(DisplaySettingsBundle())
        override suspend fun updateDisplaySettings(bundle: DisplaySettingsBundle) = Unit
        override suspend fun updateTimetableDisplay(timetableId: Long, settings: ScheduleDisplaySettings?) = Unit
        override val reminderSettings: Flow<ReminderSettings> = flowOf(ReminderSettings())
        override suspend fun updateReminderSettings(settings: ReminderSettings) = Unit
        override val calendarSettings: Flow<CalendarSettings> = flowOf(CalendarSettings())
        override suspend fun updateCalendarSettings(settings: CalendarSettings) = Unit
        override val appPreferences: Flow<AppPreferences> = flowOf(AppPreferences())
        override suspend fun updateAppPreferences(preferences: AppPreferences) = Unit
        override suspend fun exportNamespace(): String = "default"
        override suspend fun reset() = Unit
    }

    private object NoopCalendarCoordinator : CalendarCoordinatorPort {
        override val status: StateFlow<CalendarSyncStatus> = MutableStateFlow(CalendarSyncStatus())
        override suspend fun refresh() = Unit
        override suspend fun setEnabled(enabled: Boolean) = Unit
        override suspend fun selectCalendar(calendarId: Long) = Unit
    }

    private object NoopCalendarPlatform : CalendarPlatformPort {
        override fun hasPermission(): Boolean = false
        override suspend fun calendars(): List<SystemCalendar> = emptyList()
        override suspend fun upsert(plan: CalendarEventPlan, existingEventId: Long?, calendarId: Long, ownerId: String): CalendarWriteResult =
            CalendarWriteResult.Failure("未配置")
        override suspend fun deleteOwned(eventId: Long, ownerId: String): Boolean = false
        override suspend fun eventStartMillis(eventId: Long, ownerId: String): Long? = null
    }

    private companion object {
        private const val MAX_TOOL_ROUNDS = 8
        private const val DAY_WINDOW_START_MINUTE = 8 * 60
        private const val DAY_WINDOW_END_MINUTE = 22 * 60
        private const val MIN_COMMON_FREE_MINUTES = 30
        private const val DENIED_DATA_MSG = "用户未授权发送此类数据，可在 AI 接口配置中开启"
        private val ARGS_JSON = Json { ignoreUnknownKeys = true; isLenient = true }
        private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

        private fun resolveDeepSeekFilePurpose(fileName: String): String {
            val lower = fileName.lowercase(Locale.ROOT)
            return if (lower.endsWith(".pdf") ||
                lower.endsWith(".doc") ||
                lower.endsWith(".docx") ||
                lower.endsWith(".ppt") ||
                lower.endsWith(".pptx")
            ) {
                "text_recognition"
            } else {
                "user_data"
            }
        }

        private fun computeCommonFreeWindows(
            myOccurrences: List<CourseOccurrence>,
            partnerOccurrences: List<CourseOccurrence>,
        ): List<Pair<Int, Int>> {
            val busy = (myOccurrences + partnerOccurrences)
                .mapNotNull { occ ->
                    val s = occ.startMinute ?: return@mapNotNull null
                    val e = occ.endMinute ?: return@mapNotNull null
                    val cs = s.coerceIn(DAY_WINDOW_START_MINUTE, DAY_WINDOW_END_MINUTE)
                    val ce = e.coerceIn(DAY_WINDOW_START_MINUTE, DAY_WINDOW_END_MINUTE)
                    if (ce > cs) cs to ce else null
                }
                .sortedWith(compareBy({ it.first }, { it.second }))

            if (busy.isEmpty()) {
                return listOf(DAY_WINDOW_START_MINUTE to DAY_WINDOW_END_MINUTE)
            }
            val merged = mutableListOf<Pair<Int, Int>>()
            for (interval in busy) {
                val last = merged.lastOrNull()
                if (last == null || interval.first > last.second) {
                    merged += interval
                } else {
                    merged[merged.lastIndex] = last.first to maxOf(last.second, interval.second)
                }
            }
            val result = mutableListOf<Pair<Int, Int>>()
            var cursor = DAY_WINDOW_START_MINUTE
            for ((busyStart, busyEnd) in merged) {
                if (busyStart - cursor >= MIN_COMMON_FREE_MINUTES) {
                    result += cursor to busyStart
                }
                cursor = maxOf(cursor, busyEnd)
            }
            if (DAY_WINDOW_END_MINUTE - cursor >= MIN_COMMON_FREE_MINUTES) {
                result += cursor to DAY_WINDOW_END_MINUTE
            }
            return result
        }

        private val TOOL_DEFINITIONS: List<AiToolDefinition> = listOf(
            AiToolDefinition(
                name = "get_schedule",
                description = "查询指定日期范围的真实生效课表（含临时调课与整天替换）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "start_date": {"type": "string", "description": "起始日期 yyyy-MM-dd，默认今天"},
                        "days": {"type": "integer", "description": "查询天数 1..14，默认 1"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "search_courses",
                description = "按课程名、教师或教室关键词检索当前课表的全部课程定义。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "query": {"type": "string", "description": "搜索关键词，留空返回全部课程"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "check_schedule_conflicts",
                description = "检测指定日期或教学周的课程时间冲突与相邻课程跨教学楼赶场警告。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "date": {"type": "string", "description": "检查单日日期 yyyy-MM-dd（可选）"},
                        "week": {"type": "integer", "description": "检查整周教学周（可选）"},
                        "include_transfers": {"type": "boolean", "description": "是否检测跨楼赶场，默认 true"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "get_holidays",
                description = "查询法定节假日放假安排与周末调休补课日。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "year": {"type": "integer", "description": "年份，如 2026"},
                        "month": {"type": "integer", "description": "月份 1..12（可选）"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "get_semester_summary",
                description = "汇总当前学期总课时、总节数、早八天数、最忙星期、高频教学楼与成绩均绩摘要。",
                parametersSchemaJson = """{"type": "object", "properties": {}}""",
            ),
            AiToolDefinition(
                name = "find_common_free_time",
                description = "结合已绑定的对方课表，查找指定日期两人08:00-22:00全部共同空闲时段。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "date": {"type": "string", "description": "日期 yyyy-MM-dd，默认今天"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "refresh_school_data",
                description = "主动连接教务系统刷新最新课表或成绩缓存（当用户询问是否出新成绩或最新课表时使用）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "resource": {"type": "string", "description": "timetable、grades 或 all，默认 all"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "get_grades_summary",
                description = "读取本机已缓存成绩，返回加权均分、平均绩点、总学分与各科明细。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "semester": {"type": "string", "description": "学期过滤（可选），留空表示全部学期"},
                        "include_optional": {"type": "boolean", "description": "是否纳入公选课，默认 false"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "simulate_gpa",
                description = "结合已缓存成绩精确模拟新增假想成绩后的 GPA，并计算达到目标 GPA 所需的剩余课程均绩。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "hypothetical_courses": {
                          "type": "array",
                          "description": "假想未出分或待修课程列表",
                          "items": {
                            "type": "object",
                            "properties": {
                              "name": {"type": "string"},
                              "credit": {"type": "number"},
                              "score": {"type": "number"},
                              "grade_point": {"type": "number"}
                            },
                            "required": ["credit"]
                          }
                        },
                        "target_gpa": {"type": "number", "description": "目标总绩点（可选）"},
                        "remaining_credits": {"type": "number", "description": "剩余学分数（可选）"},
                        "semester": {"type": "string"},
                        "include_optional": {"type": "boolean"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "get_credit_progress",
                description = "查询本机已修学分进度、总目标/剩余学分及各分类学分完成情况。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "category": {"type": "string", "description": "可选分类名称关键词，留空返回全部分类"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "get_upcoming_exams",
                description = "查询近期考试与自定义倒数日（四六级、报名截止、放假等），返回分类、时间、地点、座位和剩余天数。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "days_ahead": {"type": "integer", "description": "向后查看天数，默认 60"},
                        "include_past": {"type": "boolean", "description": "是否包含已结束日程，默认 false"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "find_free_classrooms",
                description = "实时查询学校空闲教室（需要已登录教务账号）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "building_keyword": {"type": "string", "description": "教学楼名称关键词，如 启智楼"},
                        "week": {"type": "integer", "description": "教学周"},
                        "day_of_week": {"type": "integer", "description": "星期 1..7"},
                        "min_consecutive": {"type": "integer", "description": "最少连续空闲节次组数 1..4"},
                        "available_now_only": {"type": "boolean", "description": "仅看当前/下一节空闲"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_add_course",
                description = "生成一条待用户确认的新增课程卡片（不会直接写入，需用户确认）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "name": {"type": "string"},
                        "teacher": {"type": "string"},
                        "classroom": {"type": "string"},
                        "day_of_week": {"type": "integer", "description": "1=周一..7=周日"},
                        "start_section": {"type": "integer"},
                        "end_section": {"type": "integer"},
                        "start_week": {"type": "integer"},
                        "end_week": {"type": "integer"},
                        "week_type": {"type": "string", "description": "EVERY / ODD / EVEN"},
                        "date": {"type": "string", "description": "单次日期课程填写 yyyy-MM-dd"},
                        "start_time": {"type": "string", "description": "HH:mm"},
                        "end_time": {"type": "string", "description": "HH:mm"},
                        "remark": {"type": "string"}
                      },
                      "required": ["name"]
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_adjust_course",
                description = "生成一条单次调课或单次停课确认卡片（不会直接写入，需用户确认）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "course_name": {"type": "string"},
                        "source_date": {"type": "string", "description": "原上课日期 yyyy-MM-dd"},
                        "action_type": {"type": "string", "description": "MOVE 或 CANCEL"},
                        "target_date": {"type": "string", "description": "目标日期 yyyy-MM-dd（MOVE时填写）"},
                        "target_start_section": {"type": "integer"},
                        "target_end_section": {"type": "integer"},
                        "target_classroom": {"type": "string"},
                        "note": {"type": "string"}
                      },
                      "required": ["course_name", "source_date", "action_type"]
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_add_exam",
                description = "生成一条新增考试或自定义倒数日的确认卡片（不会直接写入，需用户确认）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "subject": {"type": "string"},
                        "type": {"type": "string", "description": "分类，如 考试 / 证书考级 / 报名截止 / 放假 / 纪念日"},
                        "date": {"type": "string", "description": "yyyy-MM-dd"},
                        "start_time": {"type": "string", "description": "HH:mm"},
                        "end_time": {"type": "string", "description": "HH:mm"},
                        "location": {"type": "string"},
                        "seat": {"type": "string"},
                        "note": {"type": "string"}
                      },
                      "required": ["subject", "date"]
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_edit_course",
                description = "生成一条修改已有课程定义的确认卡片（需先用 search_courses 查到课程，不会直接写入）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "course_id": {"type": "integer"},
                        "course_name": {"type": "string"},
                        "new_name": {"type": "string"},
                        "teacher": {"type": "string"},
                        "classroom": {"type": "string"},
                        "day_of_week": {"type": "integer"},
                        "start_section": {"type": "integer"},
                        "end_section": {"type": "integer"},
                        "start_week": {"type": "integer"},
                        "end_week": {"type": "integer"},
                        "week_type": {"type": "string"},
                        "remark": {"type": "string"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_delete_course",
                description = "生成一条删除已有课程的确认卡片（需用户确认）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "course_id": {"type": "integer"},
                        "course_name": {"type": "string"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_edit_exam",
                description = "生成一条修改已有考试或倒数日安排的确认卡片（需先用 get_upcoming_exams 获取 id 或名称）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "exam_id": {"type": "integer"},
                        "subject": {"type": "string"},
                        "new_subject": {"type": "string"},
                        "type": {"type": "string"},
                        "date": {"type": "string"},
                        "start_time": {"type": "string"},
                        "end_time": {"type": "string"},
                        "location": {"type": "string"},
                        "seat": {"type": "string"},
                        "note": {"type": "string"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_delete_exam",
                description = "生成一条删除已有考试的确认卡片（需用户确认）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "exam_id": {"type": "integer"},
                        "subject": {"type": "string"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_set_reminder",
                description = "生成修改课前提醒设置（总开关、提前分钟数、节假日跳过、单门课开关）的确认卡片。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "enabled": {"type": "boolean", "description": "是否开启课前提醒"},
                        "lead_minutes": {"type": "integer", "description": "提前提醒分钟数，如 10、15、20"},
                        "skip_holidays": {"type": "boolean", "description": "是否在法定节假日跳过提醒"},
                        "course_name": {"type": "string", "description": "指定单门课程名（可选）"},
                        "course_enabled": {"type": "boolean", "description": "该课程是否开启提醒"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_sync_calendar",
                description = "生成开启/关闭并同步课表到手机系统日历的确认卡片。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "enabled": {"type": "boolean", "description": "是否启用自动同步到系统日历，默认 true"},
                        "force_sync": {"type": "boolean", "description": "是否立即执行一次同步，默认 true"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "list_timetables",
                description = "列出本机所有课表（含当前课表与对照课表标记）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {}
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_switch_timetable",
                description = "生成切换当前激活课表的确认卡片（可先调用 list_timetables 获取课表列表）。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "timetable_id": {"type": "integer", "description": "目标课表 ID"},
                        "timetable_name": {"type": "string", "description": "目标课表名称"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "propose_set_auto_silent",
                description = "生成修改上课自动静音/勿扰设置（模式、节假日跳过、单课程豁免）的确认卡片。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "mode": {"type": "string", "description": "OFF / VIBRATE / SILENT / DND"},
                        "skip_holidays": {"type": "boolean", "description": "是否在法定节假日跳过自动静音"},
                        "course_name": {"type": "string", "description": "指定单门课程名称（可选）"},
                        "course_exempt": {"type": "boolean", "description": "是否豁免该课程不静音"}
                      }
                    }
                """.trimIndent(),
            ),
            AiToolDefinition(
                name = "get_campus_briefing",
                description = "获取今日或本周校园简报，包含课程数、早八天数、跨教学楼提醒、户外课天气预警与临近考试作业 DDL。",
                parametersSchemaJson = """
                    {
                      "type": "object",
                      "properties": {
                        "scope": {"type": "string", "description": "today 或 week，默认 today"}
                      }
                    }
                """.trimIndent(),
            ),
        )

        private fun toolProgressLabel(name: String): String = when (name) {
            "get_schedule" -> "已查课表"
            "get_campus_briefing" -> "已生成校园简报"
            "search_courses" -> "已检索课程"
            "check_schedule_conflicts" -> "已查冲突"
            "get_holidays" -> "已查节假日"
            "get_semester_summary" -> "已汇总学期"
            "find_common_free_time" -> "已查共同空闲"
            "refresh_school_data" -> "已刷新教务"
            "get_grades_summary" -> "已查成绩"
            "simulate_gpa" -> "已计算 GPA"
            "get_credit_progress" -> "已查学分进度"
            "get_upcoming_exams" -> "已查考试"
            "find_free_classrooms" -> "已查空教室"
            "list_timetables" -> "已查课表列表"
            "propose_add_course" -> "待确认加课"
            "propose_edit_course" -> "待确认改课"
            "propose_delete_course" -> "待确认删课"
            "propose_adjust_course" -> "待确认调课"
            "propose_add_exam" -> "待确认加考试"
            "propose_edit_exam" -> "待确认改考试"
            "propose_delete_exam" -> "待确认删考试"
            "propose_set_reminder" -> "待确认提醒"
            "propose_sync_calendar" -> "待确认日历"
            "propose_switch_timetable" -> "待确认换课表"
            "propose_set_auto_silent" -> "待确认静音"
            else -> name
        }

        private fun autoSilentModeLabel(mode: AutoSilentMode): String = when (mode) {
            AutoSilentMode.OFF -> "关闭"
            AutoSilentMode.VIBRATE -> "震动"
            AutoSilentMode.SILENT -> "静音"
            AutoSilentMode.DND -> "勿扰模式"
        }

        private fun parseArgsObject(raw: String): JsonObject {
            if (raw.isBlank()) return JsonObject(emptyMap())
            return runSuspendCatching { ARGS_JSON.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                ?: JsonObject(emptyMap())
        }

        private fun JsonObject.stringArg(key: String): String =
            (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()

        private fun JsonObject.intArg(key: String): Int? =
            (this[key] as? JsonPrimitive)?.let { prim ->
                prim.intOrNull ?: if (prim.isString) prim.content.trim().toIntOrNull() else null
            }

        private fun JsonObject.doubleArg(key: String): Double? =
            (this[key] as? JsonPrimitive)?.let { prim ->
                prim.doubleOrNull ?: if (prim.isString) prim.content.trim().toDoubleOrNull() else null
            }

        private fun JsonObject.boolArg(key: String): Boolean? =
            (this[key] as? JsonPrimitive)?.let { prim ->
                prim.booleanOrNull ?: if (prim.isString) prim.content.trim().toBooleanStrictOrNull() else null
            }

        private fun jsonError(message: String): String = buildJsonObject {
            put("error", message)
        }.toString()

        private fun scoreToDefaultGradePoint(score: Double): Double =
            if (score < 60.0) 0.0 else ((score - 50.0) / 10.0).coerceIn(0.0, 5.0)

        private fun formatMinute(totalMinutes: Int): String {
            val h = (totalMinutes / 60).coerceIn(0, 23)
            val m = (totalMinutes % 60).coerceIn(0, 59)
            return String.format(Locale.ROOT, "%02d:%02d", h, m)
        }

        private fun weekdayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
            1 -> "周一"
            2 -> "周二"
            3 -> "周三"
            4 -> "周四"
            5 -> "周五"
            6 -> "周六"
            7 -> "周日"
            else -> "周$dayOfWeek"
        }

        private fun fullWeekdayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
            1 -> "星期一"
            2 -> "星期二"
            3 -> "星期三"
            4 -> "星期四"
            5 -> "星期五"
            6 -> "星期六"
            7 -> "星期日"
            else -> "星期一"
        }

        private fun round2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0

        private fun stripForbiddenBullets(text: String): String =
            text.replace('·', ' ').replace("• ", "").replace('•', ' ').trim()
    }
}
