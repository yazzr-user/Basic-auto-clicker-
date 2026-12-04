package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.SavedClickPresetEntity
import com.example.data.local.SavedSwipePresetEntity
import com.example.data.model.BasicClickConfig
import com.example.data.model.BasicClickMode
import com.example.data.model.ClickPoint
import com.example.data.model.RuntimeTelemetry
import com.example.data.model.SwipeConfig
import com.example.data.model.SwipeSequenceItem
import com.example.ui.components.IntervalSpeedController
import com.example.ui.components.SonicCard
import com.example.ui.components.SonicPrimaryButton
import com.example.ui.components.SonicSwitchRow
import com.example.ui.components.StatusPill

@Composable
fun BasicClickerScreen(
    basicClick: BasicClickConfig,
    swipeConfig: SwipeConfig,
    telemetry: RuntimeTelemetry,
    clickPresets: List<SavedClickPresetEntity>,
    swipePresets: List<SavedSwipePresetEntity>,
    isFloatingVisible: Boolean,
    onUpdateBasic: ((BasicClickConfig) -> BasicClickConfig) -> Unit,
    onUpdateSwipe: ((SwipeConfig) -> SwipeConfig) -> Unit,
    onAddClickPoint: () -> Unit,
    onMoveClickPoint: (Int, Int) -> Unit,
    onDeleteClickPoint: (String) -> Unit,
    onAddSwipeSequence: () -> Unit,
    onDeleteSwipeSequence: (String) -> Unit,
    onSaveClickPreset: (String) -> Unit,
    onApplyClickPreset: (SavedClickPresetEntity) -> Unit,
    onDeleteClickPreset: (String) -> Unit,
    onSaveSwipePreset: (String) -> Unit,
    onApplySwipePreset: (SavedSwipePresetEntity) -> Unit,
    onDeleteSwipePreset: (String) -> Unit,
    onToggleBasicRunning: (Boolean) -> Unit,
    onToggleSwipeRunning: (Boolean) -> Unit,
    onToggleFloating: (Boolean) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Single, 1 = Multi, 2 = Swipe
    var presetName by remember { mutableStateOf("") }

    val dm = LocalDensity.current
    val screenW = with(dm) { LocalConfiguration.current.screenWidthDp.dp.toPx() }.coerceAtLeast(1080f)
    val screenH = with(dm) { LocalConfiguration.current.screenHeightDp.dp.toPx() }.coerceAtLeast(2200f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SonicCard(accentBorder = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Basic Auto Clicker & Swipe", style = MaterialTheme.typography.headlineMedium)
                    StatusPill(
                        label = if (telemetry.isBasicActive || telemetry.isSwipeActive) "RUNNING" else "READY",
                        active = telemetry.isBasicActive || telemetry.isSwipeActive
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = {
                            selectedTab = 0
                            onUpdateBasic { it.copy(mode = BasicClickMode.SINGLE_POINT) }
                        },
                        label = { Text("Single Point") },
                        modifier = Modifier.weight(1f).testTag("tab_single_point")
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            onUpdateBasic { it.copy(mode = BasicClickMode.MULTI_POINT) }
                        },
                        label = { Text("Multi Point") },
                        modifier = Modifier.weight(1f).testTag("tab_multi_point")
                    )
                    FilterChip(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        label = { Text("Auto Swipe") },
                        modifier = Modifier.weight(1f).testTag("tab_auto_swipe")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedTab != 2) {
                        SonicPrimaryButton(
                            text = if (telemetry.isBasicActive) "Stop Clicking" else "Start Clicking",
                            onClick = { onToggleBasicRunning(!telemetry.isBasicActive) },
                            containerColor = if (telemetry.isBasicActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f).testTag("basic_start_stop_button")
                        )
                    } else {
                        SonicPrimaryButton(
                            text = if (telemetry.isSwipeActive) "Stop Swiping" else "Start Swiping",
                            onClick = { onToggleSwipeRunning(!telemetry.isSwipeActive) },
                            containerColor = if (telemetry.isSwipeActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f).testTag("swipe_start_stop_button")
                        )
                    }
                    OutlinedButton(
                        onClick = { onToggleFloating(!isFloatingVisible) },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("toggle_floating_markers_button")
                    ) {
                        Text(if (isFloatingVisible) "Hide Markers" else "Show Markers")
                    }
                }
            }
        }

        if (selectedTab == 0) {
            // Single Point Clicker
            item {
                SonicCard {
                    Text("Single Point Coordinate & Timing", style = MaterialTheme.typography.titleLarge)
                    SonicSwitchRow(
                        title = "Enable Single Point",
                        subtitle = "Active screen coordinate (${basicClick.singlePoint.x.toInt()}, ${basicClick.singlePoint.y.toInt()})",
                        checked = basicClick.singlePoint.enabled,
                        onCheckedChange = { en ->
                            onUpdateBasic { it.copy(singlePoint = it.singlePoint.copy(enabled = en)) }
                        },
                        testTag = "single_point_enabled_switch"
                    )

                    // Interactive Screen Coordinate Pad
                    Text(
                        text = "Tap canvas below to pick coordinate (or drag floating marker #1 over target app)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CoordinateTapPad(
                        screenW = screenW,
                        screenH = screenH,
                        points = listOf(basicClick.singlePoint),
                        onPickCoordinate = { nx, ny ->
                            onUpdateBasic { it.copy(singlePoint = it.singlePoint.copy(x = nx, y = ny)) }
                        }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(
                            label = "X (px)",
                            value = basicClick.singlePoint.x.toInt().toString(),
                            onValueChange = { v ->
                                v.toFloatOrNull()?.let { nx ->
                                    onUpdateBasic { it.copy(singlePoint = it.singlePoint.copy(x = nx)) }
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("single_x_input")
                        )
                        NumberInputField(
                            label = "Y (px)",
                            value = basicClick.singlePoint.y.toInt().toString(),
                            onValueChange = { v ->
                                v.toFloatOrNull()?.let { ny ->
                                    onUpdateBasic { it.copy(singlePoint = it.singlePoint.copy(y = ny)) }
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("single_y_input")
                        )
                    }

                    IntervalSpeedController(
                        title = "Click Interval (10ms - 2000ms)",
                        intervalMs = basicClick.globalIntervalMs,
                        actualAchievedMs = telemetry.actualIntervalMs,
                        onIntervalChange = { ms ->
                            onUpdateBasic { it.copy(globalIntervalMs = ms) }
                        },
                        testTagPrefix = "single_speed"
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(
                            label = "Click Duration (ms)",
                            value = basicClick.clickDurationMs.toString(),
                            onValueChange = { v ->
                                v.toLongOrNull()?.let { d ->
                                    onUpdateBasic { it.copy(clickDurationMs = d.coerceIn(10L, 1500L)) }
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("single_duration_input")
                        )
                        NumberInputField(
                            label = "Initial Delay (ms)",
                            value = basicClick.initialDelayMs.toString(),
                            onValueChange = { v ->
                                v.toLongOrNull()?.let { d ->
                                    onUpdateBasic { it.copy(initialDelayMs = d.coerceIn(0L, 60_000L)) }
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("single_initial_delay_input")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(
                            label = "Repeat Delay (ms)",
                            value = basicClick.repeatDelayMs.toString(),
                            onValueChange = { v ->
                                v.toLongOrNull()?.let { d ->
                                    onUpdateBasic { it.copy(repeatDelayMs = d.coerceIn(0L, 60_000L)) }
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("single_repeat_delay_input")
                        )
                        NumberInputField(
                            label = "Click Count Limit",
                            value = basicClick.clickCountLimit.toString(),
                            enabled = !basicClick.unlimitedClicks,
                            onValueChange = { v ->
                                v.toIntOrNull()?.let { c ->
                                    onUpdateBasic { it.copy(clickCountLimit = c.coerceIn(1, 1_000_000)) }
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("single_count_limit_input")
                        )
                    }

                    SonicSwitchRow(
                        title = "Unlimited Clicking",
                        subtitle = "Keep clicking until Stop or Emergency Stop",
                        checked = basicClick.unlimitedClicks,
                        onCheckedChange = { unlim ->
                            onUpdateBasic { it.copy(unlimitedClicks = unlim) }
                        },
                        testTag = "unlimited_clicks_switch"
                    )
                }
            }
        } else if (selectedTab == 1) {
            // Multi-Point Clicker
            item {
                SonicCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Multi-Point Sequence (${basicClick.multiPoints.size})", style = MaterialTheme.typography.titleLarge)
                        SonicPrimaryButton(
                            text = "Add Point",
                            onClick = onAddClickPoint,
                            modifier = Modifier.testTag("add_click_point_button")
                        )
                    }

                    IntervalSpeedController(
                        title = "Default Sequence Interval",
                        intervalMs = basicClick.globalIntervalMs,
                        actualAchievedMs = telemetry.actualIntervalMs,
                        onIntervalChange = { ms -> onUpdateBasic { it.copy(globalIntervalMs = ms) } },
                        testTagPrefix = "multi_speed"
                    )

                    SonicSwitchRow(
                        title = "Use Per-Point Speed",
                        subtitle = "Override global interval with each point's custom interval",
                        checked = basicClick.usePerPointInterval,
                        onCheckedChange = { onUpdateBasic { cfg -> cfg.copy(usePerPointInterval = it) } },
                        testTag = "per_point_speed_switch"
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(
                            label = "Loop Count",
                            value = basicClick.loopCount.toString(),
                            enabled = !basicClick.unlimitedLoops,
                            onValueChange = { v ->
                                v.toIntOrNull()?.let { l -> onUpdateBasic { it.copy(loopCount = l.coerceIn(1, 100_000)) } }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        NumberInputField(
                            label = "Repeat Delay (ms)",
                            value = basicClick.repeatDelayMs.toString(),
                            onValueChange = { v ->
                                v.toLongOrNull()?.let { d -> onUpdateBasic { it.copy(repeatDelayMs = d.coerceIn(0L, 60_000L)) } }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    SonicSwitchRow(
                        title = "Unlimited Loops",
                        checked = basicClick.unlimitedLoops,
                        onCheckedChange = { onUpdateBasic { cfg -> cfg.copy(unlimitedLoops = it) } },
                        testTag = "multi_unlimited_loops_switch"
                    )
                }
            }

            itemsIndexed(basicClick.multiPoints.sortedBy { it.orderIndex }, key = { _, pt -> pt.id }) { idx, pt ->
                SonicCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "#${idx + 1} · ${pt.label} (${pt.x.toInt()}, ${pt.y.toInt()})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = pt.enabled,
                            onCheckedChange = { en ->
                                onUpdateBasic { cfg ->
                                    cfg.copy(multiPoints = cfg.multiPoints.map { if (it.id == pt.id) it.copy(enabled = en) else it })
                                }
                            }
                        )
                        IconButton(onClick = { onMoveClickPoint(idx, -1) }, enabled = idx > 0) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                        }
                        IconButton(
                            onClick = { onMoveClickPoint(idx, 1) },
                            enabled = idx < basicClick.multiPoints.lastIndex
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                        }
                        IconButton(onClick = { onDeleteClickPoint(pt.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete point", tint = MaterialTheme.colorScheme.error)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(
                            label = "X (px)",
                            value = pt.x.toInt().toString(),
                            onValueChange = { v ->
                                v.toFloatOrNull()?.let { nx ->
                                    onUpdateBasic { cfg ->
                                        cfg.copy(multiPoints = cfg.multiPoints.map { if (it.id == pt.id) it.copy(x = nx) else it })
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        NumberInputField(
                            label = "Y (px)",
                            value = pt.y.toInt().toString(),
                            onValueChange = { v ->
                                v.toFloatOrNull()?.let { ny ->
                                    onUpdateBasic { cfg ->
                                        cfg.copy(multiPoints = cfg.multiPoints.map { if (it.id == pt.id) it.copy(y = ny) else it })
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(
                            label = "Interval (ms)",
                            value = pt.intervalMs.toString(),
                            onValueChange = { v ->
                                v.toLongOrNull()?.let { ms ->
                                    onUpdateBasic { cfg ->
                                        cfg.copy(multiPoints = cfg.multiPoints.map {
                                            if (it.id == pt.id) it.copy(intervalMs = ms.coerceIn(10L, 2000L)) else it
                                        })
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        NumberInputField(
                            label = "Delay After (ms)",
                            value = pt.delayAfterMs.toString(),
                            onValueChange = { v ->
                                v.toLongOrNull()?.let { ms ->
                                    onUpdateBasic { cfg ->
                                        cfg.copy(multiPoints = cfg.multiPoints.map {
                                            if (it.id == pt.id) it.copy(delayAfterMs = ms.coerceIn(0L, 60_000L)) else it
                                        })
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        NumberInputField(
                            label = "Repeat",
                            value = pt.repeatCount.toString(),
                            onValueChange = { v ->
                                v.toIntOrNull()?.let { rep ->
                                    onUpdateBasic { cfg ->
                                        cfg.copy(multiPoints = cfg.multiPoints.map {
                                            if (it.id == pt.id) it.copy(repeatCount = rep.coerceIn(1, 100)) else it
                                        })
                                    }
                                }
                            },
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }
            }
        } else {
            // Auto Swipe Sequencer
            item {
                SonicCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto Swipe Sequences (${swipeConfig.sequences.size})", style = MaterialTheme.typography.titleLarge)
                        SonicPrimaryButton(
                            text = "Add Swipe",
                            onClick = onAddSwipeSequence,
                            modifier = Modifier.testTag("add_swipe_sequence_button")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(
                            label = "Initial Delay (ms)",
                            value = swipeConfig.initialDelayMs.toString(),
                            onValueChange = { v ->
                                v.toLongOrNull()?.let { d -> onUpdateSwipe { it.copy(initialDelayMs = d.coerceIn(0L, 30_000L)) } }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        NumberInputField(
                            label = "Loop Count",
                            value = swipeConfig.loopCount.toString(),
                            enabled = !swipeConfig.unlimitedLoops,
                            onValueChange = { v ->
                                v.toIntOrNull()?.let { l -> onUpdateSwipe { it.copy(loopCount = l.coerceIn(1, 100_000)) } }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    SonicSwitchRow(
                        title = "Unlimited Swipe Loops",
                        checked = swipeConfig.unlimitedLoops,
                        onCheckedChange = { onUpdateSwipe { cfg -> cfg.copy(unlimitedLoops = it) } },
                        testTag = "swipe_unlimited_loops_switch"
                    )
                }
            }

            itemsIndexed(swipeConfig.sequences.sortedBy { it.orderIndex }, key = { _, s -> s.id }) { idx, sw ->
                SwipeItemEditorCard(
                    index = idx,
                    item = sw,
                    onUpdate = { updated ->
                        onUpdateSwipe { cfg ->
                            cfg.copy(sequences = cfg.sequences.map { if (it.id == sw.id) updated else it })
                        }
                    },
                    onDelete = { onDeleteSwipeSequence(sw.id) }
                )
            }
        }

        // Separate Click / Swipe Preset Storage (Module 7)
        item {
            SonicCard {
                Text(
                    text = if (selectedTab == 2) "Saved Swipe Configurations" else "Saved Click Presets",
                    style = MaterialTheme.typography.titleLarge
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("Preset name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("preset_name_input")
                    )
                    SonicPrimaryButton(
                        text = "Save",
                        onClick = {
                            val name = presetName.trim().ifEmpty { "Preset ${System.currentTimeMillis() % 1000}" }
                            if (selectedTab == 2) onSaveSwipePreset(name) else onSaveClickPreset(name)
                            presetName = ""
                        },
                        modifier = Modifier.testTag("save_preset_button")
                    )
                }

                if (selectedTab == 2) {
                    if (swipePresets.isEmpty()) {
                        Text("No saved swipe presets yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    swipePresets.forEach { preset ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(preset.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { onApplySwipePreset(preset) }) { Text("Load") }
                            IconButton(onClick = { onDeleteSwipePreset(preset.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete swipe preset")
                            }
                        }
                    }
                } else {
                    if (clickPresets.isEmpty()) {
                        Text("No saved click presets yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    clickPresets.forEach { preset ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(preset.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { onApplyClickPreset(preset) }) { Text("Load") }
                            IconButton(onClick = { onDeleteClickPreset(preset.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete click preset")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeItemEditorCard(
    index: Int,
    item: SwipeSequenceItem,
    onUpdate: (SwipeSequenceItem) -> Unit,
    onDelete: () -> Unit
) {
    SonicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("#${index + 1} · ${item.label}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = item.enabled, onCheckedChange = { onUpdate(item.copy(enabled = it)) })
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete swipe", tint = MaterialTheme.colorScheme.error)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberInputField("Start X", item.startX.toInt().toString(), {
                it.toFloatOrNull()?.let { v -> onUpdate(item.copy(startX = v)) }
            }, modifier = Modifier.weight(1f))
            NumberInputField("Start Y", item.startY.toInt().toString(), {
                it.toFloatOrNull()?.let { v -> onUpdate(item.copy(startY = v)) }
            }, modifier = Modifier.weight(1f))
            NumberInputField("End X", item.endX.toInt().toString(), {
                it.toFloatOrNull()?.let { v -> onUpdate(item.copy(endX = v)) }
            }, modifier = Modifier.weight(1f))
            NumberInputField("End Y", item.endY.toInt().toString(), {
                it.toFloatOrNull()?.let { v -> onUpdate(item.copy(endY = v)) }
            }, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberInputField("Swipe Dur (ms)", item.durationMs.toString(), {
                it.toLongOrNull()?.let { v -> onUpdate(item.copy(durationMs = v.coerceIn(50L, 4000L))) }
            }, modifier = Modifier.weight(1f))
            NumberInputField("Interval (ms)", item.intervalMs.toString(), {
                it.toLongOrNull()?.let { v -> onUpdate(item.copy(intervalMs = v.coerceIn(10L, 5000L))) }
            }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun CoordinateTapPad(
    screenW: Float,
    screenH: Float,
    points: List<ClickPoint>,
    onPickCoordinate: (Float, Float) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outline

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .pointerInput(screenW, screenH) {
                detectTapGestures { offset ->
                    val mappedX = (offset.x / size.width.toFloat().coerceAtLeast(1f)) * screenW
                    val mappedY = (offset.y / size.height.toFloat().coerceAtLeast(1f)) * screenH
                    onPickCoordinate(mappedX, mappedY)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cols = 4
            val rows = 4
            for (c in 1 until cols) {
                val x = size.width * c / cols
                drawLine(outline.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            }
            for (r in 1 until rows) {
                val y = size.height * r / rows
                drawLine(outline.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            points.forEachIndexed { idx, pt ->
                val cx = (pt.x / screenW).coerceIn(0f, 1f) * size.width
                val cy = (pt.y / screenH).coerceIn(0f, 1f) * size.height
                val color = if (idx == 0) primary else secondary
                drawCircle(color = color.copy(alpha = 0.25f), radius = 26f, center = Offset(cx, cy))
                drawCircle(color = color, radius = 16f, center = Offset(cx, cy), style = Stroke(width = 4f))
                drawCircle(color = Color.White, radius = 4f, center = Offset(cx, cy))
            }
        }
    }
}

@Composable
fun NumberInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var local by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = local,
        onValueChange = { raw ->
            val filtered = raw.filter { it.isDigit() || it == '.' }
            local = filtered
            onValueChange(filtered)
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}
