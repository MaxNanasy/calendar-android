package io.github.maxnanasy.calendar

import android.content.res.Resources
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private const val MOON_PHASE_DATA_HEADER = "phase,instant_utc,source"
private val MOON_EVENT_ZONE: ZoneId = ZoneId.of("America/New_York")

internal class MoonPhaseRepository(
    private val resources: Resources,
) {
    private val events: List<MoonPhaseEvent> by lazy {
        loadMoonPhaseEvents(resources.openRawResource(R.raw.moon_phase_data_1700_2100))
    }

    fun majorMoonEventDaysInNewYork(month: YearMonth): Set<LocalDate> {
        val monthStart = month.atDay(1).atStartOfDay(MOON_EVENT_ZONE).toInstant()
        val monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(MOON_EVENT_ZONE).toInstant()

        return events
            .asSequence()
            .dropWhile { event -> event.instant < monthStart }
            .takeWhile { event -> event.instant < monthEnd }
            .map { event -> event.instant.atZone(MOON_EVENT_ZONE).toLocalDate() }
            .toSet()
    }
}

private fun loadMoonPhaseEvents(inputStream: InputStream): List<MoonPhaseEvent> =
    inputStream.bufferedReader().use { reader ->
        val header = reader.readLine()
        check(header == MOON_PHASE_DATA_HEADER) {
            "Expected moon phase data header $MOON_PHASE_DATA_HEADER but found $header"
        }

        reader.lineSequence()
            .mapIndexedNotNull { rowIndex, line ->
                if (line.isBlank()) null else parseMoonPhaseEvent(rowIndex + 2, line)
            }
            .sortedBy { event -> event.instant }
            .toList()
            .also { events -> check(events.isNotEmpty()) { "Moon phase data is empty" } }
    }

private fun parseMoonPhaseEvent(lineNumber: Int, line: String): MoonPhaseEvent {
    val columns = line.split(',').map { column -> column.trim() }
    check(columns.size == 3) {
        "Expected 3 columns in moon phase data row $lineNumber but found ${columns.size}: $line"
    }

    validateMoonPhase(columns[0], lineNumber)
    val instant = parseMoonPhaseInstant(columns[1], lineNumber)
    check(columns[2].isNotBlank()) {
        "Missing source in moon phase data row $lineNumber"
    }

    return MoonPhaseEvent(instant = instant)
}

private fun validateMoonPhase(value: String, lineNumber: Int) {
    runCatching { MoonPhase.valueOf(value) }.getOrElse {
        error("Unknown moon phase $value in moon phase data row $lineNumber")
    }
}

private fun parseMoonPhaseInstant(value: String, lineNumber: Int): Instant =
    runCatching { Instant.parse(value) }.getOrElse {
        error("Invalid moon phase instant $value in moon phase data row $lineNumber")
    }

private data class MoonPhaseEvent(
    val instant: Instant,
)

private enum class MoonPhase {
    NEW_MOON,
    FIRST_QUARTER,
    FULL_MOON,
    LAST_QUARTER,
}
