package com.gfs.iyango.data.update

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.gfs.iyango.core.domain.runSuspendCatching
import com.gfs.iyango.core.domain.AppUpdateCheckState
import com.gfs.iyango.core.domain.AppUpdateDownloadState
import com.gfs.iyango.core.domain.AppUpdateNotificationPort
import com.gfs.iyango.core.domain.AppUpdatePort
import com.gfs.iyango.core.domain.AppUpdateRelease
import com.gfs.iyango.core.domain.AppVersionComparator
import com.gfs.iyango.core.domain.DiagnosticLogPort
import com.gfs.iyango.core.domain.NoOpAppUpdateNotificationPort
import com.gfs.iyango.core.domain.UpdateDownloadMirror
import com.gfs.iyango.core.domain.WhatsNewPort
import com.gfs.iyango.core.model.DiagnosticEvent
import com.gfs.iyango.data.network.readBodyCancellable
import com.gfs.iyango.data.network.sharedOkHttpClientBuilder
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.ConnectException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.security.MessageDigest
import java.time.Clock
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response

internal const val FALLBACK_VERSION_NAME = "2.2.1"

/** 单次 `HEAD` 竞速测活结果（纯数据模型，便于单测验证排序与坏节点剔除）。 */
internal data class DownloadProbeResult(
    val ok: Boolean,
    val latencyMs: Long = Long.MAX_VALUE,
    val contentLength: Long = -1L,
)

/**
 * 基于独立 [OkHttpClient] 的应用更新检测仓储。
 *
 * - 每次打开应用（[checkOnLaunch]）在节流窗口外自动检测更新；
 * - 未配置 [AppUpdateConfig.UPDATE_CHECK_URL] 且无调试覆盖时静默返回 [AppUpdateCheckState.NotConfigured]；
 * - 启动自动检测失败仅记录诊断日志与内部状态，不弹出打扰用户的错误弹窗。
 */
@Singleton
class HttpAppUpdateRepository internal constructor(
    private val diagnostics: DiagnosticLogPort,
    private val clock: Clock,
    private val currentVersionCodeProvider: () -> Long,
    private val currentVersionNameProvider: () -> String,
    private val prefsProvider: () -> SharedPreferences,
    private val defaultEndpointProvider: () -> String,
    private val httpGet: suspend (url: String, userAgent: String) -> String,
    private val downloadCacheDirProvider: () -> File = {
        File(System.getProperty("java.io.tmpdir"), "iyango_updates")
    },
    private val httpDownload: suspend (
        url: String,
        userAgent: String,
        destFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Long) -> Unit,
    ) -> Unit = { url, ua, dest, onProgress ->
        defaultHttpDownload(url, ua, dest, forceHttp1 = false, onProgress = onProgress)
    },
    private val onCacheUpcomingReleaseNotes: (AppUpdateRelease) -> Unit = {},
    private val notificationPort: AppUpdateNotificationPort = NoOpAppUpdateNotificationPort,
    private val apkVersionCodeReader: ((File) -> Long?)? = null,
    private val httpProbe: (suspend (url: String, userAgent: String, expectedSizeBytes: Long) -> DownloadProbeResult)? = null,
    private val http1FallbackDownload: (suspend (
        url: String,
        userAgent: String,
        destFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Long) -> Unit,
    ) -> Unit)? = null,
) : AppUpdatePort {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        diagnostics: DiagnosticLogPort,
        clock: Clock,
        whatsNew: WhatsNewPort,
        notificationPort: AppUpdateNotificationPort,
    ) : this(
        diagnostics = diagnostics,
        clock = clock,
        currentVersionCodeProvider = { readPackageVersion(context).second },
        currentVersionNameProvider = { readPackageVersion(context).first },
        prefsProvider = { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) },
        defaultEndpointProvider = { AppUpdateConfig.UPDATE_CHECK_URL },
        httpGet = ::defaultHttpGet,
        downloadCacheDirProvider = { File(context.cacheDir, "app_updates") },
        onCacheUpcomingReleaseNotes = { release ->
            whatsNew.cachePendingReleaseNotes(
                versionCode = release.versionCode,
                versionName = release.versionName,
                releaseNotes = release.releaseNotes,
                publishedAt = release.publishedAt,
            )
        },
        notificationPort = notificationPort,
        apkVersionCodeReader = { file -> readApkArchiveVersionCode(context, file) },
        httpProbe = ::defaultHttpProbe,
        http1FallbackDownload = { url, ua, dest, onProgress ->
            defaultHttpDownload(url, ua, dest, forceHttp1 = true, onProgress = onProgress)
        },
    )

    private val mutex = Mutex()
    private val historyMutex = Mutex()
    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    private val activeDownloadToken = AtomicLong(0L)

    private val _state = MutableStateFlow<AppUpdateCheckState>(AppUpdateCheckState.Idle)
    override val state: StateFlow<AppUpdateCheckState> = _state.asStateFlow()

    private val _promptRelease = MutableStateFlow<AppUpdateRelease?>(null)
    override val promptRelease: StateFlow<AppUpdateRelease?> = _promptRelease.asStateFlow()

    override val currentVersionName: String
        get() = currentVersionNameProvider().ifBlank { FALLBACK_VERSION_NAME }

    override val currentVersionCode: Long
        get() = currentVersionCodeProvider()

    private val _downloadState = MutableStateFlow<AppUpdateDownloadState>(AppUpdateDownloadState.Idle)
    override val downloadState: StateFlow<AppUpdateDownloadState> = _downloadState.asStateFlow()

    private val _downloadMirror = MutableStateFlow(UpdateDownloadMirror.DIRECT)
    override val downloadMirror: StateFlow<UpdateDownloadMirror> = _downloadMirror.asStateFlow()

    init {
        downloadScope.launch {
            _downloadMirror.value = UpdateDownloadMirror.fromId(
                prefsProvider().getString(KEY_DOWNLOAD_MIRROR, null),
            )
            runSuspendCatching { cleanupOutdatedCachedApks() }
        }
    }

    private val _autoCheckEnabled = MutableStateFlow(
        prefsProvider().getBoolean(KEY_AUTO_CHECK_ENABLED, true),
    )
    override val autoCheckEnabled: StateFlow<Boolean> = _autoCheckEnabled.asStateFlow()

    private val _releaseHistory = MutableStateFlow<List<AppUpdateRelease>>(emptyList())
    override val releaseHistory: StateFlow<List<AppUpdateRelease>> = _releaseHistory.asStateFlow()

    private val _historyLoading = MutableStateFlow(false)
    override val historyLoading: StateFlow<Boolean> = _historyLoading.asStateFlow()

    private var lastAutoCheckAt: Long? = null
    private var dismissedSessionVersionKey: String? = null

    override suspend fun configuredUrl(): String = withContext(Dispatchers.IO) {
        effectiveEndpoint()
    }

    override suspend fun checkOnLaunch(force: Boolean) {
        if (!force && !_autoCheckEnabled.value) return
        executeCheck(manual = false, forceAuto = force)
    }

    override suspend fun checkManually(): AppUpdateCheckState =
        executeCheck(manual = true, forceAuto = true)

    override suspend fun loadReleaseHistory(force: Boolean) {
        withContext(Dispatchers.IO) {
            historyMutex.withLock {
                if (!force && _releaseHistory.value.isNotEmpty()) return@withLock
                val endpoint = effectiveEndpoint()
                val candidates = AppUpdateManifestParser.buildReleaseHistoryCandidates(
                    endpoint = endpoint,
                    mirror = _downloadMirror.value,
                ).filter { AppUpdateManifestParser.isSafeExternalUrl(it.url) }
                if (candidates.isEmpty()) return@withLock

                val startedAt = clock.millis()
                _historyLoading.value = true
                try {
                    val ua = "iYango/$currentVersionName (Android)"
                    var loaded: List<AppUpdateRelease>? = null
                    var firstError: Exception? = null
                    for (candidate in candidates) {
                        try {
                            val body = httpGet(candidate.url, ua)
                            val parsedList = when (candidate.format) {
                                UpdateCandidateFormat.JSON ->
                                    AppUpdateManifestParser.parseReleaseList(body)
                                UpdateCandidateFormat.ATOM ->
                                    AppUpdateManifestParser.parseReleaseAtomFeed(
                                        body,
                                        requireApkAsset = false,
                                    )
                            }
                            if (parsedList.isNotEmpty()) {
                                loaded = parsedList
                                break
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            if (firstError == null) firstError = error
                        }
                    }
                    if (loaded != null) {
                        _releaseHistory.value = loaded
                    } else if (firstError != null) {
                        val msg = firstError.message?.trim()?.takeIf { it.isNotEmpty() }
                            ?: firstError.javaClass.simpleName
                        recordDiagnostic("FAILED", firstError.javaClass.simpleName, startedAt, msg)
                    }
                } finally {
                    _historyLoading.value = false
                }
            }
        }
    }

    override fun dismissPrompt() {
        val current = _promptRelease.value
        if (current != null && !current.forceUpdate) {
            dismissedSessionVersionKey = current.versionKey
        }
        _promptRelease.value = null
    }

    override suspend fun ignoreVersion(versionKey: String) {
        withContext(Dispatchers.IO) {
            val clean = versionKey.trim()
            if (clean.isNotEmpty()) {
                prefsProvider().edit().putString(KEY_IGNORED_VERSION, clean).apply()
            }
            if (_promptRelease.value?.versionKey == clean) {
                _promptRelease.value = null
            }
        }
    }

    override suspend fun setCustomEndpointOverride(url: String) {
        withContext(Dispatchers.IO) {
            val trimmed = url.trim()
            val editor = prefsProvider().edit()
            if (trimmed.isEmpty()) {
                editor.remove(KEY_CUSTOM_ENDPOINT)
            } else {
                editor.putString(KEY_CUSTOM_ENDPOINT, trimmed)
            }
            editor.apply()
            lastAutoCheckAt = null
            _releaseHistory.value = emptyList()
        }
    }

    override suspend fun setDownloadMirror(mirror: UpdateDownloadMirror) {
        withContext(Dispatchers.IO) {
            prefsProvider().edit().putString(KEY_DOWNLOAD_MIRROR, mirror.id).apply()
            _downloadMirror.value = mirror
        }
    }

    override suspend fun setAutoCheckEnabled(enabled: Boolean) {
        withContext(Dispatchers.IO) {
            prefsProvider().edit().putBoolean(KEY_AUTO_CHECK_ENABLED, enabled).apply()
            _autoCheckEnabled.value = enabled
        }
    }

    override fun startDownload(release: AppUpdateRelease) {
        runSuspendCatching { onCacheUpcomingReleaseNotes(release) }
        val versionKey = release.versionKey
        val versionLabel = releaseVersionLabel(release)
        val rawUrl = release.downloadUrl.trim()
        if (!AppUpdateManifestParser.isSafeExternalUrl(rawUrl)) {
            _downloadState.value = AppUpdateDownloadState.Failed(
                versionKey = versionKey,
                message = "当前版本未附带安装包，请使用浏览器打开",
            )
            return
        }
        val initialCandidates = AppUpdateManifestParser.buildDownloadCandidates(
            rawUrl = rawUrl,
            preferredMirror = _downloadMirror.value,
            remoteMirrors = release.downloadMirrors,
        )
        if (initialCandidates.isEmpty()) {
            _downloadState.value = AppUpdateDownloadState.Failed(
                versionKey = versionKey,
                message = "下载地址无效，请切换下载源重试",
            )
            return
        }

        val token = activeDownloadToken.incrementAndGet()
        downloadJob?.cancel()
        val firstCandidate = initialCandidates.first()
        _downloadState.value = AppUpdateDownloadState.Downloading(
            versionKey = versionKey,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes.coerceAtLeast(0L),
            bytesPerSecond = 0L,
            mirror = firstCandidate.mirror,
            attemptIndex = 1,
            totalAttempts = initialCandidates.size,
            mirrorLabel = if (httpProbe != null && initialCandidates.size > 1) "测速选源中" else firstCandidate.label,
        )
        runSuspendCatching {
            notificationPort.showDownloadProgress(
                versionLabel = versionLabel,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes.coerceAtLeast(0L),
                bytesPerSecond = 0L,
                mirrorLabel = if (httpProbe != null && initialCandidates.size > 1) "测速选源中" else firstCandidate.label,
            )
        }

        downloadJob = downloadScope.launch {
            val dir = downloadCacheDirProvider()
            val targetFile = File(dir, buildApkFileName(versionKey))
            val startedAt = clock.millis()
            try {
                if (!dir.exists() && !dir.mkdirs()) {
                    throw IOException("无法创建下载目录")
                }
                if (isValidCachedApk(targetFile, release)) {
                    if (activeDownloadToken.get() == token) {
                        _downloadState.value = AppUpdateDownloadState.ReadyToInstall(
                            versionKey = versionKey,
                            apkFilePath = targetFile.absolutePath,
                            fileSizeBytes = targetFile.length(),
                        )
                        runSuspendCatching {
                            notificationPort.showDownloadComplete(
                                versionLabel = versionLabel,
                                apkFilePath = targetFile.absolutePath,
                            )
                        }
                    }
                    return@launch
                }

                // 仅清理其他版本的残留安装包，保留当前版本分源 .part 以便同源断点续传。
                cleanForeignCacheEntries(dir, targetPrefix = targetFile.name)

                val ua = DOWNLOAD_USER_AGENT
                val lastSuccessId = prefsProvider().getString(KEY_LAST_SUCCESS_MIRROR_ID, null)?.trim()
                val orderedCandidates = if (httpProbe != null && initialCandidates.size > 1) {
                    raceDownloadCandidates(
                        candidates = initialCandidates,
                        userAgent = ua,
                        expectedSizeBytes = release.apkSizeBytes,
                        preferredMirror = _downloadMirror.value,
                        lastSuccessMirrorId = lastSuccessId,
                        probe = httpProbe,
                        totalTimeoutMs = PROBE_TOTAL_TIMEOUT_MS,
                        graceAfterFirstOkMs = PROBE_GRACE_AFTER_FIRST_OK_MS,
                    )
                } else {
                    prioritizeRememberedMirror(initialCandidates, lastSuccessId)
                }

                val attemptErrors = ArrayList<Exception>()
                val attemptTraces = ArrayList<String>()
                var succeeded = false
                for ((index, candidate) in orderedCandidates.withIndex()) {
                    if (activeDownloadToken.get() != token) return@launch
                    val attemptNo = index + 1
                    val partFile = File(dir, "${targetFile.name}.${sanitizePartSuffix(candidate.id)}.part")

                    var sameMirrorAttempt = 0
                    while (sameMirrorAttempt < SAME_MIRROR_MAX_ATTEMPTS && activeDownloadToken.get() == token) {
                        // 同源已有合法 ZIP 头部且未超大小的 .part 可用于 Range 断点续传，否则先清零重下。
                        if (partFile.exists() &&
                            (!hasApkMagicHeader(partFile) || (release.apkSizeBytes > 0L && partFile.length() >= release.apkSizeBytes))
                        ) {
                            partFile.delete()
                        }
                        val initialBytes = if (partFile.isFile) partFile.length() else 0L
                        val activeLabel = candidate.label
                        _downloadState.value = AppUpdateDownloadState.Downloading(
                            versionKey = versionKey,
                            downloadedBytes = initialBytes,
                            totalBytes = release.apkSizeBytes.coerceAtLeast(0L),
                            bytesPerSecond = 0L,
                            mirror = candidate.mirror,
                            attemptIndex = attemptNo,
                            totalAttempts = orderedCandidates.size,
                            mirrorLabel = activeLabel,
                        )
                        runSuspendCatching {
                            notificationPort.showDownloadProgress(
                                versionLabel = versionLabel,
                                downloadedBytes = initialBytes,
                                totalBytes = release.apkSizeBytes.coerceAtLeast(0L),
                                bytesPerSecond = 0L,
                                mirrorLabel = activeLabel,
                            )
                        }

                        var lastEmitAt = 0L
                        var lastNotifyAt = 0L
                        var lastNotifiedPercent = -1
                        val useHttp1Fallback = sameMirrorAttempt > 0
                        val downloader = if (useHttp1Fallback && http1FallbackDownload != null) {
                            http1FallbackDownload
                        } else {
                            httpDownload
                        }
                        try {
                            downloader(candidate.url, ua, partFile) { downloaded, total, speed ->
                                if (activeDownloadToken.get() != token) return@downloader
                                val now = System.nanoTime()
                                val resolvedTotal = if (total > 0L) total else release.apkSizeBytes.coerceAtLeast(0L)
                                val finished = resolvedTotal > 0L && downloaded >= resolvedTotal
                                if (now - lastEmitAt >= PROGRESS_THROTTLE_NANOS || finished) {
                                    lastEmitAt = now
                                    _downloadState.value = AppUpdateDownloadState.Downloading(
                                        versionKey = versionKey,
                                        downloadedBytes = downloaded,
                                        totalBytes = resolvedTotal,
                                        bytesPerSecond = speed,
                                        mirror = candidate.mirror,
                                        attemptIndex = attemptNo,
                                        totalAttempts = orderedCandidates.size,
                                        mirrorLabel = activeLabel,
                                    )
                                }
                                val percent = if (resolvedTotal > 0L) {
                                    ((downloaded * 100L) / resolvedTotal).toInt().coerceIn(0, 100)
                                } else {
                                    -1
                                }
                                val shouldNotify = finished ||
                                    (now - lastNotifyAt >= NOTIFICATION_THROTTLE_NANOS && (percent < 0 || percent != lastNotifiedPercent))
                                if (shouldNotify) {
                                    lastNotifyAt = now
                                    lastNotifiedPercent = percent
                                    runSuspendCatching {
                                        notificationPort.showDownloadProgress(
                                            versionLabel = versionLabel,
                                            downloadedBytes = downloaded,
                                            totalBytes = resolvedTotal,
                                            bytesPerSecond = speed,
                                            mirrorLabel = activeLabel,
                                        )
                                    }
                                }
                            }

                            if (!partFile.exists() || partFile.length() == 0L || !hasApkMagicHeader(partFile)) {
                                partFile.delete()
                                throw InvalidApkPayloadException("下载文件无效，请切换下载源重试")
                            }
                            if (release.apkSizeBytes > 0L && partFile.length() != release.apkSizeBytes) {
                                partFile.delete()
                                throw InvalidApkPayloadException("安装包大小校验失败，请重新下载")
                            }
                            if (release.apkSha256.isNotBlank() &&
                                !sha256Hex(partFile).equals(release.apkSha256, ignoreCase = true)
                            ) {
                                partFile.delete()
                                throw InvalidApkPayloadException("安装包 SHA-256 校验失败，请重新下载")
                            }

                            if (targetFile.exists()) targetFile.delete()
                            if (!partFile.renameTo(targetFile)) {
                                partFile.copyTo(targetFile, overwrite = true)
                                partFile.delete()
                            }
                            cleanCacheDirectory(dir, keepName = targetFile.name)
                            prefsProvider().edit().putString(KEY_LAST_SUCCESS_MIRROR_ID, candidate.id).apply()

                            if (index > 0 || candidate.id != firstCandidate.id) {
                                recordDiagnostic(
                                    outcome = "MIRROR_FALLBACK",
                                    errorType = candidate.id,
                                    startedAt = startedAt,
                                    message = "下载源自动切换至 ${candidate.label} 并完成",
                                )
                            }
                            if (activeDownloadToken.get() == token) {
                                _downloadState.value = AppUpdateDownloadState.ReadyToInstall(
                                    versionKey = versionKey,
                                    apkFilePath = targetFile.absolutePath,
                                    fileSizeBytes = targetFile.length(),
                                )
                                runSuspendCatching {
                                    notificationPort.showDownloadComplete(
                                        versionLabel = versionLabel,
                                        apkFilePath = targetFile.absolutePath,
                                    )
                                }
                            }
                            succeeded = true
                            break
                        } catch (cancelled: CancellationException) {
                            partFile.delete()
                            throw cancelled
                        } catch (error: Exception) {
                            if (partFile.exists() &&
                                (!hasApkMagicHeader(partFile) || (release.apkSizeBytes > 0L && partFile.length() >= release.apkSizeBytes))
                            ) {
                                partFile.delete()
                            }
                            attemptErrors += error
                            attemptTraces += "${candidate.label}(${extractHostForDiagnostic(candidate.url)}): ${describeDownloadErrorForDiagnostic(error)}"
                            val canRetrySame = sameMirrorAttempt + 1 < SAME_MIRROR_MAX_ATTEMPTS &&
                                shouldRetrySameMirror(error, partFile, release.apkSizeBytes)
                            if (canRetrySame) {
                                sameMirrorAttempt++
                                continue
                            }
                            break
                        }
                    }
                    if (succeeded) break
                }

                if (!succeeded) {
                    val primaryError = selectRepresentativeDownloadError(attemptErrors)
                        ?: IOException("网络异常，下载失败")
                    throw MultiMirrorDownloadException(
                        primary = primaryError,
                        traceSummary = attemptTraces.joinToString(" | "),
                    )
                }
            } catch (cancelled: CancellationException) {
                cleanPartFiles(dir)
                if (activeDownloadToken.get() == token) {
                    runSuspendCatching { notificationPort.cancelDownloadNotification() }
                }
                throw cancelled
            } catch (error: Exception) {
                val unwrapped = (error as? MultiMirrorDownloadException)?.primary ?: error
                val traceMsg = (error as? MultiMirrorDownloadException)?.traceSummary
                    ?.takeIf { it.isNotBlank() }
                val rawMsg = traceMsg
                    ?: unwrapped.message?.trim()?.takeIf { it.isNotEmpty() }
                    ?: unwrapped.javaClass.simpleName
                recordDiagnostic("FAILED", unwrapped.javaClass.simpleName, startedAt, rawMsg)
                if (activeDownloadToken.get() == token) {
                    val userMsg = formatUserFacingNetworkError(unwrapped, isDownload = true)
                    _downloadState.value = AppUpdateDownloadState.Failed(
                        versionKey = versionKey,
                        message = userMsg,
                    )
                    runSuspendCatching {
                        notificationPort.showDownloadFailed(
                            versionLabel = versionLabel,
                            message = userMsg,
                        )
                    }
                }
            }
        }
    }

    /**
     * 清理已过期（`<= 当前版本`）或损坏的本地缓存 APK 与非活跃残留 `.part` 文件，
     * 保留仍高于当前版本的合法待安装 APK 以便免重复下载。
     */
    internal fun cleanupOutdatedCachedApks(): Int {
        val dir = downloadCacheDirProvider()
        if (!dir.isDirectory) return 0
        val currentCode = currentVersionCodeProvider()
        val downloading = downloadJob?.isActive == true
        var deletedCount = 0
        dir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            when {
                file.name.endsWith(".part") -> {
                    if (!downloading && file.delete()) {
                        deletedCount++
                    }
                }

                file.name.endsWith(".apk") -> {
                    val reader = apkVersionCodeReader
                    val shouldDelete = if (!hasApkMagicHeader(file)) {
                        true
                    } else if (reader != null) {
                        val archiveCode = runCatching { reader.invoke(file) }.getOrNull()
                        archiveCode == null || (currentCode > 0L && archiveCode <= currentCode)
                    } else {
                        val fileNameCode = parseVersionCodeFromApkName(file.name)
                        currentCode > 0L && fileNameCode != null && fileNameCode <= currentCode
                    }
                    if (shouldDelete && file.delete()) {
                        deletedCount++
                    }
                }
            }
        }
        return deletedCount
    }

    private fun isValidCachedApk(file: File, release: AppUpdateRelease): Boolean {
        if (!file.isFile || file.length() <= 0L || !hasApkMagicHeader(file)) return false
        if (release.apkSizeBytes > 0L && file.length() != release.apkSizeBytes) return false
        if (release.apkSha256.isBlank()) return true
        return runSuspendCatching { sha256Hex(file) }.getOrNull()
            ?.equals(release.apkSha256, ignoreCase = true) == true
    }

    override fun cancelDownload() {
        activeDownloadToken.incrementAndGet()
        downloadJob?.cancel()
        downloadJob = null
        _downloadState.value = AppUpdateDownloadState.Idle
        runSuspendCatching { notificationPort.cancelDownloadNotification() }
        downloadScope.launch {
            runSuspendCatching {
                cleanPartFiles(downloadCacheDirProvider())
            }
        }
    }

    override fun resetDownloadState() {
        cancelDownload()
    }

    private suspend fun executeCheck(manual: Boolean, forceAuto: Boolean): AppUpdateCheckState =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val now = clock.millis()
                if (!manual && !forceAuto) {
                    val last = lastAutoCheckAt
                    if (last != null && (now - last) in 0L until LAUNCH_GUARD_MILLIS) {
                        return@withLock _state.value
                    }
                }
                val endpoint = effectiveEndpoint()
                if (endpoint.isEmpty()) {
                    _state.value = AppUpdateCheckState.NotConfigured
                    return@withLock _state.value
                }
                if (!AppUpdateManifestParser.isSafeExternalUrl(endpoint)) {
                    val failed = AppUpdateCheckState.Failed("更新地址必须使用 HTTPS")
                    _state.value = failed
                    return@withLock failed
                }
                if (!manual) {
                    lastAutoCheckAt = now
                } else {
                    dismissedSessionVersionKey = null
                }
                _state.value = AppUpdateCheckState.Checking
                val currentCode = currentVersionCodeProvider()
                val currentName = currentVersionNameProvider()
                val ua = "iYango/${currentName.ifBlank { FALLBACK_VERSION_NAME }} (Android)"
                val repoRef = AppUpdateManifestParser.extractGitHubRepo(endpoint)
                val candidates = AppUpdateManifestParser.buildLatestCheckCandidates(
                    endpoint = endpoint,
                    mirror = _downloadMirror.value,
                )
                var parsed: ParsedUpdateManifest? = null
                var firstError: Exception? = null
                var lastError: Exception? = null
                var invalidPayloadSeen = false
                for (candidate in candidates) {
                    if (!AppUpdateManifestParser.isSafeExternalUrl(candidate.url)) continue
                    try {
                        val body = httpGet(candidate.url, ua)
                        val attempt = when (candidate.format) {
                            UpdateCandidateFormat.JSON ->
                                AppUpdateManifestParser.parse(body, fallbackRepo = repoRef)
                            UpdateCandidateFormat.ATOM ->
                                AppUpdateManifestParser.parseLatestFromAtom(body)
                        }
                        if (attempt != null) {
                            parsed = attempt
                            break
                        }
                        invalidPayloadSeen = true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        if (firstError == null) firstError = error
                        lastError = error
                    }
                }
                if (parsed == null) {
                    if (firstError == null && invalidPayloadSeen) {
                        val msg = "更新信息格式无效"
                        recordDiagnostic("FAILED", "InvalidManifest", now, msg)
                        return@withLock AppUpdateCheckState.Failed(msg).also { _state.value = it }
                    }
                    val representative = firstError ?: lastError ?: IOException("检查更新失败")
                    val rawMsg = representative.message?.trim()?.takeIf { it.isNotEmpty() }
                        ?: representative.javaClass.simpleName
                    recordDiagnostic("FAILED", representative.javaClass.simpleName, now, rawMsg)
                    val userMsg = formatUserFacingNetworkError(representative, isDownload = false)
                    return@withLock AppUpdateCheckState.Failed(userMsg).also { _state.value = it }
                }

                val newer = AppVersionComparator.isNewer(
                    remoteVersionCode = parsed.release.versionCode,
                    remoteVersionName = parsed.release.versionName,
                    currentVersionCode = currentCode,
                    currentVersionName = currentName,
                )
                if (!newer) {
                    return@withLock AppUpdateCheckState.UpToDate(currentName, clock.millis())
                        .also { _state.value = it }
                }
                val force = AppVersionComparator.isForceRequired(
                    forceUpdate = parsed.release.forceUpdate,
                    minSupportedVersionCode = parsed.minSupportedVersionCode,
                    currentVersionCode = currentCode,
                )
                val resolvedRelease = parsed.release.copy(forceUpdate = force)
                val available = AppUpdateCheckState.Available(resolvedRelease, clock.millis())
                _state.value = available

                val ignoredKey = prefsProvider().getString(KEY_IGNORED_VERSION, null).orEmpty()
                val shouldPrompt = manual ||
                    force ||
                    (resolvedRelease.versionKey != ignoredKey &&
                        resolvedRelease.versionKey != dismissedSessionVersionKey)
                if (shouldPrompt) {
                    _promptRelease.value = resolvedRelease
                }
                available
            }
        }

    private fun effectiveEndpoint(): String {
        val custom = prefsProvider().getString(KEY_CUSTOM_ENDPOINT, null).orEmpty().trim()
        return custom.ifEmpty { defaultEndpointProvider().trim() }
    }

    private suspend fun recordDiagnostic(
        outcome: String,
        errorType: String,
        startedAt: Long,
        message: String,
    ) {
        runSuspendCatching {
            diagnostics.record(
                DiagnosticEvent(
                    timestamp = clock.millis(),
                    category = "update",
                    durationMs = (clock.millis() - startedAt).coerceAtLeast(0L),
                    outcome = outcome,
                    errorType = errorType,
                    message = message.take(160),
                ),
            )
        }
    }

    private companion object {
        const val PREFS_NAME = "iyango_update_prefs"
        const val KEY_IGNORED_VERSION = "ignored_version_key"
        const val KEY_CUSTOM_ENDPOINT = "custom_endpoint_override"
        const val KEY_DOWNLOAD_MIRROR = "download_mirror"
        const val KEY_LAST_SUCCESS_MIRROR_ID = "last_success_mirror_id"
        const val KEY_AUTO_CHECK_ENABLED = "auto_check_enabled"
        const val LAUNCH_GUARD_MILLIS = 10_000L
        const val MAX_BODY_BYTES = 512 * 1024
        const val PROGRESS_THROTTLE_NANOS = 120_000_000L
        const val NOTIFICATION_THROTTLE_NANOS = 600_000_000L
        const val SPEED_WINDOW_NANOS = 400_000_000L
        const val STALL_TIMEOUT_NANOS = 12_000_000_000L
        const val STALL_CHECK_INTERVAL_MS = 2_000L
        const val PROBE_TOTAL_TIMEOUT_MS = 3_500L
        const val PROBE_GRACE_AFTER_FIRST_OK_MS = 350L
        const val SAME_MIRROR_MAX_ATTEMPTS = 2
        const val DOWNLOAD_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private val APK_CODE_NAME_REGEX = Regex("^iyango-code_(\\d+)\\.apk$")

        private val httpClient: OkHttpClient by lazy {
            sharedOkHttpClientBuilder()
                .dns(UpdateDohDns.shared)
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(false)
                .build()
        }

        private val probeClient: OkHttpClient by lazy {
            sharedOkHttpClientBuilder()
                .dns(UpdateDohDns.shared)
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(3, TimeUnit.SECONDS)
                .callTimeout(3_500, TimeUnit.MILLISECONDS)
                .followRedirects(true)
                .followSslRedirects(false)
                .build()
        }

        private val downloadClient: OkHttpClient by lazy {
            sharedOkHttpClientBuilder()
                .dns(UpdateDohDns.shared)
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(false)
                .build()
        }

        private val http1DownloadClient: OkHttpClient by lazy {
            sharedOkHttpClientBuilder()
                .dns(UpdateDohDns.shared)
                .protocols(listOf(Protocol.HTTP_1_1))
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(false)
                .build()
        }

        private fun readPackageVersion(context: Context): Pair<String, Long> {
            val info = runSuspendCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            val name = info?.versionName ?: FALLBACK_VERSION_NAME
            val code = when {
                info == null -> 0L
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> info.longVersionCode
                else -> {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
            }
            return name to code
        }

        private fun readApkArchiveVersionCode(context: Context, file: File): Long? {
            if (!file.isFile || file.length() <= 0L) return null
            val info = runCatching {
                context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            }.getOrNull() ?: return null
            if (info.packageName != context.packageName) return null
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        }

        private fun parseVersionCodeFromApkName(fileName: String): Long? =
            APK_CODE_NAME_REGEX.matchEntire(fileName)?.groupValues?.getOrNull(1)?.toLongOrNull()

        private fun releaseVersionLabel(release: AppUpdateRelease): String = when {
            release.versionName.isNotBlank() -> "v${release.versionName.removePrefix("v").removePrefix("V")}"
            release.versionCode > 0L -> "Build ${release.versionCode}"
            else -> "新版本"
        }

        private fun sanitizePartSuffix(id: String): String =
            id.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "default" }

        private fun buildApkFileName(versionKey: String): String {
            val sanitized = versionKey.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "latest" }
            return "iyango-$sanitized.apk"
        }

        private fun hasApkMagicHeader(file: File): Boolean {
            if (!file.isFile || file.length() < 4L) return false
            return runSuspendCatching {
                RandomAccessFile(file, "r").use { raf ->
                    val magic = ByteArray(4)
                    val read = raf.read(magic)
                    read == 4 &&
                        magic[0] == 0x50.toByte() &&
                        magic[1] == 0x4B.toByte() &&
                        magic[2] == 0x03.toByte() &&
                        magic[3] == 0x04.toByte()
                }
            }.getOrDefault(false)
        }

        private fun sha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            file.inputStream().buffered().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }

        private fun cleanCacheDirectory(dir: File, keepName: String?) {
            dir.listFiles()?.forEach { file ->
                if (file.name != keepName && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                    file.delete()
                }
            }
        }

        private fun cleanForeignCacheEntries(dir: File, targetPrefix: String) {
            dir.listFiles()?.forEach { file ->
                val isCurrentPart = file.name.startsWith("$targetPrefix.") && file.name.endsWith(".part")
                if (!isCurrentPart && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                    file.delete()
                }
            }
        }

        private fun cleanPartFiles(dir: File) {
            dir.listFiles { file -> file.name.endsWith(".part") }?.forEach { it.delete() }
        }

        private suspend fun defaultHttpGet(url: String, userAgent: String): String =
            withContext(Dispatchers.IO) {
                val acceptHeader = if (url.substringBefore('?').endsWith(".atom", ignoreCase = true)) {
                    "application/atom+xml, application/xml;q=0.9, */*;q=0.8"
                } else {
                    "application/json"
                }
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", acceptHeader)
                    .header("User-Agent", userAgent)
                    .get()
                    .build()
                httpClient.newCall(request).readBodyCancellable { res ->
                    if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    res.body.byteStream().use { stream ->
                        while (true) {
                            val read = stream.read(buffer)
                            if (read <= 0) break
                            if (output.size() + read > MAX_BODY_BYTES) {
                                throw IOException("更新清单体积超出限制")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                    output.toByteArray().toString(Charsets.UTF_8)
                }
            }

        private suspend fun defaultHttpProbe(
            url: String,
            userAgent: String,
            expectedSizeBytes: Long,
        ): DownloadProbeResult = withContext(Dispatchers.IO) {
            val startedNanos = System.nanoTime()
            // 使用 `Range: bytes=0-3` 端到端校验 302 跳转、MIME 与 ZIP 魔数 (50 4B 03 04)，
            // 直接拦截返回 200 HTML 拦截页/WAF 页的失效镜像，并在读完 4 字节后立即取消连接避免流量浪费。
            val request = Request.Builder()
                .url(url)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=0-3")
                .header("User-Agent", userAgent)
                .get()
                .build()
            try {
                suspendCancellableCoroutine { continuation ->
                    val call = probeClient.newCall(request)
                    continuation.invokeOnCancellation { call.cancel() }
                    call.enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (continuation.isActive) {
                                continuation.resume(DownloadProbeResult(ok = false))
                            }
                        }

                        override fun onResponse(call: Call, response: Response) {
                            response.use { res ->
                                val elapsedMs = ((System.nanoTime() - startedNanos) / 1_000_000L).coerceAtLeast(1L)
                                val contentType = res.header("Content-Type").orEmpty()
                                val totalLength = if (res.code == 206) {
                                    parseContentRangeTotal(res.header("Content-Range")) ?: -1L
                                } else {
                                    res.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
                                }
                                val disallowedType = isDisallowedApkContentType(contentType)
                                val sizeMismatch = expectedSizeBytes > 0L && totalLength > 0L && totalLength != expectedSizeBytes
                                val magicOk = if (res.isSuccessful && !disallowedType && !sizeMismatch) {
                                    runCatching {
                                        val head = ByteArray(4)
                                        var offset = 0
                                        res.body.byteStream().use { input ->
                                            while (offset < 4) {
                                                val read = input.read(head, offset, 4 - offset)
                                                if (read <= 0) break
                                                offset += read
                                            }
                                        }
                                        isApkMagicBytes(head, offset)
                                    }.getOrDefault(false)
                                } else {
                                    false
                                }
                                call.cancel()
                                val ok = res.isSuccessful && !disallowedType && !sizeMismatch && magicOk
                                if (continuation.isActive) {
                                    continuation.resume(
                                        DownloadProbeResult(
                                            ok = ok,
                                            latencyMs = if (ok) elapsedMs else Long.MAX_VALUE,
                                            contentLength = totalLength,
                                        ),
                                    )
                                }
                            }
                        }
                    })
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                DownloadProbeResult(ok = false)
            }
        }

        private suspend fun defaultHttpDownload(
            url: String,
            userAgent: String,
            destFile: File,
            forceHttp1: Boolean,
            onProgress: (downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Long) -> Unit,
        ) {
            val existingBytes = if (destFile.isFile) destFile.length().coerceAtLeast(0L) else 0L
            try {
                executeHttpDownloadOnce(
                    url = url,
                    userAgent = userAgent,
                    destFile = destFile,
                    resumeOffset = existingBytes,
                    forceHttp1 = forceHttp1,
                    onProgress = onProgress,
                )
            } catch (rangeError: RangeNotSatisfiableException) {
                destFile.delete()
                executeHttpDownloadOnce(
                    url = url,
                    userAgent = userAgent,
                    destFile = destFile,
                    resumeOffset = 0L,
                    forceHttp1 = forceHttp1,
                    onProgress = onProgress,
                )
            }
        }

        private suspend fun executeHttpDownloadOnce(
            url: String,
            userAgent: String,
            destFile: File,
            resumeOffset: Long,
            forceHttp1: Boolean,
            onProgress: (downloadedBytes: Long, totalBytes: Long, bytesPerSecond: Long) -> Unit,
        ) = coroutineScope {
            val requestBuilder = Request.Builder()
                .url(url)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .header("User-Agent", userAgent)
                .get()
            if (resumeOffset > 0L) {
                requestBuilder.header("Range", "bytes=$resumeOffset-")
            }
            val request = requestBuilder.build()
            val client = if (forceHttp1) http1DownloadClient else downloadClient
            val call = client.newCall(request)
            val lastActivityNanos = AtomicLong(System.nanoTime())
            val stalled = AtomicBoolean(false)
            val watchdog = launch(Dispatchers.IO) {
                while (true) {
                    delay(STALL_CHECK_INTERVAL_MS)
                    if (System.nanoTime() - lastActivityNanos.get() >= STALL_TIMEOUT_NANOS) {
                        stalled.set(true)
                        call.cancel()
                        break
                    }
                }
            }
            try {
                suspendCancellableCoroutine<Unit> { continuation ->
                    continuation.invokeOnCancellation { call.cancel() }
                    call.enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (continuation.isActive) {
                                val resolved = if (stalled.get()) {
                                    StallTimeoutException("下载连接无响应，自动切换下载源")
                                } else {
                                    e
                                }
                                continuation.resumeWithException(resolved)
                            }
                        }

                        override fun onResponse(call: Call, response: Response) {
                            response.use { res ->
                                lastActivityNanos.set(System.nanoTime())
                                if (res.code == 416 && resumeOffset > 0L) {
                                    if (continuation.isActive) {
                                        continuation.resumeWithException(RangeNotSatisfiableException())
                                    }
                                    return
                                }
                                if (!res.isSuccessful) {
                                    if (continuation.isActive) {
                                        continuation.resumeWithException(IOException("HTTP ${res.code}"))
                                    }
                                    return
                                }
                                val contentType = res.header("Content-Type").orEmpty()
                                if (isDisallowedApkContentType(contentType)) {
                                    call.cancel()
                                    if (continuation.isActive) {
                                        continuation.resumeWithException(
                                            InvalidApkPayloadException(
                                                message = "下载文件无效，请切换下载源重试",
                                                diagnosticDetail = "HTTP ${res.code} non-apk Content-Type=${contentType.ifBlank { "empty" }}",
                                            ),
                                        )
                                    }
                                    return
                                }
                                try {
                                    destFile.parentFile?.mkdirs()
                                    val body = res.body
                                    val isPartial = res.code == 206 && resumeOffset > 0L
                                    val append = isPartial
                                    val baseBytes = if (isPartial) resumeOffset else 0L
                                    val bodyLength = body.contentLength().coerceAtLeast(0L)
                                    val totalBytes = if (isPartial) {
                                        parseContentRangeTotal(res.header("Content-Range"))
                                            ?: if (bodyLength > 0L) baseBytes + bodyLength else 0L
                                    } else {
                                        bodyLength
                                    }
                                    val buffer = ByteArray(16 * 1024)
                                    val firstFour = ByteArray(4)
                                    var firstFourLen = 0
                                    var magicChecked = isPartial
                                    var downloadedBytes = baseBytes
                                    var windowStartNanos = System.nanoTime()
                                    var windowBytes = 0L
                                    var currentSpeed = 0L
                                    FileOutputStream(destFile, append).use { output ->
                                        body.byteStream().use { input ->
                                            while (continuation.isActive) {
                                                val read = input.read(buffer)
                                                if (read <= 0) break
                                                lastActivityNanos.set(System.nanoTime())
                                                if (!magicChecked) {
                                                    val copyLen = minOf(read, 4 - firstFourLen)
                                                    System.arraycopy(buffer, 0, firstFour, firstFourLen, copyLen)
                                                    firstFourLen += copyLen
                                                    if (firstFourLen >= 4) {
                                                        magicChecked = true
                                                        if (!isApkMagicBytes(firstFour, firstFourLen)) {
                                                            val magicHex = firstFour.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
                                                            call.cancel()
                                                            throw InvalidApkPayloadException(
                                                                message = "下载文件无效，请切换下载源重试",
                                                                diagnosticDetail = "HTTP ${res.code} ct=${contentType.ifBlank { "unknown" }} magic=$magicHex",
                                                            )
                                                        }
                                                    }
                                                }
                                                output.write(buffer, 0, read)
                                                downloadedBytes += read
                                                windowBytes += read
                                                val nowNanos = System.nanoTime()
                                                val elapsed = nowNanos - windowStartNanos
                                                if (elapsed >= SPEED_WINDOW_NANOS) {
                                                    currentSpeed = (windowBytes * 1_000_000_000L) / elapsed.coerceAtLeast(1L)
                                                    windowStartNanos = nowNanos
                                                    windowBytes = 0L
                                                }
                                                onProgress(downloadedBytes, totalBytes, currentSpeed)
                                            }
                                        }
                                    }
                                    if (continuation.isActive) {
                                        onProgress(downloadedBytes, totalBytes, currentSpeed)
                                        continuation.resume(Unit)
                                    }
                                } catch (error: Exception) {
                                    if (error is InvalidApkPayloadException) {
                                        destFile.delete()
                                    }
                                    if (continuation.isActive) {
                                        val resolved = if (stalled.get()) {
                                            StallTimeoutException("下载速度长时间归零，自动切换下载源")
                                        } else {
                                            error
                                        }
                                        continuation.resumeWithException(resolved)
                                    }
                                }
                            }
                        }
                    })
                }
            } finally {
                watchdog.cancel()
            }
        }
    }
}

private class RangeNotSatisfiableException : IOException("HTTP 416")
private class InvalidApkPayloadException(
    message: String,
    val diagnosticDetail: String? = null,
) : IOException(message)

private class StallTimeoutException(message: String) : IOException(message)

private class MultiMirrorDownloadException(
    val primary: Exception,
    val traceSummary: String,
) : IOException(primary.message, primary)

private val DISALLOWED_APK_MIME_PREFIXES = listOf(
    "text/html",
    "text/plain",
    "text/xml",
    "application/json",
    "application/xml",
    "application/xhtml+xml",
)

internal fun isDisallowedApkContentType(contentType: String?): Boolean {
    val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
    if (mime.isEmpty()) return false
    return DISALLOWED_APK_MIME_PREFIXES.any { mime.startsWith(it) }
}

internal fun isApkMagicBytes(bytes: ByteArray, length: Int = bytes.size): Boolean =
    length >= 4 &&
        bytes.size >= 4 &&
        bytes[0] == 0x50.toByte() &&
        bytes[1] == 0x4B.toByte() &&
        bytes[2] == 0x03.toByte() &&
        bytes[3] == 0x04.toByte()

internal fun selectRepresentativeDownloadError(errors: List<Exception>): Exception? {
    if (errors.isEmpty()) return null
    return errors.firstOrNull { it !is InvalidApkPayloadException } ?: errors.first()
}

private fun extractHostForDiagnostic(url: String): String =
    runCatching { URI(url).host.orEmpty() }.getOrDefault("").ifBlank { "unknown" }

private fun describeDownloadErrorForDiagnostic(error: Throwable): String {
    if (error is InvalidApkPayloadException && !error.diagnosticDetail.isNullOrBlank()) {
        return error.diagnosticDetail
    }
    val msg = error.message?.trim().orEmpty()
    return if (msg.isNotEmpty()) "${error.javaClass.simpleName}($msg)" else error.javaClass.simpleName
}

internal fun prioritizeRememberedMirror(
    candidates: List<UpdateDownloadCandidate>,
    lastSuccessMirrorId: String?,
): List<UpdateDownloadCandidate> {
    val remembered = lastSuccessMirrorId?.trim()?.takeIf { it.isNotEmpty() } ?: return candidates
    val idx = candidates.indexOfFirst { it.id == remembered }
    if (idx <= 0) return candidates
    return buildList(candidates.size) {
        add(candidates[idx])
        candidates.forEachIndexed { i, item -> if (i != idx) add(item) }
    }
}

/**
 * 并发 `HEAD` 竞速选源：
 * - 全部候选镜像并发测活，首个健康节点到达后最多再等 350ms 吸收更快的同级节点，总耗时封顶 3s；
 * - 返回排序：健康节点（按延迟升序，优先照顾上次成功源与用户首选源）→ 超时未返回节点 → 明确失败节点。
 */
internal suspend fun raceDownloadCandidates(
    candidates: List<UpdateDownloadCandidate>,
    userAgent: String,
    expectedSizeBytes: Long,
    preferredMirror: UpdateDownloadMirror,
    lastSuccessMirrorId: String?,
    probe: suspend (url: String, userAgent: String, expectedSizeBytes: Long) -> DownloadProbeResult,
    totalTimeoutMs: Long = 3_000L,
    graceAfterFirstOkMs: Long = 350L,
): List<UpdateDownloadCandidate> {
    if (candidates.size <= 1) return candidates
    val results = LinkedHashMap<String, DownloadProbeResult>()
    coroutineScope {
        val channel = Channel<Pair<UpdateDownloadCandidate, DownloadProbeResult>>(candidates.size)
        val jobs = candidates.map { candidate ->
            async {
                val res = runCatching {
                    probe(candidate.url, userAgent, expectedSizeBytes)
                }.getOrElse { DownloadProbeResult(ok = false) }
                channel.trySend(candidate to res)
            }
        }
        try {
            withTimeoutOrNull(totalTimeoutMs) {
                var received = 0
                var gotFirstOk = false
                while (received < candidates.size) {
                    val item = if (gotFirstOk) {
                        withTimeoutOrNull(graceAfterFirstOkMs) { channel.receive() } ?: break
                    } else {
                        channel.receive()
                    }
                    received++
                    results[item.first.url] = item.second
                    if (item.second.ok) {
                        gotFirstOk = true
                    }
                }
            }
        } finally {
            jobs.forEach { it.cancel() }
            channel.close()
        }
    }

    val healthy = ArrayList<Pair<UpdateDownloadCandidate, Long>>()
    val unprobed = ArrayList<UpdateDownloadCandidate>()
    val failed = ArrayList<UpdateDownloadCandidate>()
    for (candidate in candidates) {
        val probeRes = results[candidate.url]
        when {
            probeRes == null -> unprobed += candidate
            probeRes.ok -> {
                var score = probeRes.latencyMs
                if (!lastSuccessMirrorId.isNullOrBlank() && candidate.id == lastSuccessMirrorId) score -= 150L
                if (candidate.mirror == preferredMirror) score -= 80L
                healthy += candidate to score
            }
            else -> failed += candidate
        }
    }
    healthy.sortBy { it.second }
    return buildList(candidates.size) {
        healthy.forEach { add(it.first) }
        addAll(unprobed)
        addAll(failed)
    }
}

internal fun shouldRetrySameMirror(
    error: Throwable,
    partFile: File,
    expectedSizeBytes: Long,
): Boolean {
    if (error is InvalidApkPayloadException) return false
    val msg = error.message.orEmpty()
    if (msg.startsWith("HTTP 403") || msg.startsWith("HTTP 404") || msg.startsWith("HTTP 410")) return false
    val hasValidPartial = partFile.isFile &&
        partFile.length() > 0L &&
        (expectedSizeBytes <= 0L || partFile.length() < expectedSizeBytes)
    if (hasValidPartial) return true
    val causes = generateSequence(error) { it.cause }.take(6).toList()
    return causes.any { cause ->
        cause is EOFException ||
            cause is ProtocolException ||
            cause is StallTimeoutException ||
            cause.javaClass.simpleName.contains("StreamReset", ignoreCase = true)
    }
}

private val CONTENT_RANGE_TOTAL_REGEX = Regex("^bytes\\s+\\d+-\\d+/(\\d+)$", RegexOption.IGNORE_CASE)

internal fun parseContentRangeTotal(header: String?): Long? {
    val match = CONTENT_RANGE_TOTAL_REGEX.matchEntire(header?.trim().orEmpty()) ?: return null
    return match.groupValues[1].toLongOrNull()?.takeIf { it > 0L }
}

private val HTTP_5XX_REGEX = Regex("^HTTP 5\\d\\d\\b")
private val CJK_CHAR_REGEX = Regex("[\\u4e00-\\u9fff]")

internal fun formatUserFacingNetworkError(
    error: Throwable,
    isDownload: Boolean,
): String {
    val causes = generateSequence(error) { it.cause }.take(6).toList()
    if (causes.any { it is UnknownHostException }) {
        return if (isDownload) {
            "无法解析下载服务器域名，请检查网络、切换下载源或确认应用联网权限"
        } else {
            "无法解析更新服务器域名，请检查网络连接、DNS 或应用联网权限"
        }
    }
    if (causes.any { it is SocketTimeoutException }) {
        return if (isDownload) {
            "下载超时，请切换下载源或稍后重试"
        } else {
            "连接更新服务器超时，请稍后重试或切换网络"
        }
    }
    if (causes.any { it is ConnectException }) {
        return if (isDownload) {
            "无法连接下载服务器，请切换下载源重试"
        } else {
            "无法连接更新服务器，请检查网络或代理设置"
        }
    }
    if (causes.any { it is SSLException }) {
        return "安全连接失败，请检查系统时间或网络代理设置"
    }
    val raw = error.message?.trim().orEmpty()
    if (raw.startsWith("HTTP 403") || raw.startsWith("HTTP 429")) {
        return if (isDownload) {
            "当前下载源访问受限，请切换下载源重试"
        } else {
            "更新服务请求受限，请稍后重试或切换下载源"
        }
    }
    if (raw.startsWith("HTTP 404")) {
        return if (isDownload) {
            "安装包暂不可用，请切换下载源或稍后重试"
        } else {
            "暂未找到已发布版本信息"
        }
    }
    if (HTTP_5XX_REGEX.containsMatchIn(raw)) {
        return if (isDownload) {
            "下载服务器暂时不可用，请切换下载源重试"
        } else {
            "更新服务器暂时不可用，请稍后重试"
        }
    }
    if (CJK_CHAR_REGEX.containsMatchIn(raw)) {
        return raw
    }
    return if (isDownload) {
        "网络异常，下载失败，请重试或切换下载源"
    } else {
        "网络异常，检查更新失败，请检查网络后重试"
    }
}
