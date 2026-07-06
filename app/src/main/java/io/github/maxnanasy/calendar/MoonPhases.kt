package io.github.maxnanasy.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin

private const val SYNODIC_MONTH_DAYS = 29.530588853
private const val BASE_NEW_MOON_JULIAN_DATE = 2451550.09765
private const val JULIAN_DATE_UNIX_EPOCH = 2440587.5
private const val SECONDS_PER_DAY = 86_400.0
private const val DELTA_T_SECONDS = 69L
private val MOON_EVENT_ZONE: ZoneId = ZoneId.of("America/New_York")

internal fun majorMoonEventDaysInNewYork(month: YearMonth): Set<LocalDate> {
    val monthStart = month.atDay(1)
    val monthEnd = month.plusMonths(1).atDay(1)
    val lunationEstimate = floor(
        (month.atDay(15).atStartOfDay(MOON_EVENT_ZONE).toInstant().toJulianDate() -
            BASE_NEW_MOON_JULIAN_DATE) / SYNODIC_MONTH_DAYS,
    ).toInt()

    return ((lunationEstimate - 3)..(lunationEstimate + 3)).flatMap { lunation ->
        MoonPhase.entries.map { phase -> moonPhaseDate(lunation, phase) }
    }.filter { eventDate ->
        eventDate >= monthStart && eventDate < monthEnd
    }.toSet()
}

private fun moonPhaseDate(lunation: Int, phase: MoonPhase): LocalDate =
    moonPhaseJulianDate(lunation + phase.cycleOffset, phase)
        .toInstant()
        .atZone(MOON_EVENT_ZONE)
        .toLocalDate()

private fun moonPhaseJulianDate(k: Double, phase: MoonPhase): Double {
    val time = k / 1236.85
    val eccentricity = 1 - 0.002516 * time - 0.0000074 * time * time
    val sunMeanAnomaly = 2.5534 + 29.10535670 * k - 0.0000014 * time * time -
        0.00000011 * time * time * time
    val moonMeanAnomaly = 201.5643 + 385.81693528 * k + 0.0107582 * time * time +
        0.00001238 * time * time * time - 0.000000058 * time * time * time * time
    val moonArgumentOfLatitude = 160.7108 + 390.67050284 * k - 0.0016118 * time * time -
        0.00000227 * time * time * time + 0.000000011 * time * time * time * time
    val longitudeAscendingNode = 124.7746 - 1.56375588 * k + 0.0020672 * time * time +
        0.00000215 * time * time * time
    val meanPhaseJulianDate = BASE_NEW_MOON_JULIAN_DATE + SYNODIC_MONTH_DAYS * k +
        0.0001337 * time * time - 0.000000150 * time * time * time +
        0.00000000073 * time * time * time * time

    return meanPhaseJulianDate + periodicCorrection(
        phase = phase,
        eccentricity = eccentricity,
        sunMeanAnomaly = sunMeanAnomaly,
        moonMeanAnomaly = moonMeanAnomaly,
        moonArgumentOfLatitude = moonArgumentOfLatitude,
        longitudeAscendingNode = longitudeAscendingNode,
    ) + planetaryCorrection(k, time)
}

private fun periodicCorrection(
    phase: MoonPhase,
    eccentricity: Double,
    sunMeanAnomaly: Double,
    moonMeanAnomaly: Double,
    moonArgumentOfLatitude: Double,
    longitudeAscendingNode: Double,
): Double = when (phase) {
    MoonPhase.NEW -> newMoonCorrection(
        eccentricity,
        sunMeanAnomaly,
        moonMeanAnomaly,
        moonArgumentOfLatitude,
        longitudeAscendingNode,
    )
    MoonPhase.FULL -> fullMoonCorrection(
        eccentricity,
        sunMeanAnomaly,
        moonMeanAnomaly,
        moonArgumentOfLatitude,
        longitudeAscendingNode,
    )
    MoonPhase.FIRST_QUARTER,
    MoonPhase.LAST_QUARTER -> quarterMoonCorrection(
        phase,
        eccentricity,
        sunMeanAnomaly,
        moonMeanAnomaly,
        moonArgumentOfLatitude,
        longitudeAscendingNode,
    )
}

private fun newMoonCorrection(
    eccentricity: Double,
    sunMeanAnomaly: Double,
    moonMeanAnomaly: Double,
    moonArgumentOfLatitude: Double,
    longitudeAscendingNode: Double,
): Double =
    -0.40720 * sinDegrees(moonMeanAnomaly) +
        0.17241 * eccentricity * sinDegrees(sunMeanAnomaly) +
        0.01608 * sinDegrees(2 * moonMeanAnomaly) +
        0.01039 * sinDegrees(2 * moonArgumentOfLatitude) +
        0.00739 * eccentricity * sinDegrees(moonMeanAnomaly - sunMeanAnomaly) -
        0.00514 * eccentricity * sinDegrees(moonMeanAnomaly + sunMeanAnomaly) +
        0.00208 * eccentricity * eccentricity * sinDegrees(2 * sunMeanAnomaly) -
        0.00111 * sinDegrees(moonMeanAnomaly - 2 * moonArgumentOfLatitude) -
        0.00057 * sinDegrees(moonMeanAnomaly + 2 * moonArgumentOfLatitude) +
        0.00056 * eccentricity * sinDegrees(2 * moonMeanAnomaly + sunMeanAnomaly) -
        0.00042 * sinDegrees(3 * moonMeanAnomaly) +
        0.00042 * eccentricity * sinDegrees(sunMeanAnomaly + 2 * moonArgumentOfLatitude) +
        0.00038 * eccentricity * sinDegrees(sunMeanAnomaly - 2 * moonArgumentOfLatitude) -
        0.00024 * eccentricity * sinDegrees(2 * moonMeanAnomaly - sunMeanAnomaly) -
        0.00017 * sinDegrees(longitudeAscendingNode) -
        0.00007 * sinDegrees(moonMeanAnomaly + 2 * sunMeanAnomaly) +
        0.00004 * sinDegrees(2 * moonMeanAnomaly - 2 * moonArgumentOfLatitude) +
        0.00004 * sinDegrees(3 * sunMeanAnomaly) +
        0.00003 * sinDegrees(moonMeanAnomaly + sunMeanAnomaly - 2 * moonArgumentOfLatitude) +
        0.00003 * sinDegrees(2 * moonMeanAnomaly + 2 * moonArgumentOfLatitude) -
        0.00003 * sinDegrees(moonMeanAnomaly + sunMeanAnomaly + 2 * moonArgumentOfLatitude) +
        0.00003 * sinDegrees(moonMeanAnomaly - sunMeanAnomaly + 2 * moonArgumentOfLatitude) -
        0.00002 * sinDegrees(moonMeanAnomaly - sunMeanAnomaly - 2 * moonArgumentOfLatitude) -
        0.00002 * sinDegrees(3 * moonMeanAnomaly + sunMeanAnomaly) +
        0.00002 * sinDegrees(4 * moonMeanAnomaly)

private fun fullMoonCorrection(
    eccentricity: Double,
    sunMeanAnomaly: Double,
    moonMeanAnomaly: Double,
    moonArgumentOfLatitude: Double,
    longitudeAscendingNode: Double,
): Double =
    -0.40614 * sinDegrees(moonMeanAnomaly) +
        0.17302 * eccentricity * sinDegrees(sunMeanAnomaly) +
        0.01614 * sinDegrees(2 * moonMeanAnomaly) +
        0.01043 * sinDegrees(2 * moonArgumentOfLatitude) +
        0.00734 * eccentricity * sinDegrees(moonMeanAnomaly - sunMeanAnomaly) -
        0.00515 * eccentricity * sinDegrees(moonMeanAnomaly + sunMeanAnomaly) +
        0.00209 * eccentricity * eccentricity * sinDegrees(2 * sunMeanAnomaly) -
        0.00111 * sinDegrees(moonMeanAnomaly - 2 * moonArgumentOfLatitude) -
        0.00057 * sinDegrees(moonMeanAnomaly + 2 * moonArgumentOfLatitude) +
        0.00056 * eccentricity * sinDegrees(2 * moonMeanAnomaly + sunMeanAnomaly) -
        0.00042 * sinDegrees(3 * moonMeanAnomaly) +
        0.00042 * eccentricity * sinDegrees(sunMeanAnomaly + 2 * moonArgumentOfLatitude) +
        0.00038 * eccentricity * sinDegrees(sunMeanAnomaly - 2 * moonArgumentOfLatitude) -
        0.00024 * eccentricity * sinDegrees(2 * moonMeanAnomaly - sunMeanAnomaly) -
        0.00017 * sinDegrees(longitudeAscendingNode) -
        0.00007 * sinDegrees(moonMeanAnomaly + 2 * sunMeanAnomaly) +
        0.00004 * sinDegrees(2 * moonMeanAnomaly - 2 * moonArgumentOfLatitude) +
        0.00004 * sinDegrees(3 * sunMeanAnomaly) +
        0.00003 * sinDegrees(moonMeanAnomaly + sunMeanAnomaly - 2 * moonArgumentOfLatitude) +
        0.00003 * sinDegrees(2 * moonMeanAnomaly + 2 * moonArgumentOfLatitude) -
        0.00003 * sinDegrees(moonMeanAnomaly + sunMeanAnomaly + 2 * moonArgumentOfLatitude) +
        0.00003 * sinDegrees(moonMeanAnomaly - sunMeanAnomaly + 2 * moonArgumentOfLatitude) -
        0.00002 * sinDegrees(moonMeanAnomaly - sunMeanAnomaly - 2 * moonArgumentOfLatitude) -
        0.00002 * sinDegrees(3 * moonMeanAnomaly + sunMeanAnomaly) +
        0.00002 * sinDegrees(4 * moonMeanAnomaly)

private fun quarterMoonCorrection(
    phase: MoonPhase,
    eccentricity: Double,
    sunMeanAnomaly: Double,
    moonMeanAnomaly: Double,
    moonArgumentOfLatitude: Double,
    longitudeAscendingNode: Double,
): Double {
    val correction =
        -0.62801 * sinDegrees(moonMeanAnomaly) +
            0.17172 * eccentricity * sinDegrees(sunMeanAnomaly) -
            0.01183 * eccentricity * sinDegrees(moonMeanAnomaly + sunMeanAnomaly) +
            0.00862 * sinDegrees(2 * moonMeanAnomaly) +
            0.00804 * sinDegrees(2 * moonArgumentOfLatitude) +
            0.00454 * eccentricity * sinDegrees(moonMeanAnomaly - sunMeanAnomaly) +
            0.00204 * eccentricity * eccentricity * sinDegrees(2 * sunMeanAnomaly) -
            0.00180 * sinDegrees(moonMeanAnomaly - 2 * moonArgumentOfLatitude) -
            0.00070 * sinDegrees(moonMeanAnomaly + 2 * moonArgumentOfLatitude) -
            0.00040 * sinDegrees(3 * moonMeanAnomaly) -
            0.00034 * eccentricity * sinDegrees(2 * moonMeanAnomaly - sunMeanAnomaly) +
            0.00032 * eccentricity * sinDegrees(sunMeanAnomaly + 2 * moonArgumentOfLatitude) +
            0.00032 * eccentricity * sinDegrees(sunMeanAnomaly - 2 * moonArgumentOfLatitude) -
            0.00028 * eccentricity * eccentricity * sinDegrees(moonMeanAnomaly + 2 * sunMeanAnomaly) +
            0.00027 * eccentricity * sinDegrees(2 * moonMeanAnomaly + sunMeanAnomaly) -
            0.00017 * sinDegrees(longitudeAscendingNode) -
            0.00005 * sinDegrees(moonMeanAnomaly - sunMeanAnomaly - 2 * moonArgumentOfLatitude) +
            0.00004 * sinDegrees(2 * moonMeanAnomaly + 2 * moonArgumentOfLatitude) -
            0.00004 * sinDegrees(moonMeanAnomaly + sunMeanAnomaly + 2 * moonArgumentOfLatitude) +
            0.00004 * sinDegrees(moonMeanAnomaly - 2 * sunMeanAnomaly) +
            0.00003 * sinDegrees(moonMeanAnomaly + sunMeanAnomaly - 2 * moonArgumentOfLatitude) +
            0.00003 * sinDegrees(3 * sunMeanAnomaly) +
            0.00002 * sinDegrees(2 * moonMeanAnomaly - 2 * moonArgumentOfLatitude) +
            0.00002 * sinDegrees(moonMeanAnomaly - sunMeanAnomaly + 2 * moonArgumentOfLatitude) -
            0.00002 * sinDegrees(3 * moonMeanAnomaly + sunMeanAnomaly)
    val extraQuarterCorrection =
        0.00306 -
            0.00038 * eccentricity * cosDegrees(sunMeanAnomaly) +
            0.00026 * cosDegrees(moonMeanAnomaly) -
            0.00002 * cosDegrees(moonMeanAnomaly - sunMeanAnomaly) +
            0.00002 * cosDegrees(moonMeanAnomaly + sunMeanAnomaly) +
            0.00002 * cosDegrees(2 * moonArgumentOfLatitude)

    return if (phase == MoonPhase.FIRST_QUARTER) {
        correction + extraQuarterCorrection
    } else {
        correction - extraQuarterCorrection
    }
}

private fun planetaryCorrection(k: Double, time: Double): Double {
    val arguments = listOf(
        299.77 + 0.107408 * k - 0.009173 * time * time,
        251.88 + 0.016321 * k,
        251.83 + 26.651886 * k,
        349.42 + 36.412478 * k,
        84.66 + 18.206239 * k,
        141.74 + 53.303771 * k,
        207.14 + 2.453732 * k,
        154.84 + 7.306860 * k,
        34.52 + 27.261239 * k,
        207.19 + 0.121824 * k,
        291.34 + 1.844379 * k,
        161.72 + 24.198154 * k,
        239.56 + 25.513099 * k,
        331.55 + 3.592518 * k,
    )
    val coefficients = listOf(
        0.000325,
        0.000165,
        0.000164,
        0.000126,
        0.000110,
        0.000062,
        0.000060,
        0.000056,
        0.000047,
        0.000042,
        0.000040,
        0.000037,
        0.000035,
        0.000023,
    )

    return arguments.zip(coefficients).sumOf { (argument, coefficient) ->
        coefficient * sinDegrees(argument)
    }
}

private fun Instant.toJulianDate(): Double =
    epochSecond / SECONDS_PER_DAY + JULIAN_DATE_UNIX_EPOCH

private fun Double.toInstant(): Instant =
    Instant.ofEpochSecond(
        ((this - JULIAN_DATE_UNIX_EPOCH) * SECONDS_PER_DAY).roundToLong() - DELTA_T_SECONDS,
    )

private fun sinDegrees(degrees: Double): Double = sin(Math.toRadians(degrees))

private fun cosDegrees(degrees: Double): Double = cos(Math.toRadians(degrees))

private enum class MoonPhase(val cycleOffset: Double) {
    NEW(0.0),
    FIRST_QUARTER(0.25),
    FULL(0.5),
    LAST_QUARTER(0.75),
}
