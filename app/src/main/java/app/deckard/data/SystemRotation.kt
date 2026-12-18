package app.deckard.data

import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.provider.Settings
import android.view.Display

/**
 * Android's own auto-rotate, the same switch as in its quick settings: every
 * Rotation button in Deckard turns this. Changing it needs Android's "Modify
 * system settings" for Deckard once (the same as brightness).
 */
object SystemRotation {
    fun isOn(c: Context) =
        runCatching { Settings.System.getInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1 }.getOrDefault(false)

    /** Turns it over and returns the new state; without the permission, opens Android's page for it. */
    fun toggle(c: Context): Boolean {
        if (!Settings.System.canWrite(c)) {
            runCatching {
                c.startActivity(
                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return isOn(c)
        }
        val on = !isOn(c)
        runCatching {
            // Off: the screen stays the way it is now, like Android's own switch.
            if (!on) {
                val rotation = c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).rotation
                Settings.System.putInt(c.contentResolver, Settings.System.USER_ROTATION, rotation)
            }
            Settings.System.putInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 1 else 0)
        }
        val now = isOn(c)
        prefs(c).edit().putBoolean(CHOICE, now).apply()
        return now
    }

    private const val CHOICE = "autoRotate"
    private fun prefs(c: Context) = c.getSharedPreferences("rotation", Context.MODE_PRIVATE)

    /** The choice made with Deckard's Rotation buttons; off until one is used. */
    fun choice(c: Context): Boolean = prefs(c).getBoolean(CHOICE, false)

    /**
     * Android (its window manager, Retroid's tools) sometimes turns auto-rotate back on by itself:
     * while Deckard is on screen, it goes back to the [choice].
     */
    fun keep(c: Context) {
        if (!Settings.System.canWrite(c)) return
        val want = choice(c)
        if (isOn(c) == want) return
        runCatching {
            if (!want) {
                val rotation = c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).rotation
                Settings.System.putInt(c.contentResolver, Settings.System.USER_ROTATION, rotation)
            }
            Settings.System.putInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (want) 1 else 0)
        }
    }

    /** Keeps the [choice] while it's registered (an activity's onResume to onPause). */
    class Keeper(private val c: Context) : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = keep(c)
        fun start() {
            keep(c)
            c.contentResolver.registerContentObserver(Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION), false, this)
        }
        fun stop() = c.contentResolver.unregisterContentObserver(this)
    }
}
