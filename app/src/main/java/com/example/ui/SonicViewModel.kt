package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SonicApplication
import com.example.data.local.BenchmarkRecordEntity
import com.example.data.local.SavedClickPresetEntity
import com.example.data.local.SavedSwipePresetEntity
import com.example.data.model.BasicClickConfig
import com.example.data.model.ClickPoint
import com.example.data.model.ConditionalConfig
import com.example.data.model.FullProfilePayload
import com.example.data.model.InstalledAppInfo
import com.example.data.model.PowerMode
import com.example.data.model.RouteRule
import com.example.data.model.RuntimeTelemetry
import com.example.data.model.SimulatorEstimate
import com.example.data.model.SwipeConfig
import com.example.data.model.SwipeSequenceItem
import com.example.data.model.TargetAppConfig
import com.example.data.model.UiCustomizationConfig
import com.example.engine.AccessibilityEngine
import com.example.engine.AutomationCoordinator
import com.example.engine.ConditionEngine
import com.example.engine.MatchedOfferResult
import com.example.engine.OfferTextContainer
import com.example.monitor.CostSimulator
import com.example.permission.PermissionManager
import com.example.permission.PermissionStatusItem
import com.example.service.SonicAutomationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SonicViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SonicApplication
    private val repo = app.profileRepository
    private val settings = app.settingsDataStore

    val activeProfile: StateFlow<FullProfilePayload> = AutomationCoordinator.activeProfile
    val telemetry: StateFlow<RuntimeTelemetry> = AutomationCoordinator.telemetry
    val powerMode: StateFlow<PowerMode> = AutomationCoordinator.powerMode
    val stopOnCriticalThermal: StateFlow<Boolean> = AutomationCoordinator.stopOnCriticalThermal
    val customization: StateFlow<UiCustomizationConfig> = AutomationCoordinator.customization
    val isFloatingVisible: StateFlow<Boolean> = AutomationCoordinator.isFloatingVisible
    val isProjectionActive: StateFlow<Boolean> = AutomationCoordinator.isProjectionActive
    val isAccessibilityConnected: StateFlow<Boolean> = AccessibilityEngine.isConnected

    val allProfiles: StateFlow<List<FullProfilePayload>> = repo.allProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val clickPresets: StateFlow<List<SavedClickPresetEntity>> = repo.clickPresetEntities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val swipePresets: StateFlow<List<SavedSwipePresetEntity>> = repo.swipePresetEntities
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val benchmarks: StateFlow<List<BenchmarkRecordEntity>> = repo.benchmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val simulatorEstimates: StateFlow<List<SimulatorEstimate>> = combine(
        activeProfile,
        powerMode,
        benchmarks
    ) { profile, mode, benchList ->
        CostSimulator.compareModes(profile, mode, benchList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _permissionStatuses = MutableStateFlow<List<PermissionStatusItem>>(emptyList())
    val permissionStatuses: StateFlow<List<PermissionStatusItem>> = _permissionStatuses.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _dryRunMatchResult = MutableStateFlow<String?>(null)
    val dryRunMatchResult: StateFlow<String?> = _dryRunMatchResult.asStateFlow()

    init {
        refreshPermissions()
        loadInstalledApps()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun refreshPermissions() {
        viewModelScope.launch(Dispatchers.Default) {
            val fgsRunning = PermissionManager.isServiceRunning(app, SonicAutomationService::class.java)
            val list = PermissionManager.getAllPermissionStatuses(
                context = app,
                isMediaProjectionActive = AutomationCoordinator.hasActiveMediaProjection(),
                isForegroundServiceRunning = fgsRunning
            )
            _permissionStatuses.value = list
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val apps = PermissionManager.queryLaunchableApps(app)
            _installedApps.value = apps
        }
    }

    // Global Controls
    fun setGlobalEnabled(enabled: Boolean) = AutomationCoordinator.setGlobalEnabled(enabled)
    fun toggleBasicClicker(enabled: Boolean) = AutomationCoordinator.toggleBasicClicker(enabled)
    fun toggleSwipeSequencer(enabled: Boolean) = AutomationCoordinator.toggleSwipeSequencer(enabled)
    fun toggleConditionalAutomation(enabled: Boolean) = AutomationCoordinator.toggleConditionalAutomation(enabled)
    fun togglePauseResume() = AutomationCoordinator.togglePauseResume()
    fun emergencyStop() = AutomationCoordinator.emergencyStop("Emergency STOP pressed")
    fun resetCounters() = AutomationCoordinator.resetCounters()
    fun respondPendingConfirmation(approved: Boolean) = AutomationCoordinator.respondToPendingConfirmation(approved)

    fun toggleFloatingPanel(show: Boolean) {
        val ok = AutomationCoordinator.showFloatingPanel(show)
        if (!ok && show) {
            _statusMessage.value = "Grant 'Display Over Other Apps' permission first."
        }
        viewModelScope.launch { settings.setFloatingPanelEnabled(ok && show) }
    }

    // Profile Mutations
    fun updateBasicClick(transform: (BasicClickConfig) -> BasicClickConfig) {
        val current = activeProfile.value
        val updated = current.copy(basicClick = transform(current.basicClick))
        saveProfileImmediate(updated)
    }

    fun updateSwipeConfig(transform: (SwipeConfig) -> SwipeConfig) {
        val current = activeProfile.value
        val updated = current.copy(swipeConfig = transform(current.swipeConfig))
        saveProfileImmediate(updated)
    }

    fun updateConditionalConfig(transform: (ConditionalConfig) -> ConditionalConfig) {
        val current = activeProfile.value
        val updated = current.copy(conditionalConfig = transform(current.conditionalConfig))
        saveProfileImmediate(updated)
    }

    fun updateTargetAppConfig(transform: (TargetAppConfig) -> TargetAppConfig) {
        val current = activeProfile.value
        val updated = current.copy(targetAppConfig = transform(current.targetAppConfig))
        saveProfileImmediate(updated)
    }

    private fun saveProfileImmediate(profile: FullProfilePayload) {
        AutomationCoordinator.updateActiveProfile(profile)
        viewModelScope.launch {
            repo.saveProfile(profile, makeActive = true)
        }
    }

    // Multi-point helpers
    fun addClickPoint() {
        updateBasicClick { cfg ->
            val idx = cfg.multiPoints.size
            val newPt = ClickPoint(
                id = "pt_${System.currentTimeMillis()}",
                label = "Point ${idx + 1}",
                x = 320f + (idx * 90f) % 480f,
                y = 850f + (idx * 120f) % 600f,
                enabled = true,
                intervalMs = cfg.globalIntervalMs,
                durationMs = cfg.clickDurationMs,
                delayAfterMs = 40L,
                repeatCount = 1,
                orderIndex = idx
            )
            cfg.copy(multiPoints = cfg.multiPoints + newPt)
        }
    }

    fun moveClickPoint(index: Int, delta: Int) {
        updateBasicClick { cfg ->
            val list = cfg.multiPoints.sortedBy { it.orderIndex }.toMutableList()
            val target = index + delta
            if (index !in list.indices || target !in list.indices) return@updateBasicClick cfg
            val item = list.removeAt(index)
            list.add(target, item)
            cfg.copy(multiPoints = list.mapIndexed { i, pt -> pt.copy(orderIndex = i) })
        }
    }

    fun deleteClickPoint(id: String) {
        updateBasicClick { cfg ->
            val remaining = cfg.multiPoints.filterNot { it.id == id }
                .mapIndexed { i, pt -> pt.copy(orderIndex = i) }
            cfg.copy(multiPoints = remaining)
        }
    }

    // Swipe sequence helpers
    fun addSwipeSequence() {
        updateSwipeConfig { cfg ->
            val idx = cfg.sequences.size
            val newSwipe = SwipeSequenceItem(
                id = "sw_${System.currentTimeMillis()}",
                label = "Swipe ${idx + 1}",
                startX = 540f,
                startY = 1700f,
                endX = 540f,
                endY = 650f,
                durationMs = 280L,
                intervalMs = 550L,
                delayAfterMs = 150L,
                enabled = true,
                orderIndex = idx
            )
            cfg.copy(sequences = cfg.sequences + newSwipe)
        }
    }

    fun deleteSwipeSequence(id: String) {
        updateSwipeConfig { cfg ->
            cfg.copy(
                sequences = cfg.sequences.filterNot { it.id == id }
                    .mapIndexed { i, s -> s.copy(orderIndex = i) }
            )
        }
    }

    // Presets
    fun saveClickPreset(name: String) {
        viewModelScope.launch {
            repo.saveClickPreset(name, activeProfile.value.basicClick)
            _statusMessage.value = "Saved click preset '$name'"
        }
    }

    fun applyClickPreset(entity: SavedClickPresetEntity) {
        val decoded = repo.decodeClickPreset(entity.configJson) ?: return
        updateBasicClick { decoded }
        _statusMessage.value = "Loaded click preset '${entity.name}'"
    }

    fun deleteClickPreset(id: String) {
        viewModelScope.launch { repo.deleteClickPreset(id) }
    }

    fun saveSwipePreset(name: String) {
        viewModelScope.launch {
            repo.saveSwipePreset(name, activeProfile.value.swipeConfig)
            _statusMessage.value = "Saved swipe preset '$name'"
        }
    }

    fun applySwipePreset(entity: SavedSwipePresetEntity) {
        val decoded = repo.decodeSwipePreset(entity.configJson) ?: return
        updateSwipeConfig { decoded }
        _statusMessage.value = "Loaded swipe preset '${entity.name}'"
    }

    fun deleteSwipePreset(id: String) {
        viewModelScope.launch { repo.deleteSwipePreset(id) }
    }

    // Route & Fare dry-run logic tester
    fun runConditionDryTest(sampleCardText: String) {
        val lines = sampleCardText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val container = OfferTextContainer(
            id = "dry_test",
            texts = lines,
            combinedText = sampleCardText,
            bounds = android.graphics.Rect(0, 0, 1080, 500),
            clickableNodes = emptyList()
        )
        val matched: MatchedOfferResult? = ConditionEngine.evaluateContainers(
            listOf(container),
            activeProfile.value.conditionalConfig
        )
        _dryRunMatchResult.value = if (matched != null) {
            "MATCHED: ${matched.summaryText} -> Would tap Confirm"
        } else {
            val fares = ConditionEngine.extractFares(
                sampleCardText,
                activeProfile.value.conditionalConfig.fareRule.normalizeCurrency
            )
            "NO MATCH · Extracted fares: ${if (fares.isEmpty()) "none" else fares.joinToString()}"
        }
    }

    // Profile management
    fun createProfile(name: String) {
        viewModelScope.launch {
            val created = repo.createProfile(name, activeProfile.value)
            _statusMessage.value = "Created profile '${created.name}'"
        }
    }

    fun renameProfile(id: String, name: String) {
        viewModelScope.launch { repo.renameProfile(id, name) }
    }

    fun duplicateProfile(profile: FullProfilePayload) {
        viewModelScope.launch {
            val copy = repo.duplicateProfile(profile)
            _statusMessage.value = "Duplicated '${copy.name}'"
        }
    }

    fun activateProfile(id: String) {
        viewModelScope.launch { repo.activateProfile(id) }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch { repo.deleteProfile(id) }
    }

    // SAF Backup / Restore / Export / Import
    fun exportToUri(uri: Uri, exportAllBundle: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val jsonText = if (exportAllBundle) {
                        repo.exportFullBackupJson(customization.value)
                    } else {
                        repo.exportProfileJson(activeProfile.value)
                    }
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonText.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open output stream")
                }
            }
            _statusMessage.value = if (result.isSuccess) {
                if (exportAllBundle) "Full backup exported via SAF" else "Profile exported via SAF"
            } else {
                "Export failed: ${result.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            val textResult = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Cannot open selected file")
                }
            }
            val raw = textResult.getOrNull()
            if (raw == null) {
                _statusMessage.value = "Import failed: ${textResult.exceptionOrNull()?.localizedMessage}"
                return@launch
            }
            val imported = repo.importJson(raw)
            if (imported.isSuccess) {
                imported.getOrNull()?.let { restoredCustom ->
                    settings.saveCustomization(restoredCustom)
                }
                _statusMessage.value = "Imported configuration successfully"
            } else {
                _statusMessage.value = "Invalid JSON profile: ${imported.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    // Customization & Power Mode
    fun updateCustomization(transform: (UiCustomizationConfig) -> UiCustomizationConfig) {
        val next = transform(customization.value)
        AutomationCoordinator.updateCustomization(next)
        viewModelScope.launch { settings.saveCustomization(next) }
    }

    fun setPowerMode(mode: PowerMode) {
        AutomationCoordinator.updatePowerMode(mode)
        viewModelScope.launch { settings.savePowerMode(mode) }
    }

    fun setStopOnCriticalThermal(enabled: Boolean) {
        AutomationCoordinator.updateStopOnCriticalThermal(enabled)
        viewModelScope.launch { settings.setStopOnCriticalThermal(enabled) }
    }

    fun releaseProjection() {
        AutomationCoordinator.releaseMediaProjection()
        refreshPermissions()
    }

    fun openSystemIntent(intent: Intent) {
        runCatching { app.startActivity(intent) }
    }
}
