package com.gfs.iyango.core.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 原生生物识别隐私锁的分组作用域。 */
enum class PrivacyLockScope {
    /** 成绩列表与学分进度。 */
    GRADES,

    /** 教务账号、AI 服务商配置与 WebDAV 凭据。 */
    CREDENTIALS,
}

/** 当前设备系统原生生物识别 / 锁屏验证可用性。 */
enum class BiometricAvailability {
    AVAILABLE,
    NOT_ENROLLED,
    UNAVAILABLE,
}

/** 系统原生 BiometricPrompt 认证结果。 */
sealed interface BiometricAuthResult {
    data object Succeeded : BiometricAuthResult
    data object Cancelled : BiometricAuthResult
    data class Failed(val message: String) : BiometricAuthResult
}

/** 进程级隐私解锁会话端口（支持退后台超时自动重锁）。 */
interface PrivacyLockSessionPort {
    val unlockedScopes: StateFlow<Set<PrivacyLockScope>>
    fun isUnlocked(scope: PrivacyLockScope): Boolean
    fun markUnlocked(scope: PrivacyLockScope)
    fun lockScope(scope: PrivacyLockScope)
    fun lockAll()
    fun onAppBackgrounded(nowMillis: Long)
    fun onAppForegrounded(nowMillis: Long)
}

/** 系统原生生物识别 / 设备锁屏认证端口。 */
interface BiometricPromptPort {
    fun availability(): BiometricAvailability
    suspend fun authenticate(
        title: String,
        subtitle: String = "",
    ): BiometricAuthResult
}

/**
 * 纯领域进程内解锁会话状态机：
 * - 退后台超过 [graceDurationMillis]（默认 30 秒，使用单调时钟）回前台时自动清空全部已解锁作用域；
 * - 短时切走或屏幕旋转不误清解锁态；
 * - 系统时钟倒退（`now < backgroundedAt`）视为异常，保守重锁。
 */
class DefaultPrivacyLockSession(
    private val graceDurationMillis: Long = DEFAULT_GRACE_DURATION_MS,
) : PrivacyLockSessionPort {

    private val _unlockedScopes = MutableStateFlow<Set<PrivacyLockScope>>(emptySet())
    override val unlockedScopes: StateFlow<Set<PrivacyLockScope>> = _unlockedScopes.asStateFlow()

    @Volatile
    private var backgroundedAtMillis: Long? = null

    override fun isUnlocked(scope: PrivacyLockScope): Boolean = scope in _unlockedScopes.value

    override fun markUnlocked(scope: PrivacyLockScope) {
        _unlockedScopes.update { it + scope }
    }

    override fun lockScope(scope: PrivacyLockScope) {
        _unlockedScopes.update { it - scope }
    }

    override fun lockAll() {
        _unlockedScopes.value = emptySet()
    }

    override fun onAppBackgrounded(nowMillis: Long) {
        backgroundedAtMillis = nowMillis
    }

    override fun onAppForegrounded(nowMillis: Long) {
        val leftAt = backgroundedAtMillis ?: return
        backgroundedAtMillis = null
        val elapsed = nowMillis - leftAt
        if (elapsed < 0L || elapsed >= graceDurationMillis) {
            lockAll()
        }
    }

    companion object {
        const val DEFAULT_GRACE_DURATION_MS: Long = 30_000L
    }
}
