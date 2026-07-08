package io.github.maxnanasy.calendar

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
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
private const val SHOW_PREVIOUS_MONTH_ACTION = "io.github.maxnanasy.calendar.action.SHOW_PREVIOUS_MONTH"
private const val SHOW_CURRENT_MONTH_ACTION = "io.github.maxnanasy.calendar.action.SHOW_CURRENT_MONTH"
private const val SHOW_NEXT_MONTH_ACTION = "io.github.maxnanasy.calendar.action.SHOW_NEXT_MONTH"
private const val REFRESH_WIDGETS_REQUEST_CODE = 0
private const val WIDGET_MONTH_ACTION_REQUEST_CODE_FACTOR = 4
private const val PREVIOUS_MONTH_REQUEST_CODE_OFFSET = 1
private const val CURRENT_MONTH_REQUEST_CODE_OFFSET = 2
private const val NEXT_MONTH_REQUEST_CODE_OFFSET = 3
private const val CALENDAR_WIDGET_MONTH_PREFERENCES = "calendar_widget_month_state"
private const val DISPLAYED_MONTH_KEY_PREFIX = "displayed_month_"
private const val LAST_OBSERVED_CURRENT_MONTH_KEY_PREFIX = "last_observed_current_month_"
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
            SHOW_PREVIOUS_MONTH_ACTION -> {
                updateSelectedCalendarWidget(context, intent, CalendarWidgetMonthUpdate.PREVIOUS_MONTH)
                scheduleNextCalendarWidgetRefresh(context)
            }
            SHOW_CURRENT_MONTH_ACTION -> {
                updateSelectedCalendarWidget(context, intent, CalendarWidgetMonthUpdate.CURRENT_MONTH)
                scheduleNextCalendarWidgetRefresh(context)
            }
            SHOW_NEXT_MONTH_ACTION -> {
                updateSelectedCalendarWidget(context, intent, CalendarWidgetMonthUpdate.NEXT_MONTH)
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

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { appWidgetId ->
            clearCalendarWidgetMonthState(context, appWidgetId)
        }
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

private fun updateSelectedCalendarWidget(
    context: Context,
    intent: Intent,
    monthUpdate: CalendarWidgetMonthUpdate,
) {
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val appWidgetId = intent.getIntExtra(
        AppWidgetManager.EXTRA_APPWIDGET_ID,
        AppWidgetManager.INVALID_APPWIDGET_ID,
    )

    if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
        updateAllCalendarWidgets(context, monthUpdate)
        return
    }

    updateCalendarWidget(
        context = context,
        appWidgetManager = appWidgetManager,
        appWidgetId = appWidgetId,
        moonPhaseRepository = MoonPhaseRepository(context.resources),
        monthUpdate = monthUpdate,
    )
}

private fun updateAllCalendarWidgets(
    context: Context,
    monthUpdate: CalendarWidgetMonthUpdate = CalendarWidgetMonthUpdate.AUTOMATIC_REFRESH,
) {
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val appWidgetIds = appWidgetManager.getAppWidgetIds(calendarWidgetComponentName(context))

    updateCalendarWidgets(context, appWidgetManager, appWidgetIds, monthUpdate)
}

private fun updateCalendarWidgets(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
    monthUpdate: CalendarWidgetMonthUpdate = CalendarWidgetMonthUpdate.AUTOMATIC_REFRESH,
) {
    val moonPhaseRepository = MoonPhaseRepository(context.resources)
    appWidgetIds.forEach { appWidgetId ->
        updateCalendarWidget(context, appWidgetManager, appWidgetId, moonPhaseRepository, monthUpdate)
    }
}

private fun updateCalendarWidget(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetId: Int,
    moonPhaseRepository: MoonPhaseRepository,
    monthUpdate: CalendarWidgetMonthUpdate = CalendarWidgetMonthUpdate.AUTOMATIC_REFRESH,
    clock: Clock = Clock.systemDefaultZone(),
) {
    val today = LocalDate.now(clock)
    val currentMonth = YearMonth.from(today)
    val monthState = readCalendarWidgetMonthState(context, appWidgetId, currentMonth)
        .updatedFor(monthUpdate, currentMonth)

    saveCalendarWidgetMonthState(context, appWidgetId, monthState)
    appWidgetManager.updateAppWidget(
        appWidgetId,
        createCalendarWidgetViews(
            context = context,
            appWidgetId = appWidgetId,
            clock = clock,
            displayedMonth = monthState.displayedMonth,
            moonPhaseRepository = moonPhaseRepository,
        ),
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

private fun calendarWidgetMonthActionPendingIntent(
    context: Context,
    appWidgetId: Int,
    action: CalendarWidgetMonthAction,
): PendingIntent =
    PendingIntent.getBroadcast(
        context,
        calendarWidgetMonthActionRequestCode(appWidgetId, action),
        Intent(context, CalendarWidgetProvider::class.java)
            .setAction(action.intentAction)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

private fun calendarWidgetMonthActionRequestCode(
    appWidgetId: Int,
    action: CalendarWidgetMonthAction,
): Int = appWidgetId * WIDGET_MONTH_ACTION_REQUEST_CODE_FACTOR + action.requestCodeOffset

private fun readCalendarWidgetMonthState(
    context: Context,
    appWidgetId: Int,
    currentMonth: YearMonth,
): CalendarWidgetMonthState {
    val preferences = calendarWidgetMonthPreferences(context)

    return CalendarWidgetMonthState(
        displayedMonth = preferences.getYearMonth(displayedMonthKey(appWidgetId)) ?: currentMonth,
        lastObservedCurrentMonth = preferences.getYearMonth(
            lastObservedCurrentMonthKey(appWidgetId),
        ) ?: currentMonth,
    )
}

private fun saveCalendarWidgetMonthState(
    context: Context,
    appWidgetId: Int,
    monthState: CalendarWidgetMonthState,
) {
    calendarWidgetMonthPreferences(context)
        .edit()
        .putString(displayedMonthKey(appWidgetId), monthState.displayedMonth.toString())
        .putString(
            lastObservedCurrentMonthKey(appWidgetId),
            monthState.lastObservedCurrentMonth.toString(),
        )
        .apply()
}

private fun clearCalendarWidgetMonthState(context: Context, appWidgetId: Int) {
    calendarWidgetMonthPreferences(context)
        .edit()
        .remove(displayedMonthKey(appWidgetId))
        .remove(lastObservedCurrentMonthKey(appWidgetId))
        .apply()
}

private fun calendarWidgetMonthPreferences(context: Context): SharedPreferences =
    context.getSharedPreferences(CALENDAR_WIDGET_MONTH_PREFERENCES, Context.MODE_PRIVATE)

private fun SharedPreferences.getYearMonth(key: String): YearMonth? =
    getString(key, null)?.let { value ->
        runCatching { YearMonth.parse(value) }.getOrNull()
    }

private fun displayedMonthKey(appWidgetId: Int): String = "$DISPLAYED_MONTH_KEY_PREFIX$appWidgetId"

private fun lastObservedCurrentMonthKey(appWidgetId: Int): String =
    "$LAST_OBSERVED_CURRENT_MONTH_KEY_PREFIX$appWidgetId"

internal fun createCalendarWidgetViews(
    context: Context,
    appWidgetId: Int? = null,
    clock: Clock = Clock.systemDefaultZone(),
    displayedMonth: YearMonth = YearMonth.from(LocalDate.now(clock)),
    locale: Locale = Locale.getDefault(),
    moonPhaseRepository: MoonPhaseRepository = MoonPhaseRepository(context.resources),
): RemoteViews {
    val today = LocalDate.now(clock)

    return RemoteViews(context.packageName, R.layout.calendar_widget).apply {
        setTextViewText(R.id.widget_title, monthTitleFormatter(locale).format(displayedMonth))
        appWidgetId?.let { widgetId ->
            addCalendarWidgetControlPendingIntents(context, widgetId)
        }
        removeAllViews(R.id.calendar_weekday_grid)
        removeAllViews(R.id.calendar_day_grid)
        addWeekdayHeaders(context, locale)
        addMonthDays(context, locale, displayedMonth, today, moonPhaseRepository)
    }
}

private fun RemoteViews.addCalendarWidgetControlPendingIntents(context: Context, appWidgetId: Int) {
    setOnClickPendingIntent(
        R.id.widget_previous_month,
        calendarWidgetMonthActionPendingIntent(context, appWidgetId, CalendarWidgetMonthAction.PREVIOUS),
    )
    setOnClickPendingIntent(
        R.id.widget_current_month,
        calendarWidgetMonthActionPendingIntent(context, appWidgetId, CalendarWidgetMonthAction.CURRENT),
    )
    setOnClickPendingIntent(
        R.id.widget_next_month,
        calendarWidgetMonthActionPendingIntent(context, appWidgetId, CalendarWidgetMonthAction.NEXT),
    )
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

internal data class CalendarWidgetMonthState(
    val displayedMonth: YearMonth,
    val lastObservedCurrentMonth: YearMonth,
)

internal fun CalendarWidgetMonthState.updatedFor(
    monthUpdate: CalendarWidgetMonthUpdate,
    currentMonth: YearMonth,
): CalendarWidgetMonthState {
    val updatedDisplayedMonth = when (monthUpdate) {
        CalendarWidgetMonthUpdate.AUTOMATIC_REFRESH ->
            if (displayedMonth == lastObservedCurrentMonth) currentMonth else displayedMonth
        CalendarWidgetMonthUpdate.PREVIOUS_MONTH -> displayedMonth.minusMonths(1)
        CalendarWidgetMonthUpdate.CURRENT_MONTH -> currentMonth
        CalendarWidgetMonthUpdate.NEXT_MONTH -> displayedMonth.plusMonths(1)
    }

    return CalendarWidgetMonthState(
        displayedMonth = updatedDisplayedMonth,
        lastObservedCurrentMonth = currentMonth,
    )
}

internal enum class CalendarWidgetMonthUpdate {
    AUTOMATIC_REFRESH,
    PREVIOUS_MONTH,
    CURRENT_MONTH,
    NEXT_MONTH,
}

private enum class CalendarWidgetMonthAction(
    val intentAction: String,
    val requestCodeOffset: Int,
) {
    PREVIOUS(SHOW_PREVIOUS_MONTH_ACTION, PREVIOUS_MONTH_REQUEST_CODE_OFFSET),
    CURRENT(SHOW_CURRENT_MONTH_ACTION, CURRENT_MONTH_REQUEST_CODE_OFFSET),
    NEXT(SHOW_NEXT_MONTH_ACTION, NEXT_MONTH_REQUEST_CODE_OFFSET),
}
