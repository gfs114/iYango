package com.gfs.iyango.core.domain

import com.gfs.iyango.core.model.Exam
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** 校园简报时间跨度。 */
enum class CampusBriefingScope(val label: String) {
    TODAY("今日简报"),
    THIS_WEEK("本周简报"),
}

/** 简报单条结构化要点。 */
data class BriefingHighlight(
    val title: String,
    val detail: String,
    val urgent: Boolean = false,
)

/** 离线生成并可直接交给 AI 润色/规划的校园简报。 */
data class CampusBriefing(
    val scope: CampusBriefingScope,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val totalClasses: Int,
    val earlyMorningCount: Int,
    val transferWarningCount: Int,
    val outdoorAdverseCount: Int,
    val upcomingExamOrTaskCount: Int,
    val highlights: List<BriefingHighlight>,
    val aiPromptText: String,
)

/**
 * 纯领域离线「今日 / 本周简报」生成器：
 * - 零网络零 Key 秒出完整结构化要点（课程、早八、跨楼、户外课天气预警、双人共同空闲、考试与作业 DDL）；
 * - 附带可直接注入 AI 助理的紧凑规划提示词。
 */
object CampusBriefingGenerator {

    private const val EARLY_MORNING_CUTOFF_MINUTE = 8 * 60 + 30

    fun generate(
        scope: CampusBriefingScope,
        days: List<EffectiveScheduleDay>,
        exams: List<Exam>,
        outdoorWeatherByOccurrenceId: Map<String, OutdoorWeatherAlert>,
        now: LocalDateTime,
        partnerCommonFreeToday: List<TimeRangeMinutes> = emptyList(),
        partnerLabel: String = "TA",
    ): CampusBriefing {
        val today = now.toLocalDate()
        val sortedDays = days.sortedBy { it.date }
        val startDate = sortedDays.firstOrNull()?.date ?: today
        val endDate = sortedDays.lastOrNull()?.date ?: today
        val allOccurrences = sortedDays.flatMap { it.occurrences }

        val earlyMorningDays = sortedDays.filter { day ->
            day.occurrences.any { occ ->
                val start = occ.startMinute
                occ.course.startSection == 1 || (start != null && start <= EARLY_MORNING_CUTOFF_MINUTE)
            }
        }

        val transferWarnings = sortedDays.flatMap { day ->
            BuildingTransferDetector.detectForDay(day.occurrences).values.map { day.date to it }
        }

        val adverseWeather = allOccurrences
            .mapNotNull { occ -> outdoorWeatherByOccurrenceId[occ.occurrenceId]?.let { occ to it } }
            .filter { (_, alert) -> alert.isAdverse }

        val horizonEnd = if (scope == CampusBriefingScope.TODAY) today.plusDays(3) else today.plusDays(14)
        val relevantExams = exams
            .filter { ExamCountdown.isUpcoming(it, now) }
            .filter { exam ->
                val d = exam.startDateOrNull() ?: return@filter false
                !d.isAfter(horizonEnd)
            }
            .sortedWith(compareBy({ it.startDateOrNull() ?: LocalDate.MAX }, { it.startTime }, { it.subject }))

        val highlights = mutableListOf<BriefingHighlight>()

        if (allOccurrences.isEmpty()) {
            highlights += BriefingHighlight(
                title = if (scope == CampusBriefingScope.TODAY) "今日无课" else "本周暂无课程",
                detail = "可自由安排自习、复习或休息",
            )
        } else {
            val firstClass = allOccurrences
                .sortedWith(compareBy({ it.date }, { it.startMinute ?: Int.MAX_VALUE }, { it.course.startSection }))
                .first()
            val firstTime = firstClass.startMinute?.let(PartnerScheduleCalculator::formatMinute) ?: "第${firstClass.course.startSection}节"
            val roomSuffix = firstClass.course.classroom.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
            highlights += BriefingHighlight(
                title = if (scope == CampusBriefingScope.TODAY) {
                    "今日共 ${allOccurrences.size} 节课"
                } else {
                    "未来 ${sortedDays.size} 天共 ${allOccurrences.size} 节课"
                },
                detail = "首节 ${firstClass.course.name} $firstTime$roomSuffix",
            )
        }

        if (earlyMorningDays.isNotEmpty()) {
            highlights += BriefingHighlight(
                title = if (scope == CampusBriefingScope.TODAY) "今日有早八" else "本周有 ${earlyMorningDays.size} 天早八",
                detail = earlyMorningDays.joinToString("、") { "${it.date.monthValue}/${it.date.dayOfMonth}" },
                urgent = scope == CampusBriefingScope.TODAY,
            )
        }

        if (transferWarnings.isNotEmpty()) {
            val sample = transferWarnings.first().second
            highlights += BriefingHighlight(
                title = "跨教学楼赶课 ${transferWarnings.size} 处",
                detail = "${sample.fromBuilding} → ${sample.toBuilding}（间隔 ${sample.gapMinutes} 分钟）",
                urgent = true,
            )
        }

        adverseWeather.forEach { (occ, alert) ->
            highlights += BriefingHighlight(
                title = "户外课天气预警 ${alert.badgeText}",
                detail = "${occ.date.monthValue}/${occ.date.dayOfMonth} ${alert.detailText}",
                urgent = alert.severity == OutdoorWeatherSeverity.WARNING,
            )
        }

        if (relevantExams.isNotEmpty()) {
            val topItems = relevantExams.take(4).joinToString("\n") { exam ->
                val target = exam.startDateOrNull() ?: today
                val left = ChronoUnit.DAYS.between(today, target).coerceAtLeast(0L)
                val cat = exam.type.ifBlank { "考试" }
                val dayText = when (left) {
                    0L -> "今天"
                    1L -> "明天"
                    else -> "${left}天后"
                }
                "$cat ${exam.subject} $dayText"
            }
            highlights += BriefingHighlight(
                title = "临近考试与作业 ${relevantExams.size} 项",
                detail = topItems,
                urgent = relevantExams.any {
                    val d = it.startDateOrNull() ?: return@any false
                    ChronoUnit.DAYS.between(today, d) <= 2L
                },
            )
        }

        if (scope == CampusBriefingScope.TODAY && partnerCommonFreeToday.isNotEmpty()) {
            val slotsText = partnerCommonFreeToday.take(3).joinToString("  ") { it.format() }
            highlights += BriefingHighlight(
                title = "与${partnerLabel.ifBlank { "TA" }}共同空闲",
                detail = slotsText,
            )
        }

        val aiPrompt = buildString {
            appendLine("请根据以下${scope.label}数据，帮我安排最省心高效的学习与作息规划：")
            appendLine("- 统计区间：$startDate 至 $endDate")
            appendLine("- 课程总数：${allOccurrences.size} 节（早八天数 ${earlyMorningDays.size} 天）")
            if (transferWarnings.isNotEmpty()) {
                appendLine("- 跨教学楼提醒：${transferWarnings.size} 处")
            }
            if (adverseWeather.isNotEmpty()) {
                appendLine("- 户外课天气预警：${adverseWeather.joinToString("；") { it.second.detailText }}")
            }
            if (relevantExams.isNotEmpty()) {
                appendLine("- 近期考试与作业 DDL：")
                relevantExams.take(8).forEach { exam ->
                    appendLine("  * [${exam.type.ifBlank { "考试" }}] ${exam.subject} ${exam.date} ${exam.startTime} ${exam.location}".trimEnd())
                }
            }
        }.trim()

        return CampusBriefing(
            scope = scope,
            startDate = startDate,
            endDate = endDate,
            totalClasses = allOccurrences.size,
            earlyMorningCount = earlyMorningDays.size,
            transferWarningCount = transferWarnings.size,
            outdoorAdverseCount = adverseWeather.size,
            upcomingExamOrTaskCount = relevantExams.size,
            highlights = highlights,
            aiPromptText = aiPrompt,
        )
    }
}
