package com.gfs.iyango.core.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** DeepSeek 账户余额查询结果。 */
data class AiBalanceInfo(
    val isAvailable: Boolean = false,
    val currency: String = "CNY",
    val totalBalance: String = "0.00",
    val grantedBalance: String = "0.00",
    val toppedUpBalance: String = "0.00",
)

/** 按档案与年月累计的 Token 与工具调用统计。 */
data class AiMonthlyUsage(
    val profileId: String = "",
    val yearMonth: String = "",
    val promptTokens: Long = 0L,
    val completionTokens: Long = 0L,
    val cacheHitTokens: Long = 0L,
    val reasoningTokens: Long = 0L,
    val searchCalls: Int = 0,
    val fetchCalls: Int = 0,
) {
    val cacheHitRatePercent: Int
        get() = if (promptTokens <= 0L) 0 else ((cacheHitTokens * 100L) / promptTokens).toInt().coerceIn(0, 100)
}

/** DeepSeek 扩展平台接口（余额查询与 Files 上传）。 */
interface AiExtendedApiPort {
    suspend fun fetchDeepSeekBalance(apiKey: String): Result<AiBalanceInfo>

    suspend fun uploadDeepSeekFile(
        apiKey: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        purpose: String,
        expiresSeconds: Int = 3600,
    ): Result<String>
}

object NoopAiExtendedApiPort : AiExtendedApiPort {
    override suspend fun fetchDeepSeekBalance(apiKey: String): Result<AiBalanceInfo> =
        Result.failure(UnsupportedOperationException("余额查询不可用"))

    override suspend fun uploadDeepSeekFile(
        apiKey: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        purpose: String,
        expiresSeconds: Int,
    ): Result<String> = Result.failure(UnsupportedOperationException("文件上传不可用"))
}

/** 按档案与月份统计 Token 及联网次数端口。 */
interface AiUsageStorePort {
    suspend fun recordUsage(profileId: String, usage: AiTokenUsage)
    fun observeMonthlyUsage(profileId: String, yearMonth: String): Flow<AiMonthlyUsage>
    suspend fun getMonthlyUsage(profileId: String, yearMonth: String): AiMonthlyUsage
    suspend fun clearUsage(profileId: String)
}

object NoopAiUsageStorePort : AiUsageStorePort {
    override suspend fun recordUsage(profileId: String, usage: AiTokenUsage) = Unit
    override fun observeMonthlyUsage(profileId: String, yearMonth: String): Flow<AiMonthlyUsage> =
        flowOf(AiMonthlyUsage(profileId = profileId, yearMonth = yearMonth))
    override suspend fun getMonthlyUsage(profileId: String, yearMonth: String): AiMonthlyUsage =
        AiMonthlyUsage(profileId = profileId, yearMonth = yearMonth)
    override suspend fun clearUsage(profileId: String) = Unit
}
