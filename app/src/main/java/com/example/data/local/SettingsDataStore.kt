package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PowerMode
import com.example.data.model.UiCustomizationConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.sonicDataStore: DataStore<Preferences> by preferencesDataStore(name = "sonic_settings")

class SettingsDataStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val CUSTOMIZATION_JSON = stringPreferencesKey("customization_json")
        val POWER_MODE = stringPreferencesKey("power_mode")
        val STOP_ON_CRITICAL_THERMAL = booleanPreferencesKey("stop_on_critical_thermal")
        val FLOATING_PANEL_ENABLED = booleanPreferencesKey("floating_panel_enabled")
    }

    val customizationFlow: Flow<UiCustomizationConfig> = context.sonicDataStore.data.map { prefs ->
        val raw = prefs[Keys.CUSTOMIZATION_JSON]
        if (raw.isNullOrBlank()) {
            UiCustomizationConfig()
        } else {
            runCatching { json.decodeFromString<UiCustomizationConfig>(raw) }
                .getOrDefault(UiCustomizationConfig())
        }
    }

    val powerModeFlow: Flow<PowerMode> = context.sonicDataStore.data.map { prefs ->
        val raw = prefs[Keys.POWER_MODE]
        PowerMode.entries.firstOrNull { it.name == raw } ?: PowerMode.BALANCED
    }

    val stopOnCriticalThermalFlow: Flow<Boolean> = context.sonicDataStore.data.map { prefs ->
        prefs[Keys.STOP_ON_CRITICAL_THERMAL] ?: true
    }

    val floatingPanelEnabledFlow: Flow<Boolean> = context.sonicDataStore.data.map { prefs ->
        prefs[Keys.FLOATING_PANEL_ENABLED] ?: false
    }

    suspend fun saveCustomization(config: UiCustomizationConfig) {
        context.sonicDataStore.edit { prefs ->
            prefs[Keys.CUSTOMIZATION_JSON] = json.encodeToString(config)
        }
    }

    suspend fun savePowerMode(mode: PowerMode) {
        context.sonicDataStore.edit { prefs ->
            prefs[Keys.POWER_MODE] = mode.name
        }
    }

    suspend fun setStopOnCriticalThermal(enabled: Boolean) {
        context.sonicDataStore.edit { prefs ->
            prefs[Keys.STOP_ON_CRITICAL_THERMAL] = enabled
        }
    }

    suspend fun setFloatingPanelEnabled(enabled: Boolean) {
        context.sonicDataStore.edit { prefs ->
            prefs[Keys.FLOATING_PANEL_ENABLED] = enabled
        }
    }
}
