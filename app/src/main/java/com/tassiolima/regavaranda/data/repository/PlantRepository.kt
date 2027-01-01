package com.tassiolima.regavaranda.data.repository

import com.tassiolima.regavaranda.data.local.PlantDao
import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.local.WateringLogDao
import com.tassiolima.regavaranda.data.local.WateringLogEntity
import com.tassiolima.regavaranda.data.remote.WeatherSnapshot
import com.tassiolima.regavaranda.domain.WateringScheduler
import com.tassiolima.regavaranda.util.DateUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlantRepository(
    private val dao: PlantDao,
    private val wateringLogDao: WateringLogDao
) {

    fun observePlants(): Flow<List<PlantEntity>> = dao.observeAll()

    suspend fun getPlant(id: Long): PlantEntity? = dao.getById(id)

    fun observePlant(id: Long): Flow<PlantEntity?> = dao.observeById(id)

    suspend fun savePlant(plant: PlantEntity) {
        if (plant.id == 0L) dao.insert(plant) else dao.update(plant)
    }

    /** Insere sempre como planta nova (usado ao importar um backup) e devolve o novo id gerado. */
    suspend fun insertPlant(plant: PlantEntity): Long = dao.insert(plant)

    suspend fun deletePlant(plant: PlantEntity) = dao.delete(plant)

    fun observeWateringLog(): Flow<List<WateringLogEntity>> = wateringLogDao.observeAll()

    suspend fun getWateringLog(plantId: Long): List<WateringLogEntity> = wateringLogDao.getForPlant(plantId)

    /** Insere uma entrada de histórico de rega isolada (usado ao importar um backup). */
    suspend fun insertWateringLogEntry(plantId: Long, wateredAt: Long) =
        wateringLogDao.insert(WateringLogEntity(plantId = plantId, wateredAt = wateredAt))

    /**
     * Os registros abaixo releem a planta do banco antes de gravar: a cópia que está na tela pode
     * estar desatualizada (toque duplo, foto em análise) e sobrescreveria campos mais novos.
     */
    private val writeLock = Mutex()

    private suspend fun updateFresh(plantId: Long, change: (PlantEntity) -> PlantEntity) {
        dao.getById(plantId)?.let { dao.update(change(it)) }
    }

    suspend fun markWatered(plantId: Long, nowMillis: Long) = writeLock.withLock {
        val today = DateUtils.epochDayOf(nowMillis)
        updateFresh(plantId) { plant ->
            plant.copy(
                lastWateredAt = nowMillis,
                waterCountToday = if (plant.waterCountDayEpoch == today) plant.waterCountToday + 1 else 1,
                waterCountDayEpoch = today
            )
        }
        wateringLogDao.insert(WateringLogEntity(plantId = plantId, wateredAt = nowMillis))
    }

    /** Desfaz a última rega registrada (útil quando o usuário toca "Reguei agora" sem querer). */
    suspend fun undoLastWatering(plantId: Long, todayEpochDay: Long) = writeLock.withLock {
        wateringLogDao.getLatest(plantId)?.let { latest ->
            wateringLogDao.delete(latest)
            val remaining = wateringLogDao.getForPlant(plantId)
            updateFresh(plantId) { plant ->
                plant.copy(
                    lastWateredAt = remaining.firstOrNull()?.wateredAt,
                    waterCountToday = remaining.count { DateUtils.epochDayOf(it.wateredAt) == todayEpochDay },
                    waterCountDayEpoch = todayEpochDay
                )
            }
        }
    }

    suspend fun markFertilized(plantId: Long, nowMillis: Long) = writeLock.withLock {
        updateFresh(plantId) { it.copy(lastFertilizedAt = nowMillis) }
    }

    /** Muda a planta de lugar. O ajuste de sol só dela descrevia o lugar antigo, então é descartado. */
    suspend fun moveTo(plantId: Long, place: String) = writeLock.withLock {
        updateFresh(plantId) { it.copy(place = place, orientationOverride = null, sunHoursOverride = null) }
    }

    suspend fun recordMoistureReading(plantId: Long, level: Int, nowMillis: Long) = writeLock.withLock {
        updateFresh(plantId) { it.copy(soilMoistureLevel = level, soilMoistureReadingAt = nowMillis) }
    }

    /** Guarda a chuva que regou as plantas externas, para ela continuar valendo depois das 24h da previsão. */
    suspend fun recordRain(weather: WeatherSnapshot, settings: VarandaSettings, nowMillis: Long) = writeLock.withLock {
        dao.observeAll().first().forEach { plant ->
            val rainAt = WateringScheduler.rainWateringAt(plant.copy(isOutdoor = settings.catchesRain(plant)), weather, nowMillis)
            if (rainAt != null && rainAt != plant.lastRainAt) dao.update(plant.copy(lastRainAt = rainAt))
        }
    }
}
