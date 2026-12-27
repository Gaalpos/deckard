package app.deckard.data

/**
 * A game system. [id] is the ES-DE folder name (so an ES-DE ROM folder works
 * as is); [aliases] are other folder names people use for it. [raConsole]
 * is the RetroAchievements console id, 0 when RA doesn't support it.
 * [builtIn] marks systems Deckard's own player will run (libretro cores).
 */
data class GameSystem(
    val id: String,
    val name: String,
    val short: String,
    val maker: String,
    val year: Int,
    val exts: Set<String>,
    val raConsole: Int = 0,
    val aliases: Set<String> = emptySet(),
    val builtIn: Boolean = false,
    /** Tile color for the carousel and grid. */
    val color: Long = 0xFF6B7280,
)

object Systems {
    private val disc = setOf("chd", "cue", "iso", "m3u", "pbp", "bin", "img", "ccd", "cso", "zso", "rvz", "gcz", "wbfs", "gdi", "cdi")
    private val zip = setOf("zip", "7z")

    private fun s(
        id: String, name: String, short: String, maker: String, year: Int, exts: String,
        ra: Int = 0, aliases: String = "", builtIn: Boolean = false, color: Long = 0xFF6B7280, zipped: Boolean = true,
    ) = GameSystem(
        id = id, name = name, short = short, maker = maker, year = year,
        exts = exts.split(' ').filter { it.isNotBlank() }.toSet() + (if (zipped) zip else emptySet()),
        raConsole = ra,
        aliases = aliases.split(' ').filter { it.isNotBlank() }.toSet(),
        builtIn = builtIn, color = color,
    )

    val all: List<GameSystem> = listOf(
        // Nintendo
        s("nes", "Nintendo Entertainment System", "NES", "Nintendo", 1983, "nes unf unif fds", ra = 7, aliases = "famicom fc", builtIn = true, color = 0xFFE4002B),
        s("fds", "Famicom Disk System", "FDS", "Nintendo", 1986, "fds", ra = 81, builtIn = true, color = 0xFFC8102E),
        s("snes", "Super Nintendo", "SNES", "Nintendo", 1990, "sfc smc fig swc bs st", ra = 3, aliases = "sfc superfamicom snesna", builtIn = true, color = 0xFF7B5CC8),
        s("n64", "Nintendo 64", "N64", "Nintendo", 1996, "n64 z64 v64 ndd", ra = 2, builtIn = true, color = 0xFF009E3D),
        s("gc", "GameCube", "GC", "Nintendo", 2001, "iso rvz gcz ciso gcm dol elf m3u", ra = 16, aliases = "gamecube ngc", color = 0xFF6A5ACD, zipped = false),
        s("wii", "Wii", "Wii", "Nintendo", 2006, "iso rvz wbfs wad gcz ciso", ra = 19, color = 0xFF8FA6B8, zipped = false),
        s("wiiu", "Wii U", "Wii U", "Nintendo", 2012, "wua wud wux rpx", aliases = "", color = 0xFF009AC7, zipped = false),
        s("switch", "Nintendo Switch", "Switch", "Nintendo", 2017, "nsp xci nca nro", color = 0xFFE60012, zipped = false),
        s("gb", "Game Boy", "GB", "Nintendo", 1989, "gb sgb", ra = 4, builtIn = true, color = 0xFF8B956D),
        s("gbc", "Game Boy Color", "GBC", "Nintendo", 1998, "gbc", ra = 6, builtIn = true, color = 0xFF8E44AD),
        s("gba", "Game Boy Advance", "GBA", "Nintendo", 2001, "gba", ra = 5, builtIn = true, color = 0xFF4B3CA7),
        s("nds", "Nintendo DS", "NDS", "Nintendo", 2004, "nds dsi", ra = 18, builtIn = true, color = 0xFF9AA5B1),
        s("n3ds", "Nintendo 3DS", "3DS", "Nintendo", 2011, "3ds cci cxi cia 3dsx app", aliases = "3ds", color = 0xFFCE181E, zipped = false),
        s("virtualboy", "Virtual Boy", "VB", "Nintendo", 1995, "vb vboy", ra = 28, aliases = "vb", builtIn = true, color = 0xFFB71C1C),
        s("pokemini", "Pokémon Mini", "Poké Mini", "Nintendo", 2001, "min", ra = 24, builtIn = true, color = 0xFFFFCB05),
        s("gw", "Game & Watch", "G&W", "Nintendo", 1980, "mgw", aliases = "gameandwatch", builtIn = true, color = 0xFFB0A16B),
        // Sega
        s("sg-1000", "SG-1000", "SG-1000", "Sega", 1983, "sg", ra = 33, aliases = "sg1000", builtIn = true, color = 0xFF2E3B8F),
        s("mastersystem", "Master System", "SMS", "Sega", 1985, "sms", ra = 11, aliases = "sms", builtIn = true, color = 0xFFD32F2F),
        s("genesis", "Sega Genesis", "Genesis", "Sega", 1988, "md gen smd bin 68k sgd", ra = 1, aliases = "megadrive md mega-drive", builtIn = true, color = 0xFF1F1F1F),
        s("megadrive", "Sega Mega Drive", "Mega Drive", "Sega", 1988, "md gen smd bin 68k sgd", ra = 1, builtIn = true, color = 0xFF263238),
        s("gamegear", "Game Gear", "GG", "Sega", 1990, "gg", ra = 15, aliases = "gg", builtIn = true, color = 0xFF37474F),
        s("segacd", "Sega CD", "Sega CD", "Sega", 1991, "chd cue iso m3u bin", ra = 9, aliases = "megacd", builtIn = true, color = 0xFF455A64, zipped = false),
        s("sega32x", "Sega 32X", "32X", "Sega", 1994, "32x bin", ra = 10, aliases = "32x", builtIn = true, color = 0xFFC62828),
        s("saturn", "Sega Saturn", "Saturn", "Sega", 1994, "chd cue iso m3u ccd mds", ra = 39, color = 0xFF5C6BC0, zipped = false),
        s("dreamcast", "Dreamcast", "DC", "Sega", 1998, "chd cdi gdi m3u cue", ra = 40, aliases = "dc", color = 0xFFF57C00, zipped = false),
        // Sony
        s("psx", "PlayStation", "PS1", "Sony", 1994, "chd cue pbp m3u iso img ccd ecm exe", ra = 12, aliases = "ps ps1 playstation", builtIn = true, color = 0xFF9E9E9E, zipped = false),
        s("ps2", "PlayStation 2", "PS2", "Sony", 2000, "chd iso cso zso gz m3u", ra = 21, color = 0xFF283593, zipped = false),
        s("psp", "PlayStation Portable", "PSP", "Sony", 2004, "iso cso chd pbp", ra = 41, builtIn = true, color = 0xFF212121, zipped = false),
        s("psvita", "PlayStation Vita", "Vita", "Sony", 2011, "vpk psvita", aliases = "vita", color = 0xFF0D47A1, zipped = false),
        // NEC / SNK / Bandai / Atari / others
        s("pcengine", "PC Engine", "PCE", "NEC", 1987, "pce sgx", ra = 8, aliases = "tg16 turbografx16 tg-16 pce", builtIn = true, color = 0xFFEF6C00),
        s("pcenginecd", "PC Engine CD", "PCE-CD", "NEC", 1988, "chd cue ccd m3u", ra = 76, aliases = "tg-cd turbografxcd", builtIn = true, color = 0xFFE65100, zipped = false),
        s("ngp", "Neo Geo Pocket", "NGP", "SNK", 1998, "ngp", ra = 14, builtIn = true, color = 0xFF546E7A),
        s("ngpc", "Neo Geo Pocket Color", "NGPC", "SNK", 1999, "ngc ngpc", ra = 14, builtIn = true, color = 0xFF00897B),
        s("neogeo", "Neo Geo", "Neo Geo", "SNK", 1990, "", ra = 27, builtIn = true, color = 0xFFC9A227),
        s("wonderswan", "WonderSwan", "WS", "Bandai", 1999, "ws", ra = 53, builtIn = true, color = 0xFF78909C),
        s("wonderswancolor", "WonderSwan Color", "WSC", "Bandai", 2000, "wsc", ra = 53, builtIn = true, color = 0xFF26A69A),
        s("atari2600", "Atari 2600", "2600", "Atari", 1977, "a26 bin", ra = 25, builtIn = true, color = 0xFF8D6E63),
        s("atari5200", "Atari 5200", "5200", "Atari", 1982, "a52 bin", ra = 50, color = 0xFF6D4C41),
        s("atari7800", "Atari 7800", "7800", "Atari", 1986, "a78 bin", ra = 51, builtIn = true, color = 0xFF5D4037),
        s("atarilynx", "Atari Lynx", "Lynx", "Atari", 1989, "lnx o", ra = 13, aliases = "lynx", builtIn = true, color = 0xFFFF7043),
        s("atarijaguar", "Atari Jaguar", "Jaguar", "Atari", 1993, "j64 jag rom abs cof", ra = 17, aliases = "jaguar", color = 0xFFB71C1C),
        s("colecovision", "ColecoVision", "Coleco", "Coleco", 1982, "col", ra = 44, aliases = "coleco", builtIn = true, color = 0xFF37474F),
        s("intellivision", "Intellivision", "Intv", "Mattel", 1979, "int", ra = 45, builtIn = true, color = 0xFF795548),
        s("vectrex", "Vectrex", "Vectrex", "GCE", 1982, "vec gam", ra = 46, builtIn = true, color = 0xFF424242),
        s("3do", "3DO", "3DO", "Panasonic", 1993, "iso chd cue", ra = 43, color = 0xFF616161, zipped = false),
        s("msx", "MSX", "MSX", "Microsoft", 1983, "rom mx1 mx2 dsk cas", ra = 29, aliases = "msx1 msx2", builtIn = true, color = 0xFF1565C0),
        s("c64", "Commodore 64", "C64", "Commodore", 1982, "d64 t64 prg crt tap", ra = 30, color = 0xFF6D6A9C),
        s("amiga", "Amiga", "Amiga", "Commodore", 1985, "adf hdf lha ipf", ra = 35, color = 0xFFE53935),
        s("dos", "DOS", "DOS", "PC", 1981, "dosz exe com bat", ra = 26, aliases = "pc", color = 0xFF455A64),
        s("pico8", "PICO-8", "PICO-8", "Lexaloffle", 2015, "p8 png", color = 0xFFFF004D, zipped = false),
        // Arcade
        s("arcade", "Arcade", "Arcade", "Various", 1978, "", ra = 27, aliases = "mame fbneo fba cps1 cps2 cps3", builtIn = true, color = 0xFFAD1457),
        s("ports", "Ports", "Ports", "Various", 1990, "sh", color = 0xFF607D8B, zipped = false),
        // PC games installed in DroidDeck: the files its Games page → Frontend files keeps in this folder.
        s("droiddeck", "DroidDeck", "DroidDeck", "Steam and PC stores", 2003,
            "steam epic gog amazon xbox ubisoft ea rockstar battlenet itch gamejolt pcgame droiddeck steamappid url",
            aliases = "steam windows", color = 0xFF1B2838, zipped = false),
    )

    private val byFolder: Map<String, GameSystem> = buildMap {
        all.forEach { sys -> sys.aliases.forEach { put(it, sys) } }
        all.forEach { put(it.id, it) }   // exact ids win over aliases
    }

    fun byId(id: String): GameSystem? = all.firstOrNull { it.id == id }

    /** The system a ROM folder belongs to, by its name (case and spaces ignored). */
    fun forFolder(name: String): GameSystem? =
        byFolder[name.lowercase().replace(" ", "").replace("_", "")] ?: byFolder[name.lowercase()]
}
