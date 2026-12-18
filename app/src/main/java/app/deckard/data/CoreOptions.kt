package app.deckard.data

import android.content.Context
import org.json.JSONObject
import java.io.File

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
        return l
    }
    val valueLabel get() = labelOf(value)

    /**
     * Its values up to the first that reaches [screen] (width, height), when it's a resolution:
     * more than the screen shows is only work. The current value stays, wherever it is.
     */
    fun cappedTo(screen: Pair<Int, Int>): CoreOption {
        if (!CoreOptions.isResolution(key)) return this
        val reach = values.indexOfFirst { (v, _) ->
            CoreOptions.sizeOf(key, v)?.let { (w, h) -> w >= screen.first || h >= screen.second } == true
        }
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
    )

    fun managed(key: String) = managedKeys.any { key.startsWith(it) }

    /** The options that choose how big the picture is drawn. */
    private val resolutionKeys = setOf(
        "mupen64plus-EnableNativeResFactor", "mupen64plus-43screensize", "mupen64plus-169screensize", "ppsspp_internal_resolution",
        "melonds_opengl_resolution",
    )
    fun isResolution(key: String) = key in resolutionKeys

    /** The resolutions given as a factor, and the size they multiply (the N64's usual 320×240, the DS's 256×192 screen). */
    private val factorBase = mapOf("mupen64plus-EnableNativeResFactor" to (320 to 240), "melonds_opengl_resolution" to (256 to 192))
    fun isFactor(key: String) = key in factorBase

    private val size = Regex("""(\d{3,5})x(\d{3,5})""")

    /** The size [v] draws at: a factor of the N64's 320×240, or the value's own "WxH". */
    fun sizeOf(key: String, v: String): Pair<Int, Int>? =
        if (isFactor(key)) v.toIntOrNull()?.takeIf { it > 0 }?.let { n -> factorBase.getValue(key).let { (w, h) -> w * n to h * n } }
        else size.find(v)?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }

    /** The screen's size in pixels, wide side first. */
    fun screenSize(context: Context): Pair<Int, Int>? = runCatching {
        val m = (context.getSystemService(Context.DISPLAY_SERVICE) as android.hardware.display.DisplayManager)
            .getDisplay(android.view.Display.DEFAULT_DISPLAY).mode
        maxOf(m.physicalWidth, m.physicalHeight) to minOf(m.physicalWidth, m.physicalHeight)
    }.getOrNull()

    fun parse(json: String, chosen: Map<String, String> = emptyMap()): CoreOptionList = runCatching {
        val j = JSONObject(json)
        val arr = j.getJSONArray("options")
        val opts = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val vals = o.getJSONArray("values").let { v -> (0 until v.length()).map { k -> v.getJSONArray(k).let { it.getString(0) to it.getString(1) } } }
            val key = o.getString("key")
            CoreOption(
                key, o.optString("label").ifBlank { key }, o.optString("info"), o.optString("category"),
                o.optString("def"), chosen[key] ?: o.optString("value"), o.optBoolean("visible", true), vals,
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
            runCatching { parse(f.readText()) }.getOrNull()?.let { l -> l.copy(options = l.options.map { it.copy(value = chosen[it.key] ?: it.def) }) }
        }
}
