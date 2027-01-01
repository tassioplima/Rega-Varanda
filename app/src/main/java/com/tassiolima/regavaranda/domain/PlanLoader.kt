package com.tassiolima.regavaranda.domain

import android.content.Context
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.di.ServiceLocator
import kotlinx.coroutines.flow.first

/** Leitura única do estado de todas as plantas, para quem não é a Home (lembrete, widget, viagem). */
object PlanLoader {
    suspend fun load(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        weather: WeatherSnapshot = ServiceLocator.weatherRepository(context).cachedToday() ?: WeatherSnapshot.NEUTRAL
    ): List<PlantWithPlan> {
        val plantRepo = ServiceLocator.plantRepository(context)
        return PlantPlanner.buildPlans(
            plants = plantRepo.observePlants().first(),
            weather = weather,
            settings = ServiceLocator.settingsRepository(context).settingsFlow.first(),
            wateringLog = plantRepo.observeWateringLog().first(),
            nowMillis = nowMillis
        )
    }
}
