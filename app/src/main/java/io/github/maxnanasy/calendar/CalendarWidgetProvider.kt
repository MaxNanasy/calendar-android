package io.github.maxnanasy.calendar

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

class CalendarWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateCalendarWidget(context, appWidgetManager, appWidgetId)
        }
    }
}

private fun updateCalendarWidget(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
) {
    val views = RemoteViews(context.packageName, R.layout.calendar_widget).apply {
        setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
    }

    appWidgetManager.updateAppWidget(appWidgetId, views)
}
