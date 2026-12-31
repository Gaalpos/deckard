package app.deckard.wasabi.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.ContentTransform
import app.deckard.Lang
import app.deckard.tr
import kotlin.math.abs
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Add
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Accent colors offered in Settings. */
enum class AccentColor(val label: String, val color: Color) {
    Wasabi("Wasabi", Color(0xFF9DC93B)),
    Teal(tr("Teal"), Color(0xFF2EC4B6)),
    Sky(tr("Sky"), Color(0xFF5AB0FF)),
    Violet(tr("Violet"), Color(0xFFB48CFF)),
    Pink(tr("Pink"), Color(0xFFFF6FB5)),
    Coral(tr("Coral"), Color(0xFFFF7A5C)),
    Gold(tr("Gold"), Color(0xFFF5B700)),
}

/** The app's look, chosen in Settings → Design. */
enum class DesignStyle(val label: String, val blurb: String) {
    Expressive("Material 3 Expressive", tr("Rounder shapes that morph on focus, colors tinted by your accent, bouncy motion and wavy progress")),
    Classic(tr("Classic"), tr("Flat and compact: true black, outlines and thin progress bars")),
}

/**
 * The active design. Material 3 Expressive is built into Wasabi's own
 * components (rows, pills, progress, loading, titles) rather than stock
 * Material widgets, so it works the same with the D-pad.
 */
object Design {
    var style by mutableStateOf(DesignStyle.Expressive)
    val expressive get() = style == DesignStyle.Expressive

    /** Game and badge pictures. */
    val thumbShape: Shape get() = RoundedCornerShape(if (expressive) 14.dp else 8.dp)
    /** Cards and panels (stat tiles, update box, …). */
    val cardShape: Shape get() = RoundedCornerShape(if (expressive) 22.dp else 10.dp)
        /** Small labels (Mastered, HARDCORE, …). */
    val chipShape: Shape get() = if (expressive) RoundedCornerShape(50) else RoundedCornerShape(4.dp)

    /** A bouncy spring for shapes and sizes (classic: a quick settle). */
    fun <T> bouncy(visibility: T? = null) =
        if (expressive) spring(dampingRatio = 0.55f, stiffness = 500f, visibilityThreshold = visibility)
        else spring(dampingRatio = 1f, stiffness = 1500f, visibilityThreshold = visibility)
}

/** Title sizes: Expressive headings are bigger and heavier. */
object Type {
    fun title(base: Int): TextUnit = if (Design.expressive) (base + 4).sp else base.sp
    val titleWeight: FontWeight get() = if (Design.expressive) FontWeight.ExtraBold else FontWeight.Bold
}

object Palette {
    /** The chosen accent. Composables that read [Accent] redraw when it changes. */
    var accentColor by mutableStateOf(AccentColor.Wasabi.color)
    // Classic: true black for the AMOLED panel. Expressive: surfaces tinted by the accent.
    val Solid: Color get() = if (Design.expressive) lerp(Color(0xFF000000), Accent, 0.035f) else Color(0xFF000000)
    val SolidSurface: Color get() = if (Design.expressive) lerp(Color(0xFF111113), Accent, 0.09f) else Color(0xFF141418)
    // Deckard's glass look goes for these pages too.
    val Bg: Color get() = if (app.deckard.ui.Glass.on) Solid.copy(alpha = 0f) else Solid
    val Surface: Color get() = app.deckard.ui.Palette.glass(SolidSurface, 0.88f)
    val SurfaceHi: Color get() = app.deckard.ui.Palette.glass(if (Design.expressive) lerp(Color(0xFF1B1B1F), Accent, 0.22f) else Color(0xFF26262E), 0.74f)
    val Track: Color get() = app.deckard.ui.Palette.glass(if (Design.expressive) lerp(Color(0xFF29292D), Accent, 0.16f) else Color(0xFF2E2E36), 0.78f)
    val Accent: Color get() = accentColor   // hardcore, focus, selection (Deckard's accent)
    val Soft = Color(0xFFAFC0D8)        // softcore / silver
    val Text = Color(0xFFF2F2F5)
    val Dim = Color(0xFF9C9CA8)
    val Faint = Color(0xFF62626C)
    val Error = Color(0xFFFF7A7A)
}

@Composable
fun WasabiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Accent,
            onPrimary = Color.Black,
            background = Palette.Solid,
            onBackground = Palette.Text,
            surface = Palette.SolidSurface,
            onSurface = Palette.Text,
            surfaceVariant = Palette.SurfaceHi,
            onSurfaceVariant = Palette.Dim,
            outline = Palette.Faint,
            error = Palette.Error,
        ),
        shapes = if (Design.expressive) Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp),
        ) else Shapes(),
        content = content,
    )
}

/**
 * A list row that works with the D-pad: it is always focusable (so the list
 * can scroll with the pad), shows a wasabi-green outline when focused, and grabs
 * focus when the view model asks for [focusKey].
 */
@Composable
fun FocusRow(
    focusKey: String,
    vm: AppViewModel,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    if (vm.focusTarget == focusKey) {
        LaunchedEffect(focusKey) {
            requestFocusWhenReady(requester) { focused }
            vm.consumeFocus(focusKey)
        }
    }
    // Expressive: corners grow and the row lifts a little when focused, on a spring.
    val radius by animateDpAsState(
        when {
            !Design.expressive -> 12.dp
            focused -> 26.dp
            else -> 18.dp
        },
        Design.bouncy(Dp.VisibilityThreshold), label = "rowRadius",
    )
    val lift by animateFloatAsState(if (Design.expressive && focused) 1.015f else 1f, Design.bouncy(0.001f), label = "rowLift")
    val bg by animateColorAsState(if (focused) Palette.SurfaceHi else Palette.Surface, label = "rowBg")
    val shape = RoundedCornerShape(radius)
    val base = modifier
        .fillMaxWidth()
        .graphicsLayer { scaleX = lift; scaleY = lift }
        .focusRequester(requester)
        .onFocusChanged {
            if (it.isFocused != focused) {
                focused = it.isFocused
                if (it.isFocused) vm.rememberFocus(focusKey)
            }
        }
        .clip(shape)
        .background(bg)
        .border(2.dp, if (focused) Palette.Accent else Color.Transparent, shape)
    val interactive = if (onClick != null) base.clickable(onClick = onClick) else base.focusable()
    Row(
        interactive.padding(horizontal = if (Design.expressive) 12.dp else 10.dp, vertical = if (Design.expressive) 10.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    focusKey: String? = null,
    vm: AppViewModel? = null,
    compact: Boolean = false,
    icon: ImageVector? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    if (focusKey != null && vm != null && vm.focusTarget == focusKey) {
        LaunchedEffect(focusKey) {
            requestFocusWhenReady(requester) { focused }
            vm.consumeFocus(focusKey)
        }
    }
    // Expressive: a round pill that morphs to a rounded square when focused (spring).
    val corner by animateFloatAsState(if (Design.expressive && focused) 28f else 50f, Design.bouncy(0.1f), label = "pillCorner")
    val shape = RoundedCornerShape(percent = corner.toInt().coerceIn(0, 50))
    val bg by animateColorAsState(
        when {
            selected -> Palette.Accent
            focused -> Palette.SurfaceHi
            else -> Palette.Surface
        },
        label = "pillBg",
    )
    val big = Design.expressive
    Box(
        modifier
            .focusRequester(requester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused && focusKey != null) vm?.rememberFocus(focusKey)
            }
            .clip(shape)
            .background(bg)
            .border(2.dp, if (focused) (if (selected) Palette.Text else Palette.Accent) else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) (if (big) 12.dp else 10.dp) else (if (big) 16.dp else 12.dp),
                vertical = if (compact) (if (big) 6.dp else 5.dp) else (if (big) 8.dp else 6.dp),
            ),
    ) {
        val tint = if (selected) Color.Black else Palette.Text
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = text.ifEmpty { null }, tint = tint, modifier = Modifier.size(if (compact) 15.dp else 16.dp))
                if (text.isNotEmpty()) Spacer(Modifier.width(5.dp))
            }
            if (text.isNotEmpty()) {
                Text(
                    text,
                    color = tint,
                    fontSize = if (compact) 12.sp else 13.sp,
                    fontWeight = if (big) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Buttons that can refresh (chosen in Settings). The Retroid Pocket Classic
 * has L1/R1 (tabs) and L2/R2 on the shoulders and no sticks, so no L3/R3.
 */
enum class RefreshButton(val label: String, val keyCode: Int) {
    R2("R2", android.view.KeyEvent.KEYCODE_BUTTON_R2),
    L2("L2", android.view.KeyEvent.KEYCODE_BUTTON_L2),
    Select("Select", android.view.KeyEvent.KEYCODE_BUTTON_SELECT),
}

/** Controller settings that hint bars and key handling read. */
object Controls {
    var refresh by mutableStateOf(RefreshButton.R2)
}

/** Use as a HintBar key to show whichever button refreshes. */
const val REFRESH = "\u0000refresh"

// Controller icons: one size, one neutral fill with a light edge so they
// read well on the black background, and bright colored face letters.
private val BadgeFill = Color(0xFF2A2A33)
private val BadgeEdge = Color(0xFF55555F)
private val BadgeSize = 20.dp

/** Face-button letters: A green, B red, X blue, Y yellow. */
private val faceLetter = mapOf(
    "A" to Color(0xFF4ADE80),
    "B" to Color(0xFFF87171),
    "X" to Color(0xFF60A5FA),
    "Y" to Color(0xFFFACC15),
)

/** Bold label text; line height equals the font size so it sits centered (no font padding by default). */
private val badgeText = TextStyle(fontWeight = FontWeight.ExtraBold)

/**
 * A controller button icon. Face buttons (A, B, X, Y) are circles with a
 * colored letter; shoulders (L1, R1, L2, R2) and any other named button are
 * rounded pills; Start is a menu icon, Select a view icon; "DPad" a D-pad
 * and "DPadLR" a D-pad with left/right arrows.
 */
@Composable
fun ButtonBadge(key: String) {
    val circle = Modifier.size(BadgeSize).clip(CircleShape).background(BadgeFill).border(1.dp, BadgeEdge, CircleShape)
    when (key) {
        "A", "B", "X", "Y" -> Box(circle, contentAlignment = Alignment.Center) {
            Text(key, color = faceLetter.getValue(key), fontSize = 12.sp, lineHeight = 12.sp, style = badgeText, maxLines = 1)
        }
        "Start", "Menu" -> Box(
            circle.drawBehind {
                val stroke = 1.4.dp.toPx()
                listOf(0.36f, 0.5f, 0.64f).forEach { y ->
                    drawLine(Color.White, Offset(size.width * 0.3f, size.height * y), Offset(size.width * 0.7f, size.height * y), stroke, StrokeCap.Round)
                }
            },
        )
        "Select", "View" -> Box(
            circle.drawBehind {
                val w = size.width
                val h = size.height
                val stroke = Stroke(1.2.dp.toPx())
                drawRect(Color.White, Offset(w * 0.26f, h * 0.3f), Size(w * 0.3f, h * 0.24f), style = stroke)
                drawRect(BadgeFill, Offset(w * 0.42f, h * 0.44f), Size(w * 0.34f, h * 0.26f))
                drawRect(Color.White, Offset(w * 0.42f, h * 0.44f), Size(w * 0.34f, h * 0.26f), style = stroke)
            },
        )
        "DPad", "DPadLR" -> Box(
            Modifier.size(BadgeSize).drawBehind {
                val w = size.width
                val arm = w * 0.36f
                val r = CornerRadius(2.dp.toPx())
                val edge = 1.dp.toPx()
                // Light edge first, then the fill, so the cross has a clean outline.
                drawRoundRect(BadgeEdge, Offset((w - arm) / 2 - edge, -0f), Size(arm + edge * 2, w), r)
                drawRoundRect(BadgeEdge, Offset(0f, (w - arm) / 2 - edge), Size(w, arm + edge * 2), r)
                drawRoundRect(BadgeFill, Offset((w - arm) / 2, edge), Size(arm, w - edge * 2), r)
                drawRoundRect(BadgeFill, Offset(edge, (w - arm) / 2), Size(w - edge * 2, arm), r)
                if (key == "DPadLR") {
                    val cy = w / 2
                    val t = w * 0.1f
                    drawPath(Path().apply { moveTo(w * 0.1f, cy); lineTo(w * 0.1f + t * 1.3f, cy - t); lineTo(w * 0.1f + t * 1.3f, cy + t); close() }, Color.White)
                    drawPath(Path().apply { moveTo(w * 0.9f, cy); lineTo(w * 0.9f - t * 1.3f, cy - t); lineTo(w * 0.9f - t * 1.3f, cy + t); close() }, Color.White)
                }
            },
        )
        else -> {
            val pill = RoundedCornerShape(6.dp)
            Box(
                Modifier.height(BadgeSize).clip(pill).background(BadgeFill).border(1.dp, BadgeEdge, pill).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(key, color = Color.White, fontSize = 10.sp, lineHeight = 10.sp, style = badgeText, maxLines = 1)
            }
        }
    }
}

@Composable
fun Thumb(url: String?, size: Dp, modifier: Modifier = Modifier, shape: Shape = Design.thumbShape, alpha: Float = 1f) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alpha = alpha,
        modifier = modifier.size(size).clip(shape).background(Palette.SurfaceHi),
    )
}

@Composable
fun ProgressLine(fraction: Float, hardcore: Boolean, modifier: Modifier = Modifier) {
    if (Design.expressive) {
        WavyProgress(fraction, if (hardcore) Palette.Accent else Palette.Soft, modifier)
        return
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Palette.Track),
    ) {
        if (fraction > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .background(if (hardcore) Palette.Accent else Palette.Soft),
            )
        }
    }
}

/** Small colored label for mastered / beaten games. */
@Composable
fun AwardTag(kind: String?) {
    val (label, color) = when (kind) {
        "mastered" -> tr("Mastered") to Palette.Accent
        "completed" -> tr("Completed") to Palette.Soft
        "beaten-hardcore" -> tr("Beaten") to Palette.Accent
        "beaten-softcore" -> tr("Beaten") to Palette.Soft
        else -> return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Tag(label, color)
        if (kind == "mastered" || kind == "beaten-hardcore") HardcoreBadge()
    }
}

/** Small tinted label, e.g. "Mastered" or "Follows you". */
@Composable
fun Tag(label: String, color: Color) {
    Text(
        label,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .clip(Design.chipShape)
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = if (Design.expressive) 8.dp else 6.dp, vertical = 1.dp),
    )
}

@Composable
fun LoadingView() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (Design.expressive) ExpressiveLoading()
        else CircularProgressIndicator(color = Palette.Accent, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
    }
}

@Composable
fun ErrorView(message: String, vm: AppViewModel, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = Palette.Error, textAlign = TextAlign.Center, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        Pill(tr("Retry"), onRetry, focusKey = "retry", vm = vm, icon = Icons.Rounded.Refresh)
    }
    LaunchedEffect(message) { vm.focusTarget = "retry" }
}

@Composable
fun EmptyView(message: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(message, color = Palette.Dim, textAlign = TextAlign.Center, fontSize = 14.sp)
    }
}

/** Button legend along the bottom edge, e.g. [A] Open  [B] Back. */
@Composable
fun HintBar(vararg hints: Pair<String, String>) {
    if (!app.deckard.data.ButtonGuide.shown) {
        // A little room in its place, so nothing touches the screen's edge.
        Spacer(Modifier.height(8.dp))
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .background(Palette.Bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hints.forEach { (rawKey, label) ->
            val key = if (rawKey == REFRESH) Controls.refresh.label else rawKey
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                // "L1/R1" shows as two badges.
                key.split('/').forEach { ButtonBadge(it) }
                Spacer(Modifier.width(2.dp))
                Text(label, color = Palette.Dim, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

// ---- formatting ----

private val apiDate = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
private val shortDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Lang.locale)

/** RetroAchievements dates are UTC, as "2024-03-01 18:22:10" or ISO-8601. */
fun parseDate(s: String?): Instant? {
    if (s.isNullOrBlank()) return null
    return runCatching {
        LocalDateTime.parse(s.take(19).replace('T', ' '), apiDate).toInstant(ZoneOffset.UTC)
    }.getOrNull()
}

fun ago(s: String?): String {
    val t = parseDate(s) ?: return ""
    val d = Duration.between(t, Instant.now())
    return when {
        d.toMinutes() < 1 -> tr("just now")
        d.toMinutes() < 60 -> tr("{0}m ago", d.toMinutes())
        d.toHours() < 24 -> tr("{0}h ago", d.toHours())
        d.toDays() < 30 -> tr("{0}d ago", d.toDays())
        else -> shortDate.format(t.atZone(ZoneId.systemDefault()))
    }
}

fun fullDate(s: String?): String =
    parseDate(s)?.let { shortDate.format(it.atZone(ZoneId.systemDefault())) }.orEmpty()

fun num(n: Int): String = NumberFormat.getIntegerInstance().format(n)

/**
 * Want to Play button for a game row: + to add, ✓ when it's on the list
 * (tap to remove). X does the same for the selected row.
 */
@Composable
fun WantToggle(vm: AppViewModel, gameId: Int) {
    val wanted = vm.isWanted(gameId) == true
    val busy = vm.wantBusy == gameId
    Icon(
        when {
            busy -> Icons.Rounded.Refresh
            wanted -> Icons.Rounded.Check
            else -> Icons.Rounded.Add
        },
        contentDescription = if (wanted) tr("On Want to Play") else tr("Add to Want to Play"),
        tint = if (wanted) Palette.Accent else Palette.Dim,
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .clickable { vm.toggleWantToPlay(gameId) }
            .background(if (wanted) Palette.Accent.copy(alpha = 0.15f) else Palette.SurfaceHi)
            .padding(4.dp),
    )
}

/**
 * Asks before signing out. Cancel is focused first so a stray A press is
 * harmless; B (or tapping outside) also cancels.
 */
@Composable
fun SignOutDialog(vm: AppViewModel) {
    val kind = vm.confirmSignOut ?: return
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(kind) { runCatching { cancelFocus.requestFocus() } }
    AlertDialog(
        onDismissRequest = { vm.cancelSignOut() },
        containerColor = Palette.Surface,
        titleContentColor = Palette.Text,
        textContentColor = Palette.Dim,
        title = {
            Text(if (kind == SignOutKind.App) tr("Sign out of Wasabi?") else tr("Sign out of retroachievements.org?"))
        },
        text = {
            Text(
                if (kind == SignOutKind.App) {
                    tr("You'll need your username and Web API key to sign in again. Your settings, favorites and hidden games stay on this device.")
                } else {
                    tr("Deckard will ask you to sign in to the website again the next time you add a game to Want to Play.")
                }
            )
        },
        confirmButton = {
            Button(
                onClick = { vm.confirmSignOutNow() },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Error, contentColor = Color.Black),
            ) { Text(tr("Sign out"), fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            OutlinedButton(onClick = { vm.cancelSignOut() }, modifier = Modifier.focusRequester(cancelFocus)) {
                Text(tr("Cancel"), color = Palette.Text)
            }
        },
    )
}

/**
 * Horizontal swipe to switch tabs: swipe left for the next tab, right for
 * the previous one (like R1 / L1). Things inside that scroll sideways (the
 * tab strip, image rows) get the drag first, so they keep scrolling.
 */
fun Modifier.swipeToSwitchTabs(onSwitch: (delta: Int) -> Unit): Modifier = composed {
    val current = rememberUpdatedState(onSwitch)
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    pointerInput(Unit) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = { if (abs(total) > threshold) current.value(if (total < 0) 1 else -1) },
            onDragCancel = { total = 0f },
            onHorizontalDrag = { change, dx ->
                total += dx
                change.consume()
            },
        )
    }
}

/** Short slide in the direction of travel (+1 next tab, -1 previous), with a fade. */
fun tabTransition(direction: Int): ContentTransform =
    if (Design.expressive) {
        // Expressive: a longer slide that settles on a spring.
        (slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = 320f, visibilityThreshold = IntOffset.VisibilityThreshold)) { w -> direction * w / 4 } +
            fadeIn(tween(160))) togetherWith
            (slideOutHorizontally(spring(stiffness = 420f, visibilityThreshold = IntOffset.VisibilityThreshold)) { w -> -direction * w / 4 } + fadeOut(tween(110)))
    } else (slideInHorizontally(tween(200)) { w -> direction * w / 6 } + fadeIn(tween(200))) togetherWith
        (slideOutHorizontally(tween(150)) { w -> -direction * w / 6 } + fadeOut(tween(150)))

/** Shown while Wasabi has no connection and is showing data saved earlier. */
@Composable
fun OfflineBanner() {
    if (!app.deckard.wasabi.data.RaApi.offline) return
    Text(
        tr("Offline · showing saved data"),
        color = Color.Black,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().background(Palette.Soft).padding(vertical = 3.dp),
        textAlign = TextAlign.Center,
    )
}

/**
 * Asks for focus, retrying for up to about half a second: right after a tab
 * switch the new content is still sliding in and may not take focus yet.
 */
suspend fun requestFocusWhenReady(requester: FocusRequester, isFocused: () -> Boolean) {
    repeat(30) {
        runCatching { requester.requestFocus() }
        withFrameNanos { }
        if (isFocused()) return
    }
}

/** A small "HARDCORE" chip for achievements unlocked in hardcore mode. */
@Composable
fun HardcoreBadge(modifier: Modifier = Modifier) {
    Text(
        "HARDCORE",
        color = Palette.Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp,
        maxLines = 1,
        modifier = modifier
            .clip(Design.chipShape)
            .background(Palette.Accent.copy(alpha = 0.16f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** "~12h 30m" for a time to beat in seconds. */
fun beatText(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return when {
        h >= 10 -> "~${h}h"
        h > 0 -> if (m > 0) "~${h}h ${m}m" else "~${h}h"
        else -> "~${maxOf(m, 1)}m"
    }
}

/**
 * The game's time to beat ("~12h to beat"), or null while unknown or when
 * there isn't enough data. Loads it if needed.
 */
@Composable
fun beatLabel(vm: AppViewModel, gameId: Int): String? {
    LaunchedEffect(gameId) { vm.ensureBeatTime(gameId) }
    val t = vm.beatTimes[gameId] ?: return null
    return if (t > 0) beatText(t) + tr(" to beat") else null
}

/**
 * Expressive progress: the filled part is a wave, then a small gap, the
 * track, and a stop dot at the end (Material 3 Expressive style).
 */
@Composable
private fun WavyProgress(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val track = Palette.Track
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), spring(dampingRatio = 0.9f, stiffness = 200f), label = "progress")
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val stroke = 4.dp.toPx()
        val cy = size.height / 2
        val amp = 2.dp.toPx()
        val wave = 18.dp.toPx()
        val gap = 5.dp.toPx()
        val start = stroke / 2
        val end = size.width - stroke / 2
        val fillEnd = start + (end - start) * f
        if (f > 0f) {
            val path = Path()
            var x = start
            path.moveTo(x, cy + amp * kotlin.math.sin(2 * Math.PI * x / wave).toFloat())
            while (x < fillEnd) {
                x = minOf(x + 2f, fillEnd)
                path.lineTo(x, cy + amp * kotlin.math.sin(2 * Math.PI * x / wave).toFloat())
            }
            drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
        val trackStart = if (f > 0f) fillEnd + gap + stroke else start
        if (trackStart < end) {
            drawLine(track, Offset(trackStart, cy), Offset(end, cy), strokeWidth = stroke, cap = StrokeCap.Round)
            drawCircle(color, radius = stroke * 0.4f, center = Offset(end, cy))   // stop dot
        }
    }
}

/**
 * Expressive loading indicator: a rotating, breathing scalloped shape in a
 * tinted circle, like Material 3 Expressive's contained loading indicator.
 */
@Composable
fun ExpressiveLoading(size: Dp = 48.dp) {
    val t = rememberInfiniteTransition(label = "loading")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "turn")
    val pulse by t.animateFloat(0.06f, 0.16f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "pulse")
    val accent = Palette.Accent
    val container = Palette.SurfaceHi
    Canvas(Modifier.size(size)) {
        drawCircle(container)
        val r = this.size.minDimension * 0.3f
        val cx = this.size.width / 2
        val cy = this.size.height / 2
        val lobes = 7
        val path = Path()
        val steps = 140
        for (i in 0..steps) {
            val a = 2 * Math.PI * i / steps
            val rr = r * (1 + pulse * kotlin.math.cos(lobes * a)).toFloat()
            val ang = a + Math.toRadians(turn.toDouble())
            val x = cx + rr * kotlin.math.cos(ang).toFloat()
            val y = cy + rr * kotlin.math.sin(ang).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, accent)
    }
}
