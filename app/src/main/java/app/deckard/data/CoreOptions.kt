package app.deckard.data

import android.content.Context
import app.deckard.tr
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/** One of a built-in core's own options, as the core describes it (see Native.coreOptions). */
data class CoreOption(
    val key: String,
    val label: String,
    val info: String,
    val category: String,
    val def: String,
    val value: String,
    val visible: Boolean,
    /** Value, and its label. */
    val values: List<Pair<String, String>>,
) {
    fun labelOf(v: String): String {
        val l = values.firstOrNull { it.first == v }?.second ?: v
        // A factor: the picture size it makes
        if (CoreOptions.isFactor(key)) CoreOptions.sizeOf(key, v)?.let { (w, h) -> return "${v}× · ${w}×$h" }
        // Without a name of its own
        return when (l) { "enabled" -> tr("On"); "disabled" -> tr("Off"); else -> l }
    }
    val valueLabel get() = labelOf(value)

    /** On or off now, when that's all it can be ("enabled" and "disabled", whatever the core calls them); null: it has other choices. */
    val on: Boolean? get() {
        if (values.size != 2) return null
        fun side(v: Pair<String, String>): Boolean? = when (labelOf(v.first).lowercase()) {
            tr("On").lowercase(), "on", "enabled", "true", "yes" -> true
            tr("Off").lowercase(), "off", "disabled", "false", "no" -> false
            else -> null
        }
        val sides = values.map { side(it) ?: return null }
        if (sides[0] == sides[1]) return null
        return sides[values.indexOfFirst { it.first == value }.takeIf { it >= 0 } ?: return null]
    }

    /**
     * Its values up to the first that reaches [screen] (width, height), when it's a resolution:
     * more than the screen shows is only work. The current value stays, wherever it is.
     */
    fun cappedTo(screen: Pair<Int, Int>): CoreOption {
        if (!CoreOptions.isResolution(key)) return this
        val reach = values.indexOfFirst { (v, _) -> CoreOptions.fills(key, v, screen) }
        if (reach < 0) return this
        return copy(values = values.filterIndexed { i, (v, _) -> i <= reach || v == value })
    }

    /** The value after [value], round to the first. */
    fun next(step: Int = 1): String {
        if (values.isEmpty()) return value
        val i = values.indexOfFirst { it.first == value }.coerceAtLeast(0)
        return values[Math.floorMod(i + step, values.size)].first
    }
}

/** A core's options, and its categories' names. */
data class CoreOptionList(val options: List<CoreOption>, val categories: Map<String, String>) {
    /** Every resolution option cut at [screen] (see [CoreOption.cappedTo]); null: as the core has them. */
    fun cappedTo(screen: Pair<Int, Int>?): CoreOptionList =
        if (screen == null) this else copy(options = options.map { it.cappedTo(screen) })

    /** Whether it has a resolution to choose. */
    val hasResolution: Boolean get() = shown.any { CoreOptions.isResolution(it.key) }

    /**
     * The one option that sets how big the picture is drawn now, for the quick
     * settings; null when the core has none (2D consoles). The N64 has three:
     * the factor when it's on, else the size for the picture's shape.
     */
    val resolution: CoreOption? get() {
        fun find(key: String) = shown.firstOrNull { it.key == key }
        find("mupen64plus-EnableNativeResFactor")?.takeIf { it.value != "0" }?.let { return it }
        val wide = options.firstOrNull { it.key == "mupen64plus-aspect" }?.value?.startsWith("16:9") == true
        return find(if (wide) "mupen64plus-169screensize" else "mupen64plus-43screensize")
            ?: shown.firstOrNull { CoreOptions.isResolution(it.key) && !it.key.startsWith("mupen64plus") }
            ?: find(CoreOptions.PS1_SHARPER)
    }

    /** The ones Deckard shows: visible, with a choice to make, and not one Deckard sets itself. */
    val shown: List<CoreOption> get() = options.filter { it.visible && it.values.size > 1 && !CoreOptions.managed(it.key) }

    /** The core's everyday settings, in [CoreOptions.basics]' order (empty: the core has no such list). */
    fun basics(core: String): List<CoreOption> =
        CoreOptions.basics[core].orEmpty().mapNotNull { k -> shown.firstOrNull { it.key == k } }

    /** [shown] by category (in the core's order), the uncategorized first; without [basics] when [advanced]. */
    fun grouped(core: String? = null, advanced: Boolean = false): List<Pair<String, List<CoreOption>>> =
        sections(shown.filter { !advanced || core == null || it.key !in CoreOptions.basics[core].orEmpty() })

    /** [basics], under their categories' names too. */
    fun basicsGrouped(core: String): List<Pair<String, List<CoreOption>>> = sections(basics(core))

    private fun sections(opts: List<CoreOption>): List<Pair<String, List<CoreOption>>> =
        opts.groupBy { it.category }.entries
            .sortedBy { if (it.key.isEmpty()) 0 else 1 }
            .map { (k, v) -> (categories[k]?.takeIf { it.isNotBlank() } ?: if (k.isEmpty()) "" else k.replaceFirstChar { it.uppercase() }) to v }
}

object CoreOptions {
    /**
     * Options Deckard sets itself (the DS's screens and touch, the Super Game
     * Boy border): they have their own settings, so they aren't listed.
     */
    private val managedKeys = listOf(
        "melonds_screen_layout", "melonds_number_of_screen_layouts", "melonds_touch_mode", "melonds_show_cursor",
        "melonds_screen_gap", "melonds_hybrid", "mgba_sgb_borders", "mupen64plus-rdp-plugin", "ppsspp_backend",
        // Joey64's Vulkan and software renderers, which the player can't run (GLideN64 it is)
        "mupen64plus-parallel-rdp", "mupen64plus-angrylion",
        // PPSSPP's network: Play together sets it
        "ppsspp_enable_wlan", "ppsspp_change_mac_address", "ppsspp_wlan_channel", "ppsspp_enable_builtin_pro_ad_hoc_server",
        "ppsspp_change_pro_ad_hoc_server_address", "ppsspp_pro_ad_hoc_server_address", "ppsspp_enable_upnp",
        "ppsspp_upnp_use_original_port", "ppsspp_port_offset", "ppsspp_minimum_timeout", "ppsspp_forced_first_connect",
        // The Sega console a game is for, and its Sega CD save (one per game, kept like any other)
        "blastem_system_type", "blastem_scd_system_bram",
        // The PC Engine CD's System Card: the one in the BIOS folder
        "pce_fast_cdbios",
    )

    /** Per core, the settings shown first; the rest are under Advanced. Cores not here show everything at once. */
    val basics: Map<String, List<String>> = mapOf(
        "joey64" to listOf(
            "mupen64plus-aspect", "mupen64plus-43screensize", "mupen64plus-169screensize", "mupen64plus-EnableNativeResFactor",
            "mupen64plus-BilinearMode", "mupen64plus-MultiSampling", "mupen64plus-FXAA", "mupen64plus-txFilterMode",
            "mupen64plus-Framerate", "mupen64plus-cpucore", "mupen64plus-astick-deadzone", "mupen64plus-astick-sensitivity",
            "mupen64plus-pak1",
        ),
        "ppsspp" to listOf(
            "ppsspp_internal_resolution", "ppsspp_cropto16x9", "ppsspp_texture_filtering", "ppsspp_texture_scaling_level",
            "ppsspp_texture_anisotropic_filtering", "ppsspp_mulitsample_level", "ppsspp_frameskip", "ppsspp_cpu_core",
            "ppsspp_button_preference", "ppsspp_language", "ppsspp_analog_deadzone",
        ),
        "pcefast" to listOf(
            "pce_fast_palette", "pce_fast_default_joypad_type_p1", "pce_fast_default_joypad_type_p2",
            "pce_fast_nospritelimit", "pce_fast_ocmultiplier", "pce_fast_cdspeed", "pce_fast_turbo_toggling",
        ),
        "wswan" to listOf("wswan_rotate_display", "wswan_rotate_keymap", "wswan_mono_palette", "wswan_language"),
    )

    fun managed(key: String) = managedKeys.any { key.startsWith(it) }

    /** WideDS's places for the second screen and a game's own elements: each game keeps its own, so Settings doesn't list them. */
    private val perGameKeys = setOf("wideds_place", "wideds_size", "wideds_elements_left", "wideds_elements_right")
    fun perGame(key: String) = key in perGameKeys

    /** The options that choose how big the picture is drawn. */
    private val resolutionKeys = setOf(
        "mupen64plus-EnableNativeResFactor", "mupen64plus-43screensize", "mupen64plus-169screensize", "ppsspp_internal_resolution",
        "melonds_opengl_resolution", "wideds_resolution", "dolphin_efb_scale",
    )
    fun isResolution(key: String) = key in resolutionKeys

    /** The PS1's only step up: twice its own resolution. */
    const val PS1_SHARPER = "pcsx_rearmed_neon_enhancement_enable"

    /** [o]'s value in a few words, for the quick settings: "1440×1080", "3× · 1920×1584", the PS1's "2×". */
    fun resolutionLabel(o: CoreOption): String = when {
        o.key == PS1_SHARPER -> when (o.value) { "enabled" -> "2×"; "disabled" -> "1×"; "width" -> "2× wide"; "height" -> "2× tall"; else -> o.valueLabel }
        isFactor(o.key) -> o.valueLabel
        else -> sizeOf(o.key, o.value)?.let { (w, h) -> (if (o.key == "ppsspp_internal_resolution") "${w / 480}× · " else "") + "$w×$h" } ?: o.valueLabel
    }

    /** The resolutions given as a factor, and the size they multiply (the N64's usual 320×240, the DS's 256×192 screen, WideDS's wider one, the GameCube's 640×528). */
    private val factorBase = mapOf("mupen64plus-EnableNativeResFactor" to (320 to 240), "melonds_opengl_resolution" to (256 to 192),
        "wideds_resolution" to (342 to 192), "dolphin_efb_scale" to (640 to 528))
    fun isFactor(key: String) = key in factorBase

    private val size = Regex("""(\d{3,5})x(\d{3,5})""")

    /** The size [v] draws at: a factor of the console's own size, or the value's own "WxH". */
    fun sizeOf(key: String, v: String): Pair<Int, Int>? =
        if (isFactor(key)) v.toIntOrNull()?.takeIf { it > 0 }?.let { n -> factorBase.getValue(key).let { (w, h) -> w * n to h * n } }
        else size.find(v)?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }

    /** Whether [v] draws at least as big as the picture shows on [screen] (width, height). */
    fun fills(key: String, v: String, screen: Pair<Int, Int>): Boolean {
        val (w, h) = sizeOf(key, v) ?: return false
        // The N64's wide sizes are for a 16:9 picture: the ultrawide ones among them would leave it short.
        if (key == "mupen64plus-169screensize" && abs(w * 9f / (h * 16f) - 1f) > 0.01f) return false
        return w >= screen.first || h >= screen.second
    }

    /** Per core, its resolution options and the values they have, smallest first (known before the core is loaded). */
    private val resolutions: Map<String, Map<String, List<String>>> = mapOf(
        "joey64" to mapOf(
            "mupen64plus-43screensize" to listOf(
                "320x240", "640x480", "960x720", "1280x960", "1440x1080", "1600x1200", "1920x1440", "2240x1680",
                "2560x1920", "2880x2160", "3200x2400", "3520x2640", "3840x2880",
            ),
            "mupen64plus-169screensize" to listOf("640x360", "960x540", "1280x720", "1366x768", "1920x1080", "2560x1440", "3840x2160", "7680x4320"),
        ),
        "ppsspp" to mapOf("ppsspp_internal_resolution" to (1..10).map { "${480 * it}x${272 * it}" }),
        "melondsds" to mapOf("melonds_opengl_resolution" to (1..8).map { "$it" }),
        "wideds" to mapOf("wideds_resolution" to listOf("1", "2", "3", "4", "5", "6", "8")),
        "dolphin" to mapOf("dolphin_efb_scale" to (1..12).map { "$it" }),
    )

    /** What a core needs on for a higher resolution: the DS draws its 3D with OpenGL, the PS1 has just "twice as sharp". */
    private val sharper: Map<String, Map<String, String>> = mapOf(
        "melondsds" to mapOf("melonds_render_mode" to "opengl"),
        "pcsx" to mapOf(PS1_SHARPER to "enabled"),
    )

    /**
     * The DS's clock follows the device's all along. The core's own default sets it only when the
     * game starts, and picking up where you left off then brings back the time it was left at.
     */
    private val clock: Map<String, Map<String, String>> = mapOf("melondsds" to mapOf("melonds_start_time_mode" to "sync"))

    /** A Sega CD backup cartridge for each game, instead of one that every game shares. */
    private val saves: Map<String, Map<String, String>> = mapOf("blastem" to mapOf("blastem_scd_cart_bram" to "per game"))

    /**
     * The games' language and region, as chosen in Settings → Emulation. The DS and the PSP follow
     * the language by themselves (see Native.setLanguage).
     */
    private fun placeOf(context: Context, core: String): Map<String, String> =
        GameLanguage.options(core, GameLanguage.now(context)) + GameRegion.options(core, GameRegion.now(context), null)

    /**
     * Deckard's defaults in place of [core]'s own: each resolution the first
     * that fills this device's screen (the next one up when none matches it,
     * the biggest when none reaches it).
     */
    fun defaults(context: Context, core: String): Map<String, String> {
        val screen = screenSize(context) ?: return placeOf(context, core)
        return defaults(core, screen) + placeOf(context, core)
    }

    internal fun defaults(core: String, screen: Pair<Int, Int>): Map<String, String> =
        sharper[core].orEmpty() + clock[core].orEmpty() + saves[core].orEmpty() + resolutions[core].orEmpty().mapValues { (key, values) ->
            values.firstOrNull { fills(key, it, screen) } ?: values.last()
        }

    /** The screen's size in pixels, wide side first. */
    fun screenSize(context: Context): Pair<Int, Int>? = runCatching {
        val m = (context.getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager)
            .getDisplay(android.view.Display.DEFAULT_DISPLAY).mode
        maxOf(m.physicalWidth, m.physicalHeight) to minOf(m.physicalWidth, m.physicalHeight)
    }.getOrNull()

    /** [defaults]: Deckard's own, in place of the core's (see [CoreOptions.defaults]). */
    fun parse(json: String, defaults: Map<String, String> = emptyMap()): CoreOptionList = runCatching {
        val j = JSONObject(json)
        val arr = j.getJSONArray("options")
        val opts = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val vals = o.getJSONArray("values").let { v -> (0 until v.length()).map { k -> v.getJSONArray(k).let { it.getString(0) to it.getString(1) } } }
            val key = o.getString("key")
            CoreOption(
                key, o.optString("label").ifBlank { key }, o.optString("info"), o.optString("category"),
                defaults[key]?.takeIf { d -> vals.any { it.first == d } } ?: o.optString("def"), o.optString("value"), o.optBoolean("visible", true), vals,
            )
        }
        val cats = j.optJSONObject("categories")?.let { c -> c.keys().asSequence().associateWith { c.optString(it) } } ?: emptyMap()
        CoreOptionList(opts, cats)
    }.getOrDefault(CoreOptionList(emptyList(), emptyMap()))

    private fun cacheFile(context: Context, core: String) = File(File(context.filesDir, "core_options").apply { mkdirs() }, "$core.json")

    /** Kept each time a game starts, so Settings can show the options without a game running. */
    fun saveList(context: Context, core: String, json: String) {
        runCatching {
            val f = cacheFile(context, core)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(json)
            tmp.renameTo(f)
        }
    }

    /** The core's options as last seen, with [chosen] in place; null if no game has run on it yet. */
    fun cached(context: Context, core: String, chosen: Map<String, String>): CoreOptionList? =
        cacheFile(context, core).takeIf { it.isFile }?.let { f ->
            runCatching { parse(f.readText(), defaults(context, core)) }.getOrNull()?.let { l -> l.copy(options = l.options.filterNot { perGame(it.key) }.map { it.copy(value = chosen[it.key] ?: it.def) }) }
        }
}
