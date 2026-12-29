package io.github.n1th1n19.rtmon

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.ChecksSdkIntAtLeast

/** Keeps every RTMON widget up to date with a chain of one-shot alarms. */
class SystemStatsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, options: Bundle
    ) = refresh(context)

    override fun onDeleted(context: Context, ids: IntArray) = StyleStore(context).forget(ids)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TICK -> refresh(context)
            ACTION_PLACED -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                val style = WidgetStyle.values().find { it.name == intent.getStringExtra(EXTRA_STYLE) }
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID && style != null) StyleStore(context).set(id, style)
                refresh(context)
            }
            else -> PlayerKey.values().find { it.action == intent.action }?.let {
                Player.press(context, it)
                refreshPlayers(context)
            }
        }
    }

    companion object {
        const val ACTION_TICK = "io.github.n1th1n19.rtmon.TICK"
        const val ACTION_PLACED = "io.github.n1th1n19.rtmon.PLACED"
        const val EXTRA_STYLE = "style"

        /** Asks the launcher to place [offer]. False when the launcher can't. */
        fun place(context: Context, offer: Offer): Boolean {
            if (!canPlace(context)) return false
            val provider = when (offer) {
                is Offer.Main -> SystemStatsWidget::class.java
                is Offer.Circle -> CircleWidget::class.java.also { CircleStore(context).next = offer.look }
                is Offer.Extra -> offer.panel.shape.provider.also { PanelStore(context).setNext(offer.panel) }
            }
            // The launcher tells which widget it placed. It adds the id, so the message must be changeable.
            val placed = if (offer !is Offer.Main) null else PendingIntent.getBroadcast(
                context, offer.style.ordinal,
                Intent(context, SystemStatsWidget::class.java).setAction(ACTION_PLACED).putExtra(EXTRA_STYLE, offer.style.name),
                PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            )
            return AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, provider), null, placed)
        }

        @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.O)
        fun canPlace(context: Context) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

        /** Redraws all widgets and restarts the alarm chain. Safe to call at any time. */
        fun refresh(context: Context) {
            // With the last widget gone, nothing sets the next alarm and the chain ends.
            if (!anyWidget(context)) return

            // Arm first, so a failed draw can't end the chain. It also runs while the
            // screen is off, but these alarms never wake the phone.
            scheduleNext(context)
            if (!context.getSystemService(PowerManager::class.java).isInteractive) return

            val sampler = StatsSampler(context)
            val history = sampler.sample()
            val renderer = WidgetRenderer(context)
            val manager = AppWidgetManager.getInstance(context)
            val styles = StyleStore(context)
            // Widgets that look the same share one set of images.
            ids(context, SystemStatsWidget::class.java)
                .groupBy { styles.styleOf(it) to sizes(manager.getAppWidgetOptions(it), DEFAULT_DP) }
                .forEach { (look, group) ->
                    val (style, sizes) = look
                    val description = describe(context, history)
                    manager.updateAppWidget(group.toIntArray(), views(context, R.layout.widget_system_stats, sizes, description) { width, height, maxPixels ->
                        setInt(android.R.id.background, "setBackgroundResource", style.background)
                        renderer.render(style, width, height, history, maxPixels)
                    })
                }
            val circles = CircleStore(context)
            ids(context, CircleWidget::class.java)
                .groupBy { circles.lookOf(it) to sizes(manager.getAppWidgetOptions(it), DEFAULT_CIRCLE_DP) }
                .forEach { (key, group) ->
                    val (look, sizes) = key
                    val description = describe(context, history, listOf(look.stat))
                    manager.updateAppWidget(group.toIntArray(), views(context, R.layout.widget_circle, sizes, description) { width, height, maxPixels ->
                        renderer.renderCircle(look, minOf(width, height), history, maxPixels)
                    })
                }
            refreshPanels(context, sampler, history, renderer)
        }

        /** The extra widgets, by what they show and their sizes. */
        private fun refreshPanels(context: Context, sampler: StatsSampler, history: Map<Stat, History>, renderer: WidgetRenderer) {
            val shapes = placed(context, PanelShape.values().filter { !it.isPlayer })
            if (shapes.isNotEmpty()) drawPanels(context, shapes, sampler.readings(history), renderer)
            refreshPlayers(context, renderer)
        }

        /** Only the now-playing widgets, for when the song changes between two ticks. */
        fun refreshPlayers(context: Context, renderer: WidgetRenderer = WidgetRenderer(context)) {
            val shapes = placed(context, PanelShape.values().filter { it.isPlayer })
            if (shapes.isEmpty() || !context.getSystemService(PowerManager::class.java).isInteractive) return
            drawPanels(context, shapes, Readings.of(Player.read(context)), renderer)
        }

        private fun placed(context: Context, shapes: List<PanelShape>) =
            shapes.associateWith { ids(context, it.provider) }.filterValues { it.isNotEmpty() }

        private fun drawPanels(context: Context, shapes: Map<PanelShape, IntArray>, readings: Readings, renderer: WidgetRenderer) {
            val manager = AppWidgetManager.getInstance(context)
            val store = PanelStore(context)
            shapes.forEach { (shape, ids) ->
                ids.groupBy { store.panelOf(it, shape) to sizes(manager.getAppWidgetOptions(it), shape.width, shape.height) }
                    .forEach { (key, group) ->
                        val (panel, sizes) = key
                        val description = describePanel(context, panel, readings)
                        manager.updateAppWidget(group.toIntArray(), views(context, panel.layout, sizes, description, if (shape.isPlayer) openPlayer(context, panel, readings.song) else openApp(context)) { width, height, maxPixels ->
                            setInt(android.R.id.background, "setBackgroundResource", panel.background)
                            if (shape.isPlayer) setPlayerKeys(context, this, readings.song)
                            renderer.renderPanel(panel, width, height, readings, maxPixels)
                        })
                    }
            }
        }

        private fun setPlayerKeys(context: Context, views: RemoteViews, song: Song) = PlayerKey.values().forEach { key ->
            val label = when (key) {
                PlayerKey.PREVIOUS -> R.string.player_previous
                PlayerKey.NEXT -> R.string.player_next
                PlayerKey.PLAY -> if (song.playing) R.string.player_pause else R.string.player_play
            }
            // Android skips a button that the layout doesn't have.
            views.setContentDescription(key.view, context.getString(label))
            views.setOnClickPendingIntent(key.view, PendingIntent.getBroadcast(
                context, 0, Intent(context, SystemStatsWidget::class.java).setAction(key.action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ))
        }

        /** The app that plays, or this widget's page in RTMON, which explains how to allow access. */
        private fun openPlayer(context: Context, panel: Panel, song: Song): PendingIntent =
            Player.controller(context)?.takeIf { song.allowed }?.sessionActivity ?: openApp(context, panel)

        private fun openApp(context: Context, panel: Panel? = null): PendingIntent = PendingIntent.getActivity(
            context, if (panel == null) 0 else 1 + panel.ordinal,
            Intent(context, WidgetLauncherActivity::class.java).apply {
                if (panel != null) putExtra(WidgetLauncherActivity.EXTRA_WIDGET, Offer.Extra(panel).key)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun anyWidget(context: Context) = KINDS.any { ids(context, it).isNotEmpty() }

        private fun ids(context: Context, provider: Class<*>): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, provider))

        private fun scheduleNext(context: Context) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val clock = ids(context, ClockWidget::class.java).isNotEmpty()
            val at = SystemClock.elapsedRealtime() + Stats.nextRefresh(System.currentTimeMillis(), Settings(context).refreshSeconds * 1000L, clock)
            if (canUseExactAlarms(context)) {
                alarms.setExact(AlarmManager.ELAPSED_REALTIME, at, tick(context))
            } else {
                alarms.set(AlarmManager.ELAPSED_REALTIME, at, tick(context))
            }
        }

        /** Only Android 12 can say no: older versions don't ask and newer ones grant it on install. */
        fun canUseExactAlarms(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

        private fun tick(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, SystemStatsWidget::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        /** The sizes in dp the launcher may show this widget at, portrait first. */
        private fun sizes(options: Bundle, width: Float, height: Float = width): List<Pair<Float, Float>> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                @Suppress("DEPRECATION") // The typed version crashes on some Android 13 builds.
                val exact = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                    .orEmpty().filter { it.width > 0f && it.height > 0f }.distinct().take(MAX_SIZES)
                if (exact.isNotEmpty()) return exact.map { it.width to it.height }
            }
            fun dp(key: String, default: Float) = options.getInt(key).takeIf { it > 0 }?.toFloat() ?: default
            return listOf(
                dp(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width) to dp(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height),
                dp(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width) to dp(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height),
            ).distinct()
        }

        /** One layout per size. [draw] gets a width, a height and a pixel limit, and returns the content. */
        private fun views(
            context: Context, layout: Int, sizes: List<Pair<Float, Float>>, description: String,
            open: PendingIntent = openApp(context), draw: RemoteViews.(Float, Float, Int) -> Bitmap
        ): RemoteViews {
            // Android rejects updates whose images exceed 1.5 screens in total, so stay at one.
            val screen = context.resources.displayMetrics
            val maxPixels = screen.widthPixels * screen.heightPixels / sizes.size
            val views = sizes.map { (width, height) ->
                RemoteViews(context.packageName, layout).apply {
                    setImageViewBitmap(R.id.widget_content, draw(width, height, maxPixels))
                    setContentDescription(R.id.widget_content, description)
                    setOnClickPendingIntent(android.R.id.background, open)
                }
            }
            return when {
                views.size == 1 -> views[0]
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    RemoteViews(sizes.zip(views).associate { (size, view) -> SizeF(size.first, size.second) to view })
                else -> RemoteViews(views[1], views[0]) // landscape, portrait
            }
        }

        /** What a screen reader says, such as "CPU 48 percent, RAM 62 percent, …". */
        fun describe(context: Context, history: Map<Stat, History>, stats: List<Stat> = Stat.values().toList()): String =
            stats.joinToString(", ") { stat ->
                val value = history[stat]?.latest
                val measure = Stats.measure(stat, value)
                val spoken = when {
                    value == null -> context.getString(R.string.spoken_unknown)
                    stat == Stat.NETWORK -> speed(context, value)
                    else -> context.getString(R.string.spoken_percent, measure.number.removeSuffix("%"))
                }
                val name = when (stat) {
                    Stat.CPU -> R.string.label_cpu
                    Stat.RAM -> R.string.label_ram
                    Stat.BATTERY -> R.string.spoken_battery
                    Stat.NETWORK -> R.string.spoken_network
                }
                val warning = if (Stats.needsAttention(stat, value)) " " + context.getString(R.string.spoken_warning) else ""
                "${context.getString(name)} $spoken$warning"
            }

        /** A network speed in words. */
        fun speed(context: Context, value: Float?): String {
            val measure = Stats.measure(Stat.NETWORK, value ?: return context.getString(R.string.spoken_unknown))
            val unit = when (measure.unit) {
                "B/s" -> R.string.spoken_bytes
                "KB/s" -> R.string.spoken_kilobytes
                else -> R.string.spoken_megabytes
            }
            return context.getString(unit, measure.number)
        }

        private val KINDS = listOf(SystemStatsWidget::class.java, CircleWidget::class.java) +
            PanelShape.values().map { it.provider }

        private const val DEFAULT_DP = 220f
        private const val DEFAULT_CIRCLE_DP = 74f
        private const val MAX_SIZES = 4
    }
}
