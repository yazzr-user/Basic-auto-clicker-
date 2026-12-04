package com.example.monitor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import com.example.data.model.DetectionMode
import com.example.data.model.PowerMode
import java.io.RandomAccessFile

data class DeviceResourceSnapshot(
    val currentRamMb: Float,
    val peakRamMb: Float,
    val cpuUsagePercent: Float?,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTempC: Float,
    val estimatedDrainPctPerHour: Float,
    val thermalStatusCode: Int,
    val thermalStatusLabel: String,
    val isThermalCritical: Boolean
)

class ResourceMonitor(private val context: Context) {

    private var peakRamMb: Float = 0f
    private var lastProcessCpuTimeMs: Long = -1L
    private var lastWallTimeMs: Long = -1L

    fun sampleSnapshot(
        isBasicActive: Boolean,
        isConditionalActive: Boolean,
        detectionMode: DetectionMode,
        powerMode: PowerMode
    ): DeviceResourceSnapshot {
        val ramMb = readProcessRamMb()
        if (ramMb > peakRamMb) peakRamMb = ramMb

        val cpuPct = readProcessCpuPercent()
        val batteryInfo = readBatteryInfo()
        val (thermalCode, thermalLabel) = readThermalStatus(batteryInfo.tempC)

        val estimatedDrain = estimateLiveDrainPctPerHour(
            batteryManagerCurrentUa = batteryInfo.currentNowUa,
            chargeCounterUah = batteryInfo.chargeCounterUah,
            isCharging = batteryInfo.isCharging,
            isBasicActive = isBasicActive,
            isConditionalActive = isConditionalActive,
            detectionMode = detectionMode,
            powerMode = powerMode
        )

        val isCritical = thermalCode >= PowerManager.THERMAL_STATUS_CRITICAL || batteryInfo.tempC >= 46.0f

        return DeviceResourceSnapshot(
            currentRamMb = ramMb,
            peakRamMb = peakRamMb,
            cpuUsagePercent = cpuPct,
            batteryPercent = batteryInfo.levelPct,
            isCharging = batteryInfo.isCharging,
            batteryTempC = batteryInfo.tempC,
            estimatedDrainPctPerHour = estimatedDrain,
            thermalStatusCode = thermalCode,
            thermalStatusLabel = thermalLabel,
            isThermalCritical = isCritical
        )
    }

    fun resetPeakRam() {
        peakRamMb = readProcessRamMb()
    }

    private fun readProcessRamMb(): Float {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfos = am?.getProcessMemoryInfo(intArrayOf(Process.myPid()))
            val pssKb = memInfos?.firstOrNull()?.totalPss ?: 0
            if (pssKb > 0) {
                pssKb / 1024f
            } else {
                val rt = Runtime.getRuntime()
                val usedBytes = (rt.totalMemory() - rt.freeMemory()) + Debug.getNativeHeapAllocatedSize()
                usedBytes / (1024f * 1024f)
            }
        } catch (_: Throwable) {
            val rt = Runtime.getRuntime()
            (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f)
        }
    }

    private fun readProcessCpuPercent(): Float? {
        return try {
            val pidStat = RandomAccessFile("/proc/self/stat", "r").use { it.readLine() } ?: return null
            val closeParen = pidStat.lastIndexOf(')')
            if (closeParen < 0) return null
            val fields = pidStat.substring(closeParen + 2).trim().split(Regex("\\s+"))
            // utime = index 11, stime = index 12 after comm
            val utimeTicks = fields.getOrNull(11)?.toLongOrNull() ?: return null
            val stimeTicks = fields.getOrNull(12)?.toLongOrNull() ?: return null
            val totalCpuTimeMs = (utimeTicks + stimeTicks) * 10L // 100Hz clock tick standard on ARM64 Android
            val nowMs = SystemClock.elapsedRealtime()

            if (lastProcessCpuTimeMs < 0L || lastWallTimeMs < 0L || nowMs <= lastWallTimeMs) {
                lastProcessCpuTimeMs = totalCpuTimeMs
                lastWallTimeMs = nowMs
                return null
            }

            val deltaCpu = (totalCpuTimeMs - lastProcessCpuTimeMs).coerceAtLeast(0L)
            val deltaWall = (nowMs - lastWallTimeMs).coerceAtLeast(1L)
            lastProcessCpuTimeMs = totalCpuTimeMs
            lastWallTimeMs = nowMs

            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            ((deltaCpu.toFloat() / deltaWall.toFloat()) * 100f / cores).coerceIn(0f, 100f)
        } catch (_: Throwable) {
            null
        }
    }

    private data class BatteryReading(
        val levelPct: Int,
        val isCharging: Boolean,
        val tempC: Float,
        val currentNowUa: Long,
        val chargeCounterUah: Long
    )

    private fun readBatteryInfo(): BatteryReading {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val tempC = tempTenths / 10f

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val currentNow = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0L
        val chargeCounter = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: 0L
        return BatteryReading(pct, charging, tempC, currentNow, chargeCounter)
    }

    private fun readThermalStatus(tempC: Float): Pair<Int, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val status = pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
            val label = when (status) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal (${tempC.toInt()}°C)"
                PowerManager.THERMAL_STATUS_LIGHT -> "Warm (${tempC.toInt()}°C)"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate (${tempC.toInt()}°C)"
                PowerManager.THERMAL_STATUS_SEVERE -> "High (${tempC.toInt()}°C)"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical (${tempC.toInt()}°C)"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency (${tempC.toInt()}°C)"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown (${tempC.toInt()}°C)"
                else -> "Nominal (${tempC.toInt()}°C)"
            }
            return status to label
        }
        return when {
            tempC >= 46f -> 4 to "Critical (${tempC.toInt()}°C)"
            tempC >= 41f -> 3 to "High (${tempC.toInt()}°C)"
            tempC >= 37f -> 2 to "Warm (${tempC.toInt()}°C)"
            else -> 0 to "Nominal (${tempC.toInt()}°C)"
        }
    }

    private fun estimateLiveDrainPctPerHour(
        batteryManagerCurrentUa: Long,
        chargeCounterUah: Long,
        isCharging: Boolean,
        isBasicActive: Boolean,
        isConditionalActive: Boolean,
        detectionMode: DetectionMode,
        powerMode: PowerMode
    ): Float {
        if (isCharging) return 0f
        // If BatteryManager exposes real discharge current in microamps & charge capacity
        val absCurrentMa = kotlin.math.abs(batteryManagerCurrentUa) / 1000f
        if (absCurrentMa in 50f..4000f && chargeCounterUah > 100_000L) {
            // Approximate 4500-5000mAh nominal pack if capacity isn't directly exposed
            val estimatedFullMah = 4800f
            return ((absCurrentMa / estimatedFullMah) * 100f).coerceIn(0.5f, 45f)
        }
        var drain = 1.8f
        if (isBasicActive) drain += 2.2f
        if (isConditionalActive) {
            drain += when (detectionMode) {
                DetectionMode.ACCESSIBILITY_ONLY -> 2.8f
                DetectionMode.OCR_ONLY -> 8.5f
                DetectionMode.HYBRID -> 5.6f
            }
        }
        return when (powerMode) {
            PowerMode.ECO -> drain * 0.78f
            PowerMode.BALANCED -> drain
            PowerMode.PERFORMANCE -> drain * 1.22f
        }
    }
}
