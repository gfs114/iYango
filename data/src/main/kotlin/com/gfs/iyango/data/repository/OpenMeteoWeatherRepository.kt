package com.gfs.iyango.data.repository

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.gfs.iyango.core.domain.HourlyWeatherPoint
import com.gfs.iyango.core.domain.OutdoorWeatherEvaluator
import com.gfs.iyango.core.domain.SolarCity
import com.gfs.iyango.core.domain.WeatherForecastSnapshot
import com.gfs.iyango.core.domain.WeatherRepositoryPort
import com.gfs.iyango.core.domain.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 基于 Open-Meteo（免 Key、零定位权限、隐私友好）的城市 48 小时逐时天气仓储。
 *
 * - 本地原子缓存至 `noBackupFilesDir/weather-cache/latest.json`，3 小时 TTL；
 * - 离线或请求失败时自动降级返回 24 小时内的同城缓存，绝不抛出未捕获异常。
 */
@Singleton
class OpenMeteoWeatherRepository internal constructor(
    private val clock: Clock,
    private val cacheDir: File?,
    private val fetcher: suspend (String) -> String,
) : WeatherRepositoryPort {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        clock: Clock,
    ) : this(
        clock = clock,
        cacheDir = File(context.noBackupFilesDir, CACHE_DIR_NAME),
        fetcher = ::httpGetText,
    )

    private val mutex = Mutex()
    @Volatile
    private var memoryCache: WeatherForecastSnapshot? = null

    override suspend fun fetchForecast(
        cityId: String,
        forceRefresh: Boolean,
    ): WeatherForecastSnapshot? = mutex.withLock {
        val city = OutdoorWeatherEvaluator.resolveCity(cityId)
        val nowMillis = clock.millis()

        val cached = memoryCache?.takeIf { it.cityId == city.id }
            ?: loadCache(city.id)?.also { memoryCache = it }

        if (!forceRefresh && cached != null && nowMillis - cached.fetchedAtMillis < CACHE_TTL_MILLIS) {
            return@withLock cached
        }

        val url = buildOpenMeteoUrl(city)
        val remote = runSuspendCatching {
            val raw = fetcher(url)
            parseOpenMeteoResponse(raw, city, nowMillis)
        }.getOrNull()

        if (remote != null) {
            memoryCache = remote
            saveCache(remote)
            return@withLock remote
        }

        cached?.takeIf { nowMillis - it.fetchedAtMillis < STALE_FALLBACK_TTL_MILLIS }
    }

    private suspend fun loadCache(cityId: String): WeatherForecastSnapshot? = withContext(Dispatchers.IO) {
        val file = cacheDir?.let { File(it, CACHE_FILE_NAME) } ?: return@withContext null
        if (!file.exists()) return@withContext null
        runCatching {
            val dto = weatherJson.decodeFromString<WeatherCacheDto>(file.readText(Charsets.UTF_8))
            if (dto.cityId != cityId) return@runCatching null
            dto.toDomain()
        }.getOrNull()
    }

    private suspend fun saveCache(snapshot: WeatherForecastSnapshot) = withContext(Dispatchers.IO) {
        val dir = cacheDir ?: return@withContext
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, CACHE_FILE_NAME)
            val tmp = File(dir, "$CACHE_FILE_NAME.tmp")
            tmp.writeText(weatherJson.encodeToString(snapshot.toCacheDto()), Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        private const val CACHE_DIR_NAME = "weather-cache"
        private const val CACHE_FILE_NAME = "latest.json"
        internal const val CACHE_TTL_MILLIS = 3L * 60L * 60L * 1000L
        private const val STALE_FALLBACK_TTL_MILLIS = 24L * 60L * 60L * 1000L
        private const val TIMEOUT_MS = 8_000
        private const val MAX_JSON_BYTES = 512 * 1024
        private const val USER_AGENT = "iYango-Android-Weather/1.0"

        internal val weatherJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        @VisibleForTesting
        internal fun buildOpenMeteoUrl(city: SolarCity): String =
            String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&hourly=temperature_2m,precipitation_probability,weather_code&forecast_days=2&timezone=auto",
                city.latitude,
                city.longitude,
            )

        @VisibleForTesting
        internal fun parseOpenMeteoResponse(
            rawJson: String,
            city: SolarCity,
            fetchedAtMillis: Long,
        ): WeatherForecastSnapshot? {
            if (rawJson.isBlank()) return null
            val payload = runCatching {
                weatherJson.decodeFromString<OpenMeteoResponseDto>(rawJson)
            }.getOrNull() ?: return null
            val hourly = payload.hourly ?: return null
            val count = minOf(
                hourly.time.size,
                hourly.temperature2m.size,
                hourly.weatherCode.size,
            )
            if (count <= 0) return null
            val points = buildList(count) {
                for (index in 0 until count) {
                    val dt = runCatching { LocalDateTime.parse(hourly.time[index]) }.getOrNull() ?: continue
                    val temp = hourly.temperature2m[index] ?: continue
                    val code = hourly.weatherCode[index] ?: 0
                    val prob = hourly.precipitationProbability.getOrNull(index) ?: 0
                    add(
                        HourlyWeatherPoint(
                            date = dt.toLocalDate(),
                            hour = dt.hour,
                            temperatureC = temp,
                            precipitationProbability = prob.coerceIn(0, 100),
                            weatherCode = code,
                        ),
                    )
                }
            }
            if (points.isEmpty()) return null
            return WeatherForecastSnapshot(
                cityId = city.id,
                cityName = city.name,
                fetchedAtMillis = fetchedAtMillis,
                hourly = points,
            )
        }

        private suspend fun httpGetText(endpoint: String): String = withContext(Dispatchers.IO) {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IOException("HTTP $code")
                }
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                val out = ByteArrayOutputStream()
                conn.inputStream.use { stream ->
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        if (out.size() + read > MAX_JSON_BYTES) {
                            throw IOException("天气响应体积超限")
                        }
                        out.write(buffer, 0, read)
                    }
                }
                out.toString(Charsets.UTF_8.name())
            } finally {
                conn.disconnect()
            }
        }
    }
}

@Serializable
private data class OpenMeteoResponseDto(
    val hourly: OpenMeteoHourlyDto? = null,
)

@Serializable
private data class OpenMeteoHourlyDto(
    val time: List<String> = emptyList(),
    @kotlinx.serialization.SerialName("temperature_2m")
    val temperature2m: List<Double?> = emptyList(),
    @kotlinx.serialization.SerialName("precipitation_probability")
    val precipitationProbability: List<Int?> = emptyList(),
    @kotlinx.serialization.SerialName("weather_code")
    val weatherCode: List<Int?> = emptyList(),
)

@Serializable
private data class WeatherCacheDto(
    val cityId: String,
    val cityName: String,
    val fetchedAtMillis: Long,
    val hourly: List<HourlyWeatherCacheDto>,
) {
    fun toDomain(): WeatherForecastSnapshot = WeatherForecastSnapshot(
        cityId = cityId,
        cityName = cityName,
        fetchedAtMillis = fetchedAtMillis,
        hourly = hourly.mapNotNull { item ->
            val date = runCatching { LocalDate.parse(item.date) }.getOrNull() ?: return@mapNotNull null
            HourlyWeatherPoint(
                date = date,
                hour = item.hour,
                temperatureC = item.temperatureC,
                precipitationProbability = item.precipitationProbability,
                weatherCode = item.weatherCode,
            )
        },
    )
}

@Serializable
private data class HourlyWeatherCacheDto(
    val date: String,
    val hour: Int,
    val temperatureC: Double,
    val precipitationProbability: Int,
    val weatherCode: Int,
)

private fun WeatherForecastSnapshot.toCacheDto(): WeatherCacheDto = WeatherCacheDto(
    cityId = cityId,
    cityName = cityName,
    fetchedAtMillis = fetchedAtMillis,
    hourly = hourly.map { point ->
        HourlyWeatherCacheDto(
            date = point.date.toString(),
            hour = point.hour,
            temperatureC = point.temperatureC,
            precipitationProbability = point.precipitationProbability,
            weatherCode = point.weatherCode,
        )
    },
)
