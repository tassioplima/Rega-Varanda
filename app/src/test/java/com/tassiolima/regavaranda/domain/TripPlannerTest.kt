package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.model.PlantCategory
import com.tassiolima.regavaranda.data.remote.DayForecast
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.notifications.AutoBackupWorker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TripPlannerTest {

    private val today = LocalDate.of(2027, 1, 1)

    private fun pwp(id: Long, interval: Int, due: Boolean, daysUntilNext: Int = 0, place: String? = null) = PlantWithPlan(
        plant = PlantEntity(
            id = id, name = "Planta $id", category = PlantCategory.OUTRA, customIntervalDays = interval, createdAt = 0, place = place
        ),
        plan = WateringPlan(1, interval, "", BaseIntervalSource.MANUAL),
        status = WateringStatus(isDueNow = due, timesRemainingToday = 0, daysUntilNext = daysUntilNext),
        sunExposure = SunExposure(3.0, null, false)
    )

    @Test
    fun `keeps the rhythm from today through the trip`() {
        // Hoje (1), depois 4, 7, 10 de janeiro; a viagem vai de 3 a 9.
        val days = TripPlanner.plan(listOf(pwp(1, interval = 3, due = true)), today.plusDays(2), today.plusDays(8), today)
        assertEquals(listOf(4, 7), days.map { it.date.dayOfMonth })
    }

    @Test
    fun `groups plants of the same day and names the place in the message`() {
        val plants = listOf(pwp(1, 2, due = false, daysUntilNext = 2, place = "Sala"), pwp(2, 5, due = false, daysUntilNext = 2))
        val start = today.plusDays(2)
        val days = TripPlanner.plan(plants, start, start, today)
        assertEquals(2, days.single().plants.size)
        assertTrue(TripPlanner.shareText(days, start, start).contains("Planta 1 (Sala)"))
    }

    @Test
    fun `alerts on frost and heat but not on mild days`() {
        val day = today.toEpochDay()
        fun weather(max: Double, min: Double) =
            WeatherSnapshot.NEUTRAL.copy(days = listOf(DayForecast(day + 1, max, min, 0, 0.0)))
        assertEquals("Risco de geada", WeatherAlert.tomorrow(weather(9.0, 0.0), day)?.title)
        assertEquals("Calor forte a caminho", WeatherAlert.upcoming(weather(38.0, 22.0), day)?.title)
        assertNull(WeatherAlert.upcoming(weather(24.0, 14.0), day))
    }

    @Test
    fun `auto backup cleanup keeps the newest four and never touches other files`() {
        val auto = (1..6).map { "${AutoBackupWorker.PREFIX}2027-01-0${it}_080000.zip" }
        val deleted = AutoBackupWorker.backupsToDelete(auto + "regavaranda_backup_2026.zip" + "ferias.jpg")
        assertEquals(auto.take(2).toSet(), deleted.toSet())
    }
}
