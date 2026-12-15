package com.gfs.iyango.core.designsystem.liquidglass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gfs.iyango.core.designsystem.motion.LocalMotionEnabled
import com.kyant.backdrop.highlight.HighlightStyle
import kotlin.math.abs
import kotlin.math.hypot

/** 液态玻璃默认边缘高光角度（度），与 `HighlightStyle.Default` 保持一致。 */
const val DEFAULT_GLASS_HIGHLIGHT_ANGLE: Float = 45f

/**
 * 液态玻璃高光角度提供器：通过 lambda 在 `drawBackdrop(highlight = { ... })` 绘制阶段读取，
 * 设备倾斜时仅刷新 GPU RuntimeShader uniform，不触发 Compose 重组。
 */
val LocalGlassHighlightAngle = staticCompositionLocalOf<() -> Float> {
    { DEFAULT_GLASS_HIGHLIGHT_ANGLE }
}

/** 根据当前高光角度构造 `HighlightStyle`；静止处于默认角时复用单例避免分配。 */
fun directionalHighlightStyle(angle: Float): HighlightStyle =
    if (abs(angle - DEFAULT_GLASS_HIGHLIGHT_ANGLE) < 0.05f) {
        HighlightStyle.Default
    } else {
        HighlightStyle.Default(angle = angle)
    }

/**
 * 将设备重力/加速度分量 `(ax, ay)` 映射为平滑的液态玻璃高光角（度，范围 `[0, 360)`）。
 *
 * - 竖屏自然握持姿态（`ax ≈ 0, ay ≈ 6.5`）或平放静止时温和回落 `45°` 基准角；
 * - 左右翻滚（`ax`）与前后俯仰（`ay`）分别提供 ±75° / ±35° 连续方向偏移；
 * - 内置最短角路径低通平滑与死区防抖，抑制静止时的微幅抖动。
 */
fun computeGlassHighlightAngle(
    ax: Float,
    ay: Float,
    currentAngle: Float,
    smoothing: Float = 0.18f,
    deadbandDeg: Float = 0.8f,
): Float {
    val normX = (-ax / 9.81f).coerceIn(-1f, 1f)
    val normY = ((ay - 6.5f) / 9.81f).coerceIn(-1f, 1f)
    val flatOrNeutral = hypot(ax, ay) < 0.8f || hypot(normX, normY) < 0.08f
    val targetAngle = if (flatOrNeutral) {
        DEFAULT_GLASS_HIGHLIGHT_ANGLE
    } else {
        normalizeHighlightAngle(DEFAULT_GLASS_HIGHLIGHT_ANGLE + normX * 75f + normY * 35f)
    }
    val delta = shortestHighlightAngleDelta(currentAngle, targetAngle)
    if (abs(delta) < deadbandDeg) return normalizeHighlightAngle(currentAngle)
    return normalizeHighlightAngle(currentAngle + delta * smoothing.coerceIn(0.05f, 1f))
}

internal fun normalizeHighlightAngle(angle: Float): Float {
    val mod = angle % 360f
    return if (mod < 0f) mod + 360f else mod
}

internal fun shortestHighlightAngleDelta(fromDeg: Float, toDeg: Float): Float {
    var diff = (toDeg - fromDeg) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return diff
}

/**
 * 订阅设备重力传感器（缺省回退加速度传感器）输出液态玻璃高光角度提供器。
 *
 * - 仅在 `enabled && LocalMotionEnabled.current` 且宿主处于 `ON_RESUME` 时注册监听器；
 * - 切后台、锁屏、页面销毁或关闭开关时立即注销传感器，零后台耗电。
 */
@Composable
fun rememberGlassHighlightAngleProvider(enabled: Boolean): () -> Float {
    val motionEnabled = LocalMotionEnabled.current
    val active = enabled && motionEnabled
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val angleState = remember { mutableFloatStateOf(DEFAULT_GLASS_HIGHLIGHT_ANGLE) }

    DisposableEffect(active, context, lifecycleOwner) {
        if (!active) {
            angleState.floatValue = DEFAULT_GLASS_HIGHLIGHT_ANGLE
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || sensor == null) {
            angleState.floatValue = DEFAULT_GLASS_HIGHLIGHT_ANGLE
            return@DisposableEffect onDispose {}
        }

        var registered = false
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val values = event.values
                if (values.size < 2) return
                val next = computeGlassHighlightAngle(
                    ax = values[0],
                    ay = values[1],
                    currentAngle = angleState.floatValue,
                )
                if (abs(next - angleState.floatValue) >= 0.05f) {
                    angleState.floatValue = next
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            if (!registered) {
                registered = runCatching {
                    sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                }.getOrDefault(false)
            }
        }

        fun unregister() {
            if (registered) {
                runCatching { sensorManager.unregisterListener(listener) }
                registered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return remember(active) {
        if (active) {
            { angleState.floatValue }
        } else {
            { DEFAULT_GLASS_HIGHLIGHT_ANGLE }
        }
    }
}
