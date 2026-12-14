package com.gfs.iyango.data.network

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Response

/**
 * 全应用共享的底层 OkHttp 实例。通过 [OkHttpClient.newBuilder] 派生配置时，
 * 连接池、分发器、Cookie/缓存等底层资源仍复用，避免每个功能各建一套线程与连接。
 *
 * 注意：这里刻意不设 `callTimeout`。OkHttp 的 `callTimeout` 限制的是「整通请求总时长」，
 * 不会因为持续有数据回传而重置；大文件下载、长时间 SSE 流式输出都会被它强行掐断。
 * 需要总时长上限的短请求请在各自客户端显式设置。
 */
internal object SharedOkHttpClient {
    val base: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
}

internal fun sharedOkHttpClientBuilder(): OkHttpClient.Builder = SharedOkHttpClient.base.newBuilder()

/**
 * 在 IO 线程执行请求和读取响应体。取消回调在开始阻塞读取前注册，整个读取期间都可断开连接。
 */
internal suspend fun <T> Call.readBodyCancellable(block: (Response) -> T): T =
    withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { cancel() }
            continuation.resumeWith(runCatching { execute().use(block) })
        }
    }
