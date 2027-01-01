package com.tassiolima.regavaranda.ui.home

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeviceThermostat
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tassiolima.regavaranda.R
import com.tassiolima.regavaranda.data.remote.DayForecast
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.domain.PlantWithPlan
import com.tassiolima.regavaranda.domain.SunExposure
import com.tassiolima.regavaranda.ui.components.AppCard
import com.tassiolima.regavaranda.ui.components.ButtonLabel
import com.tassiolima.regavaranda.ui.components.PlantThumbnail
import com.tassiolima.regavaranda.ui.components.SectionCard
import com.tassiolima.regavaranda.ui.components.SupportingText
import com.tassiolima.regavaranda.ui.components.WateringStatusPill
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    onAddPlant: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlant: (Long) -> Unit,
    onOpenTrip: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: HomeViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    val retryLabel = stringResource(R.string.home_retry)
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { message ->
            val result = snackbarHostState.showSnackbar(message, retryLabel, duration = SnackbarDuration.Long)
            viewModel.clearError()
            if (result == SnackbarResult.ActionPerformed) viewModel.refresh(forceRefresh = true)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val activity = context as? Activity
        if (granted) {
            viewModel.refresh(forceRefresh = true)
        } else if (activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_COARSE_LOCATION)
        ) {
            // Negada em definitivo: o Android não mostra mais o pedido, só a tela de ajustes resolve.
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            )
        }
    }
    val onRequestPermission: () -> Unit = {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions += Manifest.permission.POST_NOTIFICATIONS
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    val undoLabel = stringResource(R.string.home_undo)
    val onWater: (List<PlantWithPlan>) -> Unit = { plants ->
        val ids = plants.map { it.plant.id }
        viewModel.markWatered(ids)
        scope.launch {
            // Registros em sequência: cada um substitui o aviso anterior em vez de formar fila.
            snackbarHostState.currentSnackbarData?.dismiss()
            val message = plants.singleOrNull()
                ?.let { context.getString(R.string.home_watered_message, it.plant.name) }
                ?: context.resources.getQuantityString(R.plurals.home_watered_count, plants.size, plants.size)
            val result = snackbarHostState.showSnackbar(message, undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoWatering(ids)
        }
    }

    HomeContent(
        state = state,
        snackbarHostState = snackbarHostState,
        bottomBar = bottomBar,
        onRefresh = { viewModel.refresh(forceRefresh = true) },
        onAddPlant = onAddPlant,
        onOpenPlant = onOpenPlant,
        onOpenSettings = onOpenSettings,
        onOpenTrip = onOpenTrip,
        onRequestPermission = onRequestPermission,
        onWater = onWater
    )
}

/** Tela sem dependências de Android, para poder ser desenhada em previews e testes de imagem. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    state: HomeUiState,
    snackbarHostState: SnackbarHostState,
    bottomBar: @Composable () -> Unit,
    onRefresh: () -> Unit,
    onAddPlant: () -> Unit,
    onOpenPlant: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTrip: () -> Unit,
    onRequestPermission: () -> Unit,
    onWater: (List<PlantWithPlan>) -> Unit
) {
    val hasPlants = state.due.isNotEmpty() || state.upToDate.isNotEmpty()
    val places = (state.due + state.upToDate).mapNotNull { it.plant.place }.distinct().sorted()
    var selectedPlace by rememberSaveable { mutableStateOf<String?>(null) }
    // Se o lugar filtrado deixou de existir, volta a mostrar tudo em vez de uma lista vazia.
    val place = selectedPlace?.takeIf { it in places }
    val due = state.due.filter { place == null || it.plant.place == place }
    val upToDate = state.upToDate.filter { place == null || it.plant.place == place }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = bottomBar,
        floatingActionButton = {
            if (hasPlants) {
                ExtendedFloatingActionButton(
                    onClick = onAddPlant,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.home_add_plant)) }
                )
            }
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!state.isReady) return@LazyColumn

                item(key = "header") { Header(state.due.size, hasPlants, onOpenTrip) }

                if (state.weather != null && state.sunExposure != null) {
                    item(key = "weather") { WeatherCard(state.weather, state.sunExposure, state.todayEpochDay) }
                }
                if (!state.hasLocationPermission) {
                    item(key = "permission") {
                        PromptCard(
                            stringResource(R.string.home_permission_title),
                            stringResource(R.string.home_permission_rationale),
                            stringResource(R.string.home_permission_button),
                            onRequestPermission
                        )
                    }
                } else if (!state.isOrientationSet) {
                    item(key = "orientation") {
                        PromptCard(
                            stringResource(R.string.home_orientation_title),
                            stringResource(R.string.home_orientation_body),
                            stringResource(R.string.home_orientation_button),
                            onOpenSettings
                        )
                    }
                }

                if (!hasPlants) {
                    item(key = "empty") { EmptyGardenCard(onAddPlant) }
                }

                if (places.size >= 2) {
                    item(key = "places") { PlaceFilter(places, place) { selectedPlace = it } }
                }
                plantSection(R.string.home_section_due, due, onOpenPlant, onWater, canWaterAll = due.size >= 2)
                plantSection(R.string.home_section_ok, upToDate, onOpenPlant, onWater, canWaterAll = false)

                if (hasPlants && state.dailyTips.isNotEmpty()) {
                    item(key = "tips") { TipsCard(state.dailyTips) }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.plantSection(
    titleRes: Int,
    plants: List<PlantWithPlan>,
    onOpenPlant: (Long) -> Unit,
    onWater: (List<PlantWithPlan>) -> Unit,
    canWaterAll: Boolean
) {
    if (plants.isEmpty()) return
    item(key = "section_$titleRes") {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).animateItem(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(titleRes), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (canWaterAll) {
                TextButton(
                    onClick = { onWater(plants) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.tertiary)
                ) { ButtonLabel(Icons.Filled.WaterDrop, stringResource(R.string.home_water_all)) }
            }
        }
    }
    items(plants, key = { it.plant.id }) { pwp ->
        PlantCard(
            pwp = pwp,
            onWater = { onWater(listOf(pwp)) },
            onOpen = { onOpenPlant(pwp.plant.id) },
            modifier = Modifier.animateItem()
        )
    }
}

@Composable
private fun PlaceFilter(places: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(listOf<String?>(null) + places) { place ->
            FilterChip(
                selected = place == selected,
                onClick = { onSelect(place) },
                label = { Text(place ?: stringResource(R.string.home_all_places)) }
            )
        }
    }
}

@Composable
private fun Header(dueCount: Int, hasPlants: Boolean, onOpenTrip: () -> Unit) {
    val date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", PtBr))
        .replaceFirstChar { it.uppercase() }
    Row(modifier = Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            SupportingText(date)
            Text(
                when {
                    !hasPlants -> stringResource(R.string.home_no_plants)
                    dueCount == 0 -> stringResource(R.string.home_all_watered)
                    else -> pluralStringResource(R.plurals.home_due_count, dueCount, dueCount)
                },
                style = MaterialTheme.typography.headlineMedium
            )
        }
        if (hasPlants) {
            IconButton(onClick = onOpenTrip) {
                Icon(Icons.Filled.Luggage, contentDescription = stringResource(R.string.home_trip))
            }
        }
    }
}

private val PtBr = Locale.forLanguageTag("pt-BR")
private const val FORECAST_DAYS_SHOWN = 5
private const val RAINY_DAY_PERCENT = 60

@Composable
private fun WeatherCard(weather: WeatherSnapshot, sun: SunExposure, todayEpochDay: Long) {
    val nextDays = weather.days.filter { it.epochDay > todayEpochDay }.take(FORECAST_DAYS_SHOWN)
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    AppCard(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Metric(
                Icons.Filled.DeviceThermostat,
                "${weather.maxTempC.roundToInt()}°",
                "mín. ${weather.minTempC.roundToInt()}°",
                Modifier.weight(1f)
            )
            Metric(Icons.Filled.WbSunny, "${sun.estimatedSunHours.roundToInt()}h", "sol direto", Modifier.weight(1f))
            Metric(Icons.Filled.Umbrella, "${weather.precipitationProbabilityMax}%", "chuva", Modifier.weight(1f))
            Metric(Icons.Filled.Flare, "${weather.uvIndexMax.roundToInt()}", "índice UV", Modifier.weight(1f))
        }
        if (nextDays.isNotEmpty()) {
            HorizontalDivider(color = onContainer.copy(alpha = 0.15f))
            Row(modifier = Modifier.fillMaxWidth()) {
                nextDays.forEach { day -> ForecastDay(day, onContainer, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ForecastDay(day: DayForecast, color: Color, modifier: Modifier) {
    val weekday = LocalDate.ofEpochDay(day.epochDay).dayOfWeek
    val rainy = day.precipitationProbability >= RAINY_DAY_PERCENT
    Column(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = "${weekday.getDisplayName(TextStyle.FULL, PtBr)}: máxima ${day.maxTempC.roundToInt()}, " +
                "mínima ${day.minTempC.roundToInt()}, chuva ${day.precipitationProbability}%"
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            weekday.getDisplayName(TextStyle.SHORT, PtBr).removeSuffix("."),
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
        Icon(
            if (rainy) Icons.Filled.Umbrella else Icons.Filled.WbSunny,
            contentDescription = null,
            modifier = Modifier.padding(vertical = 2.dp).size(18.dp),
            tint = color
        )
        Text(
            "${day.maxTempC.roundToInt()}° ${day.minTempC.roundToInt()}°",
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}

@Composable
private fun Metric(icon: ImageVector, value: String, label: String, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun PromptCard(title: String, body: String, action: String, onClick: () -> Unit) {
    SectionCard(title = title, description = body) {
        Button(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun EmptyGardenCard(onAddPlant: () -> Unit) {
    AppCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("🌱", style = MaterialTheme.typography.displayLarge)
            Text(
                stringResource(R.string.home_empty_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Text(
                stringResource(R.string.home_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onAddPlant) { ButtonLabel(Icons.Filled.Add, stringResource(R.string.home_empty_cta)) }
        }
    }
}

@Composable
private fun TipsCard(tips: List<String>) {
    SectionCard(title = stringResource(R.string.home_tips_title), modifier = Modifier.padding(top = 12.dp)) {
        tips.forEach { tip -> Text(tip, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun PlantCard(pwp: PlantWithPlan, onWater: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val plant = pwp.plant
    AppCard(modifier = modifier, onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PlantThumbnail(pwp.latestPhotoPath, plant.category, size = 72.dp)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    plant.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    plant.identifiedSpecies?.takeIf { it.isNotBlank() } ?: plant.category.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(modifier = Modifier.padding(top = 4.dp)) { WateringStatusPill(pwp) }
            }

            WaterButton(plant.name, isDue = pwp.status.isDueNow, onClick = onWater)
        }

        // Na lista só entra o que muda a decisão de regar; o resto está na tela da planta.
        pwp.overwateringWarning?.let { SupportingText(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun WaterButton(plantName: String, isDue: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.home_water_action, plantName)
    if (isDue) {
        FilledIconButton(
            onClick = onClick,
            modifier = Modifier.size(52.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary
            )
        ) { Icon(Icons.Filled.WaterDrop, contentDescription = description) }
    } else {
        FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Filled.WaterDrop, contentDescription = description)
        }
    }
}
