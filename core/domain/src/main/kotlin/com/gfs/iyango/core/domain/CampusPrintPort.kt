package com.gfs.iyango.core.domain

/** 单节作息时间（打印文档用）。 */
data class SchedulePrintSlot(
    val sectionIndex: Int,
    val startTime: String,
    val endTime: String,
)

/** 单门课程块（打印文档用）。 */
data class SchedulePrintCourse(
    val dayOfWeek: Int,
    val startSection: Int,
    val endSection: Int,
    val name: String,
    val classroom: String,
    val teacher: String,
    val colorHex: String,
)

/** 周课表原生打印文档模型（A4 横向矢量 PDF 渲染输入）。 */
data class SchedulePrintDocument(
    val jobName: String,
    val timetableName: String,
    val subtitle: String,
    val dayHeaders: List<Pair<Int, String>>,
    val slots: List<SchedulePrintSlot>,
    val courses: List<SchedulePrintCourse>,
    val showClassroom: Boolean = true,
    val showTeacher: Boolean = true,
)

/** Android 原生系统打印（`PrintManager`）领域端口。 */
interface CampusPrintPort {
    fun printSchedule(document: SchedulePrintDocument): Boolean = false
}

/** 测试或无打印宿主场景的默认空实现。 */
object NoopCampusPrintPort : CampusPrintPort
