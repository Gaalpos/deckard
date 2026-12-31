package app.deckard.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import app.deckard.tr
import java.io.File

/**
 * How a ROM is handed to an emulator:
 * [Path] a plain file path; [Saf] a storage-framework document URI
 * (content://com.android.externalstorage.documents/...), for emulators that
 * were given access to the ROM folder; [Provider] a content URI from
 * Deckard's own file provider with read access granted for this launch.
 */
/**
 * How the ROM is handed over: a plain path, a storage-access URI under the
 * folder the emulator was given, a Deckard file-provider URI, or DuckStation's
 * own "/android_content/…" form of that storage-access URI.
 */
enum class RomRef { Path, Saf, Provider, DuckStation }

/** One part of a launch intent. */
sealed interface Arg {
    data class Action(val action: String) : Arg
    data class Category(val category: String) : Arg
    data class Data(val rom: RomRef) : Arg
    data class Extra(val key: String, val rom: RomRef) : Arg
    data class ExtraBool(val key: String, val value: Boolean) : Arg
}

/** An emulator app: its name and the package/activity pairs it ships as (first installed wins). */
data class EmulatorApp(val id: String, val name: String, val components: List<String>)

/**
 * A way to run a system's games: RetroArch with a core, or a standalone app.
 * [id] is stored per system in settings.
 */
data class LaunchOption(
    val id: String,
    val label: String,
    val app: EmulatorApp,
    /** RetroArch core, e.g. "snes9x" for snes9x_libretro_android.so. */
    val core: String? = null,
    val args: List<Arg> = emptyList(),
    /** Start a fresh task (CLEAR_TASK | CLEAR_TOP), as some emulators need. */
    val clearTask: Boolean = false,
    /** A core inside Deckard (app.deckard.player.BuiltInCores id), run by its own player. */
    val builtIn: String? = null,
) {
    val isRetroArch: Boolean get() = core != null

    /**
     * True when the emulator opens the ROM through Android's storage access,
     * so it must have been given the ROM folder once in its own settings.
     */
    val needsFolderAccess: Boolean get() = args.any { a -> ((a as? Arg.Data)?.rom ?: (a as? Arg.Extra)?.rom).let { it == RomRef.Saf || it == RomRef.DuckStation } }
}

/**
 * Which emulators can run which systems, and how to launch them. Launch
 * details follow ES-DE's Android rules (es_find_rules.xml / es_systems.xml).
 */
object Emulators {
    private const val VIEW = "android.intent.action.VIEW"
    private const val MAIN = "android.intent.action.MAIN"

    val retroArch = EmulatorApp(
        "retroarch", "RetroArch",
        listOf(
            "com.retroarch.aarch64/com.retroarch.browser.retroactivity.RetroActivityFuture",
            "com.retroarch/com.retroarch.browser.retroactivity.RetroActivityFuture",
            "com.retroarch.ra32/com.retroarch.browser.retroactivity.RetroActivityFuture",
        ),
    )
    private val duckStation = EmulatorApp("duckstation", "DuckStation", listOf("com.github.stenzek.duckstation/.EmulationActivity"))
    private val armsx1 = EmulatorApp("armsx1", "ARMSX1", listOf("com.nanodata.armsx/com.armsx2.Main"))
    private val netherSx2 = EmulatorApp("nethersx2", "NetherSX2", listOf("xyz.aethersx2.android/.EmulationActivity"))
    private val armsx2 = EmulatorApp(
        "armsx2", "ARMSX2",
        listOf("come.nanodata.armsx2/com.armsx2.MainActivity", "com.armsx2/.MainActivity", "com.armsx2.nightly/com.armsx2.MainActivity", "come.nanodata.armsx2/kr.co.iefriends.pcsx2.MainActivity"),
    )
    private val ppsspp = EmulatorApp("ppsspp", "PPSSPP", listOf("org.ppsspp.ppssppgold/org.ppsspp.ppsspp.PpssppActivity", "org.ppsspp.ppsspp/.PpssppActivity"))
    private val dolphin = EmulatorApp("dolphin", "Dolphin", listOf("org.dolphinemu.dolphinemu/.ui.main.TvMainActivity"))
    private val melonDs = EmulatorApp("melonds", "melonDS", listOf("me.magnum.melonds/.ui.emulator.EmulatorActivity", "me.magnum.melondualds/me.magnum.melonds.ui.emulator.EmulatorActivity"))
    private val droidDeck = EmulatorApp("droiddeck", "DroidDeck", listOf("com.droiddeck.launcher/com.droiddeck.launcher.FrontEndActivity"))
    private val drastic = EmulatorApp("drastic", "DraStic", listOf("com.dsemu.drastic/.DraSticActivity"))
    private val flycast = EmulatorApp("flycast", "Flycast", listOf("com.flycast.emulator/com.flycast.emulator.MainActivity", "com.flycast.emulator/com.reicast.emulator.MainActivity"))
    private val redream = EmulatorApp("redream", "Redream", listOf("io.recompiled.redream/.MainActivity"))
    private val azahar = EmulatorApp("azahar", "Azahar", listOf("org.azahar_emu.azahar/org.citra.citra_emu.activities.EmulationActivity", "io.github.lime3ds.android/org.citra.citra_emu.activities.EmulationActivity"))
    private val m64fz = EmulatorApp(
        "m64plusfz", "M64Plus FZ",
        listOf("org.mupen64plusae.v3.fzurita.pro/paulscode.android.mupen64plusae.SplashActivity", "org.mupen64plusae.v3.fzurita/paulscode.android.mupen64plusae.SplashActivity"),
    )
    private val mupenAe = EmulatorApp("mupen64plusae", "Mupen64Plus AE", listOf("org.mupen64plusae.v3.alpha/paulscode.android.mupen64plusae.SplashActivity"))
    private val yaba2 = EmulatorApp("yabasanshiro2", "Yaba Sanshiro 2", listOf("org.devmiyax.yabasanshioro2.pro/org.uoyabause.android.Yabause", "org.devmiyax.yabasanshioro2/org.uoyabause.android.Yabause"))
    private val pizzaGba = EmulatorApp("pizzaboygba", "Pizza Boy GBA", listOf("it.dbtecno.pizzaboygbapro/it.dbtecno.pizzaboygbapro.MainActivity", "it.dbtecno.pizzaboygba/it.dbtecno.pizzaboygba.MainActivity"))
    private val myBoy = EmulatorApp("myboy", "My Boy!", listOf("com.fastemulator.gba/.EmulatorActivity"))

    /** Deckard's own player, "installed" whenever Deckard is. */
    private val deckard = EmulatorApp("deckard", "Deckard", listOf("app.deckard/app.deckard.player.PlayerActivity"))

    private fun builtIn(core: app.deckard.player.BuiltInCore) =
        LaunchOption("builtin.${core.id}", tr("{0} (Built-in)", core.name), deckard, builtIn = core.id)

    /** [o] as [systemId] offers it: a built-in emulator not yet tried with that system's games says so. */
    private fun marked(systemId: String, o: LaunchOption): LaunchOption {
        val core = app.deckard.player.BuiltInCores.byId(o.builtIn)
        return if (core == null || !(app.deckard.player.BuiltInCores.isBeta(systemId) || app.deckard.player.BuiltInCores.isBeta(core))) o else o.copy(label = tr("{0} (Built-in, beta)", core.name))
    }

    private fun ra(label: String, core: String) =
        LaunchOption("ra.$core", "$label (RetroArch)", retroArch, core = core)

    private fun standalone(app: EmulatorApp, vararg args: Arg, clear: Boolean = false) =
        LaunchOption("app.${app.id}", app.name, app, args = args.toList(), clearTask = clear)

    private val nesCores = listOf(builtIn(app.deckard.player.BuiltInCores.fceumm), ra("Mesen", "mesen"), ra("Nestopia UE", "nestopia"), ra("FCEUmm", "fceumm"), ra("QuickNES", "quicknes"))
    private val snesCores = listOf(builtIn(app.deckard.player.BuiltInCores.mesens), ra("Snes9x", "snes9x"), ra("Snes9x 2010", "snes9x2010"), ra("bsnes", "bsnes"), ra("Mesen-S", "mesen-s"))
    private val gbCores = listOf(builtIn(app.deckard.player.BuiltInCores.mgba), ra("Gambatte", "gambatte"), ra("SameBoy", "sameboy"), ra("mGBA", "mgba"), ra("Gearboy", "gearboy"))
    private val blastem = builtIn(app.deckard.player.BuiltInCores.blastem)
    private val segaCores = listOf(blastem, ra("Genesis Plus GX", "genesis_plus_gx"), ra("PicoDrive", "picodrive"))
    private val arcadeCores = listOf(ra("FinalBurn Neo", "fbneo"), ra("MAME 2003-Plus", "mame2003_plus"), ra("MAME", "mamearcade"))
    private val pceCores = listOf(builtIn(app.deckard.player.BuiltInCores.pcefast), ra("Beetle PCE FAST", "mednafen_pce_fast"), ra("Beetle PCE", "mednafen_pce"))

    private val psxApps = listOf(
        standalone(duckStation, Arg.ExtraBool("resumeState", false), Arg.Extra("bootPath", RomRef.DuckStation), clear = true),
        standalone(armsx1, Arg.Data(RomRef.Saf)),
    )

    /** Options per system, in the order they're offered: Deckard's own core first where there is one (the default, see [resolve]). */
    private val bySystem: Map<String, List<LaunchOption>> = mapOf(
        "nes" to nesCores,
        "fds" to nesCores.take(4),
        "snes" to snesCores,
        "gb" to gbCores,
        "gbc" to gbCores,
        "gba" to listOf(
            builtIn(app.deckard.player.BuiltInCores.mgba), ra("mGBA", "mgba"), ra("gpSP", "gpsp"), ra("VBA-M", "vbam"),
            standalone(pizzaGba, Arg.Extra("rom_uri", RomRef.Saf), clear = true),
            standalone(myBoy, Arg.Action(VIEW), Arg.Data(RomRef.Saf)),
        ),
        "nds" to listOf(
            builtIn(app.deckard.player.BuiltInCores.melondsds),
            builtIn(app.deckard.player.BuiltInCores.wideds),
            standalone(melonDs, Arg.Action("me.magnum.melonds.LAUNCH_ROM"), Arg.Extra("uri", RomRef.Saf)),
            standalone(drastic, Arg.Data(RomRef.Saf), clear = true),
            ra("melonDS DS", "melondsds"), ra("melonDS", "melonds"), ra("DeSmuME", "desmume"),
        ),
        "n64" to listOf(
            builtIn(app.deckard.player.BuiltInCores.joey64),
            ra("Mupen64Plus-Next", "mupen64plus_next_gles3"), ra("ParaLLEl N64", "parallel_n64"),
            standalone(m64fz, Arg.Action(VIEW), Arg.Data(RomRef.Saf)),
            standalone(mupenAe, Arg.Action(VIEW), Arg.Data(RomRef.Saf)),
        ),
        "gc" to listOf(
            builtIn(app.deckard.player.BuiltInCores.dolphin),
            standalone(dolphin, Arg.Action(MAIN), Arg.Category("android.intent.category.LEANBACK_LAUNCHER"), Arg.Extra("AutoStartFile", RomRef.Saf)),
            ra("Dolphin", "dolphin"),
        ),
        "wii" to listOf(
            standalone(dolphin, Arg.Action(MAIN), Arg.Category("android.intent.category.LEANBACK_LAUNCHER"), Arg.Extra("AutoStartFile", RomRef.Saf)),
            ra("Dolphin", "dolphin"),
        ),
        "n3ds" to listOf(standalone(azahar, Arg.Data(RomRef.Saf), clear = true), ra("Azahar", "azahar")),
        "virtualboy" to listOf(ra("Beetle VB", "mednafen_vb")),
        "pokemini" to listOf(ra("PokeMini", "pokemini")),
        "gw" to listOf(ra("Handheld Electronic", "gw")),
        "sg-1000" to listOf(blastem, ra("Genesis Plus GX", "genesis_plus_gx"), ra("Gearsystem", "gearsystem")),
        "mastersystem" to listOf(blastem, ra("Genesis Plus GX", "genesis_plus_gx"), ra("Gearsystem", "gearsystem"), ra("PicoDrive", "picodrive")),
        "genesis" to segaCores,
        "megadrive" to segaCores,
        "gamegear" to listOf(blastem, ra("Genesis Plus GX", "genesis_plus_gx"), ra("Gearsystem", "gearsystem")),
        "segacd" to segaCores,
        "sega32x" to listOf(blastem, ra("PicoDrive", "picodrive")),
        "saturn" to listOf(
            ra("Beetle Saturn", "mednafen_saturn"), ra("YabaSanshiro", "yabasanshiro"),
            standalone(yaba2, Arg.Action(VIEW), Arg.Extra("org.uoyabause.android.FileNameUri", RomRef.Saf), clear = true),
        ),
        "dreamcast" to listOf(
            standalone(flycast, Arg.Action(VIEW), Arg.Data(RomRef.Saf)),
            ra("Flycast", "flycast"),
            standalone(redream, Arg.Action(VIEW), Arg.Data(RomRef.Saf)),
        ),
        "psx" to listOf(builtIn(app.deckard.player.BuiltInCores.pcsx)) + psxApps + listOf(ra("Beetle PSX HW", "mednafen_psx_hw"), ra("Beetle PSX", "mednafen_psx"), ra("PCSX ReARMed", "pcsx_rearmed"), ra("SwanStation", "swanstation")),
        "ps2" to listOf(
            standalone(netherSx2, Arg.Action(MAIN), Arg.Extra("bootPath", RomRef.Saf), clear = true),
            standalone(armsx2, Arg.Action(VIEW), Arg.Data(RomRef.Saf)),
        ),
        // DroidDeck reads the game file (its id inside) and starts the game.
        "droiddeck" to listOf(standalone(droidDeck, Arg.Action(VIEW), Arg.Data(RomRef.Saf))),
        "psp" to listOf(
            builtIn(app.deckard.player.BuiltInCores.ppsspp),
            standalone(ppsspp, Arg.Action(VIEW), Arg.Category("android.intent.category.DEFAULT"), Arg.Data(RomRef.Saf)),
            ra("PPSSPP", "ppsspp"),
        ),
        "pcengine" to pceCores,
        "pcenginecd" to pceCores,
        "ngp" to listOf(builtIn(app.deckard.player.BuiltInCores.ngp), ra("Beetle NeoPop", "mednafen_ngp")),
        "ngpc" to listOf(builtIn(app.deckard.player.BuiltInCores.ngp), ra("Beetle NeoPop", "mednafen_ngp")),
        "neogeo" to arcadeCores,
        "arcade" to arcadeCores,
        "wonderswan" to listOf(builtIn(app.deckard.player.BuiltInCores.wswan), ra("Beetle Cygne", "mednafen_wswan")),
        "wonderswancolor" to listOf(builtIn(app.deckard.player.BuiltInCores.wswan), ra("Beetle Cygne", "mednafen_wswan")),
        "atari2600" to listOf(ra("Stella", "stella")),
        "atari5200" to listOf(ra("a5200", "a5200")),
        "atari7800" to listOf(ra("ProSystem", "prosystem")),
        "atarilynx" to listOf(ra("Handy", "handy"), ra("Beetle Lynx", "mednafen_lynx")),
        "atarijaguar" to listOf(ra("Virtual Jaguar", "virtualjaguar")),
        "colecovision" to listOf(ra("Gearcoleco", "gearcoleco"), ra("blueMSX", "bluemsx")),
        "intellivision" to listOf(ra("FreeIntv", "freeintv")),
        "vectrex" to listOf(ra("vecx", "vecx")),
        "3do" to listOf(ra("Opera", "opera")),
        "msx" to listOf(ra("blueMSX", "bluemsx"), ra("fMSX", "fmsx")),
        "c64" to listOf(ra("VICE", "vice_x64")),
        "amiga" to listOf(ra("PUAE", "puae")),
        "dos" to listOf(ra("DOSBox Pure", "dosbox_pure")),
        "pico8" to listOf(ra("fake-08", "fake08")),
    ).mapValues { (system, options) -> options.map { marked(system, it) } }

    /** The built-in emulator that plays [systemId] unless another is chosen, if one does. */
    fun coreOf(systemId: String): String? = options(systemId).firstNotNullOfOrNull { it.builtIn }

    /** The systems the built-in emulator [core] plays. */
    fun systemsOn(core: String): List<GameSystem> = Systems.all.filter { s -> options(s.id).any { it.builtIn == core } }

    fun options(systemId: String): List<LaunchOption> = bySystem[systemId].orEmpty()

    /** The installed component for [app], or null if the app isn't installed. */
    fun installedComponent(context: Context, app: EmulatorApp): ComponentName? =
        app.components.firstNotNullOfOrNull { c ->
            val pkg = c.substringBefore('/')
            val cls = c.substringAfter('/').let { if (it.startsWith(".")) pkg + it else it }
            val installed = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
            if (installed) ComponentName(pkg, cls) else null
        }

    fun isInstalled(context: Context, option: LaunchOption): Boolean = installedComponent(context, option.app) != null

    /**
     * The option to use: the choice made in Deckard, else Deckard's built-in
     * player when the system has one, else the one picked in ES-DE
     * ([esDeLabel]), else the first installed one. Choices whose app
     * isn't installed are skipped.
     */
    fun resolve(context: Context, systemId: String, savedId: String?, esDeLabel: String? = null): LaunchOption? {
        val all = options(systemId)
        return all.firstOrNull { it.id == savedId && isInstalled(context, it) }
            // Deckard's own player first, before ES-DE's pick: achievements and the menu button work there.
            // Not without the BIOS it needs, though: another emulator may do without (PicoDrive plays the 32X that way).
            ?: all.firstOrNull { it.builtIn != null && Bios.ready(systemId) }
            ?: esDeLabel?.let { l -> all.firstOrNull { it.matchesEsDe(l) && isInstalled(context, it) } }
            ?: all.firstOrNull { it.builtIn == null && isInstalled(context, it) }
            ?: all.firstOrNull { it.builtIn != null }
    }

    /** "FCEUmm" matches "FCEUmm (RetroArch)"; "DuckStation (Standalone)" matches DuckStation. */
    private fun LaunchOption.matchesEsDe(label: String): Boolean {
        val standalone = label.endsWith("(Standalone)")
        val name = label.removeSuffix("(Standalone)").trim().removeSuffix(" - Current").trim()
        return if (standalone) !isRetroArch && app.name.equals(name, ignoreCase = true)
        else isRetroArch && this.label.removeSuffix(" (RetroArch)").equals(name, ignoreCase = true)
    }

    // ---- launching ----

    private const val PROVIDER_SUFFIX = ".roms"

    /** The storage-access document id of [f]: "primary:ROMs/psx" or "1234-ABCD:Games". */
    private fun docId(f: File): String {
        val internal = Environment.getExternalStorageDirectory().path
        val p = f.path
        return when {
            p == internal -> "primary:"
            p.startsWith("$internal/") -> "primary:" + p.removePrefix("$internal/")
            p.startsWith("/storage/") -> {
                val rest = p.removePrefix("/storage/")
                rest.substringBefore('/') + ":" + rest.substringAfter('/', "")
            }
            else -> "primary:" + p.trimStart('/')
        }
    }

    /** content://com.android.externalstorage.documents/tree/<folder>/document/<file> for [file]. */
    fun safUri(file: File, tree: File): Uri =
        Uri.Builder().scheme("content").authority(EXTERNAL_STORAGE)
            .appendPath("tree").appendPath(docId(tree))
            .appendPath("document").appendPath(docId(file))
            .build()

    private const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"

    /**
     * DuckStation's own name for a storage-access file, which its engine opens
     * directly: /android_content/<authority>/tree@primary/ROMs/psx/document@primary/ROMs/psx/Game.chd
     */
    fun duckStationPath(file: File, tree: File): String {
        fun part(kind: String, id: String) = "/$kind@" + id.substringBefore(':') +
            id.substringAfter(':', "").let { if (it.isEmpty()) "" else "/$it" }
        return "/android_content/$EXTERNAL_STORAGE" + part("tree", docId(tree)) + part("document", docId(file))
    }

    /**
     * The folder DuckStation was given that holds [file], read from its
     * settings when Android lets Deckard see them; null otherwise.
     */
    private fun duckStationTree(file: File): File? = runCatching {
        val ini = File(Environment.getExternalStorageDirectory(), "Android/data/${duckStation.components.first().substringBefore('/')}/files/settings.ini")
        ini.readLines()
            .filter { it.trimStart().startsWith("RecursivePaths") || it.trimStart().startsWith("Paths") }
            .mapNotNull { pseudoToFolder(it.substringAfter('=').trim()) }
            .filter { file.path.startsWith(it.path + "/") }
            .maxByOrNull { it.path.length }
    }.getOrNull()

    /** "/android_content/<authority>/tree@primary/ROMs/psx" → /storage/emulated/0/ROMs/psx. */
    private fun pseudoToFolder(pseudo: String): File? {
        val tree = pseudo.substringAfter("/tree@", "").substringBefore("/document@").ifEmpty { return null }
        val volume = tree.substringBefore('/')
        val rest = tree.substringAfter('/', "")
        val base = if (volume == "primary") Environment.getExternalStorageDirectory().path else "/storage/$volume"
        return File(if (rest.isEmpty()) base else "$base/$rest")
    }

    /**
     * Builds the launch intent. Storage-access URIs use [systemFolder] (the
     * system's ROM folder, e.g. ROMs/psx) as the tree: the emulator must have
     * been given that folder in its own settings.
     */
    fun intentFor(context: Context, option: LaunchOption, game: Game, systemFolder: File): Intent? {
        val component = installedComponent(context, option.app) ?: return null
        val file = game.file
        val intent = Intent().setComponent(component)
        fun rom(ref: RomRef): String = when (ref) {
            RomRef.Path -> file.path
            RomRef.Saf -> safUri(file, systemFolder).toString()
            RomRef.Provider -> providerUri(context, file).toString()
            RomRef.DuckStation -> duckStationPath(file, duckStationTree(file) ?: systemFolder)
        }
        fun romUri(ref: RomRef): Uri = when (ref) {
            RomRef.Path -> Uri.fromFile(file)
            RomRef.Saf, RomRef.DuckStation -> safUri(file, systemFolder)
            RomRef.Provider -> providerUri(context, file)
        }
        if (option.builtIn != null) {
            intent.putExtra(app.deckard.player.PlayerActivity.EXTRA_CORE, option.builtIn)
            intent.putExtra(app.deckard.player.PlayerActivity.EXTRA_ROM, file.path)
            intent.putExtra(app.deckard.player.PlayerActivity.EXTRA_TITLE, game.title)
            intent.putExtra(app.deckard.player.PlayerActivity.EXTRA_SYSTEM, game.systemId)
        }
        if (option.core != null) {
            val pkg = component.packageName
            intent.putExtra("ROM", file.path)
            intent.putExtra("LIBRETRO", "/data/data/$pkg/cores/${option.core}_libretro_android.so")
            intent.putExtra("CONFIGFILE", "${Environment.getExternalStorageDirectory().path}/Android/data/$pkg/files/retroarch.cfg")
        }
        var usesProvider = false
        option.args.forEach { a ->
            when (a) {
                is Arg.Action -> intent.action = a.action
                is Arg.Category -> intent.addCategory(a.category)
                is Arg.Data -> { intent.data = romUri(a.rom); usesProvider = usesProvider || a.rom == RomRef.Provider }
                is Arg.Extra -> { intent.putExtra(a.key, rom(a.rom)); usesProvider = usesProvider || a.rom == RomRef.Provider }
                is Arg.ExtraBool -> intent.putExtra(a.key, a.value)
            }
        }
        if (usesProvider) {
            // Extras don't carry URI grants, so the ROM's folder goes in the
            // clip data with a prefix grant: the emulator can open the ROM and
            // the files next to it (a .cue's .bin tracks, an .m3u's discs).
            val folderUri = providerUri(context, file.parentFile ?: file)
            intent.clipData = android.content.ClipData.newRawUri("rom", folderUri).apply {
                addItem(android.content.ClipData.Item(providerUri(context, file)))
            }
            intent.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
        // Emulators run in their own task, so B in Deckard never lands inside one.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // The player: a task Android kept from a game whose process is gone mustn't come back instead.
        if (option.clearTask || option.builtIn != null) intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return intent
    }

    private fun providerUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, context.packageName + PROVIDER_SUFFIX, file)

    /** Why a launch can't happen, for the message shown instead. */
    sealed interface LaunchResult {
        data object Started : LaunchResult
        data class Failed(val message: String) : LaunchResult
    }

    /** [state]: a save state to start at (the built-in player only). */
    fun launch(context: Context, option: LaunchOption, game: Game, systemFolder: File, state: String? = null): LaunchResult {
        val intent = intentFor(context, option, game, systemFolder)
            ?: return LaunchResult.Failed(tr("{0} isn't installed.", option.app.name))
        if (state != null && option.builtIn != null) intent.putExtra(app.deckard.player.PlayerActivity.EXTRA_STATE, state)
        return try {
            context.startActivity(intent)
            LaunchResult.Started
        } catch (e: android.content.ActivityNotFoundException) {
            LaunchResult.Failed(tr("{0} couldn't be opened.", option.app.name))
        } catch (e: SecurityException) {
            LaunchResult.Failed(tr("{0} didn't allow Deckard to start it.", option.app.name))
        } catch (e: RuntimeException) {
            LaunchResult.Failed(tr("{0} couldn't be started: {1}", option.app.name, e.message))
        }
    }
}
