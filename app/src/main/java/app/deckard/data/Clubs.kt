package app.deckard.data

import android.content.Context
import app.deckard.Lang
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The game clubs: what people are playing together now, from two places.
 *
 * - Play Retro Games Club (Joey's Retro Handhelds) has a public API: one game
 *   per event (of the week, the month, the season…).
 * - retroshelf's API has nothing on clubs, but its public clubs page carries
 *   the list as data inside the page, which [PageData] reads. If the page
 *   changes shape, only that half stops.
 *
 * Nothing about the player or the library is sent. Both answers are kept on
 * the device, so the list also shows offline.
 */
object Clubs {
    private const val PRGC = "https://www.playretrogamesclub.com"
    private const val SHELF = "https://www.retroshelf.org"
    /** How old a kept answer can be before it's asked for again (the club asks for minutes, not seconds). */
    private const val FRESH = 10 * 60_000L

    enum class Source(val label: String, val url: String, val page: String, val file: String) {
        Prgc("Play Retro Games Club", "$PRGC/api/v1/current.json", "$PRGC/", "prgc.json"),
        Shelf("RetroShelf", "$SHELF/clubs", "$SHELF/clubs", "retroshelf.html"),
    }

    /** A game a club is playing, or ([title] null) a club with none now. */
    data class Pick(
        val source: Source,
        /** The same pick after a reload. */
        val key: String,
        /** "Game of the Week", or the club's name. */
        val name: String,
        /** "Dec 20 to 26, 2026". */
        val period: String?,
        val title: String?,
        /** Its console, and RetroAchievements' ids for both; retroshelf doesn't say (null, 0). */
        val console: String? = null,
        val consoleId: Int = 0,
        val raId: Int = 0,
        val cover: String? = null,
        /** The moment it ends (ms), 0 when not known. */
        val ends: Long = 0,
        /** "4 beaten · rated 6.4" */
        val detail: String? = null,
        /** The next vote, other games that count… */
        val more: String? = null,
        /** Its page on the web. */
        val page: String,
    )

    /** One source's clubs; [error] when they couldn't be loaded now ([picks] may still be the kept ones). */
    data class Answer(val picks: List<Pick> = emptyList(), val error: String? = null)

    private fun file(c: Context, s: Source) = File(File(c.filesDir, "clubs").apply { mkdirs() }, s.file)

    /** What's kept on the device. */
    suspend fun kept(c: Context): Map<Source, Answer> = withContext(Dispatchers.IO) {
        Source.entries.associateWith { s -> Answer(runCatching { parse(s, file(c, s).readText()) }.getOrDefault(emptyList())) }
    }

    /** Both sources, each from the web when its kept answer is old (or [force]). */
    suspend fun load(c: Context, force: Boolean): Map<Source, Answer> = withContext(Dispatchers.IO) {
        coroutineScope {
            Source.entries.map { s -> s to async { load(c, s, force) } }.associate { (s, a) -> s to a.await() }
        }
    }

    private fun load(c: Context, s: Source, force: Boolean): Answer {
        val f = file(c, s)
        val kept = runCatching { parse(s, f.readText()) }.getOrNull()
        val age = System.currentTimeMillis() - f.lastModified()
        if (!force && kept != null && age in 0 until FRESH) return Answer(kept)
        val text = runCatching { get(s.url) }.getOrElse { return Answer(kept.orEmpty(), tr("No connection to {0}", s.label)) }
            ?: return Answer(kept.orEmpty(), tr("{0} didn't answer", s.label))
        val picks = runCatching { parse(s, text) }.getOrNull()
            ?: return Answer(kept.orEmpty(), tr("Couldn't read {0}'s list", s.label))
        runCatching { f.writeText(text) }
        return Answer(picks)
    }

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", Artwork.USER_AGENT)
        return try {
            if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun parse(s: Source, text: String): List<Pick> = if (s == Source.Prgc) prgc(text) else shelf(text)

    // ---- Play Retro Games Club ----

    private fun JSONObject.text(k: String): String? = if (isNull(k)) null else optString(k).ifBlank { null }
    private fun time(iso: String?): Long = iso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L
    private fun day(ms: Long): String =
        DateTimeFormatter.ofPattern(tr("MMM d"), Lang.locale).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    /** Links and pictures only ever open as web pages. */
    private fun web(url: String?): String? = url?.takeIf { it.startsWith("https://") }

    private fun prgc(text: String): List<Pick> {
        val a = JSONObject(text).getJSONArray("playing")
        return (0 until a.length()).map { i ->
            val j = a.getJSONObject(i)
            val vote = j.optJSONObject("next")?.optJSONObject("vote")
            val opens = time(vote?.text("opens"))
            val closes = time(vote?.text("closes"))
            Pick(
                Source.Prgc, "prgc:" + j.optString("event"), j.text("event_name") ?: tr("Club game"), j.text("label"),
                j.getString("title"), j.text("console_short") ?: j.text("console"),
                j.optInt("retroachievements_console_id"), j.optInt("retroachievements_id"),
                web(j.text("cover")), time(j.text("ends")),
                detail = listOfNotNull(
                    if (j.isNull("hltb_hours")) null else tr("about {0} h long", number(j.optDouble("hltb_hours"))),
                    j.optInt("beaten").takeIf { it > 0 }?.let { tr("beaten by {0}", it) },
                    if (j.isNull("rating")) null else tr("rated {0}", number(j.optDouble("rating"))),
                ).joinToString(" · ").ifEmpty { null },
                more = when (vote?.text("status")) {
                    "not_open" -> if (opens > 0) tr("Vote for the next one from {0}", day(opens)) else null
                    "open" -> if (closes > 0) tr("Voting for the next one until {0}", day(closes)) else null
                    else -> null
                },
                page = web(j.text("page")) ?: Source.Prgc.page,
            )
        }
    }

    private fun number(d: Double): String = String.format(Lang.locale, "%.1f", d).removeSuffix(".0").removeSuffix(",0")

    // ---- retroshelf ----

    private fun shelf(html: String): List<Pick> {
        val clubs = PageData(html).objects { "memberCount" in it && "name" in it && "slug" in it }
        // The page always has clubs: none found means it changed.
        if (clubs.isEmpty()) error("no clubs in the page")
        return clubs.distinctBy { it["slug"] }.map { c ->
            val slug = c["slug"].toString()
            val members = (c["memberCount"] as? Double)?.toInt() ?: 0
            val people = if (members == 1) tr("1 member") else tr("{0} members", members)
            val pick = c["runningPick"] as? Map<*, *>
            val game = pick?.get("game") as? Map<*, *>
            val title = (game?.get("name") as? String)?.ifBlank { null }
            val name = c["name"].toString()
            Pick(
                Source.Shelf, "shelf:$slug", name,
                period = if (title == null) null
                else listOfNotNull((pick?.get("series") as? Map<*, *>)?.get("name") as? String, pick?.get("label") as? String).joinToString(" · ").ifBlank { null },
                title = title,
                cover = web(game?.get("coverImageUrl") as? String),
                // Its last day counts whole.
                ends = (pick?.get("endOn") as? String)
                    ?.let { runCatching { LocalDate.parse(it.take(10)).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull() } ?: 0,
                detail = listOfNotNull(
                    if (title == null) null else (pick?.get("playingCount") as? Double)?.toInt()?.let { tr("{0} playing", it) },
                    (pick?.get("finishedCount") as? Double)?.toInt()?.takeIf { it > 0 }?.let { tr("{0} finished", it) },
                    people,
                ).joinToString(" · "),
                more = if (title == null) (c["about"] as? String)?.replace(Regex("\\s+"), " ")?.trim()?.ifEmpty { null }
                else (pick?.get("alsoCounts") as? List<*>).orEmpty().mapNotNull { (it as? Map<*, *>)?.get("name") as? String }
                    .takeIf { it.isNotEmpty() }?.let { tr("Also counts: ") + it.joinToString(", ") },
                page = "$SHELF/clubs/" + slug.filter { it.isLetterOrDigit() || it == '-' || it == '_' },
            )
        }.sortedBy { it.title == null }
    }
}

/**
 * The data a server-rendered page carries for its own scripts, as
 * JavaScript values: `$R[3]={name:"…",n:8,at:new Date("…"),old:$R[1]}`,
 * where `$R[n]` names a value to use it again later. Only reads the values;
 * nothing is run.
 */
internal class PageData(private val t: String) {
    private val named = HashMap<Int, Any?>()
    private var i = 0

    private class Unreadable : Exception()

    /** Every object in the page that [wanted] accepts, in order. */
    fun objects(wanted: (Map<String, Any?>) -> Boolean): List<Map<String, Any?>> {
        val found = mutableListOf<Map<String, Any?>>()
        val start = Regex("""\${'$'}R\[\d+]=\{""")
        var at = 0
        while (true) {
            val m = start.find(t, at) ?: return found
            i = m.range.first
            at = m.range.last + 1
            // Something that isn't plain data (a function): on to the objects inside it.
            val v = try { value(0) } catch (e: Unreadable) { continue }
            @Suppress("UNCHECKED_CAST")
            (v as? Map<String, Any?>)?.takeIf(wanted)?.let { found += it; at = i }
        }
    }

    private fun peek(): Char = if (i < t.length) t[i] else throw Unreadable()
    private fun eat(s: String): Boolean = t.startsWith(s, i).also { if (it) i += s.length }
    private fun need(s: String) { if (!eat(s)) throw Unreadable() }

    private fun value(depth: Int): Any? {
        if (depth > 60) throw Unreadable()
        if (eat("\$R[")) {
            val from = i
            while (peek().isDigit()) i++
            val n = t.substring(from, i).toIntOrNull() ?: throw Unreadable()
            need("]")
            if (!eat("=")) return named[n]
            return value(depth + 1).also { named[n] = it }
        }
        if (eat("{")) {
            val o = LinkedHashMap<String, Any?>()
            while (!eat("}")) {
                val k = if (peek() == '"') string() else {
                    val from = i
                    while (peek().isLetterOrDigit() || peek() == '_' || peek() == '$') i++
                    t.substring(from, i)
                }
                need(":")
                o[k] = value(depth + 1)
                if (!eat(",") && peek() != '}') throw Unreadable()
            }
            return o
        }
        if (eat("[")) {
            val l = mutableListOf<Any?>()
            while (!eat("]")) {
                l += value(depth + 1)
                if (!eat(",") && peek() != ']') throw Unreadable()
            }
            return l
        }
        if (peek() == '"') return string()
        if (eat("new Date(")) return string().also { need(")") }
        if (eat("!0")) return true
        if (eat("!1")) return false
        if (eat("null") || eat("void 0")) return null
        val from = i
        while (peek() in "-+.eE0123456789") i++
        return t.substring(from, i).toDoubleOrNull() ?: throw Unreadable()
    }

    private fun string(): String {
        need("\"")
        val o = StringBuilder()
        while (true) {
            val c = peek()
            i++
            if (c == '"') return o.toString()
            if (c != '\\') { o.append(c); continue }
            val e = peek()
            i++
            when (e) {
                'n' -> o.append('\n')
                't' -> o.append('\t')
                'r' -> o.append('\r')
                'u', 'x' -> {
                    val n = if (e == 'u') 4 else 2
                    if (i + n > t.length) throw Unreadable()
                    o.append((t.substring(i, i + n).toIntOrNull(16) ?: throw Unreadable()).toChar())
                    i += n
                }
                else -> o.append(e)
            }
        }
    }
}
