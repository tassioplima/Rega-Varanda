package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.local.WateringLogEntity
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.data.repository.VarandaSettings
import com.tassiolima.regavaranda.util.DateUtils

/**
 * Pipeline única de "planta -> plano de rega + status + avisos", compartilhada entre a
 * Home e o worker de notificações — assim a regra nunca diverge entre a tela e o lembrete.
 */
object PlantPlanner {

    fun buildPlans(
        plants: List<PlantEntity>,
        weather: WeatherSnapshot,
        settings: VarandaSettings,
        wateringLog: List<WateringLogEntity>,
        nowMillis: Long,
        latestPhotoPathByPlant: Map<Long, String> = emptyMap()
    ): List<PlantWithPlan> {
        val logsByPlant = wateringLog.groupBy { it.plantId }
        return plants.map { stored ->
            // O lugar decide se a planta pega chuva e se o tempo da rua chega até ela.
            val plant = stored.copy(isOutdoor = settings.catchesRain(stored))
            val localWeather = if (settings.places[plant.place]?.isIndoor == true) weather.indoors() else weather
            val sunExposure = SunExposureCalculator.estimateForPlant(weather, settings, plant, DateUtils.epochDayOf(nowMillis))
            val plan = WateringScheduler.computePlan(plant, localWeather, sunExposure.estimatedSunHours, nowMillis)
            val rainWateredAt = WateringScheduler.rainWateringAt(plant, localWeather, nowMillis)
            val status = WateringScheduler.computeStatus(plan, plant, nowMillis, rainWateredAt, localWeather)
            val overwateringWarning = WateringScheduler.detectOverwatering(
                plan,
                logsByPlant[plant.id].orEmpty(),
                nowMillis
            )
            PlantWithPlan(
                plant = plant,
                plan = plan,
                status = status,
                sunExposure = sunExposure,
                overwateringWarning = overwateringWarning,
                latestPhotoPath = latestPhotoPathByPlant[plant.id]
            )
        }
    }
}
