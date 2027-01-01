package com.tassiolima.regavaranda.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tassiolima.regavaranda.domain.PlantWithPlan
import com.tassiolima.regavaranda.domain.WateringHold
import com.tassiolima.regavaranda.domain.WateringScheduler

/** Texto curto do estado da rega, o mesmo na lista e na tela da planta. */
fun wateringStatusLabel(pwp: PlantWithPlan): String {
    val status = pwp.status
    return when {
        status.dueByDrySoil -> "Terra seca, regar agora"
        status.isDueNow && pwp.plan.timesPerDay >= 2 -> "Faltam ${status.timesRemainingToday} de ${pwp.plan.timesPerDay} hoje"
        status.isDueNow -> "Regar agora"
        status.wateredByRain && status.daysUntilNext == 0 -> "A chuva já regou"
        status.daysUntilNext == 0 -> "Regada hoje"
        else -> {
            val next = if (status.daysUntilNext == 1) "amanhã" else "em ${WateringScheduler.formatDays(status.daysUntilNext)}"
            when {
                status.hold == WateringHold.MOIST_SOIL -> "Terra úmida, próxima $next"
                status.hold == WateringHold.RAIN_TOMORROW -> "Esperando a chuva de amanhã"
                status.wateredByRain -> "Chuva regou, próxima $next"
                else -> "Próxima rega $next"
            }
        }
    }
}

@Composable
fun WateringStatusPill(pwp: PlantWithPlan) {
    val colors = MaterialTheme.colorScheme
    val due = pwp.status.isDueNow
    Surface(
        color = if (due) colors.tertiaryContainer else colors.primaryContainer.copy(alpha = 0.55f),
        contentColor = if (due) colors.onTertiaryContainer else colors.onPrimaryContainer,
        shape = CircleShape
    ) {
        Text(
            wateringStatusLabel(pwp),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
