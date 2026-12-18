package app.deckard.data

import android.content.Context
import android.util.JsonReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Progress of an artwork download. */
data class ArtProgress(val system: String, val done: Int, val total: Int, val found: Int)

/**
 * Game artwork. Covers come from three places, laid out the same way
 * (<media>/<system folder>/covers/<path in the system folder>.png):
 *  - covers picked by hand (a game's Options → Find a cover), before anything else;
 *  - ES-DE's downloaded_media folder, when ES-DE scraped this library;
 *  - Deckard's own media folder, filled from the libretro-thumbnails
 *    collection (no account needed; matched by No-Intro file name).
 */
class Artwork(private val context: Context) {
    /** Deckard's downloaded artwork, removed with the app. */
    val ownDir: File get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "media")

    /** ES-DE media types that work as a cover, best first. */
    private val coverTypes = listOf("covers", "3dboxes", "miniatures", "titlescreens", "screenshots")

    /**
     * Covers for one system: lowercase path in the system folder without its
     * extension → image file. [preferOwn] puts Deckard's downloads before ES-DE's.
     */
    fun index(sg: SystemGames, esdeMedia: String?, preferOwn: Boolean): Map<String, File> {
        val folder = File(sg.folder).name
        val es = esdeMedia?.let { dir -> coverTypes.map { File(dir, "$folder/$it") } }.orEmpty()
        val own = listOf(File(ownDir, "${sg.system.id}/covers"))
        val dirs = listOf(pickedDir(sg.system.id)) + if (preferOwn) own + es else es + own
        val out = HashMap<String, File>()
        // Later folders only fill gaps, so walk them from last to first and let earlier ones overwrite.
        dirs.asReversed().forEach { dir -> collect(dir, "", out) }
        return out
    }

    private fun collect(dir: File, prefix: String, out: MutableMap<String, File>) {
        val names = dir.list() ?: return
        names.forEach { name ->
            val dot = name.lastIndexOf('.')
            // An image by its name: no need to ask the storage what it is (slow on shared storage, one file at a time).
            if (dot > 0 && name.substring(dot + 1).lowercase() in imageExts) {
                out["$prefix${name.substring(0, dot)}".lowercase()] = File(dir, name)
            } else {
                val f = File(dir, name)
                if (f.isDirectory) collect(f, "$prefix$name/", out)
            }
        }
    }

    // ---- the index between launches ----

    private val indexFile get() = File(context.filesDir, "covers.txt")

    /**
     * The last cover index (system id → key → image), so covers show at once
     * on start while the folders are looked at again. Null when there's none.
     */
    fun loadIndex(): Map<String, Map<String, File>>? = runCatching {
        val f = indexFile
        if (!f.isFile) return null
        val out = HashMap<String, Map<String, File>>()
        var system: String? = null
        var map = HashMap<String, File>()
        f.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                val tab = line.indexOf('\t')
                if (tab < 0) return@forEach
                if (line.startsWith("S\t")) {
                    system?.let { out[it] = map }
                    system = line.substring(2); map = HashMap()
                } else map[line.substring(0, tab)] = File(line.substring(tab + 1))
            }
        }
        system?.let { out[it] = map }
        out
    }.getOrNull()

    /** Saves [index] for the next start. Keys and paths with a tab or line break are left out. */
    fun saveIndex(index: Map<String, Map<String, File>>) {
        runCatching {
            val tmp = File(indexFile.path + ".tmp")
            tmp.bufferedWriter().use { w ->
                index.forEach { (system, map) ->
                    w.append("S\t").append(system).append('\n')
                    map.forEach { (k, file) ->
                        val p = file.path
                        if ('\t' in k || '\n' in k || '\n' in p) return@forEach
                        w.append(k).append('\t').append(p).append('\n')
                    }
                }
            }
            tmp.renameTo(indexFile)
        }
    }

    /** Forgets the saved index (artwork turned off, or the source changed). */
    fun clearIndex() { indexFile.delete() }

    /** The key a game's cover is filed under in [index]. */
    fun key(game: Game, sg: SystemGames): String =
        game.path.removePrefix(sg.folder + "/").substringBeforeLast('.').lowercase()

    // ---- downloading ----

    /** Whether Deckard can download artwork for this system. */
    fun canDownload(systemId: String) = repos.containsKey(systemId) || systemId == "droiddeck"

    /**
     * Downloads covers for the games in [games] (all of one system) that have
     * none yet. Returns how many were found.
     */
    suspend fun download(
        sg: SystemGames,
        games: List<Game>,
        onProgress: (done: Int, found: Int) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        if (sg.system.id == "droiddeck") return@withContext steamCovers(sg, games, onProgress)
        val repo = repos[sg.system.id] ?: return@withContext 0
        val names = boxartNames(repo)
        val matcher = names?.let { Matcher(it) }
        val gate = Semaphore(6)
        var done = 0
        var found = 0
        coroutineScope {
            games.map { g ->
                async {
                    gate.withPermit {
                        ensureActive()
                        val raw = g.file.nameWithoutExtension
                        // With the collection's file list, pick the best name; without it, try the file's own name.
                        val name = if (matcher != null) matcher.best(raw, g.title, g.tags) else safeName(raw)
                        val ok = name != null && fetch(repo, name, ownFile(sg, g))
                        synchronized(this@Artwork) {
                            done++
                            if (ok) found++
                            onProgress(done, found)
                        }
                    }
                }
            }.awaitAll()
        }
        found
    }

    // ---- covers picked by hand ----

    private fun pickedDir(systemId: String) = File(ownDir, "$systemId/picked")

    /** The cover picked for [g], if there is one. */
    fun picked(sg: SystemGames, g: Game): File? {
        val rel = g.path.removePrefix(sg.folder + "/").substringBeforeLast('.')
        return imageExts.map { File(pickedDir(sg.system.id), "$rel.$it") }.firstOrNull { it.isFile }
    }

    /** Saves the picture at [url] as [g]'s cover, in place of any other. False when it couldn't be downloaded. */
    suspend fun pick(sg: SystemGames, g: Game, url: String): Boolean = withContext(Dispatchers.IO) {
        val rel = g.path.removePrefix(sg.folder + "/").substringBeforeLast('.')
        val tmp = File(pickedDir(sg.system.id), "$rel.part")
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", USER_AGENT)
            try {
                if (c.responseCode != 200) return@withContext false
                tmp.parentFile?.mkdirs()
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            } finally {
                c.disconnect()
            }
            // What the bytes are, not what the address says.
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(tmp.path, o)
            val ext = when (o.outMimeType) {
                "image/png" -> "png"
                "image/jpeg" -> "jpg"
                "image/webp" -> "webp"
                else -> { tmp.delete(); return@withContext false }
            }
            unpick(sg, g)
            tmp.renameTo(File(pickedDir(sg.system.id), "$rel.$ext"))
        }.getOrElse { tmp.delete(); false }
    }

    /** Back to the cover found by itself. */
    fun unpick(sg: SystemGames, g: Game) {
        val rel = g.path.removePrefix(sg.folder + "/").substringBeforeLast('.')
        imageExts.forEach { File(pickedDir(sg.system.id), "$rel.$it").delete() }
    }

    private fun ownFile(sg: SystemGames, g: Game): File {
        val rel = g.path.removePrefix(sg.folder + "/").substringBeforeLast('.')
        return File(ownDir, "${sg.system.id}/covers/$rel.png")
    }

    /**
     * DroidDeck's Steam games: Steam's own portrait cover for the app id in
     * each .steam file. Other stores' games (and added games) have no public cover by id.
     */
    private suspend fun steamCovers(sg: SystemGames, games: List<Game>, onProgress: (Int, Int) -> Unit): Int = coroutineScope {
        val gate = Semaphore(6)
        var done = 0
        var found = 0
        games.map { g ->
            async {
                gate.withPermit {
                    ensureActive()
                    val id = if (g.file.extension.lowercase() == "steam")
                        runCatching { g.file.readText().trim().toLong() }.getOrNull()?.takeIf { it in 1..0xFFFFFFFFL }
                    else null
                    val base = "https://cdn.cloudflare.steamstatic.com/steam/apps/$id"
                    val ok = id != null && listOf("library_600x900_2x.jpg", "library_600x900.jpg", "header.jpg")
                        .any { fetchUrl("$base/$it", ownFile(sg, g)) }
                    synchronized(this@Artwork) {
                        done++
                        if (ok) found++
                        onProgress(done, found)
                    }
                }
            }
        }.awaitAll()
        found
    }

    private fun fetch(repo: String, name: String, to: File): Boolean {
        val path = "Named_Boxarts/" + URLEncoder.encode("$name.png", "UTF-8").replace("+", "%20")
        return fetchUrl("https://raw.githubusercontent.com/libretro-thumbnails/$repo/master/$path", to)
    }

    private fun fetchUrl(url: String, to: File): Boolean = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "Deckard")
        try {
            if (c.responseCode != 200) return false
            to.parentFile?.mkdirs()
            val tmp = File(to.path + ".part")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.length() > 0 && tmp.renameTo(to)
        } finally {
            c.disconnect()
        }
    }.getOrDefault(false)

    /**
     * The collection's box art names for [repo] (without ".png"), from
     * GitHub's file list. Kept for a month; null when it can't be loaded.
     */
    private fun boxartNames(repo: String): List<String>? = thumbNames(repo)?.get(BOXARTS)

    /**
     * The collection's names for [repo] in each of its folders ([BOXARTS],
     * [TITLES], [SNAPS]), without ".png". Kept for a month; null when they
     * can't be loaded.
     */
    fun thumbNames(repo: String): Map<String, List<String>>? {
        val folders = listOf(BOXARTS, TITLES, SNAPS)
        // Box art keeps its old file name, so a list loaded before still counts.
        fun cache(folder: String) = File(context.cacheDir, if (folder == BOXARTS) "thumbs/$repo.txt" else "thumbs/$repo.$folder.txt")
        val month = 30L * 24 * 3600 * 1000
        if (folders.all { cache(it).isFile && System.currentTimeMillis() - cache(it).lastModified() < month }) {
            return folders.associateWith { f -> cache(f).readLines().filter { it.isNotEmpty() } }
        }
        val names = runCatching {
            val c = URL("https://api.github.com/repos/libretro-thumbnails/$repo/git/trees/master?recursive=1").openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", "Deckard")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            try {
                if (c.responseCode != 200) return@runCatching null
                val out = folders.associateWith { mutableListOf<String>() }
                JsonReader(c.inputStream.bufferedReader()).use { r ->
                    r.beginObject()
                    while (r.hasNext()) {
                        if (r.nextName() != "tree") { r.skipValue(); continue }
                        r.beginArray()
                        while (r.hasNext()) {
                            r.beginObject()
                            while (r.hasNext()) {
                                if (r.nextName() == "path") {
                                    val p = r.nextString()
                                    val slash = p.indexOf('/')
                                    if (slash > 0 && p.endsWith(".png")) {
                                        out[p.substring(0, slash)]?.add(p.substring(slash + 1).removeSuffix(".png"))
                                    }
                                } else r.skipValue()
                            }
                            r.endObject()
                        }
                        r.endArray()
                    }
                    r.endObject()
                }
                out
            } finally {
                c.disconnect()
            }
        }.getOrNull() ?: return folders.associateWith { f -> cache(f).takeIf { it.isFile }?.readLines()?.filter { it.isNotEmpty() }.orEmpty() }
            .takeIf { m -> m.values.any { it.isNotEmpty() } }
        folders.forEach { f -> cache(f).also { it.parentFile?.mkdirs() }.writeText(names[f].orEmpty().joinToString("\n")) }
        return names
    }

    /** A picture in the collection, by folder and name (without ".png"). */
    fun thumbUrl(repo: String, folder: String, name: String): String =
        "https://raw.githubusercontent.com/libretro-thumbnails/$repo/master/$folder/" +
            URLEncoder.encode("$name.png", "UTF-8").replace("+", "%20")

    /**
     * Finds the best box art name for a ROM: its exact No-Intro name, or else
     * the same title in the ROM's region, the USA, the world, Europe or Japan.
     */
    internal class Matcher(names: List<String>) {
        private val exact = names.associateBy { it.lowercase() }
        private val byTitle: Map<String, List<String>> = names.groupBy { norm(Library.cleanName(it).first) }

        fun best(raw: String, title: String, tags: String): String? {
            exact[safeName(raw).lowercase()]?.let { return it }
            val list = byTitle[norm(title)] ?: return null
            val wanted = regions.filter { tags.contains(it, ignoreCase = true) } + regions
            for (r in wanted) list.firstOrNull { it.contains("($r", ignoreCase = true) || it.contains(", $r", ignoreCase = true) }?.let { return it }
            return list.first()
        }

        companion object {
            val regions = listOf("USA", "World", "Europe", "Japan")

            /**
             * "Legend of Zelda, The - A Link…" and "The Legend of Zelda: A Link…" → the same key.
             * The collection writes "&" as "_", so "&", "_" and the word "and" are all dropped.
             */
            fun norm(title: String): String {
                var t = title.lowercase().replace('&', ' ').replace('_', ' ')
                Regex("""^(.*?), (the|a|an)\b(.*)$""").find(t)?.let { m -> t = "${m.groupValues[2]} ${m.groupValues[1]}${m.groupValues[3]}" }
                return t.replace(Regex("""\band\b"""), " ").filter { it.isLetterOrDigit() }
            }
        }
    }

    companion object {
        private val imageExts = listOf("png", "jpg", "jpeg", "webp")

        const val BOXARTS = "Named_Boxarts"
        const val TITLES = "Named_Titles"
        const val SNAPS = "Named_Snaps"

        /** Wikipedia asks apps to say who they are. */
        const val USER_AGENT = "Deckard/1.0 (Android retro launcher)"

        /** libretro-thumbnails replaces these characters in file names with "_". */
        fun safeName(name: String): String = name.replace(Regex("""[&*/:`<>?\\|"]"""), "_")

        /** Deckard system id → libretro-thumbnails repository. */
        val repos = mapOf(
            "nes" to "Nintendo_-_Nintendo_Entertainment_System",
            "fds" to "Nintendo_-_Family_Computer_Disk_System",
            "snes" to "Nintendo_-_Super_Nintendo_Entertainment_System",
            "n64" to "Nintendo_-_Nintendo_64",
            "gc" to "Nintendo_-_GameCube",
            "wii" to "Nintendo_-_Wii",
            "gb" to "Nintendo_-_Game_Boy",
            "gbc" to "Nintendo_-_Game_Boy_Color",
            "gba" to "Nintendo_-_Game_Boy_Advance",
            "nds" to "Nintendo_-_Nintendo_DS",
            "n3ds" to "Nintendo_-_Nintendo_3DS",
            "virtualboy" to "Nintendo_-_Virtual_Boy",
            "pokemini" to "Nintendo_-_Pokemon_Mini",
            "gw" to "Handheld_Electronic_Game",
            "sg-1000" to "Sega_-_SG-1000",
            "mastersystem" to "Sega_-_Master_System_-_Mark_III",
            "genesis" to "Sega_-_Mega_Drive_-_Genesis",
            "megadrive" to "Sega_-_Mega_Drive_-_Genesis",
            "gamegear" to "Sega_-_Game_Gear",
            "segacd" to "Sega_-_Mega-CD_-_Sega_CD",
            "sega32x" to "Sega_-_32X",
            "saturn" to "Sega_-_Saturn",
            "dreamcast" to "Sega_-_Dreamcast",
            "psx" to "Sony_-_PlayStation",
            "ps2" to "Sony_-_PlayStation_2",
            "psp" to "Sony_-_PlayStation_Portable",
            "pcengine" to "NEC_-_PC_Engine_-_TurboGrafx_16",
            "pcenginecd" to "NEC_-_PC_Engine_CD_-_TurboGrafx-CD",
            "ngp" to "SNK_-_Neo_Geo_Pocket",
            "ngpc" to "SNK_-_Neo_Geo_Pocket_Color",
            "wonderswan" to "Bandai_-_WonderSwan",
            "wonderswancolor" to "Bandai_-_WonderSwan_Color",
            "atari2600" to "Atari_-_2600",
            "atari5200" to "Atari_-_5200",
            "atari7800" to "Atari_-_7800",
            "atarilynx" to "Atari_-_Lynx",
            "atarijaguar" to "Atari_-_Jaguar",
            "colecovision" to "Coleco_-_ColecoVision",
            "intellivision" to "Mattel_-_Intellivision",
            "vectrex" to "GCE_-_Vectrex",
            "3do" to "The_3DO_Company_-_3DO",
            "msx" to "Microsoft_-_MSX",
            "c64" to "Commodore_-_64",
            "amiga" to "Commodore_-_Amiga",
            "dos" to "DOS",
        )
    }
}
