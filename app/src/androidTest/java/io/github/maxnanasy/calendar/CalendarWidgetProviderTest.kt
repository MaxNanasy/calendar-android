package io.github.maxnanasy.calendar

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import java.time.Clock
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarWidgetProviderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun rendersFourRowMonthShape() {
        val widget = renderWidget(FOUR_ROW_MONTH)

        assertEquals(strings(1..28) + blanks(14), widget.dayTextValues())
    }

    @Test
    fun rendersFiveRowMonthShape() {
        val widget = renderWidget(FIVE_ROW_MONTH)

        assertEquals(blanks(3) + strings(1..31) + blanks(8), widget.dayTextValues())
    }

    @Test
    fun rendersSixRowMonthShape() {
        val widget = renderWidget(SIX_ROW_MONTH)

        assertEquals(blanks(6) + strings(1..31) + blanks(5), widget.dayTextValues())
    }

    @Test
    fun repeatedWidgetUpdateReplacesExistingCalendarCells() {
        val widget = renderWidget(FOUR_ROW_MONTH)
        val updatedViews = calendarWidgetViewsFor(SIX_ROW_MONTH)

        updatedViews.reapply(context, widget)

        assertEquals(7, widget.weekdayTextValues().size)
        assertEquals(blanks(6) + strings(1..31) + blanks(5), widget.dayTextValues())
    }

    private fun renderWidget(month: YearMonth): View =
        calendarWidgetViewsFor(month).apply(context, FrameLayout(context))

    private fun calendarWidgetViewsFor(month: YearMonth) =
        createCalendarWidgetViews(
            context = context,
            clock = monthClock(month),
            locale = Locale.US,
        )
}

private val TEST_ZONE: ZoneId = ZoneId.of("UTC")
private val FOUR_ROW_MONTH: YearMonth = YearMonth.of(2026, 2)
private val FIVE_ROW_MONTH: YearMonth = YearMonth.of(2026, 7)
private val SIX_ROW_MONTH: YearMonth = YearMonth.of(2026, 8)

private fun monthClock(month: YearMonth): Clock =
    Clock.fixed(month.atDay(1).atStartOfDay(TEST_ZONE).toInstant(), TEST_ZONE)

private fun View.dayTextValues(): List<String> =
    findViewById<GridLayout>(R.id.calendar_day_grid).textValues(R.id.calendar_day_text)

private fun View.weekdayTextValues(): List<String> =
    findViewById<GridLayout>(R.id.calendar_weekday_grid).textValues(R.id.calendar_weekday_text)

private fun GridLayout.textValues(textViewId: Int): List<String> =
    (0 until childCount).map { childIndex ->
        getChildAt(childIndex).findViewById<TextView>(textViewId).text.toString()
    }

private fun strings(range: IntRange): List<String> = range.map { it.toString() }

private fun blanks(count: Int): List<String> = List(count) { "" }
