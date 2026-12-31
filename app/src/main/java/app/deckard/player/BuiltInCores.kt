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
    /**
     * The DS on one screen in 16:9: a melonDS fork that arranges both screens by itself (Deckard's DS layouts
     * are melonDS DS's only). Offered next to melonDS DS, which stays the one used unless it's chosen.
     */
    val wideds = BuiltInCore("wideds", "WideDS", "GPL-3.0", tr("Nintendo DS in 16:9"))
    /** Joey64's N64 core (Mupen64Plus-Next fork), drawn with GLideN64 on OpenGL ES. */
    val joey64 = BuiltInCore("joey64", "Joey64", "GPL-2.0-or-later", "Nintendo 64")
    /** PPSSPP's libretro core, on OpenGL ES; its assets are copied to the BIOS folder (see [ensurePpssppAssets]). */
    val ppsspp = BuiltInCore("ppsspp", "PPSSPP", "GPL-2.0-or-later", "PSP")

    /** PCSX-ReARMed: the PS1 on ARM (NEON GPU, dynarec); its HLE BIOS when the BIOS folder has no real one. */
    val pcsx = BuiltInCore("pcsx", "PCSX-ReARMed", "GPL-2.0-or-later", "PlayStation")

    /** libretro's Dolphin, on OpenGL ES 3.2; its Sys folder is copied to the BIOS folder (see [ensureDolphinAssets]). */
    val dolphin = BuiltInCore("dolphin", "Dolphin", "GPL-2.0-or-later", "GameCube")

    /** BlastEm: Sega's consoles from the SG-1000 to the 32X. The Sega CD and the 32X need their BIOS (see [app.deckard.data.Bios]). */
    val blastem = BuiltInCore("blastem", "BlastEm", "GPL-3.0", "Sega")

    /** libretro's Beetle cores, from Mednafen. PC Engine CD games need the console's System Card (see [app.deckard.data.Bios]). */
    val pcefast = BuiltInCore("pcefast", "Beetle PCE Fast", "GPL-2.0", "PC Engine")
    val ngp = BuiltInCore("ngp", "Beetle NeoPop", "GPL-2.0", "Neo Geo Pocket")
    val wswan = BuiltInCore("wswan", "Beetle Cygne", "GPL-2.0", "WonderSwan")

    val all = listOf(fceumm, mgba, mesens, melondsds, wideds, joey64, ppsspp, pcsx, dolphin, blastem, pcefast, ngp, wswan)

    /** The systems that haven't been tried with real games yet: marked as beta wherever their emulator is named. */
    private val beta = setOf("fds", "sg-1000", "mastersystem", "genesis", "megadrive", "gamegear", "segacd", "sega32x",
        "pcengine", "pcenginecd", "ngp", "ngpc", "wonderswan", "wonderswancolor")
    fun isBeta(systemId: String) = systemId in beta

    /** Whether [core] itself is new, or every system it plays is one of those. */
    fun isBeta(core: BuiltInCore) = core in setOf(wideds, blastem, pcefast, ngp, wswan)

    /** What goes in port 2 for a second player (a libretro device), or null: [core]'s [systemId] has one controller, or Deckard gives it one. */
    fun secondPort(core: String, systemId: String): Int? = when (core) {
        fceumm.id, mesens.id -> 0x101                                  // their plain pad, whatever they'd have picked for the game
        pcsx.id -> 0x205                                               // a DualShock, as in port 1
        joey64.id, dolphin.id, pcefast.id -> 1
        blastem.id -> if (systemId == "gamegear") null else 1
        else -> null
    }

    /** Whether [core] has nothing in port 2 until a second player comes. The others have an idle pad there from the start. */
    fun emptySecondPort(core: String) = core == dolphin.id

    /** BlastEm's name for [systemId]'s console, where a game's file alone could be taken for another's. */
    fun blastemSystem(systemId: String): String? = when (systemId) {
        "mastersystem" -> "sms"
        "gamegear" -> "gg"
        "sg-1000" -> "sg1000"
        else -> null
    }

    fun byId(id: String?): BuiltInCore? = all.firstOrNull { it.id == id }

    private val storage: File get() = Environment.getExternalStorageDirectory()

    /** Deckard's own folder in shared storage: saves and states live here, so they can be synced. */
    val home: File get() = File(storage, "Deckard")

    fun saveDir(systemId: String) = File(home, "saves/$systemId")
    fun stateDir(systemId: String) = File(home, "states/$systemId")

    /**
     * What the states of the game named [base] are called on [core]: a system's two emulators can't read
     * each other's, so the newer one's have its name in them. The in-game save is the same file for both.
     */
    fun stateName(core: String?, base: String) = if (core == wideds.id) "$base.${wideds.id}" else base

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
