package io.github.n1th1n19.rtmon

import android.content.Context

/** The sizes the extra widgets come in. The launcher lists one entry for each. Sizes in dp are for previews. */
enum class PanelShape(val provider: Class<out PanelWidget>, val width: Float, val height: Float) {
    SMALL(SmallWidget::class.java, 157f, 72f),
    STRIP(StripWidget::class.java, 330f, 76f),
    SQUARE(SquareWidget::class.java, 157f, 157f),
    CLOCK(ClockWidget::class.java, 330f, 170f),
    PLAYER_SMALL(PlayerSmallWidget::class.java, 157f, 72f),
    PLAYER_STRIP(PlayerStripWidget::class.java, 330f, 76f),
    PLAYER_SQUARE(PlayerSquareWidget::class.java, 157f, 157f),
    PLAYER_LARGE(PlayerLargeWidget::class.java, 330f, 170f);

    /** Whether it shows what is playing instead of how the phone is doing. */
    val isPlayer get() = this in listOf(PLAYER_SMALL, PLAYER_STRIP, PLAYER_SQUARE, PLAYER_LARGE)

    /** What this widget shows before anything is chosen, and the only choice for the clock. */
    val panels: List<Panel> get() = Panel.values().filter { it.shape == this }
}

/**
 * What an extra widget can show. Names are saved on the phone, so never rename one.
 * A [background] of 0 means the drawing brings its own rounded shape.
 */
enum class Panel(
    val shape: PanelShape,
    val title: Int,
    val stat: Stat? = null,
    val background: Int = R.drawable.widget_background,
    val backgroundColor: Int = R.color.widget_background,
    val layout: Int = R.layout.widget_system_stats,
) {
    BATTERY(PanelShape.SMALL, R.string.panel_battery),
    STORAGE(PanelShape.SMALL, R.string.panel_storage),
    UPTIME(PanelShape.SMALL, R.string.panel_uptime),
    PILL_CPU(PanelShape.SMALL, R.string.panel_pill_cpu, Stat.CPU, background = 0),
    PILL_RAM(PanelShape.SMALL, R.string.panel_pill_ram, Stat.RAM, background = 0),
    PILL_BATTERY(PanelShape.SMALL, R.string.panel_pill_battery, Stat.BATTERY, background = 0),
    PILL_NETWORK(PanelShape.SMALL, R.string.panel_pill_network, Stat.NETWORK, background = 0),
    NETWORK(PanelShape.STRIP, R.string.panel_network),
    CIRCLE_ROW(PanelShape.STRIP, R.string.panel_circle_row, background = 0),
    HEATMAP_CPU(PanelShape.STRIP, R.string.panel_heatmap_cpu, Stat.CPU),
    HEATMAP_NETWORK(PanelShape.STRIP, R.string.panel_heatmap_network, Stat.NETWORK),
    ODOMETER(
        PanelShape.STRIP, R.string.panel_odometer,
        background = R.drawable.widget_background_race, backgroundColor = R.color.race_background
    ),
    CHARGE_BAR(
        PanelShape.STRIP, R.string.panel_charge,
        background = R.drawable.widget_background_cluster, backgroundColor = R.color.cluster_background
    ),
    TRIPLE_RINGS(PanelShape.SQUARE, R.string.panel_triple),
    CORES(PanelShape.SQUARE, R.string.panel_cores),
    CLOCK(PanelShape.CLOCK, R.string.panel_clock),
    PLAYER_PILL(PanelShape.PLAYER_SMALL, R.string.player_pill, background = 0, layout = R.layout.widget_player_pill),
    PLAYER_BAR(PanelShape.PLAYER_STRIP, R.string.player_bar, layout = R.layout.widget_player_bar),
    PLAYER_DOTS(PanelShape.PLAYER_STRIP, R.string.player_dots, layout = R.layout.widget_player_bar),
    PLAYER_COVER(PanelShape.PLAYER_SQUARE, R.string.player_cover, layout = R.layout.widget_player_row),
    PLAYER_RECORD(PanelShape.PLAYER_SQUARE, R.string.player_record, layout = R.layout.widget_player_row),
    PLAYER_WHEEL(PanelShape.PLAYER_SQUARE, R.string.player_wheel, layout = R.layout.widget_player_wheel),
    PLAYER_CARD(PanelShape.PLAYER_LARGE, R.string.player_card, layout = R.layout.widget_player_row),
    PLAYER_CASSETTE(PanelShape.PLAYER_LARGE, R.string.player_cassette, layout = R.layout.widget_player_row),
}

/** Remembers what each extra widget shows. */
class PanelStore(context: Context) {
    private val prefs = context.getSharedPreferences("panels", Context.MODE_PRIVATE)

    /** The last choice for this size. New widgets start with it. */
    fun next(shape: PanelShape): Panel = read(shape.name, shape) ?: shape.panels.first()

    fun setNext(panel: Panel) = write(panel.shape.name, panel)

    /** A new widget keeps what it starts with, whatever is chosen for others later. */
    fun panelOf(widgetId: Int, shape: PanelShape): Panel =
        read(widgetId.toString(), shape) ?: next(shape).also { write(widgetId.toString(), it) }

    fun set(widgetId: Int, panel: Panel) = write(widgetId.toString(), panel)

    fun forget(widgetIds: IntArray) = prefs.edit().apply { widgetIds.forEach { remove(it.toString()) } }.apply()

    private fun write(key: String, panel: Panel) = prefs.edit().putString(key, panel.name).apply()

    private fun read(key: String, shape: PanelShape): Panel? =
        prefs.getString(key, null)?.let { name -> shape.panels.find { it.name == name } }
}
