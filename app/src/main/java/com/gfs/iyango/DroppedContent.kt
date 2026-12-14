package com.gfs.iyango

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.text.Html
import androidx.annotation.WorkerThread
import com.gfs.iyango.core.domain.AiAssistantSharePayload
import com.gfs.iyango.core.domain.AiImagePayload
import com.gfs.iyango.core.domain.ExternalScheduleImportPayload
import com.gfs.iyango.feature.main.ai.AiAssistantViewModel

internal sealed class DroppedContent(val route: String) {
    class Draft(val payload: AiAssistantSharePayload) : DroppedContent("aiassistant")
    class Schedule(val payload: ExternalScheduleImportPayload) : DroppedContent("importexport")
}

private val scheduleTypes = mapOf(
    "text/calendar" to "ics",
    "application/ics" to "ics",
    "text/csv" to "csv",
    "text/comma-separated-values" to "csv",
    "application/csv" to "csv",
    "application/json" to "json",
    "text/json" to "json",
)
private val dropTypes = scheduleTypes.keys + setOf(
    "text/plain", "text/html", "text/uri-list", "image/*", "application/octet-stream",
    "application/vnd.ms-excel",
)

internal fun ClipDescription.acceptsDrop(): Boolean = dropTypes.any(::hasMimeType)

private const val MAX_TEXT_CHARS = 64 * 1024
private const val MAX_ITEMS = 16

@WorkerThread
internal fun Context.readDrop(clip: ClipData): DroppedContent? {
    if (clip.itemCount !in 1..MAX_ITEMS) return null
    val text = StringBuilder()
    val images = mutableListOf<AiImagePayload>()
    for (index in 0 until clip.itemCount) {
        val item = clip.getItemAt(index)
        if (item.intent != null) return null
        val uri = item.uri
        val link = uri?.scheme == "https" || uri?.scheme == "http"
        val value = item.text ?: item.htmlText?.takeIf { it.length <= MAX_TEXT_CHARS }
            ?.let { Html.fromHtml(it, Html.FROM_HTML_MODE_COMPACT) } ?: if (link) uri.toString() else null
        if (value != null && (value.length > MAX_TEXT_CHARS || text.length + value.length > MAX_TEXT_CHARS)) {
            return null
        }
        if (!value.isNullOrBlank() && (link || value.toString() != uri?.toString())) {
            if (text.isNotEmpty()) text.append('\n')
            text.append(value.toString().trim())
            if (text.length > MAX_TEXT_CHARS) return null
        }
        if (uri == null || link) continue

        if (!isExternalContentUri(uri)) return null
        val name = resolveDisplayName(uri, fallback = "")
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
            ?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        val generic = mime.isEmpty() || mime == "application/octet-stream" || mime == "text/plain"
        val scheduleExt = when {
            ext in scheduleTypes.values -> ext
            mime in scheduleTypes -> scheduleTypes[mime]
            generic && ext !in SHARE_IMAGE_EXTENSIONS ->
                scheduleTypes.entries.firstOrNull { clip.description.hasMimeType(it.key) }?.value
            else -> null
        }
        if (scheduleExt != null) {
            if (clip.itemCount != 1) return null
            val bytes = readCappedBytes(uri)?.takeIf { it.isNotEmpty() } ?: return null
            return DroppedContent.Schedule(ExternalScheduleImportPayload(name.ifBlank { "schedule.$scheduleExt" }, bytes))
        }
        val isImage = mime.startsWith("image/") || ext in SHARE_IMAGE_EXTENSIONS ||
            (generic && clip.description.hasMimeType("image/*"))
        if (!isImage || images.size >= AiAssistantViewModel.MAX_ATTACHED_IMAGES) return null
        images += compressSharedImageUri(uri, name) ?: return null
    }
    if (text.isEmpty() && images.isEmpty()) return null
    return DroppedContent.Draft(AiAssistantSharePayload(text.toString(), images))
}
