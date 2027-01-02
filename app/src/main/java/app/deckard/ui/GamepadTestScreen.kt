package app.deckard.ui

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.deckard.tr
import kotlinx.coroutines.delay

/**
 * Settings → Emulation → Gamepad test: every press, stick and trigger as Android reports it,
 * before Deckard's own button layout swap. Holding B (or the menu button) for a second leaves.
 */
object GamepadTest {
    /** Keys down right now, and every key pressed since the page opened. */
    val down = mutableStateMapOf<Int, Boolean>()
    val seen = mutableStateMapOf<Int, Boolean>()
    /** Last value of each axis (sticks, triggers, the D-pad as a hat). */
    val axes = mutableStateMapOf<Int, Float>()
    var device by mutableStateOf<String?>(null)
    var last by mutableStateOf<String?>(null)
    /** When B or the menu button went down, to leave on a long hold. */
    var leaveSince by mutableStateOf(0L)
    var leaveProgress by mutableFloatStateOf(0f)
    /** Whether each trigger has sent an analog value (then it fills as far as it's pulled). */
    var analogL by mutableStateOf(false)
    var analogR by mutableStateOf(false)

    fun reset() { down.clear(); seen.clear(); axes.clear(); device = null; last = null; leaveSince = 0L; leaveProgress = 0f
        analogL = false; analogR = false }

    private fun isLeaveKey(code: Int) = code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK

    private fun nameOf(e: android.view.InputEvent) = if (app.deckard.data.SteamControllers.isOne(e.deviceId)) "Steam Controller" else e.device?.name

    fun key(e: KeyEvent) {
        val code = e.keyCode
        nameOf(e)?.let { device = it }
        when (e.action) {
            KeyEvent.ACTION_DOWN -> {
                if (e.repeatCount == 0) {
                    down[code] = true; seen[code] = true
                    last = "${KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")} · key $code · scan ${e.scanCode}"
                    if (isLeaveKey(code)) leaveSince = e.eventTime
                }
            }
            KeyEvent.ACTION_UP -> {
                down.remove(code)
                if (isLeaveKey(code)) { leaveSince = 0L; leaveProgress = 0f }
            }
        }
    }

    /** The system's Home button (Retroid Pocket 6), which reaches Deckard only as the home intent. */
    fun home() {
        seen[KeyEvent.KEYCODE_HOME] = true
        last = tr("HOME · from the system's Home button")
    }

    fun motion(e: MotionEvent): Boolean {
        if (e.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK && e.source and InputDevice.SOURCE_GAMEPAD != InputDevice.SOURCE_GAMEPAD) return false
        if (e.action != MotionEvent.ACTION_MOVE) return false
        nameOf(e)?.let { device = it }
        AXES.forEach { a -> axes[a] = e.getAxisValue(a) }
        val l = maxOf(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE))
        val r = maxOf(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS))
        if (l > 0f) analogL = true
        if (r > 0f) analogR = true
        if (l > 0.5f) seen[L_TRIGGER] = true
        if (r > 0.5f) seen[R_TRIGGER] = true
        return true
    }

    /** Not key codes: the analog triggers, marked as tried once pulled halfway. */
    const val L_TRIGGER = -1
    const val R_TRIGGER = -2

    val AXES = listOf(
        MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ,
        MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS,
        MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y,
    )

    /** Keys the drawing shows; anything else pressed is listed under it. */
    val DRAWN = setOf(
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
        KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
        KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_MODE,
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_MOVE_HOME,
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
    )
}

private const val HOLD_TO_LEAVE = 1_000L

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GamepadTestScreen(vm: AppViewModel) {
    // A long hold of B or the menu button leaves; every other press is the tester's.
    LaunchedEffect(Unit) {
        GamepadTest.reset()
        while (true) {
            val since = GamepadTest.leaveSince
            if (since == 0L) GamepadTest.leaveProgress = 0f
            else {
                val held = android.os.SystemClock.uptimeMillis() - since
                GamepadTest.leaveProgress = (held.toFloat() / HOLD_TO_LEAVE).coerceIn(0f, 1f)
                if (held >= HOLD_TO_LEAVE) { GamepadTest.reset(); vm.back(); return@LaunchedEffect }
            }
            delay(16)
        }
    }
    val t = GamepadTest
    val hatX = t.axes[MotionEvent.AXIS_HAT_X] ?: 0f
    val hatY = t.axes[MotionEvent.AXIS_HAT_Y] ?: 0f
    val ltrig = maxOf(t.axes[MotionEvent.AXIS_LTRIGGER] ?: 0f, t.axes[MotionEvent.AXIS_BRAKE] ?: 0f)
    val rtrig = maxOf(t.axes[MotionEvent.AXIS_RTRIGGER] ?: 0f, t.axes[MotionEvent.AXIS_GAS] ?: 0f)
    val lSeen = t.seen[GamepadTest.L_TRIGGER] == true
    val rSeen = t.seen[GamepadTest.R_TRIGGER] == true
    fun pressed(vararg codes: Int) = codes.any { t.down[it] == true }
    fun tested(vararg codes: Int) = codes.any { t.seen[it] == true }

    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Gamepad test"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("Each button lights up while it's held and stays tinted once it has worked · what Android sends, before Deckard's Xbox swap"),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 860.dp).fillMaxWidth().padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Shoulders and triggers.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Trigger("L2", ltrig, t.analogL,
                            pressed(KeyEvent.KEYCODE_BUTTON_L2), tested(KeyEvent.KEYCODE_BUTTON_L2) || lSeen)
                        Key("L1", pressed(KeyEvent.KEYCODE_BUTTON_L1), tested(KeyEvent.KEYCODE_BUTTON_L1), Modifier.width(110.dp).height(40.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Key("R1", pressed(KeyEvent.KEYCODE_BUTTON_R1), tested(KeyEvent.KEYCODE_BUTTON_R1), Modifier.width(110.dp).height(40.dp))
                        Trigger("R2", rtrig, t.analogR,
                            pressed(KeyEvent.KEYCODE_BUTTON_R2), tested(KeyEvent.KEYCODE_BUTTON_R2) || rSeen)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    // D-pad: as keys or as the hat axis, whichever the device sends.
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DPad(
                        up = pressed(KeyEvent.KEYCODE_DPAD_UP) || hatY < -0.5f,
                        down = pressed(KeyEvent.KEYCODE_DPAD_DOWN) || hatY > 0.5f,
                        left = pressed(KeyEvent.KEYCODE_DPAD_LEFT) || hatX < -0.5f,
                        right = pressed(KeyEvent.KEYCODE_DPAD_RIGHT) || hatX > 0.5f,
                    )
                    Stick("L3", t.axes[MotionEvent.AXIS_X] ?: 0f, t.axes[MotionEvent.AXIS_Y] ?: 0f,
                        pressed(KeyEvent.KEYCODE_BUTTON_THUMBL), tested(KeyEvent.KEYCODE_BUTTON_THUMBL))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Key("Select", pressed(KeyEvent.KEYCODE_BUTTON_SELECT), tested(KeyEvent.KEYCODE_BUTTON_SELECT), Modifier.width(84.dp).height(36.dp))
                            Key("Start", pressed(KeyEvent.KEYCODE_BUTTON_START), tested(KeyEvent.KEYCODE_BUTTON_START), Modifier.width(84.dp).height(36.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Key(tr("Home"), pressed(KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_BUTTON_MODE),
                                tested(KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_BUTTON_MODE), Modifier.width(84.dp).height(36.dp))
                            Key(tr("Back"), pressed(KeyEvent.KEYCODE_BACK), tested(KeyEvent.KEYCODE_BACK), Modifier.width(84.dp).height(36.dp))
                        }
                    }
                    // Face buttons where the Retroid has them: X on top, A right, B below, Y left.
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Face(t)
                    Stick("R3", t.axes[MotionEvent.AXIS_Z] ?: 0f, t.axes[MotionEvent.AXIS_RZ] ?: 0f,
                        pressed(KeyEvent.KEYCODE_BUTTON_THUMBR), tested(KeyEvent.KEYCODE_BUTTON_THUMBR))
                    }
                }
                // Anything the drawing has no place for.
                val others = t.seen.keys.filter { it > 0 && it !in GamepadTest.DRAWN }.sorted()
                if (others.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    others.forEach { code ->
                        Key(KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_"), t.down[code] == true, true, Modifier.height(32.dp).padding(horizontal = 0.dp), wide = true)
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Palette.Surface).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(t.device ?: tr("Press a button"), style = Type.title, color = Palette.Text)
                Text(t.last ?: tr("The last button's Android name and codes show here"), style = Type.body, color = Palette.Dim)
            }
            Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { GamepadTest.reset(); vm.back() }.padding(8.dp), horizontalAlignment = Alignment.End) {
                Text(tr("Hold B to leave"), style = Type.label, color = if (t.leaveProgress > 0f) Palette.Text else Palette.Dim)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.width(120.dp).height(6.dp).clip(CircleShape).background(Palette.Track)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(t.leaveProgress).background(Palette.Accent))
                }
            }
        }
    }
}

private fun fill(pressed: Boolean, tested: Boolean): Color = when {
    pressed -> Palette.Accent
    tested -> Palette.Accent.copy(alpha = 0.22f)
    else -> Palette.SurfaceHi
}

@Composable
private fun Key(label: String, pressed: Boolean, tested: Boolean, modifier: Modifier, shape: Shape = RoundedCornerShape(12.dp), wide: Boolean = false) {
    Box(
        modifier.clip(shape).background(fill(pressed, tested))
            .then(if (wide) Modifier.padding(horizontal = 12.dp) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Type.label, color = if (pressed) Palette.OnAccent else Palette.Text, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Trigger(label: String, value: Float, analog: Boolean, pressed: Boolean, tested: Boolean) {
    // An analog trigger fills from the bottom as far as it's pulled; a digital one fills all at once.
    val shown = if (analog) value.coerceIn(0f, 1f) else if (pressed) 1f else 0f
    val accent = Palette.Accent
    Box(Modifier.width(110.dp).height(40.dp).clip(RoundedCornerShape(12.dp)).background(fill(false, tested))) {
        Canvas(Modifier.fillMaxSize()) {
            val h = size.height * shown
            drawRect(accent, topLeft = Offset(0f, size.height - h), size = androidx.compose.ui.geometry.Size(size.width, h))
        }
        Text(label, style = Type.label, color = if (shown > 0.5f) Palette.OnAccent else Palette.Text, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun DPad(up: Boolean, down: Boolean, left: Boolean, right: Boolean) {
    val t = GamepadTest
    val s = 38.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Key("▲", up, t.seen[KeyEvent.KEYCODE_DPAD_UP] == true, Modifier.size(s))
        Row {
            Key("◀", left, t.seen[KeyEvent.KEYCODE_DPAD_LEFT] == true, Modifier.size(s))
            Spacer(Modifier.size(s))
            Key("▶", right, t.seen[KeyEvent.KEYCODE_DPAD_RIGHT] == true, Modifier.size(s))
        }
        Key("▼", down, t.seen[KeyEvent.KEYCODE_DPAD_DOWN] == true, Modifier.size(s))
    }
}

@Composable
private fun Face(t: GamepadTest) {
    val s: Dp = 40.dp
    fun on(code: Int) = t.down[code] == true
    fun was(code: Int) = t.seen[code] == true
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Key("X", on(KeyEvent.KEYCODE_BUTTON_X), was(KeyEvent.KEYCODE_BUTTON_X), Modifier.size(s), CircleShape)
        Row {
            Key("Y", on(KeyEvent.KEYCODE_BUTTON_Y), was(KeyEvent.KEYCODE_BUTTON_Y), Modifier.size(s), CircleShape)
            Spacer(Modifier.size(s))
            Key("A", on(KeyEvent.KEYCODE_BUTTON_A), was(KeyEvent.KEYCODE_BUTTON_A), Modifier.size(s), CircleShape)
        }
        Key("B", on(KeyEvent.KEYCODE_BUTTON_B), was(KeyEvent.KEYCODE_BUTTON_B), Modifier.size(s), CircleShape)
    }
}

@Composable
private fun Stick(label: String, x: Float, y: Float, pressed: Boolean, tested: Boolean) {
    val moved = kotlin.math.abs(x) > 0.05f || kotlin.math.abs(y) > 0.05f
    val accent = Palette.Accent
    val track = Palette.Track
    val ring = if (pressed) accent else if (tested) accent.copy(alpha = 0.5f) else track
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(Palette.SurfaceHi).border(3.dp, ring, CircleShape)) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val c = Offset(size.width / 2f, size.height / 2f)
                drawLine(track, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 2f)
                drawLine(track, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 2f)
                drawCircle(track, radius = r * 0.5f, center = c, style = Stroke(2f))
                val reach = r - 9.dp.toPx()
                val dot = Offset(c.x + x.coerceIn(-1f, 1f) * reach, c.y + y.coerceIn(-1f, 1f) * reach)
                drawCircle(if (moved || pressed) accent else Color(0xFF9C9CA8), radius = 7.dp.toPx(), center = dot)
            }
        }
        Text(
            "$label · ${"%.2f".format(x)}, ${"%.2f".format(y)}",
            style = Type.label, color = Palette.Dim,
        )
    }
}
