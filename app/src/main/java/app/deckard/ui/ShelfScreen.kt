package app.deckard.ui

import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import app.deckard.tr
import coil3.request.ImageRequest
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.widthIn
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.Game
import app.deckard.data.PinnedPlace
import coil3.compose.AsyncImage
import java.io.File

/**
 * The shelf home: one collection's games in a row (Recently played unless
 * another was chosen in Settings), the focused game's picture behind
 * everything, Favorites (or Recently played) underneath, and the whole
 * library a press of Start away.
 */
@Composable
fun ShelfHome(vm: AppViewModel) {
    val main = vm.shelf
    val mainGames = if (main.key == RECENT) main.games.take(20) else main.games
    val second = vm.secondShelf
    val secondGames = second?.games?.take(40).orEmpty()
    val (startRow, startCol) = vm.shelfFocus
    val mainReq = remember(main.key, mainGames.size) { List(mainGames.size + 1) { FocusRequester() } }
    val secondReq = remember(second?.key, secondGames.size) { List(secondGames.size) { FocusRequester() } }
    val pins = vm.pins
    val pinReq = remember(pins.size) { List(pins.size) { FocusRequester() } }
    val mainState = rememberLazyListState(initialFirstVisibleItemIndex = if (startRow == 0) startCol.coerceIn(0, mainGames.size) else 0)
    val secondState = rememberLazyListState(initialFirstVisibleItemIndex = if (startRow == 1) startCol.coerceIn(0, (secondGames.size - 1).coerceAtLeast(0)) else 0)
    // The row with focus is the big one: down to Favorites and it grows while the top row shrinks.
    // Focus passing over the cards while the menu opens or closes doesn't count.
    var onSecond by remember { mutableStateOf(startRow == 1 && second != null) }
    // Read only while laying out and drawing (in the lambdas below), so the swap never recomposes the shelf.
    val grow = animateFloatAsState(if (onSecond && second != null) 1f else 0f, Motion.settle(), label = "shelfRows")

    // Focus comes back to where it was: on arrival, and when the menu closes.
    LaunchedEffect(main.key, mainGames.size, vm.homeMenu) {
        if (vm.homeMenu) return@LaunchedEffect
        val target = when {
            startRow == 2 && pinReq.isNotEmpty() -> pinReq[startCol.coerceIn(0, pinReq.size - 1)]
            startRow == 1 && secondReq.isNotEmpty() -> secondReq[startCol.coerceIn(0, secondReq.size - 1)]
            else -> mainReq[startCol.coerceIn(0, mainReq.size - 1)]
        }
        if (startRow != 2) vm.onPins = false
        requestFocusWhenReady(target)
    }

    val focusManager = LocalFocusManager.current
    Box(
        Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            // The menu just opened and focus hasn't reached it yet: the D-pad goes to the menu, not the shelf behind.
            if (!vm.homeMenu || vm.panelHasFocus) return@onPreviewKeyEvent false
            val dir = when (e.key) {
                Key.DirectionDown -> FocusDirection.Down
                Key.DirectionUp -> FocusDirection.Up
                Key.DirectionLeft, Key.DirectionRight -> null
                else -> return@onPreviewKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown && dir != null) {
                val first = vm.menuFirst
                if (first != null && runCatching { first.requestFocus() }.isSuccess) focusManager.moveFocus(dir)
                // Not built yet: the menu applies it once it has focus.
                else vm.menuPending += if (dir == FocusDirection.Down) 1 else -1
            }
            true
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            GameInfo(vm, main.title)
            // Measured below the game's info: everything fits on one screen, so the title never
            // scrolls away, and the rows share all the height that's left (no empty band at the bottom).
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val label = if (second != null) RowLabel else 0.dp
                val rowPad = 20.dp * (if (second != null) 2 else 1)
                val empty = if (mainGames.isEmpty()) 28.dp else 0.dp
                // The Pinned row keeps one size; the game rows share the rest.
                val pinBlock = if (pins.isNotEmpty()) RowLabel + PinHeight + 12.dp else 0.dp
                val left = (maxHeight - label - rowPad - empty - pinBlock - 2.dp).coerceAtLeast(120.dp)
                val big = (if (second != null) left * 0.64f else left).coerceAtMost(360.dp)
                val small = (left - big).coerceAtMost(200.dp)
                // Both rows' cards are made at the big size once; the swap only scales them.
                val shrunk = if (big > 0.dp) small / big else 1f
                val mainScale = remember(shrunk) { { 1f + (shrunk - 1f) * grow.value } }
                val secondScale = remember(shrunk) { { shrunk + (1f - shrunk) * grow.value } }
                val cardH = big
                val cardW = big * 0.75f
                val pinnedRow = @Composable {
                    if (pins.isNotEmpty()) {
                        Text(
                            tr("PINNED"), style = Type.label, color = Palette.Accent,
                            modifier = Modifier.height(RowLabel).padding(start = 28.dp, top = 8.dp),
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            itemsIndexed(pins, key = { _, p -> p.key }) { i, pin ->
                                PinTile(
                                    vm, pin, pinReq[i],
                                    // Focus here leaves the game rows as they were: their sizes and the game shown above.
                                    onFocus = { if (!vm.homeMenu) { vm.shelfFocus = 2 to i; vm.onPins = true } },
                                    first = i == 0, last = i == pins.lastIndex,
                                )
                            }
                        }
                    }
                }
                // Between the rows without a second one is the bottom.
                val pinsAt = if (vm.pinnedPlace == PinnedPlace.Middle && second == null) PinnedPlace.Bottom else vm.pinnedPlace
                Column(Modifier.fillMaxSize()) {
                    if (pinsAt == PinnedPlace.Top) pinnedRow()
                    if (mainGames.isEmpty()) {
                        Text(
                            if (main.key == RECENT) tr("Games you play show up here.") else tr("Nothing in {0} yet.", main.title),
                            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 28.dp, bottom = 8.dp),
                        )
                    }
                    ShelfRow(mainState) {
                        itemsIndexed(mainGames, key = { _, g -> g.path }) { i, g ->
                            GameCard(
                                vm, g, cardW, cardH, mainScale, mainReq[i], enabled = true,
                                onFocus = { if (!vm.homeMenu) { vm.shelfGame = g; vm.shelfFocus = 0 to i; onSecond = false; vm.onPins = false } },
                                onClick = { vm.play(g) }, first = i == 0,
                            )
                        }
                        item(key = "library") {
                            LibraryCard(
                                vm, cardW, cardH, mainScale, mainReq[mainGames.size], enabled = true,
                                onFocus = { if (!vm.homeMenu) { vm.shelfGame = null; vm.shelfFocus = 0 to mainGames.size; onSecond = false; vm.onPins = false } },
                            )
                        }
                    }
                    if (pinsAt == PinnedPlace.Middle) pinnedRow()
                    if (second != null) {
                        Text(
                            second.title.uppercase(), style = Type.label, color = Palette.Accent,
                            modifier = Modifier.height(label).padding(start = 28.dp, top = 8.dp),
                        )
                        ShelfRow(secondState) {
                            itemsIndexed(secondGames, key = { _, g -> g.path }) { i, g ->
                                GameCard(
                                    vm, g, cardW, cardH, secondScale, secondReq[i], enabled = true,
                                    onFocus = { if (!vm.homeMenu) { vm.shelfGame = g; vm.shelfFocus = 1 to i; onSecond = true; vm.onPins = false } },
                                    onClick = { vm.play(g) }, first = i == 0, last = i == secondGames.size - 1,
                                )
                            }
                        }
                    }
                    if (pinsAt == PinnedPlace.Bottom) pinnedRow()
                }
            }
        }
    }
}

/** The Pinned row's tiles are this tall. */
private val PinHeight = 50.dp

/** A row's name above it (Favorites, Pinned). */
private val RowLabel = 26.dp

/** A pin: a collection or system (its color and a cover), or a shortcut (an icon on the accent). */
@Composable
private fun PinTile(vm: AppViewModel, pin: Pin, requester: FocusRequester, onFocus: () -> Unit, first: Boolean, last: Boolean) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, Motion.bouncy(0.001f), label = "pinScale")
    val outline by animateColorAsState(if (focused) Palette.Accent else Color.Transparent, label = "pinOutline")
    val shape = RoundedCornerShape(16.dp)
    val item = pin.item
    val cover = remember(item?.key, vm.covers) { item?.let { vm.tileCovers(it, 1).firstOrNull() } }
    val bg = pin.color?.let { tileColor(it) }
    Row(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .focusRequester(requester)
            .focusProperties {
                // The row's ends don't let focus slip sideways into nothing.
                if (first) left = FocusRequester.Cancel
                if (last) right = FocusRequester.Cancel
            }
            .onFocusChanged {
                if (it.isFocused != focused) {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                }
            }
            .height(PinHeight)
            .widthIn(min = 170.dp, max = 260.dp)
            .clip(shape)
            .background(
                if (bg != null) Brush.linearGradient(listOf(lerp(bg, Color.White, 0.10f), lerp(bg, Color.Black, 0.30f)))
                else Brush.linearGradient(listOf(Palette.SurfaceHi, Palette.Surface)),
            )
            .border(2.dp, outline, shape)
            .clickable { vm.openPin(pin) }
            .padding(start = 9.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(9.dp))
                .background(if (bg != null) Color.Black.copy(alpha = 0.25f) else Palette.Track),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) Cover(cover, item?.system?.system, Modifier.fillMaxSize(), radius = 0.dp, fit = false)
            else {
                val tint = if (bg != null) Color.White else Palette.Accent
                val system = item?.system?.system
                if (system != null) Icon(systemIcon(system), contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
                else Icon(pinIcon(pin), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
        Column {
            Text(pin.title, style = Type.title, color = if (bg != null) Color.White else Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(pin.detail, style = Type.label, color = if (bg != null) Color.White.copy(alpha = 0.75f) else Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A pin's icon when it has no cover. */
fun pinIcon(pin: Pin): ImageVector = when {
    pin.key == PIN_ACHIEVEMENTS -> Icons.Rounded.EmojiEvents
    pin.key == PIN_PROFILE -> Icons.Rounded.AccountCircle
    pin.key == PIN_PLAYTIME -> Icons.Rounded.Timer
    pin.key == PIN_SCREENSHOTS -> Icons.Rounded.PhotoLibrary
    pin.key == PIN_CLUBS -> Icons.Rounded.Forum
    pin.key == PIN_SEARCH -> Icons.Rounded.Search
    pin.key == PIN_LIBRARY -> Icons.Rounded.Apps
    pin.key == PIN_APPS -> Icons.Rounded.Android
    pin.key == PIN_SETTINGS -> Icons.Rounded.Settings
    pin.key == FAVORITES -> Icons.Rounded.Star
    pin.key == RECENT -> Icons.Rounded.History
    pin.key == WANT -> Icons.Rounded.BookmarkAdded
    pin.key == ALL -> Icons.Rounded.Apps
    pin.item?.system != null -> Icons.Rounded.SportsEsports
    else -> Icons.Rounded.CollectionsBookmark
}

@Composable
private fun ShelfRow(state: LazyListState, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    // No set height: the row is as tall as its (scaled) cards.
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth(),
        content = content,
    )
}

/** The focused game's picture, blurred and darkened, fading into the background toward the bottom. */
@Composable
fun Backdrop(vm: AppViewModel) {
    // Read here so a focus move only redraws the backdrop, not the screen around it.
    val game = vm.shelfGame
    val hero by produceState<File?>(null, game) { value = game?.let { vm.heroFor(it) } }
    Crossfade(hero, animationSpec = tween(220), label = "backdrop") { f ->
        if (f != null) {
            // Blurred anyway, so a small decode is enough: far less memory and decode time than full size.
            val context = LocalContext.current
            val request = remember(f) { ImageRequest.Builder(context).data(f).size(480, 270).build() }
            AsyncImage(
                model = request, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(28.dp).graphicsLayer { alpha = 0.6f },
            )
        }
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Palette.Bg.copy(alpha = 0.25f), Palette.Bg.copy(alpha = 0.7f), Palette.Bg)),
        ),
    )
}

/** Above the row: the row's name, then the focused game's title, system and when it was last played. */
@Composable
private fun GameInfo(vm: AppViewModel, rowTitle: String) {
    // Read here, not in the shelf: moving along a row then redraws only this header, not every row.
    val game = vm.shelfGame
    Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp, top = 8.dp, bottom = 2.dp)) {
        // The top row's name (the rows below have their own) shares its line with the status items:
        // no separate top bar on the shelf.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(rowTitle.uppercase(), style = Type.label, color = Palette.Accent, modifier = Modifier.weight(1f))
            StatusCluster(vm)
        }
        Text(
            game?.title ?: tr("Library"),
            style = Type.display, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 12.dp),
        )
        val detail = if (game == null) tr("Every collection and system · {0}", gameCount(vm.totalGames))
        else listOfNotNull(
            vm.systemOf(game)?.name,
            vm.played[game.path]?.let { playedLine(it) },
        ).joinToString(" · ")
        Text(detail, style = Type.body, color = Palette.Dim, maxLines = 1)
        vm.launchError?.let { Text(it, style = Type.body, color = Palette.Error, maxLines = 2) }
    }
}

/** Shared focus look for shelf cards: a lift and a light outline. */
@Composable
private fun ShelfFocusBox(
    width: Dp, height: Dp, size: () -> Float, requester: FocusRequester, enabled: Boolean,
    onFocus: () -> Unit, onClick: () -> Unit, first: Boolean = false, last: Boolean = false,
    /** True while the side menu is open: focus passing over the card then doesn't scroll the row. */
    menuOpen: () -> Boolean = { false },
    content: @Composable androidx.compose.foundation.layout.BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    // Read while drawing only, so the lift doesn't recompose the card.
    val scale = animateFloatAsState(if (focused) 1.06f else 1f, Motion.bouncy(0.001f), label = "cardScale")
    // On focus the row scrolls far enough to show the lifted card and a margin, not just its edge.
    val reveal = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val margin = with(LocalDensity.current) { 24.dp.toPx() }
    val box = with(LocalDensity.current) { Size(width.toPx(), height.toPx()) }
    // While its row grows (after a move between rows), keep following the focused card so it isn't pushed off screen.
    LaunchedEffect(focused) {
        if (focused && !menuOpen()) snapshotFlow { size() }.drop(1).collect {
            reveal.bringIntoView(Rect(-margin, 0f, box.width + margin, box.height))
        }
    }
    // The corners and outline animate while drawing only: a focus move doesn't recompose the cards.
    val radius = animateDpAsState(if (focused) 22.dp else 14.dp, Motion.bouncy(Dp.VisibilityThreshold), label = "cardRadius")
    val outline = animateColorAsState(if (focused) Palette.Accent else Color.Transparent, label = "cardOutline")
    Box(
        Modifier.scaledBy(size)
            .size(width, height)
            .bringIntoViewRequester(reveal)
            .graphicsLayer {
                scaleX = scale.value; scaleY = scale.value
                shape = RoundedCornerShape(radius.value)
                clip = true
            }
            .focusRequester(requester)
            .focusProperties {
                canFocus = enabled
                // The row's ends: focus stays put rather than jumping somewhere off the row.
                if (first) left = FocusRequester.Cancel
                if (last) right = FocusRequester.Cancel
            }
            .onFocusChanged {
                if (it.isFocused != focused) {
                    focused = it.isFocused
                    if (it.isFocused && !menuOpen()) {
                        onFocus()
                        scope.launch { reveal.bringIntoView(Rect(-margin, 0f, box.width + margin, box.height)) }
                    }
                }
            }
            .background(Palette.Surface)
            .pressable(onClick = onClick)
            .drawWithContent {
                drawContent()
                val c = outline.value
                if (c.alpha > 0f) {
                    val w = 3.dp.toPx()
                    val r = (radius.value.toPx() - w / 2).coerceAtLeast(0f)
                    drawRoundRect(
                        c, topLeft = Offset(w / 2, w / 2), size = Size(this.size.width - w, this.size.height - w),
                        cornerRadius = CornerRadius(r), style = Stroke(w),
                    )
                }
            },
    ) { content(focused) }
}

@Composable
private fun GameCard(
    vm: AppViewModel, game: Game, width: Dp, height: Dp, size: () -> Float, requester: FocusRequester, enabled: Boolean,
    onFocus: () -> Unit, onClick: () -> Unit, first: Boolean = false, last: Boolean = false,
) {
    val cover = remember(game.path, vm.covers) { vm.coverFor(game) }
    // The card takes the cover's own shape (same height for all), so the whole cover shows, uncropped.
    val ratio = coverRatio(cover)
    val w = if (cover != null && ratio > 0f) height * ratio.coerceIn(0.45f, 1.8f) else width
    ShelfFocusBox(w, height, size, requester, enabled, onFocus, onClick, first, last, menuOpen = { vm.homeMenu }) {
        Cover(cover, vm.systemOf(game), Modifier.fillMaxSize(), radius = 0.dp, fit = true, titled = true)
        if (cover == null) {
            // Without a cover the placeholder only shows the system: the title goes underneath.
            Text(
                game.title, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
            )
        }
        if (vm.collections.favorites.contains(game.path)) {
            Icon(
                Icons.Rounded.Star, contentDescription = tr("Favorite"), tint = FavoriteColor,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp)
                    .clip(Shape.chip).background(Color.Black.copy(alpha = 0.45f)).padding(3.dp),
            )
        }
    }
}

/** The row's last card: the whole library. */
@Composable
private fun LibraryCard(vm: AppViewModel, width: Dp, height: Dp, size: () -> Float, requester: FocusRequester, enabled: Boolean, onFocus: () -> Unit) {
    ShelfFocusBox(width, height, size, requester, enabled, onFocus, onClick = { vm.open(Screen.Library) }, last = true, menuOpen = { vm.homeMenu }) {
        Column(
            Modifier.fillMaxSize().background(Palette.SurfaceHi).padding(horizontal = 4.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.Apps, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(10.dp))
            Text(tr("Library"), style = Type.title, color = Palette.Text, maxLines = 1)
            Text(gameCount(vm.totalGames), style = Type.label, color = Palette.Dim, maxLines = 1)
        }
    }
}

/** Start on the shelf: a panel from the left with the places to go. */
@Composable
fun ShelfMenu(vm: AppViewModel) {
    BackHandler(enabled = vm.homeMenu) { vm.dismissMenu() }
    // Opened together with the quick settings: they close with it.
    LaunchedEffect(vm.homeMenu) { if (!vm.homeMenu && vm.bothOpen) { vm.homePanel = false; vm.bothOpen = false } }
    AnimatedVisibility(vm.homeMenu, enter = fadeIn(Motion.enter()), exit = fadeOut(Motion.exit())) {
        Box(Modifier.fillMaxSize().background(Glass.dim(0.55f)).clickable { vm.dismissMenu() })
    }
    AnimatedVisibility(
        vm.homeMenu,
        enter = slideInHorizontally(Motion.settle()) { -it / 2 } + fadeIn(Motion.enter()),
        exit = slideOutHorizontally(Motion.exit()) { -it / 2 } + fadeOut(Motion.exit()),
    ) {
        val first = remember { FocusRequester() }
        val last = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        // Asking for focus stops once the menu has it, so it never pulls focus back from a press that moved it.
        var menuHasFocus by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            requestFocusWhenReady(first) { menuHasFocus }
            // A press that arrived while the menu was still coming in.
            val pending = vm.menuPending
            vm.menuPending = 0
            repeat(kotlin.math.abs(pending)) { focusManager.moveFocus(if (pending > 0) FocusDirection.Down else FocusDirection.Up) }
        }
        DisposableEffect(first) {
            vm.menuFirst = first
            onDispose { if (vm.menuFirst === first) vm.menuFirst = null }
        }
        // Focus stays in the menu: the shelf's cards keep being focusable behind it (taking that
        // away made focus pass over them, swapping and scrolling the rows), so left and right go nowhere.
        val stay = Modifier.focusProperties { left = FocusRequester.Cancel; right = FocusRequester.Cancel }
        fun go(s: Screen) {
            vm.homeMenu = false
            vm.open(s)
        }
        val tiles = vm.player.menuTiles
        val power = rememberHoldPress(2) { app.deckard.data.RetroidService.turnOff() }
        val powerNote = when {
            power.done -> tr("Turning off…")
            power.progress > 0f -> tr("Hold · {0}", power.left)
            else -> tr("Hold A")
        }
        // Over a game, the glass blurs its picture; over Deckard, the screen itself is blurred.
        val soft = rememberSoft(vm.gameBehindMenu)
        val edge = RoundedCornerShape(topEnd = if (Glass.on) 28.dp else 0.dp, bottomEnd = if (Glass.on) 28.dp else 0.dp)
        Column(
            Modifier.fillMaxHeight().width(300.dp).clip(edge).frosted(soft)
                .background(Glass.panel(blurred = soft != null || Glass.blurs && !vm.menuIsOverGame)).glassEdge(edge).padding(start = 12.dp, end = 12.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth().onFocusChanged { menuHasFocus = it.hasFocus }
                    // Beside the quick settings: right goes there (from tiles, at the end of a row).
                    .onPreviewKeyEvent { e ->
                        if (tiles || !vm.homePanel || e.key != Key.DirectionRight) return@onPreviewKeyEvent false
                        if (e.type == KeyEventType.KeyDown) vm.panelFirst?.let { runCatching { it.requestFocus() } }
                        true
                    }
                    .verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // The chosen order, without hidden items, and without the collection that's already the shelf's row.
                val items = vm.menuOrder.filter { item ->
                    item !in vm.menuHidden &&
                        // Only Retroid's service can turn the device off.
                        (item != MenuItem.Power || app.deckard.data.RetroidService.available) &&
                        !(item == MenuItem.Favorites && vm.shelf.key == FAVORITES) &&
                        !(item == MenuItem.Recent && vm.shelf.key == RECENT)
                }
                // The game open in the player comes first: it waits there while Deckard is used.
                val running = vm.runningGame
                fun pick(item: MenuItem) {
                    when (item) {
                        MenuItem.Home -> vm.goHome()
                        MenuItem.Search -> go(Screen.Search)
                        MenuItem.Library -> go(Screen.Library)
                        MenuItem.Favorites -> go(Screen.Games(FAVORITES))
                        MenuItem.Recent -> go(Screen.Games(RECENT))
                        MenuItem.Achievements -> { vm.homeMenu = false; vm.openAchievements() }
                        MenuItem.Profile -> go(Screen.Profile)
                        MenuItem.PlayTime -> go(Screen.PlayTime)
                        MenuItem.Together -> go(Screen.Together(null))
                        MenuItem.Screenshots -> go(Screen.Screenshots)
                        MenuItem.Clubs -> go(Screen.Clubs)
                        MenuItem.Apps -> go(Screen.Apps)
                        MenuItem.Settings -> if (vm.screen == Screen.Settings) vm.homeMenu = false else go(Screen.Settings)
                        MenuItem.Power -> {}   // held, not pressed (see power)
                    }
                }
                if (tiles) TileMenu(
                    head = running?.let { MenuTile(it.title.ifBlank { tr("Current game") }, Icons.Rounded.PlayArrow, { vm.toRunningGame() }, tr("Playing now")) },
                    tiles = items.map { item ->
                        MenuTile(
                            item.label, menuIcon(item), { pick(item) },
                            note = when (item) {
                                MenuItem.Library -> gameCount(vm.totalGames)
                                MenuItem.Achievements -> vm.raUser
                                MenuItem.PlayTime -> if (vm.totalPlaySeconds > 0) playtime(vm.totalPlaySeconds) else null
                                MenuItem.Settings -> vm.newRelease?.let { tr("{0} is out", it.version) }
                                MenuItem.Power -> powerNote
                                else -> null
                            },
                            modifier = if (item == MenuItem.Power) power.modifier else Modifier,
                            progress = if (item == MenuItem.Power) power.progress else 0f,
                        )
                    },
                    columns = 2, first = first,
                    onRight = if (vm.homePanel) { { vm.panelFirst?.let { runCatching { it.requestFocus() } }; Unit } } else null,
                ) else {
                    if (running != null) OptionCard(
                        running.title.ifBlank { tr("Current game") }, { vm.toRunningGame() },
                        stay.then(if (items.isEmpty()) Modifier else Modifier.wrapFocus(up = last)),
                        subtitle = tr("Playing now · back to the game"), icon = Icons.Rounded.PlayArrow, showCheck = false, compact = true,
                        requester = first,
                    )
                    items.forEachIndexed { i, item ->
                        val subtitle = when (item) {
                            MenuItem.Library -> gameCount(vm.totalGames)
                            MenuItem.Achievements -> vm.raUser ?: tr("Sign in to RetroAchievements")
                            MenuItem.Together -> tr("Join a game hosted on this Wi-Fi")
                            MenuItem.Screenshots -> tr("The ones you took in games")
                            MenuItem.Clubs -> tr("Games played together now")
                            MenuItem.Profile -> vm.profile.shownName
                            MenuItem.PlayTime -> if (vm.totalPlaySeconds > 0) playtime(vm.totalPlaySeconds) + tr(" in all") else null
                            MenuItem.Settings -> vm.newRelease?.let { tr("Deckard {0} is out", it.version) }
                            MenuItem.Power -> if (power.done || power.progress > 0f) powerNote else tr("Hold A for 2 seconds")
                            else -> null
                        }
                        OptionCard(
                            item.label, { pick(item) },
                            stay.then(
                                when {
                                    i == items.lastIndex && (running != null || i > 0) -> Modifier.wrapFocus(down = first)
                                    i == 0 && running == null && items.size > 1 -> Modifier.wrapFocus(up = last)
                                    else -> Modifier
                                },
                            ).then(if (item == MenuItem.Power) power.modifier else Modifier),
                            trailing = if (item == MenuItem.Power && power.progress > 0f) { { HoldRing(power.progress, 22.dp) } } else null,
                            subtitle = subtitle, icon = menuIcon(item), showCheck = false, compact = true,
                            requester = when {
                                i == 0 && running == null -> first
                                i == items.lastIndex -> last
                                else -> null
                            },
                        )
                    }
                }
            }
            if (vm.homePanel) HintBar("A" to tr("Open"), "R1" to tr("Quick settings"), "B" to tr("Close"))
            else HintBar("A" to tr("Open"), "B" to tr("Close"))
        }
    }
}

/**
 * Takes [scale] of the content's size and draws it scaled from the top
 * left. The content is measured once at full size, so a changing scale only
 * moves things: no recomposition, nothing composed or loaded anew.
 */
private fun Modifier.scaledBy(scale: () -> Float): Modifier = this.layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = Constraints.Infinity, maxHeight = Constraints.Infinity))
    val k = scale()
    layout((p.width * k).roundToInt(), (p.height * k).roundToInt()) {
        p.placeWithLayer(0, 0) {
            scaleX = k; scaleY = k
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** [file]'s width / height once trimmed (see CoverTrim); 0 until it's known (or without a file). */
@Composable
private fun coverRatio(file: File?): Float = file?.let { rememberCoverTrim(it)?.ratio } ?: 0f
