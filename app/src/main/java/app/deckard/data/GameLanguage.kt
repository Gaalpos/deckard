package app.deckard.data

import android.content.Context
import app.deckard.Lang
import app.deckard.tr

/**
 * The language games start in, when they have it. [retro]: libretro's number, which the DS
 * and the PSP follow; [cube]: the GameCube's, where it has it. Each by its own name.
 */
enum class GameLanguage(val label: String, val retro: Int, val cube: String? = null) {
    English("English", 0, "1"),
    Spanish("Español", 3, "4"),
    French("Français", 2, "3"),
    German("Deutsch", 4, "2"),
    Italian("Italiano", 5, "5"),
    Portuguese("Português", 8),
    Dutch("Nederlands", 6, "6"),
    Russian("Русский", 9),
    Japanese("日本語", 1, "0"),
    Korean("한국어", 10, "9"),
    ChineseSimplified("简体中文", 12, "7"),
    ChineseTraditional("繁體中文", 11, "8");

    companion object {
        /** Deckard's own language, as a game's. */
        val ofDeckard: GameLanguage get() = entries.firstOrNull { it.retro == Lang.current.retro } ?: English

        /** The one chosen for games, or null when they follow Deckard's. */
        fun chosen(c: Context): GameLanguage? = Prefs(c).gameLanguage?.let { n -> entries.firstOrNull { it.name == n } }

        fun now(c: Context): GameLanguage = chosen(c) ?: ofDeckard

        /** The options that say it to [core]: the others ask for it themselves, or have none. */
        fun options(core: String, l: GameLanguage): Map<String, String> = when (core) {
            "dolphin" -> l.cube?.takeIf { it != English.cube }?.let { mapOf("dolphin_language" to it) }.orEmpty()
            "ngp" -> if (l == Japanese) mapOf("ngp_language" to "japanese") else emptyMap()
            "wswan" -> if (l == Japanese) mapOf("wswan_language" to "japanese") else emptyMap()
            else -> emptyMap()
        }
    }
}

/** Where the console is from, for a game that runs on several or doesn't say. */
enum class GameRegion(val label: String) {
    Auto(tr("Automatic")), America(tr("America")), Europe(tr("Europe")), Japan(tr("Japan"));

    companion object {
        fun now(c: Context): GameRegion = Prefs(c).gameRegion?.let { n -> entries.firstOrNull { it.name == n } } ?: Auto

        private val named = Regex("""[(\[](?:[^)\]]*[ ,])?(USA|US|U|Europe|EUR?|E|Japan|JP|J|World|W|JU|UE|JUE|Spain|France|Germany|Italy|Australia|Brazil|Korea|Asia|China|Taiwan|Netherlands|Sweden|UK|PAL|NTSC(?:-[UJ])?)(?:[ ,][^)\]]*)?[)\]]""", RegexOption.IGNORE_CASE)

        /** Whether [file]'s name says its region: "Game (USA)". */
        fun isNamed(file: String) = named.containsMatchIn(file)

        /**
         * The options that say it to [core]. Sega games that run on several consoles take the one
         * given; the NES can't tell a European game, so it's one only when its name says nothing.
         * A disc always says its own.
         */
        fun options(core: String, r: GameRegion, file: String?): Map<String, String> = when {
            r == Auto -> emptyMap()
            core == "blastem" -> mapOf("blastem_region" to when (r) { Europe -> "E"; Japan -> "J"; else -> "U" })
            core == "fceumm" && r == Europe && file != null && !isNamed(file) -> mapOf("fceumm_region" to "PAL")
            else -> emptyMap()
        }
    }
}
