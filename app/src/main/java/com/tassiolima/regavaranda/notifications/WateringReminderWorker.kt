package com.tassiolima.regavaranda.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.di.ServiceLocator
import com.tassiolima.regavaranda.domain.PlanLoader
import com.tassiolima.regavaranda.domain.WeatherAlert
import com.tassiolima.regavaranda.util.DateUtils
import com.tassiolima.regavaranda.widget.WateringWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.io.IOException

class WateringReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val settingsRepo = ServiceLocator.settingsRepository(applicationContext)
            val plantRepo = ServiceLocator.plantRepository(applicationContext)
            val weatherRepo = ServiceLocator.weatherRepository(applicationContext)

            val settings = settingsRepo.settingsFlow.first()
            val lat = settings.lastLat
            val lon = settings.lastLon
            val now = System.currentTimeMillis()

            // Sem localização ou sem rede depois de algumas tentativas, lembra pelo intervalo-base:
            // um aviso sem o ajuste do clima é melhor do que nenhum aviso.
            val weather = try {
                if (lat == null || lon == null) WeatherSnapshot.NEUTRAL else weatherRepo.getToday(lat, lon)
            } catch (e: IOException) {
                if (runAttemptCount < MAX_WEATHER_RETRIES) return Result.retry()
                weatherRepo.cachedToday() ?: WeatherSnapshot.NEUTRAL
            }
            plantRepo.recordRain(weather, settings, now)
            val plans = PlanLoader.load(applicationContext, now, weather)
            val onlyDoubleWatering = inputData.getBoolean(KEY_ONLY_DOUBLE_WATERING, false)
            val due = plans.filter { it.status.isDueNow && (!onlyDoubleWatering || it.plan.timesPerDay >= 2) }

            val doubleWateringPlants = due.filter { it.plan.timesPerDay >= 2 }.map { it.plant.id to it.plant.name }
            val normalPlants = due.filter { it.plan.timesPerDay < 2 }.map { it.plant.id to it.plant.name }

            if (due.isNotEmpty()) {
                NotificationHelper.showWateringDue(applicationContext, normalPlants, doubleWateringPlants)
            }
            if (!onlyDoubleWatering && plans.isNotEmpty()) {
                WeatherAlert.tomorrow(weather, DateUtils.epochDayOf(now))?.let {
                    NotificationHelper.showWeatherAlert(applicationContext, it)
                }
            }
            WateringWidget.refresh(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val MAX_WEATHER_RETRIES = 3
        const val KEY_ONLY_DOUBLE_WATERING = "only_double_watering"
    }
}
