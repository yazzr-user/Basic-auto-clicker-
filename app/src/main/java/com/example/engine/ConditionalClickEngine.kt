package com.example.engine

import android.os.SystemClock
import com.example.data.model.ConditionalConfig
import com.example.data.model.DetectionMode
import com.example.data.model.PowerMode
import com.example.data.model.TargetAppConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ConditionalClickEngine(
    private val ocrEngine: OcrEngine,
    private val onScanTelemetry: (
        ocrLatencyMs: Long,
        detectionLatencyMs: Long,
        offerSummary: String,
        actionStatus: String,
        matchIncrement: Boolean
    ) -> Unit,
    private val onRequestUserConfirmation: suspend (MatchedOfferResult) -> Boolean,
    private val onStoppedWithReason: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    @Volatile
    private var paused: Boolean = false

    private var lastTriggerTimeMs = 0L
    private var lastOfferSignature: String? = null
    private val recentClickTimestamps = ArrayDeque<Long>()

    fun isRunning(): Boolean = job?.isActive == true

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
    }

    fun start(
        config: ConditionalConfig,
        targetAppConfig: TargetAppConfig,
        powerMode: PowerMode,
        ownPackageName: String
    ) {
        stop()
        paused = false
        lastOfferSignature = null
        recentClickTimestamps.clear()

        if (!AccessibilityEngine.isReady()) {
            onStoppedWithReason("Accessibility Service is not enabled")
            return
        }

        if (config.detectionMode == DetectionMode.OCR_ONLY && !ocrEngine.hasActiveProjection()) {
            onStoppedWithReason("MediaProjection screen capture not authorized for OCR mode")
            return
        }

        job = scope.launch {
            while (isActive) {
                while (paused && isActive) delay(40L)
                if (!isActive) break

                if (!AccessibilityEngine.isReady()) {
                    onStoppedWithReason("Accessibility Service revoked")
                    break
                }

                // Target app foreground verification
                val fgPkg = AccessibilityEngine.foregroundPackage.value
                if (targetAppConfig.restrictToSelectedApps && targetAppConfig.selectedPackages.isNotEmpty()) {
                    if (fgPkg != null && fgPkg != ownPackageName && fgPkg !in targetAppConfig.selectedPackages) {
                        if (targetAppConfig.stopWhenLeavingTargetApp) {
                            onStoppedWithReason("Left selected target app ($fgPkg)")
                            break
                        } else {
                            onScanTelemetry(0L, 0L, "Waiting for target app", "Paused off-target ($fgPkg)", false)
                            delay(250L)
                            continue
                        }
                    }
                }

                val scanStartNs = SystemClock.elapsedRealtimeNanos()
                var ocrLatencyMs = 0L
                var matched: MatchedOfferResult? = null
                var ocrFallbackFrame: OcrScreenResult? = null

                // Step 1: Accessibility Inspection
                if (config.detectionMode == DetectionMode.ACCESSIBILITY_ONLY ||
                    config.detectionMode == DetectionMode.HYBRID
                ) {
                    val snapshot = AccessibilityEngine.captureScreenSnapshot()
                    if (snapshot != null && snapshot.containers.isNotEmpty()) {
                        matched = ConditionEngine.evaluateContainers(snapshot.containers, config)
                    }
                }

                // Step 2: OCR Inspection (if OCR_ONLY or Hybrid fallback when Accessibility didn't expose match)
                if (matched == null && (config.detectionMode == DetectionMode.OCR_ONLY ||
                        (config.detectionMode == DetectionMode.HYBRID && ocrEngine.hasActiveProjection()))
                ) {
                    val ocrResult = ocrEngine.captureAndRecognize()
                    if (ocrResult != null) {
                        ocrLatencyMs = ocrResult.processingTimeMs
                        ocrFallbackFrame = ocrResult
                        matched = ConditionEngine.evaluateContainers(ocrResult.containers, config)
                    }
                }

                val detectionLatencyMs = ((SystemClock.elapsedRealtimeNanos() - scanStartNs) / 1_000_000L)
                    .coerceAtLeast(1L)

                if (matched == null) {
                    val modeText = if (config.detectionMode == DetectionMode.HYBRID && !ocrEngine.hasActiveProjection()) {
                        "Scanning Accessibility (OCR standby)"
                    } else {
                        "Scanning (${config.detectionMode.name})"
                    }
                    onScanTelemetry(
                        ocrLatencyMs,
                        detectionLatencyMs,
                        "No matching Route + Fare offer",
                        modeText,
                        false
                    )
                } else {
                    val now = System.currentTimeMillis()
                    val withinCooldown = (now - lastTriggerTimeMs) < config.cooldownMs
                    val isDuplicate = config.duplicateClickPrevention && lastOfferSignature == matched.offerSignature

                    // Prune click timestamps older than 60s
                    while (recentClickTimestamps.isNotEmpty() && now - recentClickTimestamps.first() > 60_000L) {
                        recentClickTimestamps.removeFirst()
                    }
                    val rateLimited = recentClickTimestamps.size >= config.maxClicksPerMinute.coerceAtLeast(1)

                    if (withinCooldown || isDuplicate || rateLimited) {
                        val reason = when {
                            isDuplicate -> "Duplicate offer blocked"
                            withinCooldown -> "Cooldown active"
                            else -> "Safety rate cap (${config.maxClicksPerMinute}/min)"
                        }
                        onScanTelemetry(ocrLatencyMs, detectionLatencyMs, matched.summaryText, reason, false)
                    } else {
                        var proceed = true
                        if (config.requireUserConfirmation && !config.testModeOnly) {
                            onScanTelemetry(
                                ocrLatencyMs,
                                detectionLatencyMs,
                                matched.summaryText,
                                "Awaiting user confirmation",
                                false
                            )
                            proceed = onRequestUserConfirmation(matched)
                        }

                        if (proceed) {
                            val clickResult = executeConfirmAction(matched, config, ocrFallbackFrame)
                            when (clickResult) {
                                is ConfirmClickResult.ClickedViaAccessibilityNode -> {
                                    lastTriggerTimeMs = now
                                    lastOfferSignature = matched.offerSignature
                                    recentClickTimestamps.addLast(now)
                                    onScanTelemetry(
                                        ocrLatencyMs,
                                        detectionLatencyMs,
                                        matched.summaryText,
                                        "Confirmed via Accessibility (${clickResult.label})",
                                        true
                                    )
                                }
                                is ConfirmClickResult.ClickedViaGestureFallback -> {
                                    lastTriggerTimeMs = now
                                    lastOfferSignature = matched.offerSignature
                                    recentClickTimestamps.addLast(now)
                                    onScanTelemetry(
                                        ocrLatencyMs,
                                        detectionLatencyMs,
                                        matched.summaryText,
                                        "Confirmed via OCR/Gesture (${clickResult.x.toInt()},${clickResult.y.toInt()})",
                                        true
                                    )
                                }
                                is ConfirmClickResult.TestModeMatchOnly -> {
                                    lastTriggerTimeMs = now
                                    lastOfferSignature = matched.offerSignature
                                    onScanTelemetry(
                                        ocrLatencyMs,
                                        detectionLatencyMs,
                                        matched.summaryText,
                                        "TEST MODE match: '${clickResult.label}' (no click)",
                                        true
                                    )
                                }
                                is ConfirmClickResult.NotFound -> {
                                    onScanTelemetry(
                                        ocrLatencyMs,
                                        detectionLatencyMs,
                                        matched.summaryText,
                                        clickResult.reason,
                                        false
                                    )
                                }
                            }
                        } else {
                            onScanTelemetry(ocrLatencyMs, detectionLatencyMs, matched.summaryText, "User skipped offer", false)
                        }
                    }
                }

                val baseWait = config.ocrIntervalMs.coerceIn(10L, 2000L)
                val adjustedWait = when (powerMode) {
                    PowerMode.ECO -> (baseWait * 1.4f).toLong().coerceIn(50L, 2500L)
                    PowerMode.BALANCED -> baseWait
                    PowerMode.PERFORMANCE -> baseWait
                }
                delay(adjustedWait)
            }
        }
    }

    private suspend fun executeConfirmAction(
        matched: MatchedOfferResult,
        config: ConditionalConfig,
        cachedOcrResult: OcrScreenResult?
    ): ConfirmClickResult {
        // 1. Try Accessibility Node Click
        val nodeResult = AccessibilityEngine.tryClickConfirmNode(
            keywords = config.confirmButtonKeywords,
            preferredContainerBounds = matched.containerBounds,
            testModeOnly = config.testModeOnly
        )
        if (nodeResult is ConfirmClickResult.ClickedViaAccessibilityNode ||
            nodeResult is ConfirmClickResult.TestModeMatchOnly
        ) {
            return nodeResult
        }

        // 2. Try Accessibility Button Bounds Tap Fallback
        val snapshot = AccessibilityEngine.captureScreenSnapshot()
        val accButton = snapshot?.allButtons?.firstOrNull { btn ->
            config.confirmButtonKeywords.any { kw ->
                kw.isNotBlank() && btn.text.contains(kw.trim(), ignoreCase = true)
            }
        }
        if (accButton != null) {
            val cx = accButton.bounds.exactCenterX()
            val cy = accButton.bounds.exactCenterY()
            if (config.testModeOnly) {
                return ConfirmClickResult.TestModeMatchOnly(accButton.text, cx, cy)
            }
            if (AccessibilityEngine.dispatchTap(cx, cy, 45L)) {
                return ConfirmClickResult.ClickedViaGestureFallback(cx, cy, accButton.text)
            }
        }

        // 3. OCR Bounding-Box Coordinate Fallback
        val ocrResult = cachedOcrResult ?: if (ocrEngine.hasActiveProjection()) ocrEngine.captureAndRecognize() else null
        val ocrBtn = ocrResult?.findBestButtonBounds(config.confirmButtonKeywords, matched.containerBounds)
        if (ocrBtn != null) {
            val (label, rect) = ocrBtn
            val cx = rect.exactCenterX()
            val cy = rect.exactCenterY()
            if (config.testModeOnly) {
                return ConfirmClickResult.TestModeMatchOnly(label, cx, cy)
            }
            if (AccessibilityEngine.dispatchTap(cx, cy, 45L)) {
                return ConfirmClickResult.ClickedViaGestureFallback(cx, cy, label)
            }
        }

        return ConfirmClickResult.NotFound("Offer matched, but Confirm button not located")
    }

    fun stop() {
        paused = false
        job?.cancel()
        job = null
    }
}
