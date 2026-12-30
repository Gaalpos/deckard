package app.deckard.data

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.deckard.tr
import kotlinx.coroutines.delay

/**
 * The lights around the joysticks (Retroid Pocket 6). They're three of
 * Android's system settings, which Retroid's software follows. Apps can read
 * them but not change them, so changes go through [RetroidService].
 *
 * Retroid has no effects for them, so Deckard makes them: a new color several
 * times a second, only while it or a game of its own is on the screen. The
 * chosen colors are kept in a file meanwhile (both processes read it) and put
 * back when it leaves.
 */
object StickLights {
    internal const val ON = "joystick_light_enabled"          // left,right: "1,1"
    internal const val COLOR = "joystick_led_light_picker_color"   // left,right: "#ffrrggbb,#ffrrggbb"
    internal const val LEVEL = "led_light_brightness_percent"      // 0..1

    /** A few colors one press away; any other is picked with the sliders. */
    val presets = listOf(
        tr("White") to 0xFFFFFF, tr("Red") to 0xFF0000, tr("Orange") to 0xFF6A00, tr("Yellow") to 0xFFD000,
        tr("Green") to 0x00FF00, tr("Cyan") to 0x00FFFF, tr("Blue") to 0x0000FF, tr("Purple") to 0x8A00FF, tr("Pink") to 0xFF2D9B,
    )

    enum class Effect(val label: String, val about: String) {
        Steady(tr("Steady"), tr("The colors stay as they are")),
        Rainbow(tr("Rainbow"), tr("Every color, one after another")),
        Pulse(tr("Pulse"), tr("The colors fade out and in")),
    }

    enum class Side(val label: String) { Both(tr("Both joysticks")), Left(tr("Left joystick")), Right(tr("Right joystick")) }

    /** [left] and [right] are 0xRRGGBB. */
    data class State(val on: Boolean = false, val left: Int = 0xFFFFFF, val right: Int = 0xFFFFFF, val level: Float = 1f) {
        val colorName: String
            get() = if (left != right) tr("Two colors") else presets.firstOrNull { it.second == left }?.first ?: tr("Custom")

        fun color(side: Side) = if (side == Side.Right) right else left
    }

    /** Everything about them, as a game's own settings keep it ([PlayerSettings.lights]). */
    data class Look(val on: Boolean, val left: Int, val right: Int, val level: Float, val effect: Effect, val split: Boolean, val speed: Float) {
        fun toJson(): org.json.JSONObject = org.json.JSONObject().put("on", on).put("left", left).put("right", right)
            .put("level", level.toDouble()).put("effect", effect.name).put("split", split).put("speed", speed.toDouble())

        companion object {
            fun from(o: org.json.JSONObject) = Look(
                o.optBoolean("on"), o.optInt("left", 0xFFFFFF) and 0xFFFFFF, o.optInt("right", 0xFFFFFF) and 0xFFFFFF,
                o.optDouble("level", 1.0).toFloat().coerceIn(0.01f, 1f),
                Effect.entries.firstOrNull { it.name == o.optString("effect") } ?: Effect.Steady,
                o.optBoolean("split"), o.optDouble("speed", 0.5).toFloat().coerceIn(0f, 1f),
            )
        }
    }

    /** The device has them, and the service that changes them. */
    var available by mutableStateOf(false)
        private set
    var state by mutableStateOf(State())
        private set

    private fun busy(key: String) = RetroidService.busy(key)

    fun read(c: Context) {
        fun get(key: String) = runCatching { Settings.System.getString(c.contentResolver, key) }.getOrNull()
        // Which are on their way is asked first: one done in between is then read again a moment later, not read old.
        val onBusy = busy(ON)
        val colorBusy = busy(COLOR)
        val levelBusy = busy(LEVEL)
        val on = get(ON)
        available = (on != null || Build.MODEL == "Retroid Pocket 6") && RetroidService.available
        if (!available) return
        var now = state
        if (!onBusy) now = now.copy(on = on.orEmpty().split(',').any { it.trim() == "1" })
        if (!levelBusy) now = now.copy(level = get(LEVEL)?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f)
        // During an effect the setting holds its color of the moment, not the chosen ones.
        if (!colorBusy && effect == Effect.Steady) {
            val color = get(COLOR).orEmpty()
            now = now.copy(left = rgb(color, 0), right = rgb(color, 1))
            if (now.left != now.right) split = true
        }
        state = now
    }

    // ---- a game's own ----

    /** The usual lights, while a game's own are on the joysticks; also in a file, in case the game's process ends without a goodbye. */
    private var usual: Look? = null
    /** The game's own as last put on or changed. */
    private var worn: Look? = null
    /** The player's: a change goes to the game's own settings, through [onOwn], and the usual ones stay as they are. */
    var own = false
    var onOwn: ((Look) -> Unit)? = null

    private fun look() = Look(state.on, state.left, state.right, state.level, effect, split, speed)

    /** [l] on the joysticks while the game is on the screen; null: the usual ones again. */
    fun wear(l: Look?) {
        if (!showing || !available) return
        if (l == null) { takeOff(); return }
        if (l == worn) return
        keepUsual()
        worn = l
        show(l)
    }

    private fun takeOff() {
        val u = usual ?: return
        usual = null
        worn = null
        show(u)
        forgetUsual()
    }

    /** About to change something: in a game with its own settings, the usual lights are put aside first. */
    private fun changing() { if (own && showing) keepUsual() }

    private fun changed() {
        if (usual == null) return
        val l = look()
        worn = l
        onOwn?.invoke(l)
    }

    private fun show(l: Look) {
        effect = l.effect
        speed = l.speed
        split = l.split
        state = State(l.on, l.left, l.right, l.level)
        put(LEVEL, "${l.level}")
        putColors(l.left, l.right)
        put(ON, if (l.on) "1,1" else "0,0")
        animate()
    }

    private fun usualFile(c: Context) = java.io.File(c.filesDir, "stick-lights-usual.json")

    private fun keepUsual() {
        if (usual != null) return
        val c = app ?: return
        val u = look()
        usual = u
        RetroidService.io.execute { runCatching { usualFile(c).writeText(u.toJson().toString()) } }
    }

    /** After the lights are back: what puts them there is on its way before this. */
    private fun forgetUsual() {
        val c = app ?: return
        RetroidService.io.execute { usualFile(c).delete() }
    }

    /** A game's lights left behind by a process that ended: the usual ones back. */
    private fun recover() {
        val c = app ?: return
        if (usual != null || !available) return
        val f = usualFile(c)
        if (!f.exists()) return
        runCatching { Look.from(org.json.JSONObject(f.readText())) }.getOrNull()?.let(::show)
        forgetUsual()
    }

    fun toggle() {
        changing()
        val on = !state.on
        state = state.copy(on = on)
        put(ON, if (on) "1,1" else "0,0")
        if (on) animate() else if (effect != Effect.Steady) putColors(state.left, state.right)
        changed()
    }

    // ---- effects ----

    var effect by mutableStateOf(Effect.Steady)
        private set

    /** How fast the effect goes, 0..1: 0.5 is its usual speed, 0 four times slower, 1 four times faster. */
    var speed by mutableStateOf(0.5f)
        private set
    /** Times its usual speed. */
    val speedFactor: Float get() = Math.pow(4.0, speed * 2.0 - 1.0).toFloat()

    fun changeSpeed(v: Float) {
        changing()
        speed = (Math.round(v.coerceIn(0f, 1f) * 20) / 20f)
        keep()
    }

    /** Where the effect is in its cycle, 0..1: moved on each frame, so a new speed doesn't jump to another color. */
    private var phase = 0.0
    private var lastFrame = 0L

    private var app: Context? = null
    private var showing = false
    private var lastRead = 0L
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** The next effect. Choosing one shows it: the lights go on. */
    fun nextEffect() {
        changing()
        effect = Effect.entries[(effect.ordinal + 1) % Effect.entries.size]
        keep()
        if (effect == Effect.Steady) putColors(state.left, state.right)
        else if (!state.on) toggle() else animate()
    }

    /** Deckard or the player came to the screen: the effect runs while it's there. */
    fun start(c: Context) {
        app = c.applicationContext
        load()
        read(c)
        showing = true
        recover()
        animate()
    }

    /** It left the screen: the chosen colors stay on the joysticks. */
    fun stop() {
        showing = false
        main.removeCallbacks(frame)
        takeOff()
        if (available && effect != Effect.Steady && state.on) putColors(state.left, state.right)
    }

    private fun animate() {
        main.removeCallbacks(frame)
        lastFrame = 0L
        if (showing && available && effect != Effect.Steady) main.post(frame)
    }

    private val frame = object : Runnable {
        override fun run() {
            if (!showing || effect == Effect.Steady) return
            val t = android.os.SystemClock.uptimeMillis()
            // Android's quick settings can turn the lights off and on.
            if (t - lastRead > 1_500) { lastRead = t; app?.let(::read) }
            if (!state.on) { main.postDelayed(this, 1_500); return }
            val period = if (effect == Effect.Rainbow) RAINBOW_MS else PULSE_MS
            val step = if (lastFrame == 0L) 0L else (t - lastFrame).coerceIn(0L, 1_000L)
            lastFrame = t
            phase = (phase + step * speedFactor / period) % 1.0
            when (effect) {
                Effect.Rainbow -> {
                    val hue = (phase * 360).toFloat()
                    // One each: opposite colors.
                    putColors(hueColor(hue), hueColor(if (split) (hue + 180f) % 360f else hue))
                }
                Effect.Pulse -> {
                    val wave = (1 - Math.cos(phase * 2 * Math.PI)) / 2
                    val k = (0.04 + 0.96 * wave).toFloat()
                    putColors(dimmed(state.left, k), dimmed(state.right, k))
                }
                Effect.Steady -> {}
            }
            // Faster, more steps, or a quick pulse would only blink.
            main.postDelayed(this, if (speedFactor > 2f) FRAME_MS * 2 / 3 else FRAME_MS)
        }
    }

    private const val FRAME_MS = 150L
    private const val RAINBOW_MS = 12_000L
    private const val PULSE_MS = 4_000L

    private fun hueColor(hue: Float) = android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)) and 0xFFFFFF

    private fun dimmed(rgb: Int, k: Float): Int {
        fun part(shift: Int) = Math.round((rgb shr shift and 0xFF) * k) shl shift
        return part(16) or part(8) or part(0)
    }

    private fun file(c: Context) = java.io.File(c.filesDir, "stick-lights.json")

    /** The effect and the chosen colors, for the other process and the next start. */
    private fun keep() {
        if (usual != null) { changed(); return }   // a game's own, kept with its settings
        val c = app ?: return
        val text = org.json.JSONObject().put("effect", effect.name)
            .put("left", state.left).put("right", state.right).put("split", split).put("speed", speed.toDouble()).toString()
        RetroidService.io.execute {
            runCatching {
                val part = java.io.File(file(c).path + ".part")
                part.writeText(text)
                part.renameTo(file(c))
            }
        }
    }

    private fun load() {
        val o = runCatching { org.json.JSONObject(file(app ?: return).readText()) }.getOrNull() ?: return
        effect = Effect.entries.firstOrNull { it.name == o.optString("effect") } ?: Effect.Steady
        split = o.optBoolean("split")
        speed = o.optDouble("speed", 0.5).toFloat().coerceIn(0f, 1f)
        // Steady, the setting itself has them (and Android may have changed them since).
        if (effect != Effect.Steady) state = state.copy(left = o.optInt("left", 0xFFFFFF), right = o.optInt("right", 0xFFFFFF))
    }

    // ---- colors ----

    /** Each joystick has its own color; two that differ always do. */
    var split by mutableStateOf(false)
        private set
    /** The right one's color before they were made the same, for going back. */
    private var rightBefore: Int? = null

    /** Both the same (the right one takes the left's color), or each its own. */
    fun toggleSplit() {
        changing()
        if (split) {
            rightBefore = state.right
            split = false
            setColors(state.left, state.left)
        } else {
            split = true
            setColors(state.left, rightBefore ?: state.right)
        }
    }

    /** [side]'s color, 0xRRGGBB. Choosing one shows it: the lights go on. */
    fun setColor(side: Side, rgb: Int) {
        changing()
        setColors(if (side == Side.Right) state.left else rgb, if (side == Side.Left) state.right else rgb)
        if (!state.on) toggle()
    }

    private fun setColors(left: Int, right: Int) {
        state = state.copy(left = left and 0xFFFFFF, right = right and 0xFFFFFF)
        keep()
        // An effect shows them with its next color.
        if (effect == Effect.Steady) putColors(state.left, state.right)
    }

    private fun putColors(left: Int, right: Int) = put(COLOR, hex(left) + "," + hex(right))

    private fun hex(rgb: Int) = "#ff%06x".format(java.util.Locale.ROOT, rgb)

    /** One color of the setting's two ("#aarrggbb"); with only one there, it's both's. */
    private fun rgb(value: String, i: Int): Int {
        val parts = value.split(',')
        val v = (parts.getOrNull(i) ?: parts.first()).trim().removePrefix("#")
        return v.takeLast(6).takeIf { it.length == 6 }?.toIntOrNull(16) ?: 0xFFFFFF
    }

    /** The lights' own brightness, 0..1; never quite dark (turning them off is for that). */
    fun setLevel(v: Float) {
        changing()
        val percent = Math.round(v.coerceIn(0.01f, 1f) * 100)
        state = state.copy(level = percent / 100f)
        put(LEVEL, "${percent / 100f}")
        changed()
    }

    private fun put(key: String, value: String) = RetroidService.put(key, value)
}

/** The joystick lights, read now and every second while shown (Android's quick settings change them too). */
@Composable
fun rememberStickLights(): StickLights {
    val context = LocalContext.current
    remember { StickLights.also { it.read(context) } }
    LaunchedEffect(Unit) { while (true) { delay(1_000); StickLights.read(context) } }
    return StickLights
}
