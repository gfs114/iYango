package com.gfs.iyango.core.domain

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** 单小时气象预报点（来源 Open-Meteo，零定位权限、免 Key）。 */
data class HourlyWeatherPoint(
    val date: LocalDate,
    val hour: Int,
    val temperatureC: Double,
    val precipitationProbability: Int,
    val weatherCode: Int,
)

/** 缓存的未来 48 小时城市气象快照。 */
data class WeatherForecastSnapshot(
    val cityId: String,
    val cityName: String,
    val fetchedAtMillis: Long,
    val hourly: List<HourlyWeatherPoint>,
)

/** 户外课天气预警等级。 */
enum class OutdoorWeatherSeverity {
    /** 晴/多云/阴等适宜户外课的普通天气。 */
    NORMAL,

    /** 降雨概率偏高或低温/高温提醒。 */
    ADVISORY,

    /** 明确降雨/雷暴/降雪或极端高低温警告。 */
    WARNING,
}

/** 绑定到具体一节户外课的时段天气评估结论（文案严守极简无圆点）。 */
data class OutdoorWeatherAlert(
    val occurrenceId: String,
    val courseName: String,
    val severity: OutdoorWeatherSeverity,
    /** 极简胶囊文案（如「小雨 18°C」「降雨概率 70%」「晴 23°C」）。 */
    val badgeText: String,
    /** 通知或简报用的一行说明。 */
    val detailText: String,
    val temperatureC: Int,
    val precipitationProbability: Int,
) {
    val isAdverse: Boolean
        get() = severity != OutdoorWeatherSeverity.NORMAL
}

/** 户外课气象查询端口（data 层实现 Open-Meteo 拉取与 3 小时本地缓存）。 */
interface WeatherRepositoryPort {
    suspend fun fetchForecast(
        cityId: String,
        forceRefresh: Boolean = false,
    ): WeatherForecastSnapshot?
}

/** 户外课恶劣天气后台周期检查调度端口（platform 层由 WorkManager 实现）。 */
interface OutdoorWeatherSchedulerPort {
    fun syncSchedule(enabled: Boolean)
}

/** 测试或未接入天气层时的空实现。 */
object NoopWeatherRepository : WeatherRepositoryPort {
    override suspend fun fetchForecast(
        cityId: String,
        forceRefresh: Boolean,
    ): WeatherForecastSnapshot? = null
}

/** 测试或未接入 WorkManager 时的空实现。 */
object NoopOutdoorWeatherScheduler : OutdoorWeatherSchedulerPort {
    override fun syncSchedule(enabled: Boolean) = Unit
}

/** 纯领域户外课天气评估器（可全 JVM 单测）。 */
object OutdoorWeatherEvaluator {

    private const val RAIN_PROBABILITY_ADVISORY = 50
    private const val RAIN_PROBABILITY_WARNING = 70
    private const val COLD_THRESHOLD_C = 12.0
    private const val HEAT_THRESHOLD_C = 34.0

    fun resolveCity(cityId: String): SolarCity =
        WallpaperScheduler.SolarCities.firstOrNull { it.id == cityId.trim() }
            ?: WallpaperScheduler.SolarCities.first()

    /** 评估单节户外课对应起止时段的天气与预警等级；非户外课或无匹配预报返回 null。 */
    fun evaluateCourse(
        occurrence: CourseOccurrence,
        forecast: WeatherForecastSnapshot?,
    ): OutdoorWeatherAlert? {
        if (!occurrence.course.isOutdoor || forecast == null || forecast.hourly.isEmpty()) return null
        val startHour = (occurrence.startMinute ?: (9 * 60)) / 60
        val endHour = ((occurrence.endMinute ?: ((startHour + 2) * 60)) - 1).coerceAtLeast(startHour * 60) / 60
        val matched = forecast.hourly.filter { point ->
            point.date == occurrence.date && point.hour in startHour..endHour
        }
        val window = matched.ifEmpty {
            forecast.hourly.filter { it.date == occurrence.date && it.hour == startHour }
        }
        if (window.isEmpty()) return null

        val maxProb = window.maxOf { it.precipitationProbability }
        val worstPoint = window.maxBy { codeSeverityRank(it.weatherCode) }
        val avgTemp = window.map { it.temperatureC }.average()
        val tempInt = avgTemp.roundToInt()
        val minTemp = window.minOf { it.temperatureC }
        val maxTemp = window.maxOf { it.temperatureC }
        val conditionLabel = describeWmoCode(worstPoint.weatherCode)
        val isStormOrRainCode = isPrecipCode(worstPoint.weatherCode)

        val (severity, badge, detail) = when {
            isStormOrRainCode || maxProb >= RAIN_PROBABILITY_WARNING -> {
                val label = if (isStormOrRainCode) conditionLabel else "可能降雨"
                Triple(
                    OutdoorWeatherSeverity.WARNING,
                    "$label ${tempInt}°C",
                    "${occurrence.course.name}时段预计$label（降水概率 $maxProb%，约 ${tempInt}°C），注意带伞或留意改室内通知",
                )
            }
            maxProb >= RAIN_PROBABILITY_ADVISORY -> {
                Triple(
                    OutdoorWeatherSeverity.ADVISORY,
                    "降雨 $maxProb% ${tempInt}°C",
                    "${occurrence.course.name}时段降水概率 $maxProb%（约 ${tempInt}°C），建议备伞",
                )
            }
            minTemp <= COLD_THRESHOLD_C -> {
                Triple(
                    OutdoorWeatherSeverity.ADVISORY,
                    "低温 ${minTemp.roundToInt()}°C",
                    "${occurrence.course.name}时段气温较低（约 ${minTemp.roundToInt()}°C），户外课注意保暖",
                )
            }
            maxTemp >= HEAT_THRESHOLD_C -> {
                Triple(
                    OutdoorWeatherSeverity.ADVISORY,
                    "高温 ${maxTemp.roundToInt()}°C",
                    "${occurrence.course.name}时段气温偏高（约 ${maxTemp.roundToInt()}°C），户外课注意防晒补水",
                )
            }
            else -> {
                Triple(
                    OutdoorWeatherSeverity.NORMAL,
                    "$conditionLabel ${tempInt}°C",
                    "${occurrence.course.name}时段$conditionLabel，约 ${tempInt}°C",
                )
            }
        }

        return OutdoorWeatherAlert(
            occurrenceId = occurrence.occurrenceId,
            courseName = occurrence.course.name,
            severity = severity,
            badgeText = badge,
            detailText = detail,
            temperatureC = tempInt,
            precipitationProbability = maxProb,
        )
    }

    /** 批量评估当日（或区间）所有户外课，返回 `occurrenceId -> alert` 映射。 */
    fun evaluateAll(
        occurrences: List<CourseOccurrence>,
        forecast: WeatherForecastSnapshot?,
    ): Map<String, OutdoorWeatherAlert> {
        if (forecast == null) return emptyMap()
        return buildMap {
            for (occ in occurrences) {
                if (!occ.course.isOutdoor) continue
                evaluateCourse(occ, forecast)?.let { put(occ.occurrenceId, it) }
            }
        }
    }

    /** 筛选当前时间之后仍未结束、且命中恶劣天气（降雨/雷暴/高低温）的户外课预警。 */
    fun upcomingAdverseAlerts(
        occurrences: List<CourseOccurrence>,
        forecast: WeatherForecastSnapshot?,
        now: LocalDateTime,
    ): List<OutdoorWeatherAlert> {
        val nowMinute = now.hour * 60 + now.minute
        return occurrences
            .filter { occ ->
                if (!occ.course.isOutdoor) return@filter false
                if (occ.date.isBefore(now.toLocalDate())) return@filter false
                if (occ.date == now.toLocalDate()) {
                    val end = occ.endMinute
                    if (end != null && end <= nowMinute) return@filter false
                }
                true
            }
            .mapNotNull { evaluateCourse(it, forecast) }
            .filter { it.isAdverse }
    }

    fun isPrecipCode(code: Int): Boolean = code in 51..67 || code in 71..77 || code in 80..86 || code in 95..99

    private fun codeSeverityRank(code: Int): Int = when (code) {
        in 95..99 -> 5
        in 80..86, in 63..67 -> 4
        in 51..61, in 71..77 -> 3
        45, 48 -> 2
        1, 2, 3 -> 1
        else -> 0
    }

    fun describeWmoCode(code: Int): String = when (code) {
        0 -> "晴"
        1, 2 -> "多云"
        3 -> "阴"
        45, 48 -> "雾"
        51, 53, 55, 56, 57 -> "毛毛雨"
        61, 80 -> "小雨"
        63, 81 -> "中雨"
        65, 82, 66, 67 -> "大雨"
        in 71..77, 85, 86 -> "降雪"
        in 95..99 -> "雷阵雨"
        else -> "多云"
    }
}
