@file:OptIn(ExperimentalMaterial3Api::class)

package com.gfs.iyango.feature.main.exam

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
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.gfs.iyango.core.designsystem.motion.AppHaptic
import com.gfs.iyango.core.designsystem.motion.rememberAppHaptics
import com.gfs.iyango.core.domain.YguWebConfig
import com.gfs.iyango.core.domain.YguWebExamAction
import com.gfs.iyango.core.domain.YguWebNavigationPolicy
import com.gfs.iyango.core.model.Exam
import com.gfs.iyango.feature.main.importexport.YguEphemeralWebStorage
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 阳光学院官方网页无痕考试提取页（原生 Android [WebView]）。
 *
 * 与 [com.gfs.iyango.feature.main.importexport.WebTimetableImportScreen] 共享同一套加固无痕策略：
 * - 不透明原生 Material 3 [Scaffold]，跳过 `GlassBackdropHost` 与 `layerBackdrop`，杜绝 HWUI 闪屏；
 * - 严格域锁定 `https://jwgl.ygu.edu.cn/jsxsd/...`，无 `JavascriptInterface`；
 * - 进入前、切预览前、离页时全量清空 Cookie / WebStorage / 缓存，绝不保留账号会话。
 */
@Composable
fun WebExamImportScreen(
    onBack: () -> Unit,
    viewModel: WebExamImportViewModel = hiltViewModel(),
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
    val detectedSemester by viewModel.detectedSemester.collectAsStateWithLifecycle()
    val extractedExams by viewModel.extractedExams.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedIds.collectAsStateWithLifecycle()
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

    var examScript by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(context) {
        examScript = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(YguWebConfig.ASSET_CURRENT_EXAMS_SCRIPT).use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.isEmpty() || bytes.size > YguWebConfig.MAX_SCRIPT_BYTES) null
                    else bytes.toString(Charsets.UTF_8)
                }
            }.getOrNull()
        }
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

    fun triggerManualRead(webView: WebView) {
        if (phase != WebExamPhase.BROWSING || busy) return
        val script = examScript
        if (script.isNullOrEmpty()) {
            viewModel.onExtractionFailed("考试读取组件暂时不可用，请重试")
            return
        }
        val sourceUrl = webView.url.orEmpty()
        if (!YguWebNavigationPolicy.allowsNavigation(sourceUrl)) {
            viewModel.onExtractionFailed("请在阳光学院教务系统打开考试安排后重试")
            return
        }
        cancelPendingWebOps()
        val token = generation.get()
        viewModel.beginExtracting()
        timeoutJob = scope.launch {
            delay(YguWebConfig.EXTRACT_TIMEOUT_MS)
            if (generation.get() == token) {
                cancelPendingWebOps()
                viewModel.onExtractionFailed("读取考试安排超时，请等待页面加载后重试")
            }
        }
        webView.evaluateJavascript(script) { raw ->
            if (generation.get() != token) return@evaluateJavascript
            timeoutJob?.cancel()
            timeoutJob = null
            if (webView.url.orEmpty() != sourceUrl) {
                viewModel.onExtractionFailed("页面已变化，请等待加载完成后重试")
                return@evaluateJavascript
            }
            when (val action = viewModel.handleManualPayload(raw.orEmpty())) {
                is YguWebExamAction.Navigate -> {
                    cancelPendingWebOps()
                    webView.loadUrl(action.url)
                }
                else -> Unit
            }
        }
    }

    fun scheduleAutoInspect(webView: WebView, attempt: Int) {
        if (phase != WebExamPhase.BROWSING) return
        val script = examScript ?: return
        val sourceUrl = webView.url.orEmpty()
        if (!YguWebNavigationPolicy.allowsNavigation(sourceUrl)) return
        val token = generation.get()
        webView.evaluateJavascript(script) { raw ->
            if (generation.get() != token || phase != WebExamPhase.BROWSING) return@evaluateJavascript
            if (webView.url.orEmpty() != sourceUrl) return@evaluateJavascript
            when (val action = viewModel.evaluateAutoPayload(raw.orEmpty())) {
                is YguWebExamAction.Navigate -> {
                    cancelPendingWebOps()
                    webView.loadUrl(action.url)
                }
                is YguWebExamAction.Ready, YguWebExamAction.Login -> {
                    retryJob?.cancel()
                    retryJob = null
                }
                YguWebExamAction.Wait, YguWebExamAction.Manual -> {
                    if (attempt < YguWebConfig.MAX_METADATA_RETRIES) {
                        retryJob?.cancel()
                        retryJob = scope.launch {
                            delay(YguWebConfig.METADATA_RETRY_DELAY_MS)
                            if (generation.get() == token && phase == WebExamPhase.BROWSING) {
                                scheduleAutoInspect(webView, attempt + 1)
                            }
                        }
                    }
                }
            }
        }
    }

    val latestOnProgress = rememberUpdatedState<(Int) -> Unit> { p ->
        if (loadProgress != p) loadProgress = p
    }
    val latestOnCanGoBack = rememberUpdatedState<(Boolean) -> Unit> { v ->
        if (canGoBack != v) canGoBack = v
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

    LaunchedEffect(phase) {
        if (phase == WebExamPhase.PREVIEW || phase == WebExamPhase.DONE) {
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

    val interceptBack = (phase == WebExamPhase.BROWSING && canGoBack) || phase == WebExamPhase.PREVIEW
    val backEventState = rememberNavigationEventState<NavigationEventInfo>(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = interceptBack,
        onBackCompleted = {
            when {
                phase == WebExamPhase.BROWSING && webViewRef?.canGoBack() == true -> webViewRef?.goBack()
                phase == WebExamPhase.PREVIEW -> viewModel.reopenBrowser()
            }
        },
    )

    val showingWeb = phase == WebExamPhase.BROWSING || phase == WebExamPhase.EXTRACTING

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("网页考试导入") },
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
                            enabled = phase == WebExamPhase.BROWSING && !busy,
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "刷新网页")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        when (phase) {
            WebExamPhase.BROWSING, WebExamPhase.EXTRACTING -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .imePadding(),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        key(webSessionKey) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    createHardenedYguExamWebView(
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

                        if (phase == WebExamPhase.EXTRACTING || busy) {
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
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { webViewRef?.let(::triggerManualRead) },
                                enabled = phase == WebExamPhase.BROWSING && !busy && webViewRef != null,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Text(if (phase == WebExamPhase.EXTRACTING || busy) "读取中…" else "读取当前考试")
                            }
                        }
                    }
                }
            }

            WebExamPhase.PREVIEW -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (detectedSemester.isNotBlank()) {
                                "$detectedSemester 共 ${extractedExams.size} 场"
                            } else {
                                "共 ${extractedExams.size} 场考试"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = viewModel::selectAll) { Text("全选") }
                            TextButton(onClick = viewModel::clearSelection) { Text("清空") }
                        }
                    }
                    if (warnings.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                warnings.forEach { w ->
                                    Text(
                                        text = w,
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
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(extractedExams, key = { WebExamImportViewModel.examKey(it) }) { exam ->
                            val key = WebExamImportViewModel.examKey(exam)
                            val checked = key in selectedIds
                            WebExamPreviewRow(
                                exam = exam,
                                checked = checked,
                                onToggle = { viewModel.toggleExam(key) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = viewModel::reopenBrowser,
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) { Text("重新打开网页") }
                        Button(
                            onClick = viewModel::commitImport,
                            enabled = !busy && selectedIds.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.3f).height(48.dp),
                        ) { Text("导入（${selectedIds.size}）") }
                    }
                }
            }

            WebExamPhase.DONE -> {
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
                                text = doneMessage ?: "考试导入完成",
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
}

@Composable
private fun WebExamPreviewRow(
    exam: Exam,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = exam.subject,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = buildString {
                        append(exam.date)
                        if (exam.startTime.isNotBlank()) {
                            append(" ")
                            append(exam.startTime)
                            if (exam.endTime.isNotBlank()) {
                                append("~")
                                append(exam.endTime)
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (exam.location.isNotBlank() || exam.seat.isNotBlank()) {
                    Text(
                        text = buildString {
                            if (exam.location.isNotBlank()) append(exam.location)
                            if (exam.seat.isNotBlank()) {
                                if (isNotEmpty()) append(" ")
                                append("座位 ").append(exam.seat)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createHardenedYguExamWebView(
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
