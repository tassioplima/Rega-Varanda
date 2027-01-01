package com.tassiolima.regavaranda.ui.trip

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tassiolima.regavaranda.domain.PlanLoader
import com.tassiolima.regavaranda.domain.PlantWithPlan
import com.tassiolima.regavaranda.domain.TripPlanner
import com.tassiolima.regavaranda.ui.components.ButtonLabel
import com.tassiolima.regavaranda.ui.components.SectionCard
import com.tassiolima.regavaranda.ui.components.SupportingText
import java.time.LocalDate

private const val DEFAULT_TRIP_DAYS = 7L
private const val MAX_TRIP_DAYS = 90L
private const val DAY_MILLIS = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val today = LocalDate.now()
    var startDay by rememberSaveable { mutableLongStateOf(today.plusDays(1).toEpochDay()) }
    var endDay by rememberSaveable { mutableLongStateOf(today.plusDays(DEFAULT_TRIP_DAYS).toEpochDay()) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var plants by remember { mutableStateOf<List<PlantWithPlan>?>(null) }
    LaunchedEffect(Unit) { plants = PlanLoader.load(context.applicationContext) }

    val start = LocalDate.ofEpochDay(startDay)
    val end = LocalDate.ofEpochDay(endDay)
    val days = remember(plants, startDay, endDay) { plants?.let { TripPlanner.plan(it, start, end, today) } }

    if (showPicker) {
        TripDatesDialog(
            start = startDay,
            end = endDay,
            today = today.toEpochDay(),
            onConfirm = { newStart, newEnd ->
                startDay = newStart
                endDay = newEnd
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Viagem") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(
                    title = TripPlanner.periodLabel(start, end).replaceFirstChar { it.uppercase() },
                    description = "Uma lista de regas para quem vai cuidar das plantas. Ela supõe que você rega tudo " +
                        "no prazo até viajar."
                ) {
                    OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        ButtonLabel(Icons.Filled.DateRange, "Escolher datas")
                    }
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, TripPlanner.shareText(days.orEmpty(), start, end))
                            }
                            context.startActivity(Intent.createChooser(intent, "Enviar lista de regas"))
                        },
                        enabled = !days.isNullOrEmpty(),
                        modifier = Modifier.fillMaxWidth()
                    ) { ButtonLabel(Icons.Filled.Share, "Enviar lista") }
                }
            }
            if (days != null && days.isEmpty()) {
                item { SupportingText("Nenhuma planta precisa de água nesse período.") }
            }
            items(days.orEmpty(), key = { it.date.toEpochDay() }) { day ->
                SectionCard(title = TripPlanner.dayLabel(day.date)) {
                    day.plants.forEach { pwp ->
                        Text(
                            "${pwp.plant.category.emoji} ${pwp.plant.name}" + (pwp.plant.place?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

/** O seletor do Material trabalha em milissegundos UTC; aqui tudo é convertido para dias inteiros. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TripDatesDialog(start: Long, end: Long, today: Long, onConfirm: (Long, Long) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = start * DAY_MILLIS,
        initialSelectedEndDateMillis = end * DAY_MILLIS,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MILLIS >= today
        }
    )
    val newStart = state.selectedStartDateMillis?.div(DAY_MILLIS)
    val newEnd = state.selectedEndDateMillis?.div(DAY_MILLIS)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { if (newStart != null && newEnd != null) onConfirm(newStart, minOf(newEnd, newStart + MAX_TRIP_DAYS)) },
                enabled = newStart != null && newEnd != null
            ) { Text("Usar datas") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    ) {
        DateRangePicker(
            state = state,
            title = { Text("Datas da viagem", modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
            showModeToggle = false,
            modifier = Modifier.weight(1f)
        )
    }
}
