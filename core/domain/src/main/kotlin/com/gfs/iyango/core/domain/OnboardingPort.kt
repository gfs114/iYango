package com.gfs.iyango.core.domain

import kotlinx.coroutines.flow.StateFlow

/** 新用户首次引导启动判定结果。 */
enum class OnboardingCheckOutcome {
    /** 全新安装且无外部直达意图：自动展示全屏一镜到底新用户引导。 */
    SHOW_ONBOARDING,

    /** 存量老用户或覆盖升级：静默标记已完成，避免与更新说明页冲突。 */
    EXISTING_USER_SKIP,

    /** 首次打开携带外部深链/分享/NFC 意图：本次让步直达目标页，不永久跳过。 */
    DEFER_FOR_EXTERNAL_TARGET,

    /** 已完成过新用户引导：直接进入主界面。 */
    ALREADY_COMPLETED,
}

/**
 * 纯 JVM 新用户引导判定器。
 *
 * 须在 `WhatsNewPort.evaluateSyncOnLaunch` 之前调用，以便准确读取全新安装时
 * 尚未写入过的 `whats_new` 历史版本标记。
 */
object OnboardingEvaluator {

    fun evaluate(
        completed: Boolean,
        hasWhatsNewHistory: Boolean,
        isOverwriteInstall: Boolean,
        hasExternalLaunchTarget: Boolean,
        deferredFreshInstall: Boolean = false,
    ): OnboardingCheckOutcome = when {
        completed -> OnboardingCheckOutcome.ALREADY_COMPLETED
        deferredFreshInstall -> if (hasExternalLaunchTarget) {
            OnboardingCheckOutcome.DEFER_FOR_EXTERNAL_TARGET
        } else {
            OnboardingCheckOutcome.SHOW_ONBOARDING
        }
        hasWhatsNewHistory || isOverwriteInstall -> OnboardingCheckOutcome.EXISTING_USER_SKIP
        hasExternalLaunchTarget -> OnboardingCheckOutcome.DEFER_FOR_EXTERNAL_TARGET
        else -> OnboardingCheckOutcome.SHOW_ONBOARDING
    }
}

/**
 * 新用户一镜到底功能引导状态端口。
 */
interface OnboardingPort {
    /** 是否应在主界面顶层展示新用户引导覆盖层。 */
    val pendingOnboarding: StateFlow<Boolean>

    /**
     * 冷启动同步路径判定（仅读本地 SharedPreferences 与 PackageInfo，零网络延迟）。
     *
     * @param hasExternalLaunchTarget 启动 Intent 是否已解析到明确外部深链/分享/NFC 目标。
     * @return 是否触发自动展示。
     */
    suspend fun evaluateSyncOnLaunch(hasExternalLaunchTarget: Boolean = false): Boolean

    /** 标记已完成（完成或跳过后永久不再自动弹出；仍可从「关于与反馈」手动重看）。 */
    fun markCompleted()
}
