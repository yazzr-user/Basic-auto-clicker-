package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class BasicClickMode {
    SINGLE_POINT,
    MULTI_POINT
}

@Serializable
enum class RouteMatchMode {
    EXACT,
    CONTAINS
}

@Serializable
enum class FareComparisonMode {
    EXACT,
    MINIMUM,
    MAXIMUM,
    RANGE
}

@Serializable
enum class DetectionMode {
    ACCESSIBILITY_ONLY,
    OCR_ONLY,
    HYBRID
}

@Serializable
enum class PowerMode(val label: String) {
    ECO("ECO"),
    BALANCED("BALANCED"),
    PERFORMANCE("PERFORMANCE")
}

@Serializable
enum class AppThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED")
}

@Serializable
enum class DashboardLayoutMode(val label: String) {
    CARDS("Cards"),
    GRID("Grid"),
    COMPACT("Compact")
}

@Serializable
enum class ComponentShapeStyle(val label: String) {
    ROUNDED("Rounded"),
    PILL("Pill"),
    SHARP("Sharp")
}

@Serializable
enum class FloatingPanelShape(val label: String) {
    ROUNDED_RECT("Dock"),
    PILL("Capsule"),
    COMPACT_ORB("Orb")
}

@Serializable
enum class FloatingPanelIcon(val label: String) {
    BOLT("Sonic Bolt"),
    TARGET("Reticle"),
    RADAR("Pulse"),
    PLAY("Play")
}

@Serializable
enum class FloatingControlItem(val label: String) {
    START_PAUSE("Start / Pause"),
    STOP("Stop"),
    EMERGENCY_STOP("Emergency Stop"),
    ADD_CLICK("Add Click"),
    ADD_SWIPE("Add Swipe"),
    CURRENT_SPEED("Speed Readout"),
    CLICK_COUNTER("Click Counter")
}

@Serializable
data class ClickPoint(
    val id: String,
    val label: String,
    val x: Float,
    val y: Float,
    val enabled: Boolean = true,
    val intervalMs: Long = 150L,
    val durationMs: Long = 40L,
    val delayAfterMs: Long = 0L,
    val repeatCount: Int = 1,
    val orderIndex: Int = 0
)

@Serializable
data class BasicClickConfig(
    val mode: BasicClickMode = BasicClickMode.SINGLE_POINT,
    val singlePoint: ClickPoint = ClickPoint(
        id = "single_1",
        label = "Primary Target",
        x = 540f,
        y = 1200f,
        enabled = true,
        intervalMs = 150L,
        durationMs = 40L,
        delayAfterMs = 0L,
        repeatCount = 1,
        orderIndex = 0
    ),
    val multiPoints: List<ClickPoint> = listOf(
        ClickPoint("pt_1", "Point 1", 360f, 1000f, true, 180L, 45L, 50L, 1, 0),
        ClickPoint("pt_2", "Point 2", 720f, 1300f, true, 180L, 45L, 50L, 1, 1)
    ),
    val globalIntervalMs: Long = 150L,
    val usePerPointInterval: Boolean = false,
    val clickDurationMs: Long = 40L,
    val initialDelayMs: Long = 500L,
    val repeatDelayMs: Long = 100L,
    val clickCountLimit: Int = 50,
    val unlimitedClicks: Boolean = true,
    val loopCount: Int = 10,
    val unlimitedLoops: Boolean = true
)

@Serializable
data class SwipeSequenceItem(
    val id: String,
    val label: String,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val durationMs: Long = 300L,
    val intervalMs: Long = 500L,
    val delayAfterMs: Long = 150L,
    val enabled: Boolean = true,
    val orderIndex: Int = 0
)

@Serializable
data class SwipeConfig(
    val enabled: Boolean = false,
    val sequences: List<SwipeSequenceItem> = listOf(
        SwipeSequenceItem(
            id = "sw_1",
            label = "Scroll Feed Up",
            startX = 540f,
            startY = 1750f,
            endX = 540f,
            endY = 650f,
            durationMs = 280L,
            intervalMs = 600L,
            delayAfterMs = 150L,
            enabled = true,
            orderIndex = 0
        )
    ),
    val loopCount: Int = 5,
    val unlimitedLoops: Boolean = true,
    val initialDelayMs: Long = 300L
)

@Serializable
data class RouteRule(
    val id: String,
    val keyword: String,
    val matchMode: RouteMatchMode = RouteMatchMode.CONTAINS,
    val enabled: Boolean = true
)

@Serializable
data class FareRule(
    val comparisonMode: FareComparisonMode = FareComparisonMode.MINIMUM,
    val exactFare: Double = 250.0,
    val minFare: Double = 180.0,
    val maxFare: Double = 950.0,
    val currencySymbol: String = "₹",
    val normalizeCurrency: Boolean = true
)

@Serializable
data class ConditionalConfig(
    val routeRules: List<RouteRule> = listOf(
        RouteRule("r_1", "Pellamedu", RouteMatchMode.CONTAINS, true),
        RouteRule("r_2", "Gandhipuram", RouteMatchMode.CONTAINS, true),
        RouteRule("r_3", "RS Puram", RouteMatchMode.CONTAINS, true),
        RouteRule("r_4", "Peelamedu", RouteMatchMode.CONTAINS, true),
        RouteRule("r_5", "Singanallur", RouteMatchMode.CONTAINS, true)
    ),
    val fareRule: FareRule = FareRule(),
    val detectionMode: DetectionMode = DetectionMode.HYBRID,
    val ocrIntervalMs: Long = 250L,
    val confirmButtonKeywords: List<String> = listOf("Confirm", "Accept", "Accept Ride", "Confirm Booking"),
    val cooldownMs: Long = 2500L,
    val requireSameOfferContainer: Boolean = true,
    val requireUserConfirmation: Boolean = false,
    val duplicateClickPrevention: Boolean = true,
    val testModeOnly: Boolean = false,
    val maxClicksPerMinute: Int = 20
)

@Serializable
data class TargetAppConfig(
    val selectedPackages: List<String> = emptyList(),
    val appProfileBindings: Map<String, String> = emptyMap(),
    val restrictToSelectedApps: Boolean = true,
    val stopWhenLeavingTargetApp: Boolean = true
)

@Serializable
data class FloatingPanelConfig(
    val sizeScale: Float = 1.0f,
    val shape: FloatingPanelShape = FloatingPanelShape.ROUNDED_RECT,
    val backgroundColorArgb: Long = 0xEE0D1528L,
    val accentColorArgb: Long = 0xFF00E5FFL,
    val alpha: Float = 0.94f,
    val icon: FloatingPanelIcon = FloatingPanelIcon.BOLT,
    val positionX: Int = 24,
    val positionY: Int = 260,
    val visibleControls: Set<FloatingControlItem> = setOf(
        FloatingControlItem.START_PAUSE,
        FloatingControlItem.STOP,
        FloatingControlItem.EMERGENCY_STOP,
        FloatingControlItem.ADD_CLICK,
        FloatingControlItem.ADD_SWIPE,
        FloatingControlItem.CURRENT_SPEED,
        FloatingControlItem.CLICK_COUNTER
    )
)

@Serializable
data class UiCustomizationConfig(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val buttonColorArgb: Long = 0xFF00E5FFL,
    val backgroundColorArgb: Long = 0xFF070B14L,
    val toggleColorArgb: Long = 0xFF2BF29CL,
    val shapeStyle: ComponentShapeStyle = ComponentShapeStyle.ROUNDED,
    val cornerRadiusDp: Float = 18f,
    val borderThicknessDp: Float = 1.2f,
    val buttonSizeScale: Float = 1.0f,
    val fontSizeScale: Float = 1.0f,
    val dashboardLayout: DashboardLayoutMode = DashboardLayoutMode.CARDS,
    val floatingPanel: FloatingPanelConfig = FloatingPanelConfig()
)

@Serializable
data class FullProfilePayload(
    val id: String,
    val name: String,
    val basicClick: BasicClickConfig = BasicClickConfig(),
    val swipeConfig: SwipeConfig = SwipeConfig(),
    val conditionalConfig: ConditionalConfig = ConditionalConfig(),
    val targetAppConfig: TargetAppConfig = TargetAppConfig(),
    val powerMode: PowerMode = PowerMode.BALANCED,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class ProfileBackupBundle(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val profiles: List<FullProfilePayload>,
    val customization: UiCustomizationConfig? = null
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean
)

data class RuntimeTelemetry(
    val isGlobalEnabled: Boolean = false,
    val isBasicActive: Boolean = false,
    val isConditionalActive: Boolean = false,
    val isSwipeActive: Boolean = false,
    val isPaused: Boolean = false,
    val clickCount: Long = 0L,
    val swipeCount: Long = 0L,
    val conditionalMatchCount: Long = 0L,
    val requestedIntervalMs: Long = 150L,
    val actualIntervalMs: Long = 0L,
    val ocrLatencyMs: Long = 0L,
    val detectionLatencyMs: Long = 0L,
    val currentRamMb: Float = 0f,
    val peakRamMb: Float = 0f,
    val cpuUsagePercent: Float? = null,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val estimatedDrainPctPerHour: Float = 0f,
    val thermalStatusLabel: String = "Nominal",
    val thermalStatusCode: Int = 0,
    val activeForegroundPackage: String? = null,
    val lastOfferSummary: String = "Awaiting ride offer scan",
    val lastActionStatus: String = "Idle",
    val pendingConfirmationOffer: String? = null,
    val lastStoppedReason: String? = null
)

data class SimulatorEstimate(
    val modeLabel: String,
    val detectionMode: DetectionMode?,
    val batteryDrainPctPerHour: Float,
    val estimatedRamMb: Float,
    val cpuWorkloadLabel: String,
    val cpuLoadPercent: Int,
    val ocrLoadLabel: String,
    val expectedDetectionLatencyMs: Long,
    val expectedClickIntervalMs: Long,
    val usesRealBenchmark: Boolean
)
