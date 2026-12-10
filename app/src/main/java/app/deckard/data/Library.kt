package app.deckard.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One game file (or the .m3u/.cue that stands for a multi-file game). */
data class Game(
    val path: String,
    val systemId: String,
    /** Display name: the file name without extension or tags like (USA) [!]. */
    val title: String,
    /** The tags that were removed from the name, e.g. "USA, Rev 1". */
    val tags: String,
    val size: Long,
) {
    val file: File get() = File(path)
    /** File name without extension: how ES-DE names a game's media files. */
    val baseName: String get() = file.nameWithoutExtension
}

/** A system that has games in the ROM folder. */
data class SystemGames(val system: GameSystem, val folder: String, val games: List<Game>)

data class ScanProgress(val done: Int, val total: Int, val current: String, val games: Int)

/**
 * The game library: found by scanning the ROM folder, saved between launches
 * as plain lines (quick to read at every start; the JSON it used to be is
 * still read once).
 */
class Library(context: Context) {
    private val cache = File(context.filesDir, "library.txt")
    private val oldCache = File(context.filesDir, "library.json")

    /** Folders inside a system folder that never hold games. */
    private val skipDirs = setOf(
        "media", "images", "image", "videos", "video", "snap", "snaps", "manuals", "downloaded_media",
        "bios", "saves", "save", "states", "screenshots", "covers", "boxart", "box2d", "box3d",
        "marquees", "wheel", "titles", "imgs", ".git",
    )

    /** BIOS archives that sit next to arcade games but aren't games. */
    private val biosFiles = setOf(
        "neogeo.zip", "pgm.zip", "qsound.zip", "decocass.zip", "isgsm.zip", "skns.zip",
        "stvbios.zip", "nmk004.zip", "ym2608.zip", "cchip.zip", "bubsys.zip", "namcoc69.zip",
    )

    /** The saved library; null when there's none yet. */
    fun load(): List<SystemGames>? = loadLines() ?: loadJson()

    /**
     * library.txt: a "S", system id and folder line starts each system, then
     * one line per game: path in the folder, title, tags, size. Tab-separated,
     * with tabs, line breaks and backslashes escaped.
     */
    private fun loadLines(): List<SystemGames>? = runCatching {
        if (!cache.isFile) return null
        val out = mutableListOf<SystemGames>()
        var sys: GameSystem? = null
        var folder = ""
        var games = ArrayList<Game>()
        fun flush() { sys?.let { out += SystemGames(it, folder, games) } }
        cache.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                val f = split(line)
                when {
                    f.size == 3 && f[0] == "S" -> {
                        flush()
                        sys = Systems.byId(f[1]); folder = f[2]; games = ArrayList()
                    }
                    f.size == 4 && sys != null -> games += Game("$folder/${f[0]}", sys!!.id, f[1], f[2], f[3].toLongOrNull() ?: 0)
                }
            }
        }
        flush()
        out
    }.getOrNull()

    private fun split(line: String): List<String> {
        val out = ArrayList<String>(4)
        val b = StringBuilder()
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && i + 1 < line.length -> { b.append(when (line[i + 1]) { 't' -> '\t'; 'n' -> '\n'; else -> line[i + 1] }); i++ }
                c == '\t' -> { out += b.toString(); b.setLength(0) }
                else -> b.append(c)
            }
            i++
        }
        out += b.toString()
        return out
    }

    private fun esc(s: String) = if (s.none { it == '\t' || it == '\n' || it == '\\' }) s
        else s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

    /** The JSON library from before 0.11, saved again as lines. */
    private fun loadJson(): List<SystemGames>? = runCatching {
        if (!oldCache.isFile) return null
        val cache = oldCache
        val root = JSONObject(cache.readText())
        val out = mutableListOf<SystemGames>()
        val systems = root.getJSONArray("systems")
        for (i in 0 until systems.length()) {
            val s = systems.getJSONObject(i)
            val sys = Systems.byId(s.getString("id")) ?: continue
            val folder = s.getString("folder")
            val arr = s.getJSONArray("games")
            val games = (0 until arr.length()).map { j ->
                val g = arr.getJSONObject(j)
                Game(
                    path = "$folder/${g.getString("p")}",
                    systemId = sys.id,
                    title = g.getString("n"),
                    tags = g.optString("t"),
                    size = g.optLong("s"),
                )
            }
            out += SystemGames(sys, folder, games)
        }
        runCatching { writeLines(out); oldCache.delete() }
        out
    }.getOrNull()

    @Suppress("UNUSED_PARAMETER")
    private fun save(root: String, list: List<SystemGames>) = writeLines(list)

    private fun writeLines(list: List<SystemGames>) {
        val tmp = File(cache.path + ".tmp")
        tmp.bufferedWriter().use { w ->
            list.forEach { sg ->
                w.append("S\t").append(esc(sg.system.id)).append('\t').append(esc(sg.folder)).append('\n')
                sg.games.forEach { g ->
                    w.append(esc(g.path.removePrefix(sg.folder + "/"))).append('\t').append(esc(g.title)).append('\t')
                        .append(esc(g.tags)).append('\t').append(g.size.toString()).append('\n')
                }
            }
        }
        tmp.renameTo(cache)
    }

    /**
     * Scans every known system folder under [root] and saves the result.
     * Systems with no games are left out; the list is in catalog order.
     */
    suspend fun scan(root: String, onProgress: (ScanProgress) -> Unit = {}): List<SystemGames> = withContext(Dispatchers.IO) {
        val folders = File(root).listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.mapNotNull { dir -> Systems.forFolder(dir.name)?.let { it to dir } }
            .orEmpty()
        val order = Systems.all.withIndex().associate { it.value.id to it.index }
        val result = mutableListOf<SystemGames>()
        var count = 0
        folders.forEachIndexed { i, (sys, dir) ->
            onProgress(ScanProgress(i, folders.size, sys.name, count))
            val games = scanSystem(sys, dir)
            count += games.size
            if (games.isNotEmpty()) result += SystemGames(sys, dir.path, games)
        }
        onProgress(ScanProgress(folders.size, folders.size, "", count))
        val sorted = result.sortedBy { order[it.system.id] ?: Int.MAX_VALUE }
        save(root, sorted)
        sorted
    }

    private fun scanSystem(sys: GameSystem, dir: File): List<Game> {
        val games = mutableListOf<Game>()
        fun walk(d: File, depth: Int) {
            val files = d.listFiles() ?: return
            // Files an .m3u, .cue or .gdi in this folder points to are parts of
            // that game, not games of their own.
            val parts = mutableSetOf<String>()
            files.filter { it.isFile }.forEach { f ->
                when (f.extension.lowercase()) {
                    "m3u" -> parts += m3uParts(f)
                    "cue" -> parts += cueParts(f)
                    "gdi" -> parts += gdiParts(f)
                }
            }
            files.sortedBy { it.name.lowercase() }.forEach { f ->
                val name = f.name
                if (name.startsWith(".")) return@forEach
                if (f.isDirectory) {
                    if (depth < 4 && name.lowercase() !in skipDirs) walk(f, depth + 1)
                    return@forEach
                }
                val ext = f.extension.lowercase()
                if (ext !in sys.exts) return@forEach
                if (name.lowercase() in parts) return@forEach
                if (name.lowercase() in biosFiles) return@forEach
                val (title, tags) = cleanName(f.nameWithoutExtension)
                games += Game(f.path, sys.id, title, tags, f.length())
            }
        }
        walk(dir, 0)
        return games.sortedBy { it.title.lowercase() }
    }

    private fun m3uParts(f: File): List<String> = runCatching {
        f.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.substringAfterLast('/').substringAfterLast('\\').lowercase() }
    }.getOrDefault(emptyList())

    private fun cueParts(f: File): List<String> = runCatching {
        if (f.length() > 64_000) return emptyList()
        Regex("""FILE\s+"([^"]+)"""", RegexOption.IGNORE_CASE).findAll(f.readText())
            .map { it.groupValues[1].substringAfterLast('/').substringAfterLast('\\').lowercase() }.toList()
    }.getOrDefault(emptyList())

    private fun gdiParts(f: File): List<String> = runCatching {
        f.readLines().drop(1).mapNotNull { line ->
            line.trim().split(Regex("\\s+")).getOrNull(4)?.trim('"')?.lowercase()
        }
    }.getOrDefault(emptyList())

    companion object {
        /** "Super Mario World (USA) [!]" → ("Super Mario World", "USA, !"). */
        fun cleanName(raw: String): Pair<String, String> {
            val tags = Regex("""[(\[]([^)\]]*)[)\]]""").findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
            val title = raw.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "").replace('_', ' ').trim()
            return (title.ifEmpty { raw }) to tags.joinToString(", ")
        }
    }
}
