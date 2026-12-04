package com.example.monitor

import com.example.data.local.BenchmarkRecordEntity
import com.example.data.model.DetectionMode
import com.example.data.model.FullProfilePayload
import com.example.data.model.PowerMode
import com.example.data.model.SimulatorEstimate

object CostSimulator {

    fun compareModes(
        profile: FullProfilePayload,
        powerMode: PowerMode,
        benchmarks: List<BenchmarkRecordEntity>
    ): List<SimulatorEstimate> {
        val basicBench = benchmarks.filter { it.modeKey == "BASIC" }
        val accBench = benchmarks.filter { it.modeKey == DetectionMode.ACCESSIBILITY_ONLY.name }
        val ocrBench = benchmarks.filter { it.modeKey == DetectionMode.OCR_ONLY.name }
        val hybridBench = benchmarks.filter { it.modeKey == DetectionMode.HYBRID.name }

        val basicInterval = profile.basicClick.globalIntervalMs.coerceIn(10L, 2000L)
        val ocrInterval = profile.conditionalConfig.ocrIntervalMs.coerceIn(10L, 2000L)

        val powerDrainMultiplier = when (powerMode) {
            PowerMode.ECO -> 0.75f
            PowerMode.BALANCED -> 1.0f
            PowerMode.PERFORMANCE -> 1.25f
        }
        val powerIntervalMultiplier = when (powerMode) {
            PowerMode.ECO -> 1.25f
            PowerMode.BALANCED -> 1.0f
            PowerMode.PERFORMANCE -> 1.0f
        }

        // 1. Basic Clicker
        val basicFrequencyFactor = (1000f / basicInterval.toFloat()).coerceIn(0.5f, 100f)
        val basicEst = SimulatorEstimate(
            modeLabel = "Basic Auto Clicker",
            detectionMode = null,
            batteryDrainPctPerHour = ((2.4f + (basicFrequencyFactor * 0.08f)) * powerDrainMultiplier).coerceIn(1.5f, 14f),
            estimatedRamMb = basicBench.firstOrNull()?.avgRamMb ?: 58f,
            cpuWorkloadLabel = if (basicInterval < 50L) "Moderate (High Hz)" else "Minimal",
            cpuLoadPercent = if (basicInterval < 50L) 14 else 5,
            ocrLoadLabel = "None (0%)",
            expectedDetectionLatencyMs = 0L,
            expectedClickIntervalMs = basicBench.firstOrNull()?.avgActualIntervalMs
                ?: (basicInterval * powerIntervalMultiplier).toLong().coerceAtLeast(16L),
            usesRealBenchmark = basicBench.isNotEmpty()
        )

        // 2. Accessibility Detection
        val accEst = SimulatorEstimate(
            modeLabel = "Accessibility Detection",
            detectionMode = DetectionMode.ACCESSIBILITY_ONLY,
            batteryDrainPctPerHour = (3.6f * powerDrainMultiplier).coerceIn(2.0f, 12f),
            estimatedRamMb = accBench.firstOrNull()?.avgRamMb ?: 66f,
            cpuWorkloadLabel = "Low (DOM Tree Walk)",
            cpuLoadPercent = 9,
            ocrLoadLabel = "None (0%)",
            expectedDetectionLatencyMs = accBench.firstOrNull()?.avgDetectionLatencyMs ?: 18L,
            expectedClickIntervalMs = (ocrInterval * powerIntervalMultiplier).toLong().coerceAtLeast(25L),
            usesRealBenchmark = accBench.isNotEmpty()
        )

        // 3. OCR Detection (ML Kit + MediaProjection)
        val ocrScanHz = (1000f / ocrInterval.toFloat()).coerceIn(0.5f, 30f)
        val ocrEst = SimulatorEstimate(
            modeLabel = "OCR Detection (ML Kit)",
            detectionMode = DetectionMode.OCR_ONLY,
            batteryDrainPctPerHour = ((7.5f + ocrScanHz * 0.45f) * powerDrainMultiplier).coerceIn(5.0f, 26f),
            estimatedRamMb = ocrBench.firstOrNull()?.avgRamMb ?: 138f,
            cpuWorkloadLabel = if (ocrInterval < 200L) "High (Continuous ML)" else "Moderate (Periodic ML)",
            cpuLoadPercent = if (ocrInterval < 200L) 42 else 22,
            ocrLoadLabel = if (ocrInterval < 200L) "Heavy (${ocrInterval}ms scan)" else "Standard (${ocrInterval}ms scan)",
            expectedDetectionLatencyMs = ocrBench.firstOrNull()?.avgOcrLatencyMs ?: 115L,
            expectedClickIntervalMs = maxOf(
                (ocrInterval * powerIntervalMultiplier).toLong(),
                ocrBench.firstOrNull()?.avgOcrLatencyMs ?: 115L
            ),
            usesRealBenchmark = ocrBench.isNotEmpty()
        )

        // 4. Hybrid Detection
        val hybridEst = SimulatorEstimate(
            modeLabel = "Hybrid (Access + OCR)",
            detectionMode = DetectionMode.HYBRID,
            batteryDrainPctPerHour = ((5.2f + ocrScanHz * 0.22f) * powerDrainMultiplier).coerceIn(3.5f, 18f),
            estimatedRamMb = hybridBench.firstOrNull()?.avgRamMb ?: 112f,
            cpuWorkloadLabel = "Adaptive (OCR on fallback)",
            cpuLoadPercent = 16,
            ocrLoadLabel = "On-Demand Fallback",
            expectedDetectionLatencyMs = hybridBench.firstOrNull()?.avgDetectionLatencyMs ?: 42L,
            expectedClickIntervalMs = (ocrInterval * powerIntervalMultiplier).toLong().coerceAtLeast(35L),
            usesRealBenchmark = hybridBench.isNotEmpty()
        )

        return listOf(basicEst, accEst, ocrEst, hybridEst)
    }
}
