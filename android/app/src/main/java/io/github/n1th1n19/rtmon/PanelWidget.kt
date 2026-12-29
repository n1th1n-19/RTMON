package io.github.n1th1n19.rtmon

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/** The extra widgets. [SystemStatsWidget] draws them and runs the alarms for every kind. */
abstract class PanelWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        SystemStatsWidget.refresh(context)

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, options: Bundle
    ) = SystemStatsWidget.refresh(context)

    override fun onDeleted(context: Context, ids: IntArray) = PanelStore(context).forget(ids)
}

// Each size is its own class, because Android gives a widget class one starting size.
class SmallWidget : PanelWidget()
class StripWidget : PanelWidget()
class SquareWidget : PanelWidget()
class ClockWidget : PanelWidget()
class PlayerSmallWidget : PanelWidget()
class PlayerStripWidget : PanelWidget()
class PlayerSquareWidget : PanelWidget()
class PlayerLargeWidget : PanelWidget()
