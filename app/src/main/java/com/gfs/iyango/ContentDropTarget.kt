package com.gfs.iyango

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.DragEvent
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.MainThread
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.gfs.iyango.core.domain.runSuspendCatching
import com.gfs.iyango.feature.main.ai.AiAssistantViewModel
import com.gfs.iyango.feature.main.importexport.ImportExportViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

// 位于 Compose 内容上方，仅参与系统拖放；普通触摸和无障碍焦点仍交给下层页面。
internal fun ComponentActivity.installContentDropTarget(currentRoute: String? = null) {
    val target = View(this).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    val highlight = GradientDrawable().apply {
        val width = (2 * resources.displayMetrics.density).toInt().coerceAtLeast(1)
        setStroke(width, getColor(R.color.widget_accent))
    }
    var reading = false
    target.setOnDragListener { view, event ->
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> return@setOnDragListener !reading &&
                event.localState == null && event.clipDescription?.acceptsDrop() == true
            DragEvent.ACTION_DRAG_ENTERED -> view.background = highlight
            DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> view.background = null
            DragEvent.ACTION_DROP -> {
                view.background = null
                val clip = event.clipData ?: return@setOnDragListener false
                if (reading || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    return@setOnDragListener false
                }
                val grant = try {
                    requestDragAndDropPermissions(event)
                } catch (_: SecurityException) {
                    dropError()
                    return@setOnDragListener false
                }
                reading = true
                lifecycleScope.launch {
                    val result = try {
                        withContext(Dispatchers.IO) { runSuspendCatching { readDrop(clip) }.getOrNull() }
                    } finally {
                        reading = false
                        grant?.release()
                    }
                    if (isFinishing || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@launch
                    when {
                        result == null -> dropError()
                        result.route == currentRoute -> applyDrop(result)
                        else -> openDrop(result)
                    }
                }
            }
        }
        true
    }
    addContentView(target, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
}

// 大图和课表不进 Intent。仅让本次打开的 Activity 取走，避免后台的同名页面抢先消费。
@MainThread
internal object DropHandoff {
    private const val EXTRA_ID = "com.gfs.iyango.extra.DROP_ID"
    private val pending = mutableMapOf<String, DroppedContent>()

    fun attach(intent: Intent, content: DroppedContent) {
        val id = UUID.randomUUID().toString()
        pending[id] = content
        intent.putExtra(EXTRA_ID, id)
        Handler(Looper.getMainLooper()).postDelayed({ pending.remove(id) }, 30_000L)
    }

    fun consume(intent: Intent, route: String): DroppedContent? {
        val id = intent.getStringExtra(EXTRA_ID) ?: return null
        intent.removeExtra(EXTRA_ID)
        return pending.remove(id)?.takeIf { it.route == route }
    }
}

internal fun ComponentActivity.openDrop(content: DroppedContent) {
    val target = SecondaryPageLauncher.createIntent(this, content.route) ?: return
    DropHandoff.attach(target, content)
    startActivity(target)
}

internal fun ComponentActivity.consumePendingDrop(route: String) {
    DropHandoff.consume(intent, route)?.let { applyDrop(it) }
}

private fun ComponentActivity.applyDrop(content: DroppedContent) {
    val models = ViewModelProvider(this)
    when (content) {
        is DroppedContent.Draft -> models[AiAssistantViewModel::class.java].appendDrop(content.payload)
        is DroppedContent.Schedule -> {
            val model = models[ImportExportViewModel::class.java]
            if (model.busy.value || model.preview.value != null) {
                Toast.makeText(this, "请先完成当前导入", Toast.LENGTH_SHORT).show()
            } else {
                model.handleExternalPayload(content.payload)
            }
        }
    }
}

internal fun Context.dropError() {
    Toast.makeText(this, "无法读取拖入的内容", Toast.LENGTH_SHORT).show()
}
