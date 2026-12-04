package com.example.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

data class OfferTextContainer(
    val id: String,
    val texts: List<String>,
    val combinedText: String,
    val bounds: Rect,
    val clickableNodes: List<AccessibilityButtonCandidate>
)

data class AccessibilityButtonCandidate(
    val text: String,
    val bounds: Rect,
    val viewId: String?
)

data class AccessibilityScreenSnapshot(
    val packageName: String?,
    val containers: List<OfferTextContainer>,
    val allButtons: List<AccessibilityButtonCandidate>,
    val fullText: String,
    val capturedAtMs: Long
)

sealed class ConfirmClickResult {
    data class ClickedViaAccessibilityNode(val label: String) : ConfirmClickResult()
    data class ClickedViaGestureFallback(val x: Float, val y: Float, val label: String) : ConfirmClickResult()
    data class TestModeMatchOnly(val label: String, val x: Float, val y: Float) : ConfirmClickResult()
    data class NotFound(val reason: String) : ConfirmClickResult()
}

object AccessibilityEngine {
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _foregroundPackage = MutableStateFlow<String?>(null)
    val foregroundPackage: StateFlow<String?> = _foregroundPackage.asStateFlow()

    @Volatile
    private var serviceInstance: SonicAccessibilityService? = null

    internal fun onServiceConnected(service: SonicAccessibilityService) {
        serviceInstance = service
        _isConnected.value = true
    }

    internal fun onServiceDisconnected() {
        serviceInstance = null
        _isConnected.value = false
    }

    internal fun updateForegroundPackage(pkg: String?) {
        if (!pkg.isNullOrBlank()) {
            _foregroundPackage.value = pkg
        }
    }

    fun isReady(): Boolean = serviceInstance != null && _isConnected.value

    suspend fun dispatchTap(x: Float, y: Float, durationMs: Long = 40L): Boolean {
        val service = serviceInstance ?: return false
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        val safeDuration = durationMs.coerceIn(10L, 1500L)
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(service, gesture, safeDuration + 800L)
    }

    suspend fun dispatchSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 300L
    ): Boolean {
        val service = serviceInstance ?: return false
        val safeDuration = durationMs.coerceIn(50L, 5000L)
        val path = Path().apply {
            moveTo(startX.coerceAtLeast(1f), startY.coerceAtLeast(1f))
            lineTo(endX.coerceAtLeast(1f), endY.coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(service, gesture, safeDuration + 1000L)
    }

    private suspend fun dispatchGestureSuspend(
        service: SonicAccessibilityService,
        gesture: GestureDescription,
        timeoutMs: Long
    ): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        val dispatched = service.dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    deferred.complete(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    deferred.complete(false)
                }
            },
            null
        )
        if (!dispatched) return false
        return withTimeoutOrNull(timeoutMs) { deferred.await() } ?: false
    }

    fun captureScreenSnapshot(): AccessibilityScreenSnapshot? {
        val service = serviceInstance ?: return null
        val root = service.rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _foregroundPackage.value = pkg
        }

        val containers = mutableListOf<OfferTextContainer>()
        val allButtons = mutableListOf<AccessibilityButtonCandidate>()
        val allTexts = mutableListOf<String>()

        collectContainers(root, containers, allButtons, allTexts, depth = 0)

        // Fallback: if no nested containers captured text, group root-level texts into one container
        if (containers.isEmpty() && allTexts.isNotEmpty()) {
            val rootBounds = Rect()
            root.getBoundsInScreen(rootBounds)
            containers += OfferTextContainer(
                id = "root_container",
                texts = allTexts.toList(),
                combinedText = allTexts.joinToString("\n"),
                bounds = rootBounds,
                clickableNodes = allButtons.toList()
            )
        }

        return AccessibilityScreenSnapshot(
            packageName = pkg,
            containers = containers,
            allButtons = allButtons,
            fullText = allTexts.joinToString("\n"),
            capturedAtMs = System.currentTimeMillis()
        )
    }

    fun tryClickConfirmNode(
        keywords: List<String>,
        preferredContainerBounds: Rect?,
        testModeOnly: Boolean
    ): ConfirmClickResult {
        val service = serviceInstance ?: return ConfirmClickResult.NotFound("Accessibility service disconnected")
        val root = service.rootInActiveWindow ?: return ConfirmClickResult.NotFound("No active window")

        val matches = mutableListOf<Pair<AccessibilityNodeInfo, Rect>>()
        findMatchingButtonNodes(root, keywords, matches)

        if (matches.isEmpty()) {
            return ConfirmClickResult.NotFound("No Accessibility button matched keywords")
        }

        // Prefer button inside or closest to the matched ride offer container
        val chosen = if (preferredContainerBounds != null) {
            matches.firstOrNull { (_, rect) ->
                Rect.intersects(preferredContainerBounds, rect) ||
                    preferredContainerBounds.contains(rect.centerX(), rect.centerY())
            } ?: matches.minByOrNull { (_, rect) ->
                val dx = rect.centerX() - preferredContainerBounds.centerX()
                val dy = rect.centerY() - preferredContainerBounds.centerY()
                dx * dx + dy * dy
            }!!
        } else {
            matches.first()
        }

        val (node, rect) = chosen
        val label = node.text?.toString() ?: node.contentDescription?.toString() ?: "Confirm"

        if (testModeOnly) {
            return ConfirmClickResult.TestModeMatchOnly(
                label = label,
                x = rect.exactCenterX(),
                y = rect.exactCenterY()
            )
        }

        // Try direct node click first; walk up to clickable parent if needed
        var clickTarget: AccessibilityNodeInfo? = node
        var clicked = false
        while (clickTarget != null) {
            if (clickTarget.isClickable && clickTarget.isEnabled) {
                clicked = clickTarget.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (clicked) break
            }
            clickTarget = clickTarget.parent
        }

        return if (clicked) {
            ConfirmClickResult.ClickedViaAccessibilityNode(label)
        } else {
            ConfirmClickResult.NotFound("Node not directly clickable; fallback coordinate (${rect.centerX()}, ${rect.centerY()})")
        }
    }

    private fun collectContainers(
        node: AccessibilityNodeInfo,
        containers: MutableList<OfferTextContainer>,
        allButtons: MutableList<AccessibilityButtonCandidate>,
        allTexts: MutableList<String>,
        depth: Int
    ) {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val nodeText = node.text?.toString()?.trim().orEmpty()
        val nodeDesc = node.contentDescription?.toString()?.trim().orEmpty()
        val effectiveText = nodeText.ifEmpty { nodeDesc }

        if (effectiveText.isNotEmpty()) {
            allTexts += effectiveText
        }

        val className = node.className?.toString().orEmpty()
        val looksLikeButton = node.isClickable ||
            className.contains("Button", ignoreCase = true)

        if (looksLikeButton && effectiveText.isNotEmpty() && rect.width() > 0 && rect.height() > 0) {
            allButtons += AccessibilityButtonCandidate(
                text = effectiveText,
                bounds = Rect(rect),
                viewId = node.viewIdResourceName
            )
        }

        // Identify card/item containers (depth 2..8 with multiple text descendants)
        if (depth in 2..8 && node.childCount >= 2 && rect.width() > 120 && rect.height() > 80) {
            val childTexts = mutableListOf<String>()
            val childButtons = mutableListOf<AccessibilityButtonCandidate>()
            extractDescendantSummary(node, childTexts, childButtons, 0)
            if (childTexts.size >= 2) {
                containers += OfferTextContainer(
                    id = "${rect.left}_${rect.top}_${rect.right}_${rect.bottom}",
                    texts = childTexts,
                    combinedText = childTexts.joinToString("\n"),
                    bounds = Rect(rect),
                    clickableNodes = childButtons
                )
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectContainers(child, containers, allButtons, allTexts, depth + 1)
        }
    }

    private fun extractDescendantSummary(
        node: AccessibilityNodeInfo,
        texts: MutableList<String>,
        buttons: MutableList<AccessibilityButtonCandidate>,
        relDepth: Int
    ) {
        if (relDepth > 6) return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val t = node.text?.toString()?.trim().orEmpty()
        val d = node.contentDescription?.toString()?.trim().orEmpty()
        val effective = t.ifEmpty { d }
        if (effective.isNotEmpty()) {
            texts += effective
            if (node.isClickable || node.className?.toString()?.contains("Button", true) == true) {
                buttons += AccessibilityButtonCandidate(effective, Rect(rect), node.viewIdResourceName)
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            extractDescendantSummary(child, texts, buttons, relDepth + 1)
        }
    }

    private fun findMatchingButtonNodes(
        node: AccessibilityNodeInfo,
        keywords: List<String>,
        out: MutableList<Pair<AccessibilityNodeInfo, Rect>>
    ) {
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val combined = "$text $desc".trim()

        if (combined.isNotEmpty()) {
            val matchesKeyword = keywords.any { kw ->
                kw.isNotBlank() && combined.contains(kw.trim(), ignoreCase = true)
            }
            if (matchesKeyword) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    out += node to rect
                }
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findMatchingButtonNodes(child, keywords, out)
        }
    }
}

class SonicAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityEngine.onServiceConnected(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            AccessibilityEngine.updateForegroundPackage(pkg)
        }
    }

    override fun onInterrupt() {
        // Safely stop automation if system interrupts accessibility binding
        AutomationCoordinator.emergencyStop("Accessibility service interrupted by system")
    }

    override fun onDestroy() {
        super.onDestroy()
        AccessibilityEngine.onServiceDisconnected()
        AutomationCoordinator.onPermissionRevoked("Accessibility Service disconnected")
    }
}
