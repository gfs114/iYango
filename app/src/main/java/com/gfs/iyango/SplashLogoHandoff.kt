package com.gfs.iyango

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Rect
import androidx.core.splashscreen.SplashScreenViewProvider
import kotlin.math.max
import kotlin.math.min

/**
 * 启动屏 → 全屏更新页的一镜到底图标交接控制器（借鉴 sameerasw/essentials + BiliPai 国产 ROM 尺寸防御）。
 *
 * 工作流：
 * 1. 更新页首帧通过 [onTargetIconBoundsChanged] 上报顶部 App 图标的窗口坐标 [targetIconBounds]；
 * 2. 启动屏退场时在 Android 12+ 且尺寸合法条件下，将背景前 45% 快速淡出、同时让系统 `iconView`
 *    沿缓出贝塞尔曲线平移并缩放到目标图标中心；
 * 3. 最后 15%（`t ∈ [0.85, 1.0]`）系统图标与 Compose 图标交叉淡入淡出，消除不同 ROM 遮罩与 1px 误差；
 * 4. 任何低版本、ROM 异常尺寸或坐标未就绪场景直接返回 `false`，交由调用方无缝回退常规淡出。
 */
internal class SplashLogoHandoff {

    @Volatile
    var targetIconBounds: Rect? = null

    /** 更新页顶部 Compose 图标透明度（飞行期间置 0，末尾 15% 交叉淡入至 1）。 */
    val targetIconAlpha = mutableFloatStateOf(1f)

    /** 更新页文案/卡片区入场进度（0→1，驱动纯 graphicsLayer 位移与透明度，不触发重组）。 */
    val contentProgress = mutableFloatStateOf(1f)

    fun resetImmediate() {
        targetIconAlpha.floatValue = 1f
        contentProgress.floatValue = 1f
    }

    fun animate(
        provider: SplashScreenViewProvider,
        density: Float,
        durationMs: Long = DEFAULT_DURATION_MS,
        onComplete: () -> Unit,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val initialTarget = targetIconBounds?.takeIf { !it.isEmpty } ?: return false
        val iconView = runCatching { provider.iconView }.getOrNull() ?: return false
        if (!isValidSystemIconMetrics(iconView.width, iconView.height, density)) return false

        val splashView = provider.view
        val iconLocation = IntArray(2)
        iconView.getLocationInWindow(iconLocation)
        val iconCenterX = iconLocation[0] + iconView.width / 2f
        val iconCenterY = iconLocation[1] + iconView.height / 2f
        val iconBaseSize = min(iconView.width, iconView.height).toFloat()
        if (iconBaseSize <= 0f) return false

        val fadingSiblings = if (splashView is ViewGroup) {
            (0 until splashView.childCount)
                .map { splashView.getChildAt(it) }
                .filterNot { it === iconView || (it is ViewGroup && it.containsDescendant(iconView)) }
        } else {
            emptyList()
        }
        val background = splashView.background?.mutate()

        targetIconAlpha.floatValue = 0f
        contentProgress.floatValue = 0f

        val moveCurve = PathInterpolator(0.55f, 0f, 0.15f, 1f)
        val fadeCurve = PathInterpolator(0f, 0f, 0.2f, 1f)
        var finished = false
        fun finishOnce() {
            if (finished) return
            finished = true
            resetImmediate()
            onComplete()
        }

        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            addUpdateListener { animator ->
                val t = animator.animatedFraction
                val target = targetIconBounds?.takeIf { !it.isEmpty } ?: initialTarget
                val targetScale = computeTargetScale(
                    targetMinDimensionPx = target.minDimension,
                    iconBaseSizePx = iconBaseSize,
                )
                val moved = moveCurve.getInterpolation(t)
                iconView.translationX = (target.center.x - iconCenterX) * moved
                iconView.translationY = (target.center.y - iconCenterY) * moved
                val scale = 1f + (targetScale - 1f) * moved
                iconView.scaleX = scale
                iconView.scaleY = scale

                // 前 45% 淡出背景露出底层更新页。
                val backdropAlpha = 1f - fadeCurve.getInterpolation((t / 0.45f).coerceAtMost(1f))
                background?.alpha = (backdropAlpha * 255f).toInt().coerceIn(0, 255)
                fadingSiblings.forEach { it.alpha = backdropAlpha }

                // 中后段驱动更新页内容轻柔上浮显露。
                contentProgress.floatValue = fadeCurve.getInterpolation(((t - 0.18f) / 0.82f).coerceIn(0f, 1f))

                // 末尾 15% 交叉淡化，掩盖国产 ROM 图标遮罩与亚像素差异。
                val handoff = ((t - 0.85f) / 0.15f).coerceIn(0f, 1f)
                iconView.alpha = 1f - handoff
                targetIconAlpha.floatValue = handoff
            }
            addListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = finishOnce()
                    override fun onAnimationCancel(animation: Animator) = finishOnce()
                },
            )
            start()
        }
        return true
    }

    companion object {
        const val DEFAULT_DURATION_MS = 460L

        /**
         * Android 12–17 SplashScreen 对自适应前景图标的内建缩放矫正系数：
         * 结合 Honor ELP-AN00（Android 17）实机 20fps 逐帧校准结果，
         * 将系统 iconView 末帧尺寸与 Compose 72dp 英雄图标对齐到 1:1 像素比例。
         */
        private const val SPLASH_ARTWORK_SCALE_CORRECTION = 0.64f

        /** 校验系统启动图标尺寸合法性（过滤 0 尺寸、异常拉伸或极端缩放的 OEM 视图）。 */
        internal fun isValidSystemIconMetrics(widthPx: Int, heightPx: Int, density: Float): Boolean {
            if (widthPx <= 0 || heightPx <= 0 || density <= 0f) return false
            val minPx = 24f * density
            if (widthPx < minPx || heightPx < minPx) return false
            val ratio = max(widthPx, heightPx).toFloat() / min(widthPx, heightPx).toFloat()
            return ratio <= 1.5f
        }

        internal fun computeTargetScale(targetMinDimensionPx: Float, iconBaseSizePx: Float): Float {
            if (targetMinDimensionPx <= 0f || iconBaseSizePx <= 0f) return 1f
            return (targetMinDimensionPx / iconBaseSizePx * SPLASH_ARTWORK_SCALE_CORRECTION)
                .coerceIn(0.22f, 1.5f)
        }
    }
}

private fun ViewGroup.containsDescendant(target: View): Boolean {
    var parent = target.parent
    while (parent != null) {
        if (parent === this) return true
        parent = parent.parent
    }
    return false
}
