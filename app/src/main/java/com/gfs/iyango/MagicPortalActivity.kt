package com.gfs.iyango

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.annotation.WorkerThread
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.gfs.iyango.core.domain.runSuspendCatching
import com.gfs.iyango.feature.main.ai.AiAssistantViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 荣耀任意门显式入口。只接收分享数据，外部传来的路由、标记和授权不转交给内部页面。 */
class MagicPortalActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val content = withContext(Dispatchers.IO) {
                runSuspendCatching { readMagicPortal(intent) }.getOrNull()
            }
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            if (isFinishing) return@launch
            if (content == null) dropError() else openDrop(content)
            finish()
        }
    }
}

@WorkerThread
internal fun Context.readMagicPortal(source: Intent): DroppedContent? {
    val multiple = when (source.action) {
        Intent.ACTION_SEND -> false
        Intent.ACTION_SEND_MULTIPLE -> true
        else -> return null
    }
    val mime = source.type?.substringBefore(';')?.trim()?.lowercase() ?: return null
    val description = ClipDescription(null, arrayOf(mime))
    if (mime != "*/*" && mime != "application/*" && mime != "text/*" && !description.acceptsDrop()) {
        return null
    }

    // 系统可能将 EXTRA_STREAM 同时复制到 ClipData，两份不能重复追加。
    val maxItems = if (multiple) AiAssistantViewModel.MAX_ATTACHED_IMAGES else 1
    val clip = source.clipData
    val streams: List<*> = when {
        source.hasExtra(Intent.EXTRA_STREAM) -> if (multiple) {
            IntentCompat.getParcelableArrayListExtra(source, Intent.EXTRA_STREAM, Uri::class.java) ?: return null
        } else {
            listOf(IntentCompat.getParcelableExtra(source, Intent.EXTRA_STREAM, Uri::class.java) ?: return null)
        }
        clip != null -> {
            if (clip.itemCount !in 1..maxItems) return null
            (0 until clip.itemCount).mapNotNull { index ->
                val item = clip.getItemAt(index)
                if (item.intent != null || (multiple && item.uri == null)) return null
                item.uri
            }
        }
        else -> emptyList<Uri>()
    }
    if (streams.size > maxItems || (multiple && streams.isEmpty())) return null
    val text = source.getCharSequenceExtra(Intent.EXTRA_TEXT)
        ?: clip?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.text
    if (streams.isEmpty()) {
        if (text == null || (mime != "*/*" && !mime.startsWith("text/"))) return null
        return readDrop(ClipData.newPlainText(null, text))
    }
    // Android 13 及以下的 Parcelable 列表可能含有非 Uri 元素，逐项验证后再访问提供方。
    val uris = streams.map { (it as? Uri)?.takeIf(::isExternalContentUri) ?: return null }
    val data = ClipData(description, ClipData.Item(text, null, uris.first()))
    for (index in 1 until uris.size) data.addItem(ClipData.Item(uris[index]))
    val result = readDrop(data)
    if (multiple && result !is DroppedContent.Draft) return null
    return result
}
