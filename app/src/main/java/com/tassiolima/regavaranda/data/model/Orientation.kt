package com.tassiolima.regavaranda.data.model

/**
 * northernSunFactor = fração aproximada da luz do dia em que uma fachada voltada para essa
 * direção recebe sol direto no hemisfério norte (ex.: Portugal), onde o Sul recebe o máximo.
 * Use [sunFactor], que considera a latitude.
 */
enum class Orientation(val label: String, private val northernSunFactor: Double) {
    NORTE("Norte", 0.15),
    NORDESTE("Nordeste", 0.35),
    LESTE("Leste", 0.55),
    SUDESTE("Sudeste", 0.75),
    SUL("Sul", 0.95),
    SUDOESTE("Sudoeste", 0.85),
    OESTE("Oeste", 0.60),
    NOROESTE("Noroeste", 0.30);

    /** Centro da direção em graus, no sentido da bússola (Norte = 0°). */
    val centerDegrees: Int get() = ordinal * 45

    /** A mesma direção com norte e sul trocados: no hemisfério sul, o sol passa pelo norte. */
    private val mirrored: Orientation get() = entries[(entries.size + 4 - ordinal) % entries.size]

    /**
     * Fração de sol direto nesta latitude. Fora dos trópicos vale o valor do hemisfério; entre eles
     * o sol passa quase a pino, então norte e sul se aproximam aos poucos. Sem latitude, usa o norte.
     */
    fun sunFactor(latitude: Double? = null): Double {
        val north = if (latitude == null) 1.0 else ((latitude / TROPIC_LATITUDE).coerceIn(-1.0, 1.0) + 1) / 2
        return northernSunFactor * north + mirrored.northernSunFactor * (1 - north)
    }

    companion object {
        private const val TROPIC_LATITUDE = 23.4

        fun nearestTo(degrees: Float): Orientation {
            val normalized = ((degrees % 360) + 360) % 360
            return entries.minBy { orientation ->
                val diff = kotlin.math.abs(normalized - orientation.centerDegrees)
                minOf(diff, 360f - diff)
            }
        }
    }
}
