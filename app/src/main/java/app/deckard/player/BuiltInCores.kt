package app.deckard.player

import android.os.Environment
import java.io.File

/** A libretro core shipped inside Deckard (built by native/build-cores.sh). */
data class BuiltInCore(val id: String, val name: String, val license: String, val plays: String = "") {
    val lib: String get() = "libcore_$id.so"
}

object BuiltInCores {
    val fceumm = BuiltInCore("fceumm", "FCEUmm", "GPL-2.0", "NES")
    val mgba = BuiltInCore("mgba", "mGBA", "MPL-2.0", "Game Boy, Game Boy Color and GBA")
    val mesens = BuiltInCore("mesens", "Mesen-S", "GPL-3.0", "SNES")
    val melondsds = BuiltInCore("melondsds", "melonDS DS", "GPL-3.0", "Nintendo DS")

    val all = listOf(fceumm, mgba, mesens, melondsds)

    fun byId(id: String?): BuiltInCore? = all.firstOrNull { it.id == id }

    private val storage: File get() = Environment.getExternalStorageDirectory()

    /** Deckard's own folder in shared storage: saves and states live here, so they can be synced. */
    val home: File get() = File(storage, "Deckard")

    fun saveDir(systemId: String) = File(home, "saves/$systemId")
    fun stateDir(systemId: String) = File(home, "states/$systemId")

    /** BIOS files: the device's Bios folder, else RetroArch's system folder, else Deckard/bios. */
    fun systemDir(): File =
        listOf(File(storage, "Bios"), File(storage, "RetroArch/system")).firstOrNull { it.isDirectory }
            ?: File(home, "bios").also { it.mkdirs() }
}
