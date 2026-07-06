package io.github.maxnanasy.calendar

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private const val DAYS_PER_WEEK = 7
private const val CALENDAR_ROWS = 6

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
    appWidgetManager.updateAppWidget(appWidgetId, createCalendarWidgetViews(context))
}

internal fun createCalendarWidgetViews(
    context: Context,
    clock: Clock = Clock.systemDefaultZone(),
    locale: Locale = Locale.getDefault(),
): RemoteViews {
    val month = YearMonth.from(LocalDate.now(clock))

    return RemoteViews(context.packageName, R.layout.calendar_widget).apply {
        setTextViewText(R.id.widget_title, monthTitleFormatter(locale).format(month))
        removeAllViews(R.id.calendar_weekday_grid)
        removeAllViews(R.id.calendar_day_grid)
        addWeekdayHeaders(context, locale)
        addMonthDays(context, locale, month)
    }
}

private fun monthTitleFormatter(locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern("LLLL yyyy", locale)

private fun RemoteViews.addWeekdayHeaders(context: Context, locale: Locale) {
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek

    repeat(DAYS_PER_WEEK) { dayOffset ->
        val dayOfWeek = firstDayOfWeek.plus(dayOffset.toLong())
        val header = RemoteViews(context.packageName, R.layout.calendar_weekday_cell).apply {
            setTextViewText(
                R.id.calendar_weekday_text,
                dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
            )
        }

        addView(R.id.calendar_weekday_grid, header)
    }
}

private fun RemoteViews.addMonthDays(
    context: Context,
    locale: Locale,
    month: YearMonth,
) {
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
    val firstOfMonth = month.atDay(1)
    val leadingEmptyCells = daysFromWeekStart(firstOfMonth.dayOfWeek, firstDayOfWeek)
    val totalDayCells = CALENDAR_ROWS * DAYS_PER_WEEK

    repeat(totalDayCells) { cellIndex ->
        val dayOfMonth = cellIndex - leadingEmptyCells + 1
        val day = RemoteViews(context.packageName, R.layout.calendar_day_cell).apply {
            setTextViewText(
                R.id.calendar_day_text,
                if (dayOfMonth in 1..month.lengthOfMonth()) dayOfMonth.toString() else "",
            )
        }

        addView(R.id.calendar_day_grid, day)
    }
}

private fun daysFromWeekStart(dayOfWeek: DayOfWeek, firstDayOfWeek: DayOfWeek): Int {
    val days = dayOfWeek.value - firstDayOfWeek.value

    return if (days >= 0) days else days + DAYS_PER_WEEK
}
