package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.model.SunNeed

/** Compara o sol que a planta recebe nesta época com o que o tipo dela pede. */
object SunAdvisor {
    private const val MIN_GAIN_HOURS = 1.0

    private fun idealHours(need: SunNeed): ClosedFloatingPointRange<Double> = when (need) {
        SunNeed.SOL_PLENO -> 5.0..24.0
        SunNeed.MEIA_SOMBRA -> 2.0..6.0
        SunNeed.SOMBRA -> 0.0..2.0
    }

    /** [hoursByPlace]: sol de céu limpo nesta época em cada lugar com direção definida. */
    fun advice(need: SunNeed, hours: Double, currentPlace: String?, hoursByPlace: Map<String, Double>): String {
        val ideal = idealHours(need)
        val likes = "O tipo dela prefere " + when (need) {
            SunNeed.SOL_PLENO -> "sol pleno"
            SunNeed.MEIA_SOMBRA -> "meia-sombra"
            SunNeed.SOMBRA -> "sombra"
        }
        if (hours in ideal) return "$likes, e este lugar combina com ela nesta época."
        fun distance(h: Double) = maxOf(ideal.start - h, h - ideal.endInclusive, 0.0)
        val better = hoursByPlace.filterKeys { it != currentPlace }
            .minByOrNull { distance(it.value) }
            ?.takeIf { distance(hours) - distance(it.value) >= MIN_GAIN_HOURS }
        val problem = if (hours < ideal.start) "aqui pega pouco sol nesta época" else "aqui pega sol demais nesta época"
        return "$likes, e $problem." + (better?.let { " ${it.key} seria melhor agora." } ?: "")
    }
}
