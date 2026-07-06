package io.github.maxnanasy.calendar

import android.content.Context
import android.content.res.Resources
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private const val MOON_PHASE_DATA_RESOURCE = "res/raw/moon_phase_data_1700_2100.csv"
private const val MOON_PHASE_DATA_HEADER = "phase,instant_utc,source"
private val MOON_EVENT_ZONE: ZoneId = ZoneId.of("America/New_York")

private val moonPhaseEventsLock = Any()
@Volatile
private var moonPhaseEventsCache: List<MoonPhaseEvent>? = null
@Volatile
private var moonPhaseResources: Resources? = null

internal fun initializeMoonPhaseData(context: Context) {
    moonPhaseResources = (context.applicationContext ?: context).resources
}

internal fun majorMoonEventDaysInNewYork(month: YearMonth): Set<LocalDate> {
    val monthStart = month.atDay(1).atStartOfDay(MOON_EVENT_ZONE).toInstant()
    val monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(MOON_EVENT_ZONE).toInstant()

    return moonPhaseEvents()
        .asSequence()
        .dropWhile { event -> event.instant < monthStart }
        .takeWhile { event -> event.instant < monthEnd }
        .map { event -> event.instant.atZone(MOON_EVENT_ZONE).toLocalDate() }
        .toSet()
}

private fun moonPhaseEvents(): List<MoonPhaseEvent> =
    moonPhaseEventsCache ?: synchronized(moonPhaseEventsLock) {
        moonPhaseEventsCache ?: loadMoonPhaseEvents().also { events ->
            moonPhaseEventsCache = events
        }
    }

private fun loadMoonPhaseEvents(): List<MoonPhaseEvent> =
    openMoonPhaseData().bufferedReader().use { reader ->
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

private fun openMoonPhaseData(): InputStream =
    moonPhaseResources?.openRawResource(R.raw.moon_phase_data_1700_2100)
        ?: openMoonPhaseDataResource()

private fun openMoonPhaseDataResource(): InputStream = checkNotNull(
    MoonPhaseResourceAnchor::class.java.classLoader?.getResourceAsStream(MOON_PHASE_DATA_RESOURCE)
        ?: Thread.currentThread().contextClassLoader?.getResourceAsStream(MOON_PHASE_DATA_RESOURCE),
) {
    "Missing moon phase data resource $MOON_PHASE_DATA_RESOURCE"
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

private object MoonPhaseResourceAnchor
