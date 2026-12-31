package app.deckard.data

import android.content.Context
import java.io.File
import java.util.concurrent.Executors

/**
 * One play of a game: from [start] to [end] (ms), with the game really on the
 * screen for [seconds] of it. [other]: from another device, through its backup.
 */
data class PlaySession(val path: String, val start: Long, val end: Long, val seconds: Long, val other: Boolean = false)

/** A stretch of time with a game on the screen. */
data class PlayStretch(val path: String, val start: Long, val end: Long)

/**
 * The built-in player's side: it runs in its own process, so it notes in a file
 * when a game comes on the screen, that it's still there (each minute, in case
 * the process ends without a goodbye) and when it leaves. A sleeping handheld
 * or a game waiting behind Deckard doesn't count that way.
 */
object PlayMarks {
    const val SHOWN = 'R'
    const val STILL = 'B'
    const val LEFT = 'P'
    const val EVERY_MS = 60_000L

    private fun file(c: Context) = File(c.filesDir, "play-marks")

    fun note(c: Context, what: Char, path: String) {
        runCatching { file(c).appendText("$what\t${System.currentTimeMillis()}\t$path\n") }
    }

    /** Deckard's side: what was noted since the last time, taken out of the file. */
    fun take(c: Context): List<PlayStretch> {
        val f = file(c)
        if (!f.isFile) return emptyList()
        val mine = File(f.path + ".read")
        // Renamed first, so a mark made meanwhile starts a new file.
        if (!mine.isFile && !f.renameTo(mine)) return emptyList()
        val lines = runCatching { mine.readLines() }.getOrDefault(emptyList())
        mine.delete()
        return stretches(lines)
    }

    fun stretches(lines: List<String>): List<PlayStretch> {
        val out = mutableListOf<PlayStretch>()
        var path: String? = null
        var from = 0L
        var last = 0L
        fun close() {
            path?.let { if (last > from) out += PlayStretch(it, from, last) }
            path = null
        }
        lines.forEach { line ->
            val parts = line.split('\t', limit = 3)
            val t = parts.getOrNull(1)?.toLongOrNull() ?: return@forEach
            val p = parts.getOrNull(2)?.takeIf { it.isNotEmpty() } ?: return@forEach
            // A new start, another game, the clock moved back, or marks missing: what was open ended at its last mark.
            if (parts[0] == "R" || p != path || t < last || t - last > 3 * EVERY_MS) close()
            if (path == null) {
                if (parts[0] == "P") return@forEach
                path = p; from = t
            }
            last = t
            if (parts[0] == "P") close()
        }
        close()
        return out
    }
}

/** Every play, one by one, kept as plain lines: start, end, seconds and path. */
class PlaySessions(context: Context) {
    private val file = File(context.filesDir, FILE)
    private val io = Executors.newSingleThreadExecutor()

    fun load(): List<PlaySession> = runCatching { if (file.isFile) parse(file.readLines()) else emptyList() }.getOrDefault(emptyList())

    fun save(all: List<PlaySession>) {
        io.execute {
            runCatching {
                val tmp = File(file.path + ".tmp")
                tmp.writeText(lines(all).joinToString("\n"))
                tmp.renameTo(file)
            }
        }
    }

    companion object {
        const val FILE = "sessions.tsv"
        /** Back in the same game within this: the same session (a look at Deckard, a short sleep). */
        const val SAME_MS = 10 * 60_000L
        /** Shorter than this isn't a play. */
        const val LEAST_S = 5L

        fun lines(all: List<PlaySession>): List<String> = all.map { "${it.start}\t${it.end}\t${it.seconds}\t${it.path}" }

        fun parse(lines: List<String>, other: Boolean = false): List<PlaySession> = lines.mapNotNull { l ->
            val p = l.split('\t', limit = 4)
            if (p.size < 4 || p[3].isEmpty()) return@mapNotNull null
            PlaySession(p[3], p[0].toLongOrNull() ?: return@mapNotNull null, p[1].toLongOrNull() ?: return@mapNotNull null, p[2].toLongOrNull() ?: return@mapNotNull null, other)
        }

        /** [s] after [all]: the last one goes on when it's the same game a moment later, else it's a new one. */
        fun add(all: List<PlaySession>, s: PlaySession): List<PlaySession> {
            val last = all.lastOrNull()
            if (last != null && last.path == s.path && s.start >= last.end && s.start - last.end < SAME_MS)
                return all.dropLast(1) + last.copy(end = maxOf(last.end, s.end), seconds = last.seconds + s.seconds)
            return if (s.seconds < LEAST_S) all else all + s
        }

        /** Stretches on the screen as sessions, close ones together. */
        fun of(stretches: List<PlayStretch>): List<PlaySession> {
            var out = emptyList<PlaySession>()
            stretches.forEach { st ->
                val secs = (st.end - st.start) / 1000
                val last = out.lastOrNull()
                out = if (last != null && last.path == st.path && st.start - last.end in 0 until SAME_MS)
                    out.dropLast(1) + last.copy(end = st.end, seconds = last.seconds + secs)
                else out + PlaySession(st.path, st.start, st.end, secs)
            }
            return out
        }
    }
}
