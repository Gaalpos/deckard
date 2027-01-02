package app.deckard.data

import android.view.KeyEvent

/**
 * What the 2026 Steam Controller says and is told, in bytes. It's no ordinary gamepad: it acts as a
 * keyboard and mouse until it's asked to stop, and its buttons come in reports of Valve's own.
 *
 * The layout is as documented by SteamlessController (https://github.com/ddeverill/SteamlessController,
 * MIT) and SDL's driver for it (SDL_hidapi_steam_triton.c, zlib).
 */
class SteamReport(val buttons: Int, val lt: Float, val rt: Float, val lx: Float, val ly: Float, val rx: Float, val ry: Float) {
    companion object {
        const val VALVE = 0x28DE
        const val WIRED = 0x1302
        const val BLUETOOTH = 0x1303
        /** The receivers, the puck first: each has a place for four controllers. */
        val RECEIVERS = setOf(0x1304, 0x1305)

        private val STATES = setOf(0x42, 0x45, 0x47)
        private val WIRELESS = setOf(0x46, 0x79)

        /** The triggers pulled far enough to be a button; bits the controller doesn't use. */
        const val L2 = 1 shl 30
        const val R2 = 1 shl 31

        /** Android's button for each bit. The ones it has no name for are spare buttons ([BackButtons]). */
        val KEYS: List<Pair<Int, Int>> = listOf(
            0x1 to KeyEvent.KEYCODE_BUTTON_A, 0x2 to KeyEvent.KEYCODE_BUTTON_B,
            0x4 to KeyEvent.KEYCODE_BUTTON_X, 0x8 to KeyEvent.KEYCODE_BUTTON_Y,
            0x80000 to KeyEvent.KEYCODE_BUTTON_L1, 0x200 to KeyEvent.KEYCODE_BUTTON_R1,
            L2 to KeyEvent.KEYCODE_BUTTON_L2, R2 to KeyEvent.KEYCODE_BUTTON_R2,
            0x8000 to KeyEvent.KEYCODE_BUTTON_THUMBL, 0x20 to KeyEvent.KEYCODE_BUTTON_THUMBR,
            0x4000 to KeyEvent.KEYCODE_BUTTON_SELECT, 0x40 to KeyEvent.KEYCODE_BUTTON_START,
            0x2000 to KeyEvent.KEYCODE_DPAD_UP, 0x400 to KeyEvent.KEYCODE_DPAD_DOWN,
            0x1000 to KeyEvent.KEYCODE_DPAD_LEFT, 0x800 to KeyEvent.KEYCODE_DPAD_RIGHT,
            0x10000 to KeyEvent.KEYCODE_BUTTON_MODE,
            0x10 to QUICK,
            0x4000000 to KeyEvent.KEYCODE_BUTTON_11, 0x400000 to KeyEvent.KEYCODE_BUTTON_12,
            0x20000 to KeyEvent.KEYCODE_BUTTON_13, 0x80 to KeyEvent.KEYCODE_BUTTON_14,
            0x40000 to KeyEvent.KEYCODE_BUTTON_15, 0x100 to KeyEvent.KEYCODE_BUTTON_16,
        )
        val USED = KEYS.fold(0) { m, (bit, _) -> m or bit }

        /** The one with three dots: the quick settings, unless it was given something else to do. */
        const val QUICK = KeyEvent.KEYCODE_BUTTON_10

        private fun i16(b: ByteArray, at: Int) = ((b[at].toInt() and 0xFF) or (b[at + 1].toInt() shl 8)).toShort().toInt()

        /** A report by cable or receiver, [n] bytes with its number first; null for any other kind. */
        fun usb(b: ByteArray, n: Int): SteamReport? = if (n > 0 && b[0].toInt() and 0xFF in STATES) read(b, n, 1) else null

        /** By Bluetooth it comes without its number. */
        fun bluetooth(b: ByteArray): SteamReport? = read(b, b.size, 0)

        /** From a receiver: a controller came (true) or went; null when it says neither. */
        fun wireless(b: ByteArray, n: Int): Boolean? =
            if (n < 2 || b[0].toInt() and 0xFF !in WIRELESS) null else when (b[1].toInt()) { 1 -> false; 2 -> true; else -> null }

        private fun read(b: ByteArray, n: Int, at: Int): SteamReport? {
            if (n < at + 17) return null
            fun axis(o: Int) = (i16(b, at + o) / 32767f).coerceIn(-1f, 1f)
            val buttons = (i16(b, at + 1) and 0xFFFF) or (i16(b, at + 3) shl 16)
            // Up is positive for the controller and negative for Android.
            return SteamReport(buttons, axis(5).coerceAtLeast(0f), axis(7).coerceAtLeast(0f), axis(9), -axis(11), axis(13), -axis(15))
        }

        /** No keyboard and mouse; it forgets after a few seconds, so it's asked again and again. */
        fun gamepadMode() = ByteArray(64).also {
            it[0] = 1                  // the report commands go in
            it[1] = 0x87.toByte()      // set settings
            it[2] = 3                  // one: its number and its value
            it[3] = 9                  // keyboard and mouse
        }

        /** Both grips at [speed], 0..0xFFFF; it lasts some 50 ms. */
        fun rumble(speed: Int) = ByteArray(10).also {
            it[0] = RUMBLE.toByte()
            it[4] = speed.toByte(); it[5] = (speed shr 8).toByte()
            it[7] = speed.toByte(); it[8] = (speed shr 8).toByte()
        }

        const val RUMBLE = 0x80
    }
}
