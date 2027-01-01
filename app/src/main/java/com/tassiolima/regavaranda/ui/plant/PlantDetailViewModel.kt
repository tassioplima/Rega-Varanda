package com.tassiolima.regavaranda.ui.plant

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.local.PlantPhotoEntity
import com.tassiolima.regavaranda.data.local.WateringLogEntity
import com.tassiolima.regavaranda.data.model.HealthState
import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.data.model.SunSpot
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.data.repository.VarandaSettings
import com.tassiolima.regavaranda.di.ServiceLocator
import com.tassiolima.regavaranda.domain.PlantPlanner
import com.tassiolima.regavaranda.domain.PlantWithPlan
import com.tassiolima.regavaranda.domain.SunAdvisor
import com.tassiolima.regavaranda.domain.SunExposureCalculator
import com.tassiolima.regavaranda.domain.SunPath
import com.tassiolima.regavaranda.util.DateUtils
import com.tassiolima.regavaranda.util.ImageUtils
import com.tassiolima.regavaranda.util.PhotoAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PlantCareState(
    val pwp: PlantWithPlan,
    /** Dias (epoch day) em que houve rega registrada. */
    val wateredDays: List<Long>,
    val todayEpochDay: Long,
    val sun: PlantSunState
)

data class PlantSunState(
    /** Horas num dia de céu limpo desta época. Nulo sem direção ou localização. */
    val clearSkyHours: Double?,
    /** De janeiro a dezembro. Nulo quando não há cálculo, como nas horas informadas à mão. */
    val monthlyHours: List<Double>?,
    val isManual: Boolean,
    val hasOrientation: Boolean,
    /** Lugares para onde a planta pode ir e o sol de céu limpo de cada um nesta época. */
    val places: List<Pair<String, Double?>>,
    val advice: String?,
    /** "Área externa, pega chuva", conforme o lugar. */
    val environment: String?,
    val placeSpot: SunSpot
)

class PlantDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val plantRepo = ServiceLocator.plantRepository(application)
    private val photoRepo = ServiceLocator.plantPhotoRepository(application)
    private val settingsRepo = ServiceLocator.settingsRepository(application)
    private val weatherRepo = ServiceLocator.weatherRepository(application)
    private val photoAnalyzer = PhotoAnalyzer(application)

    private val _plant = MutableStateFlow<PlantEntity?>(null)
    val plant: StateFlow<PlantEntity?> = _plant.asStateFlow()

    private val _photos = MutableStateFlow<List<PlantPhotoEntity>>(emptyList())
    val photos: StateFlow<List<PlantPhotoEntity>> = _photos.asStateFlow()

    /** Plano, estado e histórico de rega, com as mesmas regras da Home. */
    private val _care = MutableStateFlow<PlantCareState?>(null)
    val care: StateFlow<PlantCareState?> = _care.asStateFlow()

    private var loadedPlantId: Long = -1

    fun load(plantId: Long) {
        if (loadedPlantId == plantId) return
        loadedPlantId = plantId
        // Observa o banco em vez de ler uma vez: assim edições feitas em outra tela
        // (nome, orientação) aparecem aqui imediatamente ao voltar.
        viewModelScope.launch {
            plantRepo.observePlant(plantId).collectLatest { _plant.value = it }
        }
        viewModelScope.launch {
            photoRepo.observeForPlant(plantId).collectLatest { _photos.value = it }
        }
        viewModelScope.launch {
            combine(
                plantRepo.observePlant(plantId).filterNotNull(),
                settingsRepo.settingsFlow,
                plantRepo.observeWateringLog(),
                plantRepo.observePlants().map { plants -> plants.mapNotNull { it.place } }.distinctUntilChanged(),
                ::buildCareState
            ).collectLatest { _care.value = it }
        }
    }

    private fun buildCareState(plant: PlantEntity, settings: VarandaSettings, log: List<WateringLogEntity>, usedPlaces: List<String>): PlantCareState {
        val now = System.currentTimeMillis()
        val plantLog = log.filter { it.plantId == plant.id }
        val plan = PlantPlanner.buildPlans(
            plants = listOf(plant),
            weather = weatherRepo.cachedToday() ?: WeatherSnapshot.NEUTRAL,
            settings = settings,
            wateringLog = plantLog,
            nowMillis = now
        ).single()
        val today = DateUtils.epochDayOf(now)
        return PlantCareState(
            pwp = plan,
            wateredDays = plantLog.map { DateUtils.epochDayOf(it.wateredAt) },
            todayEpochDay = today,
            sun = buildSunState(plant, settings, usedPlaces, today)
        )
    }

    private fun buildSunState(plant: PlantEntity, settings: VarandaSettings, usedPlaces: List<String>, today: Long): PlantSunState {
        val source = SunExposureCalculator.sourceFor(settings, plant)
        val hours = SunExposureCalculator.clearSkyHours(source, settings.lastLat, today)
        val places = (settings.places.keys + usedPlaces).distinct().sorted().map { place ->
            place to SunExposureCalculator.clearSkyHours(SunExposureCalculator.sourceForPlace(settings, place), settings.lastLat, today)
        }
        val configured = places.mapNotNull { (name, h) -> h?.takeIf { settings.places[name]?.orientation != null }?.let { name to it } }
        return PlantSunState(
            clearSkyHours = hours,
            monthlyHours = if (source.manualHours != null) null else settings.lastLat?.let { SunPath.monthlyHours(source.spot, it, today) },
            isManual = source.manualHours != null,
            hasOrientation = source.spot.orientation != null,
            places = places,
            advice = hours?.let { SunAdvisor.advice(plant.category.sunNeed, it, plant.place, configured.toMap()) },
            environment = settings.places[plant.place]?.environmentLabel,
            placeSpot = settings.places[plant.place] ?: SunSpot()
        )
    }

    fun moveTo(plantId: Long, place: String) {
        viewModelScope.launch { plantRepo.moveTo(plantId, place) }
    }

    /** Cria o lugar e já leva a planta para ele. */
    fun addPlace(plantId: Long, place: String) {
        viewModelScope.launch {
            settingsRepo.setPlace(place, SunSpot())
            plantRepo.moveTo(plantId, place)
        }
    }

    fun editPlace(plantId: Long, place: String, spot: SunSpot) {
        viewModelScope.launch {
            val old = settingsRepo.settingsFlow.first().places[place] ?: SunSpot()
            settingsRepo.setPlace(place, spot)
            // Um ajuste de sol só desta planta venceria o lugar, e a mudança feita aqui não teria efeito.
            if (spot.copy(isIndoor = old.isIndoor) != old) plantRepo.moveTo(plantId, place)
        }
    }

    /** Direção lida na bússola para o lugar onde a planta está. */
    fun setPickedOrientation(plantId: Long, orientation: Orientation) {
        viewModelScope.launch {
            val place = plantRepo.observePlant(plantId).filterNotNull().first().place ?: return@launch
            val spot = settingsRepo.settingsFlow.first().places[place] ?: SunSpot()
            editPlace(plantId, place, spot.copy(orientation = orientation))
        }
    }

    fun markWatered(plantId: Long) {
        viewModelScope.launch { plantRepo.markWatered(plantId, System.currentTimeMillis()) }
    }

    fun undoWatering(plantId: Long) {
        viewModelScope.launch { plantRepo.undoLastWatering(plantId, DateUtils.todayEpochDay()) }
    }

    fun markFertilized(plantId: Long) {
        viewModelScope.launch { plantRepo.markFertilized(plantId, System.currentTimeMillis()) }
    }

    /** No escopo do app porque a tela fecha em seguida, o que cancelaria o viewModelScope no meio. */
    fun deletePlant(plant: PlantEntity) {
        ServiceLocator.appScope.launch {
            plantRepo.deletePlant(plant)
            // Fotos/chat/regas caem via FK CASCADE no banco; os JPEGs precisam ser removidos à mão.
            withContext(Dispatchers.IO) {
                runCatching { ImageUtils.photosDir(getApplication(), plant.id).deleteRecursively() }
            }
        }
    }

    fun prepareNewPhotoFile(context: Context, plantId: Long): Pair<File, Uri> {
        val file = ImageUtils.newPhotoFile(context, plantId)
        val uri = ImageUtils.uriForFile(context, file)
        return file to uri
    }

    fun onPhotoCaptured(plantId: Long, file: File) {
        // Escopo do app: sair da tela não pode cancelar a análise e deixar a foto presa em "Analisando".
        ServiceLocator.appScope.launch { saveAndAnalyze(plantId, file) }
    }

    fun onGalleryPhotoPicked(context: Context, plantId: Long, uri: Uri) {
        ServiceLocator.appScope.launch {
            val file = ImageUtils.newPhotoFile(context, plantId)
            val copied = withContext(Dispatchers.IO) { ImageUtils.copyUriToFile(context, uri, file) }
            if (!copied) return@launch
            saveAndAnalyze(plantId, file)
        }
    }

    private suspend fun saveAndAnalyze(plantId: Long, file: File) {
        withContext(Dispatchers.IO) { ImageUtils.normalizeInPlace(file) }
        val photo = PlantPhotoEntity(
            plantId = plantId,
            filePath = file.absolutePath,
            takenAt = System.currentTimeMillis()
        )
        photoAnalyzer.analyze(photoRepo.insert(photo))
    }

    fun analyze(photoId: Long) {
        ServiceLocator.appScope.launch { photoAnalyzer.analyze(photoId) }
    }

    fun confirmHealth(photo: PlantPhotoEntity, state: HealthState) {
        viewModelScope.launch { photoRepo.update(photo.copy(confirmedHealth = state)) }
    }

    fun deletePhoto(photo: PlantPhotoEntity) {
        viewModelScope.launch {
            photoRepo.delete(photo)
            runCatching { File(photo.filePath).delete() }
        }
    }

    fun recordMoistureReading(level: Int) {
        val current = _plant.value ?: return
        viewModelScope.launch {
            plantRepo.recordMoistureReading(current.id, level, System.currentTimeMillis())
        }
    }
}
