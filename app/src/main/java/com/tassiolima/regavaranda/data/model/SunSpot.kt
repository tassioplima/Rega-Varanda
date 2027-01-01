package com.tassiolima.regavaranda.data.model

/** O que define o sol e a chuva que um lugar recebe: a direção, o que fica no caminho da luz e se é dentro de casa. */
data class SunSpot(
    val orientation: Orientation? = null,
    /** Prédio, muro ou árvore em frente: tapa o sol baixo, o do inverno e o do começo e fim do dia. */
    val lowSunBlocked: Boolean = false,
    /** Telhado ou outra varanda em cima: tapa o sol alto, o do meio do dia no verão. */
    val highSunBlocked: Boolean = false,
    /** Área interna ou externa. Nulo enquanto não se disser. */
    val isIndoor: Boolean? = null
) {
    /** Nulo sem saber se é interno: aí vale o que está marcado em cada planta. */
    val catchesRain: Boolean? get() = isIndoor?.let { !it && !highSunBlocked }

    val environmentLabel: String? get() = when {
        isIndoor == null -> null
        isIndoor -> "Área interna, sem chuva"
        highSunBlocked -> "Área externa coberta, sem chuva"
        else -> "Área externa, pega chuva"
    }
}
