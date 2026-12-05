package one.felsen.fsrskt.fsrs6

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import one.felsen.fsrskt.helper.DateTimeHelper.toDayNumber
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Counts the days between two reviews. The [FsrsScheduler] uses the count to choose between the short-term
 * (less than 1 day) and the long-term formulas, and as elapsed time for the retrievability. It also places the due
 * date of a card in review with [dueAfter], so that a card is due when the counted days have passed.
 */
fun interface FsrsDayCounter {

    /**
     * Counts the days from [from] to [to].
     *
     * @param from The earlier instant, usually the last review.
     * @param to The later instant, usually the current review.
     * @return The elapsed days. (in whole days, negative if [to] is before [from])
     */
    fun elapsedDays(from: Instant, to: Instant): Long

    /**
     * The due date of a card in review, [days] after [reviewAt]. Counted like [elapsedDays], so that
     * `elapsedDays(reviewAt, dueAfter(reviewAt, days))` is [days].
     *
     * Defaults to [days] whole 24-hour periods after [reviewAt], like py-fsrs.
     *
     * @param reviewAt When the card was reviewed.
     * @param days The interval. (in whole days, at least 0)
     * @return The instant from which the card is due.
     */
    fun dueAfter(reviewAt: Instant, days: Int): Instant = reviewAt + days.days

    companion object {

        /**
         * Whole 24-hour periods, rounded down: like py-fsrs `(now - last_review).days`.
         *
         * A review at 11 PM and the next at 5 AM count as 0 days, even though they are on different dates.
         * Unlike [one.felsen.fsrskt.helper.DateTimeHelper.elapsedDays], negative durations are also rounded down, as in
         * Python (-1 hour counts as -1 day).
         */
        val WholeDays: FsrsDayCounter = FsrsDayCounter { from, to ->
            val elapsed = to - from
            val wholeDays = elapsed.inWholeDays // rounded towards zero
            if (elapsed.isNegative() && elapsed != wholeDays.days) wholeDays - 1 else wholeDays
        }

        /**
         * Day boundaries crossed, with the day starting at [dayCutoffHour] in [timeZone], as in
         * [one.felsen.fsrskt.helper.DateTimeHelper.elapsedCalendarDays]. Deviates from py-fsrs, counts like Anki.
         *
         * A review at 11 PM and the next at 5 AM count as 1 day, two reviews before and after 4 AM as well.
         *
         * A card in review is due at the start of its day, like in Anki: reviewed at 8 PM with an interval of 3 days,
         * it is due at [dayCutoffHour] three days later, not at 8 PM. Otherwise a learner who reviews in the morning
         * would see it a day late, and the next review would count one day more than the interval.
         *
         * @param dayCutoffHour The hour at which a new day starts. (0 to 23)
         * @param timeZone The time zone of the learner.
         * @throws IllegalArgumentException If [dayCutoffHour] is not between 0 and 23.
         */
        fun calendarDays(
            dayCutoffHour: Int = 4,
            timeZone: TimeZone = TimeZone.currentSystemDefault(),
        ): FsrsDayCounter {
            require(dayCutoffHour in 0..23) { "dayCutoffHour must be between 0 and 23, but was $dayCutoffHour." }
            return object : FsrsDayCounter {
                override fun elapsedDays(from: Instant, to: Instant): Long =
                    to.toDayNumber(dayCutoffHour, timeZone) - from.toDayNumber(dayCutoffHour, timeZone)

                override fun dueAfter(reviewAt: Instant, days: Int): Instant =
                    LocalDate.fromEpochDays(reviewAt.toDayNumber(dayCutoffHour, timeZone) + days)
                        .atTime(dayCutoffHour, 0)
                        .toInstant(timeZone)
            }
        }
    }
}
