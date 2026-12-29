package io.github.n1th1n19.rtmon

import android.content.Context

/** The looks a widget can have. Names are saved on the phone, so never rename one. */
enum class WidgetStyle(val title: Int, val background: Int, val backgroundColor: Int) {
    DOT_MATRIX(R.string.style_dot_matrix, R.drawable.widget_background, R.color.widget_background),
    CLUSTER(R.string.style_cluster, R.drawable.widget_background_cluster, R.color.cluster_background),
    RACE(R.string.style_race, R.drawable.widget_background_race, R.color.race_background),
    RINGS(R.string.style_rings, R.drawable.widget_background, R.color.widget_background),
    MATERIAL_YOU(R.string.style_material, R.drawable.widget_background_material, R.color.material_background),
    BARS(R.string.style_bars, R.drawable.widget_background, R.color.widget_background),
    TERMINAL(R.string.style_terminal, R.drawable.widget_background_terminal, R.color.terminal_background),
    GLASS(R.string.style_glass, R.drawable.widget_background_glass, R.color.glass_background),
    FOCUS(R.string.style_focus, R.drawable.widget_background, R.color.widget_background),
    CLASSIC(R.string.style_classic, R.drawable.widget_background, R.color.widget_background);

    fun design(kit: DrawKit): Design = when (this) {
        DOT_MATRIX -> DotMatrixDesign(kit)
        CLUSTER -> ClusterDesign(kit)
        RACE -> RaceDesign(kit)
        RINGS -> RingsDesign(kit)
        MATERIAL_YOU -> MaterialDesign(kit)
        BARS -> BarsDesign(kit)
        TERMINAL -> TerminalDesign(kit)
        GLASS -> GlassDesign(kit)
        FOCUS -> FocusDesign(kit)
        CLASSIC -> ClassicDesign(kit)
    }
}

/** Remembers which style each widget uses. Widgets without a choice follow the default. */
class StyleStore(context: Context) {
    private val prefs = context.getSharedPreferences("styles", Context.MODE_PRIVATE)

    val default: WidgetStyle get() = read(KEY_DEFAULT) ?: WidgetStyle.DOT_MATRIX

    fun styleOf(widgetId: Int): WidgetStyle = read(widgetId.toString()) ?: default

    fun set(widgetId: Int, style: WidgetStyle) = prefs.edit().putString(widgetId.toString(), style.name).apply()

    /** Uses [style] for every widget, including ones added later. */
    fun setForAll(style: WidgetStyle) = prefs.edit().clear().putString(KEY_DEFAULT, style.name).apply()

    fun forget(widgetIds: IntArray) = prefs.edit().apply { widgetIds.forEach { remove(it.toString()) } }.apply()

    private fun read(key: String) =
        prefs.getString(key, null)?.let { name -> WidgetStyle.values().find { it.name == name } }

    private companion object {
        const val KEY_DEFAULT = "default"
    }
}
