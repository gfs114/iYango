package com.gfs.iyango.platform.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Android 系统屏保 / 平板充电底座模式（`DreamService`）。
 *
 * - 纯黑 OLED 省电基底 + 极简数字时钟 + 当前/下节课进度卡片 + 近期考试倒计时；
 * - 每分钟整点刷新并叠加 OLED 防烧屏微移；
 * - 轻触屏幕可在标准亮度与夜间低亮之间切换，横屏平板自动双栏排布。
 */
class CampusDreamService : DreamService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var loadJob: Job? = null
    private var dreamView: CampusDreamView? = null
    private var dimmed: Boolean = false

    private val minuteTick = object : Runnable {
        override fun run() {
            refreshSnapshot()
            scheduleNextMinuteTick()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isFullscreen = true
        isScreenBright = false
        isInteractive = true

        val view = CampusDreamView(this).apply {
            setOnClickListener {
                dimmed = !dimmed
                setDimmed(dimmed)
            }
        }
        dreamView = view
        setContentView(view)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        refreshSnapshot()
        scheduleNextMinuteTick()
    }

    override fun onDreamingStopped() {
        mainHandler.removeCallbacks(minuteTick)
        loadJob?.cancel()
        loadJob = null
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        mainHandler.removeCallbacksAndMessages(null)
        loadJob?.cancel()
        scope.cancel()
        dreamView = null
        super.onDetachedFromWindow()
    }

    private fun refreshSnapshot() {
        loadJob?.cancel()
        loadJob = scope.launch {
            val snapshot = runCatching {
                AmbientCampusSnapshotLoader.load(applicationContext)
            }.getOrNull() ?: return@launch
            withContext(Dispatchers.Main) {
                dreamView?.updateSnapshot(snapshot, dimmed)
            }
        }
    }

    private fun scheduleNextMinuteTick() {
        mainHandler.removeCallbacks(minuteTick)
        val nowMs = System.currentTimeMillis()
        val delayMs = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1_000L)
        mainHandler.postDelayed(minuteTick, delayMs)
    }
}

private class CampusDreamView(context: Context) : View(context) {

    private var snapshot: AmbientCampusSnapshot? = null
    private var dimmed: Boolean = false

    private val density = context.resources.displayMetrics.density
    private fun dp(value: Float): Float = value * density

    private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 229, 231, 235)
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val heroTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val heroDetailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 209, 213, 219)
    }
    private val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val progressTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(55, 255, 255, 255)
    }
    private val progressFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val itemTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 243, 244, 246)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val itemMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(175, 156, 163, 175)
    }

    fun updateSnapshot(next: AmbientCampusSnapshot, isDimmed: Boolean) {
        snapshot = next
        dimmed = isDimmed
        invalidate()
    }

    fun setDimmed(isDimmed: Boolean) {
        dimmed = isDimmed
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)
        val snap = snapshot ?: return

        val brightness = AmbientCampusSnapshotLoader.ambientBrightnessAlpha(snap.hourOfDay, dimmed)
        val (shiftX, shiftY) = AmbientCampusSnapshotLoader.computeBurnInOffset(snap.minuteOfDay, dp(6f))
        val accent = snap.accentColorInt

        canvas.save()
        canvas.translate(shiftX, shiftY)

        val w = width.toFloat()
        val h = height.toFloat()
        val landscape = w > h * 1.15f

        clockPaint.alpha = (255 * brightness).toInt()
        datePaint.alpha = (195 * brightness).toInt()
        heroTitlePaint.alpha = (255 * brightness).toInt()
        heroDetailPaint.alpha = (195 * brightness).toInt()
        itemTitlePaint.alpha = (230 * brightness).toInt()
        itemMetaPaint.alpha = (175 * brightness).toInt()
        badgePaint.color = withAlpha(accent, (255 * brightness).toInt())
        progressFillPaint.color = withAlpha(accent, (240 * brightness).toInt())
        cardFillPaint.color = Color.argb((26 * brightness).toInt().coerceAtLeast(10), 255, 255, 255)
        cardStrokePaint.color = withAlpha(accent, (92 * brightness).toInt().coerceAtLeast(24))

        if (landscape) {
            drawLandscape(canvas, snap, w, h)
        } else {
            drawPortrait(canvas, snap, w, h)
        }

        canvas.restore()
    }

    private fun drawPortrait(canvas: Canvas, snap: AmbientCampusSnapshot, w: Float, h: Float) {
        val pad = dp(28f)
        clockPaint.textSize = (w * 0.22f).coerceIn(dp(64f), dp(112f))
        clockPaint.textAlign = Paint.Align.CENTER
        datePaint.textSize = dp(16f)
        datePaint.textAlign = Paint.Align.CENTER

        val clockY = h * 0.28f
        canvas.drawText(snap.clockText, w / 2f, clockY, clockPaint)
        canvas.drawText(snap.dateLine, w / 2f, clockY + dp(32f), datePaint)

        val cardTop = clockY + dp(68f)
        val cardRight = w - pad
        drawHeroAndQueue(canvas, snap, left = pad, top = cardTop, right = cardRight, bottom = h - pad)
    }

    private fun drawLandscape(canvas: Canvas, snap: AmbientCampusSnapshot, w: Float, h: Float) {
        val pad = dp(36f)
        val splitX = w * 0.46f

        clockPaint.textSize = (h * 0.26f).coerceIn(dp(68f), dp(124f))
        clockPaint.textAlign = Paint.Align.LEFT
        datePaint.textSize = dp(18f)
        datePaint.textAlign = Paint.Align.LEFT

        val centerY = h * 0.48f
        canvas.drawText(snap.clockText, pad, centerY, clockPaint)
        canvas.drawText(snap.dateLine, pad, centerY + dp(36f), datePaint)

        drawHeroAndQueue(
            canvas = canvas,
            snap = snap,
            left = splitX,
            top = h * 0.16f,
            right = w - pad,
            bottom = h - pad,
        )
    }

    private fun drawHeroAndQueue(
        canvas: Canvas,
        snap: AmbientCampusSnapshot,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        val cardPad = dp(20f)
        val hasProgress = snap.progress != null
        val heroHeight = dp(if (hasProgress) 128f else 108f)
        val heroRect = RectF(left, top, right, (top + heroHeight).coerceAtMost(bottom))
        canvas.drawRoundRect(heroRect, dp(22f), dp(22f), cardFillPaint)
        canvas.drawRoundRect(heroRect, dp(22f), dp(22f), cardStrokePaint)

        badgePaint.textSize = dp(13f)
        heroTitlePaint.textSize = dp(22f)
        heroDetailPaint.textSize = dp(14f)

        var y = heroRect.top + cardPad + dp(12f)
        if (snap.heroBadge.isNotBlank()) {
            canvas.drawText(snap.heroBadge, heroRect.left + cardPad, y, badgePaint)
            y += dp(28f)
        } else {
            y += dp(8f)
        }
        canvas.drawText(
            ellipsize(snap.heroTitle, heroTitlePaint, heroRect.width() - cardPad * 2),
            heroRect.left + cardPad,
            y,
            heroTitlePaint,
        )
        if (snap.heroDetail.isNotBlank()) {
            y += dp(24f)
            canvas.drawText(
                ellipsize(snap.heroDetail, heroDetailPaint, heroRect.width() - cardPad * 2),
                heroRect.left + cardPad,
                y,
                heroDetailPaint,
            )
        }
        snap.progress?.let { p ->
            val barTop = heroRect.bottom - dp(18f)
            val barRect = RectF(heroRect.left + cardPad, barTop, heroRect.right - cardPad, barTop + dp(5f))
            canvas.drawRoundRect(barRect, dp(3f), dp(3f), progressTrackPaint)
            val fillRect = RectF(
                barRect.left,
                barRect.top,
                barRect.left + barRect.width() * p.coerceIn(0.04f, 1f),
                barRect.bottom,
            )
            canvas.drawRoundRect(fillRect, dp(3f), dp(3f), progressFillPaint)
        }

        var cursorY = heroRect.bottom + dp(16f)
        itemTitlePaint.textSize = dp(15f)
        itemMetaPaint.textSize = dp(13f)
        for (item in snap.upcomingCourses.take(2)) {
            if (cursorY + dp(56f) > bottom) break
            val rowRect = RectF(left, cursorY, right, cursorY + dp(54f))
            canvas.drawRoundRect(rowRect, dp(16f), dp(16f), cardFillPaint)
            val meta = listOfNotNull(
                item.timeRange.takeIf { it.isNotBlank() },
                item.classroom.takeIf { it.isNotBlank() },
            ).joinToString("  ")
            canvas.drawText(
                ellipsize(item.name, itemTitlePaint, rowRect.width() - dp(32f)),
                rowRect.left + dp(16f),
                rowRect.top + dp(23f),
                itemTitlePaint,
            )
            if (meta.isNotBlank()) {
                canvas.drawText(
                    ellipsize(meta, itemMetaPaint, rowRect.width() - dp(32f)),
                    rowRect.left + dp(16f),
                    rowRect.top + dp(43f),
                    itemMetaPaint,
                )
            }
            cursorY = rowRect.bottom + dp(10f)
        }

        if (snap.nextExamTitle.isNotBlank() && cursorY + dp(48f) <= bottom) {
            val examRect = RectF(left, cursorY, right, cursorY + dp(46f))
            canvas.drawRoundRect(examRect, dp(16f), dp(16f), cardFillPaint)
            val countdownWidth = badgePaint.measureText(snap.nextExamCountdown)
            canvas.drawText(
                ellipsize(snap.nextExamTitle, itemTitlePaint, examRect.width() - countdownWidth - dp(44f)),
                examRect.left + dp(16f),
                examRect.centerY() + dp(5f),
                itemTitlePaint,
            )
            canvas.drawText(
                snap.nextExamCountdown,
                examRect.right - dp(16f) - countdownWidth,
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
}
