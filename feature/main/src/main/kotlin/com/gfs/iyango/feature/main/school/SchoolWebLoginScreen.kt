@file:OptIn(ExperimentalMaterial3Api::class)

package com.gfs.iyango.feature.main.school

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.gfs.iyango.core.domain.YguWebConfig
import com.gfs.iyango.core.domain.YguWebNavigationPolicy
import com.gfs.iyango.feature.main.importexport.YguEphemeralWebStorage

/**
 * 阳光学院受控官方网页登录页（原生 Android [WebView]）。
 *
 * - 独立于 GlassBackdropHost 离屏图层运行，避免 HWUI `WebViewFunctor` 闪屏；
 * - 仅允许在 `https://jwgl.ygu.edu.cn/jsxsd/...` 与 `https://auth.ygu.edu.cn/authserver/...` 间跳转，
 *   并在 CAS 回调 `http://jwgl.ygu.edu.cn/jsxsd/?ticket=...` 时自动升级 HTTPS；
 * - 检测到官方教务已进入登录态后读取 Cookie 交由服务端校验，随即全量销毁 WebView 痕迹。
 */
@Composable
fun SchoolWebLoginScreen(
    onBack: () -> Unit,
    viewModel: SchoolWebLoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val webBackground = MaterialTheme.colorScheme.background.toArgb()
    val latestOnBack by rememberUpdatedState(onBack)

    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var onJwglPage by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun readJwglCookie(): String = runCatching {
        val manager = CookieManager.getInstance()
        manager.flush()
        manager.getCookie(YguWebConfig.LOGIN).orEmpty()
    }.getOrDefault("")

    fun probeAndSubmitIfAuthenticated(view: WebView) {
        view.evaluateJavascript(YGU_AUTH_PROBE_SCRIPT) { raw ->
            val cleaned = raw?.trim()?.trim('"').orEmpty()
            if (cleaned == "authenticated") {
                viewModel.submitWebCookie(readJwglCookie(), manual = false)
            }
        }
    }

    LaunchedEffect(uiState.completed) {
        if (uiState.completed) {
            webViewRef?.let { YguEphemeralWebStorage.teardown(it) }
            webViewRef = null
            YguEphemeralWebStorage.wipeGlobal()
            latestOnBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { YguEphemeralWebStorage.teardown(it) }
            webViewRef = null
            YguEphemeralWebStorage.wipeGlobal()
        }
    }

    val backState = rememberNavigationEventState<NavigationEventInfo>(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = backState,
        isBackEnabled = canGoBack && !uiState.verifying,
        onBackCompleted = {
            val wv = webViewRef
            if (wv != null && wv.canGoBack()) {
                wv.goBack()
            } else {
                latestOnBack()
            }
        },
    )

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        topBar = {
            TopAppBar(
                title = { Text("网页登录") },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (!uiState.verifying) latestOnBack()
                        },
                        enabled = !uiState.verifying,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (onJwglPage && !uiState.verifying) {
                        TextButton(
                            onClick = {
                                viewModel.submitWebCookie(readJwglCookie(), manual = true)
                            },
                        ) {
                            Text("完成")
                        }
                    }
                    IconButton(
                        onClick = {
                            viewModel.clearError()
                            val wv = webViewRef
                            if (wv != null) {
                                val currentUrl = wv.url.orEmpty()
                                if (YguWebNavigationPolicy.allowsBrowserNavigation(currentUrl)) {
                                    wv.reload()
                                } else {
                                    wv.loadUrl(YguWebConfig.LOGIN)
                                }
                            }
                        },
                        enabled = !uiState.verifying,
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
        ) {
            if (uiState.verifying) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
            } else if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                )
            }

            uiState.errorMessage?.let { message ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                viewModel.clearError()
                                webViewRef?.loadUrl(YguWebConfig.LOGIN)
                            },
                        ) {
                            Text("重试")
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        createHardenedYguLoginWebView(
                            context = ctx,
                            backgroundColor = webBackground,
                            onProgress = { progress = it },
                            onCanGoBackChanged = { canGoBack = it },
                            onJwglPageChanged = { onJwglPage = it },
                            onNavigationStarted = viewModel::onNavigationStarted,
                            onNavigationBlocked = viewModel::onNavigationBlocked,
                            onLoadError = viewModel::onLoadError,
                            onJwglPageFinished = ::probeAndSubmitIfAuthenticated,
                        ).also { wv ->
                            webViewRef = wv
                            wv.loadUrl(YguWebConfig.LOGIN)
                        }
                    },
                )
            }
        }
    }
}

private const val YGU_AUTH_PROBE_SCRIPT = """
(function() {
  try {
    var html = document.documentElement ? document.documentElement.innerHTML : '';
    if (!html) return 'pending';
    if (html.indexOf('auth.ygu.edu.cn/authserver/login') >= 0) return 'login';
    if (document.querySelector('input[name="userPassword"]') || html.indexOf('LoginToXkLdap') >= 0) return 'login';
    if (html.indexOf('method=exit') >= 0 ||
        html.indexOf('logout') >= 0 ||
        html.indexOf('Logout') >= 0 ||
        html.indexOf('kbxx_xzb_ljjy.jsp') >= 0 ||
        document.querySelector('.kbcontent') ||
        (window.location && window.location.pathname && window.location.pathname.indexOf('/jsxsd/framework/') === 0)) {
      return 'authenticated';
    }
    return 'pending';
  } catch (e) {
    return 'pending';
  }
})();
"""

@SuppressLint("SetJavaScriptEnabled")
private fun createHardenedYguLoginWebView(
    context: Context,
    backgroundColor: Int,
    onProgress: (Int) -> Unit,
    onCanGoBackChanged: (Boolean) -> Unit,
    onJwglPageChanged: (Boolean) -> Unit,
    onNavigationStarted: () -> Unit,
    onNavigationBlocked: () -> Unit,
    onLoadError: (String) -> Unit,
    onJwglPageFinished: (WebView) -> Unit,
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
                        return
                    }
                }
                onJwglPageChanged(url != null && YguWebNavigationPolicy.allowsNavigation(url))
            }

            override fun onPageFinished(view: WebView, url: String?) {
                onProgress(100)
                onCanGoBackChanged(view.canGoBack())
                val isJwgl = url != null && YguWebNavigationPolicy.allowsNavigation(url)
                onJwglPageChanged(isJwgl)
                if (isJwgl) {
                    onJwglPageFinished(view)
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
