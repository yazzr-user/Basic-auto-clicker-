package com.example.engine

import android.os.SystemClock
import com.example.data.model.BasicClickConfig
import com.example.data.model.BasicClickMode
import com.example.data.model.PowerMode
import com.example.data.model.TargetAppConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class BasicClickEngine(
    private val onTelemetryUpdate: (
        clickIncrement: Boolean,
        requestedIntervalMs: Long,
        actualIntervalMs: Long,
        status: String
    ) -> Unit,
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
        config: BasicClickConfig,
        targetAppConfig: TargetAppConfig,
        powerMode: PowerMode,
        ownPackageName: String,
        testModeOnly: Boolean,
        maxClicksPerSecondCap: Int = 50
    ) {
        stop()
        paused = false

        if (!AccessibilityEngine.isReady()) {
            onStoppedWithReason("Accessibility Service is not enabled")
            return
        }

        val minSafeIntervalMs = maxOf(10L, 1000L / maxClicksPerSecondCap.coerceIn(1, 100))

        job = scope.launch {
            if (config.initialDelayMs > 0L) {
                delay(config.initialDelayMs)
            }

            var totalClicks = 0L
            var loopIndex = 0
            var lastTapCompleteNanos = 0L

            while (isActive) {
                while (paused && isActive) {
                    delay(40L)
                }
                if (!isActive) break

                if (!AccessibilityEngine.isReady()) {
                    onStoppedWithReason("Accessibility Service revoked")
                    break
                }

                // Target app foreground verification
                if (targetAppConfig.restrictToSelectedApps && targetAppConfig.selectedPackages.isNotEmpty()) {
                    val fg = AccessibilityEngine.foregroundPackage.value
                    if (fg != null && fg != ownPackageName && fg !in targetAppConfig.selectedPackages) {
                        if (targetAppConfig.stopWhenLeavingTargetApp) {
                            onStoppedWithReason("Left selected target app ($fg)")
                            break
                        } else {
                            delay(200L)
                            continue
                        }
                    }
                }

                if (config.mode == BasicClickMode.SINGLE_POINT) {
                    val pt = config.singlePoint
                    if (!pt.enabled) {
                        onStoppedWithReason("Single click point is disabled")
                        break
                    }
                    if (!config.unlimitedClicks && totalClicks >= config.clickCountLimit) {
                        onCompleted()
                        break
                    }

                    val requested = adjustForPowerMode(
                        config.globalIntervalMs.coerceIn(minSafeIntervalMs, 2000L),
                        powerMode
                    )
                    val duration = config.clickDurationMs.coerceIn(10L, 1500L)

                    val startNs = SystemClock.elapsedRealtimeNanos()
                    val success = if (testModeOnly) {
                        delay(duration)
                        true
                    } else {
                        AccessibilityEngine.dispatchTap(pt.x, pt.y, duration)
                    }
                    val nowNs = SystemClock.elapsedRealtimeNanos()
                    val measuredInterval = if (lastTapCompleteNanos > 0L) {
                        ((nowNs - lastTapCompleteNanos) / 1_000_000L).coerceAtLeast(1L)
                    } else {
                        requested
                    }
                    lastTapCompleteNanos = nowNs

                    if (success) {
                        totalClicks++
                        onTelemetryUpdate(
                            true,
                            requested,
                            measuredInterval,
                            if (testModeOnly) "Test tap @ (${pt.x.toInt()}, ${pt.y.toInt()})"
                            else "Tapped (${pt.x.toInt()}, ${pt.y.toInt()})"
                        )
                    }

                    val elapsedMs = (nowNs - startNs) / 1_000_000L
                    val remainingWait = (requested - elapsedMs).coerceAtLeast(1L)
                    delay(remainingWait)
                } else {
                    // MULTI_POINT
                    if (!config.unlimitedLoops && loopIndex >= config.loopCount) {
                        onCompleted()
                        break
                    }

                    val activePoints = config.multiPoints
                        .filter { it.enabled }
                        .sortedBy { it.orderIndex }

                    if (activePoints.isEmpty()) {
                        onStoppedWithReason("No enabled click points in sequence")
                        break
                    }

                    for (pt in activePoints) {
                        if (!isActive) break
                        while (paused && isActive) delay(40L)
                        if (!isActive) break
                        if (!config.unlimitedClicks && totalClicks >= config.clickCountLimit) {
                            onCompleted()
                            return@launch
                        }

                        val repeats = pt.repeatCount.coerceIn(1, 100)
                        for (rep in 0 until repeats) {
                            if (!isActive) break
                            while (paused && isActive) delay(40L)
                            if (!config.unlimitedClicks && totalClicks >= config.clickCountLimit) {
                                onCompleted()
                                return@launch
                            }

                            val baseInterval = if (config.usePerPointInterval) pt.intervalMs else config.globalIntervalMs
                            val requested = adjustForPowerMode(
                                baseInterval.coerceIn(minSafeIntervalMs, 2000L),
                                powerMode
                            )
                            val duration = pt.durationMs.coerceIn(10L, 1500L)

                            val startNs = SystemClock.elapsedRealtimeNanos()
                            val success = if (testModeOnly) {
                                delay(duration)
                                true
                            } else {
                                AccessibilityEngine.dispatchTap(pt.x, pt.y, duration)
                            }
                            val nowNs = SystemClock.elapsedRealtimeNanos()
                            val measuredInterval = if (lastTapCompleteNanos > 0L) {
                                ((nowNs - lastTapCompleteNanos) / 1_000_000L).coerceAtLeast(1L)
                            } else {
                                requested
                            }
                            lastTapCompleteNanos = nowNs

                            if (success) {
                                totalClicks++
                                onTelemetryUpdate(
                                    true,
                                    requested,
                                    measuredInterval,
                                    "${pt.label} (${pt.x.toInt()}, ${pt.y.toInt()})"
                                )
                            }

                            val elapsedMs = (nowNs - startNs) / 1_000_000L
                            val waitMs = (requested - elapsedMs).coerceAtLeast(1L)
                            delay(waitMs)
                        }

                        if (pt.delayAfterMs > 0L) {
                            delay(pt.delayAfterMs)
                        }
                    }

                    loopIndex++
                    if (config.repeatDelayMs > 0L) {
                        delay(config.repeatDelayMs)
                    }
                }
            }
        }
    }

    private fun adjustForPowerMode(intervalMs: Long, powerMode: PowerMode): Long {
        return when (powerMode) {
            PowerMode.ECO -> (intervalMs * 1.25f).toLong().coerceIn(10L, 2000L)
            PowerMode.BALANCED -> intervalMs
            PowerMode.PERFORMANCE -> intervalMs
        }
    }

    fun stop() {
        paused = false
        job?.cancel()
        job = null
    }
}
