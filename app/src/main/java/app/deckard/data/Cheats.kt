package app.deckard.data

import android.content.Context
import android.util.JsonReader
import app.deckard.player.BuiltInCores
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One of a game's cheats. [code] is written the way its emulator reads it (see [Cheats.clean]). */
data class Cheat(val name: String, val code: String, val on: Boolean)

/** Cheats from the public collection: one of its files, for the version of the game in [label]. */
class FoundCheats(val label: String, val cheats: List<Cheat>)

/**
 * The built-in emulators' cheats. A game's are kept in Deckard/cheats/<system>/<game>.json.
 * New ones are typed in, or come from libretro's collection (github.com/libretro/libretro-database, CC-BY-SA-4.0).
 */
object Cheats {
    fun file(system: String, base: String) = File(BuiltInCores.home, "cheats/$system/$base.json")

    fun load(system: String, base: String): List<Cheat> = runCatching {
        val a = JSONArray(file(system, base).readText())
        List(a.length()) { i -> a.getJSONObject(i).let { Cheat(it.getString("name"), it.getString("code"), it.optBoolean("on")) } }
    }.getOrDefault(emptyList())

    fun save(system: String, base: String, list: List<Cheat>) {
        val f = file(system, base)
        if (list.isEmpty()) { f.delete(); return }
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.path + ".tmp")
            tmp.writeText(JSONArray(list.map { JSONObject().put("name", it.name).put("code", it.code).put("on", it.on) }).toString(1))
            tmp.renameTo(f)
        }
    }

    /** Dolphin only takes the codes it already has for a game; Beetle NeoPop takes none. */
    fun supported(core: String) = core != BuiltInCores.dolphin.id && core != BuiltInCores.ngp.id

    /** What a code looks like on [system], for typing one in. */
    fun example(system: String): String = when (system) {
        "nes", "fds" -> "SXIOPO · 075A:08"
        "snes" -> "C2B2-C4A0 · 7E0DBE63"
        "gb", "gbc" -> "00A-17B-C49 · 010138CD"
        "gba" -> "82025BC4 03E7"
        "n64" -> "8033B21D 0064"
        "psx" -> "800A3F38 03E7"
        "nds" -> "02113374 03E70000"
        "psp" -> "0x20471750 0x3B9AC9FF"
        "mastersystem", "gamegear", "sg-1000" -> "00A-17B-C49 · 00C1-4708"
        "pcengine", "pcenginecd" -> "1F0681:04"
        "wonderswan", "wonderswancolor" -> "1A2B:63"
        else -> "AJ6T-AAFA · FFFE12:0063"
    }

    /**
     * PPSSPP writes the codes it's given to the game's file in its Cheats folder, over what's there. One the
     * player put there (its cheats have names; the core's only numbers) is copied to Deckard/backups first.
     */
    fun keepOwnPspFiles() {
        val named = Regex("""^_C[01][ \t]+.*[^\d\s]""", RegexOption.MULTILINE)
        runCatching {
            File(BuiltInCores.saveDir("psp"), "Cheats").listFiles { f -> f.extension == "ini" }.orEmpty()
                .filter { named.containsMatchIn(it.readText()) }
                .forEach { it.copyTo(File(BuiltInCores.home, "backups/psp-cheats/${it.name}"), overwrite = true) }
        }
    }

    private val hex = Regex("[0-9A-F]+")

    /**
     * [raw] as [system]'s emulator reads it: its lines joined with "+", or null when it isn't
     * a code of that system's (or one with a "??" to fill in). The cores check little themselves.
     */
    fun clean(system: String, raw: String): String? {
        val parts = raw.uppercase().split(Regex("""[+\s,;]+""")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        fun each(vararg shapes: String, fix: (String) -> String = { it }): String? {
            val r = shapes.map { Regex(it) }
            return if (parts.any { p -> r.none { it.matches(p) } }) null else parts.joinToString("+", transform = fix)
        }
        // Lines of an address and a value, also when they come written together.
        fun pairs(vararg values: Int): String? {
            val words = parts.flatMap { p ->
                if (!hex.matches(p)) return null
                if (p.length > 8) listOf(p.take(8), p.drop(8)) else listOf(p)
            }
            if (words.size % 2 != 0) return null
            val lines = words.chunked(2)
            return if (lines.any { (a, v) -> a.length != 8 || v.length !in values }) null else lines.joinToString("+") { (a, v) -> "$a $v" }
        }
        return when (system) {
            // The core reads a code of up to 1023 characters.
            "nes", "fds" -> each("[0-9A-F]{4}([?][0-9A-F]{2})?:[0-9A-F]{2}", "[APZLGITYEOXUKSVN]{6}", "[APZLGITYEOXUKSVN]{8}", "[0-9A-F]{8}")?.takeIf { it.length < 1024 }
            "snes" -> each("[0-9A-F]{4}-[0-9A-F]{4}", "[0-9A-F]{8}", "[0-9A-F]{6}:[0-9A-F]{2}") { it.replace(":", "") }
            "gb", "gbc" -> each("[0-9A-F]{3}-[0-9A-F]{3}(-[0-9A-F]{3})?", "[$]?[0-9A-F]{8}") { it.removePrefix("$") }
            "gba", "psx" -> pairs(4, 8)
            "n64" -> pairs(4)
            "nds" -> pairs(8)
            "psp" -> {
                val words = parts.filter { it != "_L" && it != "_M" }.map { it.removePrefix("0X") }
                if (words.isEmpty() || words.size % 2 != 0 || words.any { it.length != 8 || !hex.matches(it) }) null
                else words.chunked(2).joinToString("+") { (a, v) -> "0x$a 0x$v" }
            }
            // The core reads a code of up to 255 characters.
            "pcengine", "pcenginecd" -> each("[0-9A-F]{6}:[0-9A-F]{2}")?.takeIf { it.length < 256 }
            "wonderswan", "wonderswancolor" -> each("[0-9A-F]{1,5}:[0-9A-F]{2}")
            "mastersystem", "gamegear", "sg-1000" -> each("[0-9A-F]{4}-[0-9A-F]{4}", "[0-9A-F]{3}-[0-9A-F]{3}(-[0-9A-F]{3})?")
            "genesis", "megadrive", "segacd", "sega32x" -> each(
                "[A-HJ-NPR-TV-Z0-9]{4}-[A-HJ-NPR-TV-Z0-9]{4}", "[0-9A-F]{6}:([0-9A-F]{2}|[0-9A-F]{4})", "[0-9A-F]{10}",
            ) { if (it.length == 10) it.take(6) + ":" + it.drop(6) else it }
            else -> null
        }
    }

    /**
     * [codes] the way the emulator needs them. The GBA's Code Breaker has master codes, which unlock
     * or place the others (9: how they're scrambled; 0 and 1: the game and where to hook it): those go first.
     * PPSSPP loses count of its cheats from the second on: it gets them as a single one.
     */
    fun forCore(system: String, codes: List<String>): List<String> = when (system) {
        "gba" -> codes.sortedBy {
            val codeBreaker = it.substringBefore('+').length == 13
            if (codeBreaker && it[0] == '9') 0 else if (codeBreaker && it[0] in "01") 1 else 2
        }
        "psp" -> if (codes.isEmpty()) codes else listOf(codes.joinToString("+"))
        else -> codes
    }

    // ---- libretro's collection ----

    private const val REPO = "libretro/libretro-database"

    /** Deckard system id → the collection's folders. Some Game Boy Color games are among the Game Boy's, and the other way round. */
    private val folders = mapOf(
        "nes" to listOf("Nintendo - Nintendo Entertainment System"),
        "fds" to listOf("Nintendo - Family Computer Disk System"),
        "snes" to listOf("Nintendo - Super Nintendo Entertainment System"),
        "gb" to listOf("Nintendo - Game Boy", "Nintendo - Game Boy Color"),
        "gbc" to listOf("Nintendo - Game Boy Color", "Nintendo - Game Boy"),
        "gba" to listOf("Nintendo - Game Boy Advance"),
        "n64" to listOf("Nintendo - Nintendo 64"),
        "nds" to listOf("Nintendo - Nintendo DS"),
        "psx" to listOf("Sony - PlayStation"),
        "psp" to listOf("Sony - PlayStation Portable"),
        "sg-1000" to listOf("Sega - SG-1000"),
        "mastersystem" to listOf("Sega - Master System - Mark III"),
        "gamegear" to listOf("Sega - Game Gear"),
        "genesis" to listOf("Sega - Mega Drive - Genesis"),
        "megadrive" to listOf("Sega - Mega Drive - Genesis"),
        "segacd" to listOf("Sega - Mega-CD - Sega CD"),
        "sega32x" to listOf("Sega - 32X"),
        "pcengine" to listOf("NEC - PC Engine - TurboGrafx 16"),
        "pcenginecd" to listOf("NEC - PC Engine CD - TurboGrafx-CD"),
        // Not the WonderSwan's: its codes there are for the cartridge, and the emulator only changes the memory.
    )

    fun canFind(system: String) = system in folders

    /**
     * The collection's cheats for a game, by its file's name ([base]) or its [title]: its own region's first,
     * as a code is rarely right for another. Empty when it has none; null when it can't be reached.
     */
    fun find(context: Context, system: String, base: String, title: String): List<FoundCheats>? {
        val (name, tags) = Library.cleanName(base)
        val keys = setOf(Artwork.Matcher.norm(name), Artwork.Matcher.norm(Library.cleanName(title).first)) - ""
        var reached = false
        for (folder in folders[system].orEmpty()) {
            val names = names(context, folder) ?: continue
            reached = true
            val files = names.filter { Artwork.Matcher.norm(Library.cleanName(it).first) in keys }
                .sortedBy { regionRank(tags, it) }.take(8)
            if (files.isEmpty()) continue
            val texts = files.parallelStream().map { f -> f to get("https://raw.githubusercontent.com/$REPO/master/cht/${enc(folder)}/${enc("$f.cht")}") { it.reader().readText() } }
                .collect(java.util.stream.Collectors.toList())   // Stream.toList() is Android 14's
            if (texts.all { it.second == null }) return null
            val seen = HashSet<String>()
            val found = texts.mapNotNull { (f, text) ->
                val cheats = parse(system, text.orEmpty()).filter { seen.add(it.code) }
                if (cheats.isEmpty()) null else FoundCheats(f, cheats)
            }
            if (found.isNotEmpty()) return found
        }
        return if (reached) emptyList() else null
    }

    /** The regions as No-Intro and Redump write them, and as older sets did. */
    private val regions = listOf(
        "USA" to setOf("USA", "US", "U", "UE", "JU", "JUE", "WORLD"),
        "Europe" to setOf("EUROPE", "EU", "E", "UE", "JUE", "WORLD", "SPAIN", "ES", "FRANCE", "GERMANY", "ITALY", "UK", "AUSTRALIA"),
        "Japan" to setOf("JAPAN", "JP", "J", "JU", "JUE", "WORLD"),
    )

    private fun regionsOf(tags: String): Set<String> {
        val words = tags.uppercase().split(',').map { it.trim() }
        return regions.filter { r -> words.any { it in r.second } }.map { it.first }.toSet()
    }

    /** 0 the same region, 1 the cheats don't say theirs, 2 another. */
    private fun regionRank(tags: String, name: String): Int {
        val mine = regionsOf(tags)
        val its = regionsOf(Library.cleanName(name).second)
        return when {
            its.isEmpty() -> 1
            mine.isEmpty() -> if ("USA" in its) 0 else 2   // a file that doesn't say is most often the American one
            else -> if (mine.any { it in its }) 0 else 2
        }
    }

    /** A RetroArch .cht file's cheats that [system]'s emulator can take. */
    fun parse(system: String, text: String): List<Cheat> {
        val values = Regex("""^\s*cheat(\d+)_(desc|code)\s*=\s*"?(.*?)"?\s*$""", RegexOption.MULTILINE).findAll(text)
            .groupBy({ it.groupValues[1].toInt() }, { it.groupValues[2] to it.groupValues[3] })
        return values.toSortedMap().mapNotNull { (_, v) ->
            val m = v.toMap()
            val code = clean(system, m["code"].orEmpty()) ?: return@mapNotNull null
            Cheat(m["desc"].orEmpty().trim().ifEmpty { code.take(24) }, code, false)
        }
    }

    /** The names in one of the collection's folders, without ".cht". Kept for a month; an older list when it can't be loaded. */
    private fun names(context: Context, folder: String): List<String>? {
        val cache = File(context.cacheDir, "cheats/$folder.txt")
        val fresh = cache.isFile && System.currentTimeMillis() - cache.lastModified() < 30L * 24 * 3600 * 1000
        if (!fresh) {
            val names = get("https://api.github.com/repos/$REPO/git/trees/master:cht%2F${enc(folder)}") { input ->
                val out = mutableListOf<String>()
                JsonReader(input.reader()).use { r ->
                    r.beginObject()
                    while (r.hasNext()) {
                        if (r.nextName() != "tree") { r.skipValue(); continue }
                        r.beginArray()
                        while (r.hasNext()) {
                            r.beginObject()
                            while (r.hasNext()) if (r.nextName() == "path") out += r.nextString() else r.skipValue()
                            r.endObject()
                        }
                        r.endArray()
                    }
                    r.endObject()
                }
                out.filter { it.endsWith(".cht") }.map { it.removeSuffix(".cht") }
            }
            if (!names.isNullOrEmpty()) {
                runCatching { cache.parentFile?.mkdirs(); cache.writeText(names.joinToString("\n")) }
                return names
            }
        }
        return runCatching { cache.readLines().filter { it.isNotEmpty() } }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun <T> get(url: String, read: (java.io.InputStream) -> T): T? = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "Deckard")
        try {
            if (c.responseCode != 200) null else c.inputStream.use(read)
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}
