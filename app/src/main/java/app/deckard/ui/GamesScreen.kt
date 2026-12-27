package app.deckard.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.ContentScale
import app.deckard.tr
import coil3.compose.AsyncImage
import app.deckard.data.RaWant
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.MediaSource
import java.time.Duration
import java.time.Instant

/**
 * A system's games: the list on the left, the focused game's cover on the
 * right (when artwork is on). A plays, Select picks the emulator.
 */
@Composable
fun GamesScreen(vm: AppViewModel, s: Screen.Games) {
    val list = vm.listFor(s.systemId)
    val sg = list?.system
    // In Favorites, X only clears the star: the row stays until the list is left, so a
    // mistaken press can be undone and focus never jumps.
    val opened = remember(s.systemId) { list?.games.orEmpty() }
    val games = if (s.systemId == FAVORITES) opened else list?.games.orEmpty()
    // Want to Play also lists the games that aren't in the library: shown, but they can't start.
    val want = s.systemId == WANT
    val missing = if (want) vm.wantMissing else emptyList()
    var focusedMissing by remember(s.systemId) { mutableStateOf<RaWant?>(null) }
    val option = if (sg == null) null else remember(s.systemId, vm.emulatorTick, vm.resumeTick) { vm.launchOption(s.systemId) }
    val showArt = vm.mediaSource != MediaSource.None
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (sg != null) Icon(systemIcon(sg.system), contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(36.dp))
            Column(Modifier.weight(1f)) {
                Text(list?.title ?: tr("Games"), style = Type.headline, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (want) tr("{0} of {1} in your library · from RetroAchievements", games.size, games.size + missing.size) else gameCount(games.size),
                    style = Type.label, color = Palette.Dim,
                )
            }
            // A system's emulator; a tap changes it (Start opens the game menu, which can too).
            if (sg != null) Row(
                Modifier.clip(Shape.chip).background(Palette.Surface)
                    .clickable { vm.open(Screen.Emulator(s.systemId)) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(16.dp))
                Text(option?.label ?: tr("No emulator"), style = Type.label, color = if (option == null) Palette.Error else Palette.Text, maxLines = 1)
            }
        }
        AnimatedVisibility(vm.launchError != null) {
            Text(
                vm.launchError.orEmpty(), style = Type.body, color = Palette.Error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
        if (games.isEmpty() && missing.isEmpty()) {
            vm.focusedGame = null
            Column(Modifier.weight(1f)) {
                EmptyView(
                    when {
                        s.systemId == FAVORITES -> tr("No favorites yet.\nPress X on any game to add it here.")
                        want && vm.raUser == null -> tr("Sign in to RetroAchievements in Settings to see your Want to Play list.")
                        want -> tr("Your Want to Play list is empty.\nAdd a game from its options: Start on the game.")
                        list?.collectionId != null -> tr("This collection is empty.\nPress Select on any game to add it.")
                        else -> tr("No games here.")
                    },
                )
            }
        } else {
            val start = (vm.gameIndex[s.systemId] ?: 0).coerceIn(0, maxOf(0, games.lastIndex))
            var focusedIndex by remember(s.systemId) { mutableIntStateOf(start) }
            val focus = remember(s.systemId) { FocusRequester() }
            val state = rememberLazyListState(initialFirstVisibleItemIndex = (start - 2).coerceAtLeast(0))
            LaunchedEffect(s.systemId) { requestFocusWhenReady(focus) }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val panel = maxWidth * 0.36f
                Row(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = state,
                        contentPadding = PaddingValues(start = 20.dp, end = if (showArt) 8.dp else 20.dp, top = 8.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        itemsIndexed(games, key = { _, g -> g.path }) { i, g ->
                            val system = sg?.system ?: vm.systemOf(g)
                            val favorite = vm.isFavorite(g.path)
                            val record = vm.played[g.path]
                            FocusCard(
                                onClick = { vm.play(g) },
                                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
                                    .then(if (i == start) Modifier.focusRequester(focus) else Modifier),
                                lift = 1.015f,
                                padding = PaddingValues(horizontal = if (showArt) 10.dp else 16.dp, vertical = if (showArt) 8.dp else 12.dp),
                                onFocus = { vm.gameIndex[s.systemId] = i; focusedIndex = i; vm.focusedGame = g; focusedMissing = null },
                            ) { focused ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    if (showArt) Cover(vm.coverFor(g), system, Modifier.size(44.dp), radius = 8.dp)
                                    Column(Modifier.weight(1f)) {
                                        Text(g.title, style = Type.title, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        // In a collection, the system comes first.
                                        val sub = listOfNotNull(system?.short?.takeIf { sg == null }, g.tags.ifEmpty { null }).joinToString(" · ")
                                        if (sub.isNotEmpty()) Text(sub, style = Type.label, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (favorite) Icon(Icons.Rounded.Star, contentDescription = tr("Favorite"), tint = FavoriteColor, modifier = Modifier.size(18.dp))
                                    if (record != null && !showArt) Tag(playedAgo(record.last), Palette.Dim)
                                    if (focused) Icon(Icons.Rounded.PlayArrow, contentDescription = tr("Play"), tint = Palette.Accent, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                        if (missing.isNotEmpty()) {
                            item(key = "missing") {
                                Text(
                                    tr("NOT IN YOUR LIBRARY · {0}", missing.size), style = Type.label, color = Palette.Accent,
                                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(start = 6.dp, top = 10.dp),
                                )
                            }
                            itemsIndexed(missing, key = { _, w -> "ra:${w.id}" }) { i, w ->
                                FocusCard(
                                    onClick = {},
                                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
                                        .then(if (games.isEmpty() && i == 0) Modifier.focusRequester(focus) else Modifier),
                                    lift = 1.015f,
                                    padding = PaddingValues(horizontal = if (showArt) 10.dp else 16.dp, vertical = if (showArt) 8.dp else 12.dp),
                                    onFocus = { focusedMissing = w; vm.focusedGame = null },
                                ) { _ ->
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        if (showArt) RaIcon(w.iconUrl, Modifier.size(44.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(w.title, style = Type.title, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(wantLine(w), style = Type.label, color = Palette.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (showArt && focusedMissing != null) {
                        val w = focusedMissing!!
                        Column(
                            Modifier.width(panel).fillMaxHeight().padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        ) {
                            RaIcon(w.iconUrl, Modifier.fillMaxWidth(0.7f).aspectRatio(1f), radius = 14.dp)
                            Text(w.title, style = Type.title, color = Palette.Text, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                tr("Not in your library: add its ROM to play it here."),
                                style = Type.label, color = Palette.Dim, textAlign = TextAlign.Center, maxLines = 3,
                            )
                        }
                    } else if (showArt) {
                        val game = games.getOrNull(focusedIndex)
                        AnimatedContent(
                            targetState = game,
                            transitionSpec = { (fadeIn(Motion.settle()) + scaleIn(Motion.bouncy(), initialScale = 0.92f)) togetherWith fadeOut(Motion.settle()) },
                            contentKey = { it?.path },
                            modifier = Modifier.width(panel).fillMaxHeight().padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                            label = "gameCover",
                        ) { g ->
                            if (g != null) {
                                // Cover and name as one group, centered; a tall cover shrinks to fit.
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                                ) {
                                    val file = vm.coverFor(g)
                                    val system = sg?.system ?: vm.systemOf(g)
                                    Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) {
                                        Cover(
                                            file, system,
                                            // Free to be narrower: a tall cover shrinks to the height there is.
                            if (file != null) Modifier else Modifier.fillMaxWidth().aspectRatio(0.8f),
                                            radius = 14.dp, ownShape = true,
                                        )
                                    }
                                    Text(
                                        g.title, style = Type.title, color = Palette.Text, textAlign = TextAlign.Center,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                    val record = vm.played[g.path]
                                    val line = listOfNotNull(
                                        system?.name?.takeIf { sg == null },
                                        g.tags.takeIf { it.isNotEmpty() },
                                        record?.let { playedLine(it) },
                                    ).joinToString(" · ")
                                    if (line.isNotEmpty()) Text(line, style = Type.label, color = Palette.Dim, textAlign = TextAlign.Center, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (focusedMissing != null) HintBar("DPad" to tr("Move"), "B" to tr("Back"))
        else HintBar("A" to tr("Play"), "Y" to tr("Details"), "X" to tr("Favorite"), "Start" to tr("Options"), "B" to tr("Back"))
    }
}

/** "Game Boy Advance · 42 achievements · 400 points" */
private fun wantLine(w: RaWant): String = listOfNotNull(
    w.console.ifEmpty { null },
    w.achievements.takeIf { it > 0 }?.let { tr("{0} achievements", it) },
    w.points.takeIf { it > 0 }?.let { tr("{0} points", it) },
).joinToString(" · ")

/** A RetroAchievements game icon, or a plain tile while there's none. */
@Composable
private fun RaIcon(url: String?, modifier: Modifier, radius: Dp = 8.dp) {
    val shape = RoundedCornerShape(radius)
    if (url == null) Box(modifier.clip(shape).background(Palette.Track))
    else AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.clip(shape).background(Palette.Track))
}

/** "1 game", "12 games". */
fun gameCount(n: Int) = if (n == 1) tr("1 game") else tr("{0} games", n)

/** Gold for favorite stars, the same in every accent. */
val FavoriteColor = androidx.compose.ui.graphics.Color(0xFFF2B53A)

/** "Played today", "Played 3d ago", … */
/** "Played today · 3h 12m" (or how many times, before any time was counted). */
fun playedLine(r: PlayRecord): String = playedAgo(r.last) + when {
    r.seconds >= 60 -> " · " + playtime(r.seconds)
    r.count > 1 -> tr(" · {0} times", r.count)
    else -> ""
}

fun playedAgo(millis: Long): String {
    val d = Duration.between(Instant.ofEpochMilli(millis), Instant.now())
    return when {
        d.toHours() < 24 -> tr("Played today")
        d.toDays() < 2 -> tr("Played yesterday")
        d.toDays() < 30 -> tr("Played {0}d ago", d.toDays())
        else -> tr("Played {0}mo ago", d.toDays() / 30)
    }
}
