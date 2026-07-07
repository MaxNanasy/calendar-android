package io.github.maxnanasy.calendar

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.graphics.Color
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
internal const val HEART_CHAKRA_GREEN = "#5BBD7F"

class CalendarWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val moonPhaseRepository = MoonPhaseRepository(context.resources)
        appWidgetIds.forEach { appWidgetId ->
            updateCalendarWidget(context, appWidgetManager, appWidgetId, moonPhaseRepository)
        }
    }
}

private fun updateCalendarWidget(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    moonPhaseRepository: MoonPhaseRepository,
) {
    appWidgetManager.updateAppWidget(
        appWidgetId,
        createCalendarWidgetViews(context, moonPhaseRepository = moonPhaseRepository),
    )
}

internal fun createCalendarWidgetViews(
    context: Context,
    clock: Clock = Clock.systemDefaultZone(),
    locale: Locale = Locale.getDefault(),
    moonPhaseRepository: MoonPhaseRepository = MoonPhaseRepository(context.resources),
): RemoteViews {
    val today = LocalDate.now(clock)
    val month = YearMonth.from(today)
    val moonEventDays = moonPhaseRepository.majorMoonEventDaysInNewYork(month)

    return RemoteViews(context.packageName, R.layout.calendar_widget).apply {
        setTextViewText(R.id.widget_title, widgetTitleText(locale, month, moonEventDays))
        removeAllViews(R.id.calendar_weekday_grid)
        removeAllViews(R.id.calendar_day_grid)
        addWeekdayHeaders(context, locale)
        addMonthDays(context, locale, month, today, moonEventDays.days)
    }
}

private fun widgetTitleText(
    locale: Locale,
    month: YearMonth,
    moonEventDays: MajorMoonEventDays,
): String {
    val processingElapsed = moonEventDays.moonPhaseDataProcessingElapsed

    return listOf(
        monthTitleFormatter(locale).format(month),
        "CSV file content loaded in ${processingElapsed.fileContentLoading.formatElapsedTime()}",
        "CSV columns parsed in ${processingElapsed.columnParsing.formatElapsedTime()}",
        "CSV moon phases validated in ${processingElapsed.moonPhaseValidation.formatElapsedTime()}",
        "CSV instants parsed in ${processingElapsed.instantParsing.formatElapsedTime()}",
        "CSV sources validated in ${processingElapsed.sourceValidation.formatElapsedTime()}",
        "CSV chronology validated in ${processingElapsed.chronologicalValidation.formatElapsedTime()}",
        "CSV total processing took ${processingElapsed.totalProcessing.formatElapsedTime()}",
    ).joinToString(separator = "\n")
}

private fun ElapsedTime.formatElapsedTime(): String =
    String.format(Locale.US, "%.2f ms", milliseconds)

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
    today: LocalDate,
    moonEventDays: Set<LocalDate>,
) {
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
    val firstOfMonth = month.atDay(1)
    val leadingEmptyCells = daysFromWeekStart(firstOfMonth.dayOfWeek, firstDayOfWeek)
    val totalDayCells = CALENDAR_ROWS * DAYS_PER_WEEK
    val moonEventBackgroundColor = Color.parseColor(HEART_CHAKRA_GREEN)

    repeat(totalDayCells) { cellIndex ->
        val dayOfMonth = cellIndex - leadingEmptyCells + 1
        val isMonthDay = dayOfMonth in 1..month.lengthOfMonth()
        val date = if (isMonthDay) firstOfMonth.plusDays((dayOfMonth - 1).toLong()) else null
        val isMoonEventDay = date != null && date in moonEventDays
        val isToday = date == today
        val day = RemoteViews(context.packageName, R.layout.calendar_day_cell).apply {
            setTextViewText(
                R.id.calendar_day_text,
                if (isMonthDay) dayOfMonth.toString() else "",
            )
            when {
                isMoonEventDay && isToday -> {
                    setInt(
                        R.id.calendar_day_text,
                        "setBackgroundResource",
                        R.drawable.calendar_today_moon_event_background,
                    )
                }
                isMoonEventDay -> {
                    setInt(
                        R.id.calendar_day_text,
                        "setBackgroundColor",
                        moonEventBackgroundColor,
                    )
                }
                isToday -> {
                    setInt(
                        R.id.calendar_day_text,
                        "setBackgroundResource",
                        R.drawable.calendar_today_background,
                    )
                }
            }
        }

        addView(R.id.calendar_day_grid, day)
    }
}

private fun daysFromWeekStart(dayOfWeek: DayOfWeek, firstDayOfWeek: DayOfWeek): Int {
    val days = dayOfWeek.value - firstDayOfWeek.value

    return if (days >= 0) days else days + DAYS_PER_WEEK
}
