package io.github.n1th1n19.rtmon

import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Seconds between widget updates. */
    var refreshSeconds: Int
        get() = prefs.getInt(KEY_REFRESH, REFRESH_CHOICES[0]).takeIf { it in REFRESH_CHOICES } ?: REFRESH_CHOICES[0]
        set(value) = prefs.edit().putInt(KEY_REFRESH, value).apply()

    /** True once the first-run screen has been dismissed. */
    var welcomed: Boolean
        get() = prefs.getBoolean(KEY_WELCOMED, false)
        set(value) = prefs.edit().putBoolean(KEY_WELCOMED, value).apply()

    companion object {
        /** Android delays alarms set closer than 5 seconds ahead, so that is the fastest rate. */
        val REFRESH_CHOICES = listOf(5, 15, 60)

        private const val KEY_REFRESH = "refresh_seconds"
        private const val KEY_WELCOMED = "welcomed"
    }
}

/** This context in dark colors, for RTMON's own screens. Widgets follow the phone. */
fun Context.dark(): Context = ContextThemeWrapper(this, R.style.AppTheme).apply {
    applyOverrideConfiguration(Configuration().apply { uiMode = Configuration.UI_MODE_NIGHT_YES })
}
