package one.felsen.fsrskt.fsrs6

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class FsrsDayCounterTest {

    private val start = Instant.parse("2024-01-01T23:00:00Z")

    @Test
    fun wholeDaysCountsWhole24HourPeriods() {
        val expected = mapOf(
            Duration.ZERO to 0L,
            6.hours to 0L,
            (1.days - 1.minutes) to 0L,
            1.days to 1L,
            (2.days + 23.hours) to 2L,
            365.days to 365L,
        )
        expected.forEach { (gap, days) ->
            assertEquals(days, FsrsDayCounter.WholeDays.elapsedDays(start, start + gap), "$gap")
        }
    }

    @Test
    fun wholeDaysRoundsNegativeDurationsDownLikePython() {
        assertEquals(-1L, FsrsDayCounter.WholeDays.elapsedDays(start, start - 1.hours))
        assertEquals(-1L, FsrsDayCounter.WholeDays.elapsedDays(start, start - 1.days))
        assertEquals(-2L, FsrsDayCounter.WholeDays.elapsedDays(start, start - 25.hours))
    }

    @Test
    fun calendarDaysCountsDayBoundariesAtTheCutoffHour() {
        val counter = FsrsDayCounter.calendarDays(dayCutoffHour = 4, timeZone = TimeZone.UTC)

        assertEquals(1L, counter.elapsedDays(start, Instant.parse("2024-01-02T05:00:00Z")))
        assertEquals(0L, counter.elapsedDays(start, Instant.parse("2024-01-02T03:59:00Z")))
        assertEquals(1L, counter.elapsedDays(Instant.parse("2024-01-02T03:00:00Z"), Instant.parse("2024-01-02T04:00:00Z")))
    }

    @Test
    fun wholeDaysDueAfterAddsWhole24HourPeriods() {
        assertEquals(start + 3.days, FsrsDayCounter.WholeDays.dueAfter(start, 3))
    }

    @Test
    fun customCounterDueAfterDefaultsToWhole24HourPeriods() {
        val counter = FsrsDayCounter { _, _ -> 0L }

        assertEquals(start + 3.days, counter.dueAfter(start, 3))
    }

    @Test
    fun calendarDaysDueAfterIgnoresTheTimeOfDayOfTheReview() {
        val counter = FsrsDayCounter.calendarDays(dayCutoffHour = 4, timeZone = TimeZone.UTC)
        val startOfDueDay = Instant.parse("2024-01-04T04:00:00Z")

        // Early, late and just before the end of the quiz day of Jan 1 all lead to the start of Jan 4
        listOf("2024-01-01T04:00:00Z", "2024-01-01T20:00:00Z", "2024-01-02T03:59:00Z").forEach { reviewAt ->
            assertEquals(startOfDueDay, counter.dueAfter(Instant.parse(reviewAt), 3), reviewAt)
        }
    }

    @Test
    fun calendarDaysDueAfterCountsAReviewBeforeTheCutoffHourToThePreviousDay() {
        val counter = FsrsDayCounter.calendarDays(dayCutoffHour = 4, timeZone = TimeZone.UTC)

        assertEquals(Instant.parse("2024-01-02T04:00:00Z"), counter.dueAfter(Instant.parse("2024-01-02T03:00:00Z"), 1))
    }

    @Test
    fun calendarDaysDueAfterIsCountedAsTheIntervalByElapsedDays() {
        val counter = FsrsDayCounter.calendarDays(dayCutoffHour = 4, timeZone = TimeZone.of("Europe/Berlin"))
        val reviews = listOf("2024-01-01T19:00:00Z", "2024-01-02T02:00:00Z", "2024-03-30T21:00:00Z")

        reviews.map(Instant::parse).forEach { reviewAt ->
            listOf(1, 3, 30, 365).forEach { days ->
                assertEquals(days.toLong(), counter.elapsedDays(reviewAt, counter.dueAfter(reviewAt, days)), "$reviewAt+$days")
            }
        }
    }

    @Test
    fun calendarDaysDueAfterKeepsTheCutoffHourAcrossDaylightSavingTime() {
        val counter = FsrsDayCounter.calendarDays(dayCutoffHour = 4, timeZone = TimeZone.of("Europe/Berlin"))

        // 20:00 CET on the day before the clocks go forward, due at 04:00 CEST
        assertEquals(Instant.parse("2024-03-31T02:00:00Z"), counter.dueAfter(Instant.parse("2024-03-30T19:00:00Z"), 1))
    }

    @Test
    fun calendarDaysValidatesTheCutoffHour() {
        assertFailsWith<IllegalArgumentException> { FsrsDayCounter.calendarDays(dayCutoffHour = 24, timeZone = TimeZone.UTC) }
        assertFailsWith<IllegalArgumentException> { FsrsDayCounter.calendarDays(dayCutoffHour = -1, timeZone = TimeZone.UTC) }
    }
}
