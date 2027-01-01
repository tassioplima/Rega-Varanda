package com.tassiolima.regavaranda.ui.plant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.data.model.PlantCategory
import com.tassiolima.regavaranda.ui.components.ChipChoice
import com.tassiolima.regavaranda.ui.components.LabeledRow
import com.tassiolima.regavaranda.ui.components.OrientationPicker
import com.tassiolima.regavaranda.ui.components.SectionCard
import com.tassiolima.regavaranda.ui.components.SupportingText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditPlantScreen(
    plantId: Long,
    onBack: () -> Unit,
    onOpenCompass: () -> Unit,
    pickedOrientationName: String?,
    onPickedOrientationConsumed: () -> Unit,
    viewModel: AddEditPlantViewModel = viewModel()
) {
    LaunchedEffect(plantId) { viewModel.load(plantId) }

    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(state.isSaved) {
        if (state.isSaved) onBack()
    }

    LaunchedEffect(pickedOrientationName) {
        pickedOrientationName?.let { name ->
            Orientation.entries.firstOrNull { it.name == name }?.let(viewModel::onOrientationOverrideChange)
            onPickedOrientationConsumed()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (plantId == 0L) "Nova planta" else "Editar planta") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::onNameChange,
                    label = { Text("Nome da planta") },
                    isError = state.showNameError,
                    supportingText = if (state.showNameError) {
                        { Text("Dê um nome para salvar a planta.") }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                SectionCard(title = "Tipo de planta") {
                    ChipChoice(
                        PlantCategory.entries,
                        state.category,
                        label = { "${it.emoji} ${it.label}" },
                        onSelect = viewModel::onCategoryChange
                    )
                    SupportingText(state.category.careTip)
                }
            }

            item {
                SectionCard(title = "Rega") {
                    OutlinedTextField(
                        value = state.customIntervalDays,
                        onValueChange = viewModel::onCustomIntervalChange,
                        label = { Text("Regar a cada quantos dias?") },
                        placeholder = { Text("${state.category.baseWateringDays}") },
                        supportingText = { Text("Deixe vazio para usar o intervalo recomendado.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LabeledRow(
                        title = "Pega chuva",
                        description = state.placeEnvironment?.let { "Segue o lugar. ${state.place.trim()}: ${it.lowercase()}." }
                            ?: "Quando chover o suficiente, a chuva conta como rega."
                    ) {
                        Switch(
                            checked = state.places[state.place.trim()]?.catchesRain ?: state.isOutdoor,
                            onCheckedChange = viewModel::onOutdoorChange,
                            enabled = state.placeEnvironment == null
                        )
                    }
                }
            }

            item {
                SectionCard(title = "Lugar", description = "O sol da planta vem do lugar dela. A direção de cada lugar se escolhe na tela da planta ou em Ajustes.") {
                    ChipChoice(
                        state.placeSuggestions,
                        state.place,
                        label = { it },
                        onSelect = { viewModel.onPlaceChange(if (it == state.place) "" else it) }
                    )
                    OutlinedTextField(
                        value = state.place,
                        onValueChange = viewModel::onPlaceChange,
                        label = { Text("Outro lugar (opcional)") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LabeledRow(
                        title = "Sol só desta planta",
                        description = "Para quando ela está virada para um lado diferente do resto do lugar."
                    ) {
                        Switch(checked = state.hasCustomLocation, onCheckedChange = viewModel::onHasCustomLocationChange)
                    }
                    if (state.hasCustomLocation) {
                        OrientationPicker(state.orientationOverride, viewModel::onOrientationOverrideChange, onOpenCompass)
                        OutlinedTextField(
                            value = state.sunHoursOverride,
                            onValueChange = viewModel::onSunHoursOverrideChange,
                            label = { Text("Horas de sol direto (opcional)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = state.notes,
                    onValueChange = viewModel::onNotesChange,
                    label = { Text("Observações e cuidados especiais") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
            }

            item {
                Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth()) { Text("Salvar") }
            }
        }
    }
}
