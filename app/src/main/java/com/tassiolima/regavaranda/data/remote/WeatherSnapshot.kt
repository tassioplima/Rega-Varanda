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
    val lastRainAtMillis: Long? = null,
    /** Hoje e os próximos dias. Vazio quando não há previsão. */
    val days: List<DayForecast> = emptyList()
) {
    fun day(epochDay: Long): DayForecast? = days.firstOrNull { it.epochDay == epochDay }

    companion object {
        /**
         * Dia ameno e sem chuva, usado quando não há previsão (sem rede ou localização): os planos
         * caem no intervalo-base de cada planta em vez de o app deixar de mostrar ou lembrar.
         */
        val NEUTRAL = WeatherSnapshot(
            maxTempC = 22.0,
            minTempC = 14.0,
            uvIndexMax = 0.0,
            precipitationProbabilityMax = 0,
            daylightHours = 12.0,
            sunshineFraction = 0.6
        )
    }
}

data class DayForecast(
    val epochDay: Long,
    val maxTempC: Double,
    val minTempC: Double,
    val precipitationProbability: Int,
    val precipitationMm: Double
)
