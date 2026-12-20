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
    /** Changes on their way: until they're done, [read] would bring the old values back. */
    private val writing = AtomicInteger(0)
    /** The newest value of each setting that hasn't been sent yet. */
    private val waiting = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val service: IBinder? by lazy {
        runCatching {
            Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, SERVICE) as? IBinder
        }.getOrNull()
    }

    fun read(c: Context) {
        fun get(key: String) = runCatching { Settings.System.getString(c.contentResolver, key) }.getOrNull()
        val on = get(ON)
        available = (on != null || Build.MODEL == "Retroid Pocket 6") && service != null
        if (!available || writing.get() > 0) return
        val color = get(COLOR).orEmpty()
        state = State(
            on = on.orEmpty().split(',').any { it.trim() == "1" },
            left = rgb(color, 0),
            right = rgb(color, 1),
            level = get(LEVEL)?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f,
        )
        if (state.left != state.right) split = true
    }

    fun toggle() {
        val on = !state.on
        state = state.copy(on = on)
        put(ON, if (on) "1,1" else "0,0")
    }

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
            rightBefore?.let { setColors(state.left, it) }
        }
    }

    /** [side]'s color, 0xRRGGBB. Choosing one shows it: the lights go on. */
    fun setColor(side: Side, rgb: Int) {
        setColors(if (side == Side.Right) state.left else rgb, if (side == Side.Left) state.right else rgb)
        if (!state.on) toggle()
    }

    private fun setColors(left: Int, right: Int) {
        val l = left and 0xFFFFFF
        val r = right and 0xFFFFFF
        state = state.copy(left = l, right = r)
        put(COLOR, hex(l) + "," + hex(r))
    }

    private fun hex(rgb: Int) = "#ff%06x".format(java.util.Locale.ROOT, rgb)

    /** One color of the setting's two ("#aarrggbb"); with only one there, it's both's. */
    private fun rgb(value: String, i: Int): Int {
        val parts = value.split(',')
        val v = (parts.getOrNull(i) ?: parts.first()).trim().removePrefix("#")
        return v.takeLast(6).takeIf { it.length == 6 }?.toIntOrNull(16) ?: 0xFFFFFF
    }

    /** In steps of 20%, round to the first. */
    fun nextLevel() {
        val step = Math.round(state.level * 100) / 20 + 1
        val percent = if (step > 5) 20 else step * 20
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
        writing.incrementAndGet()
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
                writing.decrementAndGet()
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
