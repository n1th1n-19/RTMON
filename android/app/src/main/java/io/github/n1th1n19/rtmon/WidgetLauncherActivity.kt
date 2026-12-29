package io.github.n1th1n19.rtmon

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS
import android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
import android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
import android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the app is. The names are saved while the app is in the background. */
enum class Screen(val stat: Stat? = null, val tab: Tab? = null) {
    WELCOME, WIDGETS(tab = Tab.WIDGETS), READINGS(tab = Tab.READINGS), SETTINGS(tab = Tab.SETTINGS),
    WIDGET, CPU(Stat.CPU), RAM(Stat.RAM), BATTERY(Stat.BATTERY), NETWORK(Stat.NETWORK), HELP;

    /** Where Back goes, or null to leave the app. */
    val parent get() = when {
        this == WELCOME || this == WIDGETS -> null
        stat != null -> READINGS
        this == HELP -> SETTINGS
        else -> WIDGETS
    }
}

/** RTMON's own app. Its name is from when it was only a screen of buttons; renaming it would drop people's app shortcuts. */
class WidgetLauncherActivity : ComponentActivity() {

    /** Whether Android 12 is holding back exact alarms. Checked again on every return to the app. */
    private var slowed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarStyle.dark(Color.TRANSPARENT).let { enableEdgeToEdge(it, it) }
        setContent { RtmonTheme { App() } }
    }

    override fun onResume() {
        super.onResume()
        Player.reconnect(this)
        slowed = !SystemStatsWidget.canUseExactAlarms(this)
        // A force stop or a changed permission cancels the alarms. Opening the app restarts them.
        SystemStatsWidget.refresh(this)
    }

    @Composable
    private fun App() {
        val settings = remember { Settings(this) }
        // A tap on a now-playing widget can ask for its page.
        val asked = Offer.find(intent.getStringExtra(EXTRA_WIDGET))
        var screen by rememberSaveable {
            mutableStateOf(if (asked != null) Screen.WIDGET else if (settings.welcomed || SystemStatsWidget.anyWidget(this)) Screen.WIDGETS else Screen.WELCOME)
        }
        var group by rememberSaveable { mutableStateOf(Group.ALL) }
        var opened by rememberSaveable { mutableStateOf(asked?.key) }
        var stat by rememberSaveable { mutableStateOf<Stat?>(null) }
        val grid = rememberLazyStaggeredGridState()
        val scope = rememberCoroutineScope()
        val onTab = { tab: Tab -> screen = Screen.values().first { it.tab == tab } }
        BackHandler(screen.parent != null) { screen = screen.parent ?: screen }
        when (screen) {
            Screen.WELCOME -> WelcomeScreen {
                settings.welcomed = true
                screen = Screen.WIDGETS
            }
            Screen.SETTINGS -> {
                var seconds by remember { mutableStateOf(settings.refreshSeconds) }
                SettingsScreen(
                    seconds, StyleStore(this).default, packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(),
                    onSeconds = {
                        settings.refreshSeconds = it
                        seconds = it
                        SystemStatsWidget.refresh(this)
                    },
                    onDesign = { startActivity(Intent(this, StylePickerActivity::class.java)) },
                    onHelp = { screen = Screen.HELP },
                    onTab = onTab,
                )
            }
            Screen.HELP -> HelpScreen(Build.MANUFACTURER, onBack = { screen = Screen.SETTINGS }, onOpen = ::openAppSettings)
            else -> {
                val readings = liveReadings()
                val found = Offer.find(opened)
                val shown = screen.stat
                when {
                    shown != null -> DetailScreen(shown, readings.value, onBack = { screen = Screen.READINGS })
                    screen == Screen.READINGS -> ReadingsScreen(
                        readings.value, slowed,
                        onStat = { chosen -> screen = Screen.values().first { it.stat == chosen } },
                        onAllow = ::openAlarmSettings, onTab = onTab,
                    )
                    screen == Screen.WIDGET && found != null -> {
                        val offer = if (found is Offer.Circle) Offer.Circle(CircleLook(found.look.style, stat ?: found.look.stat)) else found
                        WidgetScreen(
                            offer, { readings.value }, SystemStatsWidget.canPlace(this), phoneIsLight(),
                            onStat = { stat = it }, onAdd = { add(offer) }, onBack = { screen = Screen.WIDGETS },
                            onAccess = ::openAccessSettings, onAppInfo = ::openAppSettings,
                        )
                    }
                    else -> WidgetsScreen(
                        { readings.value }, group, grid,
                        onGroup = {
                            group = it
                            scope.launch { grid.scrollToItem(0) }
                        },
                        onOffer = {
                            opened = it.key
                            stat = null
                            screen = Screen.WIDGET
                        },
                        onTab = onTab,
                    )
                }
            }
        }
    }

    /** Fresh readings while the app is visible. They have their own history, because widgets are updated less often. */
    @Composable
    private fun liveReadings() = LocalLifecycleOwner.current.lifecycle.let { lifecycle ->
        val sampler = remember { StatsSampler.live(applicationContext) }
        produceState(remember { sampler.run { readings(sample()) }.copy(song = Player.read(applicationContext)) }) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    value = withContext(Dispatchers.IO) { sampler.run { readings(sample()) }.copy(song = Player.read(applicationContext)) }
                    delay(StatsSampler.LIVE_MS)
                }
            }
        }
    }

    private fun add(offer: Offer) {
        if (!SystemStatsWidget.place(this, offer)) Toast.makeText(this, R.string.add_by_hand, Toast.LENGTH_LONG).show()
    }

    /** Widgets follow the phone, so on a light phone they look different from this app. */
    private fun phoneIsLight() =
        applicationContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES

    private fun openAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            startActivity(Intent(ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        } catch (e: ActivityNotFoundException) {
            openAppSettings()
        }
    }

    private fun openAccessSettings() {
        val one = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null else Intent(ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, Player.listener(this).flattenToString())
        // Not every phone has the page for one app, so fall back to the list.
        for (page in listOfNotNull(one, Intent(ACTION_NOTIFICATION_LISTENER_SETTINGS))) {
            try {
                return startActivity(page)
            } catch (e: ActivityNotFoundException) {
                continue
            }
        }
        openAppSettings()
    }

    private fun openAppSettings() =
        startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

    companion object {
        /** The [Offer.key] of the widget to open. */
        const val EXTRA_WIDGET = "widget"
    }
}
