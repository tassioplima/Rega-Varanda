package com.tassiolima.regavaranda.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class TripDay(val date: LocalDate, val plants: List<PlantWithPlan>)

/** Monta a lista de regas de um período, para entregar a quem vai cuidar das plantas. */
object TripPlanner {

    private val locale = Locale.forLanguageTag("pt-BR")
    private val shortDate = DateTimeFormatter.ofPattern("EEE, d/MM", locale)
    private val longDate = DateTimeFormatter.ofPattern("d 'de' MMMM", locale)

    /**
     * Supõe que o dono rega tudo no prazo até viajar. Depois usa o intervalo-base de cada planta,
     * porque o clima de daqui a uma ou duas semanas não é confiável.
     */
    fun plan(plants: List<PlantWithPlan>, start: LocalDate, end: LocalDate, today: LocalDate): List<TripDay> {
        val byDay = sortedMapOf<LocalDate, MutableList<PlantWithPlan>>()
        plants.forEach { pwp ->
            val interval = WateringScheduler.baseIntervalDays(pwp.plant).toLong()
            var next = today.plusDays(if (pwp.status.isDueNow) 0L else pwp.status.daysUntilNext.toLong())
            while (next < start) next = next.plusDays(interval)
            while (next <= end) {
                byDay.getOrPut(next) { mutableListOf() } += pwp
                next = next.plusDays(interval)
            }
        }
        return byDay.map { (date, list) -> TripDay(date, list) }
    }

    fun dayLabel(date: LocalDate): String = date.format(shortDate).replaceFirstChar { it.uppercase() }

    fun periodLabel(start: LocalDate, end: LocalDate): String = "${start.format(longDate)} a ${end.format(longDate)}"

    fun shareText(days: List<TripDay>, start: LocalDate, end: LocalDate): String = buildString {
        appendLine("🌱 Regas de ${periodLabel(start, end)}")
        appendLine()
        if (days.isEmpty()) appendLine("Nenhuma planta precisa de água nesse período.")
        days.forEach { day ->
            appendLine("${dayLabel(day.date)}:")
            day.plants.forEach { pwp -> appendLine("  ☐ ${nameWithPlace(pwp)}") }
        }
        val plants = days.flatMap { it.plants }.distinctBy { it.plant.id }
        if (plants.isNotEmpty()) {
            appendLine()
            appendLine("Cuidados:")
            plants.forEach { pwp ->
                append("• ${pwp.plant.name}: ${pwp.plant.category.careTip}")
                if (pwp.plant.notes.isNotBlank()) append(" ${pwp.plant.notes}")
                appendLine()
            }
            appendLine()
            appendLine("Em dias muito quentes, confira a terra: se estiver seca, regue antes do dia marcado.")
        }
    }.trim()

    private fun nameWithPlace(pwp: PlantWithPlan): String =
        pwp.plant.name + (pwp.plant.place?.let { " ($it)" } ?: "")
}
