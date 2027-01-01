package com.tassiolima.regavaranda.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tassiolima.regavaranda.data.model.HealthState
import com.tassiolima.regavaranda.ui.components.AppCard
import com.tassiolima.regavaranda.ui.components.PlantThumbnail
import com.tassiolima.regavaranda.ui.components.SupportingText

@Composable
fun HealthDashboardScreen(
    bottomBar: @Composable () -> Unit,
    onOpenPlant: (Long) -> Unit,
    viewModel: HealthDashboardViewModel = viewModel()
) {
    val summaries by viewModel.summaries.collectAsState()
    HealthDashboardContent(summaries, bottomBar, onOpenPlant)
}

@Composable
fun HealthDashboardContent(
    summaries: List<PlantHealthSummary>?,
    bottomBar: @Composable () -> Unit,
    onOpenPlant: (Long) -> Unit
) {
    Scaffold(bottomBar = bottomBar) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text("Saúde das plantas", style = MaterialTheme.typography.headlineMedium) }

            if (summaries == null) return@LazyColumn
            if (summaries.isEmpty()) {
                item {
                    AppCard { SupportingText("Adicione plantas e fotos para acompanhar a saúde delas aqui.") }
                }
                return@LazyColumn
            }

            item { SummaryHeader(summaries) }
            items(summaries, key = { it.plant.id }) { summary -> PlantHealthCard(summary, onOpenPlant) }
        }
    }
}

@Composable
private fun PlantHealthCard(summary: PlantHealthSummary, onOpenPlant: (Long) -> Unit) {
    AppCard(onClick = { onOpenPlant(summary.plant.id) }) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PlantThumbnail(summary.latestPhoto?.filePath, summary.plant.category, size = 64.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(summary.plant.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    summary.currentHealth?.let { "${it.emoji} ${it.label}" }
                        ?: if (summary.latestPhoto != null) "Aguardando avaliação" else "Sem fotos ainda",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (summary.latestPhoto != null) SupportingText(trendLabel(summary.trend))
            }
        }
    }
}

@Composable
private fun SummaryHeader(summaries: List<PlantHealthSummary>) {
    val notAssessed = summaries.count { it.currentHealth == null }
    AppCard {
        Row(modifier = Modifier.fillMaxWidth()) {
            HealthState.entries.forEach { state ->
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${summaries.count { it.currentHealth == state }}",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text("${state.emoji} ${state.label}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (notAssessed > 0) SupportingText("Ainda sem avaliação: $notAssessed")
    }
}

private fun trendLabel(trend: HealthTrend): String = when (trend) {
    HealthTrend.MELHORANDO -> "📈 Melhorando"
    HealthTrend.PIORANDO -> "📉 Piorando"
    HealthTrend.ESTAVEL -> "➡️ Estável"
    HealthTrend.DESCONHECIDA -> "Tire mais fotos para ver a evolução"
}
