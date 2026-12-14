package com.gfs.iyango.feature.main.ai

import com.gfs.iyango.core.domain.runSuspendCatching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gfs.iyango.core.domain.AiAssistantShareBus
import com.gfs.iyango.core.domain.AiAssistantSharePayload
import com.gfs.iyango.core.domain.AiChatHistoryPort
import com.gfs.iyango.core.domain.AiChatMarkdownExporter
import com.gfs.iyango.core.domain.AiChatMessage
import com.gfs.iyango.core.domain.AiChatRole
import com.gfs.iyango.core.domain.AiChatSessionSummary
import com.gfs.iyango.core.domain.AiConfigStorePort
import com.gfs.iyango.core.domain.AiFileAttachment
import com.gfs.iyango.core.domain.AiImagePayload
import com.gfs.iyango.core.domain.AiProviderCapabilities
import com.gfs.iyango.core.domain.AiProviderConfig
import com.gfs.iyango.core.domain.AiProviderProfile
import com.gfs.iyango.core.domain.AiSourceCitation
import com.gfs.iyango.core.domain.AiSpeechEndpointUnsupportedException
import com.gfs.iyango.core.domain.AiVoiceNetworkPort
import com.gfs.iyango.core.domain.AppSettingsPort
import com.gfs.iyango.core.domain.AssistantActionStatus
import com.gfs.iyango.core.domain.AssistantPendingAction
import com.gfs.iyango.core.domain.AssistantToolTrace
import com.gfs.iyango.core.domain.CampusAiAssistantPort
import com.gfs.iyango.core.domain.CreditGradeSourceSnapshot
import com.gfs.iyango.core.domain.ExamRepositoryPort
import com.gfs.iyango.core.domain.GradeRepositoryPort
import com.gfs.iyango.core.domain.InMemoryAiChatHistoryPort
import com.gfs.iyango.core.domain.NoopAiVoiceNetworkPort
import com.gfs.iyango.core.domain.NoopVoicePlatformPort
import com.gfs.iyango.core.domain.PersistedAiChatMessage
import com.gfs.iyango.core.domain.SchoolAuthPort
import com.gfs.iyango.core.domain.VoiceAsrEngine
import com.gfs.iyango.core.domain.VoiceEngineSelector
import com.gfs.iyango.core.domain.VoicePlatformPort
import com.gfs.iyango.core.domain.VoiceTtsEngine
import com.gfs.iyango.core.model.AiCampusProfile
import com.gfs.iyango.core.model.AiCustomShortcut
import com.gfs.iyango.core.model.AppPreferences
import com.gfs.iyango.core.model.CalendarSettings
import com.gfs.iyango.core.model.DisplaySettingsBundle
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.core.model.ExamStatus
import com.gfs.iyango.core.model.GradeRecord
import com.gfs.iyango.core.model.GradeSnapshot
import com.gfs.iyango.core.model.ReminderSettings
import com.gfs.iyango.core.model.ScheduleDisplaySettings
import com.gfs.iyango.core.model.SchoolConnection
import com.gfs.iyango.core.model.SchoolConnectionStatus
import com.gfs.iyango.core.model.SchoolLoginResult
import com.gfs.iyango.core.model.SchoolProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AssistantChatItem(
    val id: String,
    val role: AiChatRole,
    val text: String,
    val toolTraces: List<AssistantToolTrace> = emptyList(),
    val pendingActions: List<AssistantPendingAction> = emptyList(),
    val isError: Boolean = false,
    val imageCount: Int = 0,
    val reasoning: String = "",
    val reasoningSignature: String = "",
    val sources: List<AiSourceCitation> = emptyList(),
    val latestReminder: String = "",
    val fileNames: List<String> = emptyList(),
)

enum class VoiceChatState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
}

/**
 * 校园 AI 助理 ViewModel（多会话持久化、SSE 流式思考/正文、通用语音输入与朗读、多模态识图/文件与撤销）。
 */
@HiltViewModel
class AiAssistantViewModel @Inject constructor(
    private val aiConfigStore: AiConfigStorePort,
    private val assistant: CampusAiAssistantPort,
    private val chatHistory: AiChatHistoryPort,
    private val voiceNetwork: AiVoiceNetworkPort,
    private val voicePlatform: VoicePlatformPort,
    private val examRepository: ExamRepositoryPort,
    private val gradeRepository: GradeRepositoryPort,
    private val schoolAuth: SchoolAuthPort,
    private val clock: Clock,
    private val appSettings: AppSettingsPort,
) : ViewModel() {

    internal constructor(
        aiConfigStore: AiConfigStorePort,
        assistant: CampusAiAssistantPort,
        chatHistory: AiChatHistoryPort = InMemoryAiChatHistoryPort(),
    ) : this(
        aiConfigStore = aiConfigStore,
        assistant = assistant,
        chatHistory = chatHistory,
        voiceNetwork = NoopAiVoiceNetworkPort,
        voicePlatform = NoopVoicePlatformPort,
        examRepository = NoopExamRepository,
        gradeRepository = NoopGradeRepository,
        schoolAuth = NoopSchoolAuth,
        clock = Clock.systemDefaultZone(),
        appSettings = NoopAppSettingsPort,
    )

    internal constructor(
        aiConfigStore: AiConfigStorePort,
        assistant: CampusAiAssistantPort,
        chatHistory: AiChatHistoryPort,
        voiceNetwork: AiVoiceNetworkPort,
        voicePlatform: VoicePlatformPort,
        examRepository: ExamRepositoryPort,
        gradeRepository: GradeRepositoryPort,
        schoolAuth: SchoolAuthPort,
        clock: Clock,
    ) : this(
        aiConfigStore = aiConfigStore,
        assistant = assistant,
        chatHistory = chatHistory,
        voiceNetwork = voiceNetwork,
        voicePlatform = voicePlatform,
        examRepository = examRepository,
        gradeRepository = gradeRepository,
        schoolAuth = schoolAuth,
        clock = clock,
        appSettings = NoopAppSettingsPort,
    )

    val config = MutableStateFlow(AiProviderConfig())
    val profiles = MutableStateFlow<List<AiProviderProfile>>(listOf(AiProviderProfile()))
    val activeProfileId = MutableStateFlow(AiProviderProfile.DEFAULT_ID)
    val sessions = MutableStateFlow<List<AiChatSessionSummary>>(emptyList())
    val activeSessionId = MutableStateFlow<String?>(null)

    val messages = MutableStateFlow<List<AssistantChatItem>>(emptyList())
    val inputText = MutableStateFlow("")
    val attachedImages = MutableStateFlow<List<AiImagePayload>>(emptyList())
    val attachedFiles = MutableStateFlow<List<AiFileAttachment>>(emptyList())
    val sending = MutableStateFlow(false)
    val streamingText = MutableStateFlow("")
    val streamingReasoning = MutableStateFlow("")
    val progressLabel = MutableStateFlow("")
    val error = MutableStateFlow<String?>(null)
    val starterPrompts = MutableStateFlow(DEFAULT_STARTER_PROMPTS)

    val asrEngine = MutableStateFlow(VoiceAsrEngine.NONE)
    val ttsEngine = MutableStateFlow(VoiceTtsEngine.NONE)
    val voiceRecording = MutableStateFlow(false)
    val voiceRecordingSeconds = MutableStateFlow(0)
    val voiceRecognizing = MutableStateFlow(false)
    val speakingMessageId = MutableStateFlow<String?>(null)
    val permissionSettingsPrompt = MutableStateFlow(false)

    val voiceChatActive = MutableStateFlow(false)
    val voiceChatState = MutableStateFlow(VoiceChatState.IDLE)
    val voiceChatSubtitle = MutableStateFlow("")

    val editingMessage = MutableStateFlow<AssistantChatItem?>(null)

    val campusProfile = MutableStateFlow(AiCampusProfile())
    val customShortcuts = MutableStateFlow<List<AiCustomShortcut>>(emptyList())
    val voiceSpeechRate = MutableStateFlow(1.0f)
    val voiceAutoStopOnSilence = MutableStateFlow(true)
    val sessionSearchQuery = MutableStateFlow("")
    val filteredSessions = MutableStateFlow<List<AiChatSessionSummary>>(emptyList())

    private var sendJob: Job? = null
    @Volatile private var sendGeneration = 0L
    private var sessionObserverJob: Job? = null
    private var recordingTickerJob: Job? = null
    private var speakingJob: Job? = null
    private var voiceJob: Job? = null

    private val openAiAsrFailedProfiles = mutableSetOf<String>()
    private val openAiTtsFailedProfiles = mutableSetOf<String>()
    // 仅保留最近 2 个会话的原图字节，避免多轮图片对话把内存顶满。
    private val lastUserImagesBySession =
        object : LinkedHashMap<String, Pair<String, List<AiImagePayload>>>(4, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, Pair<String, List<AiImagePayload>>>?,
            ): Boolean = size > MAX_CACHED_IMAGE_SESSIONS
        }

    init {
        reloadConfig()
        observeSessionList()
        observeFilteredSessions()
        observeAppPreferences()
        refreshStarterPrompts()
        observeShareBus()
    }

    fun reloadConfig() {
        viewModelScope.launch {
            runSuspendCatching { aiConfigStore.loadProfiles() }
                .onSuccess { snapshot ->
                    profiles.value = snapshot.profiles
                    activeProfileId.value = snapshot.activeProfileId
                    config.value = snapshot.activeProfile.config
                    refreshVoiceEngines()
                }
                .onFailure {
                    runSuspendCatching { aiConfigStore.load() }.onSuccess { loaded ->
                        config.value = loaded
                        refreshVoiceEngines()
                    }
                }
        }
    }

    fun selectProfile(profileId: String) {
        viewModelScope.launch {
            runSuspendCatching {
                val selected = aiConfigStore.selectProfile(profileId)
                val snapshot = aiConfigStore.loadProfiles()
                selected to snapshot
            }.onSuccess { (selected, snapshot) ->
                profiles.value = snapshot.profiles
                activeProfileId.value = snapshot.activeProfileId
                config.value = selected
                refreshVoiceEngines()
            }.onFailure {
                error.value = it.message ?: "切换 AI 档案失败"
            }
        }
    }

    fun toggleThinkingMode() {
        val current = config.value
        if (!AiProviderCapabilities.from(current).supportsThinking) return
        val updated = current.copy(thinkingEnabled = !current.thinkingEnabled)
        persistActiveConfigUpdate(updated)
    }

    fun toggleWebSearch() {
        val current = config.value
        if (!AiProviderCapabilities.from(current).supportsWebSearch) return
        val updated = current.copy(webSearchEnabled = !current.webSearchEnabled)
        persistActiveConfigUpdate(updated)
    }

    private fun persistActiveConfigUpdate(updated: AiProviderConfig) {
        config.value = updated
        val activeId = activeProfileId.value
        val activeProfile = profiles.value.firstOrNull { it.id == activeId }
            ?: AiProviderProfile(id = activeId, config = updated)
        val nextProfile = activeProfile.copy(config = updated)
        viewModelScope.launch {
            runSuspendCatching { aiConfigStore.saveProfile(nextProfile, activate = true) }
                .onSuccess { snapshot ->
                    profiles.value = snapshot.profiles
                    activeProfileId.value = snapshot.activeProfileId
                    config.value = snapshot.activeProfile.config
                    refreshVoiceEngines()
                }
                .onFailure {
                    error.value = it.message ?: "保存开关状态失败"
                }
        }
    }

    fun appendDrop(payload: AiAssistantSharePayload) {
        if (attachedImages.value.size + payload.images.size > MAX_ATTACHED_IMAGES) {
            error.value = "最多添加 $MAX_ATTACHED_IMAGES 张图片"
            return
        }
        if (payload.text.isNotBlank()) {
            val draft = inputText.value
            inputText.value = if (draft.isEmpty() || draft.endsWith('\n')) draft + payload.text
            else "$draft\n${payload.text}"
        }
        addImages(payload.images)
    }

    fun addImages(items: List<AiImagePayload>, skippedCount: Int = 0) {
        if (items.isNotEmpty()) {
            attachedImages.value = (attachedImages.value + items).take(MAX_ATTACHED_IMAGES)
        }
        if (skippedCount > 0) {
            error.value = "部分图片超出大小或格式不支持，已跳过 $skippedCount 张"
        }
    }

    fun removeImage(index: Int) {
        val current = attachedImages.value
        if (index in current.indices) {
            attachedImages.value = current.toMutableList().apply { removeAt(index) }
        }
    }

    fun addFiles(items: List<AiFileAttachment>, skippedCount: Int = 0) {
        if (items.isNotEmpty()) {
            attachedFiles.value = (attachedFiles.value + items).take(MAX_ATTACHED_FILES)
        }
        if (skippedCount > 0) {
            error.value = "部分文件超出 20 MB 或格式不支持，已跳过 $skippedCount 个"
        }
    }

    fun removeFile(index: Int) {
        val current = attachedFiles.value
        if (index in current.indices) {
            attachedFiles.value = current.toMutableList().apply { removeAt(index) }
        }
    }

    fun createNewSession() {
        cancelSending()
        stopVoicePlaybackAndRecording()
        viewModelScope.launch {
            val created = chatHistory.createSession("新对话")
            switchToSession(created.id)
        }
    }

    fun switchToSession(sessionId: String, cancelOngoing: Boolean = true) {
        if (activeSessionId.value == sessionId && sessionObserverJob != null) return
        if (cancelOngoing) {
            cancelSending()
            stopSpeaking()
        }
        activeSessionId.value = sessionId
        sessionObserverJob?.cancel()
        sessionObserverJob = viewModelScope.launch {
            chatHistory.observeMessages(sessionId).collectLatest { persisted ->
                messages.value = persisted.map { msg -> msg.toChatItem() }
            }
        }
    }

    fun deleteSession(sessionId: String) {
        lastUserImagesBySession.remove(sessionId)
        viewModelScope.launch {
            chatHistory.deleteSession(sessionId)
            if (activeSessionId.value == sessionId) {
                sessionObserverJob?.cancel()
                sessionObserverJob = null
                activeSessionId.value = null
                messages.value = emptyList()
            }
        }
    }

    fun setSessionSearchQuery(query: String) {
        sessionSearchQuery.value = query
    }

    fun renameSession(sessionId: String, newTitle: String) {
        val clean = newTitle.trim().take(40)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            chatHistory.renameSession(sessionId, clean)
        }
    }

    fun exportCurrentSessionMarkdown(): Pair<String, String>? {
        val currentMessages = messages.value
        if (currentMessages.isEmpty()) return null
        val sid = activeSessionId.value.orEmpty()
        val title = sessions.value.firstOrNull { it.id == sid }?.title.orEmpty().ifBlank { "AI 对话记录" }
        val persisted = currentMessages.mapIndexed { idx, item ->
            PersistedAiChatMessage(
                id = item.id,
                sessionId = sid,
                role = item.role,
                text = item.text,
                sources = item.sources,
                createdAt = idx.toLong(),
            )
        }
        val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "-").ifBlank { "ai-chat" } + ".md"
        return safeName to AiChatMarkdownExporter.formatSessionMarkdown(title, persisted)
    }

    fun saveCampusProfile(profile: AiCampusProfile) {
        val sanitized = profile.sanitized()
        campusProfile.value = sanitized
        viewModelScope.launch {
            appSettings.transformAppPreferences { current ->
                current.copy(aiCampusProfile = sanitized).sanitized()
            }
        }
    }

    fun clearCampusProfile() {
        saveCampusProfile(AiCampusProfile())
    }

    fun saveCustomShortcut(shortcut: AiCustomShortcut) {
        val cleanId = shortcut.id.trim().ifEmpty { UUID.randomUUID().toString() }
        val nextItem = shortcut.copy(id = cleanId).sanitized()
        if (nextItem.label.isEmpty() || nextItem.prompt.isEmpty()) return
        viewModelScope.launch {
            appSettings.transformAppPreferences { current ->
                val existing = current.aiCustomShortcuts.toMutableList()
                val idx = existing.indexOfFirst { it.id == cleanId }
                if (idx >= 0) existing[idx] = nextItem else existing += nextItem
                current.copy(aiCustomShortcuts = existing).sanitized()
            }
        }
    }

    fun deleteCustomShortcut(id: String) {
        viewModelScope.launch {
            appSettings.transformAppPreferences { current ->
                current.copy(
                    aiCustomShortcuts = current.aiCustomShortcuts.filterNot { it.id == id },
                ).sanitized()
            }
        }
    }

    fun setVoiceSpeechRate(rate: Float) {
        val normalized = when {
            kotlin.math.abs(rate - 1.25f) < 0.05f -> 1.25f
            kotlin.math.abs(rate - 1.5f) < 0.05f -> 1.5f
            else -> 1.0f
        }
        voiceSpeechRate.value = normalized
        viewModelScope.launch {
            appSettings.transformAppPreferences { current ->
                current.copy(aiVoiceSpeechRate = normalized).sanitized()
            }
        }
    }

    fun setVoiceAutoStopOnSilence(enabled: Boolean) {
        voiceAutoStopOnSilence.value = enabled
        viewModelScope.launch {
            appSettings.transformAppPreferences { current ->
                current.copy(aiVoiceAutoStopOnSilence = enabled).sanitized()
            }
        }
    }

    fun send(textOverride: String? = null) {
        if (sending.value) return
        val imagesToSend = if (textOverride == null) attachedImages.value else emptyList()
        val filesToSend = if (textOverride == null) attachedFiles.value else emptyList()
        val rawContent = (textOverride ?: inputText.value).trim()
        val content = rawContent.ifEmpty {
            when {
                imagesToSend.isNotEmpty() -> "请识别图片内容并协助处理。"
                filesToSend.isNotEmpty() -> "请解析附件文档内容并协助处理。"
                else -> ""
            }
        }
        if (content.isEmpty() && imagesToSend.isEmpty() && filesToSend.isEmpty()) return

        val currentConfig = config.value
        if (!currentConfig.isConfigured) {
            error.value = "请先配置 AI 接口"
            return
        }

        val currentSessionSnapshot = activeSessionId.value
        val priorHistory = buildHistoryForModel(messages.value, currentSessionSnapshot)
        val shouldRequestTitle = messages.value.none { !it.isError }
        val userItemId = UUID.randomUUID().toString()
        val userItem = AssistantChatItem(
            id = userItemId,
            role = AiChatRole.USER,
            text = content,
            imageCount = imagesToSend.size,
            fileNames = filesToSend.map { it.localName },
        )
        appendMessageDedup(userItem)
        if (textOverride == null) {
            inputText.value = ""
            attachedImages.value = emptyList()
            attachedFiles.value = emptyList()
        }

        val generation = ++sendGeneration
        sendJob?.cancel()
        sendJob = viewModelScope.launch {
            sending.value = true
            streamingText.value = ""
            streamingReasoning.value = ""
            progressLabel.value = "思考中"
            error.value = null
            var targetSessionId: String? = null
            val streamBufferLock = Any()
            val streamedText = StringBuilder()
            val streamedReasoning = StringBuilder()
            var textDirty = false
            var reasoningDirty = false
            val streamFlushJob = launch flush@{
                while (isActive) {
                    delay(70L)
                    synchronized(streamBufferLock) {
                        if (generation != sendGeneration) return@flush
                        if (textDirty) {
                            streamingText.value = streamedText.toString()
                            textDirty = false
                        }
                        if (reasoningDirty) {
                            streamingReasoning.value = streamedReasoning.toString()
                            reasoningDirty = false
                        }
                    }
                }
            }
            try {
                targetSessionId = ensureSessionForPrompt(content)
                if (imagesToSend.isNotEmpty()) {
                    lastUserImagesBySession[targetSessionId] = userItemId to imagesToSend
                }
                val now = System.currentTimeMillis()
                chatHistory.appendMessage(
                    PersistedAiChatMessage(
                        id = userItemId,
                        sessionId = targetSessionId,
                        role = AiChatRole.USER,
                        text = content,
                        imageCount = imagesToSend.size,
                        createdAt = now,
                    ),
                )

                val output = assistant.sendMessageStreamEx(
                    config = currentConfig,
                    profileId = activeProfileId.value,
                    history = priorHistory,
                    userText = content,
                    images = imagesToSend,
                    files = filesToSend,
                    requestTitle = shouldRequestTitle,
                    onToolProgress = { label ->
                        synchronized(streamBufferLock) {
                            if (generation != sendGeneration) return@synchronized
                            streamedText.setLength(0)
                            textDirty = false
                            streamingText.value = ""
                            progressLabel.value = label
                        }
                    },
                    onTextDelta = { delta ->
                        synchronized(streamBufferLock) {
                            streamedText.append(delta)
                            textDirty = true
                        }
                    },
                    onReasoningDelta = { delta ->
                        synchronized(streamBufferLock) {
                            streamedReasoning.append(delta)
                            reasoningDirty = true
                        }
                    },
                )

                if (output.generatedTitle.isNotBlank()) {
                    chatHistory.renameSession(targetSessionId, output.generatedTitle)
                }

                val assistantItem = if (output.errorMessage != null) {
                    AssistantChatItem(
                        id = UUID.randomUUID().toString(),
                        role = AiChatRole.ASSISTANT,
                        text = output.errorMessage.orEmpty(),
                        toolTraces = output.toolTraces,
                        pendingActions = output.pendingActions,
                        isError = true,
                        reasoning = output.reasoning,
                        reasoningSignature = output.reasoningSignature,
                        sources = output.sources,
                    )
                } else {
                    AssistantChatItem(
                        id = UUID.randomUUID().toString(),
                        role = AiChatRole.ASSISTANT,
                        text = output.replyText.ifBlank { "已完成操作" },
                        toolTraces = output.toolTraces,
                        pendingActions = output.pendingActions,
                        reasoning = output.reasoning,
                        reasoningSignature = output.reasoningSignature,
                        sources = output.sources,
                    )
                }
                appendMessageDedup(assistantItem)
                chatHistory.appendMessage(
                    PersistedAiChatMessage(
                        id = assistantItem.id,
                        sessionId = targetSessionId,
                        role = AiChatRole.ASSISTANT,
                        text = assistantItem.text,
                        toolTraces = assistantItem.toolTraces,
                        pendingActions = assistantItem.pendingActions,
                        isError = assistantItem.isError,
                        createdAt = System.currentTimeMillis(),
                        reasoning = assistantItem.reasoning,
                        reasoningSignature = assistantItem.reasoningSignature,
                        sources = assistantItem.sources,
                    ),
                )
            } catch (_: CancellationException) {
                // User cancelled active turn.
            } catch (failure: Exception) {
                val errItem = AssistantChatItem(
                    id = UUID.randomUUID().toString(),
                    role = AiChatRole.ASSISTANT,
                    text = failure.message ?: "请求失败",
                    isError = true,
                )
                appendMessageDedup(errItem)
                targetSessionId?.let { sid ->
                    runSuspendCatching {
                        chatHistory.appendMessage(
                            PersistedAiChatMessage(
                                id = errItem.id,
                                sessionId = sid,
                                role = AiChatRole.ASSISTANT,
                                text = errItem.text,
                                isError = true,
                                createdAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
            } finally {
                streamFlushJob.cancel()
                if (generation == sendGeneration) clearStreamingState()
            }
        }
    }

    fun cancelSending() {
        sendGeneration++
        sendJob?.cancel()
        sendJob = null
        clearStreamingState()
    }

    private fun clearStreamingState() {
        sending.value = false
        streamingText.value = ""
        streamingReasoning.value = ""
        progressLabel.value = ""
    }

    fun confirmAction(messageId: String, actionId: String) {
        val targetAction = messages.value
            .firstOrNull { it.id == messageId }
            ?.pendingActions
            ?.firstOrNull { it.id == actionId }
            ?: return
        if (targetAction.status != AssistantActionStatus.PENDING) return
        viewModelScope.launch {
            executeSingleAction(messageId, targetAction)
        }
    }

    fun confirmAllActions(messageId: String) {
        val pending = messages.value
            .firstOrNull { it.id == messageId }
            ?.pendingActions
            ?.filter { it.status == AssistantActionStatus.PENDING }
            .orEmpty()
        if (pending.isEmpty()) return
        viewModelScope.launch {
            pending.forEach { action ->
                executeSingleAction(messageId, action)
            }
        }
    }

    private suspend fun executeSingleAction(
        messageId: String,
        targetAction: AssistantPendingAction,
    ) {
        val result = assistant.executePendingActionWithUndo(targetAction)
        if (result.isSuccess) {
            val exec = result.getOrThrow()
            updateActionState(messageId, targetAction.id) { current ->
                current.copy(
                    status = AssistantActionStatus.CONFIRMED,
                    resultMessage = exec.message,
                    undoSnapshot = exec.undoSnapshot,
                )
            }
            chatHistory.updateAction(
                messageId = messageId,
                actionId = targetAction.id,
                status = AssistantActionStatus.CONFIRMED,
                resultMessage = exec.message,
                undoSnapshot = exec.undoSnapshot,
            )
        } else {
            val errMsg = result.exceptionOrNull()?.message ?: "执行失败"
            updateActionState(messageId, targetAction.id) { current ->
                current.copy(status = AssistantActionStatus.FAILED, resultMessage = errMsg)
            }
            chatHistory.updateAction(
                messageId = messageId,
                actionId = targetAction.id,
                status = AssistantActionStatus.FAILED,
                resultMessage = errMsg,
                undoSnapshot = null,
            )
        }
    }

    fun undoAction(messageId: String, actionId: String) {
        val targetAction = messages.value
            .firstOrNull { it.id == messageId }
            ?.pendingActions
            ?.firstOrNull { it.id == actionId }
            ?: return
        if (targetAction.status != AssistantActionStatus.CONFIRMED || targetAction.undoSnapshot == null) return

        viewModelScope.launch {
            val res = assistant.undoPendingAction(targetAction)
            res.onSuccess { undoMsg ->
                updateActionState(messageId, actionId) { current ->
                    current.copy(
                        status = AssistantActionStatus.UNDONE,
                        resultMessage = undoMsg,
                        undoSnapshot = null,
                    )
                }
                chatHistory.updateAction(
                    messageId = messageId,
                    actionId = actionId,
                    status = AssistantActionStatus.UNDONE,
                    resultMessage = undoMsg,
                    undoSnapshot = null,
                )
            }.onFailure { err ->
                error.value = err.message ?: "撤销失败"
            }
        }
    }

    fun cancelAction(messageId: String, actionId: String) {
        updateActionState(messageId, actionId) { current ->
            if (current.status != AssistantActionStatus.PENDING) current
            else current.copy(status = AssistantActionStatus.CANCELLED, resultMessage = "已取消")
        }
        viewModelScope.launch {
            chatHistory.updateActionStatus(
                messageId = messageId,
                actionId = actionId,
                status = AssistantActionStatus.CANCELLED,
                resultMessage = "已取消",
            )
        }
    }

    fun startEditMessage(item: AssistantChatItem) {
        if (item.role != AiChatRole.USER || sending.value) return
        editingMessage.value = item
    }

    fun dismissEditMessage() {
        editingMessage.value = null
    }

    fun editAndResend(messageId: String, newText: String) {
        val clean = newText.trim()
        editingMessage.value = null
        if (clean.isEmpty() || sending.value) return
        val idx = messages.value.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val sessionId = activeSessionId.value
        messages.value = messages.value.take(idx)
        viewModelScope.launch {
            if (sessionId != null) {
                chatHistory.deleteMessagesFrom(sessionId, messageId)
            }
            send(clean)
        }
    }

    fun regenerateLastReply(assistantMessageId: String) {
        if (sending.value) return
        val currentList = messages.value
        val idx = currentList.indexOfFirst { it.id == assistantMessageId }
        if (idx <= 0 || currentList[idx].role != AiChatRole.ASSISTANT) return
        val userIdx = currentList.take(idx).indexOfLast { it.role == AiChatRole.USER }
        if (userIdx < 0) return
        val prevUser = currentList[userIdx]
        val sessionId = activeSessionId.value
        messages.value = currentList.take(userIdx)
        viewModelScope.launch {
            if (sessionId != null) {
                chatHistory.deleteMessagesFrom(sessionId, prevUser.id)
            }
            send(prevUser.text)
        }
    }

    // --- 通用语音输入与朗读 ---

    fun hasRecordPermission(): Boolean = voicePlatform.hasRecordAudioPermission()

    fun openPermissionSettings() {
        permissionSettingsPrompt.value = false
        voicePlatform.openAppSettings()
    }

    fun showPermissionDeniedPrompt() {
        permissionSettingsPrompt.value = true
    }

    fun dismissPermissionDeniedPrompt() {
        permissionSettingsPrompt.value = false
    }

    fun startVoiceInput() {
        if (sending.value || voiceRecording.value || voiceRecognizing.value) return
        refreshVoiceEngines()
        val engine = asrEngine.value
        if (engine == VoiceAsrEngine.NONE) return
        if (!voicePlatform.hasRecordAudioPermission()) {
            error.value = "请先授予麦克风权限"
            return
        }
        stopSpeaking()

        if (engine == VoiceAsrEngine.SYSTEM) {
            voiceJob?.cancel()
            voiceJob = viewModelScope.launch {
                voiceRecording.value = true
                voiceRecordingSeconds.value = 0
                startRecordingTicker()
                val res = voicePlatform.recognizeWithSystem()
                recordingTickerJob?.cancel()
                voiceRecording.value = false
                voiceRecordingSeconds.value = 0
                res.onSuccess { text ->
                    send(text)
                }.onFailure { err ->
                    if (err !is CancellationException) {
                        error.value = err.message ?: "系统语音识别失败"
                    }
                }
            }
            return
        }

        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            val started = voicePlatform.startRecording(
                onMaxDurationReached = {
                    viewModelScope.launch { finishVoiceInputAndSend() }
                },
                autoStopOnSilence = voiceAutoStopOnSilence.value,
                onSilenceAutoStop = {
                    viewModelScope.launch { finishVoiceInputAndSend() }
                },
            )
            started.onSuccess {
                voiceRecording.value = true
                voiceRecordingSeconds.value = 0
                startRecordingTicker()
            }.onFailure { err ->
                voiceRecording.value = false
                error.value = err.message ?: "启动录音失败"
            }
        }
    }

    fun finishVoiceInputAndSend() {
        if (!voiceRecording.value) return
        if (asrEngine.value == VoiceAsrEngine.SYSTEM) return
        recordingTickerJob?.cancel()
        voiceRecording.value = false
        voiceRecordingSeconds.value = 0

        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            voiceRecognizing.value = true
            try {
                val audio = voicePlatform.stopRecording().getOrElse { err ->
                    error.value = err.message ?: "录音失败"
                    return@launch
                }
                val curConfig = config.value
                val activeId = activeProfileId.value
                val textResult = when (asrEngine.value) {
                    VoiceAsrEngine.DEEPSEEK -> voiceNetwork.transcribeDeepSeek(curConfig.apiKey, audio)
                    VoiceAsrEngine.OPENAI_COMPAT -> {
                        val res = voiceNetwork.transcribeOpenAi(curConfig, audio)
                        if (res.exceptionOrNull() is AiSpeechEndpointUnsupportedException) {
                            openAiAsrFailedProfiles += activeId
                            refreshVoiceEngines()
                        }
                        res
                    }
                    else -> Result.failure(IllegalStateException("无可用语音识别引擎"))
                }
                textResult.onSuccess { recognized ->
                    send(recognized)
                }.onFailure { err ->
                    if (err !is CancellationException) {
                        error.value = err.message ?: "语音识别失败"
                    }
                }
            } finally {
                voiceRecognizing.value = false
            }
        }
    }

    fun cancelVoiceInput() {
        recordingTickerJob?.cancel()
        recordingTickerJob = null
        voiceJob?.cancel()
        voiceJob = null
        voiceRecording.value = false
        voiceRecordingSeconds.value = 0
        voiceRecognizing.value = false
        voicePlatform.cancelSystemRecognition()
        viewModelScope.launch { voicePlatform.cancelRecording() }
    }

    fun toggleSpeakMessage(messageId: String, text: String) {
        if (speakingMessageId.value == messageId) {
            stopSpeaking()
            return
        }
        val clean = text.trim()
        if (clean.isEmpty()) return
        stopSpeaking()
        refreshVoiceEngines()
        val engine = ttsEngine.value
        if (engine == VoiceTtsEngine.NONE) {
            error.value = "当前没有可用的朗读引擎"
            return
        }
        speakingJob = viewModelScope.launch {
            speakingMessageId.value = messageId
            try {
                val curConfig = config.value
                val activeId = activeProfileId.value
                val speechRate = voiceSpeechRate.value
                when (engine) {
                    VoiceTtsEngine.DEEPSEEK -> {
                        val bytes = voiceNetwork.synthesizeDeepSeek(
                            apiKey = curConfig.apiKey,
                            text = clean,
                            voiceId = curConfig.ttsVoice,
                        ).getOrElse { err ->
                            error.value = err.message ?: "语音合成失败"
                            return@launch
                        }
                        voicePlatform.playAudioBytes(bytes, speechRate = speechRate).onFailure { err ->
                            if (err !is CancellationException) error.value = err.message ?: "音频播放失败"
                        }
                    }
                    VoiceTtsEngine.OPENAI_COMPAT -> {
                        val audioRes = voiceNetwork.synthesizeOpenAi(curConfig, clean)
                        val err = audioRes.exceptionOrNull()
                        if (err is AiSpeechEndpointUnsupportedException) {
                            openAiTtsFailedProfiles += activeId
                            refreshVoiceEngines()
                            if (voicePlatform.isSystemTtsAvailable()) {
                                voicePlatform.speakWithSystemTts(stripMarkdownForTts(clean), speechRate = speechRate)
                            } else {
                                error.value = err.message
                            }
                            return@launch
                        }
                        val bytes = audioRes.getOrElse { e ->
                            error.value = e.message ?: "语音合成失败"
                            return@launch
                        }
                        voicePlatform.playAudioBytes(bytes, speechRate = speechRate).onFailure { e ->
                            if (e !is CancellationException) error.value = e.message ?: "音频播放失败"
                        }
                    }
                    VoiceTtsEngine.SYSTEM -> {
                        voicePlatform.speakWithSystemTts(stripMarkdownForTts(clean), speechRate = speechRate).onFailure { e ->
                            if (e !is CancellationException) error.value = e.message ?: "系统朗读失败"
                        }
                    }
                    VoiceTtsEngine.NONE -> Unit
                }
            } finally {
                if (speakingMessageId.value == messageId) {
                    speakingMessageId.value = null
                }
            }
        }
    }

    fun stopSpeaking() {
        speakingJob?.cancel()
        speakingJob = null
        speakingMessageId.value = null
        voicePlatform.stopAllPlayback()
    }

    // --- DeepSeek 语音对话模式 (P2) ---

    fun enterVoiceChat() {
        val cur = config.value
        if (!AiProviderCapabilities.from(cur).supportsDeepSeekTts || !cur.isConfigured) {
            error.value = "语音对话模式仅支持已配置的 DeepSeek 接口"
            return
        }
        stopSpeaking()
        voiceChatActive.value = true
        voiceChatState.value = VoiceChatState.IDLE
        voiceChatSubtitle.value = ""
    }

    fun exitVoiceChat() {
        voiceJob?.cancel()
        sendJob?.cancel()
        recordingTickerJob?.cancel()
        voicePlatform.stopAllPlayback()
        viewModelScope.launch { voicePlatform.cancelRecording() }
        voiceRecording.value = false
        voiceRecordingSeconds.value = 0
        voiceChatActive.value = false
        voiceChatState.value = VoiceChatState.IDLE
        voiceChatSubtitle.value = ""
    }

    fun toggleVoiceChatTurn() {
        if (!voiceChatActive.value) return
        when (voiceChatState.value) {
            VoiceChatState.IDLE -> startVoiceChatListening()
            VoiceChatState.LISTENING -> finishVoiceChatTurn()
            VoiceChatState.THINKING, VoiceChatState.SPEAKING -> {
                sendJob?.cancel()
                voicePlatform.stopAllPlayback()
                voiceChatState.value = VoiceChatState.IDLE
            }
        }
    }

    private fun startVoiceChatListening() {
        if (!voicePlatform.hasRecordAudioPermission()) {
            error.value = "请先授予麦克风权限"
            return
        }
        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            voicePlatform.startRecording(
                onMaxDurationReached = {
                    viewModelScope.launch { finishVoiceChatTurn() }
                },
                autoStopOnSilence = voiceAutoStopOnSilence.value,
                onSilenceAutoStop = {
                    viewModelScope.launch { finishVoiceChatTurn() }
                },
            ).onSuccess {
                voiceChatState.value = VoiceChatState.LISTENING
                voiceChatSubtitle.value = "正在聆听…"
                voiceRecording.value = true
                voiceRecordingSeconds.value = 0
                startRecordingTicker()
            }.onFailure { err ->
                voiceChatState.value = VoiceChatState.IDLE
                error.value = err.message ?: "启动录音失败"
            }
        }
    }

    private fun finishVoiceChatTurn() {
        if (voiceChatState.value != VoiceChatState.LISTENING) return
        recordingTickerJob?.cancel()
        voiceRecording.value = false
        voiceRecordingSeconds.value = 0

        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            voiceChatState.value = VoiceChatState.THINKING
            voiceChatSubtitle.value = "正在识别…"
            val audio = voicePlatform.stopRecording().getOrElse { err ->
                voiceChatState.value = VoiceChatState.IDLE
                voiceChatSubtitle.value = ""
                error.value = err.message ?: "录音失败"
                return@launch
            }
            val curConfig = config.value
            val userText = voiceNetwork.transcribeDeepSeek(curConfig.apiKey, audio).getOrElse { err ->
                voiceChatState.value = VoiceChatState.IDLE
                voiceChatSubtitle.value = ""
                error.value = err.message ?: "语音识别失败"
                return@launch
            }
            voiceChatSubtitle.value = userText

            val currentSessionSnapshot = activeSessionId.value
            val priorHistory = buildHistoryForModel(messages.value, currentSessionSnapshot)
            val shouldRequestTitle = messages.value.none { !it.isError }
            val userItemId = UUID.randomUUID().toString()
            appendMessageDedup(AssistantChatItem(id = userItemId, role = AiChatRole.USER, text = userText))

            sendJob?.cancel()
            sendJob = viewModelScope.launch {
                val targetSessionId = ensureSessionForPrompt(userText)
                chatHistory.appendMessage(
                    PersistedAiChatMessage(
                        id = userItemId,
                        sessionId = targetSessionId,
                        role = AiChatRole.USER,
                        text = userText,
                        createdAt = System.currentTimeMillis(),
                    ),
                )

                val pcmPlayer = voicePlatform.openPcmPlayer(
                    sampleRateHz = 24_000,
                    speechRate = voiceSpeechRate.value,
                ).getOrNull()
                var ttsFinishedNormally = false
                val ttsSession = if (pcmPlayer != null) {
                    voiceNetwork.openDeepSeekTtsStream(
                        apiKey = curConfig.apiKey,
                        voiceId = curConfig.ttsVoice,
                        onAudioPcmChunk = { chunk -> pcmPlayer.write(chunk) },
                        onClosed = {
                            ttsFinishedNormally = true
                            pcmPlayer.stopAndRelease()
                            if (voiceChatState.value == VoiceChatState.SPEAKING) {
                                voiceChatState.value = VoiceChatState.IDLE
                            }
                        },
                    )
                } else {
                    null
                }

                var streamedAny = false
                try {
                    val output = assistant.sendMessageStreamEx(
                        config = curConfig,
                        profileId = activeProfileId.value,
                        history = priorHistory,
                        userText = userText,
                        requestTitle = shouldRequestTitle,
                        onToolProgress = { label ->
                            voiceChatSubtitle.value = label
                        },
                        onTextDelta = { delta ->
                            if (!streamedAny) {
                                streamedAny = true
                                voiceChatState.value = VoiceChatState.SPEAKING
                                voiceChatSubtitle.value = ""
                            }
                            voiceChatSubtitle.value += delta
                            ttsSession?.sendText(delta)
                        },
                    )
                    if (output.generatedTitle.isNotBlank()) {
                        chatHistory.renameSession(targetSessionId, output.generatedTitle)
                    }
                    val replyItem = if (output.errorMessage != null) {
                        AssistantChatItem(
                            id = UUID.randomUUID().toString(),
                            role = AiChatRole.ASSISTANT,
                            text = output.errorMessage.orEmpty(),
                            toolTraces = output.toolTraces,
                            pendingActions = output.pendingActions,
                            isError = true,
                        )
                    } else {
                        AssistantChatItem(
                            id = UUID.randomUUID().toString(),
                            role = AiChatRole.ASSISTANT,
                            text = output.replyText.ifBlank { "已完成操作" },
                            toolTraces = output.toolTraces,
                            pendingActions = output.pendingActions,
                            sources = output.sources,
                            reasoning = output.reasoning,
                            reasoningSignature = output.reasoningSignature,
                        )
                    }
                    appendMessageDedup(replyItem)
                    chatHistory.appendMessage(
                        PersistedAiChatMessage(
                            id = replyItem.id,
                            sessionId = targetSessionId,
                            role = AiChatRole.ASSISTANT,
                            text = replyItem.text,
                            toolTraces = replyItem.toolTraces,
                            pendingActions = replyItem.pendingActions,
                            isError = replyItem.isError,
                            createdAt = System.currentTimeMillis(),
                            reasoning = replyItem.reasoning,
                            reasoningSignature = replyItem.reasoningSignature,
                            sources = replyItem.sources,
                        ),
                    )
                    if (!streamedAny && output.replyText.isNotBlank()) {
                        voiceChatState.value = VoiceChatState.SPEAKING
                        voiceChatSubtitle.value = output.replyText
                        ttsSession?.sendText(output.replyText)
                    }
                    ttsSession?.finishText()
                    if (ttsSession == null || ttsFinishedNormally) {
                        voiceChatState.value = VoiceChatState.IDLE
                    }
                } catch (c: CancellationException) {
                    ttsSession?.close()
                    pcmPlayer?.stopAndRelease()
                    voiceChatState.value = VoiceChatState.IDLE
                    throw c
                } catch (e: Exception) {
                    ttsSession?.close()
                    pcmPlayer?.stopAndRelease()
                    voiceChatState.value = VoiceChatState.IDLE
                    error.value = e.message ?: "语音对话失败"
                }
            }
        }
    }

    fun stopVoicePlaybackAndRecording() {
        cancelVoiceInput()
        stopSpeaking()
        if (voiceChatActive.value) {
            exitVoiceChat()
        }
    }

    fun clearConversation() {
        cancelSending()
        stopSpeaking()
        val currentSession = activeSessionId.value
        if (currentSession != null) {
            lastUserImagesBySession.remove(currentSession)
        }
        messages.value = emptyList()
        error.value = null
        if (currentSession != null) {
            viewModelScope.launch {
                chatHistory.clearSessionMessages(currentSession)
            }
        }
    }

    fun consumeError() {
        error.value = null
    }

    private fun startRecordingTicker() {
        recordingTickerJob?.cancel()
        recordingTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                voiceRecordingSeconds.value = (voiceRecordingSeconds.value + 1).coerceAtMost(120)
            }
        }
    }

    private fun refreshVoiceEngines() {
        val current = config.value
        val activeId = activeProfileId.value
        asrEngine.value = VoiceEngineSelector.selectAsrEngine(
            config = current,
            systemAsrAvailable = voicePlatform.isSystemAsrAvailable(),
            openAiAsrFailed = activeId in openAiAsrFailedProfiles,
        )
        ttsEngine.value = VoiceEngineSelector.selectTtsEngine(
            config = current,
            systemTtsAvailable = voicePlatform.isSystemTtsAvailable(),
            openAiTtsFailed = activeId in openAiTtsFailedProfiles,
        )
    }

    private fun refreshStarterPrompts() {
        viewModelScope.launch {
            val now = LocalDateTime.now(clock)
            val today = now.toLocalDate()
            val dynamic = mutableListOf<String>()

            val hasUpcomingExam = runSuspendCatching {
                examRepository.observeAll().first().any { exam ->
                    exam.status != ExamStatus.CANCELLED &&
                        exam.startDateOrNull()?.let { d -> !d.isBefore(today) && !d.isAfter(today.plusDays(14)) } == true
                }
            }.getOrDefault(false)
            if (hasUpcomingExam) {
                dynamic += "近期有哪些考试安排"
                dynamic += "帮我检查考试时间冲突"
            }

            if (now.dayOfWeek == DayOfWeek.SUNDAY && now.hour >= 18) {
                dynamic += "下周有什么课"
                dynamic += "检查下周课表冲突"
            }

            val hasNewGrades = runSuspendCatching {
                val conn = schoolAuth.observeActiveConnection().first()
                    ?: schoolAuth.observeConnections().first().firstOrNull { it.status != SchoolConnectionStatus.LOGGED_OUT }
                if (conn != null) {
                    val key = conn.accountSubject.ifEmpty { conn.id }
                    gradeRepository.observeRecords(key, GradeRepositoryPort.ALL_SEMESTERS).first().any { it.isNew }
                } else {
                    false
                }
            }.getOrDefault(false)
            if (hasNewGrades) {
                dynamic += "查看新出分成绩"
                dynamic += "算一下最新均绩"
            }

            starterPrompts.value = (dynamic + DEFAULT_STARTER_PROMPTS).distinct().take(5)
        }
    }

    private fun observeShareBus() {
        viewModelScope.launch {
            AiAssistantShareBus.pendingFlow.collect { payload ->
                if (payload == null) return@collect
                val consumed = AiAssistantShareBus.consume() ?: return@collect
                if (messages.value.isNotEmpty()) {
                    val created = chatHistory.createSession("新对话")
                    switchToSession(created.id)
                }
                if (consumed.text.isNotBlank()) {
                    inputText.value = consumed.text
                }
                if (consumed.images.isNotEmpty()) {
                    addImages(consumed.images)
                }
                if (consumed.files.isNotEmpty()) {
                    addFiles(consumed.files)
                }
            }
        }
    }

    private fun observeSessionList() {
        viewModelScope.launch {
            chatHistory.observeSessions().collect { list ->
                sessions.value = list
                val current = activeSessionId.value
                if (current == null && list.isNotEmpty() && !sending.value && messages.value.isEmpty()) {
                    switchToSession(list.first().id)
                }
            }
        }
    }

    private fun observeFilteredSessions() {
        viewModelScope.launch {
            combine(sessions, sessionSearchQuery) { list, query -> list to query.trim() }
                .collectLatest { (list, cleanQuery) ->
                    filteredSessions.value = if (cleanQuery.isEmpty()) {
                        list
                    } else {
                        runSuspendCatching { chatHistory.searchSessions(cleanQuery) }.getOrDefault(list)
                    }
                }
        }
    }

    private fun observeAppPreferences() {
        viewModelScope.launch {
            appSettings.appPreferences.collect { prefs ->
                campusProfile.value = prefs.aiCampusProfile
                customShortcuts.value = prefs.aiCustomShortcuts
                voiceSpeechRate.value = prefs.aiVoiceSpeechRate
                voiceAutoStopOnSilence.value = prefs.aiVoiceAutoStopOnSilence
            }
        }
    }

    private suspend fun ensureSessionForPrompt(firstPrompt: String): String {
        val current = activeSessionId.value
        if (current != null) {
            val summary = sessions.value.firstOrNull { it.id == current }
            if (summary != null && summary.title == "新对话" && messages.value.size <= 1) {
                chatHistory.renameSession(current, firstPrompt.take(18))
            }
            return current
        }
        val created = chatHistory.createSession(firstPrompt.take(18).ifBlank { "新对话" })
        switchToSession(created.id, cancelOngoing = false)
        return created.id
    }

    private fun appendMessageDedup(item: AssistantChatItem) {
        if (messages.value.none { it.id == item.id }) {
            messages.value = messages.value + item
        }
    }

    private fun updateActionState(
        messageId: String,
        actionId: String,
        transform: (AssistantPendingAction) -> AssistantPendingAction,
    ) {
        messages.value = messages.value.map { item ->
            if (item.id != messageId) item
            else item.copy(
                pendingActions = item.pendingActions.map { action ->
                    if (action.id == actionId) transform(action) else action
                },
            )
        }
    }

    private fun buildHistoryForModel(
        items: List<AssistantChatItem>,
        sessionId: String?,
    ): List<AiChatMessage> {
        val lastImageEntry = sessionId?.let { lastUserImagesBySession[it] }
        return items
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(MAX_HISTORY_ITEMS)
            .map { item ->
                val followUpImages = if (lastImageEntry != null && item.id == lastImageEntry.first) {
                    lastImageEntry.second
                } else {
                    emptyList()
                }
                AiChatMessage(
                    role = item.role,
                    content = item.text,
                    images = followUpImages,
                    reasoning = item.reasoning,
                    reasoningSignature = item.reasoningSignature,
                    latestReminder = item.latestReminder,
                )
            }
    }

    private fun PersistedAiChatMessage.toChatItem(): AssistantChatItem = AssistantChatItem(
        id = id,
        role = role,
        text = text,
        toolTraces = toolTraces,
        pendingActions = pendingActions,
        isError = isError,
        imageCount = imageCount,
        reasoning = reasoning,
        reasoningSignature = reasoningSignature,
        sources = sources,
        latestReminder = latestReminder,
    )

    private object NoopExamRepository : ExamRepositoryPort {
        override fun observeAll(): Flow<List<Exam>> = flowOf(emptyList())
        override fun observeInRange(from: LocalDate, to: LocalDate): Flow<List<Exam>> = flowOf(emptyList())
        override suspend fun get(id: Long): Exam? = null
        override suspend fun save(exam: Exam): Long = 0L
        override suspend fun delete(id: Long) = Unit
        override suspend fun replaceSchoolExams(connectionId: String, semester: String, exams: List<Exam>) = Unit
    }

    private object NoopGradeRepository : GradeRepositoryPort {
        override fun observeSnapshot(accountKey: String, semester: String): Flow<GradeSnapshot?> = flowOf(null)
        override fun observeRecords(accountKey: String, semester: String): Flow<List<GradeRecord>> = flowOf(emptyList())
        override fun observeSemesters(accountKey: String): Flow<List<String>> = flowOf(emptyList())
        override fun observeCreditProgressSource(accountKey: String): Flow<CreditGradeSourceSnapshot> =
            flowOf(CreditGradeSourceSnapshot(accountKey = accountKey))
        override suspend fun saveCompleteResult(
            accountKey: String,
            semester: String,
            records: List<GradeRecord>,
            queryFingerprint: String,
            parserVersion: Int,
        ) = Unit
        override suspend fun markChangesRead(accountKey: String, semester: String) = Unit
        override fun observeUnreadCount(accountKey: String): Flow<Int> = flowOf(0)
        override suspend fun deleteAccount(accountKey: String) = Unit
    }

    private object NoopSchoolAuth : SchoolAuthPort {
        override fun observeConnections(): Flow<List<SchoolConnection>> = flowOf(emptyList())
        override fun observeActiveConnection(): Flow<SchoolConnection?> = flowOf(null)
        override suspend fun getConnection(connectionId: String): SchoolConnection? = null
        override suspend fun historyAccount(connectionId: String): String? = null
        override suspend fun login(account: String, password: String, rememberPassword: Boolean): SchoolLoginResult =
            SchoolLoginResult.Failed("不可用")
        override suspend fun restoreSession(connectionId: String): SchoolLoginResult =
            SchoolLoginResult.Failed("不可用")
        override suspend fun fetchProfile(connectionId: String): Result<SchoolProfile> =
            Result.failure(UnsupportedOperationException())
        override suspend fun logout(connectionId: String, clearSavedPassword: Boolean) = Unit
        override suspend fun deleteConnection(connectionId: String) = Unit
        override suspend fun clearHistory(keepConnectionId: String) = Unit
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

    override fun onCleared() {
        stopVoicePlaybackAndRecording()
        super.onCleared()
    }

    companion object {
        const val MAX_ATTACHED_IMAGES = 3
        const val MAX_ATTACHED_FILES = 3
        private const val MAX_HISTORY_ITEMS = 20
        private const val MAX_CACHED_IMAGE_SESSIONS = 2

        internal val DEFAULT_STARTER_PROMPTS = listOf(
            "今天还有什么课",
            "明天有什么课",
            "算一下当前均绩",
            "通识选修还差多少学分",
            "现在有哪些空教室",
        )

        internal fun stripMarkdownForTts(raw: String): String =
            raw.replace("**", "").replace("|", " ").trim()
    }
}
