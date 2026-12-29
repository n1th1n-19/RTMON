package io.github.n1th1n19.rtmon

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    @Test fun `first run leads to the dashboard once`() {
        app.onNodeWithText("See what your phone is doing").assertExists()
        app.onNodeWithText("Not now").performClick()
        app.onNodeWithText("Memory").assertExists()
        assertTrue(Settings(app.activity).welcomed)
        app.activityRule.scenario.recreate()
        app.onNodeWithText("See what your phone is doing").assertDoesNotExist()
    }

    @Test fun `each reading opens its details and back returns`() {
        app.onNodeWithText("Not now").performClick()
        for ((name, detail) in listOf("Memory" to "Now", "Battery" to "Now", "Network" to "Download")) {
            tap(name)
            app.onNodeWithText(detail).assertExists()
            app.onNodeWithContentDescription("Back").performClick()
            app.onNodeWithText("Add a widget").assertExists()
        }
    }

    @Test fun `settings are saved and change the alarm`() {
        shadowOf(AppWidgetManager.getInstance(app.activity)).createWidget(SystemStatsWidget::class.java, R.layout.widget_system_stats)
        app.onNodeWithText("Not now").performClick()
        app.onNodeWithContentDescription("Settings").performClick()
        tap("60 s")
        app.onNodeWithText("60 s").assertIsSelected()
        assertEquals(60, Settings(app.activity).refreshSeconds)
        val alarms = shadowOf(app.activity.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertEquals(1, alarms.size)
        assertTrue(alarms[0].triggerAtTime - android.os.SystemClock.elapsedRealtime() in 55_000..60_000)

        tap("Dark")
        app.waitForIdle()
        val night = app.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        assertEquals(Configuration.UI_MODE_NIGHT_YES, night)
        // The screen stays open while the colors change.
        app.onNodeWithText("Dark").assertIsSelected()
        tap("If updates stop")
        app.onNodeWithText("Choose Unrestricted.").assertExists()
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

    @Test fun `draws every screen in light`() = drawScreens("light")

    @Config(qualifiers = "+night")
    @Test fun `draws every screen in dark`() = drawScreens("dark")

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
        draw("$name-0-welcome") { WelcomeScreen({}, {}) }
        draw("$name-1-dashboard") { DashboardScreen(usual, false, {}, {}, {}, {}) }
        draw("$name-2-problems") { DashboardScreen(high, true, {}, {}, {}, {}) }
        draw("$name-3-nothing") { DashboardScreen(nothing, false, {}, {}, {}, {}) }
        for (stat in Stat.values()) draw("$name-4-${stat.name}") { DetailScreen(stat, if (stat == Stat.CPU) high else usual) {} }
        draw("$name-5-add") { AddScreen({}, {}, {}, {}) }
        draw("$name-6-settings") { SettingsScreen(AppTheme.SYSTEM, 5, WidgetStyle.DOT_MATRIX, {}, {}, {}, {}, {}) }
        draw("$name-7-help") { HelpScreen("samsung", {}, {}) }
    }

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
