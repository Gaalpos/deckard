package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.deckard.data.StickLights
import app.deckard.data.rememberStickLights
import app.deckard.player.PanelLabel
import app.deckard.player.SliderCard
import app.deckard.tr

/**
 * A color as the sliders see it. Kept apart from the light's own value, which
 * loses the hue of a gray or a black on the way.
 */
private class Picked(rgb: Int) {
    var rgb = rgb
        private set
    /** Hue 0..360, then strength and shade 0..1. */
    var hsv by mutableStateOf(hsvOf(rgb))
        private set

    /** The light changed elsewhere (a swatch, Android's settings). */
    fun follow(now: Int) {
        if (now == rgb) return
        rgb = now
        hsv = hsvOf(now)
    }

    fun set(hue: Float = hsv[0], strength: Float = hsv[1], shade: Float = hsv[2]): Int {
        hsv = floatArrayOf(hue.coerceIn(0f, 359f), strength.coerceIn(0f, 1f), shade.coerceIn(0f, 1f))
        rgb = android.graphics.Color.HSVToColor(hsv) and 0xFFFFFF
        return rgb
    }

    private companion object {
        fun hsvOf(rgb: Int) = FloatArray(3).also { android.graphics.Color.colorToHSV(rgb or 0xFF000000.toInt(), it) }
    }
}

private fun opaque(rgb: Int) = Color(0xFF000000.toInt() or rgb)

/** Everything about the joystick lights: on or off, effect, brightness, and the colors (the same or one each). */
@Composable
internal fun StickLightRows(sticks: StickLights, first: FocusRequester, roomy: Boolean) {
    val lit = sticks.state.on
    OptionCard(
        tr("Joystick lights"), { sticks.toggle() },
        subtitle = if (lit) tr("The lights around the joysticks, everywhere on the device") else tr("Off: the joysticks stay dark"),
        icon = Icons.Rounded.Lightbulb, showCheck = false, compact = !roomy, requester = first,
        trailing = { if (lit) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim) },
    )
    OptionCard(
        tr("Effect"), { sticks.nextEffect() },
        subtitle = sticks.effect.about + if (sticks.effect == StickLights.Effect.Steady) "" else tr(" · on Deckard's screens and in its games"),
        icon = Icons.Rounded.AutoAwesome, showCheck = false, compact = !roomy,
        trailing = { Tag(sticks.effect.label) },
    )
    if (sticks.effect != StickLights.Effect.Steady) {
        val f = sticks.speedFactor
        SliderCard(
            tr("Speed"), Icons.Rounded.Speed,
            value = sticks.speed,
            valueLabel = if (sticks.speed == 0.5f) tr("Normal")
            else (if (f < 1f) "%.2f" else "%.1f").format(java.util.Locale.US, f).trimEnd('0').trimEnd('.') + "×",
            subtitle = tr("How fast the {0} goes · from 4 times slower to 4 times faster", sticks.effect.label.lowercase()),
            onStep = { sticks.changeSpeed(sticks.speed + it * 0.05f) },
            onSet = { sticks.changeSpeed(it) },
            roomy = roomy,
        )
    }
    SliderCard(
        tr("Brightness"), Icons.Rounded.BrightnessMedium,
        value = sticks.state.level, valueLabel = "${Math.round(sticks.state.level * 100)}%", subtitle = tr("Both joysticks"),
        onStep = { sticks.setLevel(sticks.state.level + it * 0.05f) },
        onSet = { sticks.setLevel(it) },
        roomy = roomy,
    )
    val rainbow = sticks.effect == StickLights.Effect.Rainbow
    OptionCard(
        tr("Joystick colors"), { sticks.toggleSplit() },
        subtitle = when {
            rainbow && sticks.split -> tr("Each joystick is at the other end of the rainbow")
            sticks.split -> tr("Each joystick has its own color")
            else -> tr("Both joysticks have the same color")
        },
        icon = Icons.Rounded.ColorLens, showCheck = false, compact = !roomy,
        trailing = { Tag(if (sticks.split) tr("Different") else tr("Same")) },
    )
    // The rainbow has every color already.
    if (rainbow) return
    val sides = if (sticks.split) listOf(StickLights.Side.Left, StickLights.Side.Right) else listOf(StickLights.Side.Both)
    sides.forEach { key(it) { SideRows(sticks, it, roomy) } }
}

@Composable
private fun SideRows(sticks: StickLights, side: StickLights.Side, roomy: Boolean) {
    val now = sticks.state.color(side)
    val picked = remember { Picked(now) }
    picked.follow(now)
    val (hue, strength, shade) = picked.hsv
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelLabel(side.label)
        Box(
            Modifier.padding(top = 8.dp).size(16.dp).clip(CircleShape).background(opaque(now))
                .border(1.dp, Palette.Dim, CircleShape),
        )
        Text("#%06X".format(java.util.Locale.ROOT, now), style = Type.label, color = Palette.Dim, modifier = Modifier.padding(top = 8.dp))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StickLights.presets.forEach { (name, rgb) ->
            Swatch(name, rgb, chosen = rgb == now, Modifier.weight(1f)) { sticks.setColor(side, rgb) }
        }
    }
    // A white or a black has no hue to move: choosing one brings the color out.
    fun setHue(h: Float) = sticks.setColor(
        side, picked.set(hue = h, strength = if (picked.hsv[1] == 0f) 1f else picked.hsv[1], shade = if (picked.hsv[2] == 0f) 1f else picked.hsv[2]),
    )
    SliderCard(
        tr("Color"), Icons.Rounded.ColorLens,
        value = hue / 359f, valueLabel = "${Math.round(hue)}°", subtitle = tr("Around the color wheel"),
        // It goes around: past the end, the start.
        onStep = { setHue((picked.hsv[0] + it * 3f + 360f) % 360f) },
        onSet = { setHue(it * 359f) },
        roomy = roomy, track = remember { Brush.horizontalGradient((0..6).map { Color.hsv((it * 60f).coerceAtMost(359f), 1f, 1f) }) },
    )
    SliderCard(
        tr("Strength"), Icons.Rounded.Contrast,
        value = strength, valueLabel = "${Math.round(strength * 100)}%", subtitle = tr("From white to the full color"),
        onStep = { sticks.setColor(side, picked.set(strength = picked.hsv[1] + it * 0.02f)) },
        onSet = { sticks.setColor(side, picked.set(strength = it)) },
        roomy = roomy, track = Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue.coerceIn(0f, 359f), 1f, 1f))),
    )
    SliderCard(
        tr("Shade"), Icons.Rounded.BrightnessMedium,
        value = shade, valueLabel = "${Math.round(shade * 100)}%",
        subtitle = if (side == StickLights.Side.Both) tr("From dark to bright") else tr("From dark to bright, this joystick's"),
        onStep = { sticks.setColor(side, picked.set(shade = picked.hsv[2] + it * 0.02f)) },
        onSet = { sticks.setColor(side, picked.set(shade = it)) },
        roomy = roomy, track = Brush.horizontalGradient(listOf(Color.Black, Color.hsv(hue.coerceIn(0f, 359f), strength, 1f))),
    )
}

@Composable
private fun Swatch(name: String, rgb: Int, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.height(34.dp).semantics { contentDescription = name }
            .onFocusChanged { focused = it.isFocused }
            .border(2.dp, if (focused) Palette.Accent else Color.Transparent, shape)
            .clip(shape).pressable(onClick = onClick).padding(4.dp)
            .clip(RoundedCornerShape(7.dp)).background(opaque(rgb)),
        contentAlignment = Alignment.Center,
    ) {
        // The one in use: a dark dot, seen on every one of them.
        if (chosen) Box(Modifier.size(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.75f)))
    }
}

/** Settings → Look and feel → Joystick lights. */
@Composable
fun StickLightsScreen() {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val sticks = rememberStickLights()
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Joystick lights"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("The joysticks show each change as you make it."),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StickLightRows(sticks, first, roomy = true)
                Spacer(Modifier.height(8.dp))
            }
        }
        HintBar("A" to tr("Choose"), "←→" to tr("Adjust"), "B" to tr("Back"))
    }
}
