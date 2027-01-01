package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.data.model.SunSpot
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.data.repository.VarandaSettings
import com.tassiolima.regavaranda.util.DateUtils

data class SunExposure(
    val estimatedSunHours: Double,
    val orientation: Orientation?,
    val usedManualOverride: Boolean,
    val isPlantSpecificLocation: Boolean = false
)

/** De onde vem o sol de uma planta. [manualHours], quando há, é uma medição e vale mais que o cálculo. */
data class SunSource(val spot: SunSpot, val manualHours: Float?, val isSpecific: Boolean)

object SunExposureCalculator {
    private const val UNKNOWN_SUN_FACTOR = 0.5
    private const val INDOOR_SUN_FACTOR = 0.15

    /** A planta com ajuste próprio vence; depois o lugar dela, se tiver direção; por fim, a varanda principal. */
    fun sourceFor(settings: VarandaSettings, plant: PlantEntity): SunSource {
        if (plant.orientationOverride != null || plant.sunHoursOverride != null) {
            return SunSource(
                SunSpot(plant.orientationOverride ?: settings.orientation),
                plant.sunHoursOverride,
                isSpecific = true
            )
        }
        return sourceForPlace(settings, plant.place)
    }

    fun sourceForPlace(settings: VarandaSettings, place: String?): SunSource {
        // Dentro de casa sem direção não dá para emprestar o sol da varanda.
        val spot = settings.places[place]?.takeIf { it.orientation != null || it.isIndoor == true }
        return if (spot != null) SunSource(spot, manualHours = null, isSpecific = true) else mainSource(settings)
    }

    private fun mainSource(settings: VarandaSettings) =
        SunSource(settings.mainSpot, settings.manualSunHoursOverride, isSpecific = false)

    /** Horas de sol direto num dia de céu limpo. Nulo sem direção ou sem localização conhecida. */
    fun clearSkyHours(source: SunSource, latitude: Double?, epochDay: Long): Double? =
        source.manualHours?.toDouble() ?: latitude?.let { SunPath.clearSkyHours(source.spot, it, epochDay) }

    fun estimateForPlant(
        weather: WeatherSnapshot,
        settings: VarandaSettings,
        plant: PlantEntity,
        epochDay: Long = DateUtils.todayEpochDay()
    ): SunExposure = estimate(weather, sourceFor(settings, plant), settings.lastLat, epochDay)

    fun estimateForVaranda(
        weather: WeatherSnapshot,
        settings: VarandaSettings,
        epochDay: Long = DateUtils.todayEpochDay()
    ): SunExposure = estimate(weather, mainSource(settings), settings.lastLat, epochDay)

    /** Sol de hoje: as horas de céu limpo, descontando as nuvens previstas. */
    fun estimate(weather: WeatherSnapshot, source: SunSource, latitude: Double?, epochDay: Long): SunExposure {
        val clearSky = clearSkyHours(source, latitude, epochDay)
            // Sem localização não dá para saber a altura do sol: usa a média do ano para a direção.
            ?: (weather.daylightHours * (source.spot.orientation?.averageSunFactor ?: if (source.spot.isIndoor == true) INDOOR_SUN_FACTOR else UNKNOWN_SUN_FACTOR))
        return SunExposure(
            estimatedSunHours = (clearSky.coerceAtMost(weather.daylightHours) * weather.sunshineFraction).coerceAtLeast(0.0),
            orientation = source.spot.orientation,
            usedManualOverride = source.manualHours != null,
            isPlantSpecificLocation = source.isSpecific
        )
    }
}
