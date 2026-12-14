package com.gfs.iyango.feature.main.privacy

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

/**
 * 窗口防截屏（`FLAG_SECURE`）引用计数器（纯 Kotlin，便于 JVM 单测）。
 *
 * 同一 Activity 内可能存在嵌套页面或弹窗同时声明防窥：
 * 仅在计数 `0 → 1` 时挂载标志，仅在计数 `1 → 0` 时清除，防止内层退出误清除外层保护。
 */
internal class WindowSecureRefCounter<K : Any> {
    private val counts = WeakHashMap<K, Int>()

    /** @return `true` 表示需要首次挂载 FLAG_SECURE。 */
    fun acquire(key: K): Boolean {
        val next = (counts[key] ?: 0) + 1
        counts[key] = next
        return next == 1
    }

    /** @return `true` 表示计数归零，需要清除 FLAG_SECURE。 */
    fun release(key: K): Boolean {
        val current = counts[key] ?: return false
        val next = (current - 1).coerceAtLeast(0)
        if (next == 0) {
            counts.remove(key)
            return true
        }
        counts[key] = next
        return false
    }
}

private val activitySecureCounter = WindowSecureRefCounter<Activity>()

/**
 * 动态控制当前宿主窗口的 `WindowManager.LayoutParams.FLAG_SECURE`：
 * - 开启时系统合成层自动拦截截屏/录屏并在近期任务中隐藏内容；
 * - [enabled] 变为 `false` 或组件离开组合树时自动释放。
 */
@Composable
fun SecureWindowEffect(enabled: Boolean) {
    val context = LocalContext.current
    val activity = context.findActivityOrNull()
    DisposableEffect(activity, enabled) {
        if (activity != null && enabled) {
            if (activitySecureCounter.acquire(activity)) {
                activity.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            onDispose {
                if (activitySecureCounter.release(activity)) {
                    activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        } else {
            onDispose {}
        }
    }
}

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}
