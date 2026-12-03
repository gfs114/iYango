package com.gfs.iyango.data.update

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.gfs.iyango.core.domain.UpdateDownloadMirror
import com.gfs.iyango.core.domain.UpgradeCheckOutcome
import com.gfs.iyango.core.domain.WhatsNewNotesParser
import com.gfs.iyango.core.domain.WhatsNewPort
import com.gfs.iyango.core.domain.WhatsNewRelease
import com.gfs.iyango.core.domain.WhatsNewUpgradeEvaluator
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * 更新后首次打开全屏更新页仓储（方案 A：离线内置资产 + 应用内下载前缓存 + GitHub Tag 镜像兜底）。
 *
 * - 冷启动同步路径 [evaluateSyncOnLaunch] 只读本地 SharedPreferences 与 ~2KB 离线资产，
 *   确保首帧零网络延迟即可决定是否衔接启动屏一镜到底转场；
 * - 全新安装静默记录当前版本号并跳过；仅覆盖升级触发（兼容 v1.5 → v1.6 存量老用户）；
 * - 若本地离线资产和缓存均缺失或版本不匹配，由 [resolveRemoteFallbackIfNeeded] 异步按 Tag 拉取兜底。
 */
@Singleton
class DefaultWhatsNewRepository internal constructor(
    private val currentVersionProvider: () -> PackageInstallInfo,
    private val prefsProvider: () -> SharedPreferences,
    private val updatePrefsProvider: () -> SharedPreferences,
    private val bundledAssetReader: () -> String?,
    private val defaultEndpointProvider: () -> String,
    private val httpGet: suspend (url: String, userAgent: String) -> String,
) : WhatsNewPort {

    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(
        currentVersionProvider = { readPackageInstallInfo(context) },
        prefsProvider = { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) },
        updatePrefsProvider = { context.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE) },
        bundledAssetReader = {
            runCatching {
                context.assets.open(ASSET_FILE_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()
        },
        defaultEndpointProvider = { AppUpdateConfig.UPDATE_CHECK_URL },
        httpGet = ::defaultHttpGet,
    )

    internal data class PackageInstallInfo(
        val versionCode: Long,
        val versionName: String,
        val firstInstallTimeMs: Long,
        val lastUpdateTimeMs: Long,
    )

    private val remoteMutex = Mutex()
    private val _pendingRelease = MutableStateFlow<WhatsNewRelease?>(null)
    override val pendingRelease: StateFlow<WhatsNewRelease?> = _pendingRelease.asStateFlow()

    @Volatile
    private var evaluated = false

    @Volatile
    private var needsRemoteFallback = false

    override fun evaluateSyncOnLaunch(): WhatsNewRelease? {
        if (evaluated) return _pendingRelease.value
        synchronized(this) {
            if (evaluated) return _pendingRelease.value
            evaluated = true

            val pkg = currentVersionProvider()
            val prefs = prefsProvider()
            val lastSeen = if (prefs.contains(KEY_LAST_SEEN_VERSION_CODE)) {
                prefs.getLong(KEY_LAST_SEEN_VERSION_CODE, 0L)
            } else {
                null
            }
            val isLegacyUpgrade = WhatsNewUpgradeEvaluator.isOverwriteInstall(
                firstInstallTimeMs = pkg.firstInstallTimeMs,
                lastUpdateTimeMs = pkg.lastUpdateTimeMs,
            )
            when (WhatsNewUpgradeEvaluator.evaluate(pkg.versionCode, lastSeen, isLegacyUpgrade)) {
                UpgradeCheckOutcome.FRESH_INSTALL_SKIP -> {
                    prefs.edit().putLong(KEY_LAST_SEEN_VERSION_CODE, pkg.versionCode).apply()
                    return null
                }

                UpgradeCheckOutcome.ALREADY_SEEN -> {
                    return null
                }

                UpgradeCheckOutcome.SHOW_WHATS_NEW -> {
                    val localRelease = resolveLocalRelease(pkg)
                    if (localRelease != null) {
                        _pendingRelease.value = localRelease
                        needsRemoteFallback = false
                        return localRelease
                    }
                    needsRemoteFallback = true
                    return null
                }
            }
        }
    }

    override suspend fun resolveRemoteFallbackIfNeeded() {
        if (!needsRemoteFallback) return
        remoteMutex.withLock {
            if (!needsRemoteFallback || _pendingRelease.value != null) return
            val pkg = currentVersionProvider()
            val fetched = fetchRemoteReleaseForVersion(pkg)
            if (fetched != null && needsRemoteFallback) {
                _pendingRelease.value = fetched
                needsRemoteFallback = false
            }
        }
    }

    override fun markCurrentVersionSeen() {
        val pkg = currentVersionProvider()
        needsRemoteFallback = false
        _pendingRelease.value = null
        if (pkg.versionCode > 0L) {
            prefsProvider().edit()
                .putLong(KEY_LAST_SEEN_VERSION_CODE, pkg.versionCode)
                .apply()
        }
    }

    override fun cachePendingReleaseNotes(
        versionCode: Long,
        versionName: String,
        releaseNotes: String,
        publishedAt: String,
    ) {
        val cleanNotes = releaseNotes.trim()
        if (cleanNotes.isEmpty()) return
        prefsProvider().edit()
            .putLong(KEY_CACHED_VERSION_CODE, versionCode)
            .putString(KEY_CACHED_VERSION_NAME, versionName.trim())
            .putString(KEY_CACHED_NOTES, cleanNotes)
            .putString(KEY_CACHED_PUBLISHED_AT, publishedAt.trim())
            .apply()
    }

    override suspend fun loadCurrentReleaseForReplay(): WhatsNewRelease? {
        val pkg = currentVersionProvider()
        resolveLocalRelease(pkg)?.let { return it }
        return fetchRemoteReleaseForVersion(pkg)
    }

    private fun resolveLocalRelease(pkg: PackageInstallInfo): WhatsNewRelease? {
        parseBundledAsset()?.takeIf { matchesCurrentPackage(it, pkg) }?.let { return it }
        readCachedRelease()?.takeIf { matchesCurrentPackage(it, pkg) }?.let { return it }
        return null
    }

    private fun parseBundledAsset(): WhatsNewRelease? {
        val raw = bundledAssetReader()?.takeIf { it.isNotBlank() } ?: return null
        val root = runCatching { WHATS_NEW_JSON.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            ?: return null
        val code = (root["versionCode"] as? JsonPrimitive)?.longOrNull ?: 0L
        val name = (root["versionName"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val notes = (root["releaseNotes"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val publishedAt = (root["publishedAt"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val sections = WhatsNewNotesParser.parseSections(notes)
        if (sections.isEmpty()) return null
        return WhatsNewRelease(
            versionCode = code,
            versionName = name,
            publishedAt = publishedAt,
            sections = sections,
            rawNotes = notes,
        )
    }

    private fun readCachedRelease(): WhatsNewRelease? {
        val prefs = prefsProvider()
        val notes = prefs.getString(KEY_CACHED_NOTES, null)?.trim().orEmpty()
        if (notes.isEmpty()) return null
        val sections = WhatsNewNotesParser.parseSections(notes)
        if (sections.isEmpty()) return null
        return WhatsNewRelease(
            versionCode = prefs.getLong(KEY_CACHED_VERSION_CODE, 0L),
            versionName = prefs.getString(KEY_CACHED_VERSION_NAME, null)?.trim().orEmpty(),
            publishedAt = prefs.getString(KEY_CACHED_PUBLISHED_AT, null)?.trim().orEmpty(),
            sections = sections,
            rawNotes = notes,
        )
    }

    private suspend fun fetchRemoteReleaseForVersion(pkg: PackageInstallInfo): WhatsNewRelease? =
        withContext(Dispatchers.IO) {
            val updatePrefs = updatePrefsProvider()
            val endpoint = updatePrefs.getString(KEY_UPDATE_CUSTOM_ENDPOINT, null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: defaultEndpointProvider().trim()
            val mirror = UpdateDownloadMirror.fromId(updatePrefs.getString(KEY_UPDATE_DOWNLOAD_MIRROR, null))
            val candidates = AppUpdateManifestParser.buildTagReleaseCandidates(
                endpoint = endpoint,
                versionName = pkg.versionName,
                mirror = mirror,
            ).filter { AppUpdateManifestParser.isSafeExternalUrl(it.url) }
            if (candidates.isEmpty()) return@withContext null

            val repo = AppUpdateManifestParser.extractGitHubRepo(endpoint)
            val ua = "iYango/${pkg.versionName} (Android)"
            for (candidate in candidates) {
                try {
                    val body = httpGet(candidate.url, ua)
                    val parsed = AppUpdateManifestParser.parse(body, fallbackRepo = repo) ?: continue
                    val sections = WhatsNewNotesParser.parseSections(parsed.release.releaseNotes)
                    if (sections.isNotEmpty()) {
                        val release = WhatsNewRelease(
                            versionCode = if (parsed.release.versionCode > 0L) parsed.release.versionCode else pkg.versionCode,
                            versionName = parsed.release.versionName.ifBlank { pkg.versionName },
                            publishedAt = parsed.release.publishedAt,
                            sections = sections,
                            rawNotes = parsed.release.releaseNotes,
                        )
                        cachePendingReleaseNotes(
                            versionCode = release.versionCode,
                            versionName = release.versionName,
                            releaseNotes = release.rawNotes,
                            publishedAt = release.publishedAt,
                        )
                        return@withContext release
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // 静默回退下一条镜像线路。
                }
            }
            null
        }

    private fun matchesCurrentPackage(release: WhatsNewRelease, pkg: PackageInstallInfo): Boolean {
        if (release.versionCode > 0L && pkg.versionCode > 0L && release.versionCode == pkg.versionCode) {
            return true
        }
        val cleanRelease = normalizeVersionName(release.versionName)
        val cleanPkg = normalizeVersionName(pkg.versionName)
        return cleanRelease.isNotEmpty() && cleanRelease == cleanPkg
    }

    private companion object {
        const val PREFS_NAME = "iyango_whats_new_prefs"
        const val UPDATE_PREFS_NAME = "iyango_update_prefs"
        const val ASSET_FILE_NAME = "whats_new.json"
        const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
        const val KEY_CACHED_VERSION_CODE = "cached_release_version_code"
        const val KEY_CACHED_VERSION_NAME = "cached_release_version_name"
        const val KEY_CACHED_NOTES = "cached_release_notes"
        const val KEY_CACHED_PUBLISHED_AT = "cached_release_published_at"
        const val KEY_UPDATE_CUSTOM_ENDPOINT = "custom_endpoint_override"
        const val KEY_UPDATE_DOWNLOAD_MIRROR = "download_mirror"
        const val MAX_BODY_BYTES = 256 * 1024

        private val WHATS_NEW_JSON = Json { ignoreUnknownKeys = true }

        private val httpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(6, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        private fun normalizeVersionName(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V")

        private fun readPackageInstallInfo(context: Context): PackageInstallInfo {
            val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            val name = info?.versionName?.trim().orEmpty().ifEmpty { "1.6" }
            val code = when {
                info == null -> 0L
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> info.longVersionCode
                else -> {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
            }
            return PackageInstallInfo(
                versionCode = code,
                versionName = name,
                firstInstallTimeMs = info?.firstInstallTime ?: 0L,
                lastUpdateTimeMs = info?.lastUpdateTime ?: 0L,
            )
        }

        private suspend fun defaultHttpGet(url: String, userAgent: String): String {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/vnd.github+json, application/json")
                .get()
                .build()
            val call = httpClient.newCall(request)
            return suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(
                    object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (cont.isActive) cont.resumeWithException(e)
                        }

                        override fun onResponse(call: Call, response: Response) {
                            response.use { res ->
                                if (!res.isSuccessful) {
                                    if (cont.isActive) cont.resumeWithException(IOException("HTTP ${res.code}"))
                                    return
                                }
                                val body = res.body
                                if (body == null) {
                                    if (cont.isActive) cont.resume("")
                                    return
                                }
                                val bytes = body.byteStream().use { input ->
                                    val buffer = ByteArray(4096)
                                    val out = java.io.ByteArrayOutputStream()
                                    var total = 0
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        total += read
                                        if (total > MAX_BODY_BYTES) throw IOException("响应体过大")
                                        out.write(buffer, 0, read)
                                    }
                                    out.toByteArray()
                                }
                                if (cont.isActive) cont.resume(bytes.toString(Charsets.UTF_8))
                            }
                        }
                    },
                )
            }
        }
    }
}
