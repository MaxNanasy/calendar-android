package io.github.maxnanasy.calendar

import android.content.res.Resources
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private const val MOON_PHASE_DATA_HEADER = "phase,instant_utc,source"
private const val NANOSECONDS_PER_MILLISECOND = 1_000_000.0
private val MOON_EVENT_ZONE: ZoneId = ZoneId.of("America/New_York")

internal class MoonPhaseRepository(
    private val resources: Resources,
) {
    fun majorMoonEventDaysInNewYork(month: YearMonth): MajorMoonEventDays {
        val moonPhaseEvents = moonPhaseEvents(resources)
        val monthStart = month.atDay(1).atStartOfDay(MOON_EVENT_ZONE).toInstant()
        val monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(MOON_EVENT_ZONE).toInstant()
        val eventDays = mutableSetOf<LocalDate>()

        var eventIndex = moonPhaseEvents.events.lowerBoundByInstant(monthStart)
        while (eventIndex < moonPhaseEvents.events.size && moonPhaseEvents.events[eventIndex].instant < monthEnd) {
            eventDays += moonPhaseEvents.events[eventIndex].instant.atZone(MOON_EVENT_ZONE).toLocalDate()
            eventIndex += 1
        }

        return MajorMoonEventDays(
            days = eventDays,
            moonPhaseDataFileContentLoadingElapsed = moonPhaseEvents.fileContentLoadingElapsed,
            moonPhaseDataProcessingElapsed = moonPhaseEvents.processingElapsed,
        )
    }
}

internal data class MajorMoonEventDays(
    val days: Set<LocalDate>,
    val moonPhaseDataFileContentLoadingElapsed: ElapsedTime,
    val moonPhaseDataProcessingElapsed: ElapsedTime,
)

internal data class ElapsedTime(
    val nanoseconds: Long,
) {
    val milliseconds: Double
        get() = nanoseconds / NANOSECONDS_PER_MILLISECOND
}

private val moonPhaseEventsLock = Any()
@Volatile
private var moonPhaseEventsCache: MoonPhaseEvents? = null

private fun moonPhaseEvents(resources: Resources): MoonPhaseEvents =
    moonPhaseEventsCache ?: synchronized(moonPhaseEventsLock) {
        moonPhaseEventsCache ?: loadMoonPhaseEventsFromResources(resources).also { events ->
            moonPhaseEventsCache = events
        }
    }

private fun loadMoonPhaseEventsFromResources(resources: Resources): MoonPhaseEvents {
    val processingStartNanos = System.nanoTime()
    val loadedEvents = loadMoonPhaseEvents(
        resources.openRawResource(R.raw.moon_phase_data_1700_2100),
    )

    return MoonPhaseEvents(
        events = loadedEvents.events,
        fileContentLoadingElapsed = loadedEvents.fileContentLoadingElapsed,
        processingElapsed = elapsedSince(processingStartNanos),
    )
}

private fun loadMoonPhaseEvents(inputStream: InputStream): LoadedMoonPhaseEvents =
    inputStream.bufferedReader().use { reader ->
        var fileContentLoadingNanos = 0L
        fun readLineWithTiming(): String? {
            val readStartNanos = System.nanoTime()
            val line = reader.readLine()
            fileContentLoadingNanos += System.nanoTime() - readStartNanos
            return line
        }

        val header = readLineWithTiming()
        check(header == MOON_PHASE_DATA_HEADER) {
            "Expected moon phase data header $MOON_PHASE_DATA_HEADER but found $header"
        }

        val events = mutableListOf<MoonPhaseEvent>()
        var lineNumber = 2
        while (true) {
            val line = readLineWithTiming() ?: break
            if (line.isNotBlank()) {
                val event = parseMoonPhaseEvent(lineNumber, line)
                val previousEvent = events.lastOrNull()
                check(previousEvent == null || previousEvent.instant < event.instant) {
                    "Moon phase data instants must be strictly increasing, but row $lineNumber " +
                        "has ${event.instant} at or before ${previousEvent?.instant}"
                }
                events += event
            }
            lineNumber += 1
        }

        check(events.isNotEmpty()) { "Moon phase data is empty" }
        LoadedMoonPhaseEvents(
            events = events,
            fileContentLoadingElapsed = ElapsedTime(nanoseconds = fileContentLoadingNanos),
        )
    }

private fun elapsedSince(startNanos: Long): ElapsedTime =
    ElapsedTime(nanoseconds = System.nanoTime() - startNanos)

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

private data class MoonPhaseEvents(
    val events: List<MoonPhaseEvent>,
    val fileContentLoadingElapsed: ElapsedTime,
    val processingElapsed: ElapsedTime,
)

private data class LoadedMoonPhaseEvents(
    val events: List<MoonPhaseEvent>,
    val fileContentLoadingElapsed: ElapsedTime,
)

private data class MoonPhaseEvent(
    val instant: Instant,
)

private enum class MoonPhase {
    NEW_MOON,
    FIRST_QUARTER,
    FULL_MOON,
    LAST_QUARTER,
}
