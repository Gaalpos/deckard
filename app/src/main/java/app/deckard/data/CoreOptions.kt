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
    fun labelOf(v: String) = values.firstOrNull { it.first == v }?.second ?: v
    val valueLabel get() = labelOf(value)

    /** The value after [value], round to the first. */
    fun next(step: Int = 1): String {
        if (values.isEmpty()) return value
        val i = values.indexOfFirst { it.first == value }.coerceAtLeast(0)
        return values[Math.floorMod(i + step, values.size)].first
    }
}

/** A core's options, and its categories' names. */
data class CoreOptionList(val options: List<CoreOption>, val categories: Map<String, String>) {
    /** The ones Deckard shows: visible, with a choice to make, and not one Deckard sets itself. */
    val shown: List<CoreOption> get() = options.filter { it.visible && it.values.size > 1 && !CoreOptions.managed(it.key) }

    /** [shown] by category (in the core's order), the uncategorized first. */
    fun grouped(): List<Pair<String, List<CoreOption>>> =
        shown.groupBy { it.category }.entries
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
        "melonds_screen_gap", "melonds_hybrid", "mgba_sgb_borders",
    )

    fun managed(key: String) = managedKeys.any { key.startsWith(it) }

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
