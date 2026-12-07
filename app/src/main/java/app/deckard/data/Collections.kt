package app.deckard.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A custom collection: a named list of games (by path) from any system. */
data class GameCollection(val id: String, val name: String, val games: List<String>)

/** Favorites and custom collections, saved as JSON in the app's files. */
data class CollectionsData(
    val favorites: List<String> = emptyList(),
    val custom: List<GameCollection> = emptyList(),
    /** ES-DE's favorites and collections were imported once already. */
    val esDeImported: Boolean = false,
)

class Collections(context: Context) {
    private val file = File(context.filesDir, "collections.json")

    fun load(): CollectionsData = runCatching {
        if (!file.isFile) return CollectionsData()
        val j = JSONObject(file.readText())
        CollectionsData(
            favorites = j.optJSONArray("favorites").strings(),
            custom = j.optJSONArray("custom")?.let { arr ->
                (0 until arr.length()).map { i ->
                    val c = arr.getJSONObject(i)
                    GameCollection(c.getString("id"), c.getString("name"), c.optJSONArray("games").strings())
                }
            }.orEmpty(),
            esDeImported = j.optBoolean("esDeImported"),
        )
    }.getOrDefault(CollectionsData())

    fun save(d: CollectionsData) {
        val j = JSONObject()
            .put("favorites", JSONArray(d.favorites))
            .put("custom", JSONArray(d.custom.map { c -> JSONObject().put("id", c.id).put("name", c.name).put("games", JSONArray(c.games)) }))
            .put("esDeImported", d.esDeImported)
        val tmp = File(file.path + ".tmp")
        tmp.writeText(j.toString())
        tmp.renameTo(file)
    }

    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }

    companion object {
        /**
         * ES-DE's favorites (gamelists/<system>/gamelist.xml, <favorite>true</favorite>)
         * as full ROM paths, for the systems in [systems].
         */
        fun esDeFavorites(gamelistsDir: String?, systems: List<SystemGames>): List<String> {
            val dir = gamelistsDir?.let(::File) ?: return emptyList()
            val out = mutableListOf<String>()
            systems.forEach { sg ->
                val xml = File(dir, "${File(sg.folder).name}/gamelist.xml").takeIf { it.isFile } ?: return@forEach
                val text = runCatching { xml.readText() }.getOrNull() ?: return@forEach
                Regex("""<game\b[^>]*>(.*?)</game>""", RegexOption.DOT_MATCHES_ALL).findAll(text).forEach { m ->
                    val body = m.groupValues[1]
                    if (!Regex("""<favorite>\s*true\s*</favorite>""").containsMatchIn(body)) return@forEach
                    val path = Regex("""<path>(.*?)</path>""", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1) ?: return@forEach
                    out += sg.folder + "/" + unescape(path.trim()).removePrefix("./")
                }
            }
            return out
        }

        /**
         * ES-DE's custom collections (collections/custom-<name>.cfg, one ROM per
         * line, starting with %ROMPATH%) as Deckard collections.
         */
        fun esDeCustom(collectionsDir: String?, romRoot: String?): List<GameCollection> {
            val dir = collectionsDir?.let(::File) ?: return emptyList()
            val root = romRoot ?: return emptyList()
            return dir.listFiles { f -> f.isFile && f.name.startsWith("custom-") && f.name.endsWith(".cfg") }.orEmpty()
                .sortedBy { it.name.lowercase() }
                .map { f ->
                    val name = f.name.removePrefix("custom-").removeSuffix(".cfg")
                    val games = runCatching { f.readLines() }.getOrDefault(emptyList())
                        .map { it.trim() }.filter { it.isNotEmpty() }
                        .map { it.replace("%ROMPATH%", root).replace("\\", "/") }
                    GameCollection(newId(), name, games)
                }
        }

        fun newId(): String = java.util.UUID.randomUUID().toString().take(8)

        private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            .replace("&apos;", "'").replace("&amp;", "&")
    }
}
