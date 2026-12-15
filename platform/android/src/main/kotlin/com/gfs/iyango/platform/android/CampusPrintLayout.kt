package com.gfs.iyango.platform.android

import com.gfs.iyango.core.domain.SchedulePrintCourse
import com.gfs.iyango.core.domain.SchedulePrintDocument
import kotlin.math.max

/**
 * 周课表 A4 横向原生矢量 PDF 网格几何计算（纯 Kotlin，无 Android 依赖，便于 JVM 单测）。
 */
internal object CampusPrintLayout {

    data class RectBox(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    ) {
        val width: Float get() = (right - left).coerceAtLeast(0f)
        val height: Float get() = (bottom - top).coerceAtLeast(0f)
    }

    data class CourseBox(
        val course: SchedulePrintCourse,
        val rect: RectBox,
        val lines: List<String>,
    )

    data class GridMetrics(
        val pageWidth: Float,
        val pageHeight: Float,
        val margin: Float,
        val headerBottom: Float,
        val gridTop: Float,
        val gridBottom: Float,
        val timeColRight: Float,
        val dayCount: Int,
        val sectionCount: Int,
        val dayColWidth: Float,
        val rowHeight: Float,
        val dayOrder: List<Int>,
        val courseBoxes: List<CourseBox>,
    )

    fun computeScheduleGrid(
        document: SchedulePrintDocument,
        pageWidth: Float,
        pageHeight: Float,
        margin: Float = 28f,
    ): GridMetrics {
        val dayHeaders = document.dayHeaders.ifEmpty {
            listOf(1 to "周一", 2 to "周二", 3 to "周三", 4 to "周四", 5 to "周五", 6 to "周六", 7 to "周日")
        }
        val dayOrder = dayHeaders.map { it.first }
        val dayIndexByDow = dayOrder.withIndex().associate { it.value to it.index }

        val maxSlotSection = document.slots.maxOfOrNull { it.sectionIndex } ?: 0
        val maxCourseSection = document.courses.maxOfOrNull { it.endSection } ?: 0
        val sectionCount = max(max(maxSlotSection, maxCourseSection), 8).coerceAtMost(20)

        val headerBottom = margin + 40f
        val dayHeaderHeight = 24f
        val gridTop = headerBottom + dayHeaderHeight
        val gridBottom = (pageHeight - margin).coerceAtLeast(gridTop + 120f)
        val timeColWidth = 54f
        val timeColRight = margin + timeColWidth
        val gridWidth = (pageWidth - margin - timeColRight).coerceAtLeast(140f)
        val dayColWidth = gridWidth / dayOrder.size
        val rowHeight = (gridBottom - gridTop) / sectionCount

        val cellInset = 2.5f
        val courseBoxes = document.courses.mapNotNull { course ->
            val col = dayIndexByDow[course.dayOfWeek] ?: return@mapNotNull null
            val startRow = (course.startSection - 1).coerceIn(0, sectionCount - 1)
            val endRow = (course.endSection - 1).coerceIn(startRow, sectionCount - 1)
            val left = timeColRight + col * dayColWidth + cellInset
            val right = timeColRight + (col + 1) * dayColWidth - cellInset
            val top = gridTop + startRow * rowHeight + cellInset
            val bottom = gridTop + (endRow + 1) * rowHeight - cellInset
            val lines = buildList {
                add(course.name.trim())
                if (document.showClassroom && course.classroom.isNotBlank()) {
                    add(course.classroom.trim())
                }
                if (document.showTeacher && course.teacher.isNotBlank()) {
                    add(course.teacher.trim())
                }
            }.filter { it.isNotBlank() }
            CourseBox(
                course = course,
                rect = RectBox(left, top, right, bottom),
                lines = lines,
            )
        }

        return GridMetrics(
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            margin = margin,
            headerBottom = headerBottom,
            gridTop = gridTop,
            gridBottom = gridBottom,
            timeColRight = timeColRight,
            dayCount = dayOrder.size,
            sectionCount = sectionCount,
            dayColWidth = dayColWidth,
            rowHeight = rowHeight,
            dayOrder = dayOrder,
            courseBoxes = courseBoxes,
        )
    }

    /** 将长文本按最大字符数简单折行，避免矢量 PDF 文本溢出课程格子。 */
    fun wrapText(text: String, maxCharsPerLine: Int, maxLines: Int): List<String> {
        val clean = text.trim()
        if (clean.isEmpty() || maxCharsPerLine <= 0 || maxLines <= 0) return emptyList()
        val result = mutableListOf<String>()
        var cursor = 0
        while (cursor < clean.length && result.size < maxLines) {
            val remaining = clean.length - cursor
            if (result.size == maxLines - 1 && remaining > maxCharsPerLine) {
                val slice = clean.substring(cursor, (cursor + maxCharsPerLine - 1).coerceAtLeast(cursor + 1))
                result += "$slice…"
                break
            }
            val take = remaining.coerceAtMost(maxCharsPerLine)
            result += clean.substring(cursor, cursor + take)
            cursor += take
        }
        return result
    }
}
