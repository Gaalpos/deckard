package app.deckard.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.deckard.data.Bezel
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer

/**
 * Artwork drawn around the picture. Your own comes first, from Deckard/bezels:
 * `<system>/<game's file name>.png` for a game, `<system>.png` for every game
 * on a system. What's missing comes from The Bezel Project
 * (github.com/thebezelproject) and is kept there, so it downloads once.
 * Any PNG works as long as the middle is see-through: that's where the game goes.
 */
object Bezels {
    /** A bezel ready to draw: RGBA pixels (alpha premultiplied) and its see-through window. [game]: the game's own, not the console's. */
    class Art(val pixels: ByteArray, val w: Int, val h: Int, val holeX: Int, val holeY: Int, val holeW: Int, val holeH: Int, val game: Boolean = false)

    /** The Bezel Project's name for each system, and its console picture. */
    private val sources = mapOf(
        "nes" to ("NES" to "Nintendo-Entertainment-System"),
        "fds" to ("FDS" to "Nintendo-Famicom-Disk-System"),
        "snes" to ("SNES" to "Super-Nintendo-Entertainment-System"),
        "gb" to ("GB" to "Nintendo-Game-Boy"),
        "gbc" to ("GBC" to "Nintendo-Game-Boy-Color"),
        "gba" to ("GBA" to "Nintendo-Game-Boy-Advance"),
        "nds" to ("NDS" to "Nintendo-DS"),
        "virtualboy" to ("Virtualboy" to "Nintendo-Virtual-Boy"),
        "genesis" to ("MegaDrive" to "Sega-Mega-Drive"),
        "megadrive" to ("MegaDrive" to "Sega-Mega-Drive"),
        "mastersystem" to ("MasterSystem" to "Sega-Master-System"),
        "gamegear" to ("GameGear" to "Sega-Game-Gear"),
        "sg-1000" to ("SG-1000" to "Sega-SG-1000"),
        "segacd" to ("SegaCD" to "Sega-CD"),
        "pcengine" to ("PCEngine" to "NEC-PC-Engine"),
        "pcenginecd" to ("PCE-CD" to "NEC-PC-Engine-CD"),
        "ngp" to ("NGP" to "SNK-Neo-Geo-Pocket"),
        "ngpc" to ("NGPC" to "SNK-Neo-Geo-Pocket-Color"),
    )

    val dir: File get() = File(BuiltInCores.home, "bezels")

    /**
     * The bezel for [rom] on [system], downloading it if need be; null when
     * there's none (or no connection). Slow: not on the main thread.
     * [cache] keeps each system's list of game bezels.
     */
    fun find(kind: Bezel, system: String, rom: String, cache: File): Art? {
        if (kind == Bezel.Off) return null
        val base = File(rom).nameWithoutExtension
        val game = File(dir, "$system/$base.png")
        val console = File(dir, "$system.png")
        if (kind == Bezel.Game) {
            decode(game)?.let { return it.mine() }
            gameBezel(system, base, cache)?.let { download(it, game) }
            decode(game)?.let { return it.mine() }
        }
        decode(console)?.let { return it }
        val (sys, pic) = sources[system] ?: return null
        download(raw("bezelproject-$sys", "retroarch/overlay/$pic.png"), console)
        return decode(console)
    }

    private fun Art.mine() = Art(pixels, w, h, holeX, holeY, holeW, holeH, game = true)

    private fun raw(repo: String, path: String) =
        "https://raw.githubusercontent.com/thebezelproject/$repo/master/" +
            path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    /** The download link for [base]'s own bezel, matched by title (a region like the game's first, then USA, World, Europe). */
    private fun gameBezel(system: String, base: String, cache: File): String? {
        val sys = sources[system]?.first ?: return null
        val names = gameNames(sys, cache) ?: return null
        val pick = names.firstOrNull { it == base } ?: run {
            val key = norm(base)
            val region = base.substringAfter(" (", "").substringBefore(')')
            names.filter { norm(it) == key }.minByOrNull { score(it, region) }
        } ?: return null
        return raw("bezelproject-$sys", "retroarch/overlay/GameBezels/$sys/$pick.png")
    }

    /** A title without its tags, for matching: "Pokemon - Emerald Version (USA, Europe)" → "pokemonemeraldversion". */
    private fun norm(name: String) = name.substringBefore(" (").substringBefore(" [").lowercase()
        .replace("&", "and").filter { it.isLetterOrDigit() }

    private fun score(name: String, region: String): Int {
        val tags = name.substringAfter(" (", "")
        var s = when {
            region.isNotEmpty() && tags.startsWith("$region)") -> 0
            "USA" in tags -> 1
            "World" in tags -> 2
            "Europe" in tags -> 3
            "Japan" in tags -> 4
            else -> 5
        }
        if (listOf("Proto", "Beta", "Demo", "Sample", "Pirate", "Unl", "Hack").any { it in tags }) s += 10
        return s
    }

    /** Every game bezel's name for [sys], from GitHub once a month (kept in [cache]). */
    private fun gameNames(sys: String, cache: File): List<String>? {
        val f = File(cache, "bezels/$sys.txt")
        val month = 30L * 24 * 60 * 60 * 1000
        if (f.isFile && System.currentTimeMillis() - f.lastModified() < month) return f.readLines()
        val fresh = runCatching {
            val c = URL("https://api.github.com/repos/thebezelproject/bezelproject-$sys/git/trees/master?recursive=1")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "Deckard")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            try {
                if (c.responseCode != 200) return@runCatching null
                val tree = JSONObject(c.inputStream.bufferedReader().readText()).getJSONArray("tree")
                val prefix = "retroarch/overlay/GameBezels/$sys/"
                (0 until tree.length()).map { tree.getJSONObject(it).optString("path") }
                    .filter { it.startsWith(prefix) && it.endsWith(".png") }
                    .map { it.removePrefix(prefix).removeSuffix(".png") }
            } finally {
                c.disconnect()
            }
        }.getOrNull()
        if (fresh != null) {
            f.parentFile?.mkdirs()
            f.writeText(fresh.joinToString("\n"))
            return fresh
        }
        return if (f.isFile) f.readLines() else null   // an old list beats none
    }

    /** [url] into [to] (through a temporary file, so a broken download leaves nothing behind). */
    private fun download(url: String, to: File) {
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "Deckard")
            try {
                if (c.responseCode != 200) return
                to.parentFile?.mkdirs()
                val tmp = File(to.path + ".part")
                c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
                if (!tmp.renameTo(to)) tmp.delete()
            } finally {
                c.disconnect()
            }
        }
    }

    /** [f] decoded, with its see-through window found; null if it isn't a usable bezel. */
    private fun decode(f: File): Art? {
        if (!f.isFile) return null
        var bmp = runCatching {
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
        }.getOrNull() ?: return null
        // Big enough for any screen, small enough for any GPU.
        if (bmp.width > 2048 || bmp.height > 2048) {
            val s = 2048f / maxOf(bmp.width, bmp.height)
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
        }
        if (bmp.config != Bitmap.Config.ARGB_8888) bmp = bmp.copy(Bitmap.Config.ARGB_8888, false)
        val w = bmp.width
        val h = bmp.height
        // The window: from the middle outwards, as far as it stays see-through.
        fun clear(x: Int, y: Int) = (bmp.getPixel(x, y) ushr 24) < 100
        val cx = w / 2
        val cy = h / 2
        if (!clear(cx, cy)) return null
        var l = cx; while (l > 0 && clear(l - 1, cy)) l--
        var r = cx; while (r < w - 1 && clear(r + 1, cy)) r++
        var t = cy; while (t > 0 && clear(cx, t - 1)) t--
        var b = cy; while (b < h - 1 && clear(cx, b + 1)) b++
        val hw = r - l + 1
        val hh = b - t + 1
        if (hw < w / 5 || hh < h / 5) return null
        val buf = ByteBuffer.allocate(w * h * 4)
        bmp.copyPixelsToBuffer(buf)   // RGBA bytes, premultiplied
        return Art(buf.array(), w, h, l, t, hw, hh)
    }
}
