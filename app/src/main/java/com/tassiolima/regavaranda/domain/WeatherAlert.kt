package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.remote.DayForecast
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Calor extremo ou geada nos próximos dias, com o que fazer. */
data class WeatherAlert(val epochDay: Long, val title: String, val message: String) {

    companion object {
        private const val HEAT_MAX_C = 35.0
        /** A 2 °C medidos a 2 m do chão já pode gear nas folhas. */
        private const val FROST_MIN_C = 2.0
        private const val LOOKAHEAD_DAYS = 3

        /** Primeiro alerta de amanhã até daqui a três dias. */
        fun upcoming(weather: WeatherSnapshot, todayEpochDay: Long): WeatherAlert? =
            (1..LOOKAHEAD_DAYS).firstNotNullOfOrNull { offset ->
                weather.day(todayEpochDay + offset)?.let { forDay(it, todayEpochDay) }
            }

        fun tomorrow(weather: WeatherSnapshot, todayEpochDay: Long): WeatherAlert? =
            weather.day(todayEpochDay + 1)?.let { forDay(it, todayEpochDay) }

        private fun forDay(day: DayForecast, todayEpochDay: Long): WeatherAlert? {
            val name = if (day.epochDay == todayEpochDay + 1) {
                "Amanhã"
            } else {
                LocalDate.ofEpochDay(day.epochDay).dayOfWeek
                    .getDisplayName(TextStyle.FULL, Locale.forLanguageTag("pt-BR"))
                    .replaceFirstChar { it.uppercase() }
            }
            return when {
                day.minTempC <= FROST_MIN_C -> WeatherAlert(
                    day.epochDay,
                    "Risco de geada",
                    "❄️ $name a mínima é de ${day.minTempC.roundToInt()}°C, com risco de geada. Leve as plantas " +
                        "sensíveis para dentro ou cubra com um tecido, e evite regar à noite."
                )
                day.maxTempC >= HEAT_MAX_C -> WeatherAlert(
                    day.epochDay,
                    "Calor forte a caminho",
                    "🔥 $name a máxima é de ${day.maxTempC.roundToInt()}°C. Regue bem cedo e afaste os vasos do " +
                        "sol da tarde."
                )
                else -> null
            }
        }
    }
}
