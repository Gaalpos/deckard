package app.deckard.player

import android.os.Environment
import app.deckard.tr
import java.io.File

/** A libretro core shipped inside Deckard (built by native/build-cores.sh). */
data class BuiltInCore(val id: String, val name: String, val license: String, val plays: String = "") {
    val lib: String get() = "libcore_$id.so"
}

object BuiltInCores {
    val fceumm = BuiltInCore("fceumm", "FCEUmm", "GPL-2.0", "NES")
    val mgba = BuiltInCore("mgba", "mGBA", "MPL-2.0", tr("Game Boy, Game Boy Color and GBA"))
    val mesens = BuiltInCore("mesens", "Mesen-S", "GPL-3.0", "SNES")
    val melondsds = BuiltInCore("melondsds", "melonDS DS", "GPL-3.0", "Nintendo DS")
    /** Joey64's N64 core (Mupen64Plus-Next fork), drawn with GLideN64 on OpenGL ES. */
    val joey64 = BuiltInCore("joey64", "Joey64", "GPL-2.0-or-later", "Nintendo 64")
    /** PPSSPP's libretro core, on OpenGL ES; its assets are copied to the BIOS folder (see [ensurePpssppAssets]). */
    val ppsspp = BuiltInCore("ppsspp", "PPSSPP", "GPL-2.0-or-later", "PSP")

    /** PCSX-ReARMed: the PS1 on ARM (NEON GPU, dynarec); its HLE BIOS when the BIOS folder has no real one. */
    val pcsx = BuiltInCore("pcsx", "PCSX-ReARMed", "GPL-2.0-or-later", "PlayStation")

    /** libretro's Dolphin, on OpenGL ES 3.2; its Sys folder is copied to the BIOS folder (see [ensureDolphinAssets]). */
    val dolphin = BuiltInCore("dolphin", "Dolphin", "GPL-2.0-or-later", "GameCube")

    val all = listOf(fceumm, mgba, mesens, melondsds, joey64, ppsspp, pcsx, dolphin)

    fun byId(id: String?): BuiltInCore? = all.firstOrNull { it.id == id }

    private val storage: File get() = Environment.getExternalStorageDirectory()

    /** Deckard's own folder in shared storage: saves and states live here, so they can be synced. */
    val home: File get() = File(storage, "Deckard")

    fun saveDir(systemId: String) = File(home, "saves/$systemId")
    fun stateDir(systemId: String) = File(home, "states/$systemId")

    /**
     * PPSSPP reads its fonts, compatibility lists and atlases from
     * <BIOS folder>/PPSSPP. Copied from the APK's assets/ppsspp the first time
     * and again after each Deckard update (other files there are left alone).
     */
    fun ensurePpssppAssets(context: android.content.Context) = ensureAssets(context, "ppsspp", File(systemDir(), "PPSSPP"))

    /** Dolphin's Sys folder, at <BIOS folder>/dolphin-emu/Sys, the same way. */
    fun ensureDolphinAssets(context: android.content.Context) = ensureAssets(context, "dolphin", File(systemDir(), "dolphin-emu"))

    private fun ensureAssets(context: android.content.Context, assets: String, dir: File) {
        val stamp = File(dir, ".deckard-assets")
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toString() }.getOrDefault("0")
        if (stamp.isFile && runCatching { stamp.readText() }.getOrNull() == version) return
        fun copy(asset: String, to: File) {
            val children = context.assets.list(asset).orEmpty()
            if (children.isEmpty()) {
                to.parentFile?.mkdirs()
                context.assets.open(asset).use { input -> to.outputStream().use { input.copyTo(it) } }
            } else children.forEach { copy("$asset/$it", File(to, it)) }
        }
        runCatching {
            copy(assets, dir)
            stamp.writeText(version)
        }
    }

    /** BIOS files: the device's Bios folder, else RetroArch's system folder, else Deckard/bios. */
    fun systemDir(): File =
        listOf(File(storage, "Bios"), File(storage, "RetroArch/system")).firstOrNull { it.isDirectory }
            ?: File(home, "bios").also { it.mkdirs() }
}
