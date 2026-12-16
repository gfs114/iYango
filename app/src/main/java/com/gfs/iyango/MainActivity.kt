package com.gfs.iyango

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.gfs.iyango.core.domain.AiAssistantShareBus
import com.gfs.iyango.core.domain.AiAssistantSharePayload
import com.gfs.iyango.core.domain.AiFileAttachment
import com.gfs.iyango.core.domain.AiImagePayload
import com.gfs.iyango.core.domain.AppAppearanceSnapshot
import com.gfs.iyango.core.domain.ExternalScheduleImportBus
import com.gfs.iyango.core.domain.ExternalScheduleImportPayload
import com.gfs.iyango.core.domain.NfcTagPayloads
import com.gfs.iyango.core.domain.OnboardingPort
import com.gfs.iyango.core.domain.ProcessTextDestination
import com.gfs.iyango.core.domain.ProcessTextDispatch
import com.gfs.iyango.core.domain.ScheduleShareCodec
import com.gfs.iyango.core.domain.ThemeMode
import com.gfs.iyango.core.domain.WhatsNewPort

import com.gfs.iyango.feature.main.IYangoMainApp
import com.gfs.iyango.platform.android.AndroidGradeNotificationPlatform
import com.gfs.iyango.platform.android.LaunchIntents
import com.gfs.iyango.platform.android.ReminderIntents
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 主 Activity 入口（多 Activity 架构 P2）：承载今日/课表/成绩/我的四个主 Tab。
 *
 * 二级/三级页改由 [SecondaryPageActivity] 经 [SecondaryPageLauncher.open] 拉起，
 * 压入系统 Activity 任务栈以启用原生跨 Activity 预测性返回；主壳常态不再
 * 注册页面级返回拦截（[IYangoMainApp] 已移除 MainTabBackHandler），四个主 Tab
 * 直接放行给系统 `TYPE_RETURN_TO_HOME`。
 *
 * 回前台刷新 / 提醒复核 / 检查更新已迁至 [IYangoApplication] 的进程级
 * 前台判定，本类不再在 onStart 重复触发。
 *
 * 外部入口（通知/小组件/快捷方式 `iyango://open/<target>`）解析后经
 * [SecondaryPageLauncher] 或页签切换消费，各参数均按白名单校验。
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var whatsNew: WhatsNewPort

    @Inject
    lateinit var onboarding: OnboardingPort

    private val splashHandoff = SplashLogoHandoff()

    /** 通知点击待跳转课程；Compose 消费后清空。 */
    private val pendingCourseId = MutableStateFlow<Long?>(null)

    /** 组件/快捷入口待切换页签；Compose 消费后清空。 */
    private val pendingTab = MutableStateFlow<Int?>(null)

    /** 组件/快捷入口待打开的次级页路由；Compose 消费后清空。 */
    private val pendingRoute = MutableStateFlow<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNavigationIntent(intent)
    }

    /**
     * 统一解析外部入口：课程 > 次级页路由 > 页签。
     *
     * 组件与快捷入口走 `iyango://open/<target>`，各参数均按白名单校验，
     * 未知目标直接丢弃，不改变当前页面。
     */
    private fun consumeNavigationIntent(intent: Intent?) {
        val gradeNotifId = intent?.getIntExtra(AndroidGradeNotificationPlatform.EXTRA_NOTIFICATION_ID, 0) ?: 0
        if (gradeNotifId != 0) {
            AndroidGradeNotificationPlatform.dismissNotification(this, gradeNotifId)
            intent?.removeExtra(AndroidGradeNotificationPlatform.EXTRA_NOTIFICATION_ID)
        }
        if (intent?.action == Intent.ACTION_PROCESS_TEXT) {
            val rawText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            intent.action = null
            intent.removeExtra(Intent.EXTRA_PROCESS_TEXT)
            when (val destination = ProcessTextDispatch.classify(rawText)) {
                is ProcessTextDestination.ImportToken -> {
                    ExternalScheduleImportBus.offer(
                        ExternalScheduleImportPayload(
                            fileName = "process_text.txt",
                            bytes = ByteArray(0),
                            rawSharedText = destination.text,
                        ),
                    )
                    pendingRoute.value = "importexport"
                }
                is ProcessTextDestination.AskAi -> {
                    AiAssistantShareBus.offer(AiAssistantSharePayload(text = destination.text))
                    pendingRoute.value = "aiassistant"
                }
                null -> Unit
            }
            return
        }
        val isShareToAi = intent?.component?.className?.endsWith("ShareToAiAssistantActivity") == true
        if (isShareToAi) {
            val sharedText = (intent?.getStringExtra(Intent.EXTRA_TEXT)
                ?: intent?.getStringExtra(Intent.EXTRA_SUBJECT)).orEmpty().trim()
            val streamUris = extractSharedStreamUris(intent)
            intent?.action = null
            intent?.data = null
            intent?.removeExtra(Intent.EXTRA_TEXT)
            intent?.removeExtra(Intent.EXTRA_SUBJECT)
            intent?.removeExtra(Intent.EXTRA_STREAM)
            lifecycleScope.launch(Dispatchers.IO) {
                val images = mutableListOf<AiImagePayload>()
                val files = mutableListOf<AiFileAttachment>()
                for (uri in streamUris) {
                    val mime = runCatching { contentResolver.getType(uri).orEmpty() }.getOrDefault("")
                    val name = resolveDisplayName(uri, fallback = "")
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val isImage = mime.startsWith("image/") || ext in SHARE_IMAGE_EXTENSIONS
                    if (isImage) {
                        if (images.size < 3) {
                            compressSharedImageUri(uri, name)?.let { images += it }
                        }
                    } else if (files.size < 3) {
                        readSharedAiFile(uri, name, mime)?.let { files += it }
                    }
                }
                if (sharedText.isNotEmpty() || images.isNotEmpty() || files.isNotEmpty()) {
                    AiAssistantShareBus.offer(
                        AiAssistantSharePayload(
                            text = sharedText,
                            images = images,
                            files = files,
                        ),
                    )
                    withContext(Dispatchers.Main) {
                        pendingRoute.value = "aiassistant"
                    }
                }
            }
            return
        }
        val externalUri = extractExternalScheduleUri(intent)
        if (externalUri != null) {
            intent?.action = null
            intent?.data = null
            lifecycleScope.launch(Dispatchers.IO) {
                val bytes = readCappedBytes(externalUri)
                if (bytes != null) {
                    val fileName = resolveDisplayName(externalUri, fallback = "schedule")
                    ExternalScheduleImportBus.offer(ExternalScheduleImportPayload(fileName, bytes))
                    withContext(Dispatchers.Main) {
                        pendingRoute.value = "importexport"
                    }
                }
            }
            return
        }
        val sharedScheduleText = intent?.takeIf { it.action == Intent.ACTION_SEND }
            ?.getStringExtra(Intent.EXTRA_TEXT)
            ?.trim()
            .orEmpty()
        if (sharedScheduleText.isNotEmpty() &&
            ScheduleShareCodec.containsPotentialToken(sharedScheduleText)
        ) {
            intent?.action = null
            intent?.removeExtra(Intent.EXTRA_TEXT)
            ExternalScheduleImportBus.offer(
                ExternalScheduleImportPayload(
                    fileName = "shared.txt",
                    bytes = ByteArray(0),
                    rawSharedText = sharedScheduleText,
                ),
            )
            pendingRoute.value = "importexport"
            return
        }
        val nfcScheduleToken = extractNfcScheduleToken(intent)
        if (nfcScheduleToken != null) {
            intent?.action = null
            intent?.removeExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            ExternalScheduleImportBus.offer(
                ExternalScheduleImportPayload(
                    fileName = "nfc_schedule.txt",
                    bytes = ByteArray(0),
                    rawSharedText = nfcScheduleToken,
                ),
            )
            pendingRoute.value = "importexport"
            return
        }
        val parsed = consumeExternalIntent(intent) ?: return
        parsed.courseId?.let { pendingCourseId.value = it }
        parsed.route?.let { pendingRoute.value = it }
        parsed.tab?.let { pendingTab.value = it }
    }

    private fun extractExternalScheduleUri(intent: Intent?): Uri? {
        if (intent == null) return null
        val candidate = when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return null
                if (uri.scheme == LaunchIntents.URI_SCHEME) null else uri
            }
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val extraStream = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
                extraStream ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            else -> null
        }
        return candidate?.takeIf(::isExternalContentUri)
    }

    private fun extractSharedStreamUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        val candidates = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(extractSingleStreamUri(intent))
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!list.isNullOrEmpty()) {
                    list
                } else {
                    val clip = intent.clipData ?: return emptyList()
                    (0 until clip.itemCount).mapNotNull { clip.getItemAt(it)?.uri }
                }
            }
            else -> emptyList()
        }
        return candidates.filter(::isExternalContentUri)
    }

    private fun extractSingleStreamUri(intent: Intent): Uri? {
        @Suppress("DEPRECATION")
        val extraStream = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
        return extraStream ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
    }

    private fun readSharedAiFile(uri: Uri, resolvedName: String, resolvedMime: String): AiFileAttachment? {
        val name = resolvedName.ifBlank { "document.txt" }
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val effectiveMime = resolvedMime.ifBlank { guessAiMime(ext) }
        val supported = ext in SHARE_FILE_EXTENSIONS ||
            effectiveMime in SHARE_TEXT_MIMES ||
            effectiveMime in SHARE_DOC_MIMES
        if (!supported) return null
        val bytes = readCappedBytes(uri, maxBytes = 10 * 1024 * 1024) ?: return null
        if (bytes.isEmpty()) return null
        return AiFileAttachment(
            localName = name,
            mimeType = effectiveMime,
            bytes = bytes,
            sizeBytes = bytes.size.toLong(),
        )
    }

    private fun guessAiMime(ext: String): String = when (ext) {
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "md" -> "text/markdown"
        "txt" -> "text/plain"
        else -> ""
    }

    internal data class ParsedExternalTarget(
        val courseId: Long? = null,
        val route: String? = null,
        val tab: Int? = null,
    )

    companion object {
        /** 启动屏就绪保底：外观快照超过该时长仍未发射也放行，避免卡屏。 */
        internal const val SPLASH_KEEP_TIMEOUT_MS = 300L

        /** 一镜到底锚点测量等待上限：超时则直接放行并回退常规淡出。 */
        internal const val SPLASH_HANDOFF_WAIT_MS = 220L

        /** 启动屏退场淡出时长。 */
        private const val SPLASH_EXIT_FADE_MS = 180L

        /** 更新页判定的最长等待：超时按「无更新页」放行，绝不无限挂启动屏。 */
        internal const val WHATS_NEW_READY_TIMEOUT_MS = 600L

        /**
         * 启动屏停留判定：仅冷启动且未超过总超时上限时，等待主题外观快照就绪（及更新页
         * 一镜到底锚点首帧测量完成）；返回 `false` 即放行首帧绘制，避免重建/就绪/超时卡屏。
         */
        internal fun shouldKeepSplashOnScreen(
            isColdStart: Boolean,
            themeSettingsReady: Boolean,
            elapsedMs: Long,
            awaitingHandoffTarget: Boolean = false,
            preferencesReady: Boolean = true,
        ): Boolean {
            if (!isColdStart || elapsedMs > SPLASH_KEEP_TIMEOUT_MS) return false
            // 外观偏好与主题设置共用一条 DataStore 流，但首帧动画判定读的是偏好，
            // 两者都就绪才放行，避免第一帧用默认值闪一下。
            if (!themeSettingsReady || !preferencesReady) return true
            return awaitingHandoffTarget && elapsedMs <= SPLASH_HANDOFF_WAIT_MS
        }

        private val SHARE_FILE_EXTENSIONS = setOf(
            "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx",
            "txt", "md", "csv", "json", "epub", "mobi",
        )
        private val SHARE_TEXT_MIMES = setOf("text/plain", "text/markdown", "text/csv")
        private val SHARE_DOC_MIMES = setOf(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/json",
        )

        /** 从 NFC NDEF Intent 提取课表分享口令（仅接受 `application/vnd.iyango.schedule` MIME）。 */
        internal fun extractNfcScheduleToken(intent: Intent?): String? {
            if (intent?.action != NfcAdapter.ACTION_NDEF_DISCOVERED) return null
            val rawMessages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            } ?: return null
            val expectedMime = NfcTagPayloads.SCHEDULE_MIME_TYPE.toByteArray(Charsets.US_ASCII)
            for (raw in rawMessages) {
                val msg = raw as? NdefMessage ?: continue
                for (record in msg.records) {
                    if (record.type.contentEquals(expectedMime)) {
                        val token = record.payload.toString(Charsets.UTF_8).trim()
                        if (token.isNotEmpty() && ScheduleShareCodec.containsPotentialToken(token)) {
                            return token
                        }
                    }
                }
            }
            return null
        }

        /** 解析并消费外部入口 Intent；白名单外 URI/Extra 均丢弃，并在消费后清除防止旋转重放。 */
        internal fun consumeExternalIntent(intent: Intent?): ParsedExternalTarget? {
            if (intent == null) return null
            var courseIdResult: Long? = null
            val courseId = intent.getLongExtra(ReminderIntents.EXTRA_COURSE_ID, 0L)
            if (courseId > 0) {
                courseIdResult = courseId
                intent.removeExtra(ReminderIntents.EXTRA_COURSE_ID)
            }

            val children = intent.data?.takeIf {
                it.scheme == LaunchIntents.URI_SCHEME && it.host == LaunchIntents.URI_HOST
            }?.pathSegments
            val uriRoute = children?.firstOrNull()?.takeIf { it in LaunchIntents.ROUTES }
            val uriTab = uriRoute?.takeIf { it in LaunchIntents.TAB_ROUTES }
                ?.let { LaunchIntents.TAB_ROUTES.indexOf(it) }

            val extraRoute = intent.getStringExtra(LaunchIntents.EXTRA_TARGET_ROUTE)
                ?.takeIf { it in LaunchIntents.ROUTES }
            val extraTab = intent.getIntExtra(LaunchIntents.EXTRA_TARGET_TAB, -1)
                .takeIf { it in LaunchIntents.TAB_ROUTES.indices }

            // 次级页（如 shortcut 里的课表管理）优先于页签；页签路由本身仍按页签处理。
            val route = extraRoute ?: uriRoute
            if (route != null && route !in LaunchIntents.TAB_ROUTES && courseId <= 0) {
                intent.removeExtra(LaunchIntents.EXTRA_TARGET_ROUTE)
                if (uriRoute != null) intent.data = null
                return ParsedExternalTarget(courseId = courseIdResult, route = route)
            }
            val tab = extraTab
                ?: uriTab
                ?: route?.takeIf { it in LaunchIntents.TAB_ROUTES }?.let { LaunchIntents.TAB_ROUTES.indexOf(it) }
            if (tab != null && courseId <= 0) {
                intent.removeExtra(LaunchIntents.EXTRA_TARGET_TAB)
                if (uriRoute != null) intent.data = null
                return ParsedExternalTarget(courseId = courseIdResult, tab = tab)
            }
            return if (courseIdResult != null) ParsedExternalTarget(courseId = courseIdResult) else null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // SplashScreen 必须在 super.onCreate 之前安装；Hilt 注入在 super.onCreate 期间完成。
        val splash = installSplashScreen()
        val splashAnchorElapsed = SystemClock.elapsedRealtime()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val isColdStart = savedInstanceState == null
        val isExternalAction = intent?.component?.className?.endsWith("ShareToAiAssistantActivity") == true ||
            intent?.action == Intent.ACTION_PROCESS_TEXT
        if (isColdStart) consumeNavigationIntent(intent)
        val hasExternalLaunchTarget = isExternalAction ||
            pendingRoute.value != null ||
            pendingTab.value != null ||
            pendingCourseId.value != null

        var hasSyncWhatsNew by mutableStateOf(false)
        var hasSyncOnboarding by mutableStateOf(false)
        var launchWhatsNewReady by mutableStateOf(!isColdStart)
        if (isColdStart) {
            lifecycleScope.launch {
                // 必须在 whatsNew 之前评估 onboarding，避免全新安装时 whats_new 先写入
                // last_seen_version_code 导致误判为老用户；异常不能阻塞启动屏退出。
                hasSyncOnboarding = runCatching {
                    onboarding.evaluateSyncOnLaunch(hasExternalLaunchTarget = hasExternalLaunchTarget)
                }.getOrDefault(false)
                hasSyncWhatsNew = runCatching { whatsNew.evaluateSyncOnLaunch() != null }.getOrDefault(false)
                launchWhatsNewReady = true
                runCatching { whatsNew.resolveRemoteFallbackIfNeeded() }
            }
        }
        fun shouldArmSplashHandoff(): Boolean = (hasSyncWhatsNew || hasSyncOnboarding) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            AppAppearanceSnapshot.appPreferences.animationsEnabled

        splash.setKeepOnScreenCondition {
            if (isColdStart && !launchWhatsNewReady &&
                SystemClock.elapsedRealtime() - splashAnchorElapsed < WHATS_NEW_READY_TIMEOUT_MS
            ) {
                true
            } else {
                shouldKeepSplashOnScreen(
                    isColdStart = isColdStart,
                    themeSettingsReady = AppAppearanceSnapshot.themeSettingsReady,
                    elapsedMs = SystemClock.elapsedRealtime() - splashAnchorElapsed,
                    awaitingHandoffTarget = shouldArmSplashHandoff() && splashHandoff.targetIconBounds == null,
                    preferencesReady = AppAppearanceSnapshot.preferencesReady,
                )
            }
        }
        if (isColdStart) {
            splash.setOnExitAnimationListener { provider ->
                var removed = false
                fun finishSplash() {
                    if (removed) return
                    removed = true
                    provider.remove()
                    // 部分系统移除 Splash 窗口后会重置边到边状态，清理完成后重申一次；
                    // 但裸调 enableEdgeToEdge 会把状态栏图标冲回系统色，必须立刻按应用内
                    // 实际生效的明暗再校正一次。
                    enableEdgeToEdge()
                    applySystemBarAppearance(isDark = resolveCurrentDarkTheme())
                }
                val handedOff = shouldArmSplashHandoff() &&
                    AppAppearanceSnapshot.appPreferences.animationsEnabled &&
                    splashHandoff.animate(
                        provider = provider,
                        density = resources.displayMetrics.density,
                        durationMs = SplashLogoHandoff.DEFAULT_DURATION_MS,
                        onComplete = ::finishSplash,
                    )
                if (!handedOff) {
                    splashHandoff.resetImmediate()
                    // 用户关闭界面动画时直接移除启动屏，不再播淡出。
                    if (!AppAppearanceSnapshot.appPreferences.animationsEnabled) {
                        finishSplash()
                    } else {
                        provider.view.animate()
                            .alpha(0f)
                            .setDuration(SPLASH_EXIT_FADE_MS)
                            .setListener(
                                object : android.animation.AnimatorListenerAdapter() {
                                    override fun onAnimationEnd(animation: android.animation.Animator) = finishSplash()
                                    override fun onAnimationCancel(animation: android.animation.Animator) = finishSplash()
                                },
                            )
                            .start()
                    }
                }
            }
        } else {
            splashHandoff.resetImmediate()
        }

        setContent {
            IYangoActivityHost { settings, onThemeSettingsChange ->
                val pendingCourse by pendingCourseId.collectAsStateWithLifecycle()
                val pendingTabState by pendingTab.collectAsStateWithLifecycle()
                val pendingRouteState by pendingRoute.collectAsStateWithLifecycle()
                IYangoMainApp(
                    themeSettings = settings,
                    onThemeSettingsChange = onThemeSettingsChange,
                    onOpenRoute = { route -> SecondaryPageLauncher.open(this@MainActivity, route) },
                    pendingCourseId = pendingCourse,
                    onPendingCourseConsumed = { pendingCourseId.value = null },
                    pendingTab = pendingTabState,
                    onPendingTabConsumed = { pendingTab.value = null },
                    pendingRoute = pendingRouteState,
                    onPendingRouteConsumed = { pendingRoute.value = null },
                    whatsNewSplashHandoffArmed = shouldArmSplashHandoff(),
                    whatsNewIconAlpha = { splashHandoff.targetIconAlpha.floatValue },
                    whatsNewContentProgress = { splashHandoff.contentProgress.floatValue },
                    onWhatsNewIconBoundsChanged = { splashHandoff.targetIconBounds = it },
                )
            }
        }
        installContentDropTarget()
    }

    /** 当前实际生效的明暗：应用内强制模式优先，跟随系统时读 Configuration。 */
    private fun resolveCurrentDarkTheme(): Boolean = when (AppAppearanceSnapshot.themeSettings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    /** 系统栏图标明暗跟随应用内主题，避免启动屏退场后回到系统默认色。 */
    private fun applySystemBarAppearance(isDark: Boolean) {
        val window = window ?: return
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }
}
