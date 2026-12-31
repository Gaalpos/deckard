package app.deckard.ui

import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.tr
import kotlin.math.cos
import kotlin.math.sin

/**
 * Focus can't land on a composable until it is laid out, so this retries
 * for a few frames until [isFocused] says it worked.
 */
suspend fun requestFocusWhenReady(requester: FocusRequester, isFocused: () -> Boolean = { false }) {
    app.deckard.KeyFocus.last = requester
    repeat(30) {
        runCatching { requester.requestFocus() }
        withFrameNanos { }
        if (isFocused()) return
    }
}

/** For a list's ends: up on the first item goes to the last ([up]), down on the last back to the first ([down]). */
fun Modifier.wrapFocus(up: FocusRequester? = null, down: FocusRequester? = null): Modifier = focusProperties {
    if (up != null) this.up = up
    if (down != null) this.down = down
}

private fun Modifier.optionalFocus(requester: FocusRequester?): Modifier =
    if (requester != null) focusRequester(requester) else this

/**
 * The basic focusable surface for D-pad and touch. Expressive: on focus its
 * corners morph rounder, it lifts a little on a bouncy spring, its surface
 * brightens and an accent outline appears. [content] gets the focus state.
 */
@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    requester: FocusRequester? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    rest: Dp = 18.dp,
    focus: Dp = 30.dp,
    lift: Float = 1.025f,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    onFocus: () -> Unit = {},
    content: @Composable ColumnScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val radius by animateDpAsState(if (focused) focus else rest, Motion.bouncy(Dp.VisibilityThreshold), label = "cardRadius")
    val scale by animateFloatAsState(if (focused) lift else 1f, Motion.bouncy(0.001f), label = "cardLift")
    val bg by animateColorAsState(
        when {
            selected -> Palette.Accent.copy(alpha = if (focused) 0.30f else 0.20f)
            focused -> Palette.SurfaceHi
            else -> Palette.Surface
        },
        Motion.tint(),
        label = "cardBg",
    )
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.4f }
            .optionalFocus(requester)
            .onFocusChanged {
                if (it.isFocused != focused) {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                }
            }
            .clip(shape)
            .background(bg)
            .glassEdge(shape)
            .border(2.dp, if (focused) Palette.Accent else Color.Transparent, shape)
            .pressable(enabled, onClick)
            .padding(padding),
    ) { content(focused) }
}

/**
 * A pill button. Round at rest, it morphs toward a rounded square when
 * focused. [primary] fills it with the accent.
 */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
    requester: FocusRequester? = null,
    iconTint: Color? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val corner by animateFloatAsState(if (focused) 30f else 50f, Motion.bouncy(0.1f), label = "pillCorner")
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, Motion.bouncy(0.001f), label = "pillLift")
    val shape = RoundedCornerShape(percent = corner.toInt().coerceIn(0, 50))
    val bg by animateColorAsState(
        when {
            primary -> Palette.Accent
            focused -> Palette.SurfaceHi
            else -> Palette.Surface
        },
        label = "pillBg",
    )
    val tint = if (primary) Palette.OnAccent else Palette.Text
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.4f }
            .optionalFocus(requester)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(bg)
            .border(2.dp, if (focused) (if (primary) Palette.Text else Palette.Accent) else Color.Transparent, shape)
            .pressable(enabled, onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = iconTint ?: tint, modifier = Modifier.size(18.dp))
                if (text.isNotEmpty()) Spacer(Modifier.width(8.dp))
            }
            if (text.isNotEmpty()) Text(text, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/**
 * A choice in a list (setup steps, settings): icon, title, subtitle and a
 * check circle that fills when [selected].
 */
@Composable
fun OptionCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    /** A picture in the icon's place, shown in full color (a site's own icon). */
    image: androidx.compose.ui.graphics.painter.Painter? = null,
    /** A system's icon in the icon's place, tinted like one. */
    system: app.deckard.data.GameSystem? = null,
    selected: Boolean = false,
    showCheck: Boolean = true,
    enabled: Boolean = true,
    requester: FocusRequester? = null,
    /** Tighter, for lists that should show more at once (the shelf's menu). */
    compact: Boolean = false,
    /** Back to the default value: X while the row is focused. */
    onDefault: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val narrow = LocalNarrow.current
    val latest by androidx.compose.runtime.rememberUpdatedState(onDefault)
    val token = remember { Any() }
    val defaultable = if (onDefault == null) Modifier else Modifier
        .onFocusChanged { f ->
            if (f.isFocused) DefaultAction.offer(token) { latest?.invoke() } else DefaultAction.withdraw(token)
        }
        // In a game's panels, X reaches the row itself (Deckard's own screens ask DefaultAction instead).
        .onPreviewKeyEvent { e ->
            if (e.key.nativeKeyCode == android.view.KeyEvent.KEYCODE_BUTTON_X) {
                if (e.type == KeyEventType.KeyDown) latest?.invoke()
                true
            } else false
        }
    androidx.compose.runtime.DisposableEffect(token) { onDispose { DefaultAction.withdraw(token) } }
    FocusCard(
        onClick, modifier.then(defaultable).fillMaxWidth(), requester = requester, enabled = enabled, selected = selected,
        padding = if (compact) PaddingValues(horizontal = 14.dp, vertical = 9.dp) else PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 14.dp)) {
            if (image != null) {
                androidx.compose.foundation.Image(
                    image, contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.size(if (compact) 34.dp else 40.dp).clip(RoundedCornerShape(if (compact) 10.dp else 12.dp)),
                )
            } else if (icon != null || system != null) {
                Box(
                    Modifier.size(if (compact) 34.dp else 40.dp).clip(RoundedCornerShape(if (compact) 10.dp else 12.dp))
                        .background(if (selected) Palette.Accent else Palette.Track),
                    contentAlignment = Alignment.Center,
                ) {
                    val tint = if (selected) Palette.OnAccent else Palette.Accent
                    if (system != null) Icon(systemIcon(system), contentDescription = null, tint = tint, modifier = Modifier.size(if (compact) 26.dp else 30.dp))
                    else if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(if (compact) 19.dp else 22.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.title, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = Type.body, color = Palette.Dim, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (narrow && trailing != null) Box(Modifier.padding(top = 6.dp)) { trailing() }
            }
            if (!narrow) trailing?.invoke()
            if (showCheck) CheckDot(selected)
        }
    }
}

/** In a panel too narrow for a card's text and its value side by side: the value goes under the text. */
val LocalNarrow = androidx.compose.runtime.staticCompositionLocalOf { false }

/** A button of a left side menu shown as tiles ([TileMenu]). */
class MenuTile(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    /** A short line under the label: a count, a name. */
    val note: String? = null,
    val enabled: Boolean = true,
    val modifier: Modifier = Modifier,
    /** Being held ([HoldPress]): a ring in the icon's place. */
    val progress: Float = 0f,
)

/** A tile is this tall, or a line more. */
val TILE_HEIGHT = 78.dp

/** Inside a tile: the icon, and to its right the label with [notes] under it, one to a line. The label can take two lines. */
@Composable
fun TileContent(icon: ImageVector, label: String, notes: List<Pair<String, Color>>, tint: Color = Palette.Accent, progress: Float = 0f) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (progress > 0f) HoldRing(progress, 25.dp)
        else Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(25.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = Type.label, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            notes.forEach { (text, color) -> Text(text, style = Type.label, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/**
 * A left side menu's buttons as tiles, [columns] to a row, under [head] (a
 * button as wide as the menu). Up and down wrap around and keep their column;
 * left and right stay in the row, except that right from its end calls
 * [onRight] (the quick settings beside it), when there is one. [first] is the
 * top button's.
 */
@Composable
fun TileMenu(head: MenuTile?, tiles: List<MenuTile>, columns: Int, first: FocusRequester, gap: Dp = 8.dp, onRight: (() -> Unit)? = null) {
    val rows = listOfNotNull(head?.let { listOf(it) }) + tiles.chunked(columns)
    val own = remember(tiles.size, columns, head != null) { rows.map { r -> r.map { FocusRequester() } } }
    fun requester(r: Int, c: Int) = if (r == 0 && c == 0) first else own[r][c]
    fun modifier(r: Int, c: Int): Modifier {
        // A button that's off can't take focus: the ones past it do.
        fun vertical(step: Int): FocusRequester {
            for (k in 1 until rows.size) {
                val to = (r + step * k).mod(rows.size)
                val at = rows[to].indices.filter { rows[to][it].enabled }.minByOrNull { kotlin.math.abs(it - c) } ?: continue
                return requester(to, at)
            }
            return FocusRequester.Cancel
        }
        val before = (c - 1 downTo 0).firstOrNull { rows[r][it].enabled }
        val after = (c + 1 until rows[r].size).firstOrNull { rows[r][it].enabled }
        return Modifier
            .focusProperties {
                up = vertical(-1)
                down = vertical(1)
                left = before?.let { requester(r, it) } ?: FocusRequester.Cancel
                right = after?.let { requester(r, it) } ?: FocusRequester.Cancel
            }
            .onPreviewKeyEvent { e ->
                if (after != null || onRight == null || e.key.nativeKeyCode != android.view.KeyEvent.KEYCODE_DPAD_RIGHT) return@onPreviewKeyEvent false
                if (e.type == KeyEventType.KeyDown) onRight()
                true
            }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        rows.forEachIndexed { r, row ->
            if (r == 0 && head != null) OptionCard(
                head.label, head.onClick, modifier(0, 0), subtitle = head.note, icon = head.icon,
                showCheck = false, compact = true, enabled = head.enabled, requester = first,
            ) else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEachIndexed { c, t ->
                    FocusCard(
                        t.onClick, Modifier.weight(1f).height(TILE_HEIGHT).then(modifier(r, c)).then(t.modifier),
                        requester = requester(r, c), enabled = t.enabled, focus = 24.dp,
                        padding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                    ) { TileContent(t.icon, t.label, listOfNotNull(t.note?.takeIf { it.isNotBlank() }?.let { it to Palette.Dim }), progress = t.progress) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A round check that fills with the accent when on. */
@Composable
fun CheckDot(on: Boolean) {
    val size by animateDpAsState(if (on) 26.dp else 22.dp, Motion.bouncy(Dp.VisibilityThreshold), label = "check")
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (on) Palette.Accent else Color.Transparent)
            .border(2.dp, if (on) Palette.Accent else Palette.Faint, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(Icons.Rounded.Check, contentDescription = tr("Selected"), tint = Palette.OnAccent, modifier = Modifier.size(16.dp))
    }
}

/** A switch: a rounded, outlined track that fills with color when [on], and a white knob that slides to its right end. [default] says so beside it. */
@Composable
fun SwitchMark(on: Boolean, default: Boolean = false) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (default) Text(tr(" (default)").trim(), style = Type.label, color = Palette.Dim, maxLines = 1)
    val at by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, label = "switch")
    val state = if (on) tr("On") else tr("Off")
    androidx.compose.foundation.Canvas(
        Modifier.size(width = 50.dp, height = 30.dp).semantics { stateDescription = state },
    ) {
        val r = size.height / 2
        val line = 3.dp.toPx()
        val round = androidx.compose.ui.geometry.CornerRadius(r, r)
        drawRoundRect(androidx.compose.ui.graphics.lerp(Palette.Track, Palette.Accent, at), cornerRadius = round)
        drawRoundRect(
            Color(0xFF8B929A), androidx.compose.ui.geometry.Offset(line / 2, line / 2),
            androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
            androidx.compose.ui.geometry.CornerRadius(r - line / 2), androidx.compose.ui.graphics.drawscope.Stroke(line),
        )
        drawCircle(Color.White, r - line, androidx.compose.ui.geometry.Offset(r + (size.width - 2 * r) * at, r))
    }
}

/** "[label] (default)"; a label already ending in parentheses takes it inside them: "mGBA (Built-in, default)". */
fun withDefault(label: String): String =
    if (label.endsWith(")")) label.dropLast(1) + tr(", default)") else tr("{0} (default)", label)

/** Small tinted label, e.g. "Found" or "ES-DE"; [default] adds "(default)". */
@Composable
fun Tag(label: String, color: Color = Palette.Accent, default: Boolean = false) {
    Text(
        if (default) tr("{0} (default)", label) else label,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .clip(Shape.chip)
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Expressive wavy progress: the filled part waves, the track stays flat and ends in a dot. */
@Composable
fun WavyProgress(fraction: Float, modifier: Modifier = Modifier, color: Color = Palette.Accent) {
    val track = Palette.Track
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), spring(dampingRatio = 0.9f, stiffness = 200f), label = "progress")
    val t = rememberInfiniteTransition(label = "wave")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "phase")
    Canvas(modifier.fillMaxWidth().height(12.dp)) {
        val stroke = 4.dp.toPx()
        val cy = size.height / 2
        val amp = 2.5.dp.toPx()
        val wave = 20.dp.toPx()
        val gap = 6.dp.toPx()
        val start = stroke / 2
        val end = size.width - stroke / 2
        val fillEnd = start + (end - start) * f
        if (f > 0f) {
            val path = Path()
            var x = start
            fun y(x: Float) = cy + amp * sin(2 * Math.PI * (x / wave - phase)).toFloat()
            path.moveTo(x, y(x))
            while (x < fillEnd) {
                x = minOf(x + 2f, fillEnd)
                path.lineTo(x, y(x))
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
fun ExpressiveLoading(size: Dp = 52.dp) {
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
            val rr = r * (1 + pulse * cos(lobes * a)).toFloat()
            val ang = a + Math.toRadians(turn.toDouble())
            val x = cx + rr * cos(ang).toFloat()
            val y = cy + rr * sin(ang).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, accent)
    }
}

@Composable
fun EmptyView(message: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(message, color = Palette.Dim, textAlign = TextAlign.Center, style = Type.body)
    }
}

// ---- controller hints ----

private val BadgeFill = Color(0xFF2A2A33)
private val BadgeEdge = Color(0xFF55555F)
private val BadgeSize = 16.dp

/** Face-button letters: A green, B red, X blue, Y yellow. */
private val faceLetter = mapOf(
    "A" to Color(0xFF4ADE80),
    "B" to Color(0xFFF87171),
    "X" to Color(0xFF60A5FA),
    "Y" to Color(0xFFFACC15),
)

private val badgeText = TextStyle(fontWeight = FontWeight.ExtraBold)

/**
 * A controller button icon. Face buttons (A, B, X, Y) are circles with a
 * colored letter; Start is a menu icon, Select a view icon, "Menu" the
 * round menu button (a dot), "DPad" a D-pad;
 * anything else (L1, R1, …) is a rounded pill.
 */
@Composable
fun ButtonBadge(key: String) {
    val circle = Modifier.size(BadgeSize).clip(CircleShape).background(BadgeFill).border(1.dp, BadgeEdge, CircleShape)
    when (key) {
        "A", "B", "X", "Y" -> Box(circle, contentAlignment = Alignment.Center) {
            Text(key, color = faceLetter.getValue(key), fontSize = 10.sp, lineHeight = 10.sp, style = badgeText, maxLines = 1)
        }
        "Start" -> Box(
            circle.drawBehind {
                val stroke = 1.4.dp.toPx()
                listOf(0.36f, 0.5f, 0.64f).forEach { y ->
                    drawLine(Color.White, Offset(size.width * 0.3f, size.height * y), Offset(size.width * 0.7f, size.height * y), stroke, StrokeCap.Round)
                }
            },
        )
        "Select" -> Box(
            circle.drawBehind {
                val w = size.width
                val h = size.height
                val stroke = Stroke(1.2.dp.toPx())
                drawRect(Color.White, Offset(w * 0.26f, h * 0.3f), Size(w * 0.3f, h * 0.24f), style = stroke)
                drawRect(BadgeFill, Offset(w * 0.42f, h * 0.44f), Size(w * 0.34f, h * 0.26f))
                drawRect(Color.White, Offset(w * 0.42f, h * 0.44f), Size(w * 0.34f, h * 0.26f), style = stroke)
            },
        )
        // The round menu button under a Retroid Classic's screen: a dot in a circle.
        "Menu" -> Box(
            circle.drawBehind { drawCircle(Color.White, size.minDimension * 0.17f) },
        )
        "DPad" -> Box(
            Modifier.size(BadgeSize).drawBehind {
                val w = size.width
                val arm = w * 0.36f
                val r = CornerRadius(2.dp.toPx())
                val edge = 1.dp.toPx()
                drawRoundRect(BadgeEdge, Offset((w - arm) / 2 - edge, 0f), Size(arm + edge * 2, w), r)
                drawRoundRect(BadgeEdge, Offset(0f, (w - arm) / 2 - edge), Size(w, arm + edge * 2), r)
                drawRoundRect(BadgeFill, Offset((w - arm) / 2, edge), Size(arm, w - edge * 2), r)
                drawRoundRect(BadgeFill, Offset(edge, (w - arm) / 2), Size(w - edge * 2, arm), r)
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

/**
 * Button legend along the bottom edge, e.g. [A] Open  [B] Back. Hidden when
 * Settings → Look and feel → Button guide is off, unless it's shown [always].
 */
@Composable
fun HintBar(vararg hints: Pair<String, String>, always: Boolean = false) {
    if (!app.deckard.data.ButtonGuide.shown && !always) {
        // A little room in its place, so nothing touches the screen's edge.
        Spacer(Modifier.height(8.dp))
        return
    }
    val content = @Composable {
        hints.forEach { (key, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                key.split('/').forEach { ButtonBadge(it) }
                Text(label, color = Palette.Dim, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
    // Closer together in a narrow panel, and on a second line when they still don't fit.
    if (LocalNarrow.current) androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().background(Palette.Bg).padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) { content() }
    else Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .background(Palette.Bg)
            .padding(horizontal = 12.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/**
 * The focused option's way back to its default value (X). Deckard's own
 * screens take X before any view sees it, so the view model asks here.
 */
object DefaultAction {
    private var owner: Any? = null
    var action by mutableStateOf<(() -> Unit)?>(null)
        private set

    fun offer(who: Any, a: () -> Unit) { owner = who; action = a }
    fun withdraw(who: Any) { if (owner === who) { owner = null; action = null } }
}

/**
 * [clickable], but A (or the D-pad's center, Enter) acts when it goes down rather than
 * when it comes back up, like a console menu: the press is answered at once. Touch
 * still clicks on release. The matching release is swallowed, so it can't reach
 * whatever the press opened.
 */
fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier = this
    .onPreviewKeyEvent { e ->
        if (!enabled) return@onPreviewKeyEvent false
        val code = e.nativeKeyEvent.keyCode
        if (code != android.view.KeyEvent.KEYCODE_BUTTON_A && code != android.view.KeyEvent.KEYCODE_DPAD_CENTER &&
            code != android.view.KeyEvent.KEYCODE_ENTER && code != android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
        ) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) onClick()
        true
    }
    .clickable(enabled = enabled, onClick = onClick)
