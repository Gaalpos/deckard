package app.deckard.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What a shelf on the profile shows. */
enum class ShelfKind { Games, Recent, MostPlayed, Stats, Unlocks, Awards, Following, Screenshots }

/** A shelf: [id] is its kind's name, or "g…" for one of games you pick ([games], under [title]). */
data class ProfileShelf(val id: String, val kind: ShelfKind, val shown: Boolean = true, val title: String = "", val games: List<String> = emptyList())

/** The picture: RetroAchievements', a game's cover ("game:<path>"), or the name's first letter. */
data class ProfilePage(
    val name: String = "",
    val line: String = "",
    val picture: String = PICTURE_AUTO,
    val shelves: List<ProfileShelf> = DEFAULT,
    /** Its own, made up once and tied to nothing: what an online profile would go by one day. */
    val id: String = java.util.UUID.randomUUID().toString(),
    /** Last changed (ms, UTC). */
    val changed: Long = 0,
) {
    fun shelf(id: String) = shelves.firstOrNull { it.id == id }

    fun with(shelf: ProfileShelf) = copy(shelves = if (shelf(shelf.id) == null) listOf(shelf) + shelves else shelves.map { if (it.id == shelf.id) shelf else it })

    fun json(): JSONObject = JSONObject().put("v", 1).put("id", id).put("changed", changed).put("name", name).put("line", line).put("picture", picture)
        .put("shelves", JSONArray(shelves.map { s ->
            JSONObject().put("id", s.id).put("kind", s.kind.name).put("shown", s.shown).put("title", s.title).put("games", JSONArray(s.games))
        }))

    companion object {
        const val FILE = "profile.json"
        const val PICTURE_AUTO = "auto"
        const val PICTURE_LETTER = "letter"
        const val PICTURE_GAME = "game:"
        const val FAVORITES_SHELF = "g-favorites"
        /** Shelves of picked games, at most. */
        const val MOST_GAME_SHELVES = 6

        val DEFAULT = listOf(ProfileShelf(FAVORITES_SHELF, ShelfKind.Games)) +
            listOf(ShelfKind.Stats, ShelfKind.Recent, ShelfKind.Unlocks, ShelfKind.Following, ShelfKind.MostPlayed, ShelfKind.Awards, ShelfKind.Screenshots)
                .map { ProfileShelf(it.name, it) }

        fun of(j: JSONObject): ProfilePage {
            val a = j.optJSONArray("shelves") ?: JSONArray()
            val kept = (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val kind = ShelfKind.entries.firstOrNull { it.name == o.optString("kind") } ?: return@mapNotNull null
                val games = o.optJSONArray("games") ?: JSONArray()
                ProfileShelf(o.optString("id"), kind, o.optBoolean("shown", true), o.optString("title"), (0 until games.length()).map { games.getString(it) })
            }.distinctBy { it.id }
            // Kinds a later version added go at the end.
            val new = DEFAULT.filter { d -> d.kind != ShelfKind.Games && kept.none { it.kind == d.kind } }
            return ProfilePage(j.optString("name"), j.optString("line"), j.optString("picture").ifEmpty { PICTURE_AUTO }, kept + new,
                j.optString("id").ifEmpty { java.util.UUID.randomUUID().toString() }, j.optLong("changed"))
        }

        fun load(c: Context): ProfilePage = runCatching { of(JSONObject(File(c.filesDir, FILE).readText())) }.getOrDefault(ProfilePage())

        fun save(c: Context, p: ProfilePage) {
            runCatching {
                val f = File(c.filesDir, FILE)
                val tmp = File(f.path + ".tmp")
                tmp.writeText(p.json().toString())
                tmp.renameTo(f)
            }
        }
    }
}
