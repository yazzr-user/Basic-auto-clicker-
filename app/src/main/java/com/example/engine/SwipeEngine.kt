package com.example.engine

import com.example.data.model.SwipeConfig
import com.example.data.model.TargetAppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SwipeEngine(
    private val onSwipeExecuted: (String) -> Unit,
    private val onCompleted: () -> Unit,
    private val onStoppedWithReason: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    @Volatile
    private var paused: Boolean = false

    fun isRunning(): Boolean = job?.isActive == true

    fun setPaused(isPaused: Boolean) {
        paused = isPaused
    }

    fun start(
        config: SwipeConfig,
        targetAppConfig: TargetAppConfig,
        ownPackageName: String,
        testModeOnly: Boolean
    ) {
        stop()
        paused = false

        if (!AccessibilityEngine.isReady()) {
            onStoppedWithReason("Accessibility Service is not enabled")
            return
        }

        val activeSwipes = config.sequences
            .filter { it.enabled }
            .sortedBy { it.orderIndex }

        if (activeSwipes.isEmpty()) {
            onStoppedWithReason("No enabled swipe sequences")
            return
        }

        job = scope.launch {
            if (config.initialDelayMs > 0L) {
                delay(config.initialDelayMs)
            }

            var loop = 0
            while (isActive) {
                if (!config.unlimitedLoops && loop >= config.loopCount) {
                    onCompleted()
                    break
                }

                for (swipe in activeSwipes) {
                    if (!isActive) break
                    while (paused && isActive) delay(40L)
                    if (!isActive) break

                    if (!AccessibilityEngine.isReady()) {
                        onStoppedWithReason("Accessibility Service revoked")
                        return@launch
                    }

                    if (targetAppConfig.restrictToSelectedApps && targetAppConfig.selectedPackages.isNotEmpty()) {
                        val fg = AccessibilityEngine.foregroundPackage.value
                        if (fg != null && fg != ownPackageName && fg !in targetAppConfig.selectedPackages) {
                            if (targetAppConfig.stopWhenLeavingTargetApp) {
                                onStoppedWithReason("Left selected target app ($fg)")
                                return@launch
                            } else {
                                delay(200L)
                                continue
                            }
                        }
                    }

                    val duration = swipe.durationMs.coerceIn(50L, 4000L)
                    val ok = if (testModeOnly) {
                        delay(duration)
                        true
                    } else {
                        AccessibilityEngine.dispatchSwipe(
                            swipe.startX,
                            swipe.startY,
                            swipe.endX,
                            swipe.endY,
                            duration
                        )
                    }

                    if (ok) {
                        onSwipeExecuted(
                            "${swipe.label} (${swipe.startX.toInt()},${swipe.startY.toInt()} → ${swipe.endX.toInt()},${swipe.endY.toInt()})"
                        )
                    }

                    val waitInterval = swipe.intervalMs.coerceIn(10L, 5000L)
                    delay(waitInterval + swipe.delayAfterMs.coerceAtLeast(0L))
                }
                loop++
            }
        }
    }

    fun stop() {
        paused = false
        job?.cancel()
        job = null
    }
}
