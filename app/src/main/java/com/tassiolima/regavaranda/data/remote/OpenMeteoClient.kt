package com.tassiolima.regavaranda.data.remote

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
                "precipitation_probability_max,daylight_duration,sunshine_duration" +
                "&hourly=precipitation" +
                // past_days=1 traz o dia de ontem também (para somar a chuva das últimas 24h);
                // por isso os arrays diários têm 2 posições e hoje é sempre a última.
                "&timezone=auto&timeformat=unixtime&past_days=1&forecast_days=1"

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
        val today = daily.getJSONArray("temperature_2m_max").length() - 1
        val maxTemp = daily.getJSONArray("temperature_2m_max").getDouble(today)
        val minTemp = daily.getJSONArray("temperature_2m_min").getDouble(today)
        val uvMax = daily.optJSONArray("uv_index_max")?.optDouble(today, 0.0) ?: 0.0
        val precipProb = daily.optJSONArray("precipitation_probability_max")?.optInt(today, 0) ?: 0
        val daylightSeconds = daily.getJSONArray("daylight_duration").getDouble(today)
        val sunshineSeconds = daily.optJSONArray("sunshine_duration")?.optDouble(today, daylightSeconds * 0.7)
            ?: (daylightSeconds * 0.7)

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
            lastRainAtMillis = lastRainAtMillis
        )
    }

    private companion object {
        /** Abaixo disso numa hora é só garoa/ruído do modelo, não conta como "choveu". */
        const val MIN_RAIN_HOUR_MM = 0.1
    }
}
