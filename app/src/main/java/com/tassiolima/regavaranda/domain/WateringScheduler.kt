package com.tassiolima.regavaranda.domain

import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.local.WateringLogEntity
import com.tassiolima.regavaranda.data.model.SunNeed
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.util.DateUtils
import kotlin.math.roundToInt

data class WateringPlan(
    val timesPerDay: Int,
    val intervalDays: Int,
    val reason: String,
    val baseIntervalSource: BaseIntervalSource
)

enum class BaseIntervalSource { MANUAL, AI_IDENTIFIED, CATEGORY_DEFAULT }

data class WateringStatus(
    val isDueNow: Boolean,
    val timesRemainingToday: Int,
    val daysUntilNext: Int,
    /** Manhã do dia da próxima rega prevista. Nulo quando já está vencida. */
    val nextDueAtMillis: Long? = null,
    /** A chuva foi a "rega" mais recente desta planta externa — não precisa regar agora. */
    val wateredByRain: Boolean = false,
    /** Por que a rega prevista para hoje foi adiada, se foi. */
    val hold: WateringHold? = null,
    /** A planta entrou na lista antes do prazo porque o medidor mostrou terra seca. */
    val dueByDrySoil: Boolean = false
)

enum class WateringHold(val explanation: String) {
    MOIST_SOIL("A última leitura mostrou terra ainda úmida, por isso a rega foi adiada."),
    RAIN_TOMORROW("Amanhã deve chover bem, então esta planta externa pode esperar a chuva.")
}

object WateringScheduler {

    /**
     * Chuva mínima acumulada nas últimas 24h para contar como uma rega de verdade numa
     * planta externa. Abaixo disso (garoa) a terra mal molha e a rega normal continua valendo.
     */
    const val RAIN_SOAK_MM = 2.0

    /** Previsão firme o bastante para deixar uma planta externa esperar. */
    private const val LIKELY_RAIN_PERCENT = 70
    private const val LIKELY_RAIN_MM = 5.0

    /**
     * Momento da chuva mais recente que regou esta planta externa: a das últimas 24h da previsão ou,
     * passado esse prazo, a que já estava guardada na planta. Plantas internas: sempre null.
     */
    fun rainWateringAt(plant: PlantEntity, weather: WeatherSnapshot, nowMillis: Long): Long? {
        if (!plant.isOutdoor) return null
        val recent = weather.lastRainAtMillis?.takeIf {
            weather.rainLast24hMm >= RAIN_SOAK_MM && isWithinLastDay(it, nowMillis)
        }
        return listOfNotNull(recent, plant.lastRainAt).maxOrNull()
    }

    private fun isWithinLastDay(millis: Long, nowMillis: Long) =
        millis <= nowMillis && nowMillis - millis <= MILLIS_PER_DAY

    /** Intervalo de rega da planta antes de qualquer ajuste pelo clima do dia. */
    fun baseIntervalDays(plant: PlantEntity): Int = resolveBaseInterval(plant).first

    /** Prioridade do intervalo-base: ajuste manual do usuário > espécie identificada pela IA > padrão da categoria. */
    private fun resolveBaseInterval(plant: PlantEntity): Pair<Int, BaseIntervalSource> = when {
        plant.customIntervalDays != null && plant.customIntervalDays > 0 -> plant.customIntervalDays to BaseIntervalSource.MANUAL
        plant.aiWateringIntervalDays != null -> plant.aiWateringIntervalDays to BaseIntervalSource.AI_IDENTIFIED
        else -> plant.category.baseWateringDays to BaseIntervalSource.CATEGORY_DEFAULT
    }

    fun computePlan(
        plant: PlantEntity,
        weather: WeatherSnapshot,
        estimatedSunHours: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): WateringPlan {
        val plan = computeWeatherPlan(plant, weather, estimatedSunHours)
        val rainAt = rainWateringAt(plant, weather, nowMillis) ?: return plan
        if (rainAt <= (plant.lastWateredAt ?: 0L) || !isWithinLastDay(rainAt, nowMillis)) return plan
        val days = plan.intervalDays.coerceAtLeast(1)
        return plan.copy(
            reason = "🌧️ Choveu ~${weather.rainLast24hMm.roundToInt()} mm nas últimas 24h — a chuva já regou " +
                "esta planta externa. Próxima rega contada a partir da chuva (${everyDays(days)})."
        )
    }

    private fun computeWeatherPlan(
        plant: PlantEntity,
        weather: WeatherSnapshot,
        estimatedSunHours: Double
    ): WateringPlan {
        val category = plant.category
        val (baseDays, source) = resolveBaseInterval(plant)
        var interval = baseDays.toDouble()

        val hotAndSunny = weather.maxTempC >= 30.0 && estimatedSunHours >= 6.0 && category.sunNeed != SunNeed.SOMBRA
        val warmAndSunny = weather.maxTempC >= 25.0 && estimatedSunHours >= 4.0

        when {
            hotAndSunny -> interval *= 0.4
            warmAndSunny -> interval *= 0.65
        }

        if (weather.precipitationProbabilityMax >= 60) {
            interval *= 1.6
        }

        interval = interval.coerceAtLeast(0.5)

        val sourceLabel = when (source) {
            BaseIntervalSource.MANUAL -> ""
            BaseIntervalSource.AI_IDENTIFIED -> " (espécie identificada pela IA)"
            BaseIntervalSource.CATEGORY_DEFAULT -> ""
        }

        return if (interval < 1.0) {
            val timesPerDay = (1.0 / interval).roundToInt().coerceIn(2, 3)
            val reason = "Calor forte (${weather.maxTempC.roundToInt()}°C) com bastante sol na varanda " +
                "(~${estimatedSunHours.roundToInt()}h) — regue $timesPerDay vezes hoje, de manhã e à tarde."
            WateringPlan(timesPerDay = timesPerDay, intervalDays = 1, reason = reason, baseIntervalSource = source)
        } else {
            val days = interval.roundToInt().coerceAtLeast(1)
            val reason = when {
                weather.precipitationProbabilityMax >= 60 ->
                    "Boa chance de chuva hoje (${weather.precipitationProbabilityMax}%) — intervalo esticado para ${formatDays(days)}$sourceLabel."
                warmAndSunny ->
                    "Dia quente e com sol — regue ${everyDays(days)}$sourceLabel enquanto durar esse tempo."
                else ->
                    "Regue ${everyDays(days)}$sourceLabel."
            }
            WateringPlan(timesPerDay = 1, intervalDays = days, reason = reason, baseIntervalSource = source)
        }
    }

    /**
     * Estado final da planta: o prazo do plano, corrigido pela última leitura do medidor de umidade
     * (que vale mais que a estimativa) e pela chuva prevista para amanhã.
     */
    fun computeStatus(
        plan: WateringPlan,
        plant: PlantEntity,
        nowMillis: Long,
        rainWateredAt: Long? = null,
        weather: WeatherSnapshot? = null
    ): WateringStatus {
        val scheduled = scheduledStatus(plan, plant, nowMillis, rainWateredAt)
        val today = DateUtils.epochDayOf(nowMillis)
        val lastWaterAt = listOfNotNull(plant.lastWateredAt, rainWateredAt).maxOrNull()

        val level = plant.soilMoistureLevel
        val readingAt = plant.soilMoistureReadingAt
        if (level != null && readingAt != null && readingAt > (lastWaterAt ?: 0L)) {
            val readingDay = DateUtils.epochDayOf(readingAt)
            val threshold = plant.category.dryMoistureThreshold
            if (level > threshold) {
                // Úmida segura um dia; encharcada, dois. Depois disso a leitura já não diz nada.
                val recheckDay = readingDay + if (level > threshold + 2) 2 else 1
                if (today < recheckDay) {
                    return scheduled.copy(
                        isDueNow = false,
                        timesRemainingToday = 0,
                        daysUntilNext = maxOf((recheckDay - today).toInt(), scheduled.daysUntilNext),
                        nextDueAtMillis = maxOf(DateUtils.morningOf(recheckDay), scheduled.nextDueAtMillis ?: 0L),
                        hold = if (scheduled.isDueNow) WateringHold.MOIST_SOIL else null
                    )
                }
            } else if (today - readingDay <= 1) {
                return if (scheduled.isDueNow) scheduled else WateringStatus(
                    isDueNow = true,
                    timesRemainingToday = 1,
                    daysUntilNext = 0,
                    dueByDrySoil = true
                )
            }
        }

        // Só espera a chuva no próprio dia do prazo: se ela não vier, amanhã a planta está atrasada e é cobrada.
        val dueExactlyToday = scheduled.isDueNow && plan.timesPerDay == 1 && lastWaterAt != null &&
            today - DateUtils.epochDayOf(lastWaterAt) == plan.intervalDays.toLong()
        val tomorrow = weather?.day(today + 1)
        if (plant.isOutdoor && dueExactlyToday && tomorrow != null &&
            tomorrow.precipitationProbability >= LIKELY_RAIN_PERCENT && tomorrow.precipitationMm >= LIKELY_RAIN_MM
        ) {
            return WateringStatus(
                isDueNow = false,
                timesRemainingToday = 0,
                daysUntilNext = 1,
                nextDueAtMillis = DateUtils.morningOf(today + 1),
                hold = WateringHold.RAIN_TOMORROW
            )
        }
        return scheduled
    }

    /**
     * @param rainWateredAt momento em que a chuva "regou" a planta (ver [rainWateringAt]);
     * quando é mais recente que a última rega manual, conta como a última rega.
     */
    private fun scheduledStatus(
        plan: WateringPlan,
        plant: PlantEntity,
        nowMillis: Long,
        rainWateredAt: Long?
    ): WateringStatus {
        val todayEpochDay = DateUtils.epochDayOf(nowMillis)
        val manualWateredAt = plant.lastWateredAt
        val byRain = rainWateredAt != null && (manualWateredAt == null || rainWateredAt > manualWateredAt)
        val lastWateredAt = if (byRain) rainWateredAt else manualWateredAt

        if (lastWateredAt == null) {
            return WateringStatus(isDueNow = true, timesRemainingToday = plan.timesPerDay, daysUntilNext = 0)
        }

        if (byRain && plan.timesPerDay >= 2 && isWithinLastDay(lastWateredAt, nowMillis)) {
            // Dia de calor que pediria 2-3 regas, mas uma chuva boa nas últimas 24h já encharcou a terra.
            return WateringStatus(isDueNow = false, timesRemainingToday = 0, daysUntilNext = 0, wateredByRain = true)
        }

        if (plan.timesPerDay >= 2) {
            val doneToday = if (plant.waterCountDayEpoch == todayEpochDay) plant.waterCountToday else 0
            val remaining = (plan.timesPerDay - doneToday).coerceAtLeast(0)
            return WateringStatus(isDueNow = remaining > 0, timesRemainingToday = remaining, daysUntilNext = 0)
        }

        // Conta dias de calendário, não períodos de 24h: uma planta regada ontem às 9h já precisa
        // estar "vencida" no lembrete das 7h de hoje, senão o aviso só sairia no dia seguinte.
        val lastWateredDay = DateUtils.epochDayOf(lastWateredAt)
        val daysSince = (todayEpochDay - lastWateredDay).toInt()
        val isDue = daysSince >= plan.intervalDays
        val nextDueAtMillis = DateUtils.morningOf(lastWateredDay + plan.intervalDays)
        val daysUntilNext = (plan.intervalDays - daysSince).coerceAtLeast(0)
        return WateringStatus(
            isDueNow = isDue,
            timesRemainingToday = if (isDue) 1 else 0,
            daysUntilNext = daysUntilNext,
            nextDueAtMillis = if (isDue) null else nextDueAtMillis,
            wateredByRain = byRain && !isDue
        )
    }

    /** "1 dia" ou "3 dias". */
    fun formatDays(days: Int): String = if (days == 1) "1 dia" else "$days dias"

    /** "todos os dias" ou "a cada 3 dias". */
    fun everyDays(days: Int): String = if (days == 1) "todos os dias" else "a cada $days dias"

    /**
     * Compara a frequência real de regas dos últimos 7 dias com o intervalo recomendado
     * pelo plano. Se o usuário estiver regando muito mais do que o indicado, devolve um
     * aviso; caso contrário, null. Ignorado quando o plano já pede múltiplas regas/dia
     * (calor extremo), já que nesse caso a alta frequência é esperada.
     */
    fun detectOverwatering(plan: WateringPlan, recentLog: List<WateringLogEntity>, nowMillis: Long): String? {
        if (plan.timesPerDay >= 2) return null

        val windowDays = 7.0
        val sinceMillis = nowMillis - (windowDays * MILLIS_PER_DAY).toLong()
        val recentCount = recentLog.count { it.wateredAt >= sinceMillis }
        if (recentCount < 3) return null

        val expectedCount = (windowDays / plan.intervalDays).coerceAtLeast(1.0)
        return if (recentCount >= expectedCount * 2.0) {
            "💧⚠️ Você regou esta planta $recentCount vezes nos últimos 7 dias — bem mais frequente que o " +
                "recomendado (${everyDays(plan.intervalDays)}). Regar demais pode causar apodrecimento das raízes."
        } else null
    }

    /**
     * Interpreta a última leitura do medidor de umidade do solo (escala 1-10) para esta
     * planta, comparando com o limiar ideal da categoria dela. Null se nunca houve leitura.
     */
    fun moistureFeedback(plant: PlantEntity, nowMillis: Long): MoistureFeedback? {
        val level = plant.soilMoistureLevel ?: return null
        val readingAt = plant.soilMoistureReadingAt ?: return null
        val threshold = plant.category.dryMoistureThreshold

        val ageDays = ((nowMillis - readingAt) / MILLIS_PER_DAY).toInt()
        val ageLabel = when {
            ageDays <= 0 -> "medido hoje"
            ageDays == 1 -> "medido ontem"
            else -> "medido há $ageDays dias"
        }

        val message = when {
            level <= threshold ->
                "🌵 Medidor indica solo seco (nível $level/10, $ageLabel) — pode regar agora."
            level <= threshold + 2 ->
                "🌱 Medidor indica umidade média (nível $level/10, $ageLabel) — ok por enquanto."
            else ->
                "💧 Medidor indica solo ainda úmido (nível $level/10, $ageLabel) — não precisa regar ainda."
        }

        return MoistureFeedback(level = level, message = message, suggestsWatering = level <= threshold)
    }

    private const val MILLIS_PER_DAY = 86_400_000L
}

data class MoistureFeedback(val level: Int, val message: String, val suggestsWatering: Boolean)
