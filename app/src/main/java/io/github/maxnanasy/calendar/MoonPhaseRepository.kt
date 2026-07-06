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
    fun majorMoonEventDaysInNewYork(month: YearMonth): Set<LocalDate> {
        val monthStart = month.atDay(1).atStartOfDay(MOON_EVENT_ZONE).toInstant()
        val monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(MOON_EVENT_ZONE).toInstant()
        val events = moonPhaseEvents(resources)
        val eventDays = mutableSetOf<LocalDate>()

        var eventIndex = events.lowerBoundByInstant(monthStart)
        while (eventIndex < events.size && events[eventIndex].instant < monthEnd) {
            eventDays += events[eventIndex].instant.atZone(MOON_EVENT_ZONE).toLocalDate()
            eventIndex += 1
        }

        return eventDays
    }
}

private val moonPhaseEventsLock = Any()
@Volatile
private var moonPhaseEventsCache: List<MoonPhaseEvent>? = null

private fun moonPhaseEvents(resources: Resources): List<MoonPhaseEvent> =
    moonPhaseEventsCache ?: synchronized(moonPhaseEventsLock) {
        moonPhaseEventsCache ?: loadMoonPhaseEvents(
            resources.openRawResource(R.raw.moon_phase_data_1700_2100),
        ).also { events ->
            moonPhaseEventsCache = events
        }
    }

private fun loadMoonPhaseEvents(inputStream: InputStream): List<MoonPhaseEvent> =
    inputStream.bufferedReader().use { reader ->
        val header = reader.readLine()
        check(header == MOON_PHASE_DATA_HEADER) {
            "Expected moon phase data header $MOON_PHASE_DATA_HEADER but found $header"
        }

        val events = mutableListOf<MoonPhaseEvent>()
        reader.lineSequence().forEachIndexed { rowIndex, line ->
            if (line.isNotBlank()) {
                val event = parseMoonPhaseEvent(rowIndex + 2, line)
                val previousEvent = events.lastOrNull()
                check(previousEvent == null || previousEvent.instant < event.instant) {
                    "Moon phase data instants must be strictly increasing, but row ${rowIndex + 2} " +
                        "has ${event.instant} at or before ${previousEvent?.instant}"
                }
                events += event
            }
        }

        check(events.isNotEmpty()) { "Moon phase data is empty" }
        events
    }

private fun List<MoonPhaseEvent>.lowerBoundByInstant(instant: Instant): Int {
    val index = binarySearchBy(instant) { event -> event.instant }

    return if (index >= 0) index else -index - 1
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
