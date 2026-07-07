package io.github.maxnanasy.calendar

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun marksOnlyCurrentDayCell() {
        val widget = renderWidget(LocalDate.of(2026, 7, 5))

        assertEquals(blanks(3) + strings(1..31) + blanks(8), widget.dayTextValues())
        assertOnlyCurrentDayCellMarked(
            widget = widget,
            expectedCellIndex = 7,
            expectedText = "5",
        )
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
    fun includesElapsedTimingTextInTitle() {
        val widget = renderWidget(LocalDate.of(2026, 7, 5))
        val titleLines = widget.titleText().lines()

        assertEquals("title line count", 8, titleLines.size)
        assertEquals("July 2026", titleLines[0])
        assertElapsedTimeText("CSV file content loaded in", titleLines[1])
        assertElapsedTimeText("CSV columns parsed in", titleLines[2])
        assertElapsedTimeText("CSV moon phases validated in", titleLines[3])
        assertElapsedTimeText("CSV instants parsed in", titleLines[4])
        assertElapsedTimeText("CSV sources validated in", titleLines[5])
        assertElapsedTimeText("CSV chronology validated in", titleLines[6])
        assertElapsedTimeText("CSV total processing took", titleLines[7])
    }

    @Test
    fun calculatesMajorMoonEventDaysInNewYork() {
        assertEquals(
            setOf(
                LocalDate.of(2026, 7, 7),
                LocalDate.of(2026, 7, 14),
                LocalDate.of(2026, 7, 21),
                LocalDate.of(2026, 7, 29),
            ),
            MoonPhaseRepository(context.resources)
                .majorMoonEventDaysInNewYork(YearMonth.of(2026, 7))
                .days,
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

    private fun renderWidget(month: YearMonth): View = renderWidget(month.atDay(1))

    private fun renderWidget(date: LocalDate): View =
        calendarWidgetViewsFor(date).apply(context, FrameLayout(context))

    private fun calendarWidgetViewsFor(month: YearMonth) = calendarWidgetViewsFor(month.atDay(1))

    private fun calendarWidgetViewsFor(date: LocalDate) =
        createCalendarWidgetViews(
            context = context,
            clock = dateClock(date),
            locale = Locale.US,
        )
}

private val TEST_ZONE: ZoneId = ZoneId.of("UTC")
private val FOUR_ROW_MONTH: YearMonth = YearMonth.of(2026, 2)
private val FIVE_ROW_MONTH: YearMonth = YearMonth.of(2026, 7)
private val SIX_ROW_MONTH: YearMonth = YearMonth.of(2026, 8)

private fun dateClock(date: LocalDate): Clock =
    Clock.fixed(date.atStartOfDay(TEST_ZONE).toInstant(), TEST_ZONE)

private fun View.titleText(): String = findViewById<TextView>(R.id.widget_title).text.toString()

private fun View.dayTextValues(): List<String> = dayTextViews().map { it.text.toString() }

private fun View.dayTextViews(): List<TextView> =
    findViewById<GridLayout>(R.id.calendar_day_grid).textViews(R.id.calendar_day_text)

private fun View.weekdayTextValues(): List<String> =
    findViewById<GridLayout>(R.id.calendar_weekday_grid).textValues(R.id.calendar_weekday_text)

private fun GridLayout.textValues(textViewId: Int): List<String> =
    textViews(textViewId).map { it.text.toString() }

private fun GridLayout.textViews(textViewId: Int): List<TextView> =
    (0 until childCount).map { childIndex ->
        getChildAt(childIndex).findViewById(textViewId)
    }

private fun View.greenDayTextValues(): List<String> =
    dayTextViews().filter { dayTextView ->
        dayTextView.hasHeartChakraGreenBackground()
    }.map { dayTextView ->
        dayTextView.text.toString()
    }

private fun TextView.hasHeartChakraGreenBackground(): Boolean {
    val dayBackground = background

    return when (dayBackground) {
        is ColorDrawable -> dayBackground.color == Color.parseColor(HEART_CHAKRA_GREEN)
        is GradientDrawable -> dayBackground.color?.defaultColor == Color.parseColor(HEART_CHAKRA_GREEN)
        else -> false
    }
}

private fun TextView.hasCurrentDayMarkerBackground(): Boolean =
    background is GradientDrawable

private fun View.currentDayCellIndexes(): List<Int> =
    dayTextViews().mapIndexedNotNull { cellIndex, textView ->
        if (textView.hasCurrentDayMarkerBackground()) cellIndex else null
    }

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
    assertNotNull(dayTextViews[expectedCellIndex].background)
    dayTextViews.forEachIndexed { cellIndex, dayTextView ->
        if (cellIndex != expectedCellIndex && !dayTextView.hasHeartChakraGreenBackground()) {
            assertNull("unexpected background at cell $cellIndex", dayTextView.background)
        }
    }
}

private fun assertElapsedTimeText(label: String, line: String) {
    assertTrue(
        "Expected $label elapsed time but found $line",
        line.matches(Regex("${Regex.escape(label)} \\d+\\.\\d{2} ms")),
    )
}

private fun strings(range: IntRange): List<String> = range.map { it.toString() }

private fun blanks(count: Int): List<String> = List(count) { "" }
