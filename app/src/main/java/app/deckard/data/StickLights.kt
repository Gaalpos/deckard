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

    /** The colors offered, both sticks the same. */
    private val colors = listOf(
        "White" to "#ffffffff", "Red" to "#ffff0000", "Orange" to "#ffff6a00", "Yellow" to "#ffffd000",
        "Green" to "#ff00ff00", "Cyan" to "#ff00ffff", "Blue" to "#ff0000ff", "Purple" to "#ff8a00ff", "Pink" to "#ffff2d9b",
    )
    private val colorValue = Regex("#[0-9a-fA-F]{8}(,#[0-9a-fA-F]{8})?")

    data class State(val on: Boolean = false, val color: String = "", val level: Float = 1f) {
        val colorName: String get() = colors.firstOrNull { (_, c) -> both(c).equals(color, ignoreCase = true) }?.first ?: "Custom"
    }

    /** The device has them, and the service that changes them. */
    var available by mutableStateOf(false)
        private set
    var state by mutableStateOf(State())
        private set

    private val io = Executors.newSingleThreadExecutor()
    /** Changes on their way: until they're done, [read] would bring the old values back. */
    private val writing = AtomicInteger(0)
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
        state = State(
            on = on.orEmpty().split(',').any { it.trim() == "1" },
            color = get(COLOR).orEmpty(),
            level = get(LEVEL)?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f,
        )
    }

    fun toggle() {
        val on = !state.on
        state = state.copy(on = on)
        put(ON, if (on) "1,1" else "0,0")
    }

    /** The next color. One chosen in Android (each stick its own, say) is kept, and comes after the last. */
    fun nextColor(c: Context) {
        val prefs = c.getSharedPreferences("sticklights", Context.MODE_PRIVATE)
        val now = state.color
        val i = colors.indexOfFirst { both(it.second).equals(now, ignoreCase = true) }
        if (i < 0 && colorValue.matches(now)) prefs.edit().putString("own", now).apply()
        val own = prefs.getString("own", null)?.takeIf { colorValue.matches(it) }
        val next = colors.getOrNull(i + 1)?.let { both(it.second) } ?: own ?: both(colors[0].second)
        state = state.copy(color = next)
        put(COLOR, next)
        // Choosing a color shows it.
        if (!state.on) toggle()
    }

    /** In steps of 20%, round to the first. */
    fun nextLevel() {
        val step = Math.round(state.level * 100) / 20 + 1
        val percent = if (step > 5) 20 else step * 20
        state = state.copy(level = percent / 100f)
        put(LEVEL, "${percent / 100f}")
    }

    private fun both(color: String) = "$color,$color"

    private fun put(key: String, value: String) {
        val ok = when (key) {
            ON -> value == "1,1" || value == "0,0"
            COLOR -> colorValue.matches(value)
            LEVEL -> value.toFloatOrNull()?.let { it in 0f..1f } == true
            else -> false
        }
        val s = service
        if (!ok || s == null) return
        writing.incrementAndGet()
        io.execute {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                // "1": answer once the command is done.
                data.writeStringArray(arrayOf("settings put system $key '$value'", "1"))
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
