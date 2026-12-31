package app.deckard.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.tr

/** Accent colors offered in Settings. */
enum class AccentColor(val label: String, val color: Color) {
    Deckard("Deckard", Color(0xFFFFB454)),
    Wasabi("Wasabi", Color(0xFF9DC93B)),
    Teal(tr("Teal"), Color(0xFF2EC4B6)),
    Sky(tr("Sky"), Color(0xFF5AB0FF)),
    Violet(tr("Violet"), Color(0xFFB48CFF)),
    Pink(tr("Pink"), Color(0xFFFF6FB5)),
    Coral(tr("Coral"), Color(0xFFFF7A5C)),
}

/**
 * Material 3 Expressive colors: near-black surfaces tinted by the accent,
 * so the whole app picks up the chosen color. Composables that read
 * [Accent] redraw when it changes.
 */
object Palette {
    var accent by mutableStateOf(AccentColor.Deckard)
    val Accent: Color get() = accent.color
    /** The background and the cards, never see-through: for what covers something or is mixed into another color. */
    val Solid: Color get() = lerp(Color(0xFF000000), Accent, 0.035f)
    val SolidSurface: Color get() = lerp(Color(0xFF111113), Accent, 0.08f)
    /** A page's background: with [Glass], nothing, and what's behind every page shows. */
    val Bg: Color get() = if (Glass.on) Solid.copy(alpha = 0f) else Solid
    val Surface: Color get() = glass(SolidSurface, 0.88f)
    val SurfaceHi: Color get() = glass(lerp(Color(0xFF1B1B1F), Accent, 0.20f), 0.74f)
    val Track: Color get() = glass(lerp(Color(0xFF29292D), Accent, 0.16f), 0.78f)

    /** [solid], or with [Glass] a lighter tint that lets [clear] of what's behind through at the most. */
    fun glass(solid: Color, clear: Float): Color =
        if (!Glass.on) solid else lerp(solid, Color.White, 0.6f * Glass.a).copy(alpha = 1f - clear * Glass.a)

    /** A notice's background over a game: dark whatever the game shows. */
    fun over(alpha: Float): Color = SolidSurface.copy(alpha = alpha * (1f - 0.4f * Glass.a))
    /** Text on an accent-filled surface. */
    val OnAccent = Color(0xFF16120A)
    val Soft = Color(0xFFAFC0D8)        // softcore / silver
    val Text = Color(0xFFF2F2F5)
    val Dim: Color get() = lerp(Color(0xFF9C9CA8), Text, 0.4f * Glass.a)
    val Faint = Color(0xFF62626C)
    val Good = Color(0xFF4ADE80)
    val Error = Color(0xFFFF7A7A)
}

/**
 * Expressive but quick motion: a press should look answered within a frame or two.
 * Bouncy springs for shapes and sizes, a firmer one for offsets, and short tweens
 * for things that appear ([enter]) and go away ([exit], faster still).
 */
object Motion {
    fun <T> bouncy(visibility: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.6f, stiffness = 1100f, visibilityThreshold = visibility)
    fun <T> settle(visibility: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.92f, stiffness = 1000f, visibilityThreshold = visibility)
    fun <T> enter(): androidx.compose.animation.core.TweenSpec<T> =
        androidx.compose.animation.core.tween(150, easing = androidx.compose.animation.core.LinearOutSlowInEasing)
    fun <T> exit(): androidx.compose.animation.core.TweenSpec<T> =
        androidx.compose.animation.core.tween(90, easing = androidx.compose.animation.core.FastOutLinearInEasing)
    /** Colors that follow focus. */
    fun <T> tint(): androidx.compose.animation.core.TweenSpec<T> = androidx.compose.animation.core.tween(90)
}

/** Shapes: round at rest, morphing on focus (see the components). */
object Shape {
    val thumb = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(22.dp)
    val chip = RoundedCornerShape(50)
}

/** Big, heavy headings: Expressive type. */
object Type {
    val display = TextStyle(fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp)
    val headline = TextStyle(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold)
    val title = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val label = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun DeckardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Accent,
            onPrimary = Palette.OnAccent,
            background = Palette.Solid,
            onBackground = Palette.Text,
            surface = Palette.SolidSurface,
            onSurface = Palette.Text,
            surfaceVariant = Palette.SurfaceHi,
            onSurfaceVariant = Palette.Dim,
            outline = Palette.Faint,
            error = Palette.Error,
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp),
        ),
        typography = Typography(),
        content = content,
    )
}
