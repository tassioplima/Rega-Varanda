package com.tassiolima.regavaranda.ui.plant

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.tassiolima.regavaranda.R
import com.tassiolima.regavaranda.data.local.AnalysisStatus
import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.local.PlantPhotoEntity
import com.tassiolima.regavaranda.data.model.HealthState
import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.domain.PlantCareAdvisor
import com.tassiolima.regavaranda.domain.WateringScheduler
import com.tassiolima.regavaranda.ui.components.AppCard
import com.tassiolima.regavaranda.ui.components.ButtonLabel
import com.tassiolima.regavaranda.ui.components.ChipChoice
import com.tassiolima.regavaranda.ui.components.ConfirmDeleteDialog
import com.tassiolima.regavaranda.ui.components.LabeledRow
import com.tassiolima.regavaranda.ui.components.SectionCard
import com.tassiolima.regavaranda.ui.components.SupportingText
import com.tassiolima.regavaranda.ui.components.WateringStatusPill
import com.tassiolima.regavaranda.util.DateUtils
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantDetailScreen(
    plantId: Long,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditPlant: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenCompass: () -> Unit,
    pickedOrientationName: String?,
    onPickedOrientationConsumed: () -> Unit,
    viewModel: PlantDetailViewModel = viewModel()
) {
    LaunchedEffect(plantId) { viewModel.load(plantId) }
    LaunchedEffect(pickedOrientationName) {
        pickedOrientationName?.let { name ->
            Orientation.entries.firstOrNull { it.name == name }?.let { viewModel.setPickedOrientation(plantId, it) }
            onPickedOrientationConsumed()
        }
    }

    val context = LocalContext.current
    val plant by viewModel.plant.collectAsState()
    val photos by viewModel.photos.collectAsState()

    val care by viewModel.care.collectAsState()

    // Salvável: o Android costuma encerrar o app enquanto a câmera está aberta, e a foto se perdia.
    var pendingPhotoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var photoPendingDelete by remember { mutableStateOf<PlantPhotoEntity?>(null) }
    var showDeletePlant by remember { mutableStateOf(false) }
    var fabMenuExpanded by remember { mutableStateOf(false) }
    // Salvável para continuar aberto na volta da bússola.
    var placeForm by rememberSaveable { mutableStateOf(PlaceForm.CLOSED) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        pendingPhotoPath?.let { path ->
            val file = File(path)
            if (success) viewModel.onPhotoCaptured(plantId, file) else file.delete()
        }
        pendingPhotoPath = null
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.onGalleryPhotoPicked(context, plantId, it) }
    }

    val currentPlant = plant
    if (showDeletePlant && currentPlant != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.delete_dialog_title, currentPlant.name),
            body = stringResource(R.string.delete_dialog_body),
            onConfirm = {
                showDeletePlant = false
                viewModel.deletePlant(currentPlant)
                onBack()
            },
            onDismiss = { showDeletePlant = false }
        )
    }
    photoPendingDelete?.let { photo ->
        ConfirmDeleteDialog(
            title = "Remover esta foto?",
            body = "A foto e o diagnóstico dela serão apagados.",
            onConfirm = {
                viewModel.deletePhoto(photo)
                photoPendingDelete = null
            },
            onDismiss = { photoPendingDelete = null }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(plant?.name ?: "Planta") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    IconButton(onClick = onEditPlant) {
                        Icon(Icons.Filled.Edit, contentDescription = "Editar planta")
                    }
                    IconButton(onClick = { showDeletePlant = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_plant))
                    }
                }
            )
        },
        // O botão de foto cobriria os campos do lugar.
        floatingActionButton = {
            if (placeForm == PlaceForm.CLOSED) Box {
                ExtendedFloatingActionButton(
                    onClick = { fabMenuExpanded = true },
                    icon = { Icon(Icons.Filled.AddAPhoto, contentDescription = null) },
                    text = { Text("Adicionar foto") }
                )
                DropdownMenu(expanded = fabMenuExpanded, onDismissRequest = { fabMenuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Tirar foto") },
                        leadingIcon = { Icon(Icons.Filled.CameraAlt, contentDescription = null) },
                        onClick = {
                            fabMenuExpanded = false
                            val (file, uri) = viewModel.prepareNewPhotoFile(context, plantId)
                            pendingPhotoPath = file.absolutePath
                            cameraLauncher.launch(uri)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Escolher da galeria") },
                        leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null) },
                        onClick = {
                            fabMenuExpanded = false
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            photos.firstOrNull()?.let { latest ->
                item {
                    AsyncImage(
                        model = latest.filePath,
                        contentDescription = "Foto mais recente",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(20.dp))
                    )
                }
            }
            care?.let { state ->
                item {
                    WateringCard(
                        state = state,
                        onWater = { viewModel.markWatered(plantId) },
                        onUndo = { viewModel.undoWatering(plantId) }
                    )
                }
                item {
                    SunCard(
                        state = state,
                        form = placeForm,
                        onFormChange = { placeForm = it },
                        onMove = { viewModel.moveTo(plantId, it) },
                        onAddPlace = { viewModel.addPlace(plantId, it) },
                        onEditPlace = { place, spot -> viewModel.editPlace(plantId, place, spot) },
                        onOpenCompass = onOpenCompass
                    )
                }
                item { FertilizingCard(state) { viewModel.markFertilized(plantId) } }
            }
            plant?.let { p ->
                item { AboutCard(p) }
                item { MoistureCard(plant = p, onRecordMoisture = viewModel::recordMoistureReading) }
            }

            if (photos.any { it.analysisStatus == AnalysisStatus.DONE }) {
                item {
                    SectionCard(
                        title = "Tire suas dúvidas",
                        description = "Converse com a IA usando o diagnóstico mais recente como contexto."
                    ) {
                        FilledTonalButton(onClick = onOpenChat, modifier = Modifier.fillMaxWidth()) {
                            ButtonLabel(Icons.AutoMirrored.Filled.Chat, "Abrir conversa")
                        }
                    }
                }
            }

            if (photos.size >= 2) {
                item { BeforeAfterCard(oldest = photos.last(), newest = photos.first()) }
            }

            item { Text("Fotos", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp)) }
            if (photos.isEmpty()) {
                item {
                    SupportingText("Adicione uma foto para acompanhar a evolução e receber dicas de cuidado.")
                }
            }

            items(photos, key = { it.id }) { photo ->
                PhotoCard(
                    photo = photo,
                    onConfirmHealth = { state -> viewModel.confirmHealth(photo, state) },
                    onRetryAnalysis = { viewModel.analyze(photo.id) },
                    onDelete = { photoPendingDelete = photo },
                    onOpenSettings = onOpenSettings
                )
            }
        }
    }
}

@Composable
fun WateringCard(state: PlantCareState, onWater: () -> Unit, onUndo: () -> Unit) {
    val pwp = state.pwp
    val due = pwp.status.isDueNow
    SectionCard(title = "Rega") {
        WateringStatusPill(pwp)
        SupportingText(pwp.status.hold?.explanation ?: pwp.plan.reason)
        pwp.overwateringWarning?.let { SupportingText(it, color = MaterialTheme.colorScheme.error) }
        WateringHistory(state)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val label: @Composable () -> Unit = { ButtonLabel(Icons.Filled.WaterDrop, "Reguei agora") }
            if (due) {
                Button(
                    onClick = onWater,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    )
                ) { label() }
            } else {
                OutlinedButton(onClick = onWater) { label() }
            }
            if (state.todayEpochDay in state.wateredDays) {
                TextButton(onClick = onUndo) { ButtonLabel(Icons.AutoMirrored.Filled.Undo, "Desfazer") }
            }
        }
    }
}

/** Últimos 14 dias, de hoje para trás: gota cheia nos dias com rega registrada. */
@Composable
private fun WateringHistory(state: PlantCareState) {
    val days = (HISTORY_DAYS - 1 downTo 0).map { state.todayEpochDay - it }
    val wateredCount = days.count { it in state.wateredDays }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = "Regada em $wateredCount dos últimos $HISTORY_DAYS dias"
        }
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            days.forEach { day ->
                val watered = day in state.wateredDays
                Box(
                    modifier = Modifier.weight(1f).height(28.dp).background(
                        if (watered) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        RoundedCornerShape(6.dp)
                    )
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Há 2 semanas", style = MaterialTheme.typography.labelSmall)
            Text("Hoje", style = MaterialTheme.typography.labelSmall)
        }
    }
}

private const val HISTORY_DAYS = 14

@Composable
private fun FertilizingCard(state: PlantCareState, onFertilize: () -> Unit) {
    val plant = state.pwp.plant
    val last = plant.lastFertilizedAt?.let { (state.todayEpochDay - DateUtils.epochDayOf(it)).toInt() }
    val lastLabel = when (last) {
        null -> "Nenhuma adubação registrada."
        0 -> "Adubada hoje."
        else -> "Adubada há ${WateringScheduler.formatDays(last)}."
    }
    val isDue = PlantCareAdvisor.needsFertilizing(plant, state.todayEpochDay)
    AppCard {
        LabeledRow(
            title = if (isDue) "Hora de adubar" else "Adubação",
            description = "$lastLabel Ideal ${WateringScheduler.everyDays(plant.category.fertilizingDays)}."
        ) {
            FilledTonalButton(onClick = onFertilize, enabled = last != 0) { Text("Adubei hoje") }
        }
    }
}

@Composable
private fun AboutCard(plant: PlantEntity) {
    SectionCard(title = "${plant.category.emoji} ${plant.category.label}") {
        plant.identifiedSpecies?.takeIf { it.isNotBlank() }?.let { Text("Espécie identificada pela IA: $it", style = MaterialTheme.typography.bodyMedium) }
        plant.aiWateringIntervalDays?.let {
            Text("Rega recomendada para a espécie: ${WateringScheduler.everyDays(it)}", style = MaterialTheme.typography.bodyMedium)
        }
        SupportingText(plant.category.careTip)
        if (plant.notes.isNotBlank()) Text("📝 ${plant.notes}", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MoistureCard(plant: PlantEntity, onRecordMoisture: (Int) -> Unit) {
    val threshold = plant.category.dryMoistureThreshold
    var sliderValue by remember { mutableFloatStateOf((plant.soilMoistureLevel ?: threshold).toFloat()) }
    val level = sliderValue.roundToInt()

    val (zoneLabel, zoneColor) = when {
        level <= threshold -> "🌵 Seco" to MaterialTheme.colorScheme.error
        level <= threshold + 2 -> "🌱 Úmido" to MaterialTheme.colorScheme.primary
        else -> "💧 Molhado" to MaterialTheme.colorScheme.tertiary
    }

    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Umidade do solo", style = MaterialTheme.typography.titleMedium)
                Text(
                    "$level/10 · $zoneLabel",
                    style = MaterialTheme.typography.titleMedium,
                    color = zoneColor
                )
            }

            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                valueRange = 1f..10f,
                steps = 8
            )

            FilledTonalButton(onClick = { onRecordMoisture(level) }, modifier = Modifier.fillMaxWidth()) {
                ButtonLabel(Icons.Filled.Science, "Registrar leitura")
            }

            val feedback = remember(plant.soilMoistureLevel, plant.soilMoistureReadingAt, plant.lastWateredAt) {
                // Depois de uma rega a leitura antiga não diz mais nada sobre a terra.
                WateringScheduler.moistureFeedback(plant, System.currentTimeMillis())
                    ?.takeIf { (plant.soilMoistureReadingAt ?: 0L) > (plant.lastWateredAt ?: 0L) }
            }
            feedback?.let {
                Text(
                    it.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (it.suggestsWatering) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            } ?: Text(
                "Espete o medidor na terra, mova o controle até o valor que ele mostrar e registre. " +
                    "O app adianta ou adia a rega conforme a leitura.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun BeforeAfterCard(oldest: PlantPhotoEntity, newest: PlantPhotoEntity) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")) }
    val daysBetween = ((newest.takenAt - oldest.takenAt) / (24 * 60 * 60 * 1000L)).coerceAtLeast(0)

    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Antes e depois", style = MaterialTheme.typography.titleMedium)
            Text(
                if (daysBetween > 0) "${WateringScheduler.formatDays(daysBetween.toInt())} de diferença" else "Mesmo dia",
                style = MaterialTheme.typography.bodySmall
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Antes · ${dateFormat.format(Date(oldest.takenAt))}", style = MaterialTheme.typography.labelSmall)
                    AsyncImage(
                        model = oldest.filePath,
                        contentDescription = "Foto mais antiga",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(14.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Depois · ${dateFormat.format(Date(newest.takenAt))}", style = MaterialTheme.typography.labelSmall)
                    AsyncImage(
                        model = newest.filePath,
                        contentDescription = "Foto mais recente",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(14.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoCard(
    photo: PlantPhotoEntity,
    onConfirmHealth: (HealthState) -> Unit,
    onRetryAnalysis: () -> Unit,
    onDelete: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")) }

    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(dateFormat.format(Date(photo.takenAt)), style = MaterialTheme.typography.bodySmall)
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remover foto")
                }
            }

            AsyncImage(
                model = photo.filePath,
                contentDescription = "Foto da planta",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clip(RoundedCornerShape(14.dp))
            )

            when (photo.analysisStatus) {
                AnalysisStatus.PENDING, AnalysisStatus.ANALYZING -> Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Text("Analisando foto com IA...", style = MaterialTheme.typography.bodySmall)
                }

                AnalysisStatus.NO_API_KEY -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Configure a chave de IA nas configurações para receber diagnóstico e dicas.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(onClick = onOpenSettings) { Text("Ir para configurações") }
                }

                AnalysisStatus.FAILED -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Não foi possível analisar esta foto${photo.diagnosis?.let { ": $it" } ?: "."}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Button(onClick = onRetryAnalysis) { Text("Tentar novamente") }
                }

                AnalysisStatus.DONE -> DoneAnalysisContent(photo, onConfirmHealth)
            }
        }
    }
}

@Composable
private fun DoneAnalysisContent(photo: PlantPhotoEntity, onConfirmHealth: (HealthState) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        photo.diagnosis?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }

        photo.identifiedSpecies?.takeIf { it.isNotBlank() }?.let {
            Text("🔬 Espécie identificada: $it", style = MaterialTheme.typography.bodySmall)
        }
        photo.recommendedWateringIntervalDays?.let {
            Text("💧 Intervalo de rega ideal para esta espécie: ${WateringScheduler.everyDays(it)}", style = MaterialTheme.typography.bodySmall)
        }
        photo.evolutionNote?.takeIf { it.isNotBlank() }?.let {
            Text(
                "📈 Evolução: $it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        val suggested = photo.aiSuggestedHealth
        val confirmed = photo.confirmedHealth
        if (suggested != null && confirmed != null && confirmed != suggested) {
            SupportingText("A IA sugeriu ${suggested.label.lowercase()}.")
        }
        Text("Como ela está?", style = MaterialTheme.typography.titleSmall)
        ChipChoice(
            HealthState.entries,
            confirmed ?: suggested,
            label = { "${it.emoji} ${it.label}" },
            onSelect = onConfirmHealth
        )

        photo.wateringTip?.takeIf { it.isNotBlank() }?.let { Text("💧 $it", style = MaterialTheme.typography.bodySmall) }
        photo.pruningTip?.takeIf { it.isNotBlank() }?.let { Text("✂️ $it", style = MaterialTheme.typography.bodySmall) }
        photo.fertilizingTip?.takeIf { it.isNotBlank() }?.let { Text("💊 $it", style = MaterialTheme.typography.bodySmall) }
        photo.repottingTip?.takeIf { it.isNotBlank() }?.let { Text("🌱 $it", style = MaterialTheme.typography.bodySmall) }
    }
}
