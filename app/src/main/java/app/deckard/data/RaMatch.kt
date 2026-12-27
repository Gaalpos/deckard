package app.deckard.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.text.Normalizer
import java.util.zip.ZipFile

/** Which RetroAchievements game a ROM is, and how sure Deckard is. */
data class RaMatch(
    val gameId: Int,
    /** "hash": the file is a version RA knows, so achievements unlock with it. "name": same title, version unknown. */
    val how: String,
    val hash: String?,
)

/** The hash of a disc, packed or not (cpp/discs.cpp), or of a .pbp. */
object DiscHash {
    fun of(file: File, console: Int): String? = runCatching {
        System.loadLibrary("deckard_player")
        hash(console, file.path).ifEmpty { null }
    }.getOrNull()

    @JvmStatic private external fun hash(consoleId: Int, path: String): String
}

/**
 * Finds a ROM's RetroAchievements game. First the file's RA hash (the same
 * rules as rcheevos' rc_hash for cartridge systems, read straight or from a
 * .zip), looked up in the console's list of known hashes; then its title.
 * Results are kept per file.
 */
class RaMatcher(context: Context) {
    private val file = File(context.filesDir, "ra_matches.json")
    private val saved: MutableMap<String, JSONObject> = runCatching {
        val j = JSONObject(file.readText())
        j.keys().asSequence().associateWith { j.getJSONObject(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())

    /** null: no match (for now). */
    suspend fun match(api: RaApi, game: Game, system: GameSystem): RaMatch? = withContext(Dispatchers.IO) {
        saved[game.path]?.let { s ->
            // From before discs had a hash (0.47): looked at again.
            if (system.raConsole in discConsoles && !s.has("disc")) return@let
            val id = s.optInt("id")
            // Misses are tried again after a week, in case RA added the game.
            if (id > 0) return@withContext RaMatch(id, s.optString("how"), s.optString("hash").ifEmpty { null })
            if (System.currentTimeMillis() - s.optLong("t") < 7L * 24 * 3600 * 1000) return@withContext null
        }
        val list = api.gameList(system.raConsole)
        val hash = runCatching { hashFor(game.file, system.raConsole) }.getOrNull()
        val byHash = hash?.let { h -> list.firstOrNull { h in it.hashes } }
        val result = when {
            byHash != null -> RaMatch(byHash.id, "hash", hash)
            else -> byName(list, game)?.let { RaMatch(it.id, "name", hash) }
        }
        remember(game.path, result)
        result
    }

    /** A library file already matched to RA game [gameId] (hash matches first), if any. */
    fun pathFor(gameId: Int): String? =
        saved.entries.filter { it.value.optInt("id") == gameId }
            .sortedBy { if (it.value.optString("how") == "hash") 0 else 1 }
            .firstOrNull()?.key

    /** Forgets a file's match, so the next look starts over. */
    fun forget(path: String) {
        saved.remove(path)
        write()
    }

    private fun remember(path: String, m: RaMatch?) {
        saved[path] = JSONObject().put("id", m?.gameId ?: 0).put("how", m?.how.orEmpty()).put("hash", m?.hash.orEmpty()).put("disc", 1)
            .put("t", System.currentTimeMillis())
        write()
    }

    private fun write() = runCatching {
        val j = JSONObject()
        saved.forEach { (k, v) -> j.put(k, v) }
        file.writeText(j.toString())
    }

    private fun byName(list: List<RaListGame>, game: Game): RaListGame? {
        val want = norm(game.title)
        if (want.isEmpty()) return null
        val hacky = Regex("""hack|homebrew|unl|translat|\[t""", RegexOption.IGNORE_CASE).containsMatchIn(game.path)
        val hits = list.filter { g -> g.title.split(" | ").any { norm(it) == want } }
        if (hits.isEmpty()) return null
        // Plain titles first for plain ROMs; "~Hack~"-style entries first for hacks.
        return hits.sortedBy { if (it.title.startsWith("~") == hacky) 0 else 1 }.first()
    }

    companion object {
        /** "~Hack~ Legend of Zelda, The: A Link…" and "The Legend of Zelda - A Link…" → the same key. */
        fun norm(title: String): String {
            var t = Normalizer.normalize(title, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
            t = t.replace(Regex("""^(~[^~]+~\s*)+"""), "").replace('&', ' ').replace('_', ' ')
            Regex("""^(.*?), (the|a|an)\b(.*)$""").find(t)?.let { m -> t = "${m.groupValues[2]} ${m.groupValues[1]}${m.groupValues[3]}" }
            return t.replace(Regex("""\band\b"""), " ").filter { it.isLetterOrDigit() }
        }

        private val zipExts = setOf("zip")
        private val skipInZip = setOf("txt", "nfo", "jpg", "png", "diz", "xml")

        /**
         * RetroAchievements' hash for a ROM or, on the systems Deckard
         * plays, a disc; null for the other disc systems or files Deckard can't read (7z).
         */
        fun hashFor(file: File, console: Int): String? {
            if (console in discConsoles) return DiscHash.of(file, console)
            if (console == 27) return md5(file.nameWithoutExtension.toByteArray())   // arcade: the set name
            if (file.extension.lowercase() in zipExts) {
                ZipFile(file).use { zip ->
                    val entry = zip.entries().asSequence().filter { !it.isDirectory && it.name.substringAfterLast('.').lowercase() !in skipInZip }
                        .maxByOrNull { it.size } ?: return null
                    if (entry.size > MAX) return null
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    return hashBytes(bytes, console)
                }
            }
            if (file.extension.lowercase() == "7z") return null
            if (console == 18) return hashNds(file)
            if (file.length() > MAX) return null
            if (console !in cartConsoles) return null
            return hashBytes(file.readBytes(), console)
        }

        private const val MAX = 64L * 1024 * 1024

        /** PlayStation, GameCube and PSP: read by the player's own code. */
        private val discConsoles = setOf(12, 16, 41)

        /** Consoles hashed as whole files (with the header rules below). */
        private val cartConsoles = setOf(1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 13, 14, 15, 17, 24, 25, 28, 29, 33, 44, 45, 46, 50, 51, 53, 81)

        private fun hashBytes(b: ByteArray, console: Int): String? {
            if (console == 18) return hashNdsBytes(b)
            if (console !in cartConsoles) return null
            val start = when (console) {
                7, 81 -> if (b.size > 16 && (b.startsWith("NES\u001a") || b.startsWith("FDS\u001a"))) 16 else 0
                3 -> if (b.size % 8192 == 512) 512 else 0                       // SNES copier header
                8 -> if (b.size % 1024 == 512) 512 else 0                       // PC Engine header
                13 -> if (b.startsWith("LYNX\u0000")) 64 else 0                 // Lynx header
                51 -> if (b.size > 128 && String(b, 1, 9, Charsets.ISO_8859_1) == "ATARI7800") 128 else 0
                else -> 0
            }
            if (console == 2) return md5(toBigEndianN64(b))
            return md5(b, start)
        }

        private fun ByteArray.startsWith(s: String) = size >= s.length && s.indices.all { this[it] == s[it].code.toByte() }

        /** N64 ROMs come in three byte orders; RA hashes the big-endian (.z64) one. */
        private fun toBigEndianN64(b: ByteArray): ByteArray {
            if (b.size < 4) return b
            val first = b[0].toInt() and 0xFF
            return when (first) {
                0x80 -> b
                0x37 -> ByteArray(b.size).also { o -> for (i in 0 until b.size - 1 step 2) { o[i] = b[i + 1]; o[i + 1] = b[i] } }
                0x40 -> ByteArray(b.size).also { o ->
                    for (i in 0 until b.size - 3 step 4) { o[i] = b[i + 3]; o[i + 1] = b[i + 2]; o[i + 2] = b[i + 1]; o[i + 3] = b[i] }
                }
                else -> b
            }
        }

        /** NDS: the header, the ARM9 and ARM7 code and the icon, like rc_hash_nds. */
        private fun hashNds(file: File): String? = RandomAccessFile(file, "r").use { f ->
            val header = ByteArray(0x200)
            f.readFully(header)
            ndsDigest(header) { offset, size -> ByteArray(size).also { f.seek(offset); f.readFully(it) } }
        }

        private fun hashNdsBytes(b: ByteArray): String? {
            if (b.size < 0x200) return null
            return ndsDigest(b.copyOf(0x200)) { offset, size ->
                if (offset + size > b.size) throw IllegalStateException("short") else b.copyOfRange(offset.toInt(), (offset + size).toInt())
            }
        }

        private fun ndsDigest(header: ByteArray, read: (Long, Int) -> ByteArray): String? {
            fun u32(o: Int) = (header[o].toLong() and 0xFF) or ((header[o + 1].toLong() and 0xFF) shl 8) or
                ((header[o + 2].toLong() and 0xFF) shl 16) or ((header[o + 3].toLong() and 0xFF) shl 24)
            val arm9Addr = u32(0x20); val arm9Size = u32(0x2C)
            val arm7Addr = u32(0x30); val arm7Size = u32(0x3C)
            val iconAddr = u32(0x68)
            if (arm9Size + arm7Size > 16 * 1024 * 1024) return null
            val md = MessageDigest.getInstance("MD5")
            md.update(header, 0, 0x160)
            md.update(read(arm9Addr, arm9Size.toInt()))
            md.update(read(arm7Addr, arm7Size.toInt()))
            md.update(if (iconAddr != 0L) read(iconAddr, 0xA00) else ByteArray(0xA00))
            return md.digest().hex()
        }

        private fun md5(b: ByteArray, start: Int = 0): String =
            MessageDigest.getInstance("MD5").apply { update(b, start, b.size - start) }.digest().hex()

        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
    }
}
