package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.local.WateringLogEntity
import com.tassiolima.regavaranda.data.model.PlantCategory
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DAY_MILLIS = 86_400_000L

private fun testPlant(
    category: PlantCategory = PlantCategory.OUTRA,
    customIntervalDays: Int? = null,
    aiWateringIntervalDays: Int? = null,
    lastWateredAt: Long? = null,
    waterCountToday: Int = 0,
    waterCountDayEpoch: Long = 0,
    soilMoistureLevel: Int? = null,
    soilMoistureReadingAt: Long? = null,
    isOutdoor: Boolean = false
) = PlantEntity(
    name = "Planta teste",
    category = category,
    customIntervalDays = customIntervalDays,
    createdAt = System.currentTimeMillis(),
    lastWateredAt = lastWateredAt,
    waterCountToday = waterCountToday,
    waterCountDayEpoch = waterCountDayEpoch,
    aiWateringIntervalDays = aiWateringIntervalDays,
    soilMoistureLevel = soilMoistureLevel,
    soilMoistureReadingAt = soilMoistureReadingAt,
    isOutdoor = isOutdoor
)

private fun weather(
    maxTempC: Double = 22.0,
    precipitationProbabilityMax: Int = 0,
    rainLast24hMm: Double = 0.0,
    lastRainAtMillis: Long? = null
) = WeatherSnapshot(
    maxTempC = maxTempC,
    minTempC = maxTempC - 8,
    uvIndexMax = 5.0,
    precipitationProbabilityMax = precipitationProbabilityMax,
    daylightHours = 12.0,
    sunshineFraction = 0.8,
    rainLast24hMm = rainLast24hMm,
    lastRainAtMillis = lastRainAtMillis
)

class WateringSchedulerTest {

    @Test
    fun `hot and sunny day triggers multiple waterings per day`() {
        val plant = testPlant(category = PlantCategory.HORTALICA_LEGUME) // baseWateringDays = 1
        val plan = WateringScheduler.computePlan(plant, weather(maxTempC = 33.0), estimatedSunHours = 7.0)

        assertEquals(1, plan.intervalDays)
        assertTrue(plan.timesPerDay >= 2)
    }

    @Test
    fun `high rain chance stretches the interval`() {
        val plant = testPlant(category = PlantCategory.FLOR_ORNAMENTAL) // baseWateringDays = 3
        val plan = WateringScheduler.computePlan(
            plant,
            weather(maxTempC = 20.0, precipitationProbabilityMax = 70),
            estimatedSunHours = 2.0
        )

        assertEquals(1, plan.timesPerDay)
        assertEquals(5, plan.intervalDays) // 3 * 1.6 = 4.8 -> rounds to 5
        assertTrue(plan.reason.contains("chuva"))
    }

    @Test
    fun `manual interval always wins over AI and category defaults`() {
        val plant = testPlant(
            category = PlantCategory.FOLHAGEM_TROPICAL, // baseWateringDays = 4
            customIntervalDays = 7,
            aiWateringIntervalDays = 2
        )
        val plan = WateringScheduler.computePlan(plant, weather(), estimatedSunHours = 2.0)

        assertEquals(7, plan.intervalDays)
        assertEquals(BaseIntervalSource.MANUAL, plan.baseIntervalSource)
    }

    @Test
    fun `AI identified interval wins over category default when no manual override`() {
        val plant = testPlant(category = PlantCategory.FOLHAGEM_TROPICAL, aiWateringIntervalDays = 5)
        val plan = WateringScheduler.computePlan(plant, weather(), estimatedSunHours = 2.0)

        assertEquals(5, plan.intervalDays)
        assertEquals(BaseIntervalSource.AI_IDENTIFIED, plan.baseIntervalSource)
        assertTrue(plan.reason.contains("espécie identificada pela IA"))
    }

    @Test
    fun `plant never watered is always due now`() {
        val plant = testPlant(lastWateredAt = null)
        val plan = WateringScheduler.computePlan(plant, weather(), estimatedSunHours = 2.0)
        val status = WateringScheduler.computeStatus(plan, plant, System.currentTimeMillis())

        assertTrue(status.isDueNow)
        assertEquals(plan.timesPerDay, status.timesRemainingToday)
    }

    @Test
    fun `multiple times per day plan tracks remaining count today`() {
        val today = DateUtils.todayEpochDay()
        val now = System.currentTimeMillis()
        val basePlant = testPlant(category = PlantCategory.HORTALICA_LEGUME)
        val plan = WateringScheduler.computePlan(basePlant, weather(maxTempC = 33.0), estimatedSunHours = 7.0)
        assertTrue(plan.timesPerDay >= 2)

        val plant = testPlant(
            category = PlantCategory.HORTALICA_LEGUME,
            lastWateredAt = now,
            waterCountToday = plan.timesPerDay - 1,
            waterCountDayEpoch = today
        )
        val status = WateringScheduler.computeStatus(plan, plant, now)
        assertTrue(status.isDueNow)
        assertEquals(1, status.timesRemainingToday)
    }

    @Test
    fun `multiple times per day plan is not due once daily count is reached`() {
        val today = DateUtils.todayEpochDay()
        val now = System.currentTimeMillis()
        val basePlant = testPlant(category = PlantCategory.HORTALICA_LEGUME)
        val plan = WateringScheduler.computePlan(basePlant, weather(maxTempC = 33.0), estimatedSunHours = 7.0)

        val plant = testPlant(
            category = PlantCategory.HORTALICA_LEGUME,
            lastWateredAt = now,
            waterCountToday = plan.timesPerDay,
            waterCountDayEpoch = today
        )
        val status = WateringScheduler.computeStatus(plan, plant, now)
        assertFalse(status.isDueNow)
        assertEquals(0, status.timesRemainingToday)
    }

    @Test
    fun `single watering per day plan is not due before the interval elapses`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(customIntervalDays = 3, lastWateredAt = now - DAY_MILLIS)
        val plan = WateringScheduler.computePlan(plant, weather(), estimatedSunHours = 2.0)

        val status = WateringScheduler.computeStatus(plan, plant, now)
        assertFalse(status.isDueNow)
        assertNotNull(status.nextDueAtMillis)
    }

    @Test
    fun `single watering per day plan is due once the interval elapses`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(customIntervalDays = 3, lastWateredAt = now - 4 * DAY_MILLIS)
        val plan = WateringScheduler.computePlan(plant, weather(), estimatedSunHours = 2.0)

        val status = WateringScheduler.computeStatus(plan, plant, now)
        assertTrue(status.isDueNow)
        assertNull(status.nextDueAtMillis)
    }

    @Test
    fun `plant watered yesterday after 7h is already due at the 7h reminder`() {
        val today = java.time.LocalDate.now()
        val zone = java.time.ZoneId.systemDefault()
        fun at(date: java.time.LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        val plant = testPlant(customIntervalDays = 1, lastWateredAt = at(today.minusDays(1), 9))
        val now = at(today, 7)
        val plan = WateringScheduler.computePlan(plant, weather(), estimatedSunHours = 2.0, nowMillis = now)

        assertTrue(WateringScheduler.computeStatus(plan, plant, now).isDueNow)
        assertFalse(WateringScheduler.computeStatus(plan, plant, at(today.minusDays(1), 22)).isDueNow)
    }

    @Test
    fun `zero as manual interval falls back to the category`() {
        val plant = testPlant(category = PlantCategory.FOLHAGEM_TROPICAL, customIntervalDays = 0)
        assertEquals(4, WateringScheduler.baseIntervalDays(plant))
    }

    @Test
    fun `stored rain keeps counting after the 24h forecast window`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(customIntervalDays = 4, lastWateredAt = now - 10 * DAY_MILLIS, isOutdoor = true)
            .copy(lastRainAt = now - 2 * DAY_MILLIS)

        val status = planAndStatus(plant, weather(), now)
        assertFalse(status.isDueNow)
        assertTrue(status.wateredByRain)
        assertTrue(planAndStatus(plant.copy(lastRainAt = now - 5 * DAY_MILLIS), weather(), now).isDueNow)
    }

    @Test
    fun `overwatering warning triggers when watered far more often than recommended`() {
        val plan = WateringPlan(timesPerDay = 1, intervalDays = 7, reason = "", baseIntervalSource = BaseIntervalSource.CATEGORY_DEFAULT)
        val now = System.currentTimeMillis()
        val log = (0 until 5).map { WateringLogEntity(plantId = 1, wateredAt = now - it * DAY_MILLIS) }

        val warning = WateringScheduler.detectOverwatering(plan, log, now)
        assertNotNull(warning)
        assertTrue(warning!!.contains("5 vezes"))
    }

    @Test
    fun `overwatering warning is null when frequency is within expectations`() {
        val plan = WateringPlan(timesPerDay = 1, intervalDays = 2, reason = "", baseIntervalSource = BaseIntervalSource.CATEGORY_DEFAULT)
        val now = System.currentTimeMillis()
        val log = (0 until 4).map { WateringLogEntity(plantId = 1, wateredAt = now - it * DAY_MILLIS) }

        assertNull(WateringScheduler.detectOverwatering(plan, log, now))
    }

    @Test
    fun `overwatering is never flagged for multiple-times-per-day plans`() {
        val plan = WateringPlan(timesPerDay = 2, intervalDays = 1, reason = "", baseIntervalSource = BaseIntervalSource.CATEGORY_DEFAULT)
        val now = System.currentTimeMillis()
        val log = (0 until 10).map { WateringLogEntity(plantId = 1, wateredAt = now - it * DAY_MILLIS) }

        assertNull(WateringScheduler.detectOverwatering(plan, log, now))
    }

    @Test
    fun `moisture feedback is null without a reading`() {
        val plant = testPlant(soilMoistureLevel = null)
        assertNull(WateringScheduler.moistureFeedback(plant, System.currentTimeMillis()))
    }

    @Test
    fun `moisture feedback flags dry soil as needing water`() {
        val now = System.currentTimeMillis()
        // OUTRA has dryMoistureThreshold = 4
        val plant = testPlant(soilMoistureLevel = 3, soilMoistureReadingAt = now)
        val feedback = WateringScheduler.moistureFeedback(plant, now)

        assertNotNull(feedback)
        assertTrue(feedback!!.suggestsWatering)
        assertTrue(feedback.message.contains("seco"))
        assertTrue(feedback.message.contains("medido hoje"))
    }

    @Test
    fun `moisture feedback reports wet soil as not needing water`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(soilMoistureLevel = 9, soilMoistureReadingAt = now - DAY_MILLIS)
        val feedback = WateringScheduler.moistureFeedback(plant, now)

        assertNotNull(feedback)
        assertFalse(feedback!!.suggestsWatering)
        assertTrue(feedback.message.contains("úmido"))
        assertTrue(feedback.message.contains("medido ontem"))
    }

    @Test
    fun `moisture feedback ages the reading label in days`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(soilMoistureLevel = 5, soilMoistureReadingAt = now - 5 * DAY_MILLIS)
        val feedback = WateringScheduler.moistureFeedback(plant, now)

        assertNotNull(feedback)
        assertTrue(feedback!!.message.contains("há 5 dias"))
    }

    // --- Chuva rega plantas externas ---

    private fun planAndStatus(plant: PlantEntity, w: WeatherSnapshot, now: Long, sunHours: Double = 3.0): WateringStatus {
        val plan = WateringScheduler.computePlan(plant, w, sunHours, now)
        val rainAt = WateringScheduler.rainWateringAt(plant, w, now)
        return WateringScheduler.computeStatus(plan, plant, now, rainAt)
    }

    @Test
    fun `outdoor plant is not due after enough rain`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(lastWateredAt = now - 10 * DAY_MILLIS, isOutdoor = true)
        val w = weather(rainLast24hMm = 8.0, lastRainAtMillis = now - 2 * 3_600_000L)

        val status = planAndStatus(plant, w, now)

        assertFalse(status.isDueNow)
        assertTrue(status.wateredByRain)
        assertNotNull(status.nextDueAtMillis)
        assertTrue(WateringScheduler.computePlan(plant, w, 3.0, now).reason.contains("chuva já regou"))
    }

    @Test
    fun `indoor plant still needs water even when it rained`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(lastWateredAt = now - 10 * DAY_MILLIS, isOutdoor = false)
        val w = weather(rainLast24hMm = 8.0, lastRainAtMillis = now - 2 * 3_600_000L)

        val status = planAndStatus(plant, w, now)

        assertTrue(status.isDueNow)
        assertFalse(status.wateredByRain)
    }

    @Test
    fun `light drizzle does not count as watering an outdoor plant`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(lastWateredAt = now - 10 * DAY_MILLIS, isOutdoor = true)
        val w = weather(rainLast24hMm = 0.5, lastRainAtMillis = now - 3_600_000L)

        assertNull(WateringScheduler.rainWateringAt(plant, w, now))
        assertTrue(planAndStatus(plant, w, now).isDueNow)
    }

    @Test
    fun `outdoor plant never watered is covered by rain`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(lastWateredAt = null, isOutdoor = true)
        val w = weather(rainLast24hMm = 5.0, lastRainAtMillis = now - 3_600_000L)

        val status = planAndStatus(plant, w, now)

        assertFalse(status.isDueNow)
        assertTrue(status.wateredByRain)
    }

    @Test
    fun `manual watering after the rain wins over rain`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(lastWateredAt = now - 3_600_000L, isOutdoor = true)
        val w = weather(rainLast24hMm = 5.0, lastRainAtMillis = now - 5 * 3_600_000L)

        val status = planAndStatus(plant, w, now)

        assertFalse(status.isDueNow)
        assertFalse(status.wateredByRain)
    }

    @Test
    fun `rain skips double watering on a hot day for outdoor plants`() {
        val now = System.currentTimeMillis()
        val plant = testPlant(lastWateredAt = now - DAY_MILLIS, isOutdoor = true)
        val w = weather(maxTempC = 34.0, rainLast24hMm = 10.0, lastRainAtMillis = now - 3_600_000L)

        val status = planAndStatus(plant, w, now, sunHours = 8.0)

        assertFalse(status.isDueNow)
        assertEquals(0, status.timesRemainingToday)
        assertTrue(status.wateredByRain)
    }

    // --- Medidor de umidade e previsão mudando a rega ---

    private fun moistureStatus(level: Int, readingAt: Long, lastWateredAt: Long, now: Long): WateringStatus {
        // OUTRA: limiar 4
        val plant = testPlant(
            customIntervalDays = 3, lastWateredAt = lastWateredAt, soilMoistureLevel = level, soilMoistureReadingAt = readingAt
        )
        return WateringScheduler.computeStatus(WateringScheduler.computePlan(plant, weather(), 2.0), plant, now)
    }

    @Test
    fun `wet soil postpones a due watering for two days`() {
        val now = System.currentTimeMillis()
        val wet = moistureStatus(level = 9, readingAt = now, lastWateredAt = now - 5 * DAY_MILLIS, now = now)
        assertFalse(wet.isDueNow)
        assertEquals(2, wet.daysUntilNext)
        assertEquals(WateringHold.MOIST_SOIL, wet.hold)

        val later = moistureStatus(level = 9, readingAt = now - 2 * DAY_MILLIS, lastWateredAt = now - 5 * DAY_MILLIS, now = now)
        assertTrue(later.isDueNow)
    }

    @Test
    fun `dry soil brings the watering forward`() {
        val now = System.currentTimeMillis()
        val status = moistureStatus(level = 2, readingAt = now, lastWateredAt = now - DAY_MILLIS, now = now)
        assertTrue(status.isDueNow)
        assertTrue(status.dueByDrySoil)
    }

    @Test
    fun `reading taken before the last watering is ignored`() {
        val now = System.currentTimeMillis()
        val status = moistureStatus(level = 2, readingAt = now - 2 * DAY_MILLIS, lastWateredAt = now - DAY_MILLIS, now = now)
        assertFalse(status.isDueNow)
    }

    private fun rainTomorrowStatus(daysSinceWatered: Int, isOutdoor: Boolean): WateringStatus {
        val now = System.currentTimeMillis()
        val plant = testPlant(customIntervalDays = 3, lastWateredAt = now - daysSinceWatered * DAY_MILLIS, isOutdoor = isOutdoor)
        val rain = com.tassiolima.regavaranda.data.remote.DayForecast(DateUtils.epochDayOf(now) + 1, 20.0, 12.0, 90, 12.0)
        val w = weather().copy(days = listOf(rain))
        return WateringScheduler.computeStatus(WateringScheduler.computePlan(plant, w, 2.0), plant, now, weather = w)
    }

    @Test
    fun `outdoor plant waits for tomorrow's rain only on its due day`() {
        assertEquals(WateringHold.RAIN_TOMORROW, rainTomorrowStatus(daysSinceWatered = 3, isOutdoor = true).hold)
        assertTrue(rainTomorrowStatus(daysSinceWatered = 4, isOutdoor = true).isDueNow)
        assertTrue(rainTomorrowStatus(daysSinceWatered = 3, isOutdoor = false).isDueNow)
    }
}
