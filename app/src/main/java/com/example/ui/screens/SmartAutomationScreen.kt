package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ConditionalConfig
import com.example.data.model.DetectionMode
import com.example.data.model.FareComparisonMode
import com.example.data.model.RouteMatchMode
import com.example.data.model.RouteRule
import com.example.data.model.RuntimeTelemetry
import com.example.ui.components.IntervalSpeedController
import com.example.ui.components.SonicCard
import com.example.ui.components.SonicPrimaryButton
import com.example.ui.components.SonicSwitchRow
import com.example.ui.components.StatusPill

@Composable
fun SmartAutomationScreen(
    config: ConditionalConfig,
    telemetry: RuntimeTelemetry,
    isProjectionActive: Boolean,
    dryRunResult: String?,
    onUpdateConfig: ((ConditionalConfig) -> ConditionalConfig) -> Unit,
    onToggleConditional: (Boolean) -> Unit,
    onAuthorizeMediaProjection: () -> Unit,
    onReleaseMediaProjection: () -> Unit,
    onRunDryTest: (String) -> Unit
) {
    var newRouteKeyword by remember { mutableStateOf("") }
    var confirmKeywordsText by remember(config.confirmButtonKeywords) {
        mutableStateOf(config.confirmButtonKeywords.joinToString(", "))
    }
    var sampleOfferText by remember {
        mutableStateOf("Pickup: Gandhipuram\nDrop: Peelamedu\nEstimated Fare: Rs. 245\n[Confirm]")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SonicCard(accentBorder = telemetry.isConditionalActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Smart Route + Fare", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = telemetry.lastOfferSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = if (telemetry.isConditionalActive) "ARMED" else "STANDBY",
                        active = telemetry.isConditionalActive
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SonicPrimaryButton(
                        text = if (telemetry.isConditionalActive) "Stop Smart Monitor" else "Start Smart Monitor",
                        onClick = { onToggleConditional(!telemetry.isConditionalActive) },
                        containerColor = if (telemetry.isConditionalActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).testTag("smart_start_stop_button")
                    )
                    OutlinedButton(
                        onClick = {
                            if (isProjectionActive) onReleaseMediaProjection() else onAuthorizeMediaProjection()
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_projection_button")
                    ) {
                        Text(if (isProjectionActive) "Stop OCR Capture" else "Enable OCR Capture")
                    }
                }
            }
        }

        // Route Configuration (up to 5 keywords)
        item {
            SonicCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Route Keywords (${config.routeRules.size}/5)", style = MaterialTheme.typography.titleLarge)
                    Text("Same-offer match", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newRouteKeyword,
                        onValueChange = { newRouteKeyword = it },
                        label = { Text("Add route (e.g. Peelamedu)") },
                        singleLine = true,
                        enabled = config.routeRules.size < 5,
                        modifier = Modifier.weight(1f).testTag("new_route_input")
                    )
                    SonicPrimaryButton(
                        text = "Add",
                        enabled = config.routeRules.size < 5 && newRouteKeyword.isNotBlank(),
                        onClick = {
                            val kw = newRouteKeyword.trim()
                            if (kw.isNotEmpty() && config.routeRules.size < 5) {
                                onUpdateConfig { cur ->
                                    cur.copy(
                                        routeRules = cur.routeRules + RouteRule(
                                            id = "r_${System.currentTimeMillis()}",
                                            keyword = kw,
                                            matchMode = RouteMatchMode.CONTAINS,
                                            enabled = true
                                        )
                                    )
                                }
                                newRouteKeyword = ""
                            }
                        },
                        modifier = Modifier.testTag("add_route_button")
                    )
                }

                if (config.routeRules.isEmpty()) {
                    Text(
                        text = "Add up to 5 route keywords (e.g., Pellamedu, Gandhipuram, RS Puram, Peelamedu, Singanallur).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(config.routeRules, key = { it.id }) { rule ->
            SonicCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = rule.keyword,
                        onValueChange = { edited ->
                            onUpdateConfig { cur ->
                                cur.copy(routeRules = cur.routeRules.map {
                                    if (it.id == rule.id) it.copy(keyword = edited) else it
                                })
                            }
                        },
                        label = { Text("Route keyword") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { en ->
                            onUpdateConfig { cur ->
                                cur.copy(routeRules = cur.routeRules.map {
                                    if (it.id == rule.id) it.copy(enabled = en) else it
                                })
                            }
                        }
                    )
                    IconButton(onClick = {
                        onUpdateConfig { cur ->
                            cur.copy(routeRules = cur.routeRules.filterNot { it.id == rule.id })
                        }
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete route", tint = MaterialTheme.colorScheme.error)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RouteMatchMode.entries.forEach { mode ->
                        FilterChip(
                            selected = rule.matchMode == mode,
                            onClick = {
                                onUpdateConfig { cur ->
                                    cur.copy(routeRules = cur.routeRules.map {
                                        if (it.id == rule.id) it.copy(matchMode = mode) else it
                                    })
                                }
                            },
                            label = { Text(if (mode == RouteMatchMode.CONTAINS) "Contains Match" else "Exact Match") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Fare Configuration
        item {
            SonicCard {
                Text("Fare Condition & Currency Normalization", style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FareComparisonMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.fareRule.comparisonMode == mode,
                            onClick = {
                                onUpdateConfig { cur ->
                                    cur.copy(fareRule = cur.fareRule.copy(comparisonMode = mode))
                                }
                            },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (config.fareRule.comparisonMode == FareComparisonMode.EXACT) {
                        NumberInputField(
                            label = "Exact Fare",
                            value = config.fareRule.exactFare.toInt().toString(),
                            onValueChange = { v ->
                                v.toDoubleOrNull()?.let { amt ->
                                    onUpdateConfig { cur -> cur.copy(fareRule = cur.fareRule.copy(exactFare = amt)) }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        if (config.fareRule.comparisonMode == FareComparisonMode.MINIMUM ||
                            config.fareRule.comparisonMode == FareComparisonMode.RANGE
                        ) {
                            NumberInputField(
                                label = "Min Fare",
                                value = config.fareRule.minFare.toInt().toString(),
                                onValueChange = { v ->
                                    v.toDoubleOrNull()?.let { amt ->
                                        onUpdateConfig { cur -> cur.copy(fareRule = cur.fareRule.copy(minFare = amt)) }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (config.fareRule.comparisonMode == FareComparisonMode.MAXIMUM ||
                            config.fareRule.comparisonMode == FareComparisonMode.RANGE
                        ) {
                            NumberInputField(
                                label = "Max Fare",
                                value = config.fareRule.maxFare.toInt().toString(),
                                onValueChange = { v ->
                                    v.toDoubleOrNull()?.let { amt ->
                                        onUpdateConfig { cur -> cur.copy(fareRule = cur.fareRule.copy(maxFare = amt)) }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = config.fareRule.currencySymbol,
                        onValueChange = { sym ->
                            onUpdateConfig { cur -> cur.copy(fareRule = cur.fareRule.copy(currencySymbol = sym.take(4))) }
                        },
                        label = { Text("Currency") },
                        singleLine = true,
                        modifier = Modifier.weight(0.55f)
                    )
                }

                SonicSwitchRow(
                    title = "Normalize Currency Formats",
                    subtitle = "Automatically parses ₹, Rs., INR, $, commas & decimals",
                    checked = config.fareRule.normalizeCurrency,
                    onCheckedChange = { norm ->
                        onUpdateConfig { cur -> cur.copy(fareRule = cur.fareRule.copy(normalizeCurrency = norm)) }
                    },
                    testTag = "currency_normalize_switch"
                )
            }
        }

        // Detection & OCR Configuration
        item {
            SonicCard {
                Text("Detection Engine (Accessibility + ML Kit OCR)", style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetectionMode.entries.forEach { mode ->
                        val label = when (mode) {
                            DetectionMode.ACCESSIBILITY_ONLY -> "Access"
                            DetectionMode.OCR_ONLY -> "OCR"
                            DetectionMode.HYBRID -> "Hybrid"
                        }
                        FilterChip(
                            selected = config.detectionMode == mode,
                            onClick = { onUpdateConfig { cur -> cur.copy(detectionMode = mode) } },
                            label = { Text(label) },
                            modifier = Modifier.weight(1f).testTag("detection_mode_${mode.name.lowercase()}")
                        )
                    }
                }

                IntervalSpeedController(
                    title = "Scan / OCR Interval (10ms - 2000ms)",
                    intervalMs = config.ocrIntervalMs,
                    actualAchievedMs = if (telemetry.detectionLatencyMs > 0L) telemetry.detectionLatencyMs else null,
                    onIntervalChange = { ms -> onUpdateConfig { cur -> cur.copy(ocrIntervalMs = ms) } },
                    testTagPrefix = "ocr_interval"
                )

                Text(
                    text = "Measured OCR latency: ${telemetry.ocrLatencyMs} ms · Total scan latency: ${telemetry.detectionLatencyMs} ms",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        // Confirm Action & Safety
        item {
            SonicCard {
                Text("Confirm Action & Safety", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = confirmKeywordsText,
                    onValueChange = { raw ->
                        confirmKeywordsText = raw
                        val list = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        onUpdateConfig { cur -> cur.copy(confirmButtonKeywords = list) }
                    },
                    label = { Text("Confirm Button Keywords (comma-separated)") },
                    modifier = Modifier.fillMaxWidth().testTag("confirm_keywords_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberInputField(
                        label = "Cooldown (ms)",
                        value = config.cooldownMs.toString(),
                        onValueChange = { v ->
                            v.toLongOrNull()?.let { ms ->
                                onUpdateConfig { cur -> cur.copy(cooldownMs = ms.coerceIn(250L, 60_000L)) }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NumberInputField(
                        label = "Max Clicks/Min",
                        value = config.maxClicksPerMinute.toString(),
                        onValueChange = { v ->
                            v.toIntOrNull()?.let { maxC ->
                                onUpdateConfig { cur -> cur.copy(maxClicksPerMinute = maxC.coerceIn(1, 120)) }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                SonicSwitchRow(
                    title = "Same Ride Offer Verification",
                    subtitle = "Require Route and Fare match within the same card container",
                    checked = config.requireSameOfferContainer,
                    onCheckedChange = { onUpdateConfig { cur -> cur.copy(requireSameOfferContainer = it) } },
                    testTag = "same_offer_switch"
                )
                SonicSwitchRow(
                    title = "Duplicate Click Prevention",
                    subtitle = "Ignore identical offer signatures after confirmation",
                    checked = config.duplicateClickPrevention,
                    onCheckedChange = { onUpdateConfig { cur -> cur.copy(duplicateClickPrevention = it) } },
                    testTag = "duplicate_prevention_switch"
                )
                SonicSwitchRow(
                    title = "Optional User Confirmation",
                    subtitle = "Prompt you before tapping Confirm on a matched offer",
                    checked = config.requireUserConfirmation,
                    onCheckedChange = { onUpdateConfig { cur -> cur.copy(requireUserConfirmation = it) } },
                    testTag = "user_confirm_switch"
                )
                SonicSwitchRow(
                    title = "Test Mode (Dry Run Only)",
                    subtitle = "Verify matches without executing real Confirm taps",
                    checked = config.testModeOnly,
                    onCheckedChange = { onUpdateConfig { cur -> cur.copy(testModeOnly = it) } },
                    testTag = "smart_test_mode_switch"
                )
            }
        }

        // Condition Engine Sandbox Tester
        item {
            SonicCard {
                Text("Condition Logic Tester", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = sampleOfferText,
                    onValueChange = { sampleOfferText = it },
                    label = { Text("Sample Ride Offer Text") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("dry_run_sample_input")
                )
                SonicPrimaryButton(
                    text = "Evaluate Route + Fare Rule",
                    onClick = { onRunDryTest(sampleOfferText) },
                    modifier = Modifier.fillMaxWidth().testTag("dry_run_evaluate_button")
                )
                if (!dryRunResult.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = dryRunResult,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}
