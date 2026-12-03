package com.gfs.iyango.core.designsystem.motion

import android.annotation.SuppressLint
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * 语义化触感反馈（P0-2.1）。
 *
 * 组件与业务侧只声明意图（开关翻转/刻度步进/成功确认…），
 * 由本封装按 API 等级映射到具体 [HapticFeedbackConstants]，
 * 低版本自动降级，未匹配能力的调用静默跳过。
 */
enum class AppHaptic {
    /** 通用轻按/切换反馈。 */
    TOGGLE,

    /** 开关打开方向（语义向上的翻转）。 */
    TOGGLE_ON,

    /** 开关关闭方向（语义向下的翻转）。 */
    TOGGLE_OFF,

    /** 滑杆/分段刻度步进（高频轻触感）。 */
    SEGMENT_TICK,

    /** 拖拽起手。 */
    DRAG_START,

    /** 拖拽落位/重排完成。 */
    DROP,

    /** 关键操作成功确认。 */
    CONFIRM,

    /** 关键操作失败/拒绝。 */
    REJECT,
}

/**
 * 纯函数 API 分级映射（便于单测覆盖全 SDK 档位）。
 *
 * - API 34+ (Android 14+)：优先使用原生 `TOGGLE_ON` / `TOGGLE_OFF` / `SEGMENT_FREQUENT_TICK`；
 * - API 30+ (Android 11+)：使用 `GESTURE_START` / `GESTURE_END` / `CONFIRM` / `REJECT`；
 * - API 26–29 (Android 8–10)：安全降级到 `KEYBOARD_TAP` / `CLOCK_TICK` / `LONG_PRESS`。
 */
@SuppressLint("InlinedApi")
internal fun resolveHapticConstant(haptic: AppHaptic, sdkInt: Int): Int? = when (haptic) {
    AppHaptic.TOGGLE ->
        HapticFeedbackConstants.KEYBOARD_TAP

    AppHaptic.TOGGLE_ON -> when {
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackConstants.TOGGLE_ON
        sdkInt >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
        else -> HapticFeedbackConstants.KEYBOARD_TAP
    }

    AppHaptic.TOGGLE_OFF -> when {
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackConstants.TOGGLE_OFF
        else -> HapticFeedbackConstants.CLOCK_TICK
    }

    AppHaptic.SEGMENT_TICK -> when {
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        else -> HapticFeedbackConstants.CLOCK_TICK
    }

    AppHaptic.DRAG_START -> when {
        sdkInt >= Build.VERSION_CODES.R -> HapticFeedbackConstants.GESTURE_START
        else -> HapticFeedbackConstants.KEYBOARD_TAP
    }

    AppHaptic.DROP -> when {
        sdkInt >= Build.VERSION_CODES.R -> HapticFeedbackConstants.GESTURE_END
        else -> HapticFeedbackConstants.KEYBOARD_TAP
    }

    AppHaptic.CONFIRM -> when {
        sdkInt >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
        else -> HapticFeedbackConstants.KEYBOARD_TAP
    }

    AppHaptic.REJECT -> when {
        sdkInt >= Build.VERSION_CODES.R -> HapticFeedbackConstants.REJECT
        else -> HapticFeedbackConstants.LONG_PRESS
    }
}

/**
 * 触感执行器：持宿主 [View]，按语义与 SDK 分级挑选常量。
 *
 * 零权限、无震感设置轮询：全部走 View 级 HapticFeedback，
 * 系统触感总开关（或勿扰模式下禁震）由框架层统一裁决。
 */
class AppHaptics(
    private val view: View,
    var muted: Boolean = false,
) {

    /** 执行一次语义触感；静音或设备能力不足时静默跳过。 */
    fun perform(haptic: AppHaptic) {
        if (muted) return
        val constant = resolveHapticConstant(haptic, Build.VERSION.SDK_INT) ?: return
        view.performHapticFeedback(constant)
    }
}

/** 组合内获取触感执行器；宿主 [View] 变化时自动重建。 */
@Composable
fun rememberAppHaptics(): AppHaptics {
    val view = LocalView.current
    return remember(view) { AppHaptics(view) }
}
