package com.gfs.iyango.platform.android

import android.app.WallpaperColors
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 桌面 / 锁屏级系统动态课表壁纸（`WallpaperService`）。
 *
 * - 仅在壁纸可见期间按分钟刷新实时课表、进度与考试倒计时，隐藏/息屏立即停止所有定时与协程；
 * - 顶部留白避让系统锁屏时钟，主屏左右滑动提供柔和背景光晕视差；
 * - 覆写 `onComputeColors` 返回与主题强调色匹配的 [WallpaperColors]，联动 Android 12+ Material You。
 */
class CampusLiveWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = CampusWallpaperEngine()

    private inner class CampusWallpaperEngine : Engine() {

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val mainHandler = Handler(Looper.getMainLooper())
        private var loadJob: Job? = null
        private var visible: Boolean = false
        private var xOffset: Float = 0.5f
        private var snapshot: AmbientCampusSnapshot? = null

        private val density = resources.displayMetrics.density
        private fun dp(value: Float): Float = value * density

        private val minuteTick = object : Runnable {
            override fun run() {
                if (!visible) return
                refreshAndDraw()
                scheduleNextMinuteTick()
            }
        }

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
        }
        private val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 226, 232, 240)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 226, 232, 240)
        }
        private val rowTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(240, 248, 250, 252)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val rowMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 203, 213, 225)
        }
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 255, 255, 255)
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                refreshAndDraw()
                scheduleNextMinuteTick()
            } else {
                mainHandler.removeCallbacks(minuteTick)
                loadJob?.cancel()
                loadJob = null
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            drawCurrentFrame()
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int,
        ) {
            super.onOffsetsChanged(xOffset, yOffset, xOffsetStep, yOffsetStep, xPixelOffset, yPixelOffset)
            if (kotlin.math.abs(this.xOffset - xOffset) >= 0.015f) {
                this.xOffset = xOffset.coerceIn(0f, 1f)
                if (visible) drawCurrentFrame()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            mainHandler.removeCallbacksAndMessages(null)
            loadJob?.cancel()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible = false
            mainHandler.removeCallbacksAndMessages(null)
            loadJob?.cancel()
            scope.cancel()
            super.onDestroy()
        }

        override fun onComputeColors(): WallpaperColors? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
            val accent = snapshot?.accentColorInt ?: 0xFF4279FC.toInt()
            val primary = Color.valueOf(0xFF0D1426.toInt())
            val secondary = Color.valueOf(accent)
            val tertiary = Color.valueOf(0xFF1E293B.toInt())
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                WallpaperColors(primary, secondary, tertiary, WallpaperColors.HINT_SUPPORTS_DARK_THEME)
            } else {
                WallpaperColors(primary, secondary, tertiary)
            }
        }

        private fun refreshAndDraw() {
            loadJob?.cancel()
            loadJob = scope.launch {
                val loaded = runCatching {
                    AmbientCampusSnapshotLoader.load(applicationContext)
                }.getOrNull() ?: return@launch
                withContext(Dispatchers.Main) {
                    val accentChanged = snapshot?.accentColorInt != loaded.accentColorInt
                    snapshot = loaded
                    if (accentChanged && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        runCatching { notifyColorsChanged() }
                    }
                    if (visible) drawCurrentFrame()
                }
            }
        }

        private fun scheduleNextMinuteTick() {
            mainHandler.removeCallbacks(minuteTick)
            val nowMs = System.currentTimeMillis()
            val delayMs = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1_000L)
            mainHandler.postDelayed(minuteTick, delayMs)
        }

        private fun drawCurrentFrame() {
            val holder = surfaceHolder ?: return
            var canvas: Canvas? = null
            try {
                canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    holder.lockHardwareCanvas()
                } else {
                    holder.lockCanvas()
                }
                if (canvas != null) {
                    renderCanvas(canvas)
                }
            } catch (_: Throwable) {
                // Surface 正在销毁或切换时静默跳过当前帧
            } finally {
                if (canvas != null) {
                    runCatching { holder.unlockCanvasAndPost(canvas) }
                }
            }
        }

        private fun renderCanvas(canvas: Canvas) {
            val w = canvas.width.toFloat()
            val h = canvas.height.toFloat()
            if (w <= 0f || h <= 0f) return

            val snap = snapshot
            val accent = snap?.accentColorInt ?: 0xFF4279FC.toInt()
            val isNight = (snap?.hourOfDay ?: 12) >= 20 || (snap?.hourOfDay ?: 12) < 6

            // 昼夜渐变基底
            val topBg = if (isNight) Color.parseColor("#070B14") else blendColors(Color.parseColor("#0F172A"), accent, 0.22f)
            val bottomBg = if (isNight) Color.parseColor("#0F172A") else Color.parseColor("#111827")
            bgPaint.shader = LinearGradient(0f, 0f, 0f, h, topBg, bottomBg, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, bgPaint)

            // 随主屏翻页微视差漂移的柔和强调光晕
            val glowCenterX = w * (0.25f + 0.50f * xOffset)
            val glowCenterY = h * 0.28f
            val glowRadius = (minOf(w, h) * 0.85f).coerceAtLeast(120f)
            glowPaint.shader = RadialGradient(
                glowCenterX,
                glowCenterY,
                glowRadius,
                intArrayOf(
                    withAlpha(accent, if (isNight) 96 else 132),
                    withAlpha(accent, 22),
                    Color.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, h, glowPaint)

            if (snap == null) return

            // 顶部留白避让系统锁屏时钟（约 34% 屏幕高度起步）
            val pad = dp(24f)
            val contentWidth = (w - pad * 2).coerceAtMost(dp(420f))
            val left = (w - contentWidth) / 2f
            val right = left + contentWidth
            var y = (h * 0.34f).coerceAtLeast(dp(120f))

            // 日期与周次胶囊行
            datePaint.textSize = dp(14f)
            canvas.drawText(snap.dateLine, left + dp(4f), y, datePaint)
            y += dp(16f)

            // 主课程卡片
            cardFillPaint.color = Color.argb(42, 255, 255, 255)
            cardStrokePaint.color = withAlpha(accent, 118)
            badgePaint.color = lighten(accent, 0.38f)
            badgePaint.textSize = dp(13f)
            titlePaint.textSize = dp(21f)
            detailPaint.textSize = dp(14f)
            fillPaint.color = lighten(accent, 0.28f)

            val heroHeight = dp(if (snap.progress != null) 122f else 102f)
            val heroRect = RectF(left, y, right, y + heroHeight)
            canvas.drawRoundRect(heroRect, dp(22f), dp(22f), cardFillPaint)
            canvas.drawRoundRect(heroRect, dp(22f), dp(22f), cardStrokePaint)

            val innerPad = dp(18f)
            var ty = heroRect.top + innerPad + dp(11f)
            if (snap.heroBadge.isNotBlank()) {
                canvas.drawText(snap.heroBadge, heroRect.left + innerPad, ty, badgePaint)
                ty += dp(26f)
            } else {
                ty += dp(6f)
            }
            canvas.drawText(
                ellipsize(snap.heroTitle, titlePaint, heroRect.width() - innerPad * 2),
                heroRect.left + innerPad,
                ty,
                titlePaint,
            )
            if (snap.heroDetail.isNotBlank()) {
                ty += dp(23f)
                canvas.drawText(
                    ellipsize(snap.heroDetail, detailPaint, heroRect.width() - innerPad * 2),
                    heroRect.left + innerPad,
                    ty,
                    detailPaint,
                )
            }
            snap.progress?.let { p ->
                val barTop = heroRect.bottom - dp(16f)
                val barRect = RectF(heroRect.left + innerPad, barTop, heroRect.right - innerPad, barTop + dp(5f))
                canvas.drawRoundRect(barRect, dp(3f), dp(3f), trackPaint)
                val activeRect = RectF(
                    barRect.left,
                    barRect.top,
                    barRect.left + barRect.width() * p.coerceIn(0.05f, 1f),
                    barRect.bottom,
                )
                canvas.drawRoundRect(activeRect, dp(3f), dp(3f), fillPaint)
            }

            y = heroRect.bottom + dp(12f)
            val maxBottom = h - dp(96f)
            rowTitlePaint.textSize = dp(15f)
            rowMetaPaint.textSize = dp(12.5f)
            cardFillPaint.color = Color.argb(30, 255, 255, 255)

            for (item in snap.upcomingCourses.take(3)) {
                if (y + dp(54f) > maxBottom) break
                val rowRect = RectF(left, y, right, y + dp(52f))
                canvas.drawRoundRect(rowRect, dp(16f), dp(16f), cardFillPaint)
                val meta = listOfNotNull(
                    item.timeRange.takeIf { it.isNotBlank() },
                    item.classroom.takeIf { it.isNotBlank() },
                ).joinToString("  ")
                canvas.drawText(
                    ellipsize(item.name, rowTitlePaint, rowRect.width() - dp(32f)),
                    rowRect.left + dp(16f),
                    rowRect.top + dp(22f),
                    rowTitlePaint,
                )
                if (meta.isNotBlank()) {
                    canvas.drawText(
                        ellipsize(meta, rowMetaPaint, rowRect.width() - dp(32f)),
                        rowRect.left + dp(16f),
                        rowRect.top + dp(41f),
                        rowMetaPaint,
                    )
                }
                y = rowRect.bottom + dp(8f)
            }

            if (snap.nextExamTitle.isNotBlank() && y + dp(46f) <= maxBottom) {
                val examRect = RectF(left, y, right, y + dp(44f))
                canvas.drawRoundRect(examRect, dp(16f), dp(16f), cardFillPaint)
                val countWidth = badgePaint.measureText(snap.nextExamCountdown)
                canvas.drawText(
                    ellipsize(snap.nextExamTitle, rowTitlePaint, examRect.width() - countWidth - dp(44f)),
                    examRect.left + dp(16f),
                    examRect.centerY() + dp(5f),
                    rowTitlePaint,
                )
                canvas.drawText(
                    snap.nextExamCountdown,
                    examRect.right - dp(16f) - countWidth,
                    examRect.centerY() + dp(5f),
                    badgePaint,
                )
            }
        }

        private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
            if (maxWidth <= 0f || paint.measureText(text) <= maxWidth) return text
            var end = text.length
            while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
                end--
            }
            return text.substring(0, end) + "…"
        }

        private fun withAlpha(color: Int, alpha: Int): Int =
            Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

        private fun blendColors(base: Int, tint: Int, ratio: Float): Int {
            val r = ratio.coerceIn(0f, 1f)
            return Color.rgb(
                (Color.red(base) * (1f - r) + Color.red(tint) * r).toInt().coerceIn(0, 255),
                (Color.green(base) * (1f - r) + Color.green(tint) * r).toInt().coerceIn(0, 255),
                (Color.blue(base) * (1f - r) + Color.blue(tint) * r).toInt().coerceIn(0, 255),
            )
        }

        private fun lighten(color: Int, ratio: Float): Int = blendColors(color, Color.WHITE, ratio)
    }
}
