package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode
import com.example.data.model.ComponentShapeStyle
import com.example.data.model.DashboardLayoutMode
import com.example.data.model.FloatingControlItem
import com.example.data.model.FloatingPanelIcon
import com.example.data.model.FloatingPanelShape
import com.example.data.model.FullProfilePayload
import com.example.data.model.UiCustomizationConfig
import com.example.ui.components.SonicCard
import com.example.ui.components.SonicPrimaryButton
import com.example.ui.components.StatusPill

@Composable
fun ProfilesAndCustomScreen(
    activeProfile: FullProfilePayload,
    allProfiles: List<FullProfilePayload>,
    customization: UiCustomizationConfig,
    onCreateProfile: (String) -> Unit,
    onRenameProfile: (String, String) -> Unit,
    onDuplicateProfile: (FullProfilePayload) -> Unit,
    onActivateProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onExportActiveProfile: () -> Unit,
    onExportFullBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onUpdateCustomization: ((UiCustomizationConfig) -> UiCustomizationConfig) -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0 = Profiles, 1 = UI & Floating Customization
    var newProfileName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<FullProfilePayload?>(null) }
    var renameText by remember { mutableStateOf("") }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Profile") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Profile Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (renameText.isNotBlank()) onRenameProfile(target.id, renameText)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SonicCard(accentBorder = true) {
                Text("Profiles & Customization", style = MaterialTheme.typography.headlineMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = subTab == 0,
                        onClick = { subTab = 0 },
                        label = { Text("Profiles (${allProfiles.size})") },
                        modifier = Modifier.weight(1f).testTag("subtab_profiles")
                    )
                    FilterChip(
                        selected = subTab == 1,
                        onClick = { subTab = 1 },
                        label = { Text("Theme & Floating") },
                        modifier = Modifier.weight(1f).testTag("subtab_customization")
                    )
                }
            }
        }

        if (subTab == 0) {
            item {
                SonicCard {
                    Text("Create & Backup Profiles (SAF)", style = MaterialTheme.typography.titleLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newProfileName,
                            onValueChange = { newProfileName = it },
                            label = { Text("New profile name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("new_profile_name_input")
                        )
                        SonicPrimaryButton(
                            text = "Create",
                            onClick = {
                                onCreateProfile(newProfileName.trim().ifEmpty { "Profile ${allProfiles.size + 1}" })
                                newProfileName = ""
                            },
                            modifier = Modifier.testTag("create_profile_button")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onExportActiveProfile,
                            modifier = Modifier.weight(1f).testTag("export_profile_button")
                        ) { Text("Export Profile") }
                        OutlinedButton(
                            onClick = onExportFullBackup,
                            modifier = Modifier.weight(1f).testTag("backup_all_button")
                        ) { Text("Backup All") }
                        OutlinedButton(
                            onClick = onImportBackup,
                            modifier = Modifier.weight(1f).testTag("import_restore_button")
                        ) { Text("Import / Restore") }
                    }
                }
            }

            items(allProfiles, key = { it.id }) { profile ->
                val isActive = profile.id == activeProfile.id
                SonicCard(accentBorder = isActive) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Click ${profile.basicClick.globalIntervalMs}ms · Routes: ${profile.conditionalConfig.routeRules.count { it.enabled }} · Swipes: ${profile.swipeConfig.sequences.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(label = if (isActive) "ACTIVE" else "SAVED", active = isActive)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isActive) {
                            SonicPrimaryButton(
                                text = "Activate",
                                onClick = { onActivateProfile(profile.id) },
                                modifier = Modifier.testTag("activate_profile_${profile.id}")
                            )
                        } else {
                            Text("Currently Selected", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        }
                        Row {
                            IconButton(onClick = {
                                renameTarget = profile
                                renameText = profile.name
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Rename profile")
                            }
                            IconButton(onClick = { onDuplicateProfile(profile) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate profile")
                            }
                            IconButton(
                                onClick = { onDeleteProfile(profile.id) },
                                enabled = allProfiles.size > 1
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete profile", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        } else {
            // UI & Theme Customization (Module 6)
            item {
                SonicCard {
                    Text("Theme Mode & Dashboard Layout", style = MaterialTheme.typography.titleLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = customization.themeMode == mode,
                                onClick = {
                                    val defaultBg = when (mode) {
                                        AppThemeMode.LIGHT -> 0xFFF3F6FCL
                                        AppThemeMode.DARK -> 0xFF070B14L
                                        AppThemeMode.AMOLED -> 0xFF000000L
                                    }
                                    onUpdateCustomization { it.copy(themeMode = mode, backgroundColorArgb = defaultBg) }
                                },
                                label = { Text(mode.label) },
                                modifier = Modifier.weight(1f).testTag("theme_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DashboardLayoutMode.entries.forEach { layout ->
                            FilterChip(
                                selected = customization.dashboardLayout == layout,
                                onClick = { onUpdateCustomization { it.copy(dashboardLayout = layout) } },
                                label = { Text(layout.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    ColorSwatchRow(
                        label = "Button / Accent Color",
                        selectedArgb = customization.buttonColorArgb,
                        swatches = listOf(0xFF00E5FFL, 0xFF2BF29CL, 0xFF6C7CFFL, 0xFFFF9F1CL, 0xFFFF4D6DL),
                        onSelect = { col -> onUpdateCustomization { it.copy(buttonColorArgb = col) } }
                    )

                    ColorSwatchRow(
                        label = "Toggle Active Color",
                        selectedArgb = customization.toggleColorArgb,
                        swatches = listOf(0xFF2BF29CL, 0xFF00E5FFL, 0xFFA3FF33L, 0xFFFFB703L, 0xFFB565FFL),
                        onSelect = { col -> onUpdateCustomization { it.copy(toggleColorArgb = col) } }
                    )

                    ColorSwatchRow(
                        label = "Background Tint",
                        selectedArgb = customization.backgroundColorArgb,
                        swatches = listOf(0xFF070B14L, 0xFF000000L, 0xFF0D1824L, 0xFF140D22L, 0xFFF3F6FCL),
                        onSelect = { col -> onUpdateCustomization { it.copy(backgroundColorArgb = col) } }
                    )
                }
            }

            item {
                SonicCard {
                    Text("Shapes, Borders & Typography Scale", style = MaterialTheme.typography.titleLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ComponentShapeStyle.entries.forEach { style ->
                            FilterChip(
                                selected = customization.shapeStyle == style,
                                onClick = { onUpdateCustomization { it.copy(shapeStyle = style) } },
                                label = { Text(style.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text("Corner Radius: ${customization.cornerRadiusDp.toInt()} dp", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = customization.cornerRadiusDp,
                        onValueChange = { r -> onUpdateCustomization { it.copy(cornerRadiusDp = r) } },
                        valueRange = 4f..28f
                    )

                    Text("Border Thickness: ${String.format("%.1f", customization.borderThicknessDp)} dp", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = customization.borderThicknessDp,
                        onValueChange = { b -> onUpdateCustomization { it.copy(borderThicknessDp = b) } },
                        valueRange = 0f..3.5f
                    )

                    Text("Button Size Scale: ${String.format("%.2f", customization.buttonSizeScale)}x", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = customization.buttonSizeScale,
                        onValueChange = { s -> onUpdateCustomization { it.copy(buttonSizeScale = s) } },
                        valueRange = 0.85f..1.30f
                    )

                    Text("Font Size Scale: ${String.format("%.2f", customization.fontSizeScale)}x", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = customization.fontSizeScale,
                        onValueChange = { f -> onUpdateCustomization { it.copy(fontSizeScale = f) } },
                        valueRange = 0.85f..1.25f
                    )
                }
            }

            // Floating Panel Customization (Module 1.E + Module 6)
            item {
                val fp = customization.floatingPanel
                SonicCard {
                    Text("Floating Control Panel Customization", style = MaterialTheme.typography.titleLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FloatingPanelShape.entries.forEach { sh ->
                            FilterChip(
                                selected = fp.shape == sh,
                                onClick = { onUpdateCustomization { it.copy(floatingPanel = it.floatingPanel.copy(shape = sh)) } },
                                label = { Text(sh.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FloatingPanelIcon.entries.forEach { ic ->
                            FilterChip(
                                selected = fp.icon == ic,
                                onClick = { onUpdateCustomization { it.copy(floatingPanel = it.floatingPanel.copy(icon = ic)) } },
                                label = { Text(ic.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text("Floating Panel Size: ${String.format("%.2f", fp.sizeScale)}x", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = fp.sizeScale,
                        onValueChange = { s -> onUpdateCustomization { it.copy(floatingPanel = it.floatingPanel.copy(sizeScale = s)) } },
                        valueRange = 0.75f..1.35f
                    )

                    Text("Floating Opacity: ${(fp.alpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = fp.alpha,
                        onValueChange = { a -> onUpdateCustomization { it.copy(floatingPanel = it.floatingPanel.copy(alpha = a)) } },
                        valueRange = 0.35f..1.0f
                    )

                    ColorSwatchRow(
                        label = "Floating Panel Background",
                        selectedArgb = fp.backgroundColorArgb,
                        swatches = listOf(0xEE0D1528L, 0xEE000000L, 0xEE14213DL, 0xEE1F1336L, 0xEE0D2620L),
                        onSelect = { col -> onUpdateCustomization { it.copy(floatingPanel = it.floatingPanel.copy(backgroundColorArgb = col)) } }
                    )

                    ColorSwatchRow(
                        label = "Floating Panel Accent",
                        selectedArgb = fp.accentColorArgb,
                        swatches = listOf(0xFF00E5FFL, 0xFF2BF29CL, 0xFFFF9F1CL, 0xFFFF4D6DL, 0xFFA5B4FCL),
                        onSelect = { col -> onUpdateCustomization { it.copy(floatingPanel = it.floatingPanel.copy(accentColorArgb = col)) } }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField("Pos X", fp.positionX.toString(), {
                            it.toIntOrNull()?.let { px ->
                                onUpdateCustomization { cur -> cur.copy(floatingPanel = cur.floatingPanel.copy(positionX = px)) }
                            }
                        }, modifier = Modifier.weight(1f))
                        NumberInputField("Pos Y", fp.positionY.toString(), {
                            it.toIntOrNull()?.let { py ->
                                onUpdateCustomization { cur -> cur.copy(floatingPanel = cur.floatingPanel.copy(positionY = py)) }
                            }
                        }, modifier = Modifier.weight(1f))
                    }

                    Text("Visible Floating Controls", style = MaterialTheme.typography.titleMedium)
                    FloatingControlItem.entries.forEach { ctrl ->
                        val checked = ctrl in fp.visibleControls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateCustomization { cur ->
                                        val nextSet = if (checked) cur.floatingPanel.visibleControls - ctrl
                                        else cur.floatingPanel.visibleControls + ctrl
                                        cur.copy(floatingPanel = cur.floatingPanel.copy(visibleControls = nextSet))
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(ctrl.label, style = MaterialTheme.typography.bodyMedium)
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    onUpdateCustomization { cur ->
                                        val nextSet = if (isChecked) cur.floatingPanel.visibleControls + ctrl
                                        else cur.floatingPanel.visibleControls - ctrl
                                        cur.copy(floatingPanel = cur.floatingPanel.copy(visibleControls = nextSet))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    selectedArgb: Long,
    swatches: List<Long>,
    onSelect: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            swatches.forEach { argb ->
                val isSelected = selectedArgb == argb
                Surface(
                    shape = CircleShape,
                    border = if (isSelected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { onSelect(argb) }
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Color(argb.toInt())))
                }
            }
        }
    }
}
