package app.deckard.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.input.InputManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The 2026 Steam Controller, by cable, puck or Bluetooth. Android only sees a keyboard and a mouse
 * in it, so Deckard talks to it itself and hands its own screens the events any gamepad would
 * send: the menus, the buttons chosen for each thing, shortcuts and players all work as they are.
 *
 * One per activity, and only while it's on the screen: each of Deckard's two processes lets go of
 * the controller for the other. Other apps get nothing from it.
 * [needsBluetooth]: one is connected by Bluetooth, but Android hasn't let Deckard talk to it yet.
 * [onChange] hears of each controller that comes or goes, by its id.
 */
class SteamControllers(
    private val activity: ComponentActivity,
    private val needsBluetooth: () -> Unit = {},
    private val onChange: (id: Int, there: Boolean) -> Unit = { _, _ -> },
) {
    private val main = Handler(Looper.getMainLooper())
    private val usb by lazy { activity.getSystemService(UsbManager::class.java) }
    private var running = false
    private val cables = HashMap<String, Cable>()
    private val radios = HashMap<String, Radio>()
    private val pads = HashMap<Int, Pad>()

    fun start() {
        if (running) return
        running = true
        ContextCompat.registerReceiver(activity, usbChanges, IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED); addAction(UsbManager.ACTION_USB_DEVICE_DETACHED); addAction(ALLOWED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        // Android's Bluetooth isn't the system itself, so these need the other kind; only Android can send them.
        ContextCompat.registerReceiver(activity, radioChanges, IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED); addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }, ContextCompat.RECEIVER_EXPORTED)
        inputs.registerInputDeviceListener(arrivals, main)
        findCables()
        findRadios()
    }

    fun stop() {
        if (!running) return
        running = false
        inputs.unregisterInputDeviceListener(arrivals)
        main.removeCallbacks(again)
        activity.unregisterReceiver(usbChanges)
        activity.unregisterReceiver(radioChanges)
        cables.values.forEach { it.end() }
        cables.clear()
        radios.values.forEach { it.end() }
        radios.clear()
        pads.values.forEach { it.release() }
        pads.clear()
        links.clear()
        connected = emptySet()
    }

    private val inputs by lazy { activity.getSystemService(InputManager::class.java) }

    /** Android's own word of one by Bluetooth, as the keyboard and mouse it takes it for. */
    private val arrivals = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(id: Int) { if (isKeyboard(id)) findRadios() }
        override fun onInputDeviceRemoved(id: Int) {}
        override fun onInputDeviceChanged(id: Int) {}
    }
    private fun isKeyboard(id: Int) = InputDevice.getDevice(id)?.let { it.vendorId == SteamReport.VALVE && it.productId == SteamReport.BLUETOOTH } == true

    private val again = Runnable { if (running) { findCables(); findRadios() } }
    private fun tryAgain() { main.removeCallbacks(again); main.postDelayed(again, 1_000) }

    // ---- one controller's events ----

    /** From any thread: [link]'s controller in [place] says [r]. */
    private fun heard(link: Link, place: String, r: SteamReport) {
        main.post {
            if (!running || link.ended) return@post
            val id = idOf(place)
            val pad = pads.getOrPut(id) {
                Log.i(TAG, "a controller by ${link.kind}")
                links[id] = link to place
                connected = connected + id
                onChange(id, true)
                Pad(id)
            }
            pad.feed(r)
        }
    }

    private fun gone(place: String) {
        main.post {
            val id = idOf(place)
            if (!running) return@post
            val pad = pads.remove(id) ?: return@post
            Log.i(TAG, "a controller left")
            links.remove(id)
            connected = connected - id
            pad.release()
            onChange(id, false)
        }
    }

    private inner class Pad(val id: Int) {
        /** Held when Deckard's screen came up: nobody's press until it's let go. */
        private var stale = -1
        private var bits = 0
        private val down = HashMap<Int, Long>()
        private val standIns = HashSet<Int>()
        private var axes = FloatArray(6)
        private var nav = 0
        private var repeating = 0
        private var repeats = 0

        fun feed(r: SteamReport) {
            var now = r.buttons and SteamReport.USED
            if (r.lt > if (bits and SteamReport.L2 != 0) 0.35f else 0.5f) now = now or SteamReport.L2
            if (r.rt > if (bits and SteamReport.R2 != 0) 0.35f else 0.5f) now = now or SteamReport.R2
            stale = stale and now
            now = now and stale.inv()
            val changed = now xor bits
            bits = now
            if (changed != 0) for ((bit, code) in SteamReport.KEYS) {
                if (changed and bit == 0) continue
                if (now and bit != 0) press(code) else letGo(code)
                if (!running) return   // that press left this screen
            }
            val (lx, ly) = still(r.lx, r.ly)
            val (rx, ry) = still(r.rx, r.ry)
            val next = floatArrayOf(lx, ly, rx, ry, r.lt, r.rt)
            // Nothing new, unless it comes back to rest.
            if (next.indices.none { abs(next[it] - axes[it]) > 0.004f || (next[it] == 0f) != (axes[it] == 0f) }) return
            axes = next
            navigate(if (move()) 0 else direction())
        }

        private fun still(x: Float, y: Float): Pair<Float, Float> {
            val far = hypot(x, y)
            if (far < REST) return 0f to 0f
            val k = (far - REST) / (1 - REST) / far
            return (x * k).coerceIn(-1f, 1f) to (y * k).coerceIn(-1f, 1f)
        }

        /** In the menus the left stick is the D-pad, as Android makes it with other gamepads. */
        private fun direction(): Int {
            val (x, y) = axes
            val far = if (nav != 0) 0.4f else 0.55f
            return when {
                maxOf(abs(x), abs(y)) < far -> 0
                abs(x) > abs(y) -> if (x < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
                else -> if (y < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
            }
        }

        private fun navigate(to: Int) {
            if (to == nav) return
            val from = nav
            nav = to
            if (from != 0) letGo(from)
            if (to != 0 && running) press(to)
        }

        private fun press(code: Int) {
            if (code in down) return
            down[code] = SystemClock.uptimeMillis()
            if (code in DPAD) { repeating = code; repeats = 0; main.removeCallbacks(repeat); main.postDelayed(repeat, 400) }
            if (!key(KeyEvent.ACTION_DOWN, code)) standIn(code)?.let { standIns.add(code); key(KeyEvent.ACTION_DOWN, it, fallback = true) }
        }

        private fun letGo(code: Int, cancelled: Boolean = false) {
            val since = down.remove(code) ?: return
            if (code == repeating) { repeating = 0; main.removeCallbacks(repeat) }
            key(KeyEvent.ACTION_UP, code, since = since, cancelled = cancelled)
            if (standIns.remove(code)) standIn(code)?.let { key(KeyEvent.ACTION_UP, it, fallback = true, since = since, cancelled = cancelled) }
        }

        fun release() {
            main.removeCallbacks(repeat)
            nav = 0
            down.keys.toList().forEach { letGo(it, cancelled = true) }
            axes = FloatArray(6)
            move()
        }

        private val repeat = object : Runnable {
            override fun run() {
                if (!running || repeating == 0) return
                key(KeyEvent.ACTION_DOWN, repeating, ++repeats)
                if (repeating != 0) main.postDelayed(this, 50)
            }
        }

        /** What Android makes of a button nobody used: A selects, B goes back. */
        private fun standIn(code: Int) = when (code) {
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_DPAD_CENTER
            KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BACK
            else -> null
        }

        private fun key(action: Int, code: Int, repeatCount: Int = 0, fallback: Boolean = false, since: Long? = null, cancelled: Boolean = false): Boolean {
            val now = SystemClock.uptimeMillis()
            val flags = (if (fallback) KeyEvent.FLAG_FALLBACK else 0) or (if (cancelled) KeyEvent.FLAG_CANCELED else 0)
            val e = KeyEvent(since ?: down[code] ?: now, now, action, code, repeatCount, 0, id, 0, flags, InputDevice.SOURCE_GAMEPAD)
            val other = otherWindow()
            if (other != null) return other.dispatchKeyEvent(e)
            // Newer Androids don't take Back from an app's own events.
            if (fallback && code == KeyEvent.KEYCODE_BACK) {
                if (action == KeyEvent.ACTION_UP && !cancelled) activity.onBackPressedDispatcher.onBackPressed()
                return true
            }
            return activity.dispatchKeyEvent(e)
        }

        /** The sticks and triggers as they are; whether the screen used them. */
        private fun move(): Boolean {
            if (otherWindow() != null) return false
            val now = SystemClock.uptimeMillis()
            val at = MotionEvent.PointerCoords().apply {
                AXES.forEachIndexed { i, axis -> setAxisValue(axis, axes[i]) }
            }
            val who = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_UNKNOWN }
            val e = MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE, 1, arrayOf(who), arrayOf(at), 0, 0, 1f, 1f, id, 0, InputDevice.SOURCE_JOYSTICK, 0)
            return try { activity.dispatchGenericMotionEvent(e) } finally { e.recycle() }
        }

        /** A dialog over the screen takes the buttons. */
        private fun otherWindow(): View? =
            if (activity.hasWindowFocus()) null else WindowInspector.getGlobalWindowViews().firstOrNull { it !== activity.window.decorView && it.hasWindowFocus() }
    }

    // ---- by cable and by the puck ----

    private val usbChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == UsbManager.ACTION_USB_DEVICE_DETACHED) {
                @Suppress("DEPRECATION")
                val d = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE) ?: return
                asked.remove(d.deviceName)
                cables.remove(d.deviceName)?.end()
            } else findCables()
        }
    }

    private fun findCables() {
        val found = runCatching { usb?.deviceList?.values }.getOrNull().orEmpty().filter {
            it.vendorId == SteamReport.VALVE && (it.productId == SteamReport.WIRED || it.productId in SteamReport.RECEIVERS)
        }
        for (d in found) {
            if (d.deviceName in cables) continue
            if (usb?.hasPermission(d) != true) {
                // Android's own question, once for each time it's plugged in.
                if (asked.add(d.deviceName)) runCatching {
                    usb?.requestPermission(d, PendingIntent.getBroadcast(activity, 0, Intent(ALLOWED).setPackage(activity.packageName),
                        PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
                }
                continue
            }
            val conn = runCatching { usb?.openDevice(d) }.getOrNull()
            if (conn == null) { tryAgain(); continue }
            cables[d.deviceName] = Cable(d, conn).also { it.begin() }
        }
    }

    /** What a controller can be told things through. */
    private abstract inner class Link {
        @Volatile var ended = false
        abstract val kind: String
        /** The first of each kind of report, for when a controller doesn't do what it should. */
        private val seen = HashSet<Int>()
        protected fun note(b: ByteArray, n: Int, where: String) {
            if (n > 0 && seen.size < 24 && seen.add((where.hashCode() shl 8) or (if (kind == "Bluetooth") 0 else b[0].toInt() and 0xFF)))
                Log.i(TAG, "$where, $n bytes: " + b.take(minOf(n, 20)).joinToString(" ") { "%02x".format(it) })
        }
        private var told = false
        /** How the first command went, and the first that failed. */
        protected fun sent(what: String, ok: Boolean) {
            if (ok && told) return
            if (!ok || !told) { if (fails++ < 5) Log.i(TAG, "$what: ${if (ok) "sent" else "refused"}") }
            if (ok) told = true
        }
        private var fails = 0
        protected val writer = Executors.newSingleThreadScheduledExecutor()
        /** How strong, and until when, for each place. */
        private val shaking = ConcurrentHashMap<String, Pair<Int, Long>>()

        protected abstract fun sendRumble(place: String, speed: Int)

        fun rumble(place: String, strength: Int) {
            if (ended) return
            val speed = if (strength <= 0) 0 else 0x1200 + (0xFFFF - 0x1200) * strength.coerceAtMost(255) / 255
            val was = shaking.put(place, speed to SystemClock.uptimeMillis() + 1_000)
            if (was == null) runCatching { writer.execute { shake(place) } }
        }

        /** The motors stop by themselves after a moment: told again until it's enough. */
        private fun shake(place: String) {
            if (ended) return
            val (speed, until) = shaking[place] ?: return
            val over = speed == 0 || SystemClock.uptimeMillis() > until
            sendRumble(place, if (over) 0 else speed)
            if (over) {
                // One asked for meanwhile goes on.
                if (!shaking.remove(place, speed to until)) runCatching { writer.execute { shake(place) } }
            } else runCatching { writer.schedule({ shake(place) }, 40, TimeUnit.MILLISECONDS) }
        }

        open fun end() {
            ended = true
            writer.shutdown()
        }
    }

    private inner class Cable(private val device: UsbDevice, private val conn: UsbDeviceConnection) : Link() {
        private inner class Slot(val face: UsbInterface, val input: UsbEndpoint, val output: UsbEndpoint?) {
            val place = "${device.deviceName}/${face.id}"
            val buffer: ByteBuffer = ByteBuffer.allocateDirect(maxOf(64, input.maxPacketSize))
            val request = UsbRequest()
            @Volatile var live = false
        }

        private val receiver = device.productId in SteamReport.RECEIVERS
        override val kind = if (receiver) "puck" else "cable"
        private val lock = Any()
        private var open = true
        @Volatile private var slots = emptyList<Slot>()

        fun begin() = Thread({ runCatching { listen() }.onFailure { Log.w(TAG, "cable", it) }; finish() }, "steam-usb").start()

        /** Valve's own parts of it, not its keyboard and mouse; a receiver has one for each controller. */
        private fun faces(): List<UsbInterface> {
            val all = (0 until device.interfaceCount).map { device.getInterface(it) }
                .filter { it.interfaceClass == UsbConstants.USB_CLASS_HID && it.alternateSetting == 0 }
            if (receiver) return all.filter { it.id in 2..5 }
            return all.filter { it.interfaceProtocol == 0 }.ifEmpty { all }
        }

        private fun listen() {
            for (i in 0 until device.interfaceCount) device.getInterface(i).let {
                Log.i(TAG, "%04x interface ${it.id}: class ${it.interfaceClass}/${it.interfaceSubclass}/${it.interfaceProtocol}, ${it.endpointCount} ends".format(device.productId))
            }
            slots = faces().mapNotNull { f ->
                val ends = (0 until f.endpointCount).map { f.getEndpoint(it) }
                val input = ends.firstOrNull { it.direction == UsbConstants.USB_DIR_IN } ?: return@mapNotNull null
                if (!conn.claimInterface(f, true)) { Log.w(TAG, "interface ${f.id} is taken"); return@mapNotNull null }
                Slot(f, input, ends.firstOrNull { it.direction == UsbConstants.USB_DIR_OUT })
            }.filter { it.request.initialize(conn, it.input) && it.request.apply { clientData = it }.queue(it.buffer) }
            Log.i(TAG, "${device.productName}: listening on ${slots.map { it.face.id }}")
            if (slots.isEmpty()) return
            runCatching { writer.scheduleWithFixedDelay({ keepGamepad() }, 0, 1_500, TimeUnit.MILLISECONDS) }
            val bytes = ByteArray(slots.maxOf { it.buffer.capacity() })
            while (!ended) {
                val done = try { conn.requestWait(100) } catch (_: TimeoutException) { continue } ?: return
                val slot = done.clientData as? Slot ?: continue
                val n = slot.buffer.position()
                slot.buffer.flip()
                slot.buffer.get(bytes, 0, n)
                note(bytes, n, "interface ${slot.face.id}")
                val report = SteamReport.usb(bytes, n)
                if (report != null) {
                    if (!slot.live) { slot.live = true; runCatching { writer.execute { keepGamepad() } } }
                    heard(this, slot.place, report)
                } else if (SteamReport.wireless(bytes, n) == false && slot.live) {
                    slot.live = false
                    gone(slot.place)
                }
                slot.buffer.clear()
                if (!slot.request.queue(slot.buffer)) return
            }
        }

        /** Only to the places with a controller: a receiver's empty ones refuse it. */
        private fun keepGamepad() {
            val m = SteamReport.gamepadMode()
            slots.forEach { if (it.live || !receiver) send(it, FEATURE, m) }
        }

        private fun send(slot: Slot, kind: Int, bytes: ByteArray) = synchronized(lock) {
            if (!open) return@synchronized
            val done = if (kind == OUTPUT && slot.output != null) conn.bulkTransfer(slot.output, bytes, bytes.size, 100)
            else conn.controlTransfer(
                UsbConstants.USB_TYPE_CLASS or 1 /* an interface */ or UsbConstants.USB_DIR_OUT, 9 /* set report */,
                (kind shl 8) or (bytes[0].toInt() and 0xFF), slot.face.id, bytes, bytes.size, 250,
            )
            sent("${if (kind == OUTPUT) "rumble" else "gamepad mode"} to ${slot.face.id}", done >= 0)
        }

        override fun sendRumble(place: String, speed: Int) { slots.firstOrNull { it.place == place }?.let { send(it, OUTPUT, SteamReport.rumble(speed)) } }

        /** On the listening thread, which is the only one that waits on the connection. */
        private fun finish() {
            val own = ended   // told to, rather than unplugged
            if (!own) end()
            synchronized(lock) {
                open = false
                slots.forEach { s -> runCatching { s.request.cancel(); s.request.close(); conn.releaseInterface(s.face) } }
                conn.close()
            }
            if (own) return
            slots.forEach { if (it.live) gone(it.place) }
            main.post { if (cables[device.deviceName] === this) { cables.remove(device.deviceName); if (running) tryAgain() } }
        }

        override fun end() {
            super.end()
            slots.forEach { if (it.live) gone(it.place) }
        }
    }

    // ---- by Bluetooth ----

    private val radioChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED &&
                intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_TURNING_OFF
            ) { radios.values.forEach { it.end() }; radios.clear() } else findRadios()
        }
    }

    /** The ones paired in Android's settings: one that's off now connects by itself when it's turned on. */
    @SuppressLint("MissingPermission")
    private fun findRadios() {
        if (!bluetoothAllowed(activity)) {
            if (InputDevice.getDeviceIds().any(::isKeyboard)) needsBluetooth()
            return
        }
        runCatching {
            val bt = activity.getSystemService(BluetoothManager::class.java) ?: return
            val adapter = bt.adapter?.takeIf { it.isEnabled } ?: return
            for (d in adapter.bondedDevices.orEmpty()) {
                if (d.address in radios || d.name?.startsWith("Steam Ctrl") != true) continue
                radios[d.address] = Radio(d).also { it.connect(now = bt.getConnectionState(d, BluetoothProfile.GATT) == BluetoothProfile.STATE_CONNECTED) }
            }
        }.onFailure { Log.w(TAG, "bluetooth", it) }
    }

    /** Android keeps a Bluetooth gamepad's ordinary part to itself; Valve's controllers have one of their own beside it. */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    private inner class Radio(private val device: BluetoothDevice) : Link() {
        private val place = device.address
        override val kind = "Bluetooth"
        private var gatt: BluetoothGatt? = null
        private var input: BluetoothGattCharacteristic? = null
        private var commands: BluetoothGattCharacteristic? = null
        private var motors: BluetoothGattCharacteristic? = null
        private var looked = false
        @Volatile private var ready = false
        /** One thing at a time, or Android drops the rest. */
        @Volatile private var busySince = 0L

        fun connect(now: Boolean) {
            if (ended) return
            gatt = runCatching { device.connectGatt(activity.applicationContext, !now, calls, BluetoothDevice.TRANSPORT_LE) }.getOrNull()
        }

        private val calls = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) {
                main.post {
                    if (ended || g !== gatt) return@post
                    if (state == BluetoothProfile.STATE_CONNECTED) {
                        // Its reports are longer than what Android asks for by itself.
                        if (!runCatching { g.requestMtu(517) }.getOrDefault(false)) look(g) else main.postDelayed({ look(g) }, 2_000)
                    } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                        ready = false; looked = false; input = null
                        gone(place)
                        runCatching { g.close() }
                        gatt = null
                        main.postDelayed({ connect(now = false) }, 500)
                    }
                }
            }

            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { main.post { look(g) } }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                main.post {
                    if (ended || g !== gatt) return@post
                    val valve = g.getService(SERVICE)
                    val one = REPORTS.firstNotNullOfOrNull { valve?.getCharacteristic(it) }
                    Log.i(TAG, "bluetooth: ${one?.uuid ?: "not a 2026 controller"}")
                    if (one == null) return@post
                    input = one
                    commands = valve?.getCharacteristic(COMMANDS)
                    motors = valve?.getCharacteristic(MOTORS)
                    // Some devices lose it when it's asked this soon after connecting: a moment first, and again if need be.
                    main.postDelayed({ listen(g, one) }, 500)
                    main.postDelayed({ if (!ready) listen(g, one) }, 2_500)
                }
            }

            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { begin() }

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                busySince = 0L
                sent("bluetooth ${c.uuid.toString().take(8)}", status == BluetoothGatt.GATT_SUCCESS)
            }

            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                if (ended || c.uuid != input?.uuid) return
                begin()
                c.value?.let { note(it, it.size, "bluetooth ${c.uuid.toString().take(8)}") }
                SteamReport.bluetooth(c.value ?: return)?.let { heard(this@Radio, place, it) }
            }
        }

        private fun look(g: BluetoothGatt) {
            if (ended || looked || g !== gatt) return
            looked = true
            g.discoverServices()
        }

        private fun listen(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (ended || ready || g !== gatt) return
            g.setCharacteristicNotification(c, true)
            val d = c.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")) ?: return
            d.value = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            g.writeDescriptor(d)
        }

        private var keeping = false
        @Synchronized private fun begin() {
            ready = true
            if (keeping) return
            keeping = true
            runCatching { writer.scheduleWithFixedDelay({ keepGamepad() }, 0, 1_500, TimeUnit.MILLISECONDS) }
        }

        /** Without its number, which only goes by cable. */
        private fun keepGamepad() {
            val m = SteamReport.gamepadMode()
            // Waits out a rumble on its way, rather than be skipped for it.
            repeat(10) { if (write(commands, m.copyOfRange(1, m.size - 1))) return; Thread.sleep(10) }
        }

        private fun write(c: BluetoothGattCharacteristic?, bytes: ByteArray): Boolean {
            val g = gatt
            if (!ready || g == null || c == null) return true
            val now = SystemClock.uptimeMillis()
            if (busySince != 0L && now - busySince < 1_000) return false
            busySince = now
            return runCatching { c.value = bytes; g.writeCharacteristic(c) }.getOrDefault(false).also { if (!it) busySince = 0L }
        }

        override fun sendRumble(place: String, speed: Int) {
            val m = SteamReport.rumble(speed).let { it.copyOfRange(1, it.size) }
            if (speed != 0) write(motors, m) else repeat(10) { if (write(motors, m)) return; Thread.sleep(10) }
        }

        override fun end() {
            super.end()
            gone(place)
            runCatching { gatt?.disconnect(); gatt?.close() }
            gatt = null
        }
    }

    companion object {
        private const val TAG = "SteamController"
        private const val ALLOWED = "app.deckard.STEAM_CONTROLLER_ALLOWED"
        private const val REST = 0.08f
        private const val OUTPUT = 2
        private const val FEATURE = 3

        private val SERVICE = valve("32")
        private val COMMANDS = valve("34")
        /** The newer kind of report first. */
        private val REPORTS = listOf(valve("7C"), valve("7A"))
        private val MOTORS = valve("%02X".format(SteamReport.RUMBLE + 0x35))
        private fun valve(n: String) = UUID.fromString("100F6C$n-1735-4313-B402-38567131E5F3")

        private val DPAD = setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)
        private val AXES = intArrayOf(
            MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
        )

        /** USB ones Android was asked about, until they're unplugged: a "no" isn't asked again. */
        private val asked = HashSet<String>()

        // Android numbers its own controllers from 1 up.
        private const val FIRST_ID = 0x28DE0000
        private val places = ArrayList<String>()
        private fun idOf(place: String): Int = synchronized(places) {
            FIRST_ID + (places.indexOf(place).takeIf { it >= 0 } ?: places.size.also { places.add(place) })
        }

        private val links = ConcurrentHashMap<Int, Pair<Link, String>>()

        /** The ones sending now, by id. */
        var connected by mutableStateOf(emptySet<Int>())
            private set

        /** Whether an event or a controller with this [id] is one of these: Android knows nothing of it. */
        fun isOne(id: Int) = id >= FIRST_ID && id < FIRST_ID + 0x10000

        /** [strength]: 0 (still) to 255; lasts a second. */
        fun rumble(id: Int, strength: Int) { links[id]?.let { (link, place) -> link.rumble(place, strength) } }

        fun bluetoothAllowed(c: Context) = Build.VERSION.SDK_INT < 31 ||
            c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

        /** Its names for the spare buttons, while one is connected. */
        fun nameOf(code: Int): String? = if (connected.isEmpty()) null else when (code) {
            SteamReport.QUICK -> "···"
            KeyEvent.KEYCODE_BUTTON_11 -> app.deckard.tr("Left trackpad")
            KeyEvent.KEYCODE_BUTTON_12 -> app.deckard.tr("Right trackpad")
            KeyEvent.KEYCODE_BUTTON_13 -> "L4"
            KeyEvent.KEYCODE_BUTTON_14 -> "R4"
            KeyEvent.KEYCODE_BUTTON_15 -> "L5"
            KeyEvent.KEYCODE_BUTTON_16 -> "R5"
            else -> null
        }
    }
}
