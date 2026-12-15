package com.gfs.iyango.platform.android

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import com.gfs.iyango.core.domain.CampusPrintPort
import com.gfs.iyango.core.domain.SchedulePrintDocument
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 基于 Android 原生 `PrintManager` + `PrintedPdfDocument` 的 A4 横向课表矢量打印实现（零第三方依赖）。
 */
@Singleton
class AndroidCampusPrintManager @Inject constructor() : CampusPrintPort {

    @Volatile
    private var currentActivityRef: WeakReference<Activity>? = null

    fun onActivityResumed(activity: Activity) {
        currentActivityRef = WeakReference(activity)
    }

    fun onActivityPaused(activity: Activity) {
        if (currentActivityRef?.get() === activity) {
            currentActivityRef = null
        }
    }

    override fun printSchedule(document: SchedulePrintDocument): Boolean {
        val activity = currentActivityRef?.get()
            ?.takeIf { !it.isFinishing && !it.isDestroyed }
            ?: return false
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return false
        val jobName = document.jobName.ifBlank { "iYango 课表" }
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        return runCatching {
            printManager.print(jobName, SchedulePrintAdapter(activity, document), attributes)
            true
        }.getOrDefault(false)
    }
}

private class SchedulePrintAdapter(
    private val context: Context,
    private val document: SchedulePrintDocument,
) : PrintDocumentAdapter() {

    private var pdfDocument: PrintedPdfDocument? = null
    private var pageWidthPt: Float = DEFAULT_A4_LANDSCAPE_WIDTH_PT
    private var pageHeightPt: Float = DEFAULT_A4_LANDSCAPE_HEIGHT_PT

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        pdfDocument?.close()
        pdfDocument = PrintedPdfDocument(context, newAttributes)
        val media = newAttributes.mediaSize ?: PrintAttributes.MediaSize.ISO_A4.asLandscape()
        pageWidthPt = (media.widthMils / 1000f * 72f).coerceAtLeast(360f)
        pageHeightPt = (media.heightMils / 1000f * 72f).coerceAtLeast(240f)

        val fileName = "${document.jobName.ifBlank { "iYango_Schedule" }}.pdf"
        val info = PrintDocumentInfo.Builder(fileName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(1)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        val pdf = pdfDocument
        if (pdf == null || cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }
        val page = pdf.startPage(0)
        try {
            drawSchedulePage(page.canvas, pageWidthPt, pageHeightPt)
            pdf.finishPage(page)
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                return
            }
            FileOutputStream(destination.fileDescriptor).use { out ->
                pdf.writeTo(out)
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Throwable) {
            callback.onWriteFailed(error.message ?: "生成打印文档失败")
        } finally {
            pdf.close()
            pdfDocument = null
        }
    }

    override fun onFinish() {
        pdfDocument?.close()
        pdfDocument = null
    }

    private fun drawSchedulePage(canvas: Canvas, width: Float, height: Float) {
        val metrics = CampusPrintLayout.computeScheduleGrid(document, width, height)
        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        // 顶部标题栏
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 10f
        }
        canvas.drawText(
            document.timetableName.ifBlank { "周课表" },
            metrics.margin,
            metrics.margin + 16f,
            titlePaint,
        )
        if (document.subtitle.isNotBlank()) {
            canvas.drawText(
                document.subtitle,
                metrics.margin,
                metrics.margin + 31f,
                subtitlePaint,
            )
        }

        // 表头与网格底纹
        val headerBgPaint = Paint().apply { color = Color.parseColor("#F3F4F6") }
        canvas.drawRect(
            metrics.margin,
            metrics.headerBottom,
            width - metrics.margin,
            metrics.gridTop,
            headerBgPaint,
        )
        canvas.drawRect(
            metrics.margin,
            metrics.gridTop,
            metrics.timeColRight,
            metrics.gridBottom,
            Paint().apply { color = Color.parseColor("#F9FAFB") },
        )

        val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1D5DB")
            strokeWidth = 0.6f
            style = Paint.Style.STROKE
        }
        canvas.drawRect(
            metrics.margin,
            metrics.headerBottom,
            width - metrics.margin,
            metrics.gridBottom,
            gridLinePaint,
        )

        // 星期列头与竖线
        val dayHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val dayHeaderMap = document.dayHeaders.toMap()
        canvas.drawLine(metrics.timeColRight, metrics.headerBottom, metrics.timeColRight, metrics.gridBottom, gridLinePaint)
        metrics.dayOrder.forEachIndexed { idx, dow ->
            val colLeft = metrics.timeColRight + idx * metrics.dayColWidth
            if (idx > 0) {
                canvas.drawLine(colLeft, metrics.headerBottom, colLeft, metrics.gridBottom, gridLinePaint)
            }
            val label = dayHeaderMap[dow] ?: "周$dow"
            canvas.drawText(
                label,
                colLeft + metrics.dayColWidth / 2f,
                metrics.headerBottom + 15.5f,
                dayHeaderPaint,
            )
        }

        // 节次横线与时间轴
        val slotIndexPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val slotTimePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 7f
            textAlign = Paint.Align.CENTER
        }
        val slotMap = document.slots.associateBy { it.sectionIndex }
        canvas.drawLine(metrics.margin, metrics.gridTop, width - metrics.margin, metrics.gridTop, gridLinePaint)
        for (i in 0 until metrics.sectionCount) {
            val rowTop = metrics.gridTop + i * metrics.rowHeight
            if (i > 0) {
                canvas.drawLine(metrics.margin, rowTop, width - metrics.margin, rowTop, gridLinePaint)
            }
            val section = i + 1
            val centerX = (metrics.margin + metrics.timeColRight) / 2f
            val slot = slotMap[section]
            if (slot != null && slot.startTime.isNotBlank()) {
                canvas.drawText("$section", centerX, rowTop + metrics.rowHeight * 0.36f, slotIndexPaint)
                canvas.drawText(slot.startTime, centerX, rowTop + metrics.rowHeight * 0.62f, slotTimePaint)
                if (slot.endTime.isNotBlank()) {
                    canvas.drawText(slot.endTime, centerX, rowTop + metrics.rowHeight * 0.84f, slotTimePaint)
                }
            } else {
                canvas.drawText("第${section}节", centerX, rowTop + metrics.rowHeight * 0.56f, slotIndexPaint)
            }
        }

        // 课程块（浅底 + 左侧色条 + 深色高清文字，适合黑白/彩色实体打印）
        val courseTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 8.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val courseMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374151")
            textSize = 7.4f
        }
        val boxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val boxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
        }

        for (box in metrics.courseBoxes) {
            val accent = parseCourseColor(box.course.colorHex)
            val tintFill = blendWithWhite(accent, 0.14f)
            val strokeColor = blendWithWhite(accent, 0.55f)
            val rectF = RectF(box.rect.left, box.rect.top, box.rect.right, box.rect.bottom)

            boxFillPaint.color = tintFill
            canvas.drawRoundRect(rectF, 4f, 4f, boxFillPaint)

            boxStrokePaint.color = strokeColor
            canvas.drawRoundRect(rectF, 4f, 4f, boxStrokePaint)

            // 左侧强调色竖条
            boxFillPaint.color = accent
            val stripe = RectF(rectF.left, rectF.top, (rectF.left + 2.8f).coerceAtMost(rectF.right), rectF.bottom)
            canvas.drawRoundRect(stripe, 2f, 2f, boxFillPaint)

            val innerWidth = (rectF.width() - 9f).coerceAtLeast(16f)
            val maxChars = (innerWidth / 8.2f).toInt().coerceAtLeast(3)
            val lineHeight = 10f
            val maxTotalLines = ((rectF.height() - 6f) / lineHeight).toInt().coerceAtLeast(1)

            var y = rectF.top + 11f
            var usedLines = 0
            box.lines.forEachIndexed { idx, raw ->
                if (usedLines >= maxTotalLines) return@forEachIndexed
                val paint = if (idx == 0) courseTitlePaint else courseMetaPaint
                val budget = if (idx == 0) (maxTotalLines - usedLines).coerceAtMost(3) else 1
                val wrapped = CampusPrintLayout.wrapText(raw, maxCharsPerLine = maxChars, maxLines = budget)
                for (line in wrapped) {
                    if (usedLines >= maxTotalLines) break
                    canvas.drawText(line, rectF.left + 6f, y, paint)
                    y += lineHeight
                    usedLines++
                }
            }
        }
    }

    private fun parseCourseColor(hex: String): Int =
        runCatching {
            val clean = hex.trim().ifEmpty { "#3B82F6" }
            Color.parseColor(if (clean.startsWith('#')) clean else "#$clean")
        }.getOrDefault(Color.parseColor("#3B82F6"))

    private fun blendWithWhite(color: Int, weight: Float): Int {
        val w = weight.coerceIn(0f, 1f)
        val r = (Color.red(color) * w + 255f * (1f - w)).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * w + 255f * (1f - w)).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * w + 255f * (1f - w)).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private companion object {
        const val DEFAULT_A4_LANDSCAPE_WIDTH_PT = 842f
        const val DEFAULT_A4_LANDSCAPE_HEIGHT_PT = 595f
    }
}
