package app.deckard.ui

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import app.deckard.tr

/** The in-game CRT shaders, over Deckard's own screens (Settings → Look and feel → Screen effect). */
enum class LauncherCrt(val label: String, val about: String) {
    Off(tr("Off"), tr("Deckard's screens as they are")),
    Crt("CRT", tr("The in-game CRT's lines and color mask over all of Deckard")),
    Curved(tr("Curved CRT"), tr("The in-game Curved CRT: lines on a bulging tube, darker towards the corners"));

    companion object {
        /** RuntimeShader needs Android 13. */
        val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }
}

// The player's CRT and Curved CRT (player.cpp), for a whole screen: a line every
// LINE pixels stands in for a game's line, the same mask, curve and vignette.
private const val AGSL = """
uniform shader content;
uniform float2 size;
uniform float curved;
const float LINE = 4.0;
half4 main(float2 xy) {
    float2 uv = xy / size;
    float vig = 1.0;
    float edge = 1.0;
    if (curved > 0.5) {
        float2 p = uv * 2.0 - 1.0;
        p *= 1.0 + 0.045 * (p.yx * p.yx);
        uv = p * 0.5 + 0.5;
        if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return half4(0.0, 0.0, 0.0, 1.0);
        float2 e = uv * (1.0 - uv.yx);
        vig = clamp(pow(e.x * e.y * 18.0, 0.22), 0.0, 1.0);
        edge = smoothstep(0.0, 0.006, min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y)));
    }
    float2 pos = uv * size;
    float3 c = float3(content.eval(pos).rgb);
    float d = abs(fract(pos.y / LINE) - 0.5) * 2.0;
    float lum = dot(c, float3(0.3, 0.6, 0.1));
    float k = curved > 0.5 ? mix(0.5, 0.2, lum) : mix(0.55, 0.25, lum);
    c *= 1.0 - k * d * d;
    float m = mod(xy.x, 3.0);
    float lo = curved > 0.5 ? 0.92 : 0.9;
    float3 mask = m < 1.0 ? float3(1.0, lo, lo) : (m < 2.0 ? float3(lo, 1.0, lo) : float3(lo, lo, 1.0));
    c *= mask * (curved > 0.5 ? 1.2 * vig * edge : 1.18);
    return half4(half3(min(c, float3(1.0))), 1.0);
}
"""

/** Draws what it's on through [mode]'s CRT shader; nothing when it's Off or the device is older than Android 13. */
@Composable
fun Modifier.launcherCrt(mode: LauncherCrt): Modifier {
    if (mode == LauncherCrt.Off || !LauncherCrt.supported) return this
    var size by remember { mutableStateOf(IntSize.Zero) }
    val effect = remember(mode, size) {
        if (size.width == 0 || size.height == 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null
        else RuntimeShader(AGSL).run {
            setFloatUniform("size", size.width.toFloat(), size.height.toFloat())
            setFloatUniform("curved", if (mode == LauncherCrt.Curved) 1f else 0f)
            RenderEffect.createRuntimeShaderEffect(this, "content").asComposeRenderEffect()
        }
    }
    return this.onSizeChanged { size = it }.graphicsLayer { renderEffect = effect }
}
