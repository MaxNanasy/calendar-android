package io.github.maxnanasy.calendar

import android.content.res.Resources
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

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
            moonPhaseDataProcessingElapsed = moonPhaseEvents.processingElapsed,
        )
    }
}

internal data class MajorMoonEventDays(
    val days: Set<LocalDate>,
    val moonPhaseDataProcessingElapsed: MoonPhaseDataProcessingElapsed,
)

private val moonPhaseEventsLock = Any()
@Volatile
private var moonPhaseEventsCache: LoadedMoonPhaseEvents? = null

private fun moonPhaseEvents(resources: Resources): LoadedMoonPhaseEvents =
    moonPhaseEventsCache ?: synchronized(moonPhaseEventsLock) {
        moonPhaseEventsCache ?: MoonPhaseCsvProcessor.load(
            resources.openRawResource(R.raw.moon_phase_data_1700_2100),
        ).also { events ->
            moonPhaseEventsCache = events
        }
    }

private fun List<MoonPhaseEvent>.lowerBoundByInstant(instant: Instant): Int {
    val index = binarySearchBy(instant) { event -> event.instant }

    return if (index >= 0) index else -index - 1
}
