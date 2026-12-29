package io.github.n1th1n19.rtmon

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView

/**
 * Minimal launcher screen: add the widget to the home screen, and on Android 12
 * allow the exact alarms that the 5-second refresh needs.
 */
class WidgetLauncherActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var allowRefreshButton: Button

    private val widgetProvider by lazy { ComponentName(this, SystemStatsWidget::class.java) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_launcher)

        statusText = findViewById(R.id.status_text)
        allowRefreshButton = findViewById(R.id.allow_refresh_button)

        findViewById<Button>(R.id.add_widget_button).setOnClickListener { addWidget() }
        findViewById<Button>(R.id.choose_style_button).setOnClickListener {
            startActivity(Intent(this, StylePickerActivity::class.java))
        }
        findViewById<Button>(R.id.add_circle_button).setOnClickListener {
            startActivity(Intent(this, CirclePickerActivity::class.java))
        }
        findViewById<Button>(R.id.add_panel_button).setOnClickListener {
            startActivity(Intent(this, PanelPickerActivity::class.java))
        }
        allowRefreshButton.setOnClickListener { openAlarmSettings() }
    }

    // Re-check on every return: the pin dialog and permission screen both pause us.
    override fun onResume() {
        super.onResume()
        statusText.setText(if (SystemStatsWidget.anyWidget(this)) R.string.status_added else R.string.status_not_added)
        allowRefreshButton.visibility =
            if (SystemStatsWidget.canUseExactAlarms(this)) View.GONE else View.VISIBLE
        // A force stop or a changed permission cancels the alarms. Opening the app restarts them.
        SystemStatsWidget.refresh(this)
    }

    private fun addWidget() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val asked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            appWidgetManager.isRequestPinAppWidgetSupported &&
            appWidgetManager.requestPinAppWidget(widgetProvider, null, null)
        if (!asked) statusText.setText(R.string.pin_unsupported)
    }

    private fun openAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val app = Uri.parse("package:$packageName")
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
        }
    }
}
