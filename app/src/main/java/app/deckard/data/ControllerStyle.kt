package app.deckard.data

import android.content.Context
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
 * Retroid's own Controller style, as in its Android quick settings: which way
 * A and B, X and Y are, in every app. Deckard's Button layout is this one where
 * the device has it, and then does no swapping of its own ([ButtonSwap]).
 * Three settings, always changed together like Retroid's button does, through
 * [RetroidService]; the system swaps its controller for another at once.
 */
object ControllerStyle {
    internal const val MODE = "temp_abxy_layout_mode"               // 0 Xbox, 1 Standard, 2 none
    internal const val FLIP = "flip_button_layout"                  // 1 for Xbox
    internal const val NO_PAD = "no_create_gamepad_button_layout"   // 1 for none

    enum class Style(val label: String) { Xbox("Xbox"), Standard(tr("Standard")), None(tr("None")) }

    /** The device has it, and the service that changes it. */
    var available by mutableStateOf(false)
        private set
    var style by mutableStateOf(Style.Standard)
        private set

    fun read(c: Context) {
        fun get(key: String) = runCatching { Settings.System.getString(c.contentResolver, key) }.getOrNull()
        val busy = RetroidService.busy(MODE) || RetroidService.busy(FLIP) || RetroidService.busy(NO_PAD)
        val flip = get(FLIP)
        available = flip != null && RetroidService.available
        if (!available || busy) return
        // What the controller follows; the mode is only what Retroid's button shows.
        style = when {
            get(NO_PAD) == "1" -> Style.None
            flip == "1" -> Style.Xbox
            else -> Style.Standard
        }
    }

    /** Xbox, or Standard; from none (no controller at all), Xbox. */
    fun toggle() {
        val xbox = style != Style.Xbox
        style = if (xbox) Style.Xbox else Style.Standard
        RetroidService.put(MODE, if (xbox) "0" else "1")
        RetroidService.put(FLIP, if (xbox) "1" else "0")
        RetroidService.put(NO_PAD, "0")
    }

    val ABOUT = tr("The Retroid's own controller style, for every app")
}

/** The controller style, read now and every second while shown (Android's quick settings change it too). */
@Composable
fun rememberControllerStyle(): ControllerStyle {
    val context = LocalContext.current
    remember { ControllerStyle.also { it.read(context) } }
    LaunchedEffect(Unit) { while (true) { delay(1_000); ControllerStyle.read(context) } }
    return ControllerStyle
}
