package io.github.n1th1n19.rtmon

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/** The round widget. [SystemStatsWidget] draws it and runs the alarms for every kind. */
class CircleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        SystemStatsWidget.refresh(context)

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, options: Bundle
    ) = SystemStatsWidget.refresh(context)

    override fun onDeleted(context: Context, ids: IntArray) = CircleStore(context).forget(ids)
}
