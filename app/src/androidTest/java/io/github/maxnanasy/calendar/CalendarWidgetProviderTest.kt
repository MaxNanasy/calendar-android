package io.github.maxnanasy.calendar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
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
    fun rendersDisplayedMonthSeparatelyFromCurrentMonth() {
        val widget = renderWidget(
            date = LocalDate.of(2026, 7, 5),
            displayedMonth = SIX_ROW_MONTH,
        )

        assertEquals("August 2026", widget.widgetTitleText())
        assertEquals(blanks(6) + strings(1..31) + blanks(5), widget.dayTextValues())
        assertEquals(emptyList<Int>(), widget.currentDayCellIndexes())
    }

    @Test
    fun keepsDayTextOnTopOfEffectLayers() {
        val widget = renderWidget(LocalDate.of(2026, 7, 7))
        val dayCell = widget.dayCells()[9]

        assertSame(
            dayCell.findViewById(R.id.calendar_day_text),
            (dayCell as FrameLayout).getChildAt(2),
        )
    }

    @Test
    fun marksOnlyCurrentDayCell() {
        val widget = renderWidget(LocalDate.of(2026, 7, 5))

        assertEquals(blanks(3) + strings(1..31) + blanks(8), widget.dayTextValues())
        assertOnlyCurrentDayCellMarked(
            widget = widget,
            expectedCellIndex = 7,
            expectedText = "5",
        )
        assertFalse(widget.dayCells()[7].hasMoonEventLayerVisible())
    }

    @Test
    fun highlightsMajorMoonEventsWithHeartChakraGreen() {
        val widget = renderWidget(LocalDate.of(2026, 7, 5))

        assertEquals(listOf("7", "14", "21", "29"), widget.greenDayTextValues())
    }

    @Test
    fun marksCurrentDayWhenItIsAlsoMajorMoonEvent() {
        val widget = renderWidget(LocalDate.of(2026, 7, 7))

        assertEquals(listOf("7", "14", "21", "29"), widget.greenDayTextValues())
        assertOnlyCurrentDayCellMarked(
            widget = widget,
            expectedCellIndex = 9,
            expectedText = "7",
        )
    }

    @Test
    fun repeatedWidgetUpdateReplacesExistingCalendarCells() {
        val widget = renderWidget(FOUR_ROW_MONTH)
        val updatedViews = calendarWidgetViewsFor(SIX_ROW_MONTH)

        updatedViews.reapply(context, widget)

        assertEquals(7, widget.weekdayTextValues().size)
        assertEquals(blanks(6) + strings(1..31) + blanks(5), widget.dayTextValues())
    }

    @Test
    fun repeatedWidgetUpdateMovesCurrentDayMarker() {
        val widget = renderWidget(LocalDate.of(2026, 7, 5))
        val updatedViews = calendarWidgetViewsFor(LocalDate.of(2026, 8, 31))

        updatedViews.reapply(context, widget)

        assertEquals(blanks(6) + strings(1..31) + blanks(5), widget.dayTextValues())
        assertOnlyCurrentDayCellMarked(
            widget = widget,
            expectedCellIndex = 36,
            expectedText = "31",
        )
    }

    @Test
    fun automaticRefreshAdvancesDisplayedMonthWhenTrackingCurrentMonth() {
        val monthState = CalendarWidgetMonthState(
            displayedMonth = FIVE_ROW_MONTH,
            lastObservedCurrentMonth = FIVE_ROW_MONTH,
        )

        assertEquals(
            CalendarWidgetMonthState(
                displayedMonth = SIX_ROW_MONTH,
                lastObservedCurrentMonth = SIX_ROW_MONTH,
            ),
            monthState.updatedFor(CalendarWidgetMonthUpdate.AUTOMATIC_REFRESH, SIX_ROW_MONTH),
        )
    }

    @Test
    fun automaticRefreshPreservesManualMonthWhenNotTrackingCurrentMonth() {
        val manualMonth = YearMonth.of(2026, 9)
        val monthState = CalendarWidgetMonthState(
            displayedMonth = manualMonth,
            lastObservedCurrentMonth = FIVE_ROW_MONTH,
        )

        assertEquals(
            CalendarWidgetMonthState(
                displayedMonth = manualMonth,
                lastObservedCurrentMonth = SIX_ROW_MONTH,
            ),
            monthState.updatedFor(CalendarWidgetMonthUpdate.AUTOMATIC_REFRESH, SIX_ROW_MONTH),
        )
    }

    @Test
    fun previousMonthNavigationMovesDisplayedMonthAndUpdatesObservedCurrentMonth() {
        val monthState = CalendarWidgetMonthState(
            displayedMonth = SIX_ROW_MONTH,
            lastObservedCurrentMonth = FIVE_ROW_MONTH,
        )

        assertEquals(
            CalendarWidgetMonthState(
                displayedMonth = FIVE_ROW_MONTH,
                lastObservedCurrentMonth = SIX_ROW_MONTH,
            ),
            monthState.updatedFor(CalendarWidgetMonthUpdate.PREVIOUS_MONTH, SIX_ROW_MONTH),
        )
    }

    @Test
    fun currentMonthNavigationShowsCurrentMonthAndUpdatesObservedCurrentMonth() {
        val manualMonth = YearMonth.of(2026, 9)
        val monthState = CalendarWidgetMonthState(
            displayedMonth = manualMonth,
            lastObservedCurrentMonth = FIVE_ROW_MONTH,
        )

        assertEquals(
            CalendarWidgetMonthState(
                displayedMonth = SIX_ROW_MONTH,
                lastObservedCurrentMonth = SIX_ROW_MONTH,
            ),
            monthState.updatedFor(CalendarWidgetMonthUpdate.CURRENT_MONTH, SIX_ROW_MONTH),
        )
    }

    @Test
    fun nextMonthNavigationMovesDisplayedMonthAndUpdatesObservedCurrentMonth() {
        val monthState = CalendarWidgetMonthState(
            displayedMonth = FIVE_ROW_MONTH,
            lastObservedCurrentMonth = FIVE_ROW_MONTH,
        )

        assertEquals(
            CalendarWidgetMonthState(
                displayedMonth = SIX_ROW_MONTH,
                lastObservedCurrentMonth = FIVE_ROW_MONTH,
            ),
            monthState.updatedFor(CalendarWidgetMonthUpdate.NEXT_MONTH, FIVE_ROW_MONTH),
        )
    }

    private fun renderWidget(month: YearMonth): View = renderWidget(month.atDay(1))

    private fun renderWidget(date: LocalDate): View =
        calendarWidgetViewsFor(date).apply(context, FrameLayout(context))

    private fun renderWidget(date: LocalDate, displayedMonth: YearMonth): View =
        calendarWidgetViewsFor(date, displayedMonth).apply(context, FrameLayout(context))

    private fun calendarWidgetViewsFor(month: YearMonth) = calendarWidgetViewsFor(month.atDay(1))

    private fun calendarWidgetViewsFor(date: LocalDate) =
        createCalendarWidgetViews(
            context = context,
            clock = dateClock(date),
            locale = Locale.US,
        )

    private fun calendarWidgetViewsFor(date: LocalDate, displayedMonth: YearMonth) =
        createCalendarWidgetViews(
            context = context,
            clock = dateClock(date),
            displayedMonth = displayedMonth,
            locale = Locale.US,
        )
}

private val TEST_ZONE: ZoneId = ZoneId.of("UTC")
private val FOUR_ROW_MONTH: YearMonth = YearMonth.of(2026, 2)
private val FIVE_ROW_MONTH: YearMonth = YearMonth.of(2026, 7)
private val SIX_ROW_MONTH: YearMonth = YearMonth.of(2026, 8)

private fun dateClock(date: LocalDate): Clock =
    Clock.fixed(date.atStartOfDay(TEST_ZONE).toInstant(), TEST_ZONE)

private fun View.widgetTitleText(): String = findViewById<TextView>(R.id.widget_title).text.toString()

private fun View.dayTextValues(): List<String> = dayTextViews().map { it.text.toString() }

private fun View.dayCells(): List<View> =
    findViewById<GridLayout>(R.id.calendar_day_grid).children()

private fun View.dayTextViews(): List<TextView> =
    dayCells().map { dayCell -> dayCell.findViewById(R.id.calendar_day_text) }

private fun View.weekdayTextValues(): List<String> =
    findViewById<GridLayout>(R.id.calendar_weekday_grid).textValues(R.id.calendar_weekday_text)

private fun GridLayout.textValues(textViewId: Int): List<String> =
    children().map { child -> child.findViewById<TextView>(textViewId).text.toString() }

private fun GridLayout.children(): List<View> =
    (0 until childCount).map { childIndex -> getChildAt(childIndex) }

private fun View.greenDayTextValues(): List<String> =
    dayCells().filter { dayCell ->
        dayCell.hasMoonEventLayerVisible()
    }.map { dayCell ->
        dayCell.findViewById<TextView>(R.id.calendar_day_text).text.toString()
    }

private fun View.hasMoonEventLayerVisible(): Boolean {
    val moonEventLayer = findViewById<View>(R.id.calendar_moon_event_background)

    return moonEventLayer.visibility == View.VISIBLE &&
        moonEventLayer.hasHeartChakraGreenBackground()
}

private fun View.hasHeartChakraGreenBackground(): Boolean =
    (background as? GradientDrawable)?.color?.defaultColor == Color.parseColor("#5BBD7F")

private fun View.currentDayCellIndexes(): List<Int> =
    dayCells().mapIndexedNotNull { cellIndex, dayCell ->
        if (dayCell.hasTodayOutlineVisible()) cellIndex else null
    }

private fun View.hasTodayOutlineVisible(): Boolean =
    findViewById<View>(R.id.calendar_today_outline).visibility == View.VISIBLE

private fun assertOnlyCurrentDayCellMarked(
    widget: View,
    expectedCellIndex: Int,
    expectedText: String,
) {
    val dayTextViews = widget.dayTextViews()

    assertEquals(
        "current day marker cell indexes",
        listOf(expectedCellIndex),
        widget.currentDayCellIndexes(),
    )
    assertEquals(expectedText, dayTextViews[expectedCellIndex].text.toString())
    assertNotNull(
        widget.dayCells()[expectedCellIndex]
            .findViewById<View>(R.id.calendar_today_outline)
            .background,
    )
}

private fun strings(range: IntRange): List<String> = range.map { it.toString() }

private fun blanks(count: Int): List<String> = List(count) { "" }
