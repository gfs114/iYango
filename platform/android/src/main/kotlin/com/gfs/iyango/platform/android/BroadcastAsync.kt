package com.gfs.iyango.platform.android

import android.content.BroadcastReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** 广播统一使用共享调度器，单次工作 8 秒硬预算。 */
internal object BroadcastTaskRunner {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

/**
 * 在系统广播时限内完成异步工作，并保证释放 PendingResult。
 *
 * 真实分发时 `goAsync()` 返回非空，工作异步执行；直接调用（测试或进程内派发）没有
 * PendingResult 也没有时限压力，改为内联执行以保持同步语义。
 *
 * [timeoutMillis] 默认 8 秒；后台广播（goAsync 在后台允许约 60 秒）可按需放宽，
 * 例如教务查分需要重登 + 抓取，8 秒必然截断。
 */
internal fun BroadcastReceiver.goAsyncWithTimeout(
    timeoutMillis: Long = BROADCAST_TIMEOUT_MILLIS,
    block: suspend () -> Unit,
) {
    val pending = goAsync()
    if (pending == null) {
        runCatching { runBlocking { withTimeout(timeoutMillis) { block() } } }
        return
    }
    BroadcastTaskRunner.scope.launch {
        try {
            withTimeout(timeoutMillis) { block() }
        } catch (_: Exception) {
            // 超时或单项失败不崩溃进程；保留下一次系统调度或上一次成功 UI。
        } finally {
            pending.finish()
        }
    }
}

private const val BROADCAST_TIMEOUT_MILLIS = 8_000L
