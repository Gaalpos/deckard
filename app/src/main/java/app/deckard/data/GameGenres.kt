package app.deckard.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Each played game's genre, for the stats: ES-DE's when it has scraped it, else
 * RetroAchievements'. Kept in a file; one not found is asked for again after a week.
 */
class GameGenres(context: Context) {
    private val file = File(context.filesDir, "genres.json")

    /** Path → genre ("" when nobody knew it) and when. */
    private val saved: MutableMap<String, Pair<String, Long>> by lazy {
        runCatching {
            val j = JSONObject(file.readText())
            j.keys().asSequence().associateWith { k -> j.getJSONObject(k).let { it.optString("g") to it.optLong("t") } }.toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    /** What's known now, without looking anything up. */
    suspend fun known(): Map<String, String> = withContext(Dispatchers.IO) { saved.filterValues { it.first.isNotEmpty() }.mapValues { it.value.first } }

    /** Looks up the ones of [games] that aren't known yet; [ask]: RetroAchievements' answer, null when it couldn't be asked. */
    suspend fun find(games: List<Game>, gamelistsDir: String?, folders: Map<String, String>, ask: suspend (Game) -> Result<String?>?): Map<String, String> {
        val now = System.currentTimeMillis()
        val missing = withContext(Dispatchers.IO) {
            games.filter { g -> saved[g.path].let { it == null || it.first.isEmpty() && now - it.second > 7L * 24 * 3600 * 1000 } }
        }
        if (missing.isNotEmpty()) withContext(Dispatchers.IO) {
            missing.groupBy { it.systemId }.forEach { (system, list) ->
                val folder = folders[system]
                val esDe = if (gamelistsDir != null && folder != null) fromGamelist(File(gamelistsDir, "${File(folder).name}/gamelist.xml"), folder) else emptyMap()
                list.forEach { g ->
                    esDe[g.path]?.let { saved[g.path] = it to now; return@forEach }
                    val r = ask(g) ?: return@forEach
                    // No connection: asked again next time.
                    r.onSuccess { saved[g.path] = tidy(it.orEmpty()) to now }
                }
            }
            write()
        }
        return known()
    }

    private fun write() {
        runCatching {
            val j = JSONObject()
            saved.forEach { (k, v) -> j.put(k, JSONObject().put("g", v.first).put("t", v.second)) }
            val tmp = File(file.path + ".tmp")
            tmp.writeText(j.toString())
            tmp.renameTo(file)
        }
    }

    companion object {
        /** The first of several ("Action, Platformer" → "Action"), so a game's time counts once. */
        fun tidy(s: String): String = s.split(',', ';', '/').firstOrNull { it.isNotBlank() }?.trim().orEmpty()

        fun fromGamelist(xml: File, folder: String): Map<String, String> {
            val text = runCatching { if (xml.isFile) xml.readText() else "" }.getOrDefault("")
            val out = mutableMapOf<String, String>()
            Regex("""<game\b[^>]*>(.*?)</game>""", RegexOption.DOT_MATCHES_ALL).findAll(text).forEach { m ->
                fun tag(t: String) = Regex("<$t>(.*?)</$t>", RegexOption.DOT_MATCHES_ALL).find(m.groupValues[1])?.groupValues?.get(1)
                    ?.replace("&lt;", "<")?.replace("&gt;", ">")?.replace("&quot;", "\"")?.replace("&apos;", "'")?.replace("&amp;", "&")?.trim()
                val genre = tidy(tag("genre").orEmpty())
                val path = tag("path") ?: return@forEach
                if (genre.isNotEmpty()) out[folder + "/" + path.removePrefix("./")] = genre
            }
            return out
        }
    }
}
