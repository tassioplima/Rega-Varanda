package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.data.model.PlantCategory
import com.tassiolima.regavaranda.data.model.SunNeed
import com.tassiolima.regavaranda.data.model.SunSpot
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.data.repository.VarandaSettings
import com.tassiolima.regavaranda.data.repository.placesFromJson
import com.tassiolima.regavaranda.data.repository.placesToJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

private fun weather(daylightHours: Double = 12.0, sunshineFraction: Double = 1.0) = WeatherSnapshot(
    maxTempC = 25.0,
    minTempC = 15.0,
    uvIndexMax = 5.0,
    precipitationProbabilityMax = 0,
    daylightHours = daylightHours,
    sunshineFraction = sunshineFraction
)

class SunExposureCalculatorTest {

    @Test
    fun `manual override takes priority over orientation sun factor`() {
        val result = SunExposureCalculator.estimate(
            weather(daylightHours = 12.0, sunshineFraction = 1.0),
            SunSource(SunSpot(Orientation.SUL), 5f, isSpecific = false),
            latitude = null,
            epochDay = 0
        )

        assertTrue(result.usedManualOverride)
        assertEquals(5.0, result.estimatedSunHours, 0.001)
    }

    @Test
    fun `orientation sun factor is used when no manual override is set`() {
        val result = SunExposureCalculator.estimate(
            weather(daylightHours = 10.0, sunshineFraction = 0.8),
            SunSource(SunSpot(Orientation.NORTE), null, isSpecific = false),
            latitude = null,
            epochDay = 0
        )

        assertFalse(result.usedManualOverride)
        assertEquals(10.0 * 0.15 * 0.8, result.estimatedSunHours, 0.001)
    }

    @Test
    fun `missing orientation defaults to half sun factor`() {
        val result = SunExposureCalculator.estimate(
            weather(daylightHours = 10.0, sunshineFraction = 1.0),
            SunSource(SunSpot(null), null, isSpecific = false),
            latitude = null,
            epochDay = 0
        )

        assertEquals(10.0 * 0.5, result.estimatedSunHours, 0.001)
    }

    @Test
    fun `estimated hours never exceed the day's daylight hours`() {
        val result = SunExposureCalculator.estimate(
            weather(daylightHours = 10.0, sunshineFraction = 1.0),
            SunSource(SunSpot(Orientation.SUL), 20f, isSpecific = false),
            latitude = null,
            epochDay = 0
        )

        assertEquals(10.0, result.estimatedSunHours, 0.001)
    }

    @Test
    fun `plant-specific orientation override takes priority over varanda settings`() {
        val settings = VarandaSettings(
            orientation = Orientation.NORTE,
            manualSunHoursOverride = null,
            lastLat = null,
            lastLon = null
        )
        val plant = PlantEntity(
            name = "Planta nos fundos",
            category = PlantCategory.OUTRA,
            createdAt = System.currentTimeMillis(),
            orientationOverride = Orientation.SUL,
            sunHoursOverride = null
        )

        val result = SunExposureCalculator.estimateForPlant(weather(), settings, plant)

        assertTrue(result.isPlantSpecificLocation)
        assertEquals(Orientation.SUL, result.orientation)
    }

    @Test
    fun `plant without overrides falls back to varanda settings`() {
        val settings = VarandaSettings(
            orientation = Orientation.LESTE,
            manualSunHoursOverride = null,
            lastLat = null,
            lastLon = null
        )
        val plant = PlantEntity(
            name = "Planta da varanda",
            category = PlantCategory.OUTRA,
            createdAt = System.currentTimeMillis()
        )

        val result = SunExposureCalculator.estimateForPlant(weather(), settings, plant)

        assertFalse(result.isPlantSpecificLocation)
        assertEquals(Orientation.LESTE, result.orientation)
    }

    private val lisbon = 38.7
    private val winter = LocalDate.of(2027, 1, 1).toEpochDay()
    private val summer = LocalDate.of(2027, 6, 21).toEpochDay()

    private fun hours(orientation: Orientation, day: Long, latitude: Double = lisbon, low: Boolean = false, high: Boolean = false) =
        SunPath.clearSkyHours(SunSpot(orientation, low, high), latitude, day)!!

    @Test
    fun `north side only gets summer sun in Lisbon`() {
        assertEquals(0.0, hours(Orientation.NORTE, winter), 0.0)
        assertTrue(hours(Orientation.NORTE, summer) > 3)
        assertTrue(hours(Orientation.SUL, winter) > 7)
    }

    @Test
    fun `east and west get the same sun, about half the day`() {
        assertEquals(hours(Orientation.LESTE, summer), hours(Orientation.OESTE, summer), 0.1)
        assertEquals(6.5, hours(Orientation.LESTE, summer), 1.0)
    }

    @Test
    fun `a building in front takes the winter sun and a roof takes the summer sun`() {
        assertEquals(0.0, hours(Orientation.SUL, winter, low = true), 0.0)
        assertTrue(hours(Orientation.SUL, summer, low = true) > 5)
        assertTrue(hours(Orientation.SUL, winter, high = true) > 7)
        assertTrue(hours(Orientation.SUL, summer, high = true) < 2)
    }

    @Test
    fun `sunny side flips in the southern hemisphere`() {
        // Solstício de inverno no sul, com a mesma distância do equador: espelho de Lisboa em dezembro.
        val june = LocalDate.of(2027, 6, 21).toEpochDay()
        val december = LocalDate.of(2027, 12, 21).toEpochDay()
        assertEquals(hours(Orientation.SUL, december), hours(Orientation.NORTE, june, latitude = -lisbon), 0.2)
    }

    @Test
    fun `plant follows the sun of its place, and its own setting wins`() {
        val settings = VarandaSettings(
            orientation = Orientation.NORTE, manualSunHoursOverride = 4f, lastLat = lisbon, lastLon = -9.1,
            places = mapOf("Fundos" to SunSpot(Orientation.SUL), "Sala" to SunSpot())
        )
        val plant = PlantEntity(name = "P", category = PlantCategory.OUTRA, createdAt = 0, place = "Fundos")
        fun source(p: PlantEntity) = SunExposureCalculator.sourceFor(settings, p)
        assertEquals(SunSource(SunSpot(Orientation.SUL), null, true), source(plant))
        assertEquals(4f, source(plant.copy(place = "Sala")).manualHours)
        assertEquals(Orientation.LESTE, source(plant.copy(orientationOverride = Orientation.LESTE)).spot.orientation)
    }

    @Test
    fun `advice points to a better place only when there is one`() {
        val places = mapOf("Frente" to 0.0, "Trás" to 7.0)
        assertTrue(SunAdvisor.advice(SunNeed.SOL_PLENO, 0.0, "Frente", places).endsWith("Trás seria melhor agora."))
        assertTrue(SunAdvisor.advice(SunNeed.SOL_PLENO, 7.0, "Trás", places).contains("combina"))
        assertFalse(SunAdvisor.advice(SunNeed.SOL_PLENO, 0.0, "Frente", emptyMap()).contains("melhor"))
    }

    @Test
    fun `places survive being saved as text`() {
        val places = mapOf("Varanda de trás" to SunSpot(Orientation.OESTE, lowSunBlocked = true, isIndoor = false), "Sala" to SunSpot())
        assertEquals(places, placesFromJson(placesToJson(places)))
        assertEquals(emptyMap<String, SunSpot>(), placesFromJson(null))
    }

    @Test
    fun `rain and street heat only reach plants in open outdoor places`() {
        val settings = VarandaSettings(
            orientation = Orientation.SUL, manualSunHoursOverride = null, lastLat = lisbon, lastLon = -9.1,
            places = mapOf(
                "Aberta" to SunSpot(Orientation.SUL, isIndoor = false),
                "Coberta" to SunSpot(Orientation.SUL, highSunBlocked = true, isIndoor = false),
                "Sala" to SunSpot(Orientation.SUL, isIndoor = true)
            )
        )
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val rainy = weather().copy(maxTempC = 15.0, rainLast24hMm = 12.0, lastRainAtMillis = now - 3_600_000, precipitationProbabilityMax = 90)
        fun plan(place: String, isOutdoor: Boolean = false) = PlantPlanner.buildPlans(
            listOf(PlantEntity(name = "P", category = PlantCategory.OUTRA, customIntervalDays = 3, createdAt = 0, lastWateredAt = now - 9 * day, place = place, isOutdoor = isOutdoor)),
            rainy, settings, emptyList(), now
        ).single()
        assertFalse(plan("Aberta").status.isDueNow)
        assertTrue(plan("Coberta", isOutdoor = true).status.isDueNow)
        assertTrue(plan("Sala", isOutdoor = true).status.isDueNow)
        assertEquals(3, plan("Sala").plan.intervalDays) // a chance de chuva não estica a rega dentro de casa
        // Lugar sem essa informação: vale o que está marcado na planta.
        assertFalse(plan("Quintal", isOutdoor = true).status.isDueNow)
        assertTrue(plan("Quintal").status.isDueNow)
    }
}
