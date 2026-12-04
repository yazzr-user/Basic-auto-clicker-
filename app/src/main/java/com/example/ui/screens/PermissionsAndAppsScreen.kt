package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.FullProfilePayload
import com.example.data.model.InstalledAppInfo
import com.example.data.model.TargetAppConfig
import com.example.permission.PermissionStatusItem
import com.example.permission.SonicPermissionType
import com.example.ui.components.SonicCard
import com.example.ui.components.SonicPrimaryButton
import com.example.ui.components.SonicSwitchRow
import com.example.ui.components.StatusPill

@Composable
fun PermissionsAndAppsScreen(
    permissions: List<PermissionStatusItem>,
    installedApps: List<InstalledAppInfo>,
    targetAppConfig: TargetAppConfig,
    allProfiles: List<FullProfilePayload>,
    activeForegroundPkg: String?,
    onRefreshPermissions: () -> Unit,
    onPermissionAction: (SonicPermissionType) -> Unit,
    onUpdateTargetConfig: ((TargetAppConfig) -> TargetAppConfig) -> Unit,
    onRefreshApps: () -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0 = Permissions, 1 = Target Apps
    var searchQuery by remember { mutableStateOf("") }
    var showSystemApps by remember { mutableStateOf(false) }

    val filteredApps = remember(installedApps, searchQuery, showSystemApps, targetAppConfig.selectedPackages) {
        installedApps.filter { app ->
            val matchesSystem = showSystemApps || !app.isSystemApp || app.packageName in targetAppConfig.selectedPackages
            val matchesQuery = searchQuery.isBlank() ||
                app.appName.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)
            matchesSystem && matchesQuery
        }.sortedByDescending { it.packageName in targetAppConfig.selectedPackages }
    }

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
                    Text("Permissions & Target Apps", style = MaterialTheme.typography.headlineMedium)
                    IconButton(onClick = {
                        onRefreshPermissions()
                        onRefreshApps()
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Verify permissions and apps")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = subTab == 0,
                        onClick = { subTab = 0 },
                        label = { Text("Permission Manager") },
                        modifier = Modifier.weight(1f).testTag("subtab_permissions")
                    )
                    FilterChip(
                        selected = subTab == 1,
                        onClick = { subTab = 1 },
                        label = { Text("Target Apps (${targetAppConfig.selectedPackages.size})") },
                        modifier = Modifier.weight(1f).testTag("subtab_target_apps")
                    )
                }
            }
        }

        if (subTab == 0) {
            item {
                SonicCard {
                    Text("Verification Guarantee", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Sonic Clicker reads live Android system state directly and never reports a disabled permission as active. No GPS, camera, microphone, or contacts permissions are requested.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onRefreshPermissions,
                        modifier = Modifier.fillMaxWidth().testTag("verify_all_permissions_button")
                    ) {
                        Text("Re-Verify All Permissions")
                    }
                }
            }

            items(permissions, key = { it.type.name }) { item ->
                SonicCard(accentBorder = !item.isGranted && !item.isOptional) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusPill(
                            label = item.statusLabel,
                            active = item.isGranted,
                            activeColor = MaterialTheme.colorScheme.secondary,
                            inactiveColor = if (item.isOptional) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = "Why required: ${item.whyRequired}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Troubleshooting: ${item.troubleshooting}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SonicPrimaryButton(
                            text = item.actionLabel,
                            onClick = { onPermissionAction(item.type) },
                            modifier = Modifier.weight(1f).testTag("perm_action_${item.type.name.lowercase()}")
                        )
                        OutlinedButton(
                            onClick = onRefreshPermissions,
                            modifier = Modifier.testTag("perm_verify_${item.type.name.lowercase()}")
                        ) {
                            Text("Verify")
                        }
                    }
                }
            }
        } else {
            item {
                SonicCard {
                    Text("Foreground App Scope", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Active foreground: ${activeForegroundPkg ?: "Unknown (enable Accessibility)"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    SonicSwitchRow(
                        title = "Allow Only in Selected Apps",
                        subtitle = "Automation triggers only when a selected app is in foreground",
                        checked = targetAppConfig.restrictToSelectedApps,
                        onCheckedChange = { onUpdateTargetConfig { cur -> cur.copy(restrictToSelectedApps = it) } },
                        testTag = "restrict_target_apps_switch"
                    )
                    SonicSwitchRow(
                        title = "Stop When Leaving Target App",
                        subtitle = "Immediately halts clicking if user switches away from selected app",
                        checked = targetAppConfig.stopWhenLeavingTargetApp,
                        onCheckedChange = { onUpdateTargetConfig { cur -> cur.copy(stopWhenLeavingTargetApp = it) } },
                        testTag = "stop_leaving_app_switch"
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search apps") },
                        label = { Text("Search installed apps") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("target_app_search")
                    )
                    SonicSwitchRow(
                        title = "Include System Launchable Apps",
                        checked = showSystemApps,
                        onCheckedChange = { showSystemApps = it },
                        testTag = "show_system_apps_switch"
                    )
                }
            }

            items(filteredApps, key = { it.packageName }) { app ->
                val isSelected = app.packageName in targetAppConfig.selectedPackages
                val boundProfileId = targetAppConfig.appProfileBindings[app.packageName]
                TargetAppRowCard(
                    app = app,
                    isSelected = isSelected,
                    boundProfileId = boundProfileId,
                    allProfiles = allProfiles,
                    onToggleSelect = { checked ->
                        onUpdateTargetConfig { cur ->
                            val nextSet = if (checked) {
                                (cur.selectedPackages + app.packageName).distinct()
                            } else {
                                cur.selectedPackages.filterNot { it == app.packageName }
                            }
                            cur.copy(selectedPackages = nextSet)
                        }
                    },
                    onAssignProfile = { profileId ->
                        onUpdateTargetConfig { cur ->
                            val nextMap = cur.appProfileBindings.toMutableMap()
                            if (profileId == null) nextMap.remove(app.packageName)
                            else nextMap[app.packageName] = profileId
                            cur.copy(appProfileBindings = nextMap)
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TargetAppRowCard(
    app: InstalledAppInfo,
    isSelected: Boolean,
    boundProfileId: String?,
    allProfiles: List<FullProfilePayload>,
    onToggleSelect: (Boolean) -> Unit,
    onAssignProfile: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val boundName = allProfiles.firstOrNull { it.id == boundProfileId }?.name ?: "Use Active Profile"

    SonicCard(accentBorder = isSelected) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(app.appName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Checkbox(
                checked = isSelected,
                onCheckedChange = onToggleSelect
            )
        }

        if (isSelected) {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded }
            ) {
                OutlinedTextField(
                    value = boundName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Assigned Profile") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Use Active Profile") },
                        onClick = {
                            onAssignProfile(null)
                            expanded = false
                        }
                    )
                    allProfiles.forEach { profile ->
                        DropdownMenuItem(
                            text = { Text(profile.name) },
                            onClick = {
                                onAssignProfile(profile.id)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}
