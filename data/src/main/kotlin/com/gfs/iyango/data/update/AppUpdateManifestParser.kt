package com.gfs.iyango.data.update

import com.gfs.iyango.core.domain.AppUpdateRelease
import com.gfs.iyango.core.domain.AppUpdateReleaseNotesFormatter
import com.gfs.iyango.core.domain.UpdateDownloadMirror
import java.net.URI
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

internal data class ParsedUpdateManifest(
    val release: AppUpdateRelease,
    val minSupportedVersionCode: Long = 0,
)

internal data class GitHubRepoRef(
    val owner: String,
    val repo: String,
)

internal enum class UpdateCandidateFormat {
    JSON,
    ATOM,
}

internal data class UpdateFetchCandidate(
    val url: String,
    val format: UpdateCandidateFormat,
)

internal data class UpdateDownloadCandidate(
    val url: String,
    val mirror: UpdateDownloadMirror,
    val id: String = mirror.id,
    val label: String = mirror.label,
)

private data class BuiltinProxyMirror(
    val id: String,
    val label: String,
    val prefix: String,
)

private val EXTENDED_GITHUB_PROXIES = listOf(
    BuiltinProxyMirror(id = "ghproxy_yylx", label = "镜像 3", prefix = "https://git.yylx.win/"),
    BuiltinProxyMirror(id = "ghproxy_tvv", label = "镜像 4", prefix = "https://tvv.tw/"),
    BuiltinProxyMirror(id = "ghproxy_org", label = "镜像 5", prefix = "https://gh-proxy.org/"),
)

private const val MAX_REMOTE_DOWNLOAD_MIRRORS = 10

private val MANIFEST_JSON = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

private val PRIVATE_172_HOST = Regex("^172\\.(1[6-9]|2\\d|3[01])\\.\\d{1,3}\\.\\d{1,3}$")
private val SHA_256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")
private const val DEFAULT_RELEASE_APK_NAME = "iYango-release.apk"
private val GITHUB_LATEST_API_REGEX = Regex(
    "^https://api\\.github\\.com/repos/([^/\\s]+)/([^/\\s]+)/releases/latest/?$",
    RegexOption.IGNORE_CASE,
)
private val ATOM_ENTRY_REGEX = Regex("<entry>([\\s\\S]*?)</entry>")
private val ATOM_TAG_LINK_REGEX = Regex(
    """<link\b[^>]*\bhref\s*=\s*"(https://github\.com/[^"]+/releases/tag/([^"]+))"""",
)
private val ATOM_TITLE_REGEX = Regex("<title[^>]*>([\\s\\S]*?)</title>")
private val ATOM_UPDATED_REGEX = Regex("<updated[^>]*>([\\s\\S]*?)</updated>")
private val ATOM_CONTENT_REGEX = Regex("<content[^>]*>([\\s\\S]*?)</content>")
private val HTML_APK_LINK_REGEX = Regex(
    """<a\b[^>]*\bhref\s*=\s*"(https://[^"]+\.apk)"""",
    RegexOption.IGNORE_CASE,
)
private val HTML_TABLE_REGEX = Regex("<table[\\s\\S]*?</table>", RegexOption.IGNORE_CASE)
private val HTML_H2_REGEX = Regex("<h2[^>]*>([\\s\\S]*?)</h2>", RegexOption.IGNORE_CASE)
private val HTML_H3_REGEX = Regex("<h3[^>]*>([\\s\\S]*?)</h3>", RegexOption.IGNORE_CASE)
private val HTML_LI_REGEX = Regex("<li[^>]*>([\\s\\S]*?)</li>", RegexOption.IGNORE_CASE)
private val HTML_BLOCK_BREAK_REGEX = Regex(
    "<br\\s*/?>|</p>|</div>|</ul>|</ol>",
    RegexOption.IGNORE_CASE,
)
private val HTML_TAG_REGEX = Regex("<[^>]+>")
private val XML_ENTITY_REGEX = Regex("&(lt|gt|quot|apos|amp|#\\d+|#x[0-9a-fA-F]+);")

private data class ExtractedApkAsset(
    val url: String = "",
    val name: String = "",
    val sizeBytes: Long = 0L,
)

internal object AppUpdateManifestParser {

    fun extractGitHubRepo(endpoint: String): GitHubRepoRef? {
        val match = GITHUB_LATEST_API_REGEX.matchEntire(endpoint.trim()) ?: return null
        val owner = match.groupValues[1].trim()
        val repo = match.groupValues[2].trim()
        if (owner.isEmpty() || repo.isEmpty()) return null
        return GitHubRepoRef(owner = owner, repo = repo)
    }

    fun buildLatestCheckCandidates(
        endpoint: String,
        mirror: UpdateDownloadMirror,
    ): List<UpdateFetchCandidate> {
        val clean = endpoint.trim()
        val directApi = UpdateFetchCandidate(clean, UpdateCandidateFormat.JSON)
        val repo = extractGitHubRepo(clean) ?: return listOf(directApi)
        val manifestRaw = "https://github.com/${repo.owner}/${repo.repo}/releases/latest/download/update-manifest.json"
        val ghProxyManifest = UpdateFetchCandidate(
            url = UpdateDownloadMirror.GHPROXY.resolveUrl(manifestRaw),
            format = UpdateCandidateFormat.JSON,
        )
        val ghFastManifest = UpdateFetchCandidate(
            url = UpdateDownloadMirror.GHFAST.resolveUrl(manifestRaw),
            format = UpdateCandidateFormat.JSON,
        )
        val yylxManifest = UpdateFetchCandidate(
            url = "https://git.yylx.win/$manifestRaw",
            format = UpdateCandidateFormat.JSON,
        )
        val tvvManifest = UpdateFetchCandidate(
            url = "https://tvv.tw/$manifestRaw",
            format = UpdateCandidateFormat.JSON,
        )
        val ghProxyAtom = UpdateFetchCandidate(
            url = UpdateDownloadMirror.GHPROXY.resolveUrl("https://github.com/${repo.owner}/${repo.repo}/releases.atom"),
            format = UpdateCandidateFormat.ATOM,
        )
        val ghFastAtom = UpdateFetchCandidate(
            url = UpdateDownloadMirror.GHFAST.resolveUrl("https://github.com/${repo.owner}/${repo.repo}/releases.atom"),
            format = UpdateCandidateFormat.ATOM,
        )
        return when (mirror) {
            UpdateDownloadMirror.DIRECT -> listOf(
                directApi,
                ghProxyManifest,
                ghFastManifest,
                yylxManifest,
                tvvManifest,
                ghProxyAtom,
                ghFastAtom,
            )

            UpdateDownloadMirror.GHPROXY -> listOf(
                ghProxyManifest,
                ghFastManifest,
                yylxManifest,
                tvvManifest,
                ghProxyAtom,
                ghFastAtom,
                directApi,
            )

            UpdateDownloadMirror.GHFAST -> listOf(
                ghFastManifest,
                ghProxyManifest,
                yylxManifest,
                tvvManifest,
                ghFastAtom,
                ghProxyAtom,
                directApi,
            )
        }.distinctBy { it.url }
    }

    /**
     * 按首选下载源 + 远端动态下发镜像池 + 内置高速加速池生成去重且通过 HTTPS 校验的安装包下载候选队列。
     *
     * - [remoteMirrors] 支持完整 APK 地址（如自有 R2/OSS/CDN 链接）或以 `/` 结尾的反代前缀模板；
     * - 保持用户首选镜像顺序优先，同时补充已验证的高速镜像节点供竞速与故障切换兜底。
     */
    fun buildDownloadCandidates(
        rawUrl: String,
        preferredMirror: UpdateDownloadMirror,
        remoteMirrors: List<String> = emptyList(),
        includeExtendedMirrors: Boolean = true,
    ): List<UpdateDownloadCandidate> {
        val trimmed = rawUrl.trim()
        if (!isSafeExternalUrl(trimmed)) return emptyList()
        val isGitHubAsset = isGitHubDownloadAsset(trimmed)
        val seen = LinkedHashSet<String>()
        val result = ArrayList<UpdateDownloadCandidate>()

        fun addCandidate(url: String, mirror: UpdateDownloadMirror, id: String, label: String) {
            if (isSafeExternalUrl(url) && seen.add(url)) {
                result += UpdateDownloadCandidate(url = url, mirror = mirror, id = id, label = label)
            }
        }

        // 1. 远端 update-manifest.json 下发的动态镜像优先入队（方便无需发版即可切换自有 CDN 或新反代）
        remoteMirrors.take(MAX_REMOTE_DOWNLOAD_MIRRORS).forEachIndexed { idx, entry ->
            val resolved = resolveRemoteMirrorEntry(entry, trimmed, isGitHubAsset) ?: return@forEachIndexed
            val hostLabel = extractMirrorDisplayLabel(resolved, fallbackIndex = idx + 1)
            addCandidate(
                url = resolved,
                mirror = preferredMirror,
                id = "remote_${idx + 1}_${hostLabel.hashCode().toUInt()}",
                label = hostLabel,
            )
        }

        // 2. 用户当前选中的 3 条核心镜像
        for (mirror in preferredMirror.fallbackOrder()) {
            val resolved = mirror.resolveUrl(trimmed)
            addCandidate(url = resolved, mirror = mirror, id = mirror.id, label = mirror.label)
        }

        // 3. 扩展内置高可用 GitHub 加速池（仅对 GitHub 资产生效）
        if (includeExtendedMirrors && isGitHubAsset) {
            for (proxy in EXTENDED_GITHUB_PROXIES) {
                addCandidate(
                    url = "${proxy.prefix}$trimmed",
                    mirror = UpdateDownloadMirror.GHPROXY,
                    id = proxy.id,
                    label = proxy.label,
                )
            }
        }

        return result
    }

    private fun isGitHubDownloadAsset(url: String): Boolean =
        url.startsWith("https://github.com/") ||
            url.startsWith("https://objects.githubusercontent.com/") ||
            url.startsWith("https://release-assets.githubusercontent.com/")

    private fun resolveRemoteMirrorEntry(
        entry: String,
        rawUrl: String,
        isGitHubAsset: Boolean,
    ): String? {
        val clean = entry.trim()
        if (clean.isEmpty()) return null
        val resolved = if (clean.endsWith("/") && isGitHubAsset) {
            "$clean$rawUrl"
        } else {
            clean
        }
        return resolved.takeIf { isSafeExternalUrl(it) }
    }

    private fun extractMirrorDisplayLabel(url: String, fallbackIndex: Int): String {
        val host = runCatching { URI(url).host.orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
        return when {
            host == "wget.la" -> "镜像 1"
            host == "cdn.gh-proxy.org" -> "镜像 2"
            host == "git.yylx.win" -> "镜像 3"
            host == "tvv.tw" -> "镜像 4"
            host == "gh-proxy.org" || host == "gh-proxy.com" || host == "hk.gh-proxy.org" || host == "edgeone.gh-proxy.org" -> "镜像 5"
            host == "github.com" || host.endsWith(".githubusercontent.com") -> "直连 GitHub"
            host.isNotBlank() -> "云端镜像 $fallbackIndex"
            else -> "云端镜像"
        }
    }

    fun buildReleaseHistoryCandidates(
        endpoint: String,
        mirror: UpdateDownloadMirror,
    ): List<UpdateFetchCandidate> {
        val listUrl = deriveReleasesListUrl(endpoint) ?: return emptyList()
        val directList = UpdateFetchCandidate(listUrl, UpdateCandidateFormat.JSON)
        val repo = extractGitHubRepo(endpoint) ?: return listOf(directList)
        val atomRaw = "https://github.com/${repo.owner}/${repo.repo}/releases.atom"
        val ghProxyAtom = UpdateFetchCandidate(
            url = UpdateDownloadMirror.GHPROXY.resolveUrl(atomRaw),
            format = UpdateCandidateFormat.ATOM,
        )
        val ghFastAtom = UpdateFetchCandidate(
            url = UpdateDownloadMirror.GHFAST.resolveUrl(atomRaw),
            format = UpdateCandidateFormat.ATOM,
        )
        return when (mirror) {
            UpdateDownloadMirror.DIRECT -> listOf(directList, ghProxyAtom, ghFastAtom)
            UpdateDownloadMirror.GHPROXY -> listOf(ghProxyAtom, ghFastAtom, directList)
            UpdateDownloadMirror.GHFAST -> listOf(ghFastAtom, ghProxyAtom, directList)
        }
    }

    /**
     * 按指定版本 Tag（如 `v1.6`）构建拉取更新说明的候选线路，复用于离线资产缺失时的远端兜底。
     */
    fun buildTagReleaseCandidates(
        endpoint: String,
        versionName: String,
        mirror: UpdateDownloadMirror,
    ): List<UpdateFetchCandidate> {
        val cleanVer = versionName.trim().removePrefix("v").removePrefix("V")
        if (cleanVer.isEmpty()) return emptyList()
        val repo = extractGitHubRepo(endpoint) ?: return emptyList()
        val tag = "v$cleanVer"
        val manifestRaw = "https://github.com/${repo.owner}/${repo.repo}/releases/download/$tag/update-manifest.json"
        val directTagApi = UpdateFetchCandidate(
            url = "https://api.github.com/repos/${repo.owner}/${repo.repo}/releases/tags/$tag",
            format = UpdateCandidateFormat.JSON,
        )
        val directManifest = UpdateFetchCandidate(
            url = manifestRaw,
            format = UpdateCandidateFormat.JSON,
        )
        val ghProxyManifest = UpdateFetchCandidate(
            url = UpdateDownloadMirror.GHPROXY.resolveUrl(manifestRaw),
            format = UpdateCandidateFormat.JSON,
        )
        val ghFastManifest = UpdateFetchCandidate(
            url = UpdateDownloadMirror.GHFAST.resolveUrl(manifestRaw),
            format = UpdateCandidateFormat.JSON,
        )
        val yylxManifest = UpdateFetchCandidate(
            url = "https://git.yylx.win/$manifestRaw",
            format = UpdateCandidateFormat.JSON,
        )
        return when (mirror) {
            UpdateDownloadMirror.DIRECT -> listOf(
                directManifest,
                directTagApi,
                ghProxyManifest,
                ghFastManifest,
                yylxManifest,
            )

            UpdateDownloadMirror.GHPROXY -> listOf(
                ghProxyManifest,
                ghFastManifest,
                yylxManifest,
                directManifest,
                directTagApi,
            )

            UpdateDownloadMirror.GHFAST -> listOf(
                ghFastManifest,
                ghProxyManifest,
                yylxManifest,
                directManifest,
                directTagApi,
            )
        }
    }

    fun parse(jsonText: String, fallbackRepo: GitHubRepoRef? = null): ParsedUpdateManifest? {
        if (jsonText.isBlank()) return null
        val root = runCatching { MANIFEST_JSON.parseToJsonElement(jsonText) as? JsonObject }.getOrNull()
            ?: return null
        return parseReleaseObject(root, fallbackRepo = fallbackRepo)
    }

    fun parseLatestFromAtom(xmlText: String): ParsedUpdateManifest? =
        parseReleaseAtomFeed(xmlText, requireApkAsset = true)
            .firstOrNull()
            ?.let { ParsedUpdateManifest(release = it) }

    fun parseReleaseAtomFeed(
        xmlText: String,
        requireApkAsset: Boolean = false,
    ): List<AppUpdateRelease> {
        if (xmlText.isBlank()) return emptyList()
        return ATOM_ENTRY_REGEX.findAll(xmlText).mapNotNull { entryMatch ->
            val block = entryMatch.groupValues[1]
            val linkMatch = ATOM_TAG_LINK_REGEX.find(block)
            val pageUrl = linkMatch?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { isSafeExternalUrl(it) }
                .orEmpty()
            val titleRaw = ATOM_TITLE_REGEX.find(block)?.groupValues?.getOrNull(1)
                ?.let(::decodeXmlEntities)
                ?.trim()
                .orEmpty()
            val rawTag = linkMatch?.groupValues?.getOrNull(2)?.trim()
                ?.ifBlank { null }
                ?: titleRaw.substringBefore(':').trim()
            val versionName = rawTag.removePrefix("v").removePrefix("V").trim()
            if (versionName.isBlank()) return@mapNotNull null

            val publishedAt = ATOM_UPDATED_REGEX.find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val encodedHtml = ATOM_CONTENT_REGEX.find(block)?.groupValues?.getOrNull(1).orEmpty()
            val decodedHtml = decodeXmlEntities(encodedHtml)
            val apkUrl = HTML_APK_LINK_REGEX.find(decodedHtml)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { isSafeExternalUrl(it) }
                .orEmpty()
            if (requireApkAsset && apkUrl.isBlank()) return@mapNotNull null

            val apkFileName = if (apkUrl.isNotBlank()) apkUrl.substringAfterLast('/') else ""
            val notes = htmlFragmentToReleaseNotes(decodedHtml)

            AppUpdateRelease(
                versionCode = 0L,
                versionName = versionName,
                releaseNotes = notes,
                downloadUrl = apkUrl,
                pageUrl = pageUrl,
                publishedAt = publishedAt,
                apkFileName = apkFileName,
            )
        }.toList()
    }

    fun parseReleaseList(jsonText: String): List<AppUpdateRelease> {
        if (jsonText.isBlank()) return emptyList()
        val array = runCatching { MANIFEST_JSON.parseToJsonElement(jsonText) as? JsonArray }.getOrNull()
            ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            if (firstBoolean(obj, listOf("draft")) == true) return@mapNotNull null
            parseReleaseObject(obj)?.release
        }
    }

    fun deriveReleasesListUrl(latestEndpoint: String): String? {
        val trimmed = latestEndpoint.trim().trimEnd('/')
        if (!trimmed.endsWith("/releases/latest", ignoreCase = true)) return null
        return "${trimmed.dropLast("/latest".length)}?per_page=10"
    }

    private fun parseReleaseObject(
        root: JsonObject,
        fallbackRepo: GitHubRepoRef? = null,
    ): ParsedUpdateManifest? {
        val versionCode = firstLong(root, listOf("versionCode", "version_code")) ?: 0L
        val rawTagOrVersion = firstString(root, listOf("versionName", "version_name", "tag_name", "tagName", "version"))
            .orEmpty()
            .trim()
        val releaseTitle = firstString(root, listOf("name")).orEmpty().trim()
        val versionName = rawTagOrVersion
            .removePrefix("v")
            .removePrefix("V")
            .ifBlank { releaseTitle.removePrefix("v").removePrefix("V") }

        if (versionCode <= 0L && versionName.isBlank()) return null

        val rawNotes = firstString(root, listOf("releaseNotes", "release_notes", "changelog", "notes", "body"))
            .orEmpty()
            .trim()
        val notes = extractInAppReleaseNotes(rawNotes)
        val publishedAt = firstString(root, listOf("publishedAt", "published_at", "date"))
            .orEmpty()
            .trim()
        val forceUpdate = firstBoolean(root, listOf("forceUpdate", "force_update", "force")) ?: false
        val minSupported = firstLong(root, listOf("minSupportedVersionCode", "min_supported_version_code")) ?: 0L

        val explicitDownload = firstString(
            root,
            listOf("downloadUrl", "download_url", "apkUrl", "apk_url", "url"),
        ).orEmpty().trim()
        val downloadMirrors = firstStringList(
            root,
            listOf("downloadMirrors", "download_mirrors", "mirrors"),
        ).filter { isSafeExternalUrl(it) }.distinct().take(MAX_REMOTE_DOWNLOAD_MIRRORS)
        val asset = extractGithubApkAsset(root["assets"] as? JsonArray)
        var downloadUrl = listOf(explicitDownload, asset.url)
            .firstOrNull { isSafeExternalUrl(it) }
            .orEmpty()

        val apkSizeBytes = (firstLong(root, listOf("apkSizeBytes", "size")) ?: asset.sizeBytes)
            .coerceAtLeast(0L)
        val apkSha256 = firstString(root, listOf("apkSha256", "sha256", "sha256Hex"))
            .orEmpty()
            .trim()
            .lowercase(Locale.ROOT)
            .takeIf { SHA_256_HEX_REGEX.matches(it) }
            .orEmpty()
        var apkFileName = firstString(root, listOf("apkFileName", "fileName"))
            .orEmpty()
            .trim()
            .ifEmpty { asset.name }

        var pageUrl = firstString(root, listOf("pageUrl", "page_url", "html_url"))
            .orEmpty()
            .trim()
            .takeIf { isSafeExternalUrl(it) }
            .orEmpty()

        if (fallbackRepo != null && rawTagOrVersion.isNotBlank()) {
            if (downloadUrl.isBlank()) {
                val derived = "https://github.com/${fallbackRepo.owner}/${fallbackRepo.repo}/releases/download/$rawTagOrVersion/$DEFAULT_RELEASE_APK_NAME"
                if (isSafeExternalUrl(derived)) downloadUrl = derived
            }
            if (apkFileName.isBlank()) {
                apkFileName = DEFAULT_RELEASE_APK_NAME
            }
            if (pageUrl.isBlank()) {
                val derivedPage = "https://github.com/${fallbackRepo.owner}/${fallbackRepo.repo}/releases/tag/$rawTagOrVersion"
                if (isSafeExternalUrl(derivedPage)) pageUrl = derivedPage
            }
        }

        return ParsedUpdateManifest(
            release = AppUpdateRelease(
                versionCode = versionCode.coerceAtLeast(0L),
                versionName = versionName,
                releaseNotes = notes,
                downloadUrl = downloadUrl,
                downloadMirrors = downloadMirrors,
                pageUrl = pageUrl,
                publishedAt = publishedAt,
                forceUpdate = forceUpdate,
                apkSizeBytes = apkSizeBytes,
                apkFileName = apkFileName,
                apkSha256 = apkSha256,
            ),
            minSupportedVersionCode = minSupported.coerceAtLeast(0L),
        )
    }

    private fun htmlFragmentToReleaseNotes(decodedHtml: String): String {
        if (decodedHtml.isBlank()) return ""
        val withoutTables = HTML_TABLE_REGEX.replace(decodedHtml, "\n")
        val withHeadings = HTML_H2_REGEX.replace(withoutTables) { "\n## ${it.groupValues[1].trim()}\n" }
            .let { HTML_H3_REGEX.replace(it) { m -> "\n### ${m.groupValues[1].trim()}\n" } }
            .let { HTML_LI_REGEX.replace(it) { m -> "\n- ${m.groupValues[1].trim()}" } }
            .let { HTML_BLOCK_BREAK_REGEX.replace(it, "\n") }
        val plainText = decodeXmlEntities(HTML_TAG_REGEX.replace(withHeadings, ""))
            .lines()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
        return extractInAppReleaseNotes(plainText)
    }

    private fun decodeXmlEntities(input: String): String {
        if (input.isEmpty() || !input.contains('&')) return input
        return XML_ENTITY_REGEX.replace(input) { match ->
            when (val token = match.groupValues[1]) {
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                "amp" -> "&"
                else -> {
                    val codePoint = when {
                        token.startsWith("#x", ignoreCase = true) -> token.drop(2).toIntOrNull(16)
                        token.startsWith("#") -> token.drop(1).toIntOrNull(10)
                        else -> null
                    }
                    if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                        String(Character.toChars(codePoint))
                    } else {
                        match.value
                    }
                }
            }
        }
    }

    internal fun extractInAppReleaseNotes(rawBody: String): String =
        AppUpdateReleaseNotesFormatter.extractChangelog(rawBody)

    internal fun isSafeExternalUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        val host = uri.host?.trim()?.removePrefix("[")?.removeSuffix("]")?.lowercase(Locale.ROOT).orEmpty()
        if (host.isEmpty()) return false
        return when (scheme) {
            "https" -> true
            "http" -> host == "localhost" ||
                host == "127.0.0.1" ||
                host == "10.0.2.2" ||
                host.startsWith("10.") ||
                host.startsWith("192.168.") ||
                PRIVATE_172_HOST.matches(host)
            else -> false
        }
    }

    private fun extractGithubApkAsset(assets: JsonArray?): ExtractedApkAsset {
        if (assets == null) return ExtractedApkAsset()
        val entries = assets.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val url = (obj["browser_download_url"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
                .orEmpty()
            val name = (obj["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
            val size = firstLong(obj, listOf("size")) ?: 0L
            ExtractedApkAsset(url = url, name = name, sizeBytes = size).takeIf { url.isNotEmpty() }
        }
        val apk = entries.firstOrNull { entry ->
            entry.name.endsWith(".apk", ignoreCase = true) || entry.url.endsWith(".apk", ignoreCase = true)
        }
        return apk ?: entries.firstOrNull() ?: ExtractedApkAsset()
    }

    private fun firstString(obj: JsonObject, keys: List<String>): String? {
        for (key in keys) {
            val primitive = obj[key] as? JsonPrimitive ?: continue
            if (primitive.isString) return primitive.content
        }
        return null
    }

    private fun firstStringList(obj: JsonObject, keys: List<String>): List<String> {
        for (key in keys) {
            val array = obj[key] as? JsonArray ?: continue
            return array.mapNotNull { elem ->
                (elem as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
            }
        }
        return emptyList()
    }

    private fun firstLong(obj: JsonObject, keys: List<String>): Long? {
        for (key in keys) {
            val primitive = obj[key] as? JsonPrimitive ?: continue
            primitive.longOrNull?.let { return it }
            if (primitive.isString) {
                primitive.content.trim().toLongOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun firstBoolean(obj: JsonObject, keys: List<String>): Boolean? {
        for (key in keys) {
            val primitive = obj[key] as? JsonPrimitive ?: continue
            primitive.booleanOrNull?.let { return it }
            if (primitive.isString) {
                when (primitive.content.trim().lowercase(Locale.ROOT)) {
                    "true", "1" -> return true
                    "false", "0" -> return false
                }
            }
        }
        return null
    }
}
