package com.tassiolima.regavaranda.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.tassiolima.regavaranda.data.model.SunSpot
import com.tassiolima.regavaranda.domain.SunPath
import com.tassiolima.regavaranda.ui.components.ChipChoice
import com.tassiolima.regavaranda.ui.components.LabeledRow
import com.tassiolima.regavaranda.ui.components.OrientationPicker
import com.tassiolima.regavaranda.ui.components.SectionCard
import com.tassiolima.regavaranda.ui.plant.formatSunHours
import com.tassiolima.regavaranda.util.DateUtils

data class PlaceRow(val name: String, val spot: SunSpot, val plantCount: Int)

/** Direção e obstáculos de um lugar: o bastante para saber o sol dele em cada época. */
@Composable
fun SunSpotEditor(spot: SunSpot, onChange: (SunSpot) -> Unit, onOpenCompass: () -> Unit) {
    OrientationPicker(spot.orientation, { onChange(spot.copy(orientation = it)) }, onOpenCompass)
    LabeledRow(title = "Prédio ou muro em frente", description = "Tapa o sol baixo, principalmente no inverno.") {
        Switch(checked = spot.lowSunBlocked, onCheckedChange = { onChange(spot.copy(lowSunBlocked = it)) })
    }
    if (spot.isIndoor != true) {
        val rain = if (spot.isIndoor == false) "a chuva e " else ""
        LabeledRow(title = "Coberto em cima", description = "Telhado ou outra varanda tapa ${rain}o sol alto do verão.") {
            Switch(checked = spot.highSunBlocked, onCheckedChange = { onChange(spot.copy(highSunBlocked = it)) })
        }
    }
}

/** Tudo de um lugar: área interna ou externa, direção e obstáculos. */
@Composable
fun PlaceEditor(spot: SunSpot, onChange: (SunSpot) -> Unit, onOpenCompass: () -> Unit) {
    ChipChoice(
        listOf(true, false),
        spot.isIndoor,
        label = { if (it) "Área interna" else "Área externa" },
        onSelect = { onChange(spot.copy(isIndoor = it)) }
    )
    SunSpotEditor(spot, onChange, onOpenCompass)
}

@Composable
fun NewPlaceField(existing: List<String>, onAdd: (String) -> Unit) {
    var newName by rememberSaveable { mutableStateOf("") }
    val name = newName.trim()
    val canAdd = name.isNotEmpty() && existing.none { it.equals(name, ignoreCase = true) }
    val add = {
        onAdd(name)
        newName = ""
    }
    OutlinedTextField(
        value = newName,
        onValueChange = { newName = it },
        label = { Text("Novo lugar") },
        placeholder = { Text("Varanda de trás") },
        trailingIcon = {
            IconButton(onClick = add, enabled = canAdd) { Icon(Icons.Filled.Add, contentDescription = "Adicionar lugar") }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (canAdd) add() }),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun PlacesCard(
    places: List<PlaceRow>,
    latitude: Double?,
    onChange: (String, SunSpot) -> Unit,
    onRemove: (String) -> Unit,
    onOpenCompass: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    SectionCard(
        title = "Lugares",
        description = "Diga se cada lugar é interno ou externo e para onde está virado. Ao mudar uma planta de " +
            "lugar, o sol e a rega dela se ajustam."
    ) {
        places.forEach { place ->
            val isOpen = expanded == place.name
            LabeledRow(title = place.name, description = placeSummary(place, latitude)) {
                TextButton(onClick = { expanded = if (isOpen) null else place.name }) { Text(if (isOpen) "Fechar" else "Editar") }
            }
            if (isOpen) {
                PlaceEditor(place.spot, { onChange(place.name, it) }, { onOpenCompass(place.name) })
                if (place.plantCount == 0) {
                    TextButton(onClick = { onRemove(place.name) }) { Text("Remover lugar") }
                }
            }
            HorizontalDivider()
        }
        NewPlaceField(existing = places.map { it.name }) { name ->
            onChange(name, SunSpot())
            expanded = name
        }
    }
}

private fun placeSummary(place: PlaceRow, latitude: Double?): String {
    val environment = place.spot.environmentLabel?.let { "$it\n" }.orEmpty()
    val orientation = place.spot.orientation
        ?: return environment + if (place.spot.isIndoor == true) "Sem direção da janela" else "Sem direção: usa a da varanda principal"
    val hours = latitude?.let { SunPath.clearSkyHours(place.spot, it, DateUtils.todayEpochDay()) }
    return environment + orientation.label + (hours?.let { " · ${formatSunHours(it)} de sol nesta época" } ?: "")
}
