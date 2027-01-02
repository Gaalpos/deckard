package app.deckard.player

import android.content.Context
import android.os.CombinedVibration
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.InputDevice
import app.deckard.data.SteamControllers
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max

/**
 * One player's rumble, on the controller they play with, or the device itself
 * when that one has no motor (for player 2, only if it's the device's own). [want] is told every frame what the game asks for
 * and only passes on what changed.
 */
class Rumble(private val c: Context, private val second: Boolean = false) {
    /** The controller the last button came from. */
    @Volatile var controller = -1
    @Volatile var on = true
    /** [controller] is the handheld's own buttons. */
    @Volatile var handheld = false

    private val worker = Executors.newSingleThreadExecutor()
    private var level = 0
    private var at = 0L
    /** The device itself is what shakes now. */
    private var ownOn = false

    /** The core's strong motor << 16 | its weak one; 0 stops. Called from the GL thread. */
    fun want(motors: Int) {
        val strong = motors ushr 16
        val weak = (motors and 0xFFFF) * 2 / 3   // the small motor is felt less
        val next = if (on) max(strong, weak) * 255 / 0xFFFF else 0
        val now = SystemClock.uptimeMillis()
        val same = (next == 0) == (level == 0) && abs(next - level) < 12
        // A steady one is renewed before it runs out; changes no closer together than a motor can follow.
        if (same && (next == 0 || now - at < LENGTH / 2)) return
        if (next != 0 && now - at < 25) return
        level = next
        at = now
        worker.execute { runCatching { if (next == 0) stop() else shake(next) } }
    }

    fun end() {
        level = 0
        worker.execute { runCatching { stop() } }
        worker.shutdown()
    }

    private fun motors(): VibratorManager? =
        InputDevice.getDevice(controller)?.vibratorManager?.takeIf { it.vibratorIds.isNotEmpty() }

    private fun own(): Vibrator? = if (second && !handheld) null else c.getSystemService(VibratorManager::class.java)?.defaultVibrator?.takeIf { it.hasVibrator() }

    private fun shake(strength: Int) {
        if (SteamControllers.isOne(controller)) return SteamControllers.rumble(controller, strength)
        val pad = motors()
        val adjusts = if (pad != null) pad.getVibrator(pad.vibratorIds[0]).hasAmplitudeControl() else own()?.hasAmplitudeControl() == true
        val effect = VibrationEffect.createOneShot(LENGTH, if (adjusts) strength.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE)
        if (pad != null) pad.vibrate(CombinedVibration.createParallel(effect)) else own()?.let { ownOn = true; it.vibrate(effect) }
    }

    private fun stop() {
        if (SteamControllers.isOne(controller)) SteamControllers.rumble(controller, 0)
        motors()?.cancel()
        if (ownOn) c.getSystemService(VibratorManager::class.java)?.defaultVibrator?.cancel()
        ownOn = false
    }

    companion object {
        private const val LENGTH = 1000L
        /** The built-in cores whose games can rumble. */
        val CORES = setOf("dolphin", "pcsx", "joey64", "mgba")
    }
}
