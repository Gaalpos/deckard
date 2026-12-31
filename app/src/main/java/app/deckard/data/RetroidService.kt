package app.deckard.data

import android.os.IBinder
import android.os.Parcel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Retroid's own system service, the one its settings use, for the few system
 * settings Retroid's software follows and apps may read but not change. It
 * runs commands as root: only "settings put" for the settings in [allowed],
 * with values checked first, turning the device off and the screenshot key are ever sent.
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

    /** Turns the device off, as its power menu does. Apps can't do it themselves. */
    fun turnOff() { io.execute { send("svc power shutdown") } }

    /** Android's own screenshot, as its buttons take it (the key made for it). Not for the main thread: it waits for the service. */
    fun screenshot() = send("input keyevent 120")

    private fun send(command: String) {
        val s = service ?: return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            // "1": answer once the command is done.
            data.writeStringArray(arrayOf(command, "1"))
            s.transact(0, data, reply, 0)
        } catch (_: Exception) {
            // The service is gone: nothing changes, and the next read shows it.
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    fun busy(key: String) = writing.getValue(key).get() > 0

    fun put(key: String, value: String) {
        if (service == null || allowed[key]?.invoke(value) != true) return
        // A slider held down changes faster than the service answers: only the newest value waits its turn.
        if (waiting.put(key, value) != null) return
        writing.getValue(key).incrementAndGet()
        io.execute {
            val newest = waiting.remove(key) ?: value
            send("settings put system $key '$newest'")
            writing.getValue(key).decrementAndGet()
        }
    }
}
