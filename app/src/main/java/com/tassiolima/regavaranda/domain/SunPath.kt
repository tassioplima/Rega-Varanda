package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.data.model.SunSpot
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Horas de sol direto com céu limpo, pela posição do sol ao longo do dia. É o que faz a mesma
 * varanda receber sol no verão e não no inverno: muda a altura do sol e o arco que ele percorre.
 */
object SunPath {
    private const val AXIAL_TILT = 23.44
    private const val STEP_DEGREES = 1
    private const val HOURS_PER_DEGREE = 24.0 / 360

    /** Rente ao horizonte ou de raspão na parede a luz quase não chega à planta. */
    private const val MIN_ELEVATION = 3.0
    private const val MIN_FRONTAL = 0.1

    /** Alturas aproximadas: um prédio do outro lado da rua e a laje da varanda de cima. */
    private const val LOW_SUN_LIMIT = 30.0
    private const val HIGH_SUN_LIMIT = 60.0

    fun clearSkyHours(spot: SunSpot, latitude: Double, epochDay: Long): Double? {
        val orientation = spot.orientation ?: return null
        val lat = latitude.toRadians()
        val dayOfYear = LocalDate.ofEpochDay(epochDay).dayOfYear
        val declination = (AXIAL_TILT * sin(2 * PI * (284 + dayOfYear) / 365)).toRadians()
        val lit = (-180 until 180 step STEP_DEGREES).count { degrees ->
            isLit(spot, orientation, lat, declination, hourAngle = degrees.toDouble().toRadians())
        }
        return lit * STEP_DEGREES * HOURS_PER_DEGREE
    }

    private fun isLit(spot: SunSpot, orientation: Orientation, lat: Double, declination: Double, hourAngle: Double): Boolean {
        val elevation = asin(sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(hourAngle))
        if (elevation < MIN_ELEVATION.toRadians()) return false
        // Azimute a partir do norte, no sentido da bússola.
        val azimuth = PI + atan2(sin(hourAngle), cos(hourAngle) * sin(lat) - tan(declination) * cos(lat))
        val frontal = cos(azimuth - orientation.centerDegrees.toDouble().toRadians())
        if (frontal < MIN_FRONTAL) return false
        if (spot.lowSunBlocked && elevation < LOW_SUN_LIMIT.toRadians()) return false
        // Altura do sol vista de lado, no plano perpendicular à fachada: é ela que decide a sombra da cobertura.
        val profile = atan2(tan(elevation), frontal)
        return !(spot.highSunBlocked && profile > HIGH_SUN_LIMIT.toRadians())
    }

    /** Uma medida por mês, no dia 21, que pega os solstícios. O mês atual usa o próprio [epochDay]. */
    fun monthlyHours(spot: SunSpot, latitude: Double, epochDay: Long): List<Double>? {
        val today = LocalDate.ofEpochDay(epochDay)
        return (1..12).map { month ->
            val day = if (month == today.monthValue) today else LocalDate.of(today.year, month, 21)
            clearSkyHours(spot, latitude, day.toEpochDay()) ?: return null
        }
    }

    private fun Double.toRadians() = this * PI / 180
}
