package com.tassiolima.regavaranda.data.remote

/**
 * Previsão do dia atual resumida a partir da API pública Open-Meteo.
 * sunshineFraction é a fração do período de luz do dia com sol efetivamente
 * aberto (sunshine_duration / daylight_duration), ou seja, já descontando nuvens.
 * rainLast24hMm/lastRainAtMillis dizem se já choveu de fato (não só previsão), para
 * dispensar a rega das plantas externas que pegam chuva.
 */
data class WeatherSnapshot(
    val maxTempC: Double,
    val minTempC: Double,
    val uvIndexMax: Double,
    val precipitationProbabilityMax: Int,
    val daylightHours: Double,
    val sunshineFraction: Double,
    /** Chuva acumulada (mm) nas últimas 24h até agora — observada/estimada pela Open-Meteo. */
    val rainLast24hMm: Double = 0.0,
    /** Momento (epoch millis) da hora mais recente, até agora, em que choveu. Null se não choveu nas últimas 24h. */
    val lastRainAtMillis: Long? = null
)
