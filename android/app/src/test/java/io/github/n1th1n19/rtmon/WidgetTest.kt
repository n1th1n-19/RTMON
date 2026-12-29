package io.github.n1th1n19.rtmon

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.BatteryManager
import android.os.PowerManager
import android.view.View
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val widgets = shadowOf(AppWidgetManager.getInstance(app))

    private fun setBattery(percent: Int) = shadowOf(app.getSystemService(BatteryManager::class.java))
        .setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, percent)

    private fun addWidget() = widgets.createWidget(SystemStatsWidget::class.java, R.layout.widget_system_stats)

    @Test fun `does nothing without a widget`() {
        SystemStatsWidget.refresh(app)
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
    }

    @Config(sdk = [28, 34])
    @Test fun `each tick shows readings and sets the next alarm`() {
        setBattery(9)
        val id = addWidget()
        SystemStatsWidget().onReceive(app, Intent(SystemStatsWidget.ACTION_TICK))
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        val spoken = widgets.getViewFor(id).findViewById<View>(R.id.widget_content).contentDescription
        assertTrue("$spoken", spoken.startsWith("CPU ") && spoken.contains("battery 9 percent (needs attention)"))
    }

    @Test fun `keeps the alarm chain but takes no readings while the screen is off`() {
        addWidget()
        alarms.cancelAll()
        val stored = app.getSharedPreferences("stats", Context.MODE_PRIVATE).all
        ShadowSystemClock.advanceBy(Duration.ofSeconds(5))
        shadowOf(app.getSystemService(PowerManager::class.java)).turnScreenOn(false)
        SystemStatsWidget.refresh(app)
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        assertEquals(stored, app.getSharedPreferences("stats", Context.MODE_PRIVATE).all)
    }

    @Test fun `opening the app restarts updates`() {
        addWidget()
        alarms.cancelAll()
        Robolectric.buildActivity(WidgetLauncherActivity::class.java).setup()
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
    }

    @Test fun `quick repeats reuse a reading and long pauses leave a gap`() {
        setBattery(81)
        val sampler = StatsSampler(app)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(60))
        assertEquals(1, sampler.sample().getValue(Stat.BATTERY).points.size)
        ShadowSystemClock.advanceBy(Duration.ofMillis(500))
        assertEquals(1, sampler.sample().getValue(Stat.BATTERY).points.size)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(5))
        assertEquals(2, sampler.sample().getValue(Stat.BATTERY).points.size)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(60))
        val points = sampler.sample().getValue(Stat.BATTERY).points
        assertEquals(listOf(81f, 81f, null, 81f), points)
    }

    @Test fun `images stay inside the memory limit`() {
        val image = WidgetRenderer(app).render(WidgetStyle.CLASSIC, 800f, 1600f, emptyMap(), 1_000_000)
        assertTrue(image.width.toLong() * image.height <= 1_000_000)
        assertEquals(0.5f, image.width.toFloat() / image.height, 0.01f)
    }

    /** Saves pictures to app/build/widget-images, so a design change can be looked at. */
    @Test fun `draws every size in both themes`() {
        val usual = mapOf(
            Stat.CPU to values(30, 34, 28, 41, 38, 52, 47, null, null, 66, 58, 49, 55, 63, 57, 44, 39, 46, 51, 48),
            Stat.RAM to values(55, 56, 56, 58, 57, 59, 61, null, null, 64, 63, 63, 61, 60, 61, 62, 62, 63, 62, 62),
            Stat.BATTERY to values(81, 81, 81, 81),
            Stat.NETWORK to History(listOf(4f, 6f, 30f, 44f, 12f, 8f, 66f, 80f, 74f, 36f, 40f).map { it * 31_000 }),
        )
        val alert = usual + mapOf(
            Stat.CPU to values(70, 78, 84, 88, 90, 93, 100),
            Stat.BATTERY to values(10, 9, 9),
            Stat.NETWORK to History(listOf(null)),
        )
        for (night in listOf("notnight", "night")) {
            RuntimeEnvironment.setQualifiers("+$night")
            for (style in WidgetStyle.values()) {
                for ((w, h) in listOf(330f to 170f, 157f to 157f, 157f to 72f, 330f to 76f, 330f to 330f, 110f to 40f, 250f to 110f)) {
                    save("${style.name}-${w.toInt()}x${h.toInt()}-$night", style, w, h, usual)
                }
                save("${style.name}-alert-$night", style, 330f, 170f, alert)
                save("${style.name}-alert-small-$night", style, 157f, 157f, alert)
                save("${style.name}-alert-short-$night", style, 250f, 110f, mapOf(Stat.RAM to values(95)))
            }
        }
    }

    @Test fun `draws every circle in both themes`() {
        val usual = SampleData.usual
        val alert = mapOf(Stat.CPU to values(88, 93, 100), Stat.BATTERY to values(10, 9, 9), Stat.RAM to History())
        for (night in listOf("notnight", "night")) {
            RuntimeEnvironment.setQualifiers("+$night")
            val renderer = WidgetRenderer(app)
            for (style in CircleStyle.values()) for (stat in Stat.values()) for (size in listOf(57f, 74f, 157f)) {
                for ((name, history) in listOf("usual" to usual, "alert" to alert)) {
                    val image = renderer.renderCircle(CircleLook(style, stat), size, history, Int.MAX_VALUE)
                    assertEquals("$style corner", Color.TRANSPARENT, image.getPixel(0, 0))
                    // Enough pictures to judge by eye; saving all of them is slow.
                    if (name == "usual" || stat == Stat.CPU) savePng("circle-$name-$night-${size.toInt()}-${style.name}-${stat.name}", image)
                }
            }
        }
    }

    @Test fun `draws every extra widget in both themes`() {
        val usual = SampleData.readings.copy(timeMs = 1_798_479_120_000)
        val alert = usual.copy(
            history = mapOf(Stat.CPU to values(88, 93, 100), Stat.BATTERY to values(10, 9, 9), Stat.RAM to values(95)),
            download = History(), battery = BatteryDetails(Power.ON_BATTERY, 47f, 3.6f), storage = Storage(128_000_000_000, 2_000_000_000),
            trails = mapOf(Stat.CPU to values(20, 60, null, 88, 93, 100)),
            cores = usual.cores.mapIndexed { i, core -> if (i > 5) core.copy(current = null) else core },
        )
        val nothing = Readings(emptyMap(), History(), History(), emptyMap(), null, null, emptyList(), 0L, null, usual.timeMs)
        for (night in listOf("notnight", "night")) {
            RuntimeEnvironment.setQualifiers("+$night")
            val renderer = WidgetRenderer(app)
            for (panel in Panel.values()) {
                val shape = panel.shape
                val sizes = listOf(shape.width to shape.height, shape.width * .75f to shape.height * .75f, shape.width to 220f)
                for ((name, readings) in listOf("usual" to usual, "alert" to alert, "nothing" to nothing)) {
                    sizes.take(if (name == "usual") 3 else 1).forEachIndexed { i, (w, h) ->
                        val content = renderer.renderPanel(panel, w, h, readings, Int.MAX_VALUE)
                        assertEquals("$panel corner", Color.TRANSPARENT, content.getPixel(0, 0))
                        val image = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888)
                        Canvas(image).apply {
                            if (panel.background != 0) drawColor(ContextCompat.getColor(app, panel.backgroundColor))
                            drawBitmap(content, 0f, 0f, null)
                        }
                        savePng("panel-$name$i-$night-${panel.ordinal + 10}-${panel.name}", image)
                    }
                    assertTrue(describePanel(app, panel, readings).isNotBlank())
                }
            }
        }
    }

    /** Draws the pictures for the launcher's widget list. See INSTRUCTIONS.md for how to update them. */
    @Test fun `draws the widget list previews`() {
        val readings = SampleData.readings.copy(timeMs = java.util.GregorianCalendar(2026, 11, 28, 10, 32).timeInMillis)
        for ((night, suffix) in listOf("notnight" to "", "night" to "-night")) {
            RuntimeEnvironment.setQualifiers("+$night")
            val renderer = WidgetRenderer(app)
            fun preview(name: String, content: Bitmap, background: Int?) {
                val image = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888)
                Canvas(image).apply {
                    val radius = 28f * app.resources.displayMetrics.density
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                    if (background != null) {
                        paint.color = ContextCompat.getColor(app, background)
                        drawRoundRect(0f, 0f, image.width.toFloat(), image.height.toFloat(), radius, radius, paint)
                    }
                    drawBitmap(content, 0f, 0f, null)
                }
                savePng("preview$suffix/preview_$name", image)
            }
            val main = WidgetStyle.DOT_MATRIX
            preview("main", renderer.render(main, 330f, 170f, readings.history, Int.MAX_VALUE), main.backgroundColor)
            preview("circle", renderer.renderCircle(CircleLook(CircleStyle.DOT_RING, Stat.CPU), 74f, readings.history, Int.MAX_VALUE), null)
            for (shape in PanelShape.values()) {
                val panel = shape.panels.first()
                val content = renderer.renderPanel(panel, shape.width, shape.height, readings, Int.MAX_VALUE)
                preview(shape.name.lowercase(), content, panel.backgroundColor.takeIf { panel.background != 0 })
            }
        }
    }

    @Test fun `every widget has its own preview`() {
        val previews = app.packageManager.queryBroadcastReceivers(
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(app.packageName), PackageManager.GET_META_DATA
        ).map { receiver ->
            val parser = receiver.activityInfo.loadXmlMetaData(app.packageManager, AppWidgetManager.META_DATA_APPWIDGET_PROVIDER)
            while (parser.next() != XmlPullParser.START_TAG) Unit
            parser.getAttributeResourceValue("http://schemas.android.com/apk/res/android", "previewImage", 0)
        }
        assertEquals(10, previews.size)
        assertEquals(previews.size, previews.distinct().size)
        for (id in previews) assertTrue(app.resources.getResourceEntryName(id).startsWith("preview_"))
    }

    @Test fun `extra widgets fit large text and wide squares`() {
        RuntimeEnvironment.setFontScale(1.3f)
        val renderer = WidgetRenderer(app)
        for (panel in Panel.values()) {
            val wide = if (panel.shape == PanelShape.SQUARE) 1.25f else 1f
            savePng("large-${panel.ordinal + 10}-${panel.name}", renderer.renderPanel(
                panel, panel.shape.width * wide, panel.shape.height, SampleData.readings, Int.MAX_VALUE
            ))
        }
    }

    @Test fun `extra widgets keep their own choice and share the alarm`() {
        setBattery(9)
        val store = PanelStore(app)
        val first = widgets.createWidget(SmallWidget::class.java, R.layout.widget_system_stats)
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        val spoken = widgets.getViewFor(first).findViewById<View>(R.id.widget_content).contentDescription
        assertTrue("$spoken", spoken.startsWith("battery 9 percent (needs attention)"))

        val second = widgets.createWidget(SmallWidget::class.java, R.layout.widget_system_stats)
        val picker = Robolectric.buildActivity(
            PanelPickerActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, second)
        ).setup().get()
        val list = picker.findViewById<android.view.ViewGroup>(R.id.style_list)
        assertEquals(PanelShape.SMALL.panels.size + 2, list.childCount) // heading and hint first
        list.getChildAt(2 + PanelShape.SMALL.panels.indexOf(Panel.STORAGE)).performClick()
        assertTrue(picker.isFinishing)
        assertEquals(Panel.STORAGE, store.panelOf(second, PanelShape.SMALL))
        assertEquals(Panel.BATTERY, store.panelOf(first, PanelShape.SMALL))
    }

    @Test fun `player buttons reach the player and widgets follow the song`() {
        val id = widgets.createWidget(PlayerLargeWidget::class.java, R.layout.widget_player_row)
        fun spoken() = "${widgets.getViewFor(id).findViewById<View>(R.id.widget_content).contentDescription}"
        assertEquals("Now playing. Tap to allow", spoken())
        android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", Player.listener(app).flattenToString())
        assertTrue(Player.allowed(app))
        SystemStatsWidget.refreshPlayers(app)
        assertEquals("Nothing playing", spoken())

        for (key in PlayerKey.values()) {
            assertTrue("$key", widgets.getViewFor(id).findViewById<View>(key.view).performClick())
            shadowOf(android.os.Looper.getMainLooper()).idle()
        }
        val audio = shadowOf(app.getSystemService(android.media.AudioManager::class.java))
        assertEquals(
            PlayerKey.values().flatMap { listOf(it.code, it.code) }, audio.dispatchedMediaKeyEvents.map { it.keyCode }
        )
    }

    @Test fun `a song moves on between two reports`() {
        fun state(kind: Int, speed: Float) = android.media.session.PlaybackState.Builder().setState(kind, 10_000L, speed, 1_000L).build()
        assertEquals(15_000L, Player.position(state(android.media.session.PlaybackState.STATE_PLAYING, 1f), 6_000L))
        assertEquals(20_000L, Player.position(state(android.media.session.PlaybackState.STATE_PLAYING, 2f), 6_000L))
        assertEquals(10_000L, Player.position(state(android.media.session.PlaybackState.STATE_PAUSED, 0f), 6_000L))
        assertEquals("1:24", Stats.playTime(84_000L))
        assertEquals("1:02:09", Stats.playTime(3_729_000L))
    }

    @Test fun `draws every player without a song and with long names`() {
        val long = SampleData.song.copy(title = "A very long song title that never fits on one line", artist = "Several artists, and then some more", art = null, playing = false)
        val songs = mapOf("example" to SampleData.song, "none" to Song(), "blocked" to Song(allowed = false), "long" to long)
        for (night in listOf("notnight", "night")) {
            RuntimeEnvironment.setQualifiers("+$night")
            val renderer = WidgetRenderer(app)
            for (panel in Panel.values().filter { it.shape.isPlayer }) for ((name, song) in songs) {
                val content = renderer.renderPanel(panel, panel.shape.width, panel.shape.height, Readings.of(song), Int.MAX_VALUE)
                val image = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888)
                Canvas(image).apply {
                    if (panel.background != 0) drawColor(ContextCompat.getColor(app, panel.backgroundColor))
                    drawBitmap(content, 0f, 0f, null)
                }
                savePng("player/$night-${panel.name}-$name", image)
            }
        }
    }

    @Test fun `nothing overlaps the text in a widget`() {
        val full = SampleData.usual.mapValues { (stat, history) -> history.add(if (stat == Stat.NETWORK) 888_000_000f else 100f) }
        val moods = mapOf("usual" to SampleData.readings, "full" to SampleData.readings.copy(history = full))
        val long = SampleData.song.copy(
            title = "A very long song title that never fits on one line", artist = "Several artists, and then some more",
            positionMs = 35_999_000L, durationMs = 36_000_000L
        )
        val songs = mapOf(
            "example" to SampleData.song, "none" to Song(), "blocked" to Song(allowed = false), "long" to long, "radio" to long.copy(durationMs = 0L)
        )
        val problems = mutableListOf<String>()
        fun check(name: String, w: Float, h: Float, draw: (Canvas) -> Unit) {
            val filled = listOf("MATERIAL_YOU", "CIRCLE_LIQUID", "PILL_").any { name.startsWith(it) }
            val paper = OverlapCanvas(Bitmap.createBitmap((w * 2).toInt(), (h * 2).toInt(), Bitmap.Config.ARGB_8888), filled)
            paper.scale(2f, 2f)
            draw(paper)
            paper.problems().forEach { problems += "$name ${w.toInt()}x${h.toInt()}: $it" }
        }
        for (scale in listOf(1f, 1.3f)) {
            RuntimeEnvironment.setFontScale(scale)
            val renderer = WidgetRenderer(app)
            for ((mood, readings) in moods) {
                for (style in WidgetStyle.values()) for ((w, h) in listOf(330f to 170f, 250f to 110f, 157f to 157f, 380f to 300f)) {
                    check("$style $mood x$scale", w, h) { renderer.draw(it, style, w, h, readings.history) }
                }
                for (style in CircleStyle.values()) for (stat in Stat.values()) {
                    check("CIRCLE_$style $stat $mood x$scale", 74f, 74f) { renderer.draw(it, CircleLook(style, stat), 74f, readings.history) }
                }
                for (panel in Panel.values().filter { !it.shape.isPlayer }) {
                    val (w, h) = panel.shape.width to panel.shape.height
                    check("$panel $mood x$scale", w, h) { renderer.draw(it, panel, w, h, readings) }
                }
            }
            for (panel in Panel.values().filter { it.shape.isPlayer }) for ((name, song) in songs) {
                for ((w, h) in PLAYER_SIZES.getValue(panel.shape)) {
                    check("$panel $name x$scale", w, h) { renderer.draw(it, panel, w, h, Readings.of(song)) }
                }
            }
        }
        File("build/overlaps.txt").apply { parentFile?.mkdirs() }.writeText(problems.joinToString("\n"))
        assertTrue("${problems.size} overlaps, see build/overlaps.txt", problems.isEmpty())
    }

    @Test fun `every size draws on a home screen`() {
        for (shape in PanelShape.values()) for (panel in shape.panels) {
            PanelStore(app).setNext(panel)
            val id = widgets.createWidget(shape.provider, R.layout.widget_system_stats)
            assertTrue("$panel", !widgets.getViewFor(id).findViewById<View>(R.id.widget_content).contentDescription.isNullOrBlank())
        }
        val trail = StatsSampler(app).run { readings(sample()) }.trails.getValue(Stat.CPU)
        assertEquals(1, trail.points.size)
    }

    @Test fun `players can go on the lock screen`() {
        val both = android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN or android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
        for (id in listOf(R.xml.widget_player_small, R.xml.widget_player_strip, R.xml.widget_player_square, R.xml.widget_player_large)) {
            val parser = app.resources.getXml(id)
            while (parser.next() != XmlPullParser.START_TAG) Unit
            assertEquals(both, parser.getAttributeIntValue("http://schemas.android.com/apk/res/android", "widgetCategory", 0))
        }
    }

    @Test fun `circles keep their own look and share the alarm`() {
        setBattery(9)
        val store = CircleStore(app)
        store.next = CircleLook(CircleStyle.RING, Stat.BATTERY)
        val first = widgets.createWidget(CircleWidget::class.java, R.layout.widget_circle)
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        val spoken = widgets.getViewFor(first).findViewById<View>(R.id.widget_content).contentDescription
        assertEquals("battery 9 percent (needs attention)", spoken)

        val second = widgets.createWidget(CircleWidget::class.java, R.layout.widget_circle)
        val picker = Robolectric.buildActivity(
            CirclePickerActivity::class.java, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, second)
        ).setup().get()
        picker.findViewById<View>(R.id.circle_ram).performClick()
        val row = picker.findViewById<android.view.ViewGroup>(R.id.circle_list).getChildAt(0) as android.view.ViewGroup
        row.getChildAt(CircleStyle.DOT_RING.ordinal).performClick()
        assertTrue(picker.isFinishing)
        assertEquals(CircleLook(CircleStyle.DOT_RING, Stat.RAM), store.lookOf(second))
        assertEquals(CircleLook(CircleStyle.RING, Stat.BATTERY), store.lookOf(first))
    }

    @Test fun `the picker applies a design to one widget or to all`() {
        val first = addWidget()
        val second = addWidget()
        val store = StyleStore(app)
        fun pick(intent: Intent, style: WidgetStyle) {
            val list = Robolectric.buildActivity(StylePickerActivity::class.java, intent).setup().get()
                .findViewById<android.view.ViewGroup>(R.id.style_list)
            list.getChildAt(list.childCount - WidgetStyle.values().size + style.ordinal).performClick()
        }
        assertEquals(WidgetStyle.DOT_MATRIX, store.styleOf(first))
        pick(Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, first), WidgetStyle.RINGS)
        assertEquals(WidgetStyle.RINGS, store.styleOf(first))
        assertEquals(WidgetStyle.DOT_MATRIX, store.styleOf(second))
        pick(Intent(), WidgetStyle.CLUSTER)
        assertEquals(WidgetStyle.CLUSTER, store.styleOf(first))
        assertEquals(WidgetStyle.CLUSTER, store.styleOf(second))
    }

    @Test fun `draws the pickers`() {
        val manager = shadowOf(AppWidgetManager.getInstance(app))
        for ((screen, widget) in listOf(
            StylePickerActivity::class.java to SystemStatsWidget::class.java,
            CirclePickerActivity::class.java to CircleWidget::class.java,
            PanelPickerActivity::class.java to StripWidget::class.java,
        )) {
            val id = manager.createWidget(widget, R.layout.widget_system_stats)
            val intent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            val view = Robolectric.buildActivity(screen, intent).setup().get().window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            savePng("screen-${screen.simpleName}", image)
        }
    }

    @Test fun `a widget placed from the app gets the design that was tapped`() {
        val first = addWidget()
        val placed = addWidget()
        app.sendBroadcast(
            Intent(app, SystemStatsWidget::class.java).setAction(SystemStatsWidget.ACTION_PLACED)
                .putExtra(SystemStatsWidget.EXTRA_STYLE, WidgetStyle.RACE.name).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, placed)
        )
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(WidgetStyle.RACE, StyleStore(app).styleOf(placed))
        assertEquals(WidgetStyle.DOT_MATRIX, StyleStore(app).styleOf(first))
    }

    @Test fun `the wall has every widget once`() {
        val wall = Offer.wall
        assertEquals(wall.size, wall.map { it.key }.toSet().size)
        assertEquals(WidgetStyle.values().toSet(), wall.filterIsInstance<Offer.Main>().map { it.style }.toSet())
        assertEquals(CircleStyle.values().toSet(), wall.filterIsInstance<Offer.Circle>().map { it.look.style }.toSet())
        assertEquals(Panel.values().toSet(), wall.filterIsInstance<Offer.Extra>().map { it.panel }.toSet())
        assertEquals(wall.size, Group.values().drop(1).sumOf { Offer.of(it).size })
    }

    private fun values(vararg v: Int?) = History(v.map { it?.toFloat() })

    private fun save(name: String, style: WidgetStyle, w: Float, h: Float, history: Map<Stat, History>) {
        val content = WidgetRenderer(app).render(style, w, h, history, Int.MAX_VALUE)
        val image = Bitmap.createBitmap(content.width, content.height, Bitmap.Config.ARGB_8888)
        Canvas(image).apply {
            drawColor(ContextCompat.getColor(app, style.backgroundColor))
            drawBitmap(content, 0f, 0f, null)
        }
        assertTrue(name, content.getPixel(0, 0) == Color.TRANSPARENT)
        savePng(name, image)
    }

    private fun savePng(name: String, image: Bitmap) {
        val file = File("build/widget-images/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** From the smallest a launcher allows to about what a lock screen gives. */
private val PLAYER_SIZES = mapOf(
    PanelShape.PLAYER_SMALL to listOf(157f to 72f, 110f to 48f, 180f to 100f, 157f to 220f),
    PanelShape.PLAYER_STRIP to listOf(330f to 76f, 180f to 48f, 250f to 56f, 380f to 110f),
    PanelShape.PLAYER_SQUARE to listOf(157f to 157f, 110f to 110f, 180f to 220f, 330f to 170f),
    PanelShape.PLAYER_LARGE to listOf(330f to 170f, 180f to 100f, 250f to 110f, 380f to 300f),
)

/**
 * Finds text that has something under it, over it, or that runs off the edge.
 * A [filled] widget fills up with colour behind its text, so there only the other two count.
 */
private class OverlapCanvas(private val image: Bitmap, private val filled: Boolean) : Canvas(image) {
    private class Mark(val text: String, val box: Rect, val after: IntArray)

    private val marks = mutableListOf<Mark>()
    private val found = mutableListOf<String>()

    override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
        val ink = Rect().also { paint.getTextBounds(text, 0, text.length, it) }
        val placed = RectF(ink).apply { offset(x, y) }
        @Suppress("DEPRECATION") matrix.mapRect(placed)
        val box = Rect().also { placed.round(it) }
        if (box.left < 0 || box.top < 0 || box.right > image.width || box.bottom > image.height) found += "'$text' runs off the edge"
        // An odometer wheel shows part of the next digit, cut off by the edge of the wheel.
        val nextDigit = text.length == 1 && !RectF(clipBounds).contains(x + ink.left, y + ink.top, x + ink.right, y + ink.bottom)
        if (nextDigit || !box.intersect(0, 0, image.width, image.height)) return super.drawText(text, x, y, paint)
        if (!filled && pixels(box).distinct().size > 1) found += "'$text' is drawn over something"
        super.drawText(text, x, y, paint)
        marks += Mark(text, box, pixels(box))
    }

    private fun pixels(box: Rect) = IntArray(box.width() * box.height())
        .also { image.getPixels(it, 0, box.width(), box.left, box.top, box.width(), box.height()) }

    fun problems() = found + marks.filter { !it.after.contentEquals(pixels(it.box)) }.map { "something is drawn over '${it.text}'" }
}
