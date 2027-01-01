package com.tassiolima.regavaranda.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenMeteoClientTest {

    private val hour = 3_600L

    /** Resposta no formato de past_days=1: diários com [ontem, hoje, amanhã]. */
    private fun body(times: List<Long>, precip: List<Double>) = """
        {
          "daily": {
            "temperature_2m_max": [18.0, 25.0, 36.0],
            "temperature_2m_min": [10.0, 14.0, 19.0],
            "uv_index_max": [3.0, 6.0, 8.0],
            "precipitation_probability_max": [90, 20, 70],
            "precipitation_sum": [4.0, 0.0, 6.5],
            "daylight_duration": [36000.0, 43200.0, 43200.0],
            "sunshine_duration": [3600.0, 21600.0, 21600.0]
          },
          "hourly": {
            "time": [${times.joinToString(",")}],
            "precipitation": [${precip.joinToString(",")}]
          }
        }
    """.trimIndent()

    @Test
    fun `reads today and the next days, skipping yesterday`() {
        val now = 1_000_000L * hour
        val s = OpenMeteoClient().parse(body(listOf(now), listOf(0.0)), now * 1000)
        assertEquals(25.0, s.maxTempC, 0.0)
        assertEquals(20, s.precipitationProbabilityMax)
        assertEquals(12.0, s.daylightHours, 0.001)
        assertEquals(listOf(25.0, 36.0), s.days.map { it.maxTempC })
        assertEquals(6.5, s.days[1].precipitationMm, 0.0)
        assertEquals(s.days[0].epochDay + 1, s.days[1].epochDay)
    }

    @Test
    fun `sums only past rain within the last 24h`() {
        val now = 1_000_000L * hour
        val times = listOf(now - 30 * hour, now - 5 * hour, now - 2 * hour, now, now + 3 * hour)
        val precip = listOf(9.0, 1.5, 2.0, 0.0, 7.0)
        val s = OpenMeteoClient().parse(body(times, precip), now * 1000)

        assertEquals(3.5, s.rainLast24hMm, 0.0001)
        assertEquals((now - 2 * hour) * 1000, s.lastRainAtMillis)
    }

    @Test
    fun `no rain means no last rain time`() {
        val now = 1_000_000L * hour
        val s = OpenMeteoClient().parse(body(listOf(now - hour, now), listOf(0.0, 0.0)), now * 1000)
        assertEquals(0.0, s.rainLast24hMm, 0.0)
        assertNull(s.lastRainAtMillis)
    }
}
