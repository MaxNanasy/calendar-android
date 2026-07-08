package io.github.maxnanasy.calendar

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

private const val DAYS_PER_WEEK = 7
private const val CALENDAR_ROWS = 6
private const val REFRESH_WIDGETS_ACTION = "io.github.maxnanasy.calendar.action.REFRESH_WIDGETS"
private const val REFRESH_WIDGETS_REQUEST_CODE = 0
private val DAILY_REFRESH_WINDOW: Duration = Duration.ofMinutes(30)

class CalendarWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        when (intent.action) {
            REFRESH_WIDGETS_ACTION,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                updateAllCalendarWidgets(context)
                scheduleNextCalendarWidgetRefresh(context)
            }
        }
    }

    override fun onEnabled(context: Context) {
        scheduleNextCalendarWidgetRefresh(context)
    }

    override fun onDisabled(context: Context) {
        cancelNextCalendarWidgetRefresh(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        updateCalendarWidgets(context, appWidgetManager, appWidgetIds)
        scheduleNextCalendarWidgetRefresh(context)
    }
}

private fun updateAllCalendarWidgets(context: Context) {
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val appWidgetIds = appWidgetManager.getAppWidgetIds(calendarWidgetComponentName(context))

    updateCalendarWidgets(context, appWidgetManager, appWidgetIds)
}

private fun updateCalendarWidgets(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
) {
    val moonPhaseRepository = MoonPhaseRepository(context.resources)
    appWidgetIds.forEach { appWidgetId ->
        updateCalendarWidget(context, appWidgetManager, appWidgetId, moonPhaseRepository)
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

private fun scheduleNextCalendarWidgetRefresh(
    context: Context,
    clock: Clock = Clock.systemDefaultZone(),
) {
    val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
    val pendingIntent = refreshWidgetsPendingIntent(context)

    if (!hasActiveCalendarWidgets(context)) {
        alarmManager.cancel(pendingIntent)
        return
    }

    alarmManager.setWindow(
        AlarmManager.RTC,
        nextCalendarWidgetRefreshMillis(clock),
        DAILY_REFRESH_WINDOW.toMillis(),
        pendingIntent,
    )
}

private fun cancelNextCalendarWidgetRefresh(context: Context) {
    context.getSystemService(AlarmManager::class.java)
        ?.cancel(refreshWidgetsPendingIntent(context))
}

private fun hasActiveCalendarWidgets(context: Context): Boolean =
    AppWidgetManager.getInstance(context)
        .getAppWidgetIds(calendarWidgetComponentName(context))
        .isNotEmpty()

private fun calendarWidgetComponentName(context: Context) =
    ComponentName(context, CalendarWidgetProvider::class.java)

private fun nextCalendarWidgetRefreshMillis(clock: Clock): Long {
    val now = ZonedDateTime.now(clock)
    val nextRefresh = now.toLocalDate()
        .plusDays(1)
        .atStartOfDay(now.zone)

    return nextRefresh.toInstant().toEpochMilli()
}

private fun refreshWidgetsPendingIntent(context: Context): PendingIntent =
    PendingIntent.getBroadcast(
        context,
        REFRESH_WIDGETS_REQUEST_CODE,
        Intent(context, CalendarWidgetProvider::class.java).setAction(REFRESH_WIDGETS_ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

internal fun createCalendarWidgetViews(
    context: Context,
    clock: Clock = Clock.systemDefaultZone(),
    locale: Locale = Locale.getDefault(),
    moonPhaseRepository: MoonPhaseRepository = MoonPhaseRepository(context.resources),
): RemoteViews {
    val today = LocalDate.now(clock)
    val month = YearMonth.from(today)

    return RemoteViews(context.packageName, R.layout.calendar_widget).apply {
        setTextViewText(R.id.widget_title, monthTitleFormatter(locale).format(month))
        removeAllViews(R.id.calendar_weekday_grid)
        removeAllViews(R.id.calendar_day_grid)
        addWeekdayHeaders(context, locale)
        addMonthDays(context, locale, month, today, moonPhaseRepository)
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
    today: LocalDate,
    moonPhaseRepository: MoonPhaseRepository,
) {
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
    val firstOfMonth = month.atDay(1)
    val leadingEmptyCells = daysFromWeekStart(firstOfMonth.dayOfWeek, firstDayOfWeek)
    val totalDayCells = CALENDAR_ROWS * DAYS_PER_WEEK
    val moonEventDays = moonPhaseRepository.majorMoonEventDaysInNewYork(month)

    repeat(totalDayCells) { cellIndex ->
        val dayOfMonth = cellIndex - leadingEmptyCells + 1
        val isMonthDay = dayOfMonth in 1..month.lengthOfMonth()
        val date = if (isMonthDay) firstOfMonth.plusDays((dayOfMonth - 1).toLong()) else null
        val day = RemoteViews(context.packageName, R.layout.calendar_day_cell).apply {
            setTextViewText(
                R.id.calendar_day_text,
                if (isMonthDay) dayOfMonth.toString() else "",
            )
            if (date != null && date in moonEventDays) {
                setViewVisibility(R.id.calendar_moon_event_background, View.VISIBLE)
            }
            if (date == today) {
                setViewVisibility(R.id.calendar_today_outline, View.VISIBLE)
            }
        }

        addView(R.id.calendar_day_grid, day)
    }
}

private fun daysFromWeekStart(dayOfWeek: DayOfWeek, firstDayOfWeek: DayOfWeek): Int {
    val days = dayOfWeek.value - firstDayOfWeek.value

    return if (days >= 0) days else days + DAYS_PER_WEEK
}
