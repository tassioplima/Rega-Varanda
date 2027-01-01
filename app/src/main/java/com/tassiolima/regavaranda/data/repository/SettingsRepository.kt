package com.tassiolima.regavaranda.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tassiolima.regavaranda.data.local.PlantEntity
import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.data.model.SunSpot
import com.tassiolima.regavaranda.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "settings")

data class VarandaSettings(
    val orientation: Orientation?,
    val manualSunHoursOverride: Float?,
    val lastLat: Double?,
    val lastLon: Double?,
    /** Horários dos lembretes, em minutos desde a meia-noite. */
    val morningReminderMinutes: Int = DEFAULT_MORNING_MINUTES,
    val eveningReminderMinutes: Int = DEFAULT_EVENING_MINUTES,
    /** Pasta escolhida para o backup automático. Nulo = desligado. */
    val autoBackupFolder: String? = null,
    val lastAutoBackupAt: Long? = null,
    val autoBackupFailed: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lowSunBlocked: Boolean = false,
    val highSunBlocked: Boolean = false,
    /** Lugares cadastrados (varanda de trás, quintal...), cada um com o seu sol. */
    val places: Map<String, SunSpot> = emptyMap()
) {
    fun catchesRain(plant: PlantEntity): Boolean = places[plant.place]?.catchesRain ?: plant.isOutdoor

    val mainSpot: SunSpot get() = SunSpot(orientation, lowSunBlocked, highSunBlocked)

    companion object {
        const val DEFAULT_MORNING_MINUTES = 7 * 60
        const val DEFAULT_EVENING_MINUTES = 18 * 60
    }
}

fun placesToJson(places: Map<String, SunSpot>): String = JSONObject().apply {
    places.forEach { (name, spot) ->
        put(name, JSONObject().apply {
            spot.orientation?.let { put("orientation", it.name) }
            put("lowSunBlocked", spot.lowSunBlocked)
            put("highSunBlocked", spot.highSunBlocked)
            spot.isIndoor?.let { put("isIndoor", it) }
        })
    }
}.toString()

fun placesFromJson(text: String?): Map<String, SunSpot> {
    val json = text?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return emptyMap()
    return json.keys().asSequence().associateWith { name ->
        val spot = json.getJSONObject(name)
        SunSpot(
            orientation = Orientation.entries.firstOrNull { it.name == spot.optString("orientation") },
            lowSunBlocked = spot.optBoolean("lowSunBlocked"),
            highSunBlocked = spot.optBoolean("highSunBlocked"),
            isIndoor = if (spot.has("isIndoor")) spot.getBoolean("isIndoor") else null
        )
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ORIENTATION = stringPreferencesKey("orientation")
        val MANUAL_SUN_HOURS = floatPreferencesKey("manual_sun_hours")
        val LAST_LAT = doublePreferencesKey("last_lat")
        val LAST_LON = doublePreferencesKey("last_lon")
        val MORNING_REMINDER = intPreferencesKey("morning_reminder_minutes")
        val EVENING_REMINDER = intPreferencesKey("evening_reminder_minutes")
        val AUTO_BACKUP_FOLDER = stringPreferencesKey("auto_backup_folder")
        val LAST_AUTO_BACKUP = longPreferencesKey("last_auto_backup_at")
        val AUTO_BACKUP_FAILED = booleanPreferencesKey("auto_backup_failed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LOW_SUN_BLOCKED = booleanPreferencesKey("low_sun_blocked")
        val HIGH_SUN_BLOCKED = booleanPreferencesKey("high_sun_blocked")
        val PLACES = stringPreferencesKey("places")
    }

    val settingsFlow: Flow<VarandaSettings> = context.dataStore.data.map { prefs ->
        VarandaSettings(
            orientation = prefs[Keys.ORIENTATION]?.let { name ->
                Orientation.entries.firstOrNull { it.name == name }
            },
            manualSunHoursOverride = prefs[Keys.MANUAL_SUN_HOURS],
            lastLat = prefs[Keys.LAST_LAT],
            lastLon = prefs[Keys.LAST_LON],
            morningReminderMinutes = prefs[Keys.MORNING_REMINDER] ?: VarandaSettings.DEFAULT_MORNING_MINUTES,
            eveningReminderMinutes = prefs[Keys.EVENING_REMINDER] ?: VarandaSettings.DEFAULT_EVENING_MINUTES,
            autoBackupFolder = prefs[Keys.AUTO_BACKUP_FOLDER],
            lastAutoBackupAt = prefs[Keys.LAST_AUTO_BACKUP],
            autoBackupFailed = prefs[Keys.AUTO_BACKUP_FAILED] ?: false,
            themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.SYSTEM,
            lowSunBlocked = prefs[Keys.LOW_SUN_BLOCKED] ?: false,
            highSunBlocked = prefs[Keys.HIGH_SUN_BLOCKED] ?: false,
            places = placesFromJson(prefs[Keys.PLACES])
        )
    }

    /** Direção e obstáculos da varanda principal. */
    suspend fun setMainSpot(spot: SunSpot) {
        context.dataStore.edit { prefs ->
            spot.orientation?.let { prefs[Keys.ORIENTATION] = it.name }
            prefs[Keys.LOW_SUN_BLOCKED] = spot.lowSunBlocked
            prefs[Keys.HIGH_SUN_BLOCKED] = spot.highSunBlocked
        }
    }

    suspend fun setPlace(name: String, spot: SunSpot) = updatePlaces { it + (name to spot) }

    suspend fun removePlace(name: String) = updatePlaces { it - name }

    /** Ao importar um backup: os lugares já configurados aqui ficam como estão. */
    suspend fun addMissingPlaces(places: Map<String, SunSpot>) = updatePlaces { places + it }

    private suspend fun updatePlaces(change: (Map<String, SunSpot>) -> Map<String, SunSpot>) {
        context.dataStore.edit { it[Keys.PLACES] = placesToJson(change(placesFromJson(it[Keys.PLACES]))) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setManualSunHoursOverride(hours: Float?) {
        context.dataStore.edit { prefs ->
            if (hours == null) prefs.remove(Keys.MANUAL_SUN_HOURS) else prefs[Keys.MANUAL_SUN_HOURS] = hours
        }
    }

    suspend fun setMorningReminder(minutes: Int) {
        context.dataStore.edit { it[Keys.MORNING_REMINDER] = minutes }
    }

    suspend fun setEveningReminder(minutes: Int) {
        context.dataStore.edit { it[Keys.EVENING_REMINDER] = minutes }
    }

    suspend fun setAutoBackupFolder(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.AUTO_BACKUP_FOLDER) else prefs[Keys.AUTO_BACKUP_FOLDER] = uri
            prefs.remove(Keys.LAST_AUTO_BACKUP)
            prefs.remove(Keys.AUTO_BACKUP_FAILED)
        }
    }

    suspend fun setAutoBackupResult(succeededAt: Long?) {
        context.dataStore.edit { prefs ->
            if (succeededAt != null) prefs[Keys.LAST_AUTO_BACKUP] = succeededAt
            prefs[Keys.AUTO_BACKUP_FAILED] = succeededAt == null
        }
    }

    suspend fun setLastLocation(lat: Double, lon: Double) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_LAT] = lat
            prefs[Keys.LAST_LON] = lon
        }
    }
}
