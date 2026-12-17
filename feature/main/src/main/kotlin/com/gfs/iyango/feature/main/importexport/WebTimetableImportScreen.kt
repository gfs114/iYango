@file:OptIn(ExperimentalMaterial3Api::class)

package com.gfs.iyango.feature.main.importexport

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsPromptResult
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.gfs.iyango.core.designsystem.component.SectionCard
import com.gfs.iyango.core.designsystem.liquidglass.LiquidAlertDialog
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.domain.YguWebConfig
import com.gfs.iyango.core.domain.YguWebNavigationPolicy
import com.gfs.iyango.core.domain.YguWebSyncAction
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 阳光学院官方网页无痕课表导入页（原生 Android [WebView]）。
 *
 * - 使用原生 Material 3 [Scaffold] 与不透明顶/底栏，绝不用 `layerBackdrop` 离屏图层包裹
 *   硬件合成的 Chromium [WebView]，避免 Android HWUI `WebViewFunctor` 重录闪屏；
 * - 严格域锁定 `https://jwgl.ygu.edu.cn/jsxsd/...`，无 `JavascriptInterface`；
 * - 打开前、提取切预览前、离页销毁时三处全量清空 Cookie / WebStorage / 缓存与历史，
 *   绝不保存任何教务登录会话；
 * - 复用 [ImportPreviewArea] 完成课表筛选与本地落库。
 */
@Composable
fun WebTimetableImportScreen(
    onBack: () -> Unit,
    viewModel: WebTimetableImportViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val surfaceArgb = MaterialTheme.colorScheme.background.toArgb()

    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val webSessionKey by viewModel.webSessionKey.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val warnings by viewModel.warnings.collectAsStateWithLifecycle()
    val detectedTerm by viewModel.detectedTerm.collectAsStateWithLifecycle()
    val detectedCurrentWeek by viewModel.detectedCurrentWeek.collectAsStateWithLifecycle()
    val selectedCampusCode by viewModel.selectedCampusCode.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val targetId by viewModel.targetId.collectAsStateWithLifecycle()
    val targetInfo by viewModel.targetInfo.collectAsStateWithLifecycle()
    val selectedKeys by viewModel.selectedKeys.collectAsStateWithLifecycle()
    val applySemester by viewModel.applySemester.collectAsStateWithLifecycle()
    val semesterStartDate by viewModel.semesterStartDate.collectAsStateWithLifecycle()
    val semesterTotalWeeks by viewModel.semesterTotalWeeks.collectAsStateWithLifecycle()
    val applyTimeSlots by viewModel.applyTimeSlots.collectAsStateWithLifecycle()
    val applyDisplayConfig by viewModel.applyDisplayConfig.collectAsStateWithLifecycle()
    val localTimetables by viewModel.localTimetables.collectAsStateWithLifecycle()
    val confirmDuplicate by viewModel.confirmDuplicate.collectAsStateWithLifecycle()
    val doneMessage by viewModel.doneMessage.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()

    var lastDoneHaptic by rememberSaveable { mutableStateOf(doneMessage) }
    var lastErrorHaptic by rememberSaveable { mutableStateOf(error) }
    LaunchedEffect(doneMessage) {
        if (doneMessage != null && doneMessage != lastDoneHaptic) {
            haptics.perform(AppHaptic.CONFIRM)
        }
        lastDoneHaptic = doneMessage
    }
    LaunchedEffect(error) {
        if (error != null && error != lastErrorHaptic) {
            haptics.perform(AppHaptic.REJECT)
        }
        lastErrorHaptic = error
    }

    // 预加载两份只读 JS 采集脚本（受 64 KB 上限保护）。
    var metadataScript by remember { mutableStateOf<String?>(null) }
    var timetableScript by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            Pair(
                loadBoundedAssetScript(context, YguWebConfig.ASSET_METADATA_SCRIPT),
                loadBoundedAssetScript(context, YguWebConfig.ASSET_CURRENT_TIMETABLE_SCRIPT),
            )
        }
        metadataScript = loaded.first
        timetableScript = loaded.second
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }

    val generation = remember { AtomicInteger(0) }
    var retryJob by remember { mutableStateOf<Job?>(null) }
    var timeoutJob by remember { mutableStateOf<Job?>(null) }

    fun cancelPendingWebOps() {
        generation.incrementAndGet()
        retryJob?.cancel()
        retryJob = null
        timeoutJob?.cancel()
        timeoutJob = null
    }

    fun triggerExtract(webView: WebView, schoolTerm: String?) {
        val script = timetableScript
        if (script.isNullOrEmpty()) {
            viewModel.onExtractionFailed("当前课表读取组件暂时不可用，请重试")
            return
        }
        val sourceUrl = webView.url.orEmpty()
        if (!YguWebNavigationPolicy.allowsNavigation(sourceUrl)) {
            viewModel.onExtractionFailed("请在阳光学院教务系统打开课表后重试")
            return
        }
        cancelPendingWebOps()
        val token = generation.get()
        viewModel.beginExtracting()
        timeoutJob = scope.launch {
            delay(YguWebConfig.EXTRACT_TIMEOUT_MS)
            if (generation.get() == token) {
                cancelPendingWebOps()
                viewModel.onExtractionFailed("读取当前页面超时，请等待课表加载后重试")
            }
        }
        webView.evaluateJavascript(script) { raw ->
            if (generation.get() != token) return@evaluateJavascript
            timeoutJob?.cancel()
            timeoutJob = null
            if (webView.url.orEmpty() != sourceUrl) {
                viewModel.onExtractionFailed("页面已变化，请在阳光学院教务系统打开课表后重试")
                return@evaluateJavascript
            }
            viewModel.onCurrentPageExtracted(raw.orEmpty(), schoolTerm)
        }
    }

    fun triggerManualRead(webView: WebView) {
        if (phase != WebImportPhase.BROWSING || busy) return
        val sourceUrl = webView.url.orEmpty()
        if (!YguWebNavigationPolicy.allowsNavigation(sourceUrl)) {
            viewModel.onExtractionFailed("请在阳光学院教务系统打开课表后重试")
            return
        }
        val metaScript = metadataScript
        if (metaScript.isNullOrEmpty()) {
            triggerExtract(webView, schoolTerm = null)
            return
        }
        cancelPendingWebOps()
        val token = generation.get()
        viewModel.beginExtracting("正在识别当前页面")
        webView.evaluateJavascript(metaScript) { raw ->
            if (generation.get() != token) return@evaluateJavascript
            if (webView.url.orEmpty() != sourceUrl) {
                viewModel.onExtractionFailed("页面已变化，请等待课表加载后重试")
                return@evaluateJavascript
            }
            val meta = viewModel.decodeManualMetadata(raw.orEmpty())
            when {
                meta.status == "home" -> {
                    viewModel.onNavigationStarted()
                    webView.loadUrl(YguWebConfig.COURSE_ENTRY_ALL_WEEKS)
                }
                meta.status == "login" -> {
                    viewModel.onExtractionFailed("请先在官方页面完成登录")
                }
                meta.status == "timetable" && !meta.allWeeks &&
                    YguWebNavigationPolicy.isValidCourseEntryNavigateUrl(meta.navigateUrl) -> {
                    viewModel.onNavigationStarted()
                    webView.loadUrl(meta.navigateUrl)
                }
                else -> {
                    triggerExtract(webView, meta.schoolTerm.ifBlank { null })
                }
            }
        }
    }

    fun scheduleAutoInspect(webView: WebView, attempt: Int) {
        if (phase != WebImportPhase.BROWSING) return
        val metaScript = metadataScript ?: return
        val sourceUrl = webView.url.orEmpty()
        if (!YguWebNavigationPolicy.allowsNavigation(sourceUrl)) return
        val token = generation.get()
        webView.evaluateJavascript(metaScript) { raw ->
            if (generation.get() != token || phase != WebImportPhase.BROWSING) return@evaluateJavascript
            if (webView.url.orEmpty() != sourceUrl) return@evaluateJavascript
            when (val action = viewModel.evaluateAutoMetadata(raw.orEmpty())) {
                is YguWebSyncAction.Navigate -> {
                    cancelPendingWebOps()
                    webView.loadUrl(action.url)
                }
                is YguWebSyncAction.Read -> {
                    triggerExtract(webView, action.metadata.schoolTerm.ifBlank { null })
                }
                YguWebSyncAction.Login -> {
                    retryJob?.cancel()
                    retryJob = null
                }
                YguWebSyncAction.Wait, YguWebSyncAction.Manual -> {
                    if (attempt < YguWebConfig.MAX_METADATA_RETRIES) {
                        retryJob?.cancel()
                        retryJob = scope.launch {
                            delay(YguWebConfig.METADATA_RETRY_DELAY_MS)
                            if (generation.get() == token && phase == WebImportPhase.BROWSING) {
                                scheduleAutoInspect(webView, attempt + 1)
                            }
                        }
                    }
                }
            }
        }
    }

    val latestOnProgress = rememberUpdatedState<(Int) -> Unit> { progress ->
        if (loadProgress != progress) {
            loadProgress = progress
        }
    }
    val latestOnCanGoBack = rememberUpdatedState<(Boolean) -> Unit> { value ->
        if (canGoBack != value) {
            canGoBack = value
        }
    }
    val latestOnNavigationStarted = rememberUpdatedState<() -> Unit> {
        cancelPendingWebOps()
        viewModel.onNavigationStarted()
    }
    val latestOnNavigationBlocked = rememberUpdatedState<() -> Unit> {
        viewModel.onNavigationBlocked()
    }
    val latestOnLoadError = rememberUpdatedState<(String) -> Unit> { msg ->
        viewModel.onWebLoadError(msg)
    }
    val latestOnPageFinished = rememberUpdatedState<(WebView) -> Unit> { view ->
        cancelPendingWebOps()
        scheduleAutoInspect(view, attempt = 0)
    }

    // 切入预览/完成态时立即取消待执行回调并彻底清空无痕 WebView 数据。
    LaunchedEffect(phase) {
        if (phase == WebImportPhase.PREVIEW || phase == WebImportPhase.DONE) {
            cancelPendingWebOps()
            webViewRef?.let { existing ->
                YguEphemeralWebStorage.teardown(existing)
                webViewRef = null
            }
            YguEphemeralWebStorage.wipeGlobal()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cancelPendingWebOps()
            webViewRef?.let { existing ->
                YguEphemeralWebStorage.teardown(existing)
                webViewRef = null
            }
            YguEphemeralWebStorage.wipeGlobal()
        }
    }

    val interceptBack = (phase == WebImportPhase.BROWSING && canGoBack) || phase == WebImportPhase.PREVIEW
    val backEventState = rememberNavigationEventState<NavigationEventInfo>(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = interceptBack,
        onBackCompleted = {
            when {
                phase == WebImportPhase.BROWSING && webViewRef?.canGoBack() == true -> {
                    webViewRef?.goBack()
                }
                phase == WebImportPhase.PREVIEW -> {
                    viewModel.reopenBrowser()
                }
            }
        },
    )

    val showingWeb = phase == WebImportPhase.BROWSING || phase == WebImportPhase.EXTRACTING

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("官方网页导入") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (showingWeb) {
                        IconButton(
                            onClick = {
                                cancelPendingWebOps()
                                viewModel.resetCoordinatorForReload()
                                webViewRef?.reload()
                            },
                            enabled = phase == WebImportPhase.BROWSING && !busy,
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "刷新网页")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        when (phase) {
            WebImportPhase.BROWSING, WebImportPhase.EXTRACTING -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .imePadding(),
                ) {
                    // WebView 尺寸保持恒定：进度条与状态条均以浮层叠加，避免高度抖动引发重排闪屏。
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        key(webSessionKey) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    createHardenedYguWebView(
                                        context = ctx,
                                        backgroundColor = surfaceArgb,
                                        onProgress = { latestOnProgress.value(it) },
                                        onCanGoBackChanged = { latestOnCanGoBack.value(it) },
                                        onNavigationStarted = { latestOnNavigationStarted.value() },
                                        onNavigationBlocked = { latestOnNavigationBlocked.value() },
                                        onLoadError = { latestOnLoadError.value(it) },
                                        onPageFinished = { latestOnPageFinished.value(it) },
                                    ).also { created ->
                                        webViewRef = created
                                        created.loadUrl(YguWebConfig.LOGIN)
                                    }
                                },
                                update = {},
                                onRelease = { released ->
                                    if (webViewRef === released) {
                                        webViewRef = null
                                    }
                                    YguEphemeralWebStorage.teardown(released)
                                },
                            )
                        }

                        if (phase == WebImportPhase.EXTRACTING || busy) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(2.dp),
                            )
                        } else if (loadProgress in 1..99) {
                            LinearProgressIndicator(
                                progress = { loadProgress / 100f },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(2.dp),
                            )
                        }

                        val bannerText = error ?: statusMessage
                        if (bannerText != null) {
                            val isError = error != null
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                tonalElevation = 3.dp,
                                shadowElevation = 2.dp,
                                color = if (isError) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .fillMaxWidth(),
                            ) {
                                Text(
                                    text = bannerText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isError) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { webViewRef?.let(::triggerManualRead) },
                                enabled = phase == WebImportPhase.BROWSING && !busy && webViewRef != null,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) {
                                Text(if (phase == WebImportPhase.EXTRACTING || busy) "解析中…" else "读取当前课表")
                            }
                        }
                    }
                }
            }

            WebImportPhase.PREVIEW -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(innerPadding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = detectedTerm?.let { "阳光学院 $it" } ?: "阳光学院作息",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = selectedCampusCode == "N",
                                    onClick = { viewModel.selectCampus("N") },
                                    label = { Text("北区作息") },
                                )
                                FilterChip(
                                    selected = selectedCampusCode == "S",
                                    onClick = { viewModel.selectCampus("S") },
                                    label = { Text("南区作息") },
                                )
                            }
                        }
                    }
                    if (warnings.isNotEmpty()) {
                        SectionCard(title = "解析提示") {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                warnings.forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    error?.let { msg ->
                        Text(
                            text = msg,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    preview?.let { current ->
                        ImportPreviewArea(
                            preview = current,
                            mode = mode,
                            targetId = targetId,
                            targetInfo = targetInfo,
                            selectedKeys = selectedKeys,
                            applySemester = applySemester,
                            applyTimeSlots = applyTimeSlots,
                            applyDisplayConfig = applyDisplayConfig,
                            localTimetables = localTimetables,
                            onMode = viewModel::setMode,
                            onTarget = viewModel::setTarget,
                            onToggleRow = viewModel::toggleRow,
                            onSelectVisible = viewModel::selectVisible,
                            onClearSelection = viewModel::clearSelection,
                            onApplySemester = { viewModel.applySemester.value = it },
                            onApplyTimeSlots = { viewModel.applyTimeSlots.value = it },
                            onApplyDisplayConfig = { viewModel.applyDisplayConfig.value = it },
                            semesterStartDate = semesterStartDate,
                            semesterTotalWeeks = semesterTotalWeeks,
                            autoDetectedWeek = detectedCurrentWeek,
                            onSemesterStartDateChange = viewModel::setSemesterStartDate,
                            onCurrentWeekChange = viewModel::setCurrentWeek,
                            onConfirm = { viewModel.commit() },
                            onCancel = viewModel::reopenBrowser,
                        )
                    }
                }
            }

            WebImportPhase.DONE -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = doneMessage ?: "课表导入完成",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Button(
                                onClick = onBack,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) { Text("完成返回") }
                            OutlinedButton(
                                onClick = viewModel::reopenBrowser,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) { Text("重新打开网页") }
                        }
                    }
                }
            }
        }
    }

    if (confirmDuplicate) {
        LiquidAlertDialog(
            onDismissRequest = viewModel::dismissDuplicate,
            title = { Text("重复导入", style = MaterialTheme.typography.titleLarge) },
            text = { Text("该课表内容此前已导入过，确定要再次导入吗？") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDuplicate) { Text("仍要导入") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDuplicate) { Text("取消") }
            },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createHardenedYguWebView(
    context: Context,
    backgroundColor: Int,
    onProgress: (Int) -> Unit,
    onCanGoBackChanged: (Boolean) -> Unit,
    onNavigationStarted: () -> Unit,
    onNavigationBlocked: () -> Unit,
    onLoadError: (String) -> Unit,
    onPageFinished: (WebView) -> Unit,
): WebView {
    YguEphemeralWebStorage.wipeGlobal()
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setBackgroundColor(backgroundColor)
        setLayerType(View.LAYER_TYPE_NONE, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            saveFormData = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
        }
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, false)
        }
        clearCache(true)
        clearHistory()
        clearFormData()

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgress(newProgress)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                request?.deny()
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?,
            ): Boolean = false

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?,
            ): Boolean {
                result?.cancel()
                return true
            }
        }

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val targetUrl = request.url?.toString().orEmpty()
                if (request.isForMainFrame) {
                    val upgraded = YguWebNavigationPolicy.upgradeJwglHttpCallback(targetUrl)
                    if (upgraded != null) {
                        view.loadUrl(upgraded)
                        return true
                    }
                }
                val allowed = if (request.isForMainFrame) {
                    YguWebNavigationPolicy.allowsBrowserNavigation(targetUrl)
                } else {
                    YguWebNavigationPolicy.allowsBrowserSubframeNavigation(targetUrl)
                }
                if (!allowed) {
                    if (request.isForMainFrame) {
                        onNavigationBlocked()
                    }
                    return true
                }
                return false
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                onNavigationStarted()
                onCanGoBackChanged(view.canGoBack())
                if (url != null && url != "about:blank") {
                    val upgraded = YguWebNavigationPolicy.upgradeJwglHttpCallback(url)
                    if (upgraded != null) {
                        view.stopLoading()
                        view.loadUrl(upgraded)
                        return
                    }
                    if (!YguWebNavigationPolicy.allowsBrowserNavigation(url)) {
                        view.stopLoading()
                        onNavigationBlocked()
                    }
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                onProgress(100)
                onCanGoBackChanged(view.canGoBack())
                if (url != null && YguWebNavigationPolicy.allowsNavigation(url)) {
                    onPageFinished(view)
                }
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError,
            ) {
                handler.cancel()
                onLoadError("教务网页证书校验失败，已拦截加载")
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                if (request.isForMainFrame) {
                    onLoadError("教务网页加载失败，请检查网络后重试")
                }
            }
        }
    }
}

private fun loadBoundedAssetScript(context: Context, assetName: String): String? = runCatching {
    context.assets.open(assetName).use { stream ->
        val bytes = stream.readBytes()
        if (bytes.isEmpty() || bytes.size > YguWebConfig.MAX_SCRIPT_BYTES) null
        else bytes.toString(Charsets.UTF_8)
    }
}.getOrNull()

/** 无痕临时 WebView 数据清理工具：幂等彻底抹除 Cookie / WebStorage / 缓存 / 表单历史。 */
internal object YguEphemeralWebStorage {

    private const val TAG_DESTROYED = "iyango_web_destroyed"

    fun wipeGlobal() {
        runCatching {
            val cookies = CookieManager.getInstance()
            cookies.removeSessionCookies(null)
            cookies.removeAllCookies(null)
            cookies.flush()
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
    }

    fun teardown(webView: WebView) {
        if (webView.tag == TAG_DESTROYED) {
            wipeGlobal()
            return
        }
        webView.tag = TAG_DESTROYED
        runCatching {
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.clearCache(true)
            webView.clearFormData()
            webView.onPause()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        wipeGlobal()
    }
}
