package app.deckard.data

import android.content.Context
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * The lights around the joysticks (Retroid Pocket 6). They're three of
 * Android's system settings, which Retroid's software follows. Apps can read
 * them but not change them, so changes go through Retroid's own system
 * service ([SERVICE]), the one its settings use. That service runs commands
 * as root: only the three fixed ones in [put] are ever sent, with values
 * checked first.
 *
 * Retroid has no effects for them, so Deckard makes them: a new color several
 * times a second, only while it or a game of its own is on the screen. The
 * chosen colors are kept in a file meanwhile (both processes read it) and put
 * back when it leaves.
 */
object StickLights {
    private const val SERVICE = "PServerBinder"
    private const val ON = "joystick_light_enabled"          // left,right: "1,1"
    private const val COLOR = "joystick_led_light_picker_color"   // left,right: "#ffrrggbb,#ffrrggbb"
    private const val LEVEL = "led_light_brightness_percent"      // 0..1

    /** A few colors one press away; any other is picked with the sliders. */
    val presets = listOf(
        "White" to 0xFFFFFF, "Red" to 0xFF0000, "Orange" to 0xFF6A00, "Yellow" to 0xFFD000,
        "Green" to 0x00FF00, "Cyan" to 0x00FFFF, "Blue" to 0x0000FF, "Purple" to 0x8A00FF, "Pink" to 0xFF2D9B,
    )
    private val colorValue = Regex("#[0-9a-fA-F]{8},#[0-9a-fA-F]{8}")

    enum class Effect(val label: String, val about: String) {
        Steady("Steady", "The colors stay as they are"),
        Rainbow("Rainbow", "Every color, one after another"),
        Pulse("Pulse", "The colors fade out and in"),
    }

    enum class Side(val label: String) { Both("Both joysticks"), Left("Left joystick"), Right("Right joystick") }

    /** [left] and [right] are 0xRRGGBB. */
    data class State(val on: Boolean = false, val left: Int = 0xFFFFFF, val right: Int = 0xFFFFFF, val level: Float = 1f) {
        val colorName: String
            get() = if (left != right) "Two colors" else presets.firstOrNull { it.second == left }?.first ?: "Custom"

        fun color(side: Side) = if (side == Side.Right) right else left
    }

    /** The device has them, and the service that changes them. */
    var available by mutableStateOf(false)
        private set
    var state by mutableStateOf(State())
        private set

    private val io = Executors.newSingleThreadExecutor()
    /** Changes on their way, by setting: until they're done, [read] would bring the old values back. */
    private val writing = mapOf(ON to AtomicInteger(0), COLOR to AtomicInteger(0), LEVEL to AtomicInteger(0))
    private fun busy(key: String) = writing.getValue(key).get() > 0
    /** The newest value of each setting that hasn't been sent yet. */
    private val waiting = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val service: IBinder? by lazy {
        runCatching {
            Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, SERVICE) as? IBinder
        }.getOrNull()
    }

    fun read(c: Context) {
        fun get(key: String) = runCatching { Settings.System.getString(c.contentResolver, key) }.getOrNull()
        // Which are on their way is asked first: one done in between is then read again a moment later, not read old.
        val onBusy = busy(ON)
        val colorBusy = busy(COLOR)
        val levelBusy = busy(LEVEL)
        val on = get(ON)
        available = (on != null || Build.MODEL == "Retroid Pocket 6") && service != null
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

    fun toggle() {
        val on = !state.on
        state = state.copy(on = on)
        put(ON, if (on) "1,1" else "0,0")
        if (on) animate() else if (effect != Effect.Steady) putColors(state.left, state.right)
    }

    // ---- effects ----

    var effect by mutableStateOf(Effect.Steady)
        private set

    private var app: Context? = null
    private var showing = false
    private var lastRead = 0L
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** The next effect. Choosing one shows it: the lights go on. */
    fun nextEffect() {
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
        animate()
    }

    /** It left the screen: the chosen colors stay on the joysticks. */
    fun stop() {
        showing = false
        main.removeCallbacks(frame)
        if (available && effect != Effect.Steady && state.on) putColors(state.left, state.right)
    }

    private fun animate() {
        main.removeCallbacks(frame)
        if (showing && available && effect != Effect.Steady) main.post(frame)
    }

    private val frame = object : Runnable {
        override fun run() {
            if (!showing || effect == Effect.Steady) return
            val t = android.os.SystemClock.uptimeMillis()
            // Android's quick settings can turn the lights off and on.
            if (t - lastRead > 1_500) { lastRead = t; app?.let(::read) }
            if (!state.on) { main.postDelayed(this, 1_500); return }
            when (effect) {
                Effect.Rainbow -> {
                    val hue = t % RAINBOW_MS * 360f / RAINBOW_MS
                    // One each: opposite colors.
                    putColors(hueColor(hue), hueColor(if (split) (hue + 180f) % 360f else hue))
                }
                Effect.Pulse -> {
                    val wave = (1 - Math.cos(t % PULSE_MS * 2 * Math.PI / PULSE_MS)) / 2
                    val k = (0.04 + 0.96 * wave).toFloat()
                    putColors(dimmed(state.left, k), dimmed(state.right, k))
                }
                Effect.Steady -> {}
            }
            main.postDelayed(this, FRAME_MS)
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
        val c = app ?: return
        val text = org.json.JSONObject().put("effect", effect.name)
            .put("left", state.left).put("right", state.right).put("split", split).toString()
        io.execute {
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
        val percent = Math.round(v.coerceIn(0.01f, 1f) * 100)
        state = state.copy(level = percent / 100f)
        put(LEVEL, "${percent / 100f}")
    }

    private fun put(key: String, value: String) {
        val ok = when (key) {
            ON -> value == "1,1" || value == "0,0"
            COLOR -> colorValue.matches(value)
            LEVEL -> value.toFloatOrNull()?.let { it in 0f..1f } == true
            else -> false
        }
        val s = service
        if (!ok || s == null) return
        // A slider held down changes faster than the service answers: only the newest value waits its turn.
        if (waiting.put(key, value) != null) return
        writing.getValue(key).incrementAndGet()
        io.execute {
            val newest = waiting.remove(key) ?: value
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                // "1": answer once the command is done.
                data.writeStringArray(arrayOf("settings put system $key '$newest'", "1"))
                s.transact(0, data, reply, 0)
            } catch (_: Exception) {
                // The service is gone: the next read shows the lights as they are.
            } finally {
                data.recycle()
                reply.recycle()
                writing.getValue(key).decrementAndGet()
            }
        }
    }
}

/** The joystick lights, read now and every second while shown (Android's quick settings change them too). */
@Composable
fun rememberStickLights(): StickLights {
    val context = LocalContext.current
    remember { StickLights.also { it.read(context) } }
    LaunchedEffect(Unit) { while (true) { delay(1_000); StickLights.read(context) } }
    return StickLights
}
