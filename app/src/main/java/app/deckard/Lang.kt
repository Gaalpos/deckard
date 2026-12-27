package app.deckard

import android.content.Context
import android.content.Intent
import android.os.Process
import java.util.Locale

/**
 * Deckard's language. Its texts are written in English where they're shown, each inside [tr], which
 * finds its translation in assets/lang/<code>.tsv: one text a line, the English, a tab, the
 * translation. {0}, {1}… are the parts that change, and \n is a line break. A text that isn't in
 * the file shows in English.
 *
 * Read once, when a process starts (many texts are kept from then on), so a change starts Deckard over.
 */
object Lang {
    /** [retro]: libretro's number for it, which emulators and games that follow the device's language use. */
    enum class Language(val code: String, val label: String, val retro: Int) {
        English("en", "English", 0),
        Spanish("es", "Español", 3),
    }

    var current = Language.English
        private set
    private var table: Map<String, String> = emptyMap()

    /** For dates and numbers: English ones look as they always have. */
    val locale: Locale get() = if (current == Language.English) Locale.US else Locale.forLanguageTag(current.code)

    private fun prefs(context: Context) = context.getSharedPreferences("deckard", Context.MODE_PRIVATE)

    /** Until one is chosen: the device's own, when Deckard has it. */
    fun ofDevice(): Language {
        val device = android.content.res.Resources.getSystem().configuration.locales[0]?.language
        return Language.entries.firstOrNull { it.code == device } ?: Language.English
    }

    /** The one chosen in Deckard, or null when it follows the device's. */
    fun chosen(context: Context): Language? =
        prefs(context).getString("language", null)?.let { c -> Language.entries.firstOrNull { it.code == c } }

    fun load(context: Context) {
        current = chosen(context) ?: ofDevice()
        table = if (current == Language.English) emptyMap() else runCatching {
            context.assets.open("lang/${current.code}.tsv").bufferedReader().useLines { read(it) }
        }.getOrDefault(emptyMap())
    }

    internal fun read(lines: Sequence<String>): Map<String, String> =
        lines.filter { '\t' in it }.associate { l -> l.replace("\\n", "\n").let { it.substringBefore('\t') to it.substringAfter('\t') } }

    /** Keeps [language] (null: the device's), and starts Deckard over when that changes what shows. */
    fun choose(context: Context, language: Language?) {
        prefs(context).edit().apply { if (language == null) remove("language") else putString("language", language.code) }.commit()
        if ((language ?: ofDevice()) == current) return
        context.startActivity(
            Intent(context, RestartActivity::class.java).putExtra(RestartActivity.EXTRA_PID, Process.myPid()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun text(english: String): String = table[english] ?: english

    /** Puts [parts] in the places of [text]; one that itself looks like a place stays as it is. */
    internal fun fill(text: String, parts: Array<out Any?>): String = buildString {
        var i = 0
        while (i < text.length) {
            if (text[i] == '{' && i + 2 < text.length && text[i + 2] == '}' && text[i + 1].isDigit()) {
                append(parts.getOrNull(text[i + 1].digitToInt()))
                i += 3
            } else append(text[i++])
        }
    }
}

/** [english] in Deckard's language. */
fun tr(english: String): String = Lang.text(english)

/** The same for a text with parts that change: {0} is the first of [parts]. */
fun tr(english: String, vararg parts: Any?): String = Lang.fill(Lang.text(english), parts)
