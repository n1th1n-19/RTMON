package io.github.n1th1n19.rtmon

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

/**
 * Chooses what an extra widget shows.
 *
 * The launcher opens it for one widget, and then only choices of that size are listed.
 * RTMON's own screen opens it without a widget, and then a tap adds a new one.
 */
class PanelPickerActivity : Activity() {

    private val store by lazy { PanelStore(this) }
    private val renderer by lazy { WidgetRenderer(this) }
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.themed())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val forOneWidget = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        val manager = AppWidgetManager.getInstance(this)
        // Other apps can open this screen, so only accept a widget that is ours.
        val shape = PanelShape.values().find { widgetId in manager.getAppWidgetIds(ComponentName(this, it.provider)) }
        if (forOneWidget && shape == null) {
            finish()
            return
        }
        setResult(RESULT_CANCELED, result())
        setContentView(R.layout.activity_style_picker)
        findViewById<TextView>(R.id.picker_heading).setText(R.string.panel_picker_title)
        findViewById<TextView>(R.id.picker_hint).setText(if (forOneWidget) R.string.panel_hint else R.string.panel_hint_add)

        val current = shape?.let { store.panelOf(widgetId, it) }
        val list = findViewById<LinearLayout>(R.id.style_list)
        (shape?.panels ?: Panel.values().toList()).forEach { list.addView(option(list, it, it == current)) }
    }

    private fun option(list: LinearLayout, panel: Panel, selected: Boolean): View =
        layoutInflater.inflate(R.layout.item_style, list, false).apply {
            val density = resources.displayMetrics.density
            val title = getString(panel.title)
            findViewById<TextView>(R.id.style_name).text = if (selected) getString(R.string.picker_current, title) else title
            findViewById<ImageView>(R.id.style_preview).apply {
                layoutParams = layoutParams.apply { width = (panel.shape.width * density).toInt() }
                setImageBitmap(renderer.renderPanel(panel, panel.shape.width, panel.shape.height, SampleData.readings, Int.MAX_VALUE))
                if (panel.background != 0) background = GradientDrawable().apply {
                    setColor(ContextCompat.getColor(this@PanelPickerActivity, panel.backgroundColor))
                    cornerRadius = 28f * density
                }
            }
            isSelected = selected
            setOnClickListener { choose(panel) }
        }

    private fun choose(panel: Panel) {
        store.setNext(panel)
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            store.set(widgetId, panel)
            SystemStatsWidget.refresh(this)
            setResult(RESULT_OK, result())
            finish()
            return
        }
        val manager = AppWidgetManager.getInstance(this)
        val asked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(this, panel.shape.provider), null, null)
        // The hint is at the top of a list that may be scrolled away.
        if (!asked) Toast.makeText(this, R.string.pin_unsupported, Toast.LENGTH_LONG).show()
    }

    private fun result() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
}
