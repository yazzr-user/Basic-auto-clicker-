package com.example

import android.app.Application
import com.example.data.local.SettingsDataStore
import com.example.data.local.SonicDatabase
import com.example.data.repository.ProfileRepository
import com.example.engine.AutomationCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SonicApplication : Application() {

    lateinit var database: SonicDatabase
        private set
    lateinit var profileRepository: ProfileRepository
        private set
    lateinit var settingsDataStore: SettingsDataStore
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        database = SonicDatabase.getInstance(this)
        profileRepository = ProfileRepository(database.sonicDao())
        settingsDataStore = SettingsDataStore(this)
        AutomationCoordinator.initialize(this, profileRepository)

        appScope.launch {
            val active = profileRepository.ensureDefaultProfileExists()
            AutomationCoordinator.updateActiveProfile(active)
        }
        appScope.launch {
            profileRepository.activeProfile.collect { profile ->
                if (profile != null) {
                    AutomationCoordinator.updateActiveProfile(profile)
                }
            }
        }
        appScope.launch {
            settingsDataStore.customizationFlow.collect { config ->
                AutomationCoordinator.updateCustomization(config)
            }
        }
        appScope.launch {
            settingsDataStore.powerModeFlow.collect { mode ->
                AutomationCoordinator.updatePowerMode(mode)
            }
        }
        appScope.launch {
            settingsDataStore.stopOnCriticalThermalFlow.collect { enabled ->
                AutomationCoordinator.updateStopOnCriticalThermal(enabled)
            }
        }
    }
}
