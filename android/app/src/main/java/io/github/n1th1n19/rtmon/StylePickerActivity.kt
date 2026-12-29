package io.github.n1th1n19.rtmon

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * Shows every design with sample readings and applies the one you tap.
 *
 * The launcher opens it for one widget. RTMON's own screen opens it without a widget,
 * and then the choice applies to all of them.
 */
class StylePickerActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ours = AppWidgetManager.getInstance(this)
            .getAppWidgetIds(ComponentName(this, SystemStatsWidget::class.java))
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val forOneWidget = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        // Other apps can open this screen, so only accept a widget that is ours.
        if (forOneWidget && widgetId !in ours) {
            finish()
            return
        }
        // Leaving without a choice keeps the widget with the default design.
        setResult(RESULT_CANCELED, resultFor(widgetId))
        setContentView(R.layout.activity_style_picker)
        if (!forOneWidget) findViewById<TextView>(R.id.picker_hint).setText(R.string.picker_hint_all)

        val store = StyleStore(this)
        val current = if (forOneWidget) store.styleOf(widgetId) else store.default
        val renderer = WidgetRenderer(this)
        val list = findViewById<LinearLayout>(R.id.style_list)
        WidgetStyle.values().forEach { style ->
            list.addView(option(list, renderer, style, style == current) {
                if (forOneWidget) store.set(widgetId, style) else store.setForAll(style)
                SystemStatsWidget.refresh(this)
                setResult(RESULT_OK, resultFor(widgetId))
                finish()
            })
        }
    }

    private fun option(
        parent: ViewGroup, renderer: WidgetRenderer, style: WidgetStyle, selected: Boolean, choose: () -> Unit
    ): View = layoutInflater.inflate(R.layout.item_style, parent, false).apply {
        val title = getString(style.title)
        findViewById<TextView>(R.id.style_name).text =
            if (selected) getString(R.string.picker_current, title) else title
        findViewById<ImageView>(R.id.style_preview).apply {
            setImageBitmap(renderer.render(style, PREVIEW_WIDTH, PREVIEW_HEIGHT, SampleData.usual, Int.MAX_VALUE))
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(this@StylePickerActivity, style.backgroundColor))
                cornerRadius = 28f * resources.displayMetrics.density
            }
        }
        isSelected = selected
        setOnClickListener { choose() }
    }

    private fun resultFor(widgetId: Int) = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private companion object {
        const val PREVIEW_WIDTH = 330f
        const val PREVIEW_HEIGHT = 170f
    }
}

/** Made-up readings for previews. */
object SampleData {
    private fun values(vararg v: Int) = History(v.map { it.toFloat() })

    val usual: Map<Stat, History> = mapOf(
        Stat.CPU to values(30, 34, 28, 41, 38, 52, 47, 60, 72, 66, 58, 49, 55, 63, 57, 44, 39, 46, 51, 48),
        Stat.RAM to values(55, 56, 56, 58, 57, 59, 61, 60, 62, 64, 63, 63, 61, 60, 61, 62, 62, 63, 62, 62),
        Stat.BATTERY to values(76, 76, 76, 77, 77, 77, 78, 78, 78, 78, 79, 79, 79, 80, 80, 80, 80, 81, 81, 81),
        Stat.NETWORK to History(
            listOf(4, 6, 10, 30, 44, 38, 22, 12, 8, 16, 40, 66, 80, 74, 52, 36, 28, 34, 46, 40).map { it * 31_000f }
        ),
    )
}
