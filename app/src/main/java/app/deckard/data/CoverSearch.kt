package app.deckard.data

import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A picture that could be a game's cover: where it is, where it's from and what it shows. */
data class CoverCandidate(val url: String, val source: String, val label: String)

/**
 * Looks for covers in more places than the automatic download: every
 * libretro-thumbnails name close to the game's (box art, title screen and
 * in-game shot), and Wikipedia's articles about it. RetroAchievements'
 * pictures come from [RaApi.game].
 */
class CoverSearch(private val artwork: Artwork) {

    /** Box art for the names closest to [query], best first, then the closest one's title screen and in-game shot. */
    suspend fun libretro(systemId: String, query: String, rawName: String): List<CoverCandidate> = withContext(Dispatchers.IO) {
        val repo = Artwork.repos[systemId] ?: return@withContext emptyList()
        val names = artwork.thumbNames(repo) ?: return@withContext emptyList()
        val boxarts = names[Artwork.BOXARTS].orEmpty()
        val exact = Artwork.safeName(rawName)
        val ranked = rank(boxarts, query, exact).take(12)
        val out = ranked.map { CoverCandidate(artwork.thumbUrl(repo, Artwork.BOXARTS, it), "libretro-thumbnails", tr("Box art · {0}", it)) }.toMutableList()
        // The best name's other pictures, when the collection has them.
        val best = ranked.firstOrNull() ?: rank(names[Artwork.TITLES].orEmpty(), query, exact).firstOrNull()
        if (best != null) {
            if (best in names[Artwork.TITLES].orEmpty()) out += CoverCandidate(artwork.thumbUrl(repo, Artwork.TITLES, best), "libretro-thumbnails", tr("Title screen · {0}", best))
            if (best in names[Artwork.SNAPS].orEmpty()) out += CoverCandidate(artwork.thumbUrl(repo, Artwork.SNAPS, best), "libretro-thumbnails", tr("In game · {0}", best))
        }
        out
    }

    /** Names sharing the most words with [query]; the ROM's own name first. */
    private fun rank(names: List<String>, query: String, exact: String): List<String> {
        val want = words(query)
        if (want.isEmpty()) return emptyList()
        return names.asSequence()
            .map { n ->
                val have = words(Library.cleanName(n).first)
                val shared = have.count { it in want }
                val score = if (n.equals(exact, ignoreCase = true)) 10.0
                else shared.toDouble() / (want.size + have.size - shared).coerceAtLeast(1)
                n to score
            }
            .filter { it.second >= 0.34 }
            .sortedByDescending { it.second }
            .map { it.first }
            .toList()
    }

    /** "Legend of Zelda, The - A Link to the Past" → {legend, zelda, link, past} (small words left out). */
    private fun words(s: String): Set<String> =
        s.lowercase().replace('&', ' ').replace('_', ' ')
            .split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() && it !in small }.toSet()

    private val small = setOf("the", "a", "an", "of", "and", "to", "in", "on", "for", "de", "la", "le", "no")

    /** The lead picture of Wikipedia's articles for [query] on [systemName] (usually the box), best match first. */
    suspend fun wikipedia(query: String, systemName: String?): List<CoverCandidate> = withContext(Dispatchers.IO) {
        val q = listOfNotNull(query, systemName, "video game").joinToString(" ")
        val url = "https://en.wikipedia.org/w/api.php?action=query&format=json&generator=search&gsrlimit=8" +
            "&prop=pageimages&piprop=thumbnail&pithumbsize=600&pilicense=any&gsrsearch=" + URLEncoder.encode(q, "UTF-8")
        val body = runCatching { get(url) }.getOrNull() ?: return@withContext emptyList()
        val pages = runCatching { JSONObject(body).getJSONObject("query").getJSONObject("pages") }.getOrNull() ?: return@withContext emptyList()
        pages.keys().asSequence().mapNotNull { k -> pages.optJSONObject(k) }
            .sortedBy { it.optInt("index", 99) }
            .mapNotNull { p ->
                val src = p.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val title = p.optString("title")
                // Logos and maps aren't covers, and lists and the console's own article show the console.
                if (src.endsWith(".svg.png", ignoreCase = true) || title.startsWith("List of") || title.equals(systemName, ignoreCase = true)) return@mapNotNull null
                CoverCandidate(src, "Wikipedia", title)
            }.toList()
    }

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", Artwork.USER_AGENT)
        return try {
            if (c.responseCode != 200) null else c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }
}
