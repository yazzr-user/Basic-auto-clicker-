package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FullProfilePayload
import com.example.data.model.PowerMode
import com.example.data.model.RuntimeTelemetry
import com.example.data.model.SimulatorEstimate
import com.example.ui.components.GlobalControlBar
import com.example.ui.components.SonicCard
import com.example.ui.components.SonicPrimaryButton
import com.example.ui.components.SonicSwitchRow
import com.example.ui.components.StatusPill

@Composable
fun DashboardScreen(
    activeProfile: FullProfilePayload,
    telemetry: RuntimeTelemetry,
    powerMode: PowerMode,
    stopOnCriticalThermal: Boolean,
    isAccessibilityConnected: Boolean,
    isProjectionActive: Boolean,
    isFloatingVisible: Boolean,
    simulatorEstimates: List<SimulatorEstimate>,
    onToggleGlobal: (Boolean) -> Unit,
    onToggleBasic: (Boolean) -> Unit,
    onToggleConditional: (Boolean) -> Unit,
    onToggleSwipe: (Boolean) -> Unit,
    onPauseResume: () -> Unit,
    onEmergencyStop: () -> Unit,
    onResetCounters: () -> Unit,
    onToggleFloating: (Boolean) -> Unit,
    onPowerModeChange: (PowerMode) -> Unit,
    onStopOnCriticalThermalChange: (Boolean) -> Unit,
    onTestModeChange: (Boolean) -> Unit,
    onRespondConfirmation: (Boolean) -> Unit,
    onNavigateToPermissions: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Telemetry Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_sonic_hero_1796386215798),
                    contentDescription = "Sonic Smart Auto Clicker telemetry banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xEE070B14),
                                    Color(0xAA070B14),
                                    Color(0x44070B14)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "SONIC ENGINE",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "Profile: ${activeProfile.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFB5C7E8)
                                )
                            }
                            StatusPill(
                                label = if (isAccessibilityConnected) "ACCESS ON" else "ACCESS OFF",
                                active = isAccessibilityConnected
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = "${telemetry.clickCount} clicks · ${telemetry.conditionalMatchCount} smart hits",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color(0xFF00E5FF)
                                )
                                Text(
                                    text = "Req ${telemetry.requestedIntervalMs}ms · Act ${telemetry.actualIntervalMs}ms · OCR ${telemetry.ocrLatencyMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFD2E0F7)
                                )
                            }
                            TextButton(onClick = onResetCounters) {
                                Text("Reset", color = Color(0xFF2BF29C))
                            }
                        }
                    }
                }
            }
        }

        // Pending User Confirmation Prompt if enabled
        if (!telemetry.pendingConfirmationOffer.isNullOrBlank()) {
            item {
                SonicCard(accentBorder = true) {
                    Text(
                        text = "Ride Offer Ready for Confirmation",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = telemetry.pendingConfirmationOffer,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SonicPrimaryButton(
                            text = "Confirm Click",
                            onClick = { onRespondConfirmation(true) },
                            modifier = Modifier.weight(1f).testTag("approve_offer_button")
                        )
                        SonicPrimaryButton(
                            text = "Skip",
                            onClick = { onRespondConfirmation(false) },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).testTag("skip_offer_button")
                        )
                    }
                }
            }
        }

        // Global Controls
        item {
            GlobalControlBar(
                telemetry = telemetry,
                isFloatingVisible = isFloatingVisible,
                onToggleGlobal = onToggleGlobal,
                onPauseResume = onPauseResume,
                onEmergencyStop = onEmergencyStop,
                onToggleFloating = onToggleFloating
            )
        }

        // Independent Operating Mode Toggles (Module 1, Swipe, Module 2)
        item {
            SonicCard {
                Text("Independent Operating Modes", style = MaterialTheme.typography.titleLarge)
                if (!isAccessibilityConnected) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Accessibility Service required for tapping & inspection.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onNavigateToPermissions) {
                                Text("Setup")
                            }
                        }
                    }
                }

                SonicSwitchRow(
                    title = "Basic Auto Clicker",
                    subtitle = "${activeProfile.basicClick.mode.name.replace('_', ' ')} · ${activeProfile.basicClick.globalIntervalMs}ms",
                    checked = telemetry.isBasicActive,
                    onCheckedChange = onToggleBasic,
                    testTag = "basic_mode_switch"
                )
                SonicSwitchRow(
                    title = "Auto Swipe Sequencer",
                    subtitle = "${activeProfile.swipeConfig.sequences.count { it.enabled }} active swipe paths",
                    checked = telemetry.isSwipeActive,
                    onCheckedChange = onToggleSwipe,
                    testTag = "swipe_mode_switch"
                )
                SonicSwitchRow(
                    title = "Smart Route + Fare Automation",
                    subtitle = "${activeProfile.conditionalConfig.detectionMode.name} · OCR ${if (isProjectionActive) "Ready" else "Standby"}",
                    checked = telemetry.isConditionalActive,
                    onCheckedChange = onToggleConditional,
                    testTag = "smart_mode_switch"
                )
                SonicSwitchRow(
                    title = "Safety Test Mode (Dry Run)",
                    subtitle = "Detects matches & logs intervals without dispatching clicks",
                    checked = activeProfile.conditionalConfig.testModeOnly,
                    onCheckedChange = onTestModeChange,
                    testTag = "test_mode_switch"
                )
            }
        }

        // Module 8: Performance & Resource Monitor + Power Mode (OPPO Reno 11 Pro / Realme 8 5G)
        item {
            SonicCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Performance & Resource Monitor", style = MaterialTheme.typography.titleLarge)
                    StatusPill(label = powerMode.label, active = true)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PowerMode.entries.forEach { mode ->
                        FilterChip(
                            selected = powerMode == mode,
                            onClick = { onPowerModeChange(mode) },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f).testTag("power_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        icon = Icons.Default.Memory,
                        label = "RAM (Cur / Peak)",
                        value = "${telemetry.currentRamMb.toInt()} / ${telemetry.peakRamMb.toInt()} MB",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        icon = Icons.Default.Speed,
                        label = "Process CPU",
                        value = telemetry.cpuUsagePercent?.let { "${String.format("%.1f", it)}%" } ?: "OS Restricted",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        icon = Icons.Default.BatteryChargingFull,
                        label = "Battery / Drain",
                        value = "${telemetry.batteryPercent}% · ${String.format("%.1f", telemetry.estimatedDrainPctPerHour)}%/hr",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        icon = Icons.Default.Thermostat,
                        label = "Thermal Status",
                        value = telemetry.thermalStatusLabel,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        icon = Icons.Default.TouchApp,
                        label = "Click Interval (Req/Act)",
                        value = "${telemetry.requestedIntervalMs} / ${telemetry.actualIntervalMs} ms",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        icon = Icons.Default.Route,
                        label = "OCR / Total Latency",
                        value = "${telemetry.ocrLatencyMs} / ${telemetry.detectionLatencyMs} ms",
                        modifier = Modifier.weight(1f)
                    )
                }

                SonicSwitchRow(
                    title = "Thermal Emergency Cutoff",
                    subtitle = "Automatically stop engines on critical thermal status (>= 46°C)",
                    checked = stopOnCriticalThermal,
                    onCheckedChange = onStopOnCriticalThermalChange,
                    testTag = "thermal_cutoff_switch"
                )
            }
        }

        // Module 9: Automation Cost Simulator
        item {
            SonicCard {
                Text("Automation Cost Simulator", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Pre-launch impact forecast for '${activeProfile.name}' in ${powerMode.label} mode (tuned for OPPO Reno 11 Pro & Realme 8 5G).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                simulatorEstimates.forEach { est ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(est.modeLabel, style = MaterialTheme.typography.titleMedium)
                                StatusPill(
                                    label = if (est.usesRealBenchmark) "Measured" else "Estimated",
                                    active = est.usesRealBenchmark,
                                    activeColor = MaterialTheme.colorScheme.secondary,
                                    inactiveColor = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "Battery: ~${String.format("%.1f", est.batteryDrainPctPerHour)}%/hr · RAM: ~${est.estimatedRamMb.toInt()} MB · CPU: ${est.cpuWorkloadLabel}",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = "OCR Load: ${est.ocrLoadLabel} · Est. Detection: ${est.expectedDetectionLatencyMs}ms · Est. Interval: ${est.expectedClickIntervalMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { (est.cpuLoadPercent / 100f).coerceIn(0.05f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small),
                                color = if (est.cpuLoadPercent > 30) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
