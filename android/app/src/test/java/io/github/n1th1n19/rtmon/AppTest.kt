package io.github.n1th1n19.rtmon

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AppTest {

    @get:Rule val app = createAndroidComposeRule<WidgetLauncherActivity>()

    private fun tap(text: String) = app.onNodeWithText(text).performScrollTo().performClick()

    private fun start() = app.onNodeWithText("See the widgets").performClick()

    @Test fun `first run leads to the widgets once`() {
        start()
        app.onNodeWithTag("wall").assertExists()
        assertTrue(Settings(app.activity).welcomed)
        app.activityRule.scenario.recreate()
        app.onNodeWithTag("wall").assertExists()
    }

    @Test fun `every widget opens and back returns`() {
        start()
        for (offer in Offer.wall) {
            val name = app.activity.getString(offer.title)
            val tile = hasContentDescription("$name, ${offer.cells.first} × ${offer.cells.second}")
            app.onNodeWithTag("wall").performScrollToNode(tile)
            app.onNode(tile).performClick()
            app.onNodeWithText(name).assertExists()
            app.onNodeWithContentDescription("Back").performClick()
        }
        app.onNodeWithText("Circles").performClick()
        app.onNodeWithText("Dot ring", useUnmergedTree = true).assertDoesNotExist()
        app.onNodeWithContentDescription("Dot ring, 2 × 2").performClick()
        app.onNodeWithText("Battery").performClick()
        app.onNodeWithText("Battery").assertIsSelected()
    }

    @Test fun `each reading opens its details and back returns`() {
        start()
        app.onNodeWithText("Readings").performClick()
        for ((name, detail) in listOf("Memory" to "Now", "Battery" to "Now", "Network" to "Download")) {
            tap(name)
            app.onNodeWithText(detail).assertExists()
            app.onNodeWithContentDescription("Back").performClick()
        }
    }

    @Test fun `settings are saved and change the alarm`() {
        shadowOf(AppWidgetManager.getInstance(app.activity)).createWidget(SystemStatsWidget::class.java, R.layout.widget_system_stats)
        start()
        app.onNodeWithText("Settings").performClick()
        tap("60 s")
        app.onNodeWithText("60 s").assertIsSelected()
        assertEquals(60, Settings(app.activity).refreshSeconds)
        val alarms = shadowOf(app.activity.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertEquals(1, alarms.size)
        assertTrue(alarms[0].triggerAtTime - android.os.SystemClock.elapsedRealtime() in 55_000..60_000)
        tap("If updates stop")
        app.onNodeWithText("Choose Unrestricted.").assertExists()
    }

    @Test fun `the app stays dark on a light phone when other settings change`() {
        RuntimeEnvironment.setQualifiers("+w320dp-h600dp")
        app.activityRule.scenario.recreate()
        var ink = 0
        app.runOnUiThread { app.activity.setContent { RtmonTheme { ink = LocalContext.current.getColor(R.color.widget_ink) } } }
        app.waitForIdle()
        assertEquals(android.graphics.Color.WHITE, ink)
    }

    @Test fun `the status names every problem`() {
        val fine = SampleData.readings
        assertTrue(problems(fine).isEmpty())
        val bad = fine.copy(
            history = fine.history + (Stat.CPU to History(listOf(95f))) + (Stat.BATTERY to History(listOf(9f))),
            battery = fine.battery!!.copy(celsius = 46f)
        )
        assertEquals(listOf(R.string.problem_hot, R.string.problem_cpu, R.string.problem_battery), problems(bad))
        assertNull(makerStep("Google"))
        assertEquals(R.string.help_step_samsung, makerStep("Samsung"))
    }

    @Test fun `draws every screen`() = drawScreens("dark")

    @Test fun `draws every screen with large text on a small phone`() {
        RuntimeEnvironment.setFontScale(1.5f)
        RuntimeEnvironment.setQualifiers("+w320dp-h600dp")
        app.activityRule.scenario.recreate()
        drawScreens("large")
    }

    private fun drawScreens(name: String) {
        val usual = SampleData.readings
        val high = usual.copy(
            history = usual.history + (Stat.CPU to History(listOf(40f, 44f, 50f, 60f, 72f, 84f, 90f, 95f))) + (Stat.BATTERY to History(listOf(9f))),
            cores = usual.cores.mapIndexed { i, core -> if (i == 7) core.copy(current = null) else core },
        )
        val nothing = Readings(emptyMap(), History(), History(), emptyMap(), null, null, emptyList(), 0L, null, 0L)
        draw("$name-0-welcome") { WelcomeScreen {} }
        for (group in Group.values()) draw("$name-1-widgets-${group.name}") { Wall(usual, group, 0) }
        for (first in listOf(5, 13, 23, 33, 43)) draw("$name-1-widgets-from-$first") { Wall(usual, Group.ALL, first) }
        draw("$name-1-widgets-nothing") { Wall(nothing, Group.ALL, 0) }
        for (id in listOf("main,CLUSTER", "circle,DOT_RING", "extra,HEATMAP_CPU", "extra,CORES", "extra,PLAYER_CARD")) draw("$name-2-widget-$id") {
            WidgetScreen(Offer.find(id)!!, { usual.copy(song = Song(allowed = false)) }, id != "extra,CORES", true, {}, {}, {}, {}, {})
        }
        draw("$name-3-readings") { ReadingsScreen(usual, false, {}, {}, {}) }
        draw("$name-3-readings-problems") { ReadingsScreen(high, true, {}, {}, {}) }
        for (stat in Stat.values()) draw("$name-4-${stat.name}") { DetailScreen(stat, if (stat == Stat.CPU) high else usual) {} }
        draw("$name-6-settings") { SettingsScreen(5, WidgetStyle.DOT_MATRIX, "2.1.0", {}, {}, {}, {}) }
        draw("$name-7-help") { HelpScreen("samsung", {}, {}) }
    }

    @Composable
    private fun Wall(readings: Readings, group: Group, first: Int) =
        key(group, first) { WidgetsScreen({ readings }, group, rememberLazyStaggeredGridState(first), {}, {}, {}) }

    private fun draw(name: String, screen: @Composable () -> Unit) {
        app.runOnUiThread { app.activity.setContent { RtmonTheme(screen) } }
        app.waitForIdle()
        app.runOnUiThread {
            val view = app.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
            val file = File("build/widget-images/app/$name.png").apply { parentFile!!.mkdirs() }
            file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
