package io.github.n1th1n19.rtmon

import android.content.Context
import android.content.res.Configuration

/** The colors of RTMON's own screens. Widgets always follow the phone. */
enum class AppTheme { SYSTEM, LIGHT, DARK }

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var theme: AppTheme
        get() = prefs.getString(KEY_THEME, null).let { name -> AppTheme.values().find { it.name == name } } ?: AppTheme.SYSTEM
        set(value) = prefs.edit().putString(KEY_THEME, value.name).apply()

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

        private const val KEY_THEME = "theme"
        private const val KEY_REFRESH = "refresh_seconds"
        private const val KEY_WELCOMED = "welcomed"
    }
}

/** This context in the chosen light or dark theme. For attachBaseContext in RTMON's screens. */
fun Context.themed(): Context {
    val night = when (Settings(this).theme) {
        AppTheme.SYSTEM -> return this
        AppTheme.LIGHT -> Configuration.UI_MODE_NIGHT_NO
        AppTheme.DARK -> Configuration.UI_MODE_NIGHT_YES
    }
    val now = resources.configuration.uiMode
    return createConfigurationContext(Configuration().apply { uiMode = now and Configuration.UI_MODE_NIGHT_MASK.inv() or night })
}
