package com.tassiolima.regavaranda.data.remote

import com.tassiolima.regavaranda.util.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

class OpenMeteoClient(private val client: OkHttpClient = OkHttpClient()) {

    suspend fun fetchToday(
        latitude: Double,
        longitude: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): WeatherSnapshot =
        withContext(Dispatchers.IO) {
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latitude&longitude=$longitude" +
                "&daily=temperature_2m_max,temperature_2m_min,uv_index_max," +
                "precipitation_probability_max,precipitation_sum,daylight_duration,sunshine_duration" +
                "&hourly=precipitation" +
                // past_days=1 traz o dia de ontem também (para somar a chuva das últimas 24h);
                // por isso, nos arrays diários, ontem é a posição 0 e hoje é a 1.
                "&timezone=auto&timeformat=unixtime&past_days=1&forecast_days=$FORECAST_DAYS"

            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Open-Meteo respondeu ${response.code}")
                }
                val body = response.body?.string() ?: throw IOException("Resposta vazia da Open-Meteo")
                parse(body, nowMillis)
            }
        }

    internal fun parse(body: String, nowMillis: Long): WeatherSnapshot {
        val root = JSONObject(body)
        val daily = root.getJSONObject("daily")
        val maxTemps = daily.getJSONArray("temperature_2m_max")
        val today = 1
        val maxTemp = maxTemps.getDouble(today)
        val minTemp = daily.getJSONArray("temperature_2m_min").getDouble(today)
        val uvMax = daily.optJSONArray("uv_index_max")?.optDouble(today, 0.0) ?: 0.0
        val precipProb = daily.optJSONArray("precipitation_probability_max")?.optInt(today, 0) ?: 0
        val daylightSeconds = daily.getJSONArray("daylight_duration").getDouble(today)
        val sunshineSeconds = daily.optJSONArray("sunshine_duration")?.optDouble(today, daylightSeconds * 0.7)
            ?: (daylightSeconds * 0.7)

        val todayEpochDay = DateUtils.epochDayOf(nowMillis)
        val minTemps = daily.getJSONArray("temperature_2m_min")
        val probabilities = daily.optJSONArray("precipitation_probability_max")
        val rainSums = daily.optJSONArray("precipitation_sum")
        // Os últimos dias podem vir nulos; sem temperatura o dia não serve para nada.
        val days = (today until maxTemps.length())
            .filter { !maxTemps.isNull(it) && !minTemps.isNull(it) }
            .map { i ->
                DayForecast(
                    epochDay = todayEpochDay + (i - today),
                    maxTempC = maxTemps.getDouble(i),
                    minTempC = minTemps.getDouble(i),
                    precipitationProbability = probabilities?.optInt(i, 0) ?: 0,
                    precipitationMm = rainSums?.optDouble(i, 0.0) ?: 0.0
                )
            }

        // Na Open-Meteo, a precipitação horária no instante T é o total da hora que termina em T,
        // então só contamos horas com T <= agora (chuva que já caiu, não a prevista).
        var rainLast24hMm = 0.0
        var lastRainAtMillis: Long? = null
        root.optJSONObject("hourly")?.let { hourly ->
            val times = hourly.optJSONArray("time")
            val precip = hourly.optJSONArray("precipitation")
            if (times != null && precip != null) {
                val since = nowMillis - 24 * 60 * 60 * 1000L
                for (i in 0 until minOf(times.length(), precip.length())) {
                    val atMillis = times.optLong(i) * 1000L
                    val mm = precip.optDouble(i, 0.0).takeUnless { it.isNaN() } ?: 0.0
                    if (atMillis > nowMillis || atMillis <= since) continue
                    rainLast24hMm += mm
                    if (mm >= MIN_RAIN_HOUR_MM && (lastRainAtMillis == null || atMillis > lastRainAtMillis!!)) {
                        lastRainAtMillis = atMillis
                    }
                }
            }
        }

        val daylightHours = daylightSeconds / 3600.0
        val sunshineFraction = if (daylightSeconds > 0) {
            (sunshineSeconds / daylightSeconds).coerceIn(0.0, 1.0)
        } else 0.0

        return WeatherSnapshot(
            maxTempC = maxTemp,
            minTempC = minTemp,
            uvIndexMax = uvMax,
            precipitationProbabilityMax = precipProb,
            daylightHours = daylightHours,
            sunshineFraction = sunshineFraction,
            rainLast24hMm = rainLast24hMm,
            lastRainAtMillis = lastRainAtMillis,
            days = days
        )
    }

    private companion object {
        const val FORECAST_DAYS = 7

        /** Abaixo disso numa hora é só garoa/ruído do modelo, não conta como "choveu". */
        const val MIN_RAIN_HOUR_MM = 0.1
    }
}
