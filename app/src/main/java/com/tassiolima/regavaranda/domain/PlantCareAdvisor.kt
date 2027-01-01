package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.util.DateUtils
import kotlin.math.roundToInt

data class PlantWithPlan(
    val plant: PlantEntity,
    val plan: WateringPlan,
    val status: WateringStatus,
    val sunExposure: SunExposure,
    val overwateringWarning: String? = null,
    /** Caminho da foto mais recente da planta, para thumbnail na Home (null se não houver). */
    val latestPhotoPath: String? = null
)

object PlantCareAdvisor {

    fun dailyTips(
        weather: WeatherSnapshot,
        plantsWithPlans: List<PlantWithPlan>,
        nowMillis: Long
    ): List<String> {
        val tips = mutableListOf<String>()

        val needsDoubleWatering = plantsWithPlans.filter { it.plan.timesPerDay >= 2 && !it.status.wateredByRain }
        if (needsDoubleWatering.isNotEmpty()) {
            val names = needsDoubleWatering.joinToString(", ") { it.plant.name }
            tips += "🚨 Calor e sol fortes hoje — regue $names pelo menos duas vezes (manhã e fim de tarde) para evitar estresse térmico."
        }

        val rainWatered = plantsWithPlans.filter {
            it.status.wateredByRain && weather.rainLast24hMm >= WateringScheduler.RAIN_SOAK_MM
        }
        if (rainWatered.isNotEmpty()) {
            val names = rainWatered.joinToString(", ") { it.plant.name }
            tips += "🌧️ Choveu ~${weather.rainLast24hMm.roundToInt()} mm nas últimas 24h — não precisa regar as plantas externas: $names."
        }

        if (weather.precipitationProbabilityMax >= 60) {
            tips += "🌧️ Previsão de chuva de ${weather.precipitationProbabilityMax}% hoje — pode adiar a rega das plantas de exterior."
        }

        if (weather.uvIndexMax >= 8) {
            tips += "☀️ Índice UV muito alto (${weather.uvIndexMax.roundToInt()}) — regue bem cedo ou ao fim do dia, evitando o sol do meio-dia."
        }

        val todayEpochDay = DateUtils.epochDayOf(nowMillis)
        val needFertilizing = plantsWithPlans.filter { needsFertilizing(it.plant, todayEpochDay) }
        if (needFertilizing.isNotEmpty()) {
            val names = needFertilizing.joinToString(", ") { it.plant.name }
            tips += "💊 Já passou o tempo recomendado de adubação/vitaminas para: $names."
        }

        WeatherAlert.upcoming(weather, todayEpochDay)?.let { tips += it.message }

        plantsWithPlans.randomOrNull(nowMillis)?.let { pwp ->
            tips += "💡 Dica para ${pwp.plant.name} (${pwp.plant.category.label}): ${pwp.plant.category.careTip}"
        }

        return tips
    }

    /** Conta desde a última adubação ou, se nunca houve, desde o cadastro da planta. */
    fun needsFertilizing(plant: PlantEntity, todayEpochDay: Long): Boolean {
        val since = DateUtils.epochDayOf(plant.lastFertilizedAt ?: plant.createdAt)
        return todayEpochDay - since >= plant.category.fertilizingDays
    }

    private fun <T> List<T>.randomOrNull(seed: Long): T? {
        if (isEmpty()) return null
        val index = (seed / 86_400_000L % size).toInt().let { if (it < 0) it + size else it }
        return this[index]
    }
}
