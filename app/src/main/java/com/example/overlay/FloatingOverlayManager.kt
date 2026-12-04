package com.example.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.data.model.BasicClickMode
import com.example.data.model.FloatingControlItem
import com.example.data.model.FloatingPanelConfig
import com.example.data.model.FloatingPanelIcon
import com.example.data.model.FloatingPanelShape
import com.example.data.model.FullProfilePayload
import com.example.data.model.RuntimeTelemetry
import com.example.data.model.UiCustomizationConfig
import com.example.engine.AutomationCoordinator

class FloatingOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var controlView: LinearLayout? = null
    private var controlParams: WindowManager.LayoutParams? = null
    private var statusTextView: TextView? = null
    private var speedTextView: TextView? = null
    private var counterTextView: TextView? = null
    private var startPauseButton: Button? = null

    private var confirmPromptView: LinearLayout? = null
    private val markerViews = mutableListOf<Pair<View, WindowManager.LayoutParams>>()

    private var currentProfile: FullProfilePayload = FullProfilePayload(id = "init", name = "Default")
    private var currentCustom: UiCustomizationConfig = UiCustomizationConfig()
    private var currentTelemetry: RuntimeTelemetry = RuntimeTelemetry()
    private var isShowing = false
    private var isCollapsed = false

    fun show(
        profile: FullProfilePayload,
        customization: UiCustomizationConfig,
        telemetry: RuntimeTelemetry
    ) {
        if (!Settings.canDrawOverlays(context)) return
        currentProfile = profile
        currentCustom = customization
        currentTelemetry = telemetry
        if (!isShowing) {
            createControlPanel()
            isShowing = true
        } else {
            rebuildControlPanel()
        }
        rebuildMarkers()
        updateTelemetry(telemetry)
    }

    fun hide() {
        isShowing = false
        removeControlPanel()
        clearMarkers()
        removeConfirmationPrompt()
    }

    fun updateProfile(profile: FullProfilePayload) {
        currentProfile = profile
        if (isShowing) {
            rebuildMarkers()
            updateTelemetry(currentTelemetry)
        }
    }

    fun updateCustomization(customization: UiCustomizationConfig) {
        currentCustom = customization
        if (isShowing) {
            rebuildControlPanel()
        }
    }

    fun updateTelemetry(telemetry: RuntimeTelemetry) {
        val wasRunning = currentTelemetry.isBasicActive || currentTelemetry.isConditionalActive || currentTelemetry.isSwipeActive
        val isNowRunning = telemetry.isBasicActive || telemetry.isConditionalActive || telemetry.isSwipeActive
        currentTelemetry = telemetry

        if (!isShowing) return
        controlView?.post {
            val running = telemetry.isBasicActive || telemetry.isConditionalActive || telemetry.isSwipeActive
            startPauseButton?.text = when {
                !running -> "START"
                telemetry.isPaused -> "RESUME"
                else -> "PAUSE"
            }
            speedTextView?.text = "Req ${telemetry.requestedIntervalMs}ms · Act ${telemetry.actualIntervalMs}ms"
            counterTextView?.text = "Clicks: ${telemetry.clickCount} · Swipes: ${telemetry.swipeCount}"
            statusTextView?.text = when {
                telemetry.isPaused -> "PAUSED"
                telemetry.isConditionalActive -> "SMART ACTIVE"
                telemetry.isBasicActive -> "CLICKING"
                telemetry.isSwipeActive -> "SWIPING"
                else -> "READY"
            }
            if (wasRunning != isNowRunning) {
                updateMarkerTouchability(isNowRunning)
            }
        }
    }

    fun showConfirmationPrompt(summary: String, onDecision: (Boolean) -> Unit) {
        if (!Settings.canDrawOverlays(context)) {
            onDecision(false)
            return
        }
        removeConfirmationPrompt()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F010182C"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(2), Color.parseColor("#00E5FF"))
            }
        }
        val title = TextView(context).apply {
            text = "MATCHED RIDE OFFER"
            setTextColor(Color.parseColor("#00E5FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
        }
        val body = TextView(context).apply {
            text = summary
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(4), 0, dp(10))
        }
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val approveBtn = Button(context).apply {
            text = "CONFIRM TAP"
            setBackgroundColor(Color.parseColor("#2BF29C"))
            setTextColor(Color.parseColor("#06121A"))
            setOnClickListener {
                removeConfirmationPrompt()
                onDecision(true)
            }
        }
        val skipBtn = Button(context).apply {
            text = "SKIP"
            setBackgroundColor(Color.parseColor("#2B3550"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                removeConfirmationPrompt()
                onDecision(false)
            }
        }
        row.addView(approveBtn)
        row.addView(skipBtn)
        card.addView(title)
        card.addView(body)
        card.addView(row)

        val params = createOverlayParams(
            width = WindowManager.LayoutParams.WRAP_CONTENT,
            height = WindowManager.LayoutParams.WRAP_CONTENT,
            x = 40,
            y = 180,
            touchable = true
        )
        confirmPromptView = card
        runCatching { windowManager.addView(card, params) }
    }

    private fun removeConfirmationPrompt() {
        confirmPromptView?.let { runCatching { windowManager.removeView(it) } }
        confirmPromptView = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createControlPanel() {
        val panelCfg = currentCustom.floatingPanel
        val scale = panelCfg.sizeScale.coerceIn(0.75f, 1.35f)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            alpha = panelCfg.alpha.coerceIn(0.35f, 1.0f)
            val pad = (dp(10) * scale).toInt()
            setPadding(pad, pad, pad, pad)
            background = buildPanelDrawable(panelCfg)
        }

        // Draggable header bar
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val iconGlyph = when (panelCfg.icon) {
            FloatingPanelIcon.BOLT -> "⚡"
            FloatingPanelIcon.TARGET -> "◎"
            FloatingPanelIcon.RADAR -> "◉"
            FloatingPanelIcon.PLAY -> "▶"
        }
        val titleView = TextView(context).apply {
            text = "$iconGlyph SONIC"
            setTextColor(panelCfg.accentColorArgb.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, dp(8), 0)
        }
        val statusView = TextView(context).apply {
            text = "READY"
            setTextColor(Color.parseColor("#CFE0FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * scale)
            setPadding(0, 0, dp(8), 0)
        }
        statusTextView = statusView

        val collapseBtn = TextView(context).apply {
            text = if (isCollapsed) "▼" else "▲"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)
            setPadding(dp(6), dp(2), dp(6), dp(2))
            setOnClickListener {
                isCollapsed = !isCollapsed
                rebuildControlPanel()
            }
        }
        header.addView(titleView)
        header.addView(statusView)
        header.addView(collapseBtn)
        root.addView(header)

        if (!isCollapsed && panelCfg.shape != FloatingPanelShape.COMPACT_ORB) {
            val controls = panelCfg.visibleControls
            if (FloatingControlItem.CURRENT_SPEED in controls) {
                speedTextView = TextView(context).apply {
                    text = "Req ${currentTelemetry.requestedIntervalMs}ms · Act ${currentTelemetry.actualIntervalMs}ms"
                    setTextColor(Color.parseColor("#9FB4D6"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * scale)
                    setPadding(0, dp(4), 0, dp(2))
                }
                root.addView(speedTextView)
            }
            if (FloatingControlItem.CLICK_COUNTER in controls) {
                counterTextView = TextView(context).apply {
                    text = "Clicks: ${currentTelemetry.clickCount} · Swipes: ${currentTelemetry.swipeCount}"
                    setTextColor(Color.parseColor("#E3ECFF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * scale)
                    setPadding(0, 0, 0, dp(6))
                }
                root.addView(counterTextView)
            }

            val row1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            if (FloatingControlItem.START_PAUSE in controls) {
                startPauseButton = makeActionButton("START", panelCfg.accentColorArgb.toInt(), Color.parseColor("#07101E"), scale) {
                    val running = currentTelemetry.isBasicActive || currentTelemetry.isConditionalActive || currentTelemetry.isSwipeActive
                    if (!running) {
                        AutomationCoordinator.toggleBasicClicker(true)
                    } else {
                        AutomationCoordinator.togglePauseResume()
                    }
                }
                row1.addView(startPauseButton)
            }
            if (FloatingControlItem.STOP in controls) {
                row1.addView(makeActionButton("STOP", Color.parseColor("#2B3654"), Color.WHITE, scale) {
                    AutomationCoordinator.toggleBasicClicker(false)
                    AutomationCoordinator.toggleSwipeSequencer(false)
                    AutomationCoordinator.toggleConditionalAutomation(false)
                })
            }
            if (row1.childCount > 0) root.addView(row1)

            val row2 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            if (FloatingControlItem.ADD_CLICK in controls) {
                row2.addView(makeActionButton("+CLICK", Color.parseColor("#1B2844"), Color.parseColor("#00E5FF"), scale) {
                    val baseX = (540f + (currentProfile.basicClick.multiPoints.size * 45) % 240)
                    val baseY = (950f + (currentProfile.basicClick.multiPoints.size * 55) % 300)
                    AutomationCoordinator.addClickPointFromOverlay(baseX, baseY)
                })
            }
            if (FloatingControlItem.ADD_SWIPE in controls) {
                row2.addView(makeActionButton("+SWIPE", Color.parseColor("#1B2844"), Color.parseColor("#2BF29C"), scale) {
                    AutomationCoordinator.addSwipeFromOverlay(540f, 1650f, 540f, 750f)
                })
            }
            if (row2.childCount > 0) root.addView(row2)

            if (FloatingControlItem.EMERGENCY_STOP in controls) {
                val estop = makeActionButton("EMERGENCY STOP", Color.parseColor("#FF3B5C"), Color.WHITE, scale) {
                    AutomationCoordinator.emergencyStop("Emergency STOP pressed on floating panel")
                }
                root.addView(estop)
            }
        }

        val params = createOverlayParams(
            width = WindowManager.LayoutParams.WRAP_CONTENT,
            height = WindowManager.LayoutParams.WRAP_CONTENT,
            x = panelCfg.positionX,
            y = panelCfg.positionY,
            touchable = true
        )

        var startX = 0
        var startY = 0
        var touchStartX = 0f
        var touchStartY = 0f

        header.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchStartX).toInt()
                    params.y = startY + (event.rawY - touchStartY).toInt()
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }
                else -> false
            }
        }

        controlView = root
        controlParams = params
        runCatching { windowManager.addView(root, params) }
    }

    private fun rebuildControlPanel() {
        val lastX = controlParams?.x ?: currentCustom.floatingPanel.positionX
        val lastY = controlParams?.y ?: currentCustom.floatingPanel.positionY
        removeControlPanel()
        currentCustom = currentCustom.copy(
            floatingPanel = currentCustom.floatingPanel.copy(positionX = lastX, positionY = lastY)
        )
        createControlPanel()
        updateTelemetry(currentTelemetry)
    }

    private fun removeControlPanel() {
        controlView?.let { runCatching { windowManager.removeView(it) } }
        controlView = null
        controlParams = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun rebuildMarkers() {
        clearMarkers()
        if (!Settings.canDrawOverlays(context)) return
        val running = currentTelemetry.isBasicActive || currentTelemetry.isConditionalActive || currentTelemetry.isSwipeActive
        val cfg = currentProfile.basicClick

        if (cfg.mode == BasicClickMode.SINGLE_POINT) {
            if (cfg.singlePoint.enabled) {
                addMarker(
                    label = "1",
                    x = cfg.singlePoint.x,
                    y = cfg.singlePoint.y,
                    touchable = !running,
                    colorHex = "#00E5FF"
                ) { nx, ny ->
                    AutomationCoordinator.updateSinglePointCoordinates(nx, ny)
                }
            }
        } else {
            cfg.multiPoints
                .filter { it.enabled }
                .sortedBy { it.orderIndex }
                .forEachIndexed { idx, pt ->
                    addMarker(
                        label = "${idx + 1}",
                        x = pt.x,
                        y = pt.y,
                        touchable = !running,
                        colorHex = "#2BF29C"
                    ) { nx, ny ->
                        AutomationCoordinator.updateMultiPointCoordinates(pt.id, nx, ny)
                    }
                }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addMarker(
        label: String,
        x: Float,
        y: Float,
        touchable: Boolean,
        colorHex: String,
        onMoved: (Float, Float) -> Unit
    ) {
        val sizePx = dp(40)
        val view = TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#AA0B1020"))
                setStroke(dp(3), Color.parseColor(colorHex))
            }
        }

        val params = createOverlayParams(
            width = sizePx,
            height = sizePx,
            x = (x - sizePx / 2).toInt().coerceAtLeast(0),
            y = (y - sizePx / 2).toInt().coerceAtLeast(0),
            touchable = touchable
        )

        var startX = 0
        var startY = 0
        var rawStartX = 0f
        var rawStartY = 0f

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    rawStartX = event.rawX
                    rawStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (startX + (event.rawX - rawStartX).toInt()).coerceAtLeast(0)
                    params.y = (startY + (event.rawY - rawStartY).toInt()).coerceAtLeast(0)
                    runCatching { windowManager.updateViewLayout(view, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    onMoved(params.x + sizePx / 2f, params.y + sizePx / 2f)
                    true
                }
                else -> false
            }
        }

        markerViews += view to params
        runCatching { windowManager.addView(view, params) }
    }

    private fun updateMarkerTouchability(isRunning: Boolean) {
        markerViews.forEach { (view, params) ->
            params.flags = if (isRunning) {
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            } else {
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            }
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun clearMarkers() {
        markerViews.forEach { (v, _) -> runCatching { windowManager.removeView(v) } }
        markerViews.clear()
    }

    private fun buildPanelDrawable(cfg: FloatingPanelConfig): GradientDrawable {
        val radius = when (cfg.shape) {
            FloatingPanelShape.ROUNDED_RECT -> dp(18).toFloat()
            FloatingPanelShape.PILL -> dp(32).toFloat()
            FloatingPanelShape.COMPACT_ORB -> dp(99).toFloat()
        }
        return GradientDrawable().apply {
            setColor(cfg.backgroundColorArgb.toInt())
            cornerRadius = radius
            setStroke(dp(1), cfg.accentColorArgb.toInt())
        }
    }

    private fun makeActionButton(
        text: String,
        bgColor: Int,
        fgColor: Int,
        scale: Float,
        onClick: () -> Unit
    ): Button {
        return Button(context).apply {
            this.text = text
            setTextColor(fgColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f * scale)
            setTypeface(null, Typeface.BOLD)
            isAllCaps = true
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = (dp(34) * scale).toInt()
            setPadding((dp(8) * scale).toInt(), dp(2), (dp(8) * scale).toInt(), dp(2))
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createOverlayParams(
        width: Int,
        height: Int,
        x: Int,
        y: Int,
        touchable: Boolean
    ): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val flags = if (touchable) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return WindowManager.LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
}
