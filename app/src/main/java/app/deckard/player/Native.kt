package app.deckard.player

/** The built-in player's libretro frontend (src/main/cpp/player.cpp). */
object Native {
    init {
        System.loadLibrary("deckard_player")
    }

    /** Loads a core (e.g. "libcore_mgba.so") and a game; null on success, else what went wrong. */
    @JvmStatic external fun load(coreLib: String, rom: String, systemDir: String, saveDir: String, sram: String): String?
    /** The file for a SNES cartridge's chip that Mesen-S didn't find in [load], or null. */
    @JvmStatic external fun missingChip(): String?
    @JvmStatic external fun unload()
    /** The core asked to stop (Joey64: a room it couldn't join); asking clears it. */
    @JvmStatic external fun shutdownAsked(): Boolean
    /** The newest netplay line worth showing, or null; asking clears it. */
    @JvmStatic external fun netplayNote(): String?
    /** Leaving a room: ends the core's wait on it at once. */
    @JvmStatic external fun netplayAbort()

    // GL thread
    @JvmStatic external fun surfaceCreated()
    @JvmStatic external fun surfaceChanged(width: Int, height: Int)
    @JvmStatic external fun drawFrame(nowNanos: Long, refreshRate: Float, paused: Boolean)

    /** RETRO_DEVICE_ID_JOYPAD_* bits of the buttons [player] (0 or 1) holds now. */
    @JvmStatic external fun setButtons(player: Int, mask: Int)
    @JvmStatic external fun clearButtons()

    @JvmStatic external fun saveSram(): Boolean
    /** Puts an in-game save into the running game and resets it; false when the core doesn't share its save. */
    @JvmStatic external fun loadSram(path: String): Boolean
    /** Before the GL view pauses: Dolphin's state, which only its GL thread can take, for the next [saveState] to write. */
    @JvmStatic external fun captureState()
    @JvmStatic external fun saveState(path: String): Boolean
    @JvmStatic external fun loadState(path: String): Boolean
    /** The cheat codes that are on, as the core reads them (see [Cheats.forCore]); they count from the next frame. */
    @JvmStatic external fun setCheats(codes: Array<String>)
    @JvmStatic external fun reset()
    /** How many discs the game has (an .m3u's), and which is in, from 0. */
    @JvmStatic external fun discs(): IntArray
    @JvmStatic external fun setDisc(index: Int): Boolean
    /** What the game wants from [player]'s motors: the strong one << 16 | the weak one, each 0..65535. */
    @JvmStatic external fun rumble(player: Int): Int

    /** Core frames per normal frame: 1, or the fast-forward speed. */
    @JvmStatic external fun setFastForward(speed: Int)
    /** Rewinds while on (never in hardcore). */
    @JvmStatic external fun setRewinding(on: Boolean)
    /** Keeps the last ~20 seconds for rewind (up to 48 MB). */
    @JvmStatic external fun setRewindEnabled(on: Boolean)
    /** A core option (e.g. "mgba_sgb_borders" to "OFF"); set before [load]. */
    @JvmStatic external fun setOption(key: String, value: String)
    /** The player's name, for the cores that ask (PPSSPP's nickname). Before the game loads. */
    @JvmStatic external fun setUsername(name: String)
    /** The language emulators and games are told the device is in: libretro's number for it, before the game starts; [texts]: the one their options' texts are in. */
    @JvmStatic external fun setLanguage(retro: Int, texts: Int)
    /** Port 1's libretro device, before the game loads (RETRO_DEVICE_JOYPAD = 1). */
    @JvmStatic external fun setPortDevice(device: Int)
    /** What's in port 2, while the game runs (0: nothing). May wait for a frame: not on the main thread. */
    @JvmStatic external fun setSecondPort(device: Int)
    /** The core's options as JSON (see player.cpp): what they are and what they're set to. */
    @JvmStatic external fun coreOptions(): String
    /** ScreenFilter's and Scaling's ordinals. */
    @JvmStatic external fun setScreen(filter: Int, scaling: Int)
    /** Black between pictures, where the game's rate and the screen's suit it. */
    @JvmStatic external fun setBlackFrames(on: Boolean)
    /** Only pictures for a moment, to copy one. True: black frames were running, so wait a few refreshes first. */
    @JvmStatic external fun steady(): Boolean

    // RetroAchievements (achievements.cpp)
    @JvmStatic external fun raStart(user: String, token: String, hardcore: Boolean, consoleId: Int, rom: String)
    @JvmStatic external fun raResponse(id: Int, body: ByteArray?, status: Int)
    @JvmStatic external fun raUserAgentClause(): String
    @JvmStatic external fun raHardcore(): Boolean
    /** The game's achievements as JSON (see achievements.cpp's listJson). */
    @JvmStatic external fun raAchievements(): String
    @JvmStatic external fun raLeaveHardcore()

    /** A touch at view pixels ([x], [y]), or let go. */
    @JvmStatic external fun setPointer(x: Float, y: Float, down: Boolean)
    /** The right stick, -1..1 each way. */
    /** The left stick as an analog stick (N64, PSP); other systems use it as the D-pad. */
    @JvmStatic external fun setLeftStick(player: Int, x: Float, y: Float)
    @JvmStatic external fun setRightStick(player: Int, x: Float, y: Float)
    /** How far L2 and R2 are pressed, 0..1, for the cores that read it (the GameCube's triggers); [clearButtons] lets go of them. */
    @JvmStatic external fun setTriggers(player: Int, left: Float, right: Float)
    /** The DS's Custom layout: on or off, and each screen's left, top and width as fractions of the view (width 0 hides it). */
    @JvmStatic external fun setDsScreens(on: Boolean, tx: Float, ty: Float, tw: Float, bx: Float, by: Float, bw: Float)
    /** A bezel: RGBA pixels (premultiplied) [w] × [h] and its see-through window, in its pixels; null pixels for none. */
    @JvmStatic external fun setBezel(pixels: ByteArray?, w: Int, h: Int, holeX: Int, holeY: Int, holeW: Int, holeH: Int)
    /** How the game is running, for the performance overlay (see [PerfCount]). */
    @JvmStatic external fun perf(): DoubleArray
    @JvmStatic external fun audioStart()
    @JvmStatic external fun audioStop()
}
