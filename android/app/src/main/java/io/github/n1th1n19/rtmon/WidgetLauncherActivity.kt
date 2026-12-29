package io.github.n1th1n19.rtmon

import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Where the app is. The names are saved while the app is in the background. */
enum class Screen(val stat: Stat? = null) {
    WELCOME, DASHBOARD, CPU(Stat.CPU), RAM(Stat.RAM), BATTERY(Stat.BATTERY), NETWORK(Stat.NETWORK), ADD, SETTINGS, HELP;

    val parent get() = if (this == HELP) SETTINGS else DASHBOARD
}

/** RTMON's own app. Its name is from when it was only a screen of buttons; renaming it would drop people's app shortcuts. */
class WidgetLauncherActivity : ComponentActivity() {

    /** Whether Android 12 is holding back exact alarms. Checked again on every return to the app. */
    private var slowed by mutableStateOf(false)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.themed())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { RtmonTheme { App() } }
    }

    override fun onResume() {
        super.onResume()
        slowed = !SystemStatsWidget.canUseExactAlarms(this)
        // A force stop or a changed permission cancels the alarms. Opening the app restarts them.
        SystemStatsWidget.refresh(this)
    }

    @Composable
    private fun App() {
        val settings = remember { Settings(this) }
        var screen by rememberSaveable {
            mutableStateOf(if (settings.welcomed || SystemStatsWidget.anyWidget(this)) Screen.DASHBOARD else Screen.WELCOME)
        }
        BackHandler(screen != Screen.DASHBOARD && screen != Screen.WELCOME) { screen = screen.parent }
        when (screen) {
            Screen.WELCOME -> {
                fun leave(to: Screen) {
                    settings.welcomed = true
                    screen = to
                }
                WelcomeScreen(onAdd = { leave(Screen.ADD) }, onSkip = { leave(Screen.DASHBOARD) })
            }
            Screen.ADD -> AddScreen(
                onBack = { screen = Screen.DASHBOARD },
                onMain = ::addMainWidget,
                onCircle = { open(CirclePickerActivity::class.java) },
                onMore = { open(PanelPickerActivity::class.java) },
            )
            Screen.SETTINGS -> {
                var seconds by remember { mutableStateOf(settings.refreshSeconds) }
                SettingsScreen(
                    theme = settings.theme, seconds = seconds, design = StyleStore(this).default,
                    onBack = { screen = Screen.DASHBOARD },
                    onTheme = {
                        settings.theme = it
                        recreate()
                    },
                    onSeconds = {
                        settings.refreshSeconds = it
                        seconds = it
                        SystemStatsWidget.refresh(this)
                    },
                    onDesign = { open(StylePickerActivity::class.java) },
                    onHelp = { screen = Screen.HELP },
                )
            }
            Screen.HELP -> HelpScreen(Build.MANUFACTURER, onBack = { screen = Screen.SETTINGS }, onOpen = ::openAppSettings)
            else -> {
                val readings by liveReadings()
                val stat = screen.stat
                if (stat == null) DashboardScreen(
                    readings, slowed,
                    onStat = { opened -> screen = Screen.values().first { it.stat == opened } },
                    onSettings = { screen = Screen.SETTINGS },
                    onAdd = { screen = Screen.ADD },
                    onAllow = ::openAlarmSettings,
                ) else DetailScreen(stat, readings, onBack = { screen = Screen.DASHBOARD })
            }
        }
    }

    /** Fresh readings while the app is visible. They have their own history, because widgets are updated less often. */
    @Composable
    private fun liveReadings() = LocalLifecycleOwner.current.lifecycle.let { lifecycle ->
        val sampler = remember { StatsSampler.live(applicationContext) }
        produceState(remember { sampler.run { readings(sample()) } }) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    value = withContext(Dispatchers.IO) { sampler.run { readings(sample()) } }
                    delay(StatsSampler.LIVE_MS)
                }
            }
        }
    }

    private fun open(activity: Class<*>) = startActivity(Intent(this, activity))

    private fun addMainWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val asked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(this, SystemStatsWidget::class.java), null, null)
        if (!asked) Toast.makeText(this, R.string.pin_unsupported, Toast.LENGTH_LONG).show()
    }

    private fun openAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            startActivity(Intent(ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        } catch (e: ActivityNotFoundException) {
            openAppSettings()
        }
    }

    private fun openAppSettings() =
        startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
}
