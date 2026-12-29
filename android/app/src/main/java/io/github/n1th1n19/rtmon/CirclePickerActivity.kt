package io.github.n1th1n19.rtmon

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast

/**
 * Chooses a stat and a design for a circle widget.
 *
 * The launcher opens it for one widget. RTMON's own screen opens it without a widget,
 * and then the choice adds a new circle to the home screen.
 */
class CirclePickerActivity : Activity() {

    private val provider by lazy { ComponentName(this, CircleWidget::class.java) }
    private val store by lazy { CircleStore(this) }
    private val renderer by lazy { WidgetRenderer(this) }
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.themed())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        // Other apps can open this screen, so only accept a widget that is ours.
        if (forOneWidget() && widgetId !in AppWidgetManager.getInstance(this).getAppWidgetIds(provider)) {
            finish()
            return
        }
        setResult(RESULT_CANCELED, result())
        setContentView(R.layout.activity_circle_picker)
        if (!forOneWidget()) findViewById<TextView>(R.id.circle_hint).setText(R.string.circle_hint_add)

        val stats = findViewById<RadioGroup>(R.id.circle_stats)
        stats.check(STAT_BUTTONS.getValue(current().stat))
        stats.setOnCheckedChangeListener { _, _ -> showDesigns() }
        showDesigns()
    }

    private fun forOneWidget() = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID

    private fun current() = if (forOneWidget()) store.lookOf(widgetId) else store.next

    private fun showDesigns() {
        val checked = findViewById<RadioGroup>(R.id.circle_stats).checkedRadioButtonId
        val stat = STAT_BUTTONS.entries.first { it.value == checked }.key
        val inUse = if (forOneWidget()) current() else null
        val list = findViewById<LinearLayout>(R.id.circle_list)
        list.removeAllViews()
        CircleStyle.values().toList().chunked(COLUMNS).forEach { styles ->
            val row = LinearLayout(this)
            list.addView(row)
            styles.forEach { style ->
                val look = CircleLook(style, stat)
                row.addView(layoutInflater.inflate(R.layout.item_circle, row, false).apply {
                    val title = getString(style.title)
                    findViewById<TextView>(R.id.circle_name).text =
                        if (look == inUse) getString(R.string.picker_current, title) else title
                    findViewById<ImageView>(R.id.circle_preview).setImageBitmap(
                        renderer.renderCircle(look, PREVIEW, SampleData.usual, Int.MAX_VALUE)
                    )
                    isSelected = look == inUse
                    setOnClickListener { choose(look) }
                })
            }
        }
    }

    private fun choose(look: CircleLook) {
        store.next = look
        if (forOneWidget()) {
            store.set(widgetId, look)
            SystemStatsWidget.refresh(this)
            setResult(RESULT_OK, result())
            finish()
            return
        }
        val manager = AppWidgetManager.getInstance(this)
        val asked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(provider, null, null)
        if (!asked) {
            // The hint is at the top of a list that may be scrolled away.
            Toast.makeText(this, R.string.pin_unsupported, Toast.LENGTH_LONG).show()
        }
    }

    private fun result() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

    private companion object {
        const val COLUMNS = 2
        const val PREVIEW = 120f

        val STAT_BUTTONS = mapOf(
            Stat.CPU to R.id.circle_cpu,
            Stat.RAM to R.id.circle_ram,
            Stat.BATTERY to R.id.circle_battery,
            Stat.NETWORK to R.id.circle_network,
        )
    }
}
