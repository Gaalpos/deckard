package app.deckard.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** What a list of plays says: how much, when, and how long at a time. All in seconds. */
data class PlayStats(
    val seconds: Long,
    val sessions: Int,
    val longest: PlaySession?,
    /** By hour of the day, 0 to 23. */
    val hours: List<Long>,
    /** By day of the week, Monday first. */
    val weekdays: List<Long>,
    val days: Map<LocalDate, Long>,
    /** How many sessions of each length: see [LENGTHS]. */
    val lengths: List<Int>,
    val byGame: Map<String, Long>,
) {
    val average: Long get() = if (sessions > 0) seconds / sessions else 0

    /** Days in a row with a play, up to [today] (or yesterday: today may still come). */
    fun streak(today: LocalDate): Int {
        var d = if ((days[today] ?: 0) > 0) today else today.minusDays(1)
        var n = 0
        while ((days[d] ?: 0) > 0) { n++; d = d.minusDays(1) }
        return n
    }

    companion object {
        /** Upper ends of the session lengths, in minutes; the last group is anything longer. */
        val LENGTHS = listOf(15, 30, 60, 120)

        /** Counts [all] from [since] on (a play from before that goes on after it counts only for the part after). */
        fun of(all: List<PlaySession>, since: Long = 0, zone: ZoneId = ZoneId.systemDefault()): PlayStats {
            val hours = LongArray(24)
            val week = LongArray(7)
            val days = sortedMapOf<LocalDate, Long>()
            val lengths = IntArray(LENGTHS.size + 1)
            val games = mutableMapOf<String, Long>()
            var total = 0L
            var count = 0
            var longest: PlaySession? = null
            all.forEach { s ->
                if (s.end < since || s.seconds <= 0) return@forEach
                var mine = 0L
                spread(s, zone) { at, secs ->
                    if (at.toInstant().toEpochMilli() < since) return@spread
                    hours[at.hour] += secs
                    week[at.dayOfWeek.value - 1] += secs
                    days.merge(at.toLocalDate(), secs, Long::plus)
                    mine += secs
                }
                if (mine <= 0) return@forEach
                total += mine
                count++
                games.merge(s.path, mine, Long::plus)
                lengths[LENGTHS.indexOfFirst { s.seconds < it * 60 }.let { if (it < 0) LENGTHS.size else it }]++
                if (s.seconds > (longest?.seconds ?: 0)) longest = s
            }
            return PlayStats(total, count, longest, hours.toList(), week.toList(), days, lengths.toList(), games)
        }

        /**
         * A play's seconds shared out over the clock hours it lasted. It adds up to
         * exactly its seconds, whatever was spent away from the game.
         */
        private fun spread(s: PlaySession, zone: ZoneId, put: (ZonedDateTime, Long) -> Unit) {
            val length = s.end - s.start
            var at = Instant.ofEpochMilli(s.start).atZone(zone)
            if (length <= 0) { put(at, s.seconds); return }
            var given = 0L
            while (true) {
                val next = at.truncatedTo(ChronoUnit.HOURS).plusHours(1)
                val until = minOf(next.toInstant().toEpochMilli(), s.end)
                val upTo = Math.round(s.seconds.toDouble() * (until - s.start) / length)
                if (upTo > given) put(at, upTo - given)
                given = upTo
                if (until >= s.end) return
                at = next
            }
        }
    }
}

/** How far back the stats look. */
enum class StatsPeriod {
    Week, Month, Year, All;

    fun since(today: LocalDate, zone: ZoneId): Long = when (this) {
        Week -> today.minusDays(6)
        Month -> today.minusDays(29)
        Year -> today.minusDays(364)
        All -> null
    }?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0L
}
