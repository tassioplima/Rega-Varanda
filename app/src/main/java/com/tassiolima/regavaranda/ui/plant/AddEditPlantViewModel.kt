package com.tassiolima.regavaranda.ui.plant

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.data.model.PlantCategory
import com.tassiolima.regavaranda.data.model.SunSpot
import com.tassiolima.regavaranda.di.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddEditPlantUiState(
    val plantId: Long = 0,
    val name: String = "",
    val category: PlantCategory = PlantCategory.OUTRA,
    val customIntervalDays: String = "",
    val notes: String = "",
    val hasCustomLocation: Boolean = false,
    val orientationOverride: Orientation? = null,
    val sunHoursOverride: String = "",
    val isOutdoor: Boolean = false,
    val place: String = "",
    val placeSuggestions: List<String> = DEFAULT_PLACES,
    val places: Map<String, SunSpot> = emptyMap(),
    val showNameError: Boolean = false,
    val isSaved: Boolean = false
) {
    /** Quando o lugar já diz se é interno ou externo, a chuva segue o lugar. */
    val placeEnvironment: String? get() = places[place.trim()]?.environmentLabel
}

private val DEFAULT_PLACES = listOf("Varanda", "Sala", "Cozinha", "Quarto", "Quintal")

class AddEditPlantViewModel(application: Application) : AndroidViewModel(application) {

    private val plantRepo = ServiceLocator.plantRepository(application)

    private val _uiState = MutableStateFlow(AddEditPlantUiState())
    val uiState: StateFlow<AddEditPlantUiState> = _uiState.asStateFlow()

    private var isLoaded = false

    init {
        viewModelScope.launch {
            val used = plantRepo.observePlants().first().mapNotNull { it.place }
            val saved = ServiceLocator.settingsRepository(application).settingsFlow.first().places
            _uiState.update { it.copy(places = saved, placeSuggestions = (saved.keys + used + DEFAULT_PLACES).distinct()) }
        }
    }

    fun load(plantId: Long) {
        // A tela chama de novo ao voltar da bússola; recarregar apagaria o que ainda não foi salvo.
        if (plantId == 0L || isLoaded) return
        isLoaded = true
        viewModelScope.launch {
            plantRepo.getPlant(plantId)?.let { plant ->
                _uiState.value = _uiState.value.copy(
                    plantId = plant.id,
                    name = plant.name,
                    category = plant.category,
                    customIntervalDays = plant.customIntervalDays?.toString() ?: "",
                    notes = plant.notes,
                    hasCustomLocation = plant.orientationOverride != null || plant.sunHoursOverride != null,
                    orientationOverride = plant.orientationOverride,
                    sunHoursOverride = plant.sunHoursOverride?.toString() ?: "",
                    isOutdoor = plant.isOutdoor,
                    place = plant.place.orEmpty()
                )
            }
        }
    }

    fun onNameChange(value: String) {
        _uiState.value = _uiState.value.copy(name = value, showNameError = false)
    }

    fun onCategoryChange(value: PlantCategory) {
        _uiState.value = _uiState.value.copy(category = value)
    }

    fun onCustomIntervalChange(value: String) {
        _uiState.value = _uiState.value.copy(customIntervalDays = value.filter { it.isDigit() })
    }

    fun onNotesChange(value: String) {
        _uiState.value = _uiState.value.copy(notes = value)
    }

    fun onHasCustomLocationChange(value: Boolean) {
        _uiState.value = _uiState.value.copy(
            hasCustomLocation = value,
            orientationOverride = if (value) _uiState.value.orientationOverride else null,
            sunHoursOverride = if (value) _uiState.value.sunHoursOverride else ""
        )
    }

    fun onPlaceChange(value: String) {
        _uiState.value = _uiState.value.copy(place = value)
    }

    fun onOutdoorChange(value: Boolean) {
        _uiState.value = _uiState.value.copy(isOutdoor = value)
    }

    fun onOrientationOverrideChange(value: Orientation) {
        _uiState.value = _uiState.value.copy(orientationOverride = value)
    }

    fun onSunHoursOverrideChange(value: String) {
        _uiState.value = _uiState.value.copy(sunHoursOverride = value.filter { it.isDigit() || it == '.' || it == ',' })
    }

    fun save() {
        val state = _uiState.value
        if (state.name.isBlank()) {
            _uiState.value = state.copy(showNameError = true)
            return
        }
        viewModelScope.launch {
            val plant = PlantEntity(
                id = state.plantId,
                name = state.name.trim(),
                category = state.category,
                customIntervalDays = state.customIntervalDays.toIntOrNull()?.takeIf { it > 0 },
                notes = state.notes.trim(),
                createdAt = System.currentTimeMillis(),
                orientationOverride = if (state.hasCustomLocation) state.orientationOverride else null,
                sunHoursOverride = if (state.hasCustomLocation) state.sunHoursOverride.replace(',', '.').toFloatOrNull() else null,
                isOutdoor = state.isOutdoor,
                place = state.place.trim().takeIf { it.isNotEmpty() }
            )
            val existing = if (state.plantId != 0L) plantRepo.getPlant(state.plantId) else null
            plantRepo.savePlant(existing?.copy(
                name = plant.name,
                category = plant.category,
                customIntervalDays = plant.customIntervalDays,
                notes = plant.notes,
                orientationOverride = plant.orientationOverride,
                sunHoursOverride = plant.sunHoursOverride,
                isOutdoor = plant.isOutdoor,
                place = plant.place
            ) ?: plant)
            _uiState.value = state.copy(isSaved = true)
        }
    }
}
