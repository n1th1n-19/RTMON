package io.github.n1th1n19.rtmon

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * Chooses what an extra widget shows.
 * The launcher opens it for one widget, so only choices of that size are listed.
 */
class PanelPickerActivity : Activity() {

    private val store by lazy { PanelStore(this) }
    private val renderer by lazy { WidgetRenderer(this) }
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.dark())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager = AppWidgetManager.getInstance(this)
        // Other apps can open this screen, so only accept a widget that is ours.
        val shape = PanelShape.values().find { widgetId in manager.getAppWidgetIds(ComponentName(this, it.provider)) }
        if (shape == null) {
            finish()
            return
        }
        setResult(RESULT_CANCELED, result())
        setContentView(R.layout.activity_style_picker)
        findViewById<TextView>(R.id.picker_heading).setText(R.string.panel_picker_title)
        findViewById<TextView>(R.id.picker_hint).setText(R.string.panel_hint)

        val current = store.panelOf(widgetId, shape)
        val list = findViewById<LinearLayout>(R.id.style_list)
        shape.panels.forEach { list.addView(option(list, it, it == current)) }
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
        store.set(widgetId, panel)
        SystemStatsWidget.refresh(this)
        setResult(RESULT_OK, result())
        finish()
    }

    private fun result() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
}
