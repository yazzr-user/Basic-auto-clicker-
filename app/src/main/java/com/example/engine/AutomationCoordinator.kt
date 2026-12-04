package com.example.engine

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import com.example.data.model.FullProfilePayload
import com.example.data.model.PowerMode
import com.example.data.model.RuntimeTelemetry
import com.example.data.model.UiCustomizationConfig
import com.example.data.repository.ProfileRepository
import com.example.monitor.ResourceMonitor
import com.example.overlay.FloatingOverlayManager
import com.example.service.SonicAutomationService
import com.example.service.SonicScreenCaptureService
import com.example.widget.SonicAppWidgetProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object AutomationCoordinator {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var appContext: Context
    private lateinit var repository: ProfileRepository
    private lateinit var ocrEngine: OcrEngine
    private lateinit var resourceMonitor: ResourceMonitor
    private lateinit var overlayManager: FloatingOverlayManager

    private lateinit var basicEngine: BasicClickEngine
    private lateinit var swipeEngine: SwipeEngine
    private lateinit var conditionalEngine: ConditionalClickEngine

    private var telemetryJob: Job? = null
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    private val _telemetry = MutableStateFlow(RuntimeTelemetry())
    val telemetry: StateFlow<RuntimeTelemetry> = _telemetry.asStateFlow()

    private val _activeProfile = MutableStateFlow(FullProfilePayload(id = "init", name = "Default"))
    val activeProfile: StateFlow<FullProfilePayload> = _activeProfile.asStateFlow()

    private val _powerMode = MutableStateFlow(PowerMode.BALANCED)
    val powerMode: StateFlow<PowerMode> = _powerMode.asStateFlow()

    private val _stopOnCriticalThermal = MutableStateFlow(true)
    val stopOnCriticalThermal: StateFlow<Boolean> = _stopOnCriticalThermal.asStateFlow()

    private val _isFloatingVisible = MutableStateFlow(false)
    val isFloatingVisible: StateFlow<Boolean> = _isFloatingVisible.asStateFlow()

    private val _customization = MutableStateFlow(UiCustomizationConfig())
    val customization: StateFlow<UiCustomizationConfig> = _customization.asStateFlow()

    private val _isProjectionActive = MutableStateFlow(false)
    val isProjectionActive: StateFlow<Boolean> = _isProjectionActive.asStateFlow()

    private var initialized = false
    private val intervalSamples = ArrayDeque<Long>()
    private val ocrLatencySamples = ArrayDeque<Long>()
    private val detectionLatencySamples = ArrayDeque<Long>()

    fun initialize(context: Context, repo: ProfileRepository) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        repository = repo
        ocrEngine = OcrEngine(appContext)
        resourceMonitor = ResourceMonitor(appContext)
        overlayManager = FloatingOverlayManager(appContext)

        basicEngine = BasicClickEngine(
            onTelemetryUpdate = { clickInc, reqMs, actMs, status ->
                if (clickInc) intervalSamples.addLast(actMs)
                if (intervalSamples.size > 40) intervalSamples.removeFirst()
                _telemetry.update { cur ->
                    cur.copy(
                        clickCount = if (clickInc) cur.clickCount + 1 else cur.clickCount,
                        requestedIntervalMs = reqMs,
                        actualIntervalMs = actMs,
                        lastActionStatus = status
                    )
                }
                overlayManager.updateTelemetry(_telemetry.value)
                SonicAppWidgetProvider.requestUpdate(appContext)
            },
            onCompleted = {
                _telemetry.update { it.copy(isBasicActive = false, lastActionStatus = "Click sequence completed") }
                syncGlobalFlagAndRecordBenchmark("BASIC")
            },
            onStoppedWithReason = { reason ->
                _telemetry.update {
                    it.copy(
                        isBasicActive = false,
                        lastActionStatus = reason,
                        lastStoppedReason = reason
                    )
                }
                syncGlobalFlagAndRecordBenchmark("BASIC")
            }
        )

        swipeEngine = SwipeEngine(
            onSwipeExecuted = { status ->
                _telemetry.update { cur ->
                    cur.copy(
                        swipeCount = cur.swipeCount + 1,
                        lastActionStatus = status
                    )
                }
                overlayManager.updateTelemetry(_telemetry.value)
            },
            onCompleted = {
                _telemetry.update { it.copy(isSwipeActive = false, lastActionStatus = "Swipe sequence completed") }
                syncGlobalFlagAndRecordBenchmark("BASIC")
            },
            onStoppedWithReason = { reason ->
                _telemetry.update {
                    it.copy(
                        isSwipeActive = false,
                        lastActionStatus = reason,
                        lastStoppedReason = reason
                    )
                }
                syncGlobalFlagAndRecordBenchmark("BASIC")
            }
        )

        conditionalEngine = ConditionalClickEngine(
            ocrEngine = ocrEngine,
            onScanTelemetry = { ocrMs, detMs, summary, status, matchInc ->
                if (ocrMs > 0L) {
                    ocrLatencySamples.addLast(ocrMs)
                    if (ocrLatencySamples.size > 30) ocrLatencySamples.removeFirst()
                }
                detectionLatencySamples.addLast(detMs)
                if (detectionLatencySamples.size > 30) detectionLatencySamples.removeFirst()

                _telemetry.update { cur ->
                    cur.copy(
                        ocrLatencyMs = if (ocrMs > 0L) ocrMs else cur.ocrLatencyMs,
                        detectionLatencyMs = detMs,
                        lastOfferSummary = summary,
                        lastActionStatus = status,
                        conditionalMatchCount = if (matchInc) cur.conditionalMatchCount + 1 else cur.conditionalMatchCount
                    )
                }
                overlayManager.updateTelemetry(_telemetry.value)
                if (matchInc) SonicAppWidgetProvider.requestUpdate(appContext)
            },
            onRequestUserConfirmation = { matched ->
                val deferred = CompletableDeferred<Boolean>()
                confirmationDeferred?.cancel()
                confirmationDeferred = deferred
                _telemetry.update { it.copy(pendingConfirmationOffer = matched.summaryText) }
                overlayManager.showConfirmationPrompt(matched.summaryText) { approved ->
                    _telemetry.update { it.copy(pendingConfirmationOffer = null) }
                    deferred.complete(approved)
                }
                deferred.await()
            },
            onStoppedWithReason = { reason ->
                _telemetry.update {
                    it.copy(
                        isConditionalActive = false,
                        lastActionStatus = reason,
                        lastStoppedReason = reason
                    )
                }
                syncGlobalFlagAndRecordBenchmark(_activeProfile.value.conditionalConfig.detectionMode.name)
            }
        )

        scope.launch {
            ocrEngine.isProjectionActive.collect { active ->
                _isProjectionActive.value = active
            }
        }

        scope.launch {
            AccessibilityEngine.foregroundPackage.collect { pkg ->
                _telemetry.update { it.copy(activeForegroundPackage = pkg) }
                // Auto-switch bound profile when foreground app changes if configured
                val bindings = _activeProfile.value.targetAppConfig.appProfileBindings
                val boundProfileId = pkg?.let { bindings[it] }
                if (!boundProfileId.isNullOrBlank() && boundProfileId != _activeProfile.value.id) {
                    repository.activateProfile(boundProfileId)
                }
            }
        }

        startResourcePolling()
    }

    fun updateActiveProfile(profile: FullProfilePayload) {
        _activeProfile.value = profile
        overlayManager.updateProfile(profile)
    }

    fun updatePowerMode(mode: PowerMode) {
        _powerMode.value = mode
    }

    fun updateStopOnCriticalThermal(enabled: Boolean) {
        _stopOnCriticalThermal.value = enabled
    }

    fun updateCustomization(config: UiCustomizationConfig) {
        _customization.value = config
        overlayManager.updateCustomization(config)
    }

    fun attachMediaProjection(projection: MediaProjection) {
        if (!initialized) return
        ocrEngine.attachMediaProjection(projection)
    }

    fun hasActiveMediaProjection(): Boolean = initialized && ocrEngine.hasActiveProjection()

    fun releaseMediaProjection() {
        if (!initialized) return
        ocrEngine.releaseProjection()
        runCatching {
            appContext.stopService(Intent(appContext, SonicScreenCaptureService::class.java))
        }
    }

    fun respondToPendingConfirmation(approved: Boolean) {
        _telemetry.update { it.copy(pendingConfirmationOffer = null) }
        confirmationDeferred?.complete(approved)
        confirmationDeferred = null
    }

    fun setGlobalEnabled(enabled: Boolean) {
        if (!enabled) {
            emergencyStop("Global switch turned OFF")
            return
        }
        _telemetry.update { it.copy(isGlobalEnabled = true, lastStoppedReason = null, lastActionStatus = "Master armed") }
        ensureAutomationForegroundService()
        SonicAppWidgetProvider.requestUpdate(appContext)
    }

    fun toggleBasicClicker(enabled: Boolean) {
        if (!enabled) {
            basicEngine.stop()
            _telemetry.update { it.copy(isBasicActive = false, lastActionStatus = "Basic clicker stopped") }
            syncGlobalFlagAndRecordBenchmark("BASIC")
            return
        }
        val profile = _activeProfile.value
        if (!AccessibilityEngine.isReady()) {
            _telemetry.update {
                it.copy(
                    isBasicActive = false,
                    lastStoppedReason = "Enable Accessibility Service first",
                    lastActionStatus = "Blocked: Accessibility off"
                )
            }
            return
        }
        ensureAutomationForegroundService()
        _telemetry.update {
            it.copy(
                isGlobalEnabled = true,
                isBasicActive = true,
                isPaused = false,
                lastStoppedReason = null,
                lastActionStatus = "Basic clicker running"
            )
        }
        basicEngine.start(
            config = profile.basicClick,
            targetAppConfig = profile.targetAppConfig,
            powerMode = _powerMode.value,
            ownPackageName = appContext.packageName,
            testModeOnly = profile.conditionalConfig.testModeOnly
        )
        SonicAppWidgetProvider.requestUpdate(appContext)
    }

    fun toggleSwipeSequencer(enabled: Boolean) {
        if (!enabled) {
            swipeEngine.stop()
            _telemetry.update { it.copy(isSwipeActive = false, lastActionStatus = "Auto swipe stopped") }
            syncGlobalFlagAndRecordBenchmark("BASIC")
            return
        }
        val profile = _activeProfile.value
        if (!AccessibilityEngine.isReady()) {
            _telemetry.update {
                it.copy(
                    isSwipeActive = false,
                    lastStoppedReason = "Enable Accessibility Service first",
                    lastActionStatus = "Blocked: Accessibility off"
                )
            }
            return
        }
        ensureAutomationForegroundService()
        _telemetry.update {
            it.copy(
                isGlobalEnabled = true,
                isSwipeActive = true,
                isPaused = false,
                lastStoppedReason = null,
                lastActionStatus = "Auto swipe running"
            )
        }
        swipeEngine.start(
            config = profile.swipeConfig,
            targetAppConfig = profile.targetAppConfig,
            ownPackageName = appContext.packageName,
            testModeOnly = profile.conditionalConfig.testModeOnly
        )
        SonicAppWidgetProvider.requestUpdate(appContext)
    }

    fun toggleConditionalAutomation(enabled: Boolean) {
        if (!enabled) {
            conditionalEngine.stop()
            _telemetry.update { it.copy(isConditionalActive = false, lastActionStatus = "Smart Route+Fare stopped") }
            syncGlobalFlagAndRecordBenchmark(_activeProfile.value.conditionalConfig.detectionMode.name)
            return
        }
        val profile = _activeProfile.value
        if (!AccessibilityEngine.isReady()) {
            _telemetry.update {
                it.copy(
                    isConditionalActive = false,
                    lastStoppedReason = "Enable Accessibility Service first",
                    lastActionStatus = "Blocked: Accessibility off"
                )
            }
            return
        }
        ensureAutomationForegroundService()
        _telemetry.update {
            it.copy(
                isGlobalEnabled = true,
                isConditionalActive = true,
                isPaused = false,
                lastStoppedReason = null,
                lastActionStatus = "Monitoring Route + Fare"
            )
        }
        conditionalEngine.start(
            config = profile.conditionalConfig,
            targetAppConfig = profile.targetAppConfig,
            powerMode = _powerMode.value,
            ownPackageName = appContext.packageName
        )
        SonicAppWidgetProvider.requestUpdate(appContext)
    }

    fun togglePauseResume() {
        val currentlyPaused = _telemetry.value.isPaused
        val nextPaused = !currentlyPaused
        basicEngine.setPaused(nextPaused)
        swipeEngine.setPaused(nextPaused)
        conditionalEngine.setPaused(nextPaused)
        _telemetry.update {
            it.copy(
                isPaused = nextPaused,
                lastActionStatus = if (nextPaused) "Paused" else "Resumed"
            )
        }
        overlayManager.updateTelemetry(_telemetry.value)
        SonicAppWidgetProvider.requestUpdate(appContext)
    }

    fun emergencyStop(reason: String = "Emergency STOP triggered") {
        basicEngine.stop()
        swipeEngine.stop()
        conditionalEngine.stop()
        confirmationDeferred?.complete(false)
        confirmationDeferred = null
        _telemetry.update {
            it.copy(
                isGlobalEnabled = false,
                isBasicActive = false,
                isConditionalActive = false,
                isSwipeActive = false,
                isPaused = false,
                pendingConfirmationOffer = null,
                lastActionStatus = reason,
                lastStoppedReason = reason
            )
        }
        overlayManager.updateTelemetry(_telemetry.value)
        SonicAppWidgetProvider.requestUpdate(appContext)
    }

    fun onPermissionRevoked(reason: String) {
        emergencyStop("Safety stop: $reason")
    }

    fun showFloatingPanel(show: Boolean): Boolean {
        if (!initialized) return false
        if (show) {
            if (!android.provider.Settings.canDrawOverlays(appContext)) {
                _telemetry.update { it.copy(lastStoppedReason = "Grant Display Over Other Apps permission") }
                return false
            }
            ensureAutomationForegroundService()
            overlayManager.show(_activeProfile.value, _customization.value, _telemetry.value)
            _isFloatingVisible.value = true
            return true
        } else {
            overlayManager.hide()
            _isFloatingVisible.value = false
            return true
        }
    }

    fun addClickPointFromOverlay(x: Float, y: Float) {
        val current = _activeProfile.value
        val nextIndex = current.basicClick.multiPoints.size
        val newPoint = com.example.data.model.ClickPoint(
            id = "pt_${System.currentTimeMillis()}",
            label = "Point ${nextIndex + 1}",
            x = x,
            y = y,
            enabled = true,
            intervalMs = current.basicClick.globalIntervalMs,
            durationMs = current.basicClick.clickDurationMs,
            orderIndex = nextIndex
        )
        val updated = current.copy(
            basicClick = current.basicClick.copy(
                mode = com.example.data.model.BasicClickMode.MULTI_POINT,
                multiPoints = current.basicClick.multiPoints + newPoint
            )
        )
        scope.launch {
            repository.saveProfile(updated, makeActive = true)
        }
    }

    fun addSwipeFromOverlay(startX: Float, startY: Float, endX: Float, endY: Float) {
        val current = _activeProfile.value
        val nextIndex = current.swipeConfig.sequences.size
        val newSwipe = com.example.data.model.SwipeSequenceItem(
            id = "sw_${System.currentTimeMillis()}",
            label = "Swipe ${nextIndex + 1}",
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            orderIndex = nextIndex
        )
        val updated = current.copy(
            swipeConfig = current.swipeConfig.copy(
                enabled = true,
                sequences = current.swipeConfig.sequences + newSwipe
            )
        )
        scope.launch {
            repository.saveProfile(updated, makeActive = true)
        }
    }

    fun updateSinglePointCoordinates(x: Float, y: Float) {
        val current = _activeProfile.value
        val updated = current.copy(
            basicClick = current.basicClick.copy(
                singlePoint = current.basicClick.singlePoint.copy(x = x, y = y)
            )
        )
        scope.launch { repository.saveProfile(updated, makeActive = true) }
    }

    fun updateMultiPointCoordinates(pointId: String, x: Float, y: Float) {
        val current = _activeProfile.value
        val updatedList = current.basicClick.multiPoints.map {
            if (it.id == pointId) it.copy(x = x, y = y) else it
        }
        val updated = current.copy(
            basicClick = current.basicClick.copy(multiPoints = updatedList)
        )
        scope.launch { repository.saveProfile(updated, makeActive = true) }
    }

    fun resetCounters() {
        _telemetry.update {
            it.copy(clickCount = 0L, swipeCount = 0L, conditionalMatchCount = 0L)
        }
        resourceMonitor.resetPeakRam()
        overlayManager.updateTelemetry(_telemetry.value)
    }

    private fun ensureAutomationForegroundService() {
        runCatching {
            val intent = Intent(appContext, SonicAutomationService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        }
    }

    private fun syncGlobalFlagAndRecordBenchmark(modeKey: String) {
        val t = _telemetry.value
        val anyRunning = t.isBasicActive || t.isConditionalActive || t.isSwipeActive
        if (!anyRunning) {
            _telemetry.update { it.copy(isGlobalEnabled = false, isPaused = false) }
        }
        val avgInterval = if (intervalSamples.isNotEmpty()) intervalSamples.average().toLong() else t.actualIntervalMs
        val avgOcr = if (ocrLatencySamples.isNotEmpty()) ocrLatencySamples.average().toLong() else t.ocrLatencyMs
        val avgDet = if (detectionLatencySamples.isNotEmpty()) detectionLatencySamples.average().toLong() else t.detectionLatencyMs

        if (avgInterval > 0L || avgOcr > 0L || avgDet > 0L) {
            scope.launch(Dispatchers.IO) {
                repository.recordBenchmark(
                    modeKey = modeKey,
                    avgOcrLatencyMs = avgOcr,
                    avgDetectionLatencyMs = avgDet,
                    avgActualIntervalMs = avgInterval,
                    avgRamMb = t.currentRamMb,
                    peakRamMb = t.peakRamMb
                )
            }
        }
        SonicAppWidgetProvider.requestUpdate(appContext)
    }

    private fun startResourcePolling() {
        telemetryJob?.cancel()
        telemetryJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val t = _telemetry.value
                val snap = resourceMonitor.sampleSnapshot(
                    isBasicActive = t.isBasicActive,
                    isConditionalActive = t.isConditionalActive,
                    detectionMode = _activeProfile.value.conditionalConfig.detectionMode,
                    powerMode = _powerMode.value
                )
                _telemetry.update { cur ->
                    cur.copy(
                        currentRamMb = snap.currentRamMb,
                        peakRamMb = snap.peakRamMb,
                        cpuUsagePercent = snap.cpuUsagePercent,
                        batteryPercent = snap.batteryPercent,
                        isCharging = snap.isCharging,
                        estimatedDrainPctPerHour = snap.estimatedDrainPctPerHour,
                        thermalStatusLabel = snap.thermalStatusLabel,
                        thermalStatusCode = snap.thermalStatusCode
                    )
                }
                if (snap.isThermalCritical && _stopOnCriticalThermal.value &&
                    (t.isBasicActive || t.isConditionalActive || t.isSwipeActive)
                ) {
                    launch(Dispatchers.Main.immediate) {
                        emergencyStop("Critical thermal protection triggered (${snap.thermalStatusLabel})")
                    }
                }
                delay(1000L)
            }
        }
    }
}
