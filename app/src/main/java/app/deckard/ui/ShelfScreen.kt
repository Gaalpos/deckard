package app.deckard.ui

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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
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
        val target = if (startRow == 1 && secondReq.isNotEmpty()) secondReq[startCol.coerceIn(0, secondReq.size - 1)]
        else mainReq[startCol.coerceIn(0, mainReq.size - 1)]
        requestFocusWhenReady(target)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            GameInfo(vm, vm.shelfGame, if (onSecond && second != null) second.title else main.title)
            // Measured below the game's info: everything fits on one screen, so the title never
            // scrolls away, and the rows share all the height that's left (no empty band at the bottom).
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val label = if (second != null) 36.dp else 0.dp
                val rowPad = 20.dp * (if (second != null) 2 else 1)
                val empty = if (mainGames.isEmpty()) 28.dp else 0.dp
                val left = (maxHeight - label - rowPad - empty - 2.dp).coerceAtLeast(120.dp)
                val big = (if (second != null) left * 0.6f else left).coerceAtMost(320.dp)
                val small = (left - big).coerceAtMost(200.dp)
                // Both rows' cards are made at the big size once; the swap only scales them.
                val shrunk = if (big > 0.dp) small / big else 1f
                val mainScale = remember(shrunk) { { 1f + (shrunk - 1f) * grow.value } }
                val secondScale = remember(shrunk) { { shrunk + (1f - shrunk) * grow.value } }
                val cardH = big
                val cardW = big * 0.75f
                Column(Modifier.fillMaxSize()) {
                    if (mainGames.isEmpty()) {
                        Text(
                            if (main.key == RECENT) "Games you play show up here." else "Nothing in ${main.title} yet.",
                            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 28.dp, bottom = 8.dp),
                        )
                    }
                    ShelfRow(mainState) {
                        itemsIndexed(mainGames, key = { _, g -> g.path }) { i, g ->
                            GameCard(
                                vm, g, cardW, cardH, mainScale, mainReq[i], enabled = true,
                                onFocus = { if (!vm.homeMenu) { vm.shelfGame = g; vm.shelfFocus = 0 to i; onSecond = false } },
                                onClick = { vm.play(g) }, first = i == 0,
                            )
                        }
                        item(key = "library") {
                            LibraryCard(
                                vm, cardW, cardH, mainScale, mainReq[mainGames.size], enabled = true,
                                onFocus = { if (!vm.homeMenu) { vm.shelfGame = null; vm.shelfFocus = 0 to mainGames.size; onSecond = false } },
                            )
                        }
                    }
                    if (second != null) {
                        Text(
                            second.title.uppercase(), style = Type.label, color = Palette.Accent,
                            modifier = Modifier.height(label).padding(start = 28.dp, top = 14.dp),
                        )
                        ShelfRow(secondState) {
                            itemsIndexed(secondGames, key = { _, g -> g.path }) { i, g ->
                                GameCard(
                                    vm, g, cardW, cardH, secondScale, secondReq[i], enabled = true,
                                    onFocus = { if (!vm.homeMenu) { vm.shelfGame = g; vm.shelfFocus = 1 to i; onSecond = true } },
                                    onClick = { vm.play(g) }, first = i == 0, last = i == secondGames.size - 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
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
fun Backdrop(vm: AppViewModel, game: Game?) {
    val hero by produceState<File?>(null, game) { value = game?.let { vm.heroFor(it) } }
    Crossfade(hero, animationSpec = tween(450), label = "backdrop") { f ->
        if (f != null) {
            AsyncImage(
                model = f, contentDescription = null, contentScale = ContentScale.Crop,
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
private fun GameInfo(vm: AppViewModel, game: Game?, rowTitle: String) {
    Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 8.dp, bottom = 4.dp)) {
        Text(rowTitle.uppercase(), style = Type.label, color = Palette.Accent)
        Text(
            game?.title ?: "Library",
            style = Type.display, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        val detail = if (game == null) "Every collection and system · ${gameCount(vm.totalGames)}"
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
    val radius by animateDpAsState(if (focused) 22.dp else 14.dp, Motion.bouncy(Dp.VisibilityThreshold), label = "cardRadius")
    val outline by animateColorAsState(if (focused) Palette.Accent else Color.Transparent, label = "cardOutline")
    val shape = RoundedCornerShape(radius)
    Box(
        Modifier.scaledBy(size)
            .size(width, height)
            .bringIntoViewRequester(reveal)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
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
            .clip(shape)
            .background(Palette.Surface)
            .border(3.dp, outline, shape)
            .clickable(onClick = onClick),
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
        Cover(cover, vm.systemOf(game), Modifier.fillMaxSize(), radius = 0.dp, fit = true, placeholderText = 16.sp)
        if (cover == null) {
            // Without a cover the placeholder only shows the system: the title goes underneath.
            Text(
                game.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
        }
        if (vm.collections.favorites.contains(game.path)) {
            Icon(
                Icons.Rounded.Star, contentDescription = "Favorite", tint = FavoriteColor,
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
            Modifier.fillMaxSize().background(Palette.SurfaceHi).padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.Apps, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(10.dp))
            Text("Library", style = Type.title, color = Palette.Text)
            Text(gameCount(vm.totalGames), style = Type.label, color = Palette.Dim)
        }
    }
}

/** Start on the shelf: a panel from the left with the places to go. */
@Composable
fun ShelfMenu(vm: AppViewModel) {
    BackHandler(enabled = vm.homeMenu) { vm.homeMenu = false }
    AnimatedVisibility(vm.homeMenu, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { vm.homeMenu = false })
    }
    AnimatedVisibility(
        vm.homeMenu,
        enter = slideInHorizontally(Motion.settle()) { -it } + fadeIn(),
        exit = slideOutHorizontally { -it } + fadeOut(),
    ) {
        val first = remember { FocusRequester() }
        val last = remember { FocusRequester() }
        LaunchedEffect(Unit) { requestFocusWhenReady(first) }
        // Focus stays in the menu: the shelf's cards keep being focusable behind it (taking that
        // away made focus pass over them, swapping and scrolling the rows), so left and right go nowhere.
        val stay = Modifier.focusProperties { left = FocusRequester.Cancel; right = FocusRequester.Cancel }
        fun go(s: Screen) {
            vm.homeMenu = false
            vm.open(s)
        }
        Column(
            Modifier.fillMaxHeight().width(300.dp).background(Palette.Bg).padding(start = 12.dp, end = 12.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // The chosen order, without hidden items, and without the collection that's already the shelf's row.
                val items = vm.menuOrder.filter { item ->
                    item !in vm.menuHidden &&
                        !(item == MenuItem.Favorites && vm.shelf.key == FAVORITES) &&
                        !(item == MenuItem.Recent && vm.shelf.key == RECENT)
                }
                items.forEachIndexed { i, item ->
                    val subtitle = when (item) {
                        MenuItem.Library -> gameCount(vm.totalGames)
                        MenuItem.Achievements -> vm.raUser ?: "Sign in to RetroAchievements"
                        MenuItem.PlayTime -> if (vm.totalPlaySeconds > 0) playtime(vm.totalPlaySeconds) + " in all" else null
                        MenuItem.Settings -> vm.newRelease?.let { "Deckard ${it.version} is out" }
                        else -> null
                    }
                    OptionCard(
                        item.label,
                        {
                            when (item) {
                                MenuItem.Home -> vm.homeMenu = false
                                MenuItem.Search -> go(Screen.Search)
                                MenuItem.Library -> go(Screen.Library)
                                MenuItem.Favorites -> go(Screen.Games(FAVORITES))
                                MenuItem.Recent -> go(Screen.Games(RECENT))
                                MenuItem.Achievements -> { vm.homeMenu = false; vm.openAchievements() }
                                MenuItem.PlayTime -> go(Screen.PlayTime)
                                MenuItem.Settings -> go(Screen.Settings)
                            }
                        },
                        stay.then(
                            when {
                                items.size == 1 -> Modifier
                                i == 0 -> Modifier.wrapFocus(up = last)
                                i == items.lastIndex -> Modifier.wrapFocus(down = first)
                                else -> Modifier
                            },
                        ),
                        subtitle = subtitle, icon = menuIcon(item), showCheck = false, compact = true,
                        requester = when (i) { 0 -> first; items.lastIndex -> last; else -> null },
                    )
                }
            }
            HintBar("A" to "Open", "B" to "Close")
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
