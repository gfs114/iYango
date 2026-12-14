package com.gfs.iyango.core.domain

import kotlinx.coroutines.CancellationException

/** 与 runCatching 类似，但协程取消始终向外传播，不能被误记为普通业务失败。 */
inline fun <T> runSuspendCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Throwable) {
    Result.failure(error)
}
