package io.github.maxnanasy.calendar

import android.content.res.Resources
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private const val MOON_PHASE_DATA_HEADER = "epoch_second"
private const val INITIAL_EVENT_CAPACITY = 4_000
private val MOON_EVENT_ZONE: ZoneId = ZoneId.of("America/New_York")

internal class MoonPhaseRepository(
    private val resources: Resources,
) {
    fun majorMoonEventDaysInNewYork(month: YearMonth): Set<LocalDate> {
        val monthStartEpochSecond = month.atDay(1).atStartOfDay(MOON_EVENT_ZONE).toEpochSecond()
        val monthEndEpochSecond = month.plusMonths(1).atDay(1).atStartOfDay(MOON_EVENT_ZONE).toEpochSecond()
        val eventEpochSeconds = moonPhaseEventEpochSeconds(resources)
        val eventDays = mutableSetOf<LocalDate>()

        var eventIndex = eventEpochSeconds.lowerBound(monthStartEpochSecond)
        while (eventIndex < eventEpochSeconds.size && eventEpochSeconds[eventIndex] < monthEndEpochSecond) {
            eventDays += Instant.ofEpochSecond(eventEpochSeconds[eventIndex])
                .atZone(MOON_EVENT_ZONE)
                .toLocalDate()
            eventIndex += 1
        }

        return eventDays
    }
}

private val moonPhaseEventsLock = Any()
@Volatile
private var moonPhaseEventEpochSecondsCache: LongArray? = null

private fun moonPhaseEventEpochSeconds(resources: Resources): LongArray =
    moonPhaseEventEpochSecondsCache ?: synchronized(moonPhaseEventsLock) {
        moonPhaseEventEpochSecondsCache ?: loadMoonPhaseEventEpochSeconds(
            resources.openRawResource(R.raw.moon_phase_epoch_seconds_2026_2100),
        ).also { epochSeconds ->
            moonPhaseEventEpochSecondsCache = epochSeconds
        }
    }

private fun loadMoonPhaseEventEpochSeconds(inputStream: InputStream): LongArray =
    inputStream.bufferedReader().use { reader ->
        val header = reader.readLine()
        check(header == MOON_PHASE_DATA_HEADER) {
            "Expected moon phase data header $MOON_PHASE_DATA_HEADER but found $header"
        }

        var epochSeconds = LongArray(INITIAL_EVENT_CAPACITY)
        var eventCount = 0
        while (true) {
            val line = reader.readLine() ?: break
            if (eventCount == epochSeconds.size) {
                epochSeconds = epochSeconds.copyOf(epochSeconds.size * 2)
            }
            epochSeconds[eventCount] = line.toLong()
            eventCount += 1
        }

        check(eventCount > 0) { "Moon phase data is empty" }
        epochSeconds.copyOf(eventCount)
    }

private fun LongArray.lowerBound(value: Long): Int {
    var low = 0
    var high = size

    while (low < high) {
        val middle = (low + high).ushr(1)
        if (this[middle] < value) {
            low = middle + 1
        } else {
            high = middle
        }
    }

    return low
}
