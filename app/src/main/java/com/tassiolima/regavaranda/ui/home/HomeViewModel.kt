package com.tassiolima.regavaranda.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.local.PlantPhotoEntity
import com.tassiolima.regavaranda.data.local.WateringLogEntity
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.data.repository.VarandaSettings
import com.tassiolima.regavaranda.di.ServiceLocator
import com.tassiolima.regavaranda.domain.PlantCareAdvisor
import com.tassiolima.regavaranda.domain.PlantPlanner
import com.tassiolima.regavaranda.domain.PlantWithPlan
import com.tassiolima.regavaranda.domain.SunExposure
import com.tassiolima.regavaranda.domain.SunExposureCalculator
import com.tassiolima.regavaranda.util.DateUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    /** Falso só até a primeira leitura do banco, para não piscar o aviso de varanda vazia. */
    val isReady: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasLocationPermission: Boolean = true,
    val isOrientationSet: Boolean = true,
    /** Nulo sem previsão de hoje; as plantas continuam aparecendo pelo intervalo-base. */
    val weather: WeatherSnapshot? = null,
    val sunExposure: SunExposure? = null,
    val due: List<PlantWithPlan> = emptyList(),
    val upToDate: List<PlantWithPlan> = emptyList(),
    val dailyTips: List<String> = emptyList(),
    val todayEpochDay: Long = 0,
    val errorMessage: String? = null
)

private data class CoreState(
    val settings: VarandaSettings,
    val plants: List<PlantEntity>,
    val weather: WeatherSnapshot?,
    val refreshing: Boolean,
    val error: String?
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val plantRepo = ServiceLocator.plantRepository(application)
    private val photoRepo = ServiceLocator.plantPhotoRepository(application)
    private val settingsRepo = ServiceLocator.settingsRepository(application)
    private val locationProvider = ServiceLocator.locationProvider(application)
    private val weatherRepo = ServiceLocator.weatherRepository(application)

    private val weatherFlow = MutableStateFlow(weatherRepo.cachedToday())
    private val refreshingFlow = MutableStateFlow(false)
    private val errorFlow = MutableStateFlow<String?>(null)
    private var refreshJob: Job? = null

    /** Re-emite a cada minuto para o estado das plantas virar sozinho à meia-noite. */
    private val minuteTicker = flow {
        while (true) {
            emit(Unit)
            delay(60_000)
        }
    }

    private val coreState = combine(
        settingsRepo.settingsFlow,
        plantRepo.observePlants(),
        weatherFlow,
        refreshingFlow,
        errorFlow
    ) { settings, plants, weather, refreshing, error ->
        CoreState(settings, plants, weather, refreshing, error)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        coreState,
        plantRepo.observeWateringLog(),
        photoRepo.observeAll(),
        minuteTicker
    ) { core, wateringLog, photos, _ ->
        buildUiState(core, wateringLog, photos)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private fun buildUiState(
        core: CoreState,
        wateringLog: List<WateringLogEntity>,
        photos: List<PlantPhotoEntity>
    ): HomeUiState {
        val (settings, plants, weather, refreshing, error) = core
        val now = System.currentTimeMillis()
        val latestPhotoByPlant = photos
            .groupBy { it.plantId }
            .mapValues { (_, plantPhotos) -> plantPhotos.maxBy { it.takenAt }.filePath }

        val plans = PlantPlanner.buildPlans(
            plants = plants,
            weather = weather ?: WeatherSnapshot.NEUTRAL,
            settings = settings,
            wateringLog = wateringLog,
            nowMillis = now,
            latestPhotoPathByPlant = latestPhotoByPlant
        )
        val (due, upToDate) = plans.partition { it.status.isDueNow }

        return HomeUiState(
            isReady = true,
            isRefreshing = refreshing,
            hasLocationPermission = locationProvider.hasLocationPermission(),
            isOrientationSet = settings.orientation != null || settings.manualSunHoursOverride != null,
            weather = weather,
            sunExposure = weather?.let {
                SunExposureCalculator.estimate(
                    it,
                    settings.orientation,
                    settings.manualSunHoursOverride,
                    latitude = settings.lastLat
                )
            },
            due = due,
            upToDate = upToDate.sortedBy { it.status.daysUntilNext },
            dailyTips = weather?.let { PlantCareAdvisor.dailyTips(it, plans, now) }.orEmpty(),
            todayEpochDay = DateUtils.epochDayOf(now),
            errorMessage = error
        )
    }

    /**
     * Chamado sempre que a tela volta ao primeiro plano: o app pode ficar dias na memória, e o
     * cache do [weatherRepo] evita rede quando a previsão ainda é recente.
     */
    fun refresh(forceRefresh: Boolean = false) {
        if (refreshJob?.isActive == true && !forceRefresh) return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            refreshingFlow.value = forceRefresh
            errorFlow.value = null
            try {
                // Mostra logo o clima do último local conhecido; a localização atual só corrige depois.
                val settings = settingsRepo.settingsFlow.first()
                val lastLat = settings.lastLat
                val lastLon = settings.lastLon
                val hasLastLocation = lastLat != null && lastLon != null
                if (lastLat != null && lastLon != null) updateWeather(lastLat, lastLon, forceRefresh)
                refreshingFlow.value = forceRefresh && !hasLastLocation

                val location = locationProvider.getCurrentLocation()
                if (location != null) {
                    settingsRepo.setLastLocation(location.latitude, location.longitude)
                    updateWeather(location.latitude, location.longitude, forceRefresh && !hasLastLocation)
                } else if (!hasLastLocation && locationProvider.hasLocationPermission()) {
                    errorFlow.value = "Não foi possível obter a localização. Verifique se ela está ligada no aparelho."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Previsão de ontem não serve; sem a de hoje os planos usam o intervalo-base.
                weatherFlow.value = weatherRepo.cachedToday()
                // Atualização automática que falha com uma previsão de hoje já na tela não precisa de aviso.
                if (forceRefresh || weatherFlow.value == null) {
                    errorFlow.value = "Sem previsão do tempo agora. Verifique a conexão."
                }
            } finally {
                refreshingFlow.value = false
            }
        }
    }

    private suspend fun updateWeather(latitude: Double, longitude: Double, force: Boolean) {
        val weather = weatherRepo.getToday(latitude, longitude, force)
        weatherFlow.value = weather
        plantRepo.recordRain(weather, System.currentTimeMillis())
    }

    fun clearError() {
        errorFlow.value = null
    }

    fun markWatered(plantIds: List<Long>) {
        viewModelScope.launch { plantIds.forEach { plantRepo.markWatered(it, System.currentTimeMillis()) } }
    }

    fun undoWatering(plantIds: List<Long>) {
        viewModelScope.launch { plantIds.forEach { plantRepo.undoLastWatering(it, DateUtils.todayEpochDay()) } }
    }
}
