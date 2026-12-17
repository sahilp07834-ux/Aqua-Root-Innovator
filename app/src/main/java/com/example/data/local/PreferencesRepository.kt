package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CloudProvider
import com.example.model.PowerSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "aqua_root_prefs")

data class UserSettings(
    val isDarkMode: Boolean = true,
    val selectedPlantId: String = "monstera",
    val wifiSsid: String = "",
    val blynkAuthToken: String = "",
    val firebaseRtdbUrl: String = "",
    val firebaseApiKey: String = "",
    val cloudProvider: CloudProvider = CloudProvider.SIMULATION,
    val autoMode: Boolean = true,
    val minThreshold: Int = 30,
    val maxThreshold: Int = 70,
    val isSimulationMode: Boolean = true,
    val powerSource: PowerSource = PowerSource.DUAL_18650
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val PLANT_ID = stringPreferencesKey("plant_id")
        val WIFI_SSID = stringPreferencesKey("wifi_ssid")
        val BLYNK_TOKEN = stringPreferencesKey("blynk_token")
        val RTDB_URL = stringPreferencesKey("rtdb_url")
        val RTDB_API_KEY = stringPreferencesKey("rtdb_api_key")
        val CLOUD_PROVIDER = stringPreferencesKey("cloud_provider")
        val AUTO_MODE = booleanPreferencesKey("auto_mode")
        val MIN_THRESHOLD = intPreferencesKey("min_threshold")
        val MAX_THRESHOLD = intPreferencesKey("max_threshold")
        val SIMULATION_MODE = booleanPreferencesKey("simulation_mode")
        val POWER_SOURCE = stringPreferencesKey("power_source")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val powerName = prefs[Keys.POWER_SOURCE] ?: PowerSource.DUAL_18650.name
        val power = PowerSource.entries.firstOrNull { it.name == powerName } ?: PowerSource.DUAL_18650
        val providerName = prefs[Keys.CLOUD_PROVIDER] ?: CloudProvider.SIMULATION.name
        val provider = CloudProvider.entries.firstOrNull { it.name == providerName } ?: CloudProvider.SIMULATION
        val blynkToken = prefs[Keys.BLYNK_TOKEN] ?: ""
        val rtdbUrl = prefs[Keys.RTDB_URL] ?: ""
        val simMode = prefs[Keys.SIMULATION_MODE] ?: (blynkToken.isBlank() && rtdbUrl.isBlank())

        UserSettings(
            isDarkMode = prefs[Keys.DARK_MODE] ?: true,
            selectedPlantId = prefs[Keys.PLANT_ID] ?: "monstera",
            wifiSsid = prefs[Keys.WIFI_SSID] ?: "",
            blynkAuthToken = blynkToken,
            firebaseRtdbUrl = rtdbUrl,
            firebaseApiKey = prefs[Keys.RTDB_API_KEY] ?: "",
            cloudProvider = provider,
            autoMode = prefs[Keys.AUTO_MODE] ?: true,
            minThreshold = prefs[Keys.MIN_THRESHOLD] ?: 30,
            maxThreshold = prefs[Keys.MAX_THRESHOLD] ?: 70,
            isSimulationMode = simMode,
            powerSource = power
        )
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setPlantProfile(plantId: String, minThreshold: Int, maxThreshold: Int) {
        context.dataStore.edit {
            it[Keys.PLANT_ID] = plantId
            it[Keys.MIN_THRESHOLD] = minThreshold
            it[Keys.MAX_THRESHOLD] = maxThreshold
        }
    }

    suspend fun setAutoIrrigation(autoMode: Boolean, minThreshold: Int, maxThreshold: Int) {
        context.dataStore.edit {
            it[Keys.AUTO_MODE] = autoMode
            it[Keys.MIN_THRESHOLD] = minThreshold
            it[Keys.MAX_THRESHOLD] = maxThreshold
        }
    }

    suspend fun setSimulationMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SIMULATION_MODE] = enabled }
    }

    suspend fun setPowerSource(powerSource: PowerSource) {
        context.dataStore.edit { it[Keys.POWER_SOURCE] = powerSource.name }
    }

    suspend fun saveCloudConfig(
        ssid: String,
        blynkToken: String,
        rtdbUrl: String,
        apiKey: String,
        provider: CloudProvider
    ) {
        val cleanBlynk = blynkToken.trim()
        val cleanRtdb = rtdbUrl.trim().trimEnd('/')
        context.dataStore.edit {
            it[Keys.WIFI_SSID] = ssid.trim()
            it[Keys.BLYNK_TOKEN] = cleanBlynk
            it[Keys.RTDB_URL] = cleanRtdb
            it[Keys.RTDB_API_KEY] = apiKey.trim()
            it[Keys.CLOUD_PROVIDER] = provider.name
            it[Keys.SIMULATION_MODE] = (provider == CloudProvider.SIMULATION) ||
                (cleanBlynk.isBlank() && cleanRtdb.isBlank())
        }
    }
}
