package com.tassiolima.regavaranda.ui.plant

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tassiolima.regavaranda.data.model.SunSpot
import com.tassiolima.regavaranda.ui.components.ChipChoice
import com.tassiolima.regavaranda.ui.components.SectionCard
import com.tassiolima.regavaranda.ui.components.SupportingText
import com.tassiolima.regavaranda.ui.settings.NewPlaceField
import com.tassiolima.regavaranda.ui.settings.PlaceEditor
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val PtBr = Locale.forLanguageTag("pt-BR")

fun formatSunHours(hours: Double): String = if (hours in 0.01..0.5) "menos de 1h" else "${hours.roundToInt()}h"

/** O que está aberto para preencher no cartão do lugar. */
enum class PlaceForm { CLOSED, EDIT, NEW }

/** Quanto sol a planta pega onde está, como isso muda no ano e para onde ela pode ir. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SunCard(
    state: PlantCareState,
    form: PlaceForm,
    onFormChange: (PlaceForm) -> Unit,
    onMove: (String) -> Unit,
    onAddPlace: (String) -> Unit,
    onEditPlace: (String, SunSpot) -> Unit,
    onOpenCompass: () -> Unit
) {
    val sun = state.sun
    val currentPlace = state.pwp.plant.place
    val isEditing = form == PlaceForm.EDIT
    SectionCard(title = "Lugar e sol") {
        currentPlace?.let { place ->
            Text(
                sun.environment?.let { "$place · $it" } ?: "$place · toque em Editar e diga se é área interna ou externa",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (sun.clearSkyHours != null) {
            Text("Sol hoje: ${formatSunHours(state.pwp.sunExposure.estimatedSunHours)}", style = MaterialTheme.typography.headlineSmall)
            SupportingText(
                if (sun.isManual) {
                    "Já descontando as nuvens das ${formatSunHours(sun.clearSkyHours)} que você informou. Para ver como " +
                        "o sol muda no ano, apague essas horas e use a direção."
                } else {
                    "Já descontando as nuvens. Com céu limpo, seriam ${formatSunHours(sun.clearSkyHours)} nesta época."
                }
            )
            sun.monthlyHours?.let { SunYear(it, LocalDate.ofEpochDay(state.todayEpochDay).monthValue) }
            sun.advice?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        } else {
            SupportingText(
                if (sun.hasOrientation) {
                    "Permita a localização no Início para calcular o sol desta planta."
                } else {
                    "Diga onde ela fica e para onde o lugar está virado para calcular o sol desta planta."
                }
            )
        }
        if (sun.places.isNotEmpty()) {
            Text(if (currentPlace == null) "Onde ela fica?" else "Mudou de lugar?", style = MaterialTheme.typography.titleSmall)
            ChipChoice(
                sun.places,
                sun.places.firstOrNull { it.first == currentPlace },
                label = { (name, hours) -> name + (hours?.let { " · ${formatSunHours(it)}" } ?: "") },
                onSelect = { (name, _) ->
                    if (name != currentPlace) {
                        onFormChange(PlaceForm.CLOSED)
                        onMove(name)
                    }
                }
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            currentPlace?.let { place ->
                FilledTonalButton(onClick = { onFormChange(if (isEditing) PlaceForm.CLOSED else PlaceForm.EDIT) }) {
                    Text(if (isEditing) "Fechar" else "Editar $place", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val isAdding = form == PlaceForm.NEW
            TextButton(onClick = { onFormChange(if (isAdding) PlaceForm.CLOSED else PlaceForm.NEW) }) {
                Text(if (isAdding) "Cancelar" else "Novo lugar")
            }
        }
        if (form == PlaceForm.NEW) {
            NewPlaceField(existing = sun.places.map { it.first }) { name ->
                onAddPlace(name)
                onFormChange(PlaceForm.EDIT)
            }
        }
        if (isEditing && currentPlace != null) {
            SupportingText("O que você mudar aqui vale para todas as plantas deste lugar.")
            PlaceEditor(sun.placeSpot, { onEditPlace(currentPlace, it) }, onOpenCompass)
        }
    }
}

/** Horas de sol de céu limpo em cada mês, com o mês atual em destaque. */
@Composable
private fun SunYear(hours: List<Double>, currentMonth: Int) {
    val best = hours.indices.maxBy { hours[it] }
    val worst = hours.indices.minBy { hours[it] }
    fun monthName(index: Int) = Month.of(index + 1).getDisplayName(TextStyle.FULL, PtBr)
    val summary = if ((hours[best] - hours[worst]) < 1) {
        "O sol aqui quase não muda ao longo do ano."
    } else {
        "Mais sol em ${monthName(best)} (${formatSunHours(hours[best])}), menos em ${monthName(worst)} (${formatSunHours(hours[worst])})."
    }
    val scale = maxOf(hours[best], 1.0)
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clearAndSetSemantics { contentDescription = summary }
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            hours.forEachIndexed { index, value ->
                val color = if (index + 1 == currentMonth) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().height((4 + 60 * value / scale).dp).background(color, RoundedCornerShape(6.dp))
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            hours.indices.forEach { index ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(monthName(index).take(1).uppercase(), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        SupportingText(summary)
    }
}
