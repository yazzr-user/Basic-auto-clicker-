package com.example.permission

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.model.InstalledAppInfo
import com.example.engine.AccessibilityEngine
import com.example.engine.SonicAccessibilityService

enum class SonicPermissionType {
    ACCESSIBILITY_SERVICE,
    MEDIA_PROJECTION,
    OVERLAY,
    NOTIFICATIONS,
    FOREGROUND_SERVICE,
    BATTERY_OPTIMIZATION,
    PACKAGE_VISIBILITY,
    STORAGE_SAF
}

data class PermissionStatusItem(
    val type: SonicPermissionType,
    val name: String,
    val isGranted: Boolean,
    val isOptional: Boolean,
    val statusLabel: String,
    val whyRequired: String,
    val troubleshooting: String,
    val actionLabel: String
)

object PermissionManager {

    fun isAccessibilityEnabled(context: Context): Boolean {
        if (AccessibilityEngine.isReady()) return true
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val expectedComponent = ComponentName(context, SonicAccessibilityService::class.java)
        val listMatch = enabledServices.any {
            val info = it.resolveInfo?.serviceInfo
            info != null && info.packageName == expectedComponent.packageName && info.name == expectedComponent.className
        }
        if (listMatch) return true

        val settingValue = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return settingValue.contains(expectedComponent.flattenToString(), ignoreCase = true) ||
            settingValue.contains(expectedComponent.flattenToShortString(), ignoreCase = true)
    }

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun areNotificationsEnabled(context: Context): Boolean {
        val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            managerEnabled && ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            managerEnabled
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun queryLaunchableApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                val isSystem = (info.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                InstalledAppInfo(
                    packageName = pkg,
                    appName = label,
                    isSystemApp = isSystem
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.appName.lowercase() }
    }

    fun isServiceRunning(context: Context, serviceClass: Class<*>): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        @Suppress("DEPRECATION")
        return am.getRunningServices(Int.MAX_VALUE).any {
            it.service.className == serviceClass.name
        }
    }

    fun getAllPermissionStatuses(
        context: Context,
        isMediaProjectionActive: Boolean,
        isForegroundServiceRunning: Boolean
    ): List<PermissionStatusItem> {
        val accessibilityOk = isAccessibilityEnabled(context)
        val overlayOk = canDrawOverlays(context)
        val notifOk = areNotificationsEnabled(context)
        val batteryOk = isIgnoringBatteryOptimizations(context)
        val visibleAppsCount = queryLaunchableApps(context).size

        return listOf(
            PermissionStatusItem(
                type = SonicPermissionType.ACCESSIBILITY_SERVICE,
                name = "Accessibility Service",
                isGranted = accessibilityOk,
                isOptional = false,
                statusLabel = if (accessibilityOk) "Connected" else "Disabled",
                whyRequired = "Required to dispatch tap/swipe gestures, read foreground app package, and inspect UI nodes for Route + Fare matching.",
                troubleshooting = "On OPPO Reno 11 Pro (ColorOS 14+) or Realme 8 5G: if Accessibility toggle is greyed out after sideloading, open App Info -> top-right menu -> Allow Restricted Settings, then enable Sonic Clicker in Accessibility.",
                actionLabel = if (accessibilityOk) "Open Settings" else "Enable Service"
            ),
            PermissionStatusItem(
                type = SonicPermissionType.MEDIA_PROJECTION,
                name = "Screen Capture (MediaProjection)",
                isGranted = isMediaProjectionActive,
                isOptional = false,
                statusLabel = if (isMediaProjectionActive) "Authorized" else "Not Authorized",
                whyRequired = "Required only for OCR Detection and Hybrid fallback when a target app does not expose text to Accessibility.",
                troubleshooting = "Tap Authorize and confirm 'Entire Screen' in the Android prompt. Android revokes projection on screen lock or manual status-bar stop.",
                actionLabel = if (isMediaProjectionActive) "Re-Authorize" else "Authorize Capture"
            ),
            PermissionStatusItem(
                type = SonicPermissionType.OVERLAY,
                name = "Display Over Other Apps",
                isGranted = overlayOk,
                isOptional = false,
                statusLabel = if (overlayOk) "Granted" else "Missing",
                whyRequired = "Required to render draggable click target markers, swipe path pins, and the movable floating control panel.",
                troubleshooting = "Settings -> Apps -> Special app access -> Display over other apps -> Sonic Clicker -> Allow.",
                actionLabel = "Overlay Settings"
            ),
            PermissionStatusItem(
                type = SonicPermissionType.NOTIFICATIONS,
                name = "Notifications",
                isGranted = notifOk,
                isOptional = false,
                statusLabel = if (notifOk) "Allowed" else "Blocked",
                whyRequired = "Displays persistent automation status, Emergency STOP action, and live click telemetry.",
                troubleshooting = "Required on Android 13+ so Foreground Service notifications remain visible while clicking outside the app.",
                actionLabel = if (notifOk) "Notification Settings" else "Grant Permission"
            ),
            PermissionStatusItem(
                type = SonicPermissionType.FOREGROUND_SERVICE,
                name = "Foreground Service (FGS)",
                isGranted = true,
                isOptional = false,
                statusLabel = if (isForegroundServiceRunning) "Running" else "Ready (Manifest Declared)",
                whyRequired = "Keeps click scheduling, floating controls, and MediaProjection capture alive reliably under Android 14+.",
                troubleshooting = "Declared with specialUse and mediaProjection types. Starts automatically when you activate floating controls or automation.",
                actionLabel = "Verify Status"
            ),
            PermissionStatusItem(
                type = SonicPermissionType.BATTERY_OPTIMIZATION,
                name = "Battery Optimization (Optional)",
                isGranted = batteryOk,
                isOptional = true,
                statusLabel = if (batteryOk) "Unrestricted" else "Standard Optimization",
                whyRequired = "Optional: prevents ColorOS / Realme UI from pausing long-running automation intervals in the background.",
                troubleshooting = "You do NOT have to disable battery protections. If clicks pause after 3 minutes on OPPO/Realme, optionally set Battery usage to 'Allow background activity'.",
                actionLabel = if (batteryOk) "Battery Settings" else "Optional Exempt"
            ),
            PermissionStatusItem(
                type = SonicPermissionType.PACKAGE_VISIBILITY,
                name = "Android Package Visibility",
                isGranted = visibleAppsCount > 0,
                isOptional = false,
                statusLabel = "Active ($visibleAppsCount launchable apps)",
                whyRequired = "Uses compliant <queries> launcher intent filters to list target apps without broad QUERY_ALL_PACKAGES permission.",
                troubleshooting = "Lists all launchable applications installed in your user profile for Target App scoping.",
                actionLabel = "Open Target Selector"
            ),
            PermissionStatusItem(
                type = SonicPermissionType.STORAGE_SAF,
                name = "Storage (Storage Access Framework)",
                isGranted = true,
                isOptional = false,
                statusLabel = "Ready (Zero-Permission SAF)",
                whyRequired = "Uses Android's built-in document picker to export, import, backup, and restore JSON profiles safely.",
                troubleshooting = "No broad storage permission is requested or needed. Choose any folder or Drive location when exporting/importing.",
                actionLabel = "Manage Profiles"
            )
        )
    }

    fun createAccessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createOverlaySettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createNotificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createBatteryOptimizationIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun createAppDetailsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
