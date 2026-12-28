package app.deckard.data

import android.content.Context
import android.net.Uri
import app.deckard.player.BuiltInCores
import app.deckard.tr
import java.io.File

/** A console's own file that a built-in emulator reads from the BIOS folder. It always has the same [size], give or take a [header] some copies carry in front. */
class BiosFile(val name: String, val size: Long, val about: String, private val others: List<String> = emptyList(), private val header: Long = 0) {
    enum class State { Found, Missing, Wrong }

    /** The file that's there: [name], or one of the other names its emulator takes. */
    fun file(dir: File): File? = (listOf(name) + others).map { File(dir, it) }.let { all ->
        all.firstOrNull { fits(it.length()) } ?: all.firstOrNull { it.isFile }
    }

    fun fits(length: Long) = length == size || length == size + header

    /** The most it can be. */
    val most: Long get() = size + header

    fun state(dir: File): State = file(dir).let { if (it == null) State.Missing else if (fits(it.length())) State.Found else State.Wrong }
}

/** The BIOS files the built-in emulators need or can use, and whether they're there. */
object Bios {
    enum class Group { Needed, SnesChips, Optional }

    val dir: File get() = BuiltInCores.systemDir()

    private const val KB = 1024L

    private fun fds() = listOf(BiosFile("disksys.rom", 8 * KB, tr("Famicom Disk System games")))
    private fun segaCd() = listOf(
        BiosFile("bios_CD_U.bin", 128 * KB, tr("Sega CD games from America")),
        BiosFile("bios_CD_E.bin", 128 * KB, tr("Sega CD games from Europe")),
        BiosFile("bios_CD_J.bin", 128 * KB, tr("Sega CD games from Japan")),
    )
    private fun sega32x() = listOf("32X_G_BIOS.bin" to 256L, "32X_M_BIOS.bin" to 2 * KB, "32X_S_BIOS.bin" to 1 * KB)
        .map { (n, s) -> BiosFile(n, s, tr("32X games: they need all three")) }

    private const val US_CARD = "syscard3u.pce"
    private fun pceCd() = listOf(BiosFile("syscard3.pce", 256 * KB, tr("PC Engine CD games: the System Card 3"), listOf(US_CARD), header = 512))

    /** The PC Engine's System Card there, as the emulator names it: the American one if it's the only one. */
    fun systemCard(): String = if (pceCd()[0].file(dir)?.name == US_CARD) "System Card 3 US" else "System Card 3"

    /** Not the DSP-1, the most common one: the emulator has a stand-in for it. */
    private fun snesChips() = listOf(
        BiosFile("dsp2.rom", 8 * KB, "Dungeon Master"),
        BiosFile("dsp3.rom", 8 * KB, "SD Gundam GX"),
        BiosFile("dsp4.rom", 8 * KB, "Top Gear 3000"),
        BiosFile("st010.rom", 52 * KB, "F1 ROC II: Race of Champions"),
        BiosFile("st011.rom", 52 * KB, "Hayazashi Nidan Morita Shogi"),
    )

    private fun optional() = listOf(
        BiosFile("scph5501.bin", 512 * KB, tr("PlayStation: the console's own, in place of the emulator's"), listOf("scph5500.bin", "scph5502.bin", "scph1001.bin", "scph7001.bin", "scph101.bin", "psxonpsp660.bin")),
        BiosFile("gba_bios.bin", 16 * KB, tr("Game Boy Advance: the console's own, in place of the emulator's")),
        BiosFile("gb_bios.bin", 256, tr("Game Boy: the console's own, in place of the emulator's")),
        BiosFile("gbc_bios.bin", 2304, tr("Game Boy Color: the console's own, in place of the emulator's")),
    )

    fun files(group: Group): List<BiosFile> = when (group) {
        Group.Needed -> fds() + segaCd() + sega32x() + pceCd()
        Group.SnesChips -> snesChips()
        Group.Optional -> optional()
    }

    private fun needed(systemId: String): List<BiosFile> = when (systemId) {
        "fds" -> fds()
        "segacd" -> segaCd()
        "sega32x" -> sega32x()
        "pcenginecd" -> pceCd()
        else -> emptyList()
    }

    /** Whether [systemId]'s games can start in Deckard's own emulator. For the Sega CD, any region's file will do. */
    fun ready(systemId: String): Boolean {
        val files = needed(systemId)
        if (files.isEmpty()) return true
        val dir = dir
        val found = files.count { it.state(dir) == BiosFile.State.Found }
        return if (systemId == "segacd") found > 0 else found == files.size
    }

    /** Why one of [systemId]'s games didn't start, if its BIOS files are why; else null. */
    fun problem(systemId: String): String? {
        val dir = dir
        val bad = needed(systemId).filter { it.state(dir) != BiosFile.State.Found }
        if (bad.isEmpty()) return null
        val name = Systems.byId(systemId)?.name ?: systemId
        val what = if (systemId == "segacd") tr("{0} games need the console's BIOS, the one for the game's region.", name)
        else tr("{0} games need the console's BIOS.", name)
        return what + "\n" + bad.joinToString("\n") { problem(it, dir) } + "\n" + where(dir)
    }

    /** A SNES game's chip whose file, [name], the emulator didn't find. */
    fun chipProblem(name: String): String {
        val dir = dir
        val file = snesChips().firstOrNull { it.name == name } ?: BiosFile(name, -1, "")
        return tr("This game's cartridge has an extra chip, and the emulator needs that chip's file.") + "\n" +
            problem(file, dir) + "\n" + where(dir) + "\n" + tr("Another SNES emulator, such as Snes9x, may play it without the file: choose it in the game's options.")
    }

    private fun problem(f: BiosFile, dir: File) =
        if (f.state(dir) == BiosFile.State.Wrong && f.size > 0) tr("{0} isn't the right file: it should be {1} bytes", f.name, f.size) else tr("{0} is missing", f.name)

    private fun where(dir: File) = tr("Add it in Settings → Emulation → BIOS files, or put it in {0}", dir.path)

    /**
     * Copies the file the player picked to the BIOS folder as [f], whatever its own name. Returns what went
     * wrong, or null. One that was there is kept next to it, as "<name>.old".
     */
    fun add(context: Context, f: BiosFile, uri: Uri): String? {
        val dir = dir
        val part = File(dir, f.name + ".part")
        return try {
            dir.mkdirs()
            // One byte more than it should be is enough to know it's another file.
            val data = context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = java.io.ByteArrayOutputStream()
                val b = ByteArray(16 * 1024)
                while (buf.size() <= f.most) { val n = input.read(b); if (n < 0) break; buf.write(b, 0, n) }
                buf.toByteArray()
            } ?: return tr("That file couldn't be read.")
            if (!f.fits(data.size.toLong())) return tr("That isn't {0}: it should be {1} bytes. Unpack it first if it's in a .zip.", f.name, f.size)
            val to = f.file(dir) ?: File(dir, f.name)
            if (to.isFile) {
                if (to.readBytes().contentEquals(data)) return null
                if (!to.renameTo(File(dir, to.name + ".old"))) return tr("Couldn't write to {0}", dir.path)
            }
            part.writeBytes(data)
            if (part.renameTo(File(dir, f.name))) null else tr("Couldn't write to {0}", dir.path)
        } catch (e: Exception) {
            tr("Couldn't write to {0}", dir.path)
        } finally {
            part.delete()
        }
    }
}
