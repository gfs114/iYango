package com.gfs.iyango.platform.android

import android.content.Context
import android.content.SharedPreferences
import com.gfs.iyango.core.domain.AiMonthlyUsage
import com.gfs.iyango.core.domain.AiTokenUsage
import com.gfs.iyango.core.domain.AiUsageStorePort
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 基于独立 SharedPreferences 的 AI 接口按档案月度用量统计实现。
 */
@Singleton
class AndroidAiUsageStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
) : AiUsageStorePort {

    private val mutex = Mutex()
    private val revision = MutableStateFlow(0L)

    override suspend fun recordUsage(profileId: String, usage: AiTokenUsage) {
        if (profileId.isBlank()) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val ym = YearMonthFormatter.format(LocalDate.now(clock))
                val key = usageKey(profileId, ym)
                val prefs = preferences()
                val cur = decodeUsage(profileId, ym, prefs.getString(key, null))
                val updated = cur.copy(
                    promptTokens = cur.promptTokens + usage.promptTokens.coerceAtLeast(0),
                    completionTokens = cur.completionTokens + usage.completionTokens.coerceAtLeast(0),
                    cacheHitTokens = cur.cacheHitTokens + usage.cacheHitTokens.coerceAtLeast(0),
                    reasoningTokens = cur.reasoningTokens + usage.reasoningTokens.coerceAtLeast(0),
                    searchCalls = cur.searchCalls + usage.searchCalls.coerceAtLeast(0),
                    fetchCalls = cur.fetchCalls + usage.fetchCalls.coerceAtLeast(0),
                )
                prefs.edit().putString(key, encodeUsage(updated)).commit()
                revision.value++
            }
        }
    }

    override fun observeMonthlyUsage(profileId: String, yearMonth: String): Flow<AiMonthlyUsage> =
        revision
            .map { readUsage(profileId, yearMonth) }
            // 读盘 + JSON 解析不得落在主线程，否则订阅瞬间会掉帧。
            .flowOn(Dispatchers.IO)

    override suspend fun getMonthlyUsage(profileId: String, yearMonth: String): AiMonthlyUsage =
        withContext(Dispatchers.IO) {
            mutex.withLock { readUsage(profileId, yearMonth) }
        }

    override suspend fun clearUsage(profileId: String) {
        if (profileId.isBlank()) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val prefs = preferences()
                val prefix = "${profileId}_"
                val editor = prefs.edit()
                prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
                editor.commit()
                revision.value++
            }
        }
    }

    private fun readUsage(profileId: String, yearMonth: String): AiMonthlyUsage {
        if (profileId.isBlank()) return AiMonthlyUsage(profileId = profileId, yearMonth = yearMonth)
        return decodeUsage(profileId, yearMonth, preferences().getString(usageKey(profileId, yearMonth), null))
    }

    private fun preferences(): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private companion object {
        const val PREFS_NAME = "iyango_ai_usage"
        val YearMonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM")

        fun usageKey(profileId: String, yearMonth: String): String = "${profileId}_$yearMonth"

        fun encodeUsage(usage: AiMonthlyUsage): String = JSONObject().apply {
            put("promptTokens", usage.promptTokens)
            put("completionTokens", usage.completionTokens)
            put("cacheHitTokens", usage.cacheHitTokens)
            put("reasoningTokens", usage.reasoningTokens)
            put("searchCalls", usage.searchCalls)
            put("fetchCalls", usage.fetchCalls)
        }.toString()

        fun decodeUsage(profileId: String, yearMonth: String, raw: String?): AiMonthlyUsage {
            if (raw.isNullOrBlank()) return AiMonthlyUsage(profileId = profileId, yearMonth = yearMonth)
            return runCatching {
                val obj = JSONObject(raw)
                AiMonthlyUsage(
                    profileId = profileId,
                    yearMonth = yearMonth,
                    promptTokens = obj.optLong("promptTokens", 0L),
                    completionTokens = obj.optLong("completionTokens", 0L),
                    cacheHitTokens = obj.optLong("cacheHitTokens", 0L),
                    reasoningTokens = obj.optLong("reasoningTokens", 0L),
                    searchCalls = obj.optInt("searchCalls", 0),
                    fetchCalls = obj.optInt("fetchCalls", 0),
                )
            }.getOrDefault(AiMonthlyUsage(profileId = profileId, yearMonth = yearMonth))
        }
    }
}
