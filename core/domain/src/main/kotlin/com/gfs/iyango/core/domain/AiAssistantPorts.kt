package com.gfs.iyango.core.domain

import com.gfs.iyango.core.model.AdjustmentType
import com.gfs.iyango.core.model.AutoSilentMode
import com.gfs.iyango.core.model.Course
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.WeekType

/** 对话消息角色。 */
enum class AiChatRole {
    USER,
    ASSISTANT,
    TOOL,
}

/** 模型发起的工具调用。 */
data class AiToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

/** 对话中附带的文件载荷（如 PDF / Word / 表格 / 纯文本）。 */
data class AiFileAttachment(
    val localName: String,
    val mimeType: String,
    val bytes: ByteArray = ByteArray(0),
    val sizeBytes: Long = 0L,
    val uploadedFileId: String = "",
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AiFileAttachment) return false
        return localName == other.localName &&
            mimeType == other.mimeType &&
            sizeBytes == other.sizeBytes &&
            uploadedFileId == other.uploadedFileId &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = localName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + sizeBytes.hashCode()
        result = 31 * result + uploadedFileId.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

/** 联网搜索或阅读链接返回的网页引用来源。 */
data class AiSourceCitation(
    val title: String,
    val url: String,
    val siteName: String = "",
)

/** 单轮或累计 Token 与服务端工具用量。 */
data class AiTokenUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val cacheHitTokens: Int = 0,
    val reasoningTokens: Int = 0,
    val searchCalls: Int = 0,
    val fetchCalls: Int = 0,
) {
    operator fun plus(other: AiTokenUsage): AiTokenUsage = AiTokenUsage(
        promptTokens = promptTokens + other.promptTokens,
        completionTokens = completionTokens + other.completionTokens,
        cacheHitTokens = cacheHitTokens + other.cacheHitTokens,
        reasoningTokens = reasoningTokens + other.reasoningTokens,
        searchCalls = searchCalls + other.searchCalls,
        fetchCalls = fetchCalls + other.fetchCalls,
    )
}

/** 单次对话请求附加控制参数。 */
data class AiTurnRequestOptions(
    val requestTitle: Boolean = false,
    val enableWebSearch: Boolean = true,
)

/** 通用对话消息（支持 Tool Calling、思维链回传、用户元信息与多模态/文件）。 */
data class AiChatMessage(
    val role: AiChatRole,
    val content: String = "",
    val toolCalls: List<AiToolCall> = emptyList(),
    val toolCallId: String = "",
    val toolName: String = "",
    val images: List<AiImagePayload> = emptyList(),
    val reasoning: String = "",
    val reasoningSignature: String = "",
    val latestReminder: String = "",
    val files: List<AiFileAttachment> = emptyList(),
)

/** 传给模型的工具声明。 */
data class AiToolDefinition(
    val name: String,
    val description: String,
    val parametersSchemaJson: String,
)

/** 单轮对话请求返回。 */
sealed interface AiChatTurnResult {
    data class Reply(
        val text: String,
        val toolCalls: List<AiToolCall> = emptyList(),
        val reasoning: String = "",
        val reasoningSignature: String = "",
        val title: String = "",
        val sources: List<AiSourceCitation> = emptyList(),
        val usage: AiTokenUsage? = null,
    ) : AiChatTurnResult

    data class Failed(
        val message: String,
    ) : AiChatTurnResult
}

/** 统一三协议 AI 对话与 Tool Calling 端口。 */
interface AiChatPort {
    suspend fun completeTurn(
        config: AiProviderConfig,
        systemPrompt: String,
        messages: List<AiChatMessage>,
        tools: List<AiToolDefinition> = emptyList(),
    ): AiChatTurnResult

    /**
     * 流式发起单轮对话；收到文本增量时回调 [onTextDelta]。
     * 未覆写流式实现时自动回退到 [completeTurn]。
     */
    suspend fun streamTurn(
        config: AiProviderConfig,
        systemPrompt: String,
        messages: List<AiChatMessage>,
        tools: List<AiToolDefinition> = emptyList(),
        onTextDelta: (String) -> Unit = {},
    ): AiChatTurnResult {
        val result = completeTurn(config, systemPrompt, messages, tools)
        if (result is AiChatTurnResult.Reply && result.text.isNotEmpty()) {
            onTextDelta(result.text)
        }
        return result
    }

    /**
     * 扩展流式对话入口：支持请求标题/搜索控制、思维链增量与服务端工具进度回调。
     */
    suspend fun streamTurn(
        config: AiProviderConfig,
        systemPrompt: String,
        messages: List<AiChatMessage>,
        tools: List<AiToolDefinition> = emptyList(),
        options: AiTurnRequestOptions = AiTurnRequestOptions(),
        onTextDelta: (String) -> Unit = {},
        onReasoningDelta: (String) -> Unit = {},
        onServerToolProgress: (String) -> Unit = {},
    ): AiChatTurnResult = streamTurn(
        config = config,
        systemPrompt = systemPrompt,
        messages = messages,
        tools = tools,
        onTextDelta = onTextDelta,
    )
}

/** 待用户确认的写入操作状态。 */
enum class AssistantActionStatus {
    PENDING,
    CONFIRMED,
    CANCELLED,
    FAILED,
    UNDONE,
}

/** 确认操作执行后的可撤销快照。 */
sealed interface AssistantUndoSnapshot {
    data class DeleteAddedCourse(
        val timetableId: Long,
        val courseId: Long,
    ) : AssistantUndoSnapshot

    data class RestoreCourse(
        val course: Course,
        val isDeletedCourse: Boolean = false,
    ) : AssistantUndoSnapshot

    data class DeleteAdjustment(
        val timetableId: Long,
        val operationGroupId: String,
    ) : AssistantUndoSnapshot

    data class DeleteAddedExam(
        val examId: Long,
    ) : AssistantUndoSnapshot

    data class RestoreExam(
        val exam: Exam,
        val expectedUpdatedAt: Long = 0L,
        val isDeletedExam: Boolean = false,
    ) : AssistantUndoSnapshot

    data class RestoreReminderSettings(
        val prevEnabled: Boolean,
        val prevLeadMinutes: Int,
        val prevSkipHolidays: Boolean,
        val courseKey: String = "",
        val prevCourseEnabled: Boolean? = null,
    ) : AssistantUndoSnapshot

    data class RestoreCalendarSettings(
        val prevEnabled: Boolean,
    ) : AssistantUndoSnapshot

    data class RestoreAutoSilent(
        val prevMode: AutoSilentMode,
        val prevSkipHolidays: Boolean,
        val courseKey: String = "",
        val prevCourseExempt: Boolean? = null,
    ) : AssistantUndoSnapshot

    data class RestoreTimetable(
        val prevTimetableId: Long,
        val prevTimetableName: String = "",
    ) : AssistantUndoSnapshot
}

/** 待用户二次确认的本地数据库写入载荷。 */
sealed interface AssistantWritePayload {
    data class AddCourse(
        val name: String,
        val teacher: String = "",
        val classroom: String = "",
        val dayOfWeek: Int = 1,
        val startSection: Int = 1,
        val endSection: Int = 1,
        val startWeek: Int = 1,
        val endWeek: Int = 16,
        val weekType: WeekType = WeekType.EVERY,
        val timeMode: Int = 0,
        val startTime: String = "",
        val endTime: String = "",
        val date: String = "",
        val remark: String = "",
    ) : AssistantWritePayload

    data class EditCourse(
        val courseId: Long,
        val timetableId: Long,
        val name: String,
        val teacher: String = "",
        val classroom: String = "",
        val dayOfWeek: Int = 1,
        val startSection: Int = 1,
        val endSection: Int = 1,
        val startWeek: Int = 1,
        val endWeek: Int = 16,
        val weekType: WeekType = WeekType.EVERY,
        val remark: String = "",
    ) : AssistantWritePayload

    data class DeleteCourse(
        val courseId: Long,
        val timetableId: Long,
        val courseName: String,
    ) : AssistantWritePayload

    data class AdjustCourse(
        val timetableId: Long,
        val sourceCourseId: Long,
        val courseName: String,
        val sourceDate: String,
        val type: AdjustmentType,
        val targetDate: String = "",
        val targetStartSection: Int = 0,
        val targetEndSection: Int = 0,
        val targetClassroom: String = "",
        val note: String = "",
    ) : AssistantWritePayload

    data class AddExam(
        val subject: String,
        val date: String,
        val startTime: String = "",
        val endTime: String = "",
        val location: String = "",
        val seat: String = "",
        val note: String = "",
        val type: String = "",
    ) : AssistantWritePayload

    data class EditExam(
        val examId: Long,
        val subject: String,
        val date: String,
        val startTime: String = "",
        val endTime: String = "",
        val location: String = "",
        val seat: String = "",
        val note: String = "",
        val type: String = "",
    ) : AssistantWritePayload

    data class DeleteExam(
        val examId: Long,
        val subject: String,
    ) : AssistantWritePayload

    data class SetReminder(
        val enabled: Boolean? = null,
        val leadMinutes: Int? = null,
        val courseKey: String = "",
        val courseName: String = "",
        val courseEnabled: Boolean? = null,
        val skipHolidays: Boolean? = null,
    ) : AssistantWritePayload

    data class SyncCalendar(
        val enabled: Boolean = true,
        val forceSync: Boolean = true,
    ) : AssistantWritePayload

    data class SetAutoSilent(
        val mode: AutoSilentMode? = null,
        val skipHolidays: Boolean? = null,
        val courseKey: String = "",
        val courseName: String = "",
        val courseExempt: Boolean? = null,
    ) : AssistantWritePayload

    data class SwitchTimetable(
        val timetableId: Long,
        val timetableName: String,
    ) : AssistantWritePayload
}

/** 单条待确认写入操作卡片。 */
data class AssistantPendingAction(
    val id: String,
    val title: String,
    val summaryLines: List<String>,
    val payload: AssistantWritePayload,
    val status: AssistantActionStatus = AssistantActionStatus.PENDING,
    val resultMessage: String = "",
    val undoSnapshot: AssistantUndoSnapshot? = null,
)

/** 一次工具执行摘要（供聊天界面折叠/标签展示）。 */
data class AssistantToolTrace(
    val toolName: String,
    val label: String,
    val success: Boolean,
)

/** 执行待确认操作并返回可撤销快照。 */
data class AssistantActionExecutionResult(
    val message: String,
    val undoSnapshot: AssistantUndoSnapshot? = null,
)

/** AI 助理完成一轮用户对话后的输出。 */
data class AssistantTurnOutput(
    val replyText: String,
    val toolTraces: List<AssistantToolTrace> = emptyList(),
    val pendingActions: List<AssistantPendingAction> = emptyList(),
    val errorMessage: String? = null,
    val reasoning: String = "",
    val reasoningSignature: String = "",
    val generatedTitle: String = "",
    val sources: List<AiSourceCitation> = emptyList(),
    val usage: AiTokenUsage? = null,
    val hitToolRoundLimit: Boolean = false,
)

/** 校园本地工具调用 AI 助理端口。 */
interface CampusAiAssistantPort {
    suspend fun sendMessage(
        config: AiProviderConfig,
        history: List<AiChatMessage>,
        userText: String,
        onToolProgress: (String) -> Unit = {},
    ): AssistantTurnOutput

    /**
     * 支持附带多模态图片与流式文本输出的助理对话入口。
     * 未覆写时自动回退至 [sendMessage]。
     */
    suspend fun sendMessageStream(
        config: AiProviderConfig,
        history: List<AiChatMessage>,
        userText: String,
        images: List<AiImagePayload> = emptyList(),
        onToolProgress: (String) -> Unit = {},
        onTextDelta: (String) -> Unit = {},
    ): AssistantTurnOutput {
        val output = sendMessage(config, history, userText, onToolProgress)
        if (output.replyText.isNotEmpty()) {
            onTextDelta(output.replyText)
        }
        return output
    }

    /**
     * 扩展流式助理入口：支持文件附件、会话首轮标题请求、思考增量回调与按档案用量记账。
     */
    suspend fun sendMessageStreamEx(
        config: AiProviderConfig,
        profileId: String = "",
        history: List<AiChatMessage>,
        userText: String,
        images: List<AiImagePayload> = emptyList(),
        files: List<AiFileAttachment> = emptyList(),
        requestTitle: Boolean = false,
        onToolProgress: (String) -> Unit = {},
        onTextDelta: (String) -> Unit = {},
        onReasoningDelta: (String) -> Unit = {},
    ): AssistantTurnOutput = sendMessageStream(
        config = config,
        history = history,
        userText = userText,
        images = images,
        onToolProgress = onToolProgress,
        onTextDelta = onTextDelta,
    )

    suspend fun executePendingAction(action: AssistantPendingAction): Result<String>

    suspend fun executePendingActionWithUndo(action: AssistantPendingAction): Result<AssistantActionExecutionResult> =
        executePendingAction(action).map { AssistantActionExecutionResult(message = it) }

    suspend fun undoPendingAction(action: AssistantPendingAction): Result<String> =
        Result.failure(UnsupportedOperationException("当前操作不支持撤销"))
}
