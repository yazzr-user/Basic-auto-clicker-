package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.engine.AutomationCoordinator

class SonicAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_START_BASIC -> {
                val t = AutomationCoordinator.telemetry.value
                val running = t.isBasicActive || t.isConditionalActive || t.isSwipeActive
                if (!running) {
                    AutomationCoordinator.toggleBasicClicker(true)
                } else {
                    AutomationCoordinator.togglePauseResume()
                }
                requestUpdate(context)
            }
            ACTION_WIDGET_EMERGENCY_STOP -> {
                AutomationCoordinator.emergencyStop("Emergency STOP via Home Widget")
                requestUpdate(context)
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_START_BASIC = "com.example.action.WIDGET_START_BASIC"
        const val ACTION_WIDGET_EMERGENCY_STOP = "com.example.action.WIDGET_EMERGENCY_STOP"

        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, SonicAppWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            ids.forEach { id -> updateAppWidget(context, manager, id) }
        }

        private fun updateAppWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_sonic_control)
            val t = AutomationCoordinator.telemetry.value
            val running = t.isBasicActive || t.isConditionalActive || t.isSwipeActive

            val statusLabel = when {
                t.isPaused -> "PAUSED · ${t.clickCount} clicks"
                t.isConditionalActive -> "SMART ON · ${t.conditionalMatchCount} hits"
                t.isBasicActive -> "ACTIVE · ${t.clickCount} clicks (${t.actualIntervalMs}ms)"
                t.isSwipeActive -> "SWIPE ON · ${t.swipeCount} swipes"
                else -> "IDLE · ${t.clickCount} clicks"
            }

            views.setTextViewText(R.id.widget_status, statusLabel)
            views.setTextViewText(
                R.id.widget_btn_play,
                when {
                    !running -> "START"
                    t.isPaused -> "RESUME"
                    else -> "PAUSE"
                }
            )

            val launchIntent = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, launchIntent)

            val startIntent = PendingIntent.getBroadcast(
                context,
                11,
                Intent(context, SonicAppWidgetProvider::class.java).setAction(ACTION_WIDGET_START_BASIC),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_btn_play, startIntent)

            val stopIntent = PendingIntent.getBroadcast(
                context,
                12,
                Intent(context, SonicAppWidgetProvider::class.java).setAction(ACTION_WIDGET_EMERGENCY_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_btn_stop, stopIntent)

            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
