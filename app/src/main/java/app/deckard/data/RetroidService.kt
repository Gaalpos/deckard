package app.deckard.data

import android.os.IBinder
import android.os.Parcel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Retroid's own system service, the one its settings use, for the few system
 * settings Retroid's software follows and apps may read but not change. It
 * runs commands as root: only "settings put" for the settings in [allowed] is
 * ever sent, with values checked first.
 */
object RetroidService {
    private const val SERVICE = "PServerBinder"

    private val color = Regex("#[0-9a-fA-F]{8},#[0-9a-fA-F]{8}")
    private val allowed: Map<String, (String) -> Boolean> = mapOf(
        StickLights.ON to { v -> v == "1,1" || v == "0,0" },
        StickLights.COLOR to { v -> color.matches(v) },
        StickLights.LEVEL to { v -> v.toFloatOrNull()?.let { it in 0f..1f } == true },
        ControllerStyle.MODE to { v -> v == "0" || v == "1" },
        ControllerStyle.FLIP to { v -> v == "0" || v == "1" },
        ControllerStyle.NO_PAD to { v -> v == "0" },
    )

    private val service: IBinder? by lazy {
        runCatching {
            Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, SERVICE) as? IBinder
        }.getOrNull()
    }
    val available: Boolean get() = service != null

    /** For what goes with the changes and must come after them. */
    internal val io = Executors.newSingleThreadExecutor()
    /** Changes on their way, by setting: until they're done, reading it would give the old value. */
    private val writing = allowed.mapValues { AtomicInteger(0) }
    /** The newest value of each setting that hasn't been sent yet. */
    private val waiting = ConcurrentHashMap<String, String>()

    fun busy(key: String) = writing.getValue(key).get() > 0

    fun put(key: String, value: String) {
        val s = service
        if (s == null || allowed[key]?.invoke(value) != true) return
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
                // The service is gone: the next read shows the setting as it is.
            } finally {
                data.recycle()
                reply.recycle()
                writing.getValue(key).decrementAndGet()
            }
        }
    }
}
