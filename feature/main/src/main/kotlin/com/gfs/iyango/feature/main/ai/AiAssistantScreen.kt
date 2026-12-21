@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    ExperimentalFoundationApi::class,
)

package com.gfs.iyango.feature.main.ai

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gfs.iyango.core.designsystem.component.GlassOverlayHeader
import com.gfs.iyango.core.designsystem.tokens.BasaltRadii
import com.gfs.iyango.core.designsystem.component.GlassScaffold
import com.gfs.iyango.core.designsystem.component.GlassTopBar
import com.gfs.iyango.core.designsystem.component.GlassTopBarIconButton
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.liquidglass.LiquidAlertDialog
import com.gfs.iyango.core.designsystem.liquidglass.LiquidButton
import com.gfs.iyango.core.designsystem.liquidglass.LiquidFilterChip
import com.gfs.iyango.core.designsystem.liquidglass.LiquidModalBottomSheet
import com.gfs.iyango.core.designsystem.liquidglass.LiquidOutlinedButton
import com.gfs.iyango.core.designsystem.liquidglass.LiquidOutlinedTextField
import com.gfs.iyango.core.designsystem.liquidglass.LiquidToggle
import com.gfs.iyango.core.designsystem.motion.LocalMotionEnabled
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import com.gfs.iyango.core.domain.AiChatRole
import com.gfs.iyango.core.domain.AiChatSessionSummary
import com.gfs.iyango.core.domain.AiFileAttachment
import com.gfs.iyango.core.domain.AiImagePayload
import com.gfs.iyango.core.domain.AiProviderCapabilities
import com.gfs.iyango.core.domain.AiProviderConfig
import com.gfs.iyango.core.domain.AiProviderProfile
import com.gfs.iyango.core.domain.AiSourceCitation
import com.gfs.iyango.core.domain.AssistantActionStatus
import com.gfs.iyango.core.domain.AssistantPendingAction
import com.gfs.iyango.core.domain.VoiceAsrEngine
import com.gfs.iyango.core.domain.VoiceTtsEngine
import com.gfs.iyango.core.model.AiCampusProfile
import com.gfs.iyango.core.model.AiCustomShortcut
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object AiAssistantTags {
    const val CONFIG_STRIP = "ai_assistant_config_strip"
    const val UNCONFIGURED_CTA = "ai_assistant_unconfigured_cta"
    const val STARTER_SECTION = "ai_assistant_starter_section"
    const val MESSAGE_LIST = "ai_assistant_message_list"
    const val INPUT_FIELD = "ai_assistant_input_field"
    const val SEND_BUTTON = "ai_assistant_send_button"
    const val MIC_BUTTON = "ai_assistant_mic_button"
    const val THINKING_CHIP = "ai_assistant_thinking_chip"
    const val WEB_SEARCH_CHIP = "ai_assistant_web_search_chip"
    const val CONFIRM_ALL_BUTTON = "ai_assistant_confirm_all_button"
}

@Composable
fun AiAssistantScreen(
    onBack: () -> Unit,
    onOpenAiConfig: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
    viewModel: AiAssistantViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val activeProfileId by viewModel.activeProfileId.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val attachedImages by viewModel.attachedImages.collectAsStateWithLifecycle()
    val attachedFiles by viewModel.attachedFiles.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val streamingReasoning by viewModel.streamingReasoning.collectAsStateWithLifecycle()
    val progressLabel by viewModel.progressLabel.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val starterPrompts by viewModel.starterPrompts.collectAsStateWithLifecycle()
    val asrEngine by viewModel.asrEngine.collectAsStateWithLifecycle()
    val ttsEngine by viewModel.ttsEngine.collectAsStateWithLifecycle()
    val voiceRecording by viewModel.voiceRecording.collectAsStateWithLifecycle()
    val voiceRecordingSeconds by viewModel.voiceRecordingSeconds.collectAsStateWithLifecycle()
    val voiceRecognizing by viewModel.voiceRecognizing.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val permissionSettingsPrompt by viewModel.permissionSettingsPrompt.collectAsStateWithLifecycle()
    val voiceChatActive by viewModel.voiceChatActive.collectAsStateWithLifecycle()
    val voiceChatState by viewModel.voiceChatState.collectAsStateWithLifecycle()
    val voiceChatSubtitle by viewModel.voiceChatSubtitle.collectAsStateWithLifecycle()
    val editingMessage by viewModel.editingMessage.collectAsStateWithLifecycle()
    val filteredSessions by viewModel.filteredSessions.collectAsStateWithLifecycle()
    val sessionSearchQuery by viewModel.sessionSearchQuery.collectAsStateWithLifecycle()
    val campusProfile by viewModel.campusProfile.collectAsStateWithLifecycle()
    val customShortcuts by viewModel.customShortcuts.collectAsStateWithLifecycle()
    val voiceSpeechRate by viewModel.voiceSpeechRate.collectAsStateWithLifecycle()
    val voiceAutoStopOnSilence by viewModel.voiceAutoStopOnSilence.collectAsStateWithLifecycle()

    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }
    var pendingExportMarkdown by remember { mutableStateOf<Pair<String, String>?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(
            AiAssistantViewModel.MAX_ATTACHED_IMAGES,
        ),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val (decoded, skipped) = withContext(Dispatchers.IO) {
                    decodeSelectedAiImages(context, uris, AiAssistantViewModel.MAX_ATTACHED_IMAGES)
                }
                viewModel.addImages(decoded, skipped)
            }
        }
    }

    val captureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { saved ->
        val file = pendingCaptureFile
        pendingCaptureFile = null
        if (file == null) return@rememberLauncherForActivityResult
        scope.launch {
            val (decoded, skipped) = withContext(Dispatchers.IO) {
                try {
                    if (!saved) {
                        emptyList<AiImagePayload>() to 0
                    } else {
                        val payload = compressAiImageUri(
                            context,
                            Uri.fromFile(file),
                            "拍照_${System.currentTimeMillis() % 10000}.jpg",
                        )
                        if (payload != null) listOf(payload) to 0 else emptyList<AiImagePayload>() to 1
                    }
                } finally {
                    file.delete()
                }
            }
            if (decoded.isNotEmpty() || skipped > 0) {
                viewModel.addImages(decoded, skipped)
            }
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val dir = File(context.cacheDir, "ai_capture").apply { mkdirs() }
            val target = File(dir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                target,
            )
            pendingCaptureFile = target
            captureLauncher.launch(uri)
        }.onFailure {
            pendingCaptureFile?.delete()
            pendingCaptureFile = null
            viewModel.error.value = "无法启动相机：${it.message ?: "未知错误"}"
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            viewModel.error.value = "需要相机权限才能拍照"
        }
    }

    val mdSaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        val payload = pendingExportMarkdown
        pendingExportMarkdown = null
        if (uri == null || payload == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(payload.second.toByteArray(Charsets.UTF_8))
                    }
                    true
                }.getOrDefault(false)
            }
            if (!ok) {
                viewModel.error.value = "保存对话记录失败"
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val (decoded, skipped) = withContext(Dispatchers.IO) {
                    decodeSelectedAiFiles(context, uris, AiAssistantViewModel.MAX_ATTACHED_FILES)
                }
                viewModel.addFiles(decoded, skipped)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            val activity = context as? ComponentActivity
            val shouldShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
            if (!shouldShowRationale) {
                viewModel.showPermissionDeniedPrompt()
            } else {
                viewModel.error.value = "需要麦克风权限才能语音输入"
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.reloadConfig()
                Lifecycle.Event.ON_STOP -> viewModel.stopVoicePlaybackAndRecording()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopVoicePlaybackAndRecording()
        }
    }

    AiAssistantContent(
        config = config,
        messages = messages,
        inputText = inputText,
        sending = sending,
        progressLabel = progressLabel,
        error = error,
        onBack = onBack,
        onOpenAiConfig = onOpenAiConfig,
        onInputTextChange = { viewModel.inputText.value = it },
        onSend = { viewModel.send(null) },
        onSelectStarter = { prompt -> viewModel.send(prompt) },
        onCancelSending = viewModel::cancelSending,
        onConfirmAction = viewModel::confirmAction,
        onCancelAction = viewModel::cancelAction,
        onClearConversation = viewModel::clearConversation,
        onConsumeError = viewModel::consumeError,
        streamingText = streamingText,
        attachedImages = attachedImages,
        onPickImages = {
            imagePicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onCaptureImage = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                launchCameraCapture()
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        },
        onRemoveImage = viewModel::removeImage,
        profiles = profiles,
        activeProfileId = activeProfileId,
        onSelectProfile = viewModel::selectProfile,
        sessions = sessions,
        filteredSessions = filteredSessions,
        activeSessionId = activeSessionId,
        sessionSearchQuery = sessionSearchQuery,
        onSessionSearchQueryChange = viewModel::setSessionSearchQuery,
        onSelectSession = { sid -> viewModel.switchToSession(sid) },
        onNewSession = viewModel::createNewSession,
        onRenameSession = viewModel::renameSession,
        onDeleteSession = viewModel::deleteSession,
        onShareSessionMarkdown = {
            viewModel.exportCurrentSessionMarkdown()?.let { (_, md) ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/markdown"
                    putExtra(Intent.EXTRA_TEXT, md)
                }
                context.startActivity(Intent.createChooser(sendIntent, "导出对话"))
            }
        },
        onSaveSessionMarkdown = {
            viewModel.exportCurrentSessionMarkdown()?.let { pair ->
                pendingExportMarkdown = pair
                mdSaveLauncher.launch(pair.first)
            }
        },
        campusProfile = campusProfile,
        onSaveCampusProfile = viewModel::saveCampusProfile,
        onClearCampusProfile = viewModel::clearCampusProfile,
        customShortcuts = customShortcuts,
        onSaveCustomShortcut = viewModel::saveCustomShortcut,
        onDeleteCustomShortcut = viewModel::deleteCustomShortcut,
        voiceSpeechRate = voiceSpeechRate,
        onVoiceSpeechRateChange = viewModel::setVoiceSpeechRate,
        voiceAutoStopOnSilence = voiceAutoStopOnSilence,
        onVoiceAutoStopOnSilenceChange = viewModel::setVoiceAutoStopOnSilence,
        streamingReasoning = streamingReasoning,
        starterPrompts = starterPrompts,
        attachedFiles = attachedFiles,
        onPickFiles = {
            filePicker.launch(
                arrayOf(
                    "application/pdf",
                    "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.ms-powerpoint",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "text/*",
                ),
            )
        },
        onRemoveFile = viewModel::removeFile,
        onToggleThinking = viewModel::toggleThinkingMode,
        onToggleWebSearch = viewModel::toggleWebSearch,
        onConfirmAllActions = viewModel::confirmAllActions,
        onUndoAction = viewModel::undoAction,
        onCopyMessage = { text -> copyToClipboard(context, text) },
        onSpeakMessage = viewModel::toggleSpeakMessage,
        onRegenerateMessage = viewModel::regenerateLastReply,
        onStartEditMessage = viewModel::startEditMessage,
        speakingMessageId = speakingMessageId,
        asrEngine = asrEngine,
        ttsEngine = ttsEngine,
        voiceRecording = voiceRecording,
        voiceRecordingSeconds = voiceRecordingSeconds,
        voiceRecognizing = voiceRecognizing,
        onVoicePressStart = {
            if (viewModel.hasRecordPermission()) {
                viewModel.startVoiceInput()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onVoiceReleaseSend = viewModel::finishVoiceInputAndSend,
        onVoiceCancel = viewModel::cancelVoiceInput,
        onOpenVoiceChat = {
            if (viewModel.hasRecordPermission()) {
                viewModel.enterVoiceChat()
            } else {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onToolTraceClick = { trace -> navigateForToolTrace(context, trace.toolName, onOpenRoute) },
        onOpenSourceUrl = { url -> openSafeExternalUrl(context, url) },
        onPasteImages = viewModel::addImages,
    )

    editingMessage?.let { target ->
        EditAndResendDialog(
            initialText = target.text,
            onDismiss = viewModel::dismissEditMessage,
            onConfirm = { newText -> viewModel.editAndResend(target.id, newText) },
        )
    }

    if (permissionSettingsPrompt) {
        LiquidAlertDialog(
            onDismissRequest = viewModel::dismissPermissionDeniedPrompt,
            title = { Text("需要麦克风权限", style = MaterialTheme.typography.titleLarge) },
            text = { Text("请在系统设置中允许使用麦克风") },
            confirmButton = {
                TextButton(onClick = viewModel::openPermissionSettings) {
                    Text("前往设置")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPermissionDeniedPrompt) {
                    Text("取消")
                }
            },
        )
    }

    if (voiceChatActive) {
        val latestPendingMessage = messages.lastOrNull {
            it.role == AiChatRole.ASSISTANT && it.pendingActions.any { act -> act.status == AssistantActionStatus.PENDING }
        }
        VoiceChatOverlay(
            state = voiceChatState,
            subtitle = voiceChatSubtitle,
            recordingSeconds = voiceRecordingSeconds,
            pendingMessage = latestPendingMessage,
            speechRate = voiceSpeechRate,
            autoStopOnSilence = voiceAutoStopOnSilence,
            onSpeechRateChange = viewModel::setVoiceSpeechRate,
            onAutoStopOnSilenceChange = viewModel::setVoiceAutoStopOnSilence,
            onToggleTurn = viewModel::toggleVoiceChatTurn,
            onConfirmAction = viewModel::confirmAction,
            onCancelAction = viewModel::cancelAction,
            onExit = viewModel::exitVoiceChat,
        )
    }
}

@Composable
internal fun AiAssistantContent(
    config: AiProviderConfig,
    messages: List<AssistantChatItem>,
    inputText: String,
    sending: Boolean,
    progressLabel: String,
    error: String?,
    onBack: () -> Unit,
    onOpenAiConfig: () -> Unit,
    onInputTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onSelectStarter: (String) -> Unit,
    onCancelSending: () -> Unit,
    onConfirmAction: (String, String) -> Unit,
    onCancelAction: (String, String) -> Unit,
    onClearConversation: () -> Unit,
    onConsumeError: () -> Unit,
    streamingText: String = "",
    attachedImages: List<AiImagePayload> = emptyList(),
    onPickImages: (() -> Unit)? = null,
    onCaptureImage: (() -> Unit)? = null,
    onRemoveImage: (Int) -> Unit = {},
    profiles: List<AiProviderProfile> = listOf(AiProviderProfile()),
    activeProfileId: String = AiProviderProfile.DEFAULT_ID,
    onSelectProfile: (String) -> Unit = {},
    sessions: List<AiChatSessionSummary> = emptyList(),
    filteredSessions: List<AiChatSessionSummary> = sessions,
    activeSessionId: String? = null,
    sessionSearchQuery: String = "",
    onSessionSearchQueryChange: (String) -> Unit = {},
    onSelectSession: (String) -> Unit = {},
    onNewSession: () -> Unit = {},
    onRenameSession: (String, String) -> Unit = { _, _ -> },
    onDeleteSession: (String) -> Unit = {},
    onShareSessionMarkdown: (() -> Unit)? = null,
    onSaveSessionMarkdown: (() -> Unit)? = null,
    campusProfile: AiCampusProfile = AiCampusProfile(),
    onSaveCampusProfile: (AiCampusProfile) -> Unit = {},
    onClearCampusProfile: () -> Unit = {},
    customShortcuts: List<AiCustomShortcut> = emptyList(),
    onSaveCustomShortcut: (AiCustomShortcut) -> Unit = {},
    onDeleteCustomShortcut: (String) -> Unit = {},
    voiceSpeechRate: Float = 1.0f,
    onVoiceSpeechRateChange: (Float) -> Unit = {},
    voiceAutoStopOnSilence: Boolean = true,
    onVoiceAutoStopOnSilenceChange: (Boolean) -> Unit = {},
    streamingReasoning: String = "",
    starterPrompts: List<String> = AiAssistantViewModel.DEFAULT_STARTER_PROMPTS,
    attachedFiles: List<AiFileAttachment> = emptyList(),
    onPickFiles: (() -> Unit)? = null,
    onRemoveFile: (Int) -> Unit = {},
    onToggleThinking: () -> Unit = {},
    onToggleWebSearch: () -> Unit = {},
    onConfirmAllActions: (String) -> Unit = {},
    onUndoAction: (String, String) -> Unit = { _, _ -> },
    onCopyMessage: (String) -> Unit = {},
    onSpeakMessage: (String, String) -> Unit = { _, _ -> },
    onRegenerateMessage: (String) -> Unit = {},
    onStartEditMessage: (AssistantChatItem) -> Unit = {},
    speakingMessageId: String? = null,
    asrEngine: VoiceAsrEngine = VoiceAsrEngine.NONE,
    ttsEngine: VoiceTtsEngine = VoiceTtsEngine.NONE,
    voiceRecording: Boolean = false,
    voiceRecordingSeconds: Int = 0,
    voiceRecognizing: Boolean = false,
    onVoicePressStart: () -> Unit = {},
    onVoiceReleaseSend: () -> Unit = {},
    onVoiceCancel: () -> Unit = {},
    onOpenVoiceChat: (() -> Unit)? = null,
    onToolTraceClick: (com.gfs.iyango.core.domain.AssistantToolTrace) -> Unit = {},
    onOpenSourceUrl: (String) -> Unit = {},
    onPasteImages: (List<AiImagePayload>, Int) -> Unit = { _, _ -> },
) {
    val listState = key(activeSessionId) { rememberLazyListState() }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showSessionSheet by remember { mutableStateOf(false) }
    var showPreferencesSheet by remember { mutableStateOf(false) }
    var showTopBarMenu by remember { mutableStateOf(false) }
    var showShortcutManagerSheet by remember { mutableStateOf(false) }
    var renamingSession by remember { mutableStateOf<AiChatSessionSummary?>(null) }
    val capabilities = remember(config) { AiProviderCapabilities.from(config) }
    val lastAssistantId = remember(messages) {
        messages.lastOrNull { it.role == AiChatRole.ASSISTANT && !it.isError }?.id
    }

    LaunchedEffect(sending) {
        if (sending) listState.scrollToItem(0)
    }

    GlassScaffold(
        topBar = {
            GlassTopBar(
                title = "AI 助理",
                navigationIcon = {
                    GlassTopBarIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (capabilities.supportsDeepSeekTts && config.isConfigured && onOpenVoiceChat != null) {
                        GlassTopBarIconButton(onClick = onOpenVoiceChat) {
                            Icon(AiVoiceChatIcon, contentDescription = "语音对话")
                        }
                    }
                    if (sessions.isNotEmpty()) {
                        GlassTopBarIconButton(onClick = { showSessionSheet = true }) {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = "历史对话")
                        }
                    }
                    if (messages.isNotEmpty()) {
                        GlassTopBarIconButton(onClick = onNewSession) {
                            Icon(Icons.Filled.Add, contentDescription = "新对话")
                        }
                    }
                    // 次要入口收纳进溢出菜单，避免窄屏挤掉标题。
                    Box {
                        GlassTopBarIconButton(onClick = { showTopBarMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")
                        }
                        DropdownMenu(
                            expanded = showTopBarMenu,
                            onDismissRequest = { showTopBarMenu = false },
                        ) {
                            if (messages.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("清空对话") },
                                    onClick = {
                                        showTopBarMenu = false
                                        onClearConversation()
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("助理偏好") },
                                onClick = {
                                    showTopBarMenu = false
                                    showPreferencesSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("AI 接口") },
                                onClick = {
                                    showTopBarMenu = false
                                    onOpenAiConfig()
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                // 横向安全区由 Scaffold 内边距提供；底部取导航栏与输入法二者的并集，且只吃底部，
                // 否则横屏三键导航会把左右安全区再叠一次，出现双倍留白。
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    start = innerPadding.calculateStartPadding(LocalLayoutDirection.current),
                    end = innerPadding.calculateEndPadding(LocalLayoutDirection.current),
                )
                .windowInsetsPadding(
                    WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom),
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(8.dp))
                val activeProfileName = profiles.firstOrNull { it.id == activeProfileId }?.name.orEmpty()
                AssistantConnectionBar(
                    config = config,
                    profileName = activeProfileName,
                    hasMultipleProfiles = profiles.size > 1,
                    onConfigure = {
                        if (profiles.size > 1) {
                            showProfileSheet = true
                        } else {
                            onOpenAiConfig()
                        }
                    },
                )

                error?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    GlassSurface(
                        shape = RoundedCornerShape(12.dp),
                        material = GlassMaterial.CONTENT,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = msg,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onConsumeError) { Text("知道了") }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (!config.isConfigured && messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            material = GlassMaterial.CONTENT,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(AiAssistantTags.UNCONFIGURED_CTA),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "未配置 AI 接口",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                LiquidButton(onClick = onOpenAiConfig) {
                                    Text("配置 AI 接口")
                                }
                            }
                        }
                    }
                } else if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag(AiAssistantTags.STARTER_SECTION),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            starterPrompts.forEach { prompt ->
                                LiquidFilterChip(
                                    selected = false,
                                    enabled = config.isConfigured && !sending,
                                    onClick = { onSelectStarter(prompt) },
                                    label = { Text(prompt) },
                                )
                            }
                            customShortcuts.forEach { shortcut ->
                                LiquidFilterChip(
                                    selected = false,
                                    enabled = config.isConfigured && !sending,
                                    onClick = { onSelectStarter(shortcut.prompt) },
                                    label = { Text(shortcut.label) },
                                )
                            }
                            LiquidFilterChip(
                                selected = false,
                                enabled = !sending,
                                onClick = { showShortcutManagerSheet = true },
                                label = { Text("自定义指令") },
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag(AiAssistantTags.MESSAGE_LIST),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (sending) {
                            item(key = "sending_indicator") {
                                if (streamingText.isNotEmpty() || streamingReasoning.isNotEmpty()) {
                                    AssistantStreamingBubble(
                                        text = streamingText,
                                        reasoning = streamingReasoning,
                                        progressLabel = progressLabel,
                                        onCancel = onCancelSending,
                                    )
                                } else {
                                    AssistantLoadingRow(
                                        label = progressLabel.ifBlank { "处理中" },
                                        onCancel = onCancelSending,
                                    )
                                }
                            }
                        }
                        itemsIndexed(
                            items = messages.asReversed(),
                            key = { _, it -> it.id },
                            contentType = { _, it -> it.role.name },
                        ) { _, item ->
                            AssistantMessageRow(
                                item = item,
                                isLastAssistant = item.id == lastAssistantId,
                                isSpeaking = speakingMessageId == item.id,
                                canSpeak = ttsEngine != VoiceTtsEngine.NONE,
                                sending = sending,
                                onConfirmAction = { actionId -> onConfirmAction(item.id, actionId) },
                                onCancelAction = { actionId -> onCancelAction(item.id, actionId) },
                                onConfirmAll = { onConfirmAllActions(item.id) },
                                onUndoAction = { actionId -> onUndoAction(item.id, actionId) },
                                onCopy = { onCopyMessage(item.text) },
                                onSpeak = { onSpeakMessage(item.id, item.text) },
                                onRegenerate = { onRegenerateMessage(item.id) },
                                onEdit = { onStartEditMessage(item) },
                                onToolTraceClick = onToolTraceClick,
                                onOpenSourceUrl = onOpenSourceUrl,
                            )
                        }
                    }
                }
            }

            AssistantInputBar(
                inputText = inputText,
                attachedImages = attachedImages,
                attachedFiles = attachedFiles,
                sending = sending,
                configured = config.isConfigured,
                capabilities = capabilities,
                thinkingEnabled = config.thinkingEnabled,
                webSearchEnabled = config.webSearchEnabled,
                asrEngine = asrEngine,
                voiceRecording = voiceRecording,
                voiceRecordingSeconds = voiceRecordingSeconds,
                voiceRecognizing = voiceRecognizing,
                onInputTextChange = onInputTextChange,
                onPickImages = onPickImages,
                onCaptureImage = onCaptureImage,
                onPickFiles = onPickFiles,
                onRemoveImage = onRemoveImage,
                onRemoveFile = onRemoveFile,
                onToggleThinking = onToggleThinking,
                onToggleWebSearch = onToggleWebSearch,
                onVoicePressStart = onVoicePressStart,
                onVoiceReleaseSend = onVoiceReleaseSend,
                onVoiceCancel = onVoiceCancel,
                onSend = onSend,
                onPasteImages = onPasteImages,
            )
        }
    }

    if (showProfileSheet) {
        LiquidModalBottomSheet(onDismissRequest = { showProfileSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassOverlayHeader(
                    title = "切换 AI 接口档案",
                    actions = {
                        TextButton(
                            onClick = {
                                showProfileSheet = false
                                onOpenAiConfig()
                            },
                        ) { Text("管理接口") }
                    },
                )
                profiles.forEach { profile ->
                    val selected = profile.id == activeProfileId
                    GlassSurface(
                        shape = RoundedCornerShape(14.dp),
                        material = GlassMaterial.CONTENT,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectProfile(profile.id)
                                showProfileSheet = false
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                Text(
                                    text = "${profile.config.protocol.shortLabel}  ${profile.config.model}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (selected) {
                                Text(
                                    text = "当前",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LocalBrand.current.accent,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showSessionSheet) {
        LiquidModalBottomSheet(onDismissRequest = { showSessionSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassOverlayHeader(
                    title = "对话历史",
                    actions = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (messages.isNotEmpty() && onSaveSessionMarkdown != null) {
                                TextButton(onClick = onSaveSessionMarkdown) { Text("保存") }
                            }
                            if (messages.isNotEmpty() && onShareSessionMarkdown != null) {
                                IconButton(onClick = onShareSessionMarkdown) {
                                    Icon(
                                        imageVector = AiShareOutIcon,
                                        contentDescription = "导出分享",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            TextButton(
                                onClick = {
                                    showSessionSheet = false
                                    onNewSession()
                                },
                            ) { Text("新对话") }
                        }
                    },
                )
                LiquidOutlinedTextField(
                    value = sessionSearchQuery,
                    onValueChange = onSessionSearchQueryChange,
                    placeholder = { Text("搜索标题或内容") },
                    leadingIcon = {
                        Icon(
                            imageVector = AiSearchIcon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (filteredSessions.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            Text(
                                text = "没有匹配的对话记录",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = filteredSessions,
                            key = { _, session -> session.id },
                            contentType = { _, _ -> "session" },
                        ) { _, session ->
                            val selected = session.id == activeSessionId
                            GlassSurface(
                                shape = RoundedCornerShape(14.dp),
                                material = GlassMaterial.CONTENT,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectSession(session.id)
                                        showSessionSheet = false
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = session.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${session.messageCount} 条消息",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(onClick = { renamingSession = session }) {
                                        Icon(
                                            imageVector = AiEditPenIcon,
                                            contentDescription = "重命名会话",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(onClick = { onDeleteSession(session.id) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "删除会话",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    renamingSession?.let { target ->
        var titleDraft by remember(target.id) { mutableStateOf(target.title) }
        LiquidAlertDialog(
            onDismissRequest = { renamingSession = null },
            title = { Text("重命名对话", style = MaterialTheme.typography.titleLarge) },
            text = {
                LiquidOutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it.take(40) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameSession(target.id, titleDraft)
                        renamingSession = null
                    },
                    enabled = titleDraft.isNotBlank(),
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { renamingSession = null }) { Text("取消") }
            },
        )
    }

    if (showPreferencesSheet) {
        AiPreferencesBottomSheet(
            campusProfile = campusProfile,
            voiceSpeechRate = voiceSpeechRate,
            voiceAutoStopOnSilence = voiceAutoStopOnSilence,
            onSaveCampusProfile = onSaveCampusProfile,
            onClearCampusProfile = onClearCampusProfile,
            onVoiceSpeechRateChange = onVoiceSpeechRateChange,
            onVoiceAutoStopOnSilenceChange = onVoiceAutoStopOnSilenceChange,
            onDismiss = { showPreferencesSheet = false },
        )
    }

    if (showShortcutManagerSheet) {
        AiCustomShortcutsBottomSheet(
            shortcuts = customShortcuts,
            onSaveShortcut = onSaveCustomShortcut,
            onDeleteShortcut = onDeleteCustomShortcut,
            onDismiss = { showShortcutManagerSheet = false },
        )
    }
}

@Composable
private fun AssistantConnectionBar(
    config: AiProviderConfig,
    profileName: String,
    hasMultipleProfiles: Boolean,
    onConfigure: () -> Unit,
) {
    val label = if (config.isConfigured) {
        listOf(
            profileName.takeIf { it.isNotBlank() && hasMultipleProfiles },
            config.protocol.shortLabel,
            config.model,
        ).filterNotNull().joinToString("  ")
    } else {
        "未配置 AI 接口"
    }
    val barShape = RoundedCornerShape(BasaltRadii.row)
    GlassSurface(
        shape = barShape,
        material = GlassMaterial.CONTENT,
        modifier = Modifier
            .fillMaxWidth()
            .clip(barShape)
            .clickable(onClick = onConfigure)
            .testTag(AiAssistantTags.CONFIG_STRIP),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (config.isConfigured) "切换" else "前往配置",
                style = MaterialTheme.typography.labelMedium,
                color = LocalBrand.current.onBrandSoft,
            )
        }
    }
}

@Composable
private fun AssistantMessageRow(
    item: AssistantChatItem,
    isLastAssistant: Boolean,
    isSpeaking: Boolean,
    canSpeak: Boolean,
    sending: Boolean,
    onConfirmAction: (String) -> Unit,
    onCancelAction: (String) -> Unit,
    onConfirmAll: () -> Unit,
    onUndoAction: (String) -> Unit,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onRegenerate: () -> Unit,
    onEdit: () -> Unit,
    onToolTraceClick: (com.gfs.iyango.core.domain.AssistantToolTrace) -> Unit,
    onOpenSourceUrl: (String) -> Unit,
) {
    val isUser = item.role == AiChatRole.USER
    val brand = LocalBrand.current
    var showMenu by remember { mutableStateOf(false) }
    var reasoningExpanded by remember(item.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!isUser && item.toolTraces.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item.toolTraces.forEach { trace ->
                    val traceShape = RoundedCornerShape(BasaltRadii.full)
                    GlassSurface(
                        shape = traceShape,
                        material = GlassMaterial.CONTENT,
                        modifier = Modifier
                            .clip(traceShape)
                            .clickable { onToolTraceClick(trace) },
                    ) {
                        Text(
                            text = trace.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (trace.success) {
                                brand.onBrandSoft
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        if (!isUser && item.reasoning.isNotBlank()) {
            val reasoningShape = RoundedCornerShape(BasaltRadii.row)
            GlassSurface(
                shape = reasoningShape,
                material = GlassMaterial.CONTENT,
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .clip(reasoningShape)
                    .clickable { reasoningExpanded = !reasoningExpanded },
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = AiSparkIcon,
                            contentDescription = null,
                            tint = brand.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "思考过程",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            imageVector = AiChevronDownIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    AnimatedVisibility(
                        visible = reasoningExpanded,
                        enter = if (LocalMotionEnabled.current) fadeIn() + expandVertically() else EnterTransition.None,
                        exit = if (LocalMotionEnabled.current) fadeOut() + shrinkVertically() else ExitTransition.None,
                    ) {
                        Text(
                            text = item.reasoning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Box {
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClickLabel = "查看消息操作",
                        onLongClick = { showMenu = true },
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isUser && item.imageCount > 0) {
                        Text(
                            text = "已附带 ${item.imageCount} 张图片",
                            style = MaterialTheme.typography.labelSmall,
                            color = brand.accent,
                        )
                    }
                    if (isUser && item.fileNames.isNotEmpty()) {
                        Text(
                            text = "已附带 ${item.fileNames.joinToString(" ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = brand.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!isUser && !item.isError) {
                        AssistantFormattedText(
                            text = item.text,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    } else {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                item.isError -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                    if (isSpeaking) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable(onClick = onSpeak),
                        ) {
                            Icon(
                                imageVector = AiSpeakerIcon,
                                contentDescription = "停止朗读",
                                tint = brand.accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "正在朗读（点击停止）",
                                style = MaterialTheme.typography.labelSmall,
                                color = brand.accent,
                            )
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
            ) {
                DropdownMenuItem(
                    text = { Text("复制") },
                    onClick = {
                        showMenu = false
                        onCopy()
                    },
                )
                if (isUser && !sending) {
                    DropdownMenuItem(
                        text = { Text("编辑后重发") },
                        onClick = {
                            showMenu = false
                            onEdit()
                        },
                    )
                }
                if (!isUser && !item.isError && canSpeak) {
                    DropdownMenuItem(
                        text = { Text(if (isSpeaking) "停止朗读" else "朗读") },
                        onClick = {
                            showMenu = false
                            onSpeak()
                        },
                    )
                }
                if (!isUser && isLastAssistant && !sending) {
                    DropdownMenuItem(
                        text = { Text("重新生成") },
                        onClick = {
                            showMenu = false
                            onRegenerate()
                        },
                    )
                }
            }
        }

        if (!isUser && item.sources.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item.sources.forEach { src ->
                    GlassSurface(
                        shape = RoundedCornerShape(8.dp),
                        material = GlassMaterial.CONTENT,
                        modifier = Modifier.clickable { onOpenSourceUrl(src.url) },
                    ) {
                        Text(
                            text = src.siteName.ifBlank { src.title }.take(28),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        item.pendingActions.forEach { action ->
            AssistantActionCard(
                action = action,
                onConfirm = { onConfirmAction(action.id) },
                onCancel = { onCancelAction(action.id) },
                onUndo = { onUndoAction(action.id) },
            )
        }

        val pendingCount = item.pendingActions.count { it.status == AssistantActionStatus.PENDING }
        if (pendingCount >= 2) {
            LiquidButton(
                onClick = onConfirmAll,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AiAssistantTags.CONFIRM_ALL_BUTTON),
            ) {
                Text("全部确认 ($pendingCount)")
            }
        }
    }
}

@Composable
private fun AssistantStreamingBubble(
    text: String,
    reasoning: String,
    progressLabel: String,
    onCancel: () -> Unit,
) {
    val brand = LocalBrand.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (reasoning.isNotEmpty()) {
            var expandedOverride by remember { mutableStateOf<Boolean?>(null) }
            val expanded = expandedOverride ?: text.isEmpty()
            val streamReasonShape = RoundedCornerShape(BasaltRadii.row)
            GlassSurface(
                shape = streamReasonShape,
                material = GlassMaterial.CONTENT,
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .clip(streamReasonShape)
                    .clickable { expandedOverride = !expanded },
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = AiSparkIcon,
                            contentDescription = null,
                            tint = brand.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (text.isEmpty()) "思考中" else "思考过程",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AnimatedVisibility(
                        visible = expanded,
                        enter = if (LocalMotionEnabled.current) fadeIn() + expandVertically() else EnterTransition.None,
                        exit = if (LocalMotionEnabled.current) fadeOut() + shrinkVertically() else ExitTransition.None,
                    ) {
                        Text(
                            text = reasoning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (text.isNotEmpty()) {
            GlassSurface(
                shape = RoundedCornerShape(BasaltRadii.row),
                material = GlassMaterial.CONTENT,
                modifier = Modifier.widthIn(max = 620.dp),
            ) {
                AssistantFormattedText(
                    text = text,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        } else if (progressLabel.isNotBlank()) {
            Text(
                text = progressLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onCancel) {
            Text("停止生成")
        }
    }
}

@Composable
private fun AssistantActionCard(
    action: AssistantPendingAction,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onUndo: () -> Unit,
) {
    GlassSurface(
        shape = RoundedCornerShape(BasaltRadii.card),
        material = GlassMaterial.CONTENT,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = action.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                action.summaryLines.forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when (action.status) {
                AssistantActionStatus.PENDING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LiquidButton(
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("确认执行")
                        }
                        LiquidOutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("取消")
                        }
                    }
                }
                AssistantActionStatus.CONFIRMED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = action.resultMessage.ifBlank { "已执行" },
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalBrand.current.accent,
                            modifier = Modifier.weight(1f),
                        )
                        if (action.undoSnapshot != null) {
                            TextButton(onClick = onUndo) {
                                Icon(
                                    imageVector = AiUndoIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("撤销")
                            }
                        }
                    }
                }
                AssistantActionStatus.CANCELLED -> {
                    Text(
                        text = "已取消",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AssistantActionStatus.FAILED -> {
                    Text(
                        text = action.resultMessage.ifBlank { "执行失败" },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                AssistantActionStatus.UNDONE -> {
                    Text(
                        text = action.resultMessage.ifBlank { "已撤销" },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantLoadingRow(
    label: String,
    onCancel: () -> Unit,
) {
    GlassSurface(
        shape = RoundedCornerShape(14.dp),
        material = GlassMaterial.CONTENT,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GlassTopBarIconButton(onClick = onCancel) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "停止",
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun AssistantInputBar(
    inputText: String,
    attachedImages: List<AiImagePayload>,
    attachedFiles: List<AiFileAttachment>,
    sending: Boolean,
    configured: Boolean,
    capabilities: AiProviderCapabilities,
    thinkingEnabled: Boolean,
    webSearchEnabled: Boolean,
    asrEngine: VoiceAsrEngine,
    voiceRecording: Boolean,
    voiceRecordingSeconds: Int,
    voiceRecognizing: Boolean,
    onInputTextChange: (String) -> Unit,
    onPickImages: (() -> Unit)?,
    onCaptureImage: (() -> Unit)?,
    onPickFiles: (() -> Unit)?,
    onRemoveImage: (Int) -> Unit,
    onRemoveFile: (Int) -> Unit,
    onToggleThinking: () -> Unit,
    onToggleWebSearch: () -> Unit,
    onVoicePressStart: () -> Unit,
    onVoiceReleaseSend: () -> Unit,
    onVoiceCancel: () -> Unit,
    onSend: () -> Unit,
    onPasteImages: (List<AiImagePayload>, Int) -> Unit = { _, _ -> },
) {
    var showAttachMenu by remember { mutableStateOf(false) }
    var swipeCancelling by remember { mutableStateOf(false) }
    val latestOnPressStart by rememberUpdatedState(onVoicePressStart)
    val latestOnReleaseSend by rememberUpdatedState(onVoiceReleaseSend)
    val latestOnCancel by rememberUpdatedState(onVoiceCancel)

    Column(
        modifier = Modifier
            .widthIn(max = 840.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (voiceRecording || voiceRecognizing) {
            val statusText = when {
                voiceRecognizing -> "正在识别语音…"
                swipeCancelling -> "松开取消录音"
                else -> String.format(Locale.ROOT, "松开发送  %02d:%02d  上滑取消", voiceRecordingSeconds / 60, voiceRecordingSeconds % 60)
            }
            GlassSurface(
                shape = RoundedCornerShape(12.dp),
                material = GlassMaterial.CONTENT,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (swipeCancelling) MaterialTheme.colorScheme.error else LocalBrand.current.accent,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        if (capabilities.isDeepSeek) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidFilterChip(
                    selected = thinkingEnabled,
                    enabled = configured && !sending,
                    onClick = onToggleThinking,
                    modifier = Modifier.testTag(AiAssistantTags.THINKING_CHIP),
                    leadingIcon = {
                        Icon(
                            imageVector = AiSparkIcon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(if (thinkingEnabled) "深度" else "快速") },
                )
                LiquidFilterChip(
                    selected = webSearchEnabled,
                    enabled = configured && !sending,
                    onClick = onToggleWebSearch,
                    modifier = Modifier.testTag(AiAssistantTags.WEB_SEARCH_CHIP),
                    leadingIcon = {
                        Icon(
                            imageVector = AiGlobeIcon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("联网") },
                )
            }
        }

        if (attachedImages.isNotEmpty() || attachedFiles.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                attachedImages.forEachIndexed { index, img ->
                    GlassSurface(
                        shape = RoundedCornerShape(10.dp),
                        material = GlassMaterial.CONTENT,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = img.displayName.ifBlank { "图片 ${index + 1}" },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 120.dp),
                            )
                            IconButton(
                                onClick = { onRemoveImage(index) },
                                // 触控热区必须先补齐再定视觉尺寸，否则 48dp 最小热区会被 size(24dp) 压回去。
                                modifier = Modifier.minimumInteractiveComponentSize().size(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "移除图片",
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
                attachedFiles.forEachIndexed { index, file ->
                    GlassSurface(
                        shape = RoundedCornerShape(10.dp),
                        material = GlassMaterial.CONTENT,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = file.localName.ifBlank { "文件 ${index + 1}" },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 140.dp),
                            )
                            IconButton(
                                onClick = { onRemoveFile(index) },
                                // 触控热区必须先补齐再定视觉尺寸，否则 48dp 最小热区会被 size(24dp) 压回去。
                                modifier = Modifier.minimumInteractiveComponentSize().size(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "移除文件",
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val canPickFiles = capabilities.supportsFilesApi && onPickFiles != null
            val attachActions = listOfNotNull(
                onCaptureImage,
                onPickImages,
                if (canPickFiles) onPickFiles else null,
            )
            if (attachActions.isNotEmpty()) {
                Box {
                    GlassTopBarIconButton(
                        onClick = {
                            if (attachActions.size > 1) {
                                showAttachMenu = true
                            } else {
                                attachActions.first().invoke()
                            }
                        },
                        enabled = configured && !sending,
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "添加附件")
                    }
                    DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = { showAttachMenu = false },
                    ) {
                        if (onCaptureImage != null) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = AiCameraIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                text = { Text("拍照") },
                                onClick = {
                                    showAttachMenu = false
                                    onCaptureImage()
                                },
                            )
                        }
                        if (onPickImages != null) {
                            DropdownMenuItem(
                                text = { Text("相册图片") },
                                onClick = {
                                    showAttachMenu = false
                                    onPickImages()
                                },
                            )
                        }
                        if (canPickFiles) {
                            DropdownMenuItem(
                                text = { Text("文档文件") },
                                onClick = {
                                    showAttachMenu = false
                                    onPickFiles()
                                },
                            )
                        }
                    }
                }
            }
            LiquidOutlinedTextField(
                value = inputText,
                onValueChange = onInputTextChange,
                placeholder = { Text("输入问题或指令") },
                maxLines = 4,
                modifier = Modifier
                    .weight(1f)
                    .aiRichImagePasteReceiver(
                        enabled = configured && !sending,
                        maxRemainingImages = (AiAssistantViewModel.MAX_ATTACHED_IMAGES - attachedImages.size)
                            .coerceAtLeast(0),
                        onImagesAdded = onPasteImages,
                    )
                    .testTag(AiAssistantTags.INPUT_FIELD),
            )

            val showMic = inputText.isBlank() &&
                attachedImages.isEmpty() &&
                attachedFiles.isEmpty() &&
                asrEngine != VoiceAsrEngine.NONE
            if (showMic) {
                val micEnabled = configured && !sending && !voiceRecognizing
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (voiceRecording) {
                        if (swipeCancelling) MaterialTheme.colorScheme.errorContainer else LocalBrand.current.accent
                    } else {
                        LocalBrand.current.accent.copy(alpha = if (micEnabled) 0.9f else 0.35f)
                    },
                    modifier = Modifier
                        .size(width = 56.dp, height = 48.dp)
                        .testTag(AiAssistantTags.MIC_BUTTON)
                        .pointerInput(micEnabled) {
                            if (!micEnabled) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val startY = down.position.y
                                swipeCancelling = false
                                latestOnPressStart()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (swipeCancelling) {
                                            latestOnCancel()
                                        } else {
                                            latestOnReleaseSend()
                                        }
                                        swipeCancelling = false
                                        break
                                    }
                                    swipeCancelling = (change.position.y - startY) < -90f
                                }
                            }
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (voiceRecognizing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                imageVector = AiMicIcon,
                                contentDescription = "按住说话",
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            } else {
                LiquidButton(
                    onClick = onSend,
                    enabled = configured && !sending && (inputText.isNotBlank() || attachedImages.isNotEmpty() || attachedFiles.isNotEmpty()),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag(AiAssistantTags.SEND_BUTTON),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
                }
            }
        }
    }
}

@Composable
private fun EditAndResendDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var draft by remember(initialText) { mutableStateOf(initialText) }
    LiquidAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑后重发", style = MaterialTheme.typography.titleLarge) },
        text = {
            LiquidOutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(draft) },
                enabled = draft.isNotBlank(),
            ) {
                Text("重发")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun VoiceChatOverlay(
    state: VoiceChatState,
    subtitle: String,
    recordingSeconds: Int,
    pendingMessage: AssistantChatItem?,
    speechRate: Float = 1.0f,
    autoStopOnSilence: Boolean = true,
    onSpeechRateChange: (Float) -> Unit = {},
    onAutoStopOnSilenceChange: (Boolean) -> Unit = {},
    onToggleTurn: () -> Unit,
    onConfirmAction: (String, String) -> Unit,
    onCancelAction: (String, String) -> Unit,
    onExit: () -> Unit,
) {
    val brand = LocalBrand.current
    val nextRate = when {
        kotlin.math.abs(speechRate - 1.0f) < 0.05f -> 1.25f
        kotlin.math.abs(speechRate - 1.25f) < 0.05f -> 1.5f
        else -> 1.0f
    }
    val rateText = when {
        kotlin.math.abs(speechRate - 1.25f) < 0.05f -> "1.25x"
        kotlin.math.abs(speechRate - 1.5f) < 0.05f -> "1.5x"
        else -> "1.0x"
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "语音对话",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiquidFilterChip(
                        selected = false,
                        onClick = { onSpeechRateChange(nextRate) },
                        label = { Text(rateText) },
                    )
                    LiquidFilterChip(
                        selected = autoStopOnSilence,
                        onClick = { onAutoStopOnSilenceChange(!autoStopOnSilence) },
                        label = { Text("自动判停") },
                    )
                    GlassTopBarIconButton(onClick = onExit) {
                        Icon(Icons.Filled.Close, contentDescription = "退出语音对话")
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            val stateLabel = when (state) {
                VoiceChatState.IDLE -> "点击下方开始说话"
                VoiceChatState.LISTENING -> String.format(Locale.ROOT, "聆听中  %02d:%02d", recordingSeconds / 60, recordingSeconds % 60)
                VoiceChatState.THINKING -> "思考中…"
                VoiceChatState.SPEAKING -> "正在朗读回复"
            }
            Text(
                text = stateLabel,
                style = MaterialTheme.typography.titleSmall,
                color = brand.accent,
            )

            Spacer(Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (subtitle.isNotBlank()) {
                        AssistantFormattedText(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    pendingMessage?.pendingActions?.forEach { action ->
                        AssistantActionCard(
                            action = action,
                            onConfirm = { onConfirmAction(pendingMessage.id, action.id) },
                            onCancel = { onCancelAction(pendingMessage.id, action.id) },
                            onUndo = {},
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 录音态底色是 error，其余是强调色；墨色必须跟着底色走，不能统一用 onPrimary。
            val voiceActionInk = when (state) {
                VoiceChatState.LISTENING -> MaterialTheme.colorScheme.onError
                VoiceChatState.THINKING, VoiceChatState.SPEAKING, VoiceChatState.IDLE -> brand.onBrand
            }

            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(
                        when (state) {
                            VoiceChatState.LISTENING -> MaterialTheme.colorScheme.error
                            VoiceChatState.THINKING, VoiceChatState.SPEAKING -> brand.accent.copy(alpha = 0.75f)
                            VoiceChatState.IDLE -> brand.accent
                        },
                    )
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = when (state) {
                            VoiceChatState.IDLE -> "开始语音对话"
                            VoiceChatState.LISTENING -> "结束录音并发送"
                            VoiceChatState.THINKING -> "取消本次语音请求"
                            VoiceChatState.SPEAKING -> "停止播报"
                        }
                    }
                    .clickable(onClick = onToggleTurn),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when (state) {
                        VoiceChatState.IDLE -> AiMicIcon
                        VoiceChatState.LISTENING -> Icons.AutoMirrored.Filled.Send
                        VoiceChatState.THINKING, VoiceChatState.SPEAKING -> Icons.Filled.Close
                    },
                    contentDescription = null,
                    tint = voiceActionInk,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("iyango_ai_message", text))
}

private fun navigateForToolTrace(
    context: Context,
    toolName: String,
    onOpenRoute: (String) -> Unit,
) {
    when (toolName) {
        "get_schedule",
        "search_courses",
        "check_schedule_conflicts",
        "propose_add_course",
        "propose_edit_course",
        "propose_delete_course",
        "propose_adjust_course",
        -> openMainTabUri(context, "schedule")

        "get_grades_summary",
        "simulate_gpa",
        "refresh_school_data",
        -> openMainTabUri(context, "grades")

        "get_credit_progress" -> onOpenRoute("creditprogress")

        "get_upcoming_exams",
        "propose_add_exam",
        "propose_edit_exam",
        "propose_delete_exam",
        -> onOpenRoute("exams")

        "find_free_classrooms" -> onOpenRoute("classroom")
        "get_semester_summary" -> onOpenRoute("semestersummary")
        "find_common_free_time" -> onOpenRoute("timetablecompare")
        "list_timetables", "propose_switch_timetable" -> onOpenRoute("timetable")
        "propose_set_reminder", "propose_sync_calendar", "propose_set_auto_silent" -> onOpenRoute("reminder")
    }
}

@Composable
private fun AiPreferencesBottomSheet(
    campusProfile: AiCampusProfile,
    voiceSpeechRate: Float,
    voiceAutoStopOnSilence: Boolean,
    onSaveCampusProfile: (AiCampusProfile) -> Unit,
    onClearCampusProfile: () -> Unit,
    onVoiceSpeechRateChange: (Float) -> Unit,
    onVoiceAutoStopOnSilenceChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var campus by remember(campusProfile) { mutableStateOf(campusProfile.campus) }
    var major by remember(campusProfile) { mutableStateOf(campusProfile.major) }
    var targetGpa by remember(campusProfile) { mutableStateOf(campusProfile.targetGpa) }
    var buildings by remember(campusProfile) { mutableStateOf(campusProfile.preferredBuildings) }
    var note by remember(campusProfile) { mutableStateOf(campusProfile.note) }

    LiquidModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassOverlayHeader(
                title = "助理偏好",
                actions = {
                    GlassTopBarIconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭")
                    }
                },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("语音", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("朗读倍速", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1.0f to "1.0x", 1.25f to "1.25x", 1.5f to "1.5x").forEach { (rate, label) ->
                            LiquidFilterChip(
                                selected = kotlin.math.abs(voiceSpeechRate - rate) < 0.05f,
                                onClick = { onVoiceSpeechRateChange(rate) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("说完自动发送", style = MaterialTheme.typography.bodyMedium)
                    LiquidToggle(
                        checked = voiceAutoStopOnSilence,
                        onCheckedChange = onVoiceAutoStopOnSilenceChange,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Text("本机校园档案", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

                LiquidOutlinedTextField(
                    value = campus,
                    onValueChange = { campus = it.take(40) },
                    label = { Text("校区") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LiquidOutlinedTextField(
                    value = major,
                    onValueChange = { major = it.take(40) },
                    label = { Text("学院专业") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LiquidOutlinedTextField(
                    value = targetGpa,
                    onValueChange = { targetGpa = it.take(20) },
                    label = { Text("目标绩点") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LiquidOutlinedTextField(
                    value = buildings,
                    onValueChange = { buildings = it.take(60) },
                    label = { Text("偏好教学楼") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LiquidOutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("个人备注") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!campusProfile.isEmpty) {
                        LiquidOutlinedButton(
                            onClick = {
                                onClearCampusProfile()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("清空") }
                    }
                    LiquidButton(
                        onClick = {
                            onSaveCampusProfile(
                                AiCampusProfile(
                                    campus = campus,
                                    major = major,
                                    targetGpa = targetGpa,
                                    preferredBuildings = buildings,
                                    note = note,
                                ),
                            )
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("保存档案") }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun AiCustomShortcutsBottomSheet(
    shortcuts: List<AiCustomShortcut>,
    onSaveShortcut: (AiCustomShortcut) -> Unit,
    onDeleteShortcut: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var editingId by remember { mutableStateOf("") }
    var labelDraft by remember { mutableStateOf("") }
    var promptDraft by remember { mutableStateOf("") }

    LiquidModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlassOverlayHeader(
                title = "自定义指令",
                actions = {
                    GlassTopBarIconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭")
                    }
                },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                shortcuts.forEach { item ->
                    GlassSurface(
                        shape = RoundedCornerShape(12.dp),
                        material = GlassMaterial.CONTENT,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingId = item.id
                                labelDraft = item.label
                                promptDraft = item.prompt
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(
                                    item.prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (editingId == item.id) {
                                        editingId = ""
                                        labelDraft = ""
                                        promptDraft = ""
                                    }
                                    onDeleteShortcut(item.id)
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "删除指令",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                LiquidOutlinedTextField(
                    value = labelDraft,
                    onValueChange = { labelDraft = it.take(16) },
                    label = { Text("按钮名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LiquidOutlinedTextField(
                    value = promptDraft,
                    onValueChange = { promptDraft = it.take(300) },
                    label = { Text("发送内容") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (editingId.isNotEmpty()) {
                        LiquidOutlinedButton(
                            onClick = {
                                editingId = ""
                                labelDraft = ""
                                promptDraft = ""
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("取消编辑") }
                    }
                    LiquidButton(
                        onClick = {
                            onSaveShortcut(
                                AiCustomShortcut(
                                    id = editingId,
                                    label = labelDraft,
                                    prompt = promptDraft,
                                ),
                            )
                            editingId = ""
                            labelDraft = ""
                            promptDraft = ""
                        },
                        enabled = labelDraft.isNotBlank() && promptDraft.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    ) { Text(if (editingId.isNotEmpty()) "更新指令" else "添加指令") }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private fun openMainTabUri(context: Context, tab: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("iyango://open/$tab")).apply {
        setPackage(context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
    runCatching { context.startActivity(intent) }
}

private fun openSafeExternalUrl(context: Context, rawUrl: String) {
    val uri = runCatching { Uri.parse(rawUrl.trim()) }.getOrNull() ?: return
    val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
    if (scheme != "http" && scheme != "https") return
    val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

