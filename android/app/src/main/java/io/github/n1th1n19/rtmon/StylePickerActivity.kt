package io.github.n1th1n19.rtmon

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import kotlin.math.sin

/**
 * Shows every design with sample readings and applies the one you tap.
 *
 * The launcher opens it for one widget. RTMON's own screen opens it without a widget,
 * and then the choice applies to all of them.
 */
class StylePickerActivity : Activity() {

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.dark())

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

    /** A wave with a steady ripple on top, so a heatmap has quiet and busy spells. */
    private fun trail(top: Float) = History(List(History.TRAIL) { i ->
        top * (.45f + .3f * sin(i / 17f) + .2f * sin(i * 2.3f)).coerceIn(0f, 1f)
    })

    /** Extra readings to go with [usual]. The clock shows the real time. */
    val readings: Readings
        get() = Readings(
            history = usual,
            download = History(usual.getValue(Stat.NETWORK).points.map { it!! * .9f }),
            upload = History(listOf(12, 14, 10, 18, 20, 16, 12, 10, 14, 22, 26, 24, 20, 18, 14, 12, 16, 20, 18, 6).map { it * 31_000f }),
            trails = mapOf(Stat.CPU to trail(100f), Stat.NETWORK to trail(1_200_000f)),
            battery = BatteryDetails(Power.CHARGING, 36f, 4.2f, 40 * 60_000L, R.string.source_usb, R.string.health_good),
            storage = Storage(128_000_000_000, 37_000_000_000),
            cores = listOf(34, 41, 28, 52, 66, 72, 58, 90).map { Core(it * 31_000L, 3_100_000L) },
            uptimeMs = 86 * 3_600_000L,
            dataBytes = 4_218_000_000,
            timeMs = System.currentTimeMillis(),
            memory = Memory(5_260_000_000, 8_480_000_000),
            song = song,
        )

    val song by lazy { Song("Example song", "Example artist", cover(), playing = true, positionMs = 84_000L, durationMs = 214_000L) }

    /** A made-up cover: a low sun over water. */
    private fun cover(): Bitmap {
        val image = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(0xFFF2B84B.toInt())
        paint.color = 0xFFE4572E.toInt()
        canvas.drawCircle(150f, 150f, 82f, paint)
        paint.color = 0xFF17505C.toInt()
        canvas.drawRect(0f, 165f, 300f, 300f, paint)
        paint.color = 0xFFE4572E.toInt()
        for (i in 0..4) canvas.drawRoundRect(150f - 66f + i * 13f, 180f + i * 20f, 150f + 66f - i * 13f, 187f + i * 20f, 4f, 4f, paint)
        return image
    }
}
