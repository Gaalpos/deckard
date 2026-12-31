package app.deckard.ui

import android.annotation.SuppressLint
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.deckard.data.Achievement
import app.deckard.data.GameExtras
import app.deckard.data.RaGame
import app.deckard.data.RaWeb
import app.deckard.data.RelatedGame
import app.deckard.data.WebBridge
import app.deckard.Lang
import app.deckard.tr
import coil3.compose.AsyncImage
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * A game's details (Y): the cover, Play and Favorite on top, then tabs
 * switched with L1/R1, like Wasabi's game page: Achievements, Info, Series,
 * Similar, Compare and Leaderboards. Without RetroAchievements (signed out,
 * unknown file) only Achievements (which explains why) and Info show.
 */
@Composable
fun DetailsScreen(vm: AppViewModel, s: Screen.Details) {
    val game = vm.gameByPath(s.path)
    if (game == null) {
        LaunchedEffect(Unit) { if (vm.screen == s) vm.back() }
        return
    }
    val st = vm.detailsState(s.path)
    val play = remember { FocusRequester() }
    val content = remember { FocusRequester() }
    var contentFocused by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(s.path) { requestFocusWhenReady(play); opened = true }
    // After a tab switch, focus goes into the tab's list, also when it only shows up once
    // loaded; with nothing to focus there, it waits on Play.
    var switched by remember { mutableStateOf(false) }
    LaunchedEffect(st.tab) { if (opened) switched = true }
    val tabLoad: Any? = when (st.tab) {
        DetailTab.Achievements, DetailTab.Info -> st.ra
        DetailTab.Series, DetailTab.Similar -> st.extras to st.needsCheck
        DetailTab.Compare -> st.compare
        DetailTab.Leaderboards -> st.leaderboards
    }
    LaunchedEffect(st.tab, tabLoad, switched) {
        if (!switched) return@LaunchedEffect
        requestFocusWhenReady(content) { contentFocused }
        if (!contentFocused) requestFocusWhenReady(play)
    }
    // RA data that arrives while a tab that needs more is open (Info: time to beat).
    val ok = st.ra is RaStatus.Ok
    LaunchedEffect(ok) { if (ok && st.tab != DetailTab.Achievements) vm.selectTab(st, st.tab) }

    val tabs = vm.tabsFor(st)
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        DetailsHeader(vm, st, game, play)
        TabStrip(tabs, st.tab, { it.label }) { vm.selectTab(st, it) }
        AnimatedContent(
            targetState = st.tab,
            transitionSpec = {
                val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                (slideInHorizontally(Motion.settle()) { it / 6 * dir } + fadeIn(Motion.settle())) togetherWith fadeOut(Motion.settle())
            },
            label = "detailTabs",
            modifier = Modifier.weight(1f).fillMaxWidth().onFocusChanged { contentFocused = it.hasFocus },
        ) { t ->
            when (t) {
                DetailTab.Achievements -> AchievementsTab(vm, st, content)
                DetailTab.Info -> InfoTab(vm, st, game, content)
                DetailTab.Series -> SeriesTab(vm, st, content)
                DetailTab.Similar -> SimilarTab(vm, st, content)
                DetailTab.Compare -> CompareTab(vm, st, content)
                DetailTab.Leaderboards -> LeaderboardsTab(vm, st, content)
            }
        }
        val favorite = vm.isFavorite(game.path)
        val x = "X" to if (favorite) tr("Unfavorite") else tr("Favorite")
        when {
            st.tab == DetailTab.Achievements && ok -> HintBar("A" to tr("Open"), x, "Y" to tr("Filter"), "L1/R1" to tr("Tabs"), "B" to tr("Back"))
            tabs.size > 1 -> HintBar("A" to tr("Select"), x, "Start" to tr("Options"), "L1/R1" to tr("Tabs"), "B" to tr("Back"))
            else -> HintBar("A" to tr("Select"), x, "Start" to tr("Options"), "B" to tr("Back"))
        }
    }
}

/** Cover, title, system, Play and Favorite, then your progress when RA knows the game. */
@Composable
private fun DetailsHeader(vm: AppViewModel, st: DetailsState, game: app.deckard.data.Game, play: FocusRequester) {
    val system = vm.systemOf(game)
    val ra = (st.ra as? RaStatus.Ok)?.game
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val cover = vm.coverFor(game)
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            when {
                cover != null -> Cover(cover, system, Modifier.fillMaxSize(), radius = 10.dp)
                ra?.iconUrl != null -> Thumb(ra.iconUrl, 72.dp)
                else -> Cover(null, system, Modifier.fillMaxSize(), radius = 12.dp)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(game.title, style = Type.title, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    listOfNotNull(system?.name, game.tags.ifEmpty { null }).joinToString(" · "),
                    style = Type.label, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                ra?.award?.let { awardLabel(it) }?.let { Tag(it, Palette.Accent) }
                if (ra != null && st.match?.how == "name") Tag(tr("Other version"), Palette.Dim)
            }
            if (ra != null && ra.total > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WavyProgress(ra.fraction, Modifier.weight(1f), color = if (ra.isHardcore || ra.shown == 0) Palette.Accent else Palette.Soft)
                    Text(
                        "${ra.shown}/${ra.total} · ${num(ra.pointsEarned)}/${num(ra.points)} pts",
                        style = Type.label, color = Palette.Dim, maxLines = 1,
                    )
                }
            }
        }
        PillButton(tr("Play"), { vm.play(game) }, icon = Icons.Rounded.PlayArrow, primary = true, requester = play)
        val favorite = vm.isFavorite(game.path)
        PillButton(
            "", { vm.toggleFavorite(game.path) },
            icon = if (favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            iconTint = if (favorite) FavoriteColor else null,
        )
    }
    vm.launchError?.let {
        Text(it, style = Type.label, color = Palette.Error, modifier = Modifier.padding(horizontal = 20.dp))
    }
}

fun awardLabel(kind: String): String? = when (kind) {
    "mastered" -> tr("Mastered")
    "completed" -> tr("Completed")
    "beaten-hardcore" -> tr("Beaten")
    "beaten-softcore" -> tr("Beaten (softcore)")
    else -> null
}

/** L1 · tabs · R1. The tabs aren't focus stops: the shoulder buttons (or a tap) switch them. */
@Composable
internal fun <T : Any> TabStrip(tabs: List<T>, current: T, label: (T) -> String, onPick: (T) -> Unit) {
    val scroll = rememberScrollState()
    val bounds = remember { mutableStateMapOf<T, Pair<Int, Int>>() }
    var viewport by remember { mutableIntStateOf(0) }
    val margin = with(LocalDensity.current) { 24.dp.roundToPx() }
    // Keep the selected tab, and its neighbors when they fit, in view.
    LaunchedEffect(current, viewport, bounds.size) {
        val sel = bounds[current] ?: return@LaunchedEffect
        if (viewport <= 0) return@LaunchedEffect
        val i = tabs.indexOf(current)
        val left = (tabs.getOrNull(i - 1)?.let { bounds[it]?.first } ?: sel.first) - margin
        val right = (tabs.getOrNull(i + 1)?.let { bounds[it]?.second } ?: sel.second) + margin
        val (from, to) = if (right - left <= viewport) left to right else (sel.first - margin) to (sel.second + margin)
        var target = scroll.value
        if (from < target) target = from
        if (to > target + viewport) target = to - viewport
        target = target.coerceIn(0, scroll.maxValue)
        if (target != scroll.value) scroll.animateScrollTo(target)
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tabs.size > 1) ButtonBadge("L1")
        Row(
            Modifier.weight(1f).padding(horizontal = 8.dp).onSizeChanged { viewport = it.width }.horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tabs.forEach { t ->
                val on = t == current
                Text(
                    label(t),
                    color = if (on) Palette.OnAccent else Palette.Dim,
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier
                        .onPlaced { c -> val x = c.positionInParent().x.toInt(); bounds[t] = x to x + c.size.width }
                        .clip(Shape.chip)
                        .background(if (on) Palette.Accent else Palette.Surface)
                        .focusProperties { canFocus = false }
                        .clickable { onPick(t) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
        if (tabs.size > 1) ButtonBadge("R1")
    }
}

// ---- tabs ----

/** A tab's scrolling list, as wide as reads well. */
@Composable
private fun TabList(content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 820.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** A focusable row for a tab's list; [first] marks where focus lands when the tab opens. */
@Composable
private fun ListRow(
    first: FocusRequester?,
    onClick: () -> Unit = {},
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    FocusCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().then(if (first != null) Modifier.focusRequester(first) else Modifier),
        lift = 1.012f,
        padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun Loading(text: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        ExpressiveLoading(44.dp)
        Spacer(Modifier.height(12.dp))
        Text(text, style = Type.body, color = Palette.Dim, textAlign = TextAlign.Center)
    }
}

/** A message with one action under it (sign in, try again). */
@Composable
private fun Notice(title: String, body: String, action: String?, icon: androidx.compose.ui.graphics.vector.ImageVector, first: FocusRequester, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(title, style = Type.title, color = Palette.Text, textAlign = TextAlign.Center)
        Text(body, style = Type.body, color = Palette.Dim, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp))
        if (action != null) {
            Spacer(Modifier.height(4.dp))
            PillButton(action, onAction, icon = icon, requester = first)
        }
    }
}

@Composable
private fun AchievementsTab(vm: AppViewModel, st: DetailsState, first: FocusRequester) {
    when (val r = st.ra) {
        RaStatus.Loading -> Loading(tr("Looking this game up on RetroAchievements…"))
        RaStatus.SignedOut -> Notice(
            tr("Achievements"), tr("Sign in to RetroAchievements to see this game's achievements and your progress."),
            tr("Sign in"), Icons.AutoMirrored.Rounded.Login, first,
        ) { vm.open(Screen.RaSignIn) }
        RaStatus.NoSupport -> Notice(
            tr("No achievements"), tr("RetroAchievements doesn't cover {0}.", vm.gameByPath(st.path)?.let { vm.systemOf(it)?.name } ?: tr("this system")),
            null, Icons.Rounded.Refresh, first,
        ) {}
        RaStatus.NoMatch -> Notice(
            tr("Not on RetroAchievements"),
            tr("Neither this file nor its title is in RetroAchievements' list. Hacks, translations and homebrew often aren't."),
            tr("Look again"), Icons.Rounded.Refresh, first,
        ) { vm.rematch(st) }
        is RaStatus.Err -> Notice(tr("Couldn't load achievements"), r.message, tr("Try again"), Icons.Rounded.Refresh, first) { vm.retryRa(st) }
        is RaStatus.Ok -> {
            val g = r.game
            if (g.achievements.isEmpty()) {
                EmptyView(tr("This game has no achievements yet."))
                return
            }
            val list = vm.shownAchievements(st)
            TabList {
                item("controls") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallPill(tr("Show: {0}", st.filter.label), Icons.Rounded.FilterList, first) { vm.cycleFilter(st) }
                        SmallPill(if (st.byDate) tr("Sort: Date unlocked") else tr("Sort: Default"), Icons.AutoMirrored.Rounded.Sort, null) { vm.toggleSort(st) }
                        Spacer(Modifier.weight(1f))
                        Text(tr("{0} shown", num(list.size)), style = Type.label, color = Palette.Dim)
                    }
                }
                if (list.isEmpty()) item("empty") {
                    Text(
                        when (st.filter) {
                            AchFilter.Locked -> tr("All unlocked. Nice!")
                            AchFilter.Missable -> tr("No missable achievements in this game.")
                            else -> tr("Nothing unlocked yet.")
                        },
                        style = Type.body, color = Palette.Dim, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center,
                    )
                }
                items(list, key = { it.id }) { a ->
                    AchievementRow(a, g.players) { vm.open(Screen.AchievementPage(st.path, a.id)) }
                }
            }
        }
    }
}

/** A small focusable pill for list controls. */
@Composable
private fun SmallPill(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, requester: FocusRequester?, onClick: () -> Unit) {
    PillButton(text, onClick, icon = icon, requester = requester)
}

@Composable
private fun AchievementRow(a: Achievement, players: Int, onClick: () -> Unit) {
    val dim = if (a.unlocked) 1f else 0.75f
    ListRow(null, onClick) {
        Thumb(a.badgeUrl, 48.dp, alpha = if (a.unlocked) 1f else 0.85f)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    a.title, color = Palette.Text.copy(alpha = dim), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (a.hardcore) Box(Modifier.padding(start = 6.dp)) { Tag("HC", Palette.Accent) }
                Text(
                    "${a.points}",
                    color = when {
                        a.hardcore -> Palette.Accent
                        a.unlocked -> Palette.Soft
                        else -> Palette.Dim
                    },
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp),
                )
                if (a.trueRatio > 0) Text(" (${num(a.trueRatio)})", color = Palette.Faint, fontSize = 11.sp)
            }
            Text(a.description, color = Palette.Dim.copy(alpha = dim), fontSize = 13.sp, lineHeight = 17.sp)
            if (players > 0) {
                Spacer(Modifier.height(5.dp))
                UnlockRateBar(a.numAwarded.toFloat() / players, a.numAwardedHc.toFloat() / players)
                Text(pct(a.numAwarded, players) + tr(" unlocked · ") + pct(a.numAwardedHc, players) + tr(" hardcore"), color = Palette.Faint, fontSize = 10.sp)
            }
            val details = buildList {
                if (a.unlocked) add(tr("Unlocked {0}", ago(a.unlockedAt)) + if (a.hardcore) "" else " (softcore)")
                when (a.type) {
                    "missable" -> add(tr("Missable"))
                    "progression" -> add(tr("Progression"))
                    "win_condition" -> add(tr("Win condition"))
                }
                a.author?.let { add(tr("by {0}", it)) }
            }
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "), color = if (a.hardcore) Palette.Accent else Palette.Faint,
                    fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** All unlocks (silver) with the hardcore share on top (accent), like the website's bar. */
@Composable
private fun UnlockRateBar(all: Float, hardcore: Float) {
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(all.coerceIn(0f, 1f)).background(Palette.Soft.copy(alpha = 0.55f)))
        Box(Modifier.fillMaxHeight().fillMaxWidth(hardcore.coerceIn(0f, 1f)).background(Palette.Accent))
    }
}

/** This file (always), then what RetroAchievements knows about the game. */
@Composable
private fun InfoTab(vm: AppViewModel, st: DetailsState, game: app.deckard.data.Game, first: FocusRequester) {
    val ra = (st.ra as? RaStatus.Ok)?.game
    val extras = (st.extras as? Load.Ok)?.data
    val local = buildList {
        add(tr("File") to game.file.name)
        add(tr("Folder") to (game.file.parentFile?.path ?: ""))
        if (game.size > 0) add(tr("Size") to size(game.size))
        vm.systemOf(game)?.let { add(tr("System") to it.name) }
        add(tr("Emulator") to (vm.launchOption(game.systemId)?.label ?: tr("None installed")))
        vm.played[game.path]?.let {
            add(tr("Played") to playedAgo(it.last) + if (it.count > 1) tr(" · {0} times from Deckard", it.count) else tr(" from Deckard"))
            if (it.seconds > 0) add(tr("Time played") to playtime(it.seconds) + tr(" from Deckard"))
            vm.plays.of(game.path).takeIf { l -> l.isNotEmpty() }?.let { l ->
                add(tr("Sessions") to tr("{0} · about {1} each", l.size, playtime(l.sumOf { s -> s.seconds } / l.size)))
                add(tr("Last session") to sessionWhen(l.first()) + " · " + playtime(l.first().seconds))
            }
        }
        st.match?.takeIf { ra != null }?.let {
            add("RetroAchievements" to if (it.how == "hash") tr("This exact file is supported: achievements unlock with it.") else
                tr("Matched by title. This version isn't in RetroAchievements' list, so achievements may not unlock."))
        }
    }
    val facts = if (ra != null) gameFacts(ra, extras) else emptyList()
    TabList {
        if (ra != null && ra.images.isNotEmpty()) item("media") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ra.images.forEach { (url, label) ->
                    AsyncImage(
                        model = url, contentDescription = label, contentScale = ContentScale.Fit,
                        modifier = Modifier.height(110.dp).width(if (label == tr("Box art")) 90.dp else 146.dp).clip(RoundedCornerShape(10.dp)).background(Palette.Surface),
                    )
                }
            }
        }
        if (ra != null && ra.total > 0) item("chips") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tag(tr("{0} achievements", num(ra.total)), Palette.Text)
                Tag(tr("{0} pts", num(ra.points)), Palette.Accent)
                if (ra.retroPoints > 0) Tag("${num(ra.retroPoints)} RetroPoints", Palette.Soft)
                if (ra.missableCount > 0) Tag(tr("{0} missable", ra.missableCount), Palette.Error)
            }
        }
        item("h:file") { Heading(tr("This file")) }
        itemsIndexed(local, key = { i, _ -> "l$i" }) { i, (label, value) -> Fact(label, value, if (i == 0) first else null) }
        if (ra != null && st.needsCheck) item("check") {
            ListRow(null, onClick = { vm.openCheck(st) }) {
                Text(
                    tr("Time to beat needs a one-time browser check on retroachievements.org. A to open the page."),
                    style = Type.body, color = Palette.Dim, modifier = Modifier.weight(1f),
                )
            }
        }
        if (facts.isNotEmpty()) {
            item("h:ra") { Heading("RetroAchievements") }
            itemsIndexed(facts, key = { i, _ -> "f$i" }) { _, (label, value) -> Fact(label, value, null) }
        }
    }
}

@Composable
private fun Heading(title: String, sub: String? = null) {
    Column(Modifier.padding(start = 4.dp, top = 8.dp)) {
        Text(title.uppercase(), style = Type.label, color = Palette.Accent)
        if (sub != null) Text(sub, style = Type.label, color = Palette.Dim)
    }
}

@Composable
private fun Fact(label: String, value: String, first: FocusRequester?) {
    ListRow(first) {
        Text(label, style = Type.label, color = Palette.Dim, modifier = Modifier.width(120.dp))
        Text(value, style = Type.body, color = Palette.Text, modifier = Modifier.weight(1f))
    }
}

/** The game's series (oldest first), then the other hubs it's in. */
@Composable
private fun SeriesTab(vm: AppViewModel, st: DetailsState, first: FocusRequester) {
    val current = (st.ra as? RaStatus.Ok)?.game?.id
    when (val e = st.extras) {
        null, Load.Loading -> Loading(tr("Reading the game's page on retroachievements.org…"))
        is Load.Err -> if (st.needsCheck) CheckNotice(vm, st, first) else
            Notice(tr("Couldn't load the series"), e.message, tr("Try again"), Icons.Rounded.Refresh, first) { vm.selectTab(st, DetailTab.Series) }
        is Load.Ok -> {
            val series = e.data.series
            val games = e.data.seriesGames.orEmpty()
            val hubs = e.data.hubs.filter { it.id != series?.id }
            if (series == null && hubs.isEmpty()) {
                EmptyView(tr("RetroAchievements doesn't list a series for this game."))
                return
            }
            TabList {
                if (series != null) {
                    item("h:series") { Heading(hubName(series.title), tr("{0} games in the series", num(series.games))) }
                    if (e.data.seriesGames == null) item("err") {
                        Text(tr("Couldn't load the series' games (error {0}).", e.data.seriesStatus ?: tr("unknown")), style = Type.label, color = Palette.Error)
                    }
                    itemsIndexed(games, key = { _, r -> "s${r.id}" }) { i, r -> RelatedRow(vm, r, r.id == current, if (i == 0) first else null) }
                }
                if (hubs.isNotEmpty()) {
                    item("h:hubs") { Heading(tr("Also in"), tr("Other RetroAchievements hubs with this game")) }
                    itemsIndexed(hubs, key = { _, h -> "h${h.id}" }) { i, h ->
                        ListRow(if (games.isEmpty() && i == 0) first else null) {
                            Text(hubName(h.title), style = Type.body, color = Palette.Text, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            hubKind(h.title)?.let { Tag(it, Palette.Soft) }
                            if (h.games > 0) Text(gameCount(h.games), style = Type.label, color = Palette.Dim)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimilarTab(vm: AppViewModel, st: DetailsState, first: FocusRequester) {
    when (val e = st.extras) {
        null, Load.Loading -> Loading(tr("Reading the game's page on retroachievements.org…"))
        is Load.Err -> if (st.needsCheck) CheckNotice(vm, st, first) else
            Notice(tr("Couldn't load similar games"), e.message, tr("Try again"), Icons.Rounded.Refresh, first) { vm.selectTab(st, DetailTab.Similar) }
        is Load.Ok -> if (e.data.similar.isEmpty()) {
            EmptyView(tr("RetroAchievements doesn't list similar games for this one yet."))
        } else TabList {
            itemsIndexed(e.data.similar, key = { _, r -> r.id }) { i, r -> RelatedRow(vm, r, false, if (i == 0) first else null) }
        }
    }
}

/** retroachievements.org wants its browser check passed once, on screen. */
@Composable
private fun CheckNotice(vm: AppViewModel, st: DetailsState, first: FocusRequester) {
    Notice(
        tr("One quick check first"),
        tr("retroachievements.org asks for a browser check before showing series, similar games and time to beat. Open the page and pass it once; Deckard remembers it."),
        tr("Open the page"), Icons.Rounded.Language, first,
    ) { vm.openCheck(st) }
}

/** A game in a series or similar list. When it's in the library too, A opens its details. */
@Composable
private fun RelatedRow(vm: AppViewModel, r: RelatedGame, current: Boolean, first: FocusRequester?) {
    val local = if (current) null else vm.localGameForRa(r.id)
    ListRow(first, onClick = { local?.let { vm.openDetails(it) } }) {
        Thumb(r.iconUrl, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(r.title, style = Type.title, fontSize = 15.sp, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(r.console, r.released?.take(4)).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = Type.label, color = Palette.Dim)
            Text(
                if (r.achievements > 0) tr("{0} achievements · {1} pts", num(r.achievements), num(r.points)) else tr("No achievements yet"),
                color = Palette.Faint, fontSize = 11.sp,
            )
        }
        when {
            current -> Tag(tr("This game"), Palette.Accent)
            local != null -> Tag(tr("In your library"), Palette.Good)
        }
    }
}

/** You and the people you follow, most progress first. */
@Composable
private fun CompareTab(vm: AppViewModel, st: DetailsState, first: FocusRequester) {
    when (val c = st.compare) {
        null, Load.Loading -> Loading(tr("Checking the people you follow…"))
        is Load.Err -> Notice(tr("Couldn't compare"), c.message, tr("Try again"), Icons.Rounded.Refresh, first) { vm.selectTab(st, DetailTab.Compare) }
        is Load.Ok -> TabList {
            if (c.data.none { !it.isMe }) item("nobody") { Heading(tr("Nobody you follow has played this yet"), tr("Only you so far.")) }
            itemsIndexed(c.data, key = { _, p -> p.user }) { i, p ->
                val hc = p.earnedHc >= p.earned && p.earnedHc > 0
                ListRow(if (i == 0) first else null) {
                    Thumb(p.avatarUrl, 38.dp, shape = CircleShape)
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (p.isMe) tr("{0} (you)", p.user) else p.user,
                            color = if (p.isMe) Palette.Accent else Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WavyProgress(p.fraction, Modifier.weight(1f), color = if (hc) Palette.Accent else Palette.Soft)
                            Text("${p.shown}/${p.total}", style = Type.label, color = Palette.Dim)
                        }
                        if (p.earnedHc > 0) Text(tr("{0} in hardcore", p.earnedHc), color = Palette.Faint, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

/** Each leaderboard's leader and, where you have one, your rank. */
@Composable
private fun LeaderboardsTab(vm: AppViewModel, st: DetailsState, first: FocusRequester) {
    when (val l = st.leaderboards) {
        null, Load.Loading -> Loading(tr("Loading leaderboards…"))
        is Load.Err -> Notice(tr("Couldn't load leaderboards"), l.message, tr("Try again"), Icons.Rounded.Refresh, first) { vm.selectTab(st, DetailTab.Leaderboards) }
        is Load.Ok -> if (l.data.isEmpty()) EmptyView(tr("This game has no leaderboards.")) else TabList {
            itemsIndexed(l.data, key = { _, b -> b.id }) { i, b ->
                ListRow(if (i == 0) first else null) {
                    Column(Modifier.weight(1f)) {
                        Text(b.title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (b.description.isNotEmpty()) Text(b.description, color = Palette.Dim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        b.leader?.let { Text(tr("1st: {0} · {1}", it, b.leaderScore.orEmpty()), color = Palette.Faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (b.myRank != null) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("#${num(b.myRank)}", color = Palette.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            b.myScore?.let { Text(it, color = Palette.Dim, fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
    }
}

// ---- one achievement ----

/** An achievement: badge, description and your unlock; then how many have it, recent unlocks and comments. */
@Composable
fun AchievementScreen(vm: AppViewModel, s: Screen.AchievementPage) {
    val st = vm.detailsState(s.path)
    val g = (st.ra as? RaStatus.Ok)?.game
    val a = g?.achievements?.firstOrNull { it.id == s.id }
    if (g == null || a == null) {
        LaunchedEffect(Unit) { if (vm.screen == s) vm.back() }
        return
    }
    LaunchedEffect(s.id) { vm.achievementInfo(st, s.id) }
    val first = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val info = st.achInfo[s.id]
    LaunchedEffect(info is Load.Ok) { requestFocusWhenReady(first) { focused } }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Box(Modifier.weight(1f).fillMaxWidth().onFocusChanged { focused = it.hasFocus }, contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 820.dp).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item("top") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Thumb(a.badgeUrl, 88.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(a.title, style = Type.headline, color = Palette.Text)
                            Text(a.description, style = Type.body, color = Palette.Dim)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Tag(tr("{0} pts", a.points), Palette.Accent)
                                if (a.trueRatio > 0) Tag("${num(a.trueRatio)} RetroPoints", Palette.Soft)
                                when (a.type) {
                                    "missable" -> Tag(tr("Missable"), Palette.Error)
                                    "progression" -> Tag(tr("Progression"), Palette.Dim)
                                    "win_condition" -> Tag(tr("Win condition"), Palette.Dim)
                                }
                            }
                            Text(
                                when {
                                    a.hardcore -> tr("You unlocked it in hardcore {0}.", ago(a.unlockedAt))
                                    a.unlocked -> tr("You unlocked it in softcore {0}.", ago(a.unlockedAt))
                                    else -> tr("Not unlocked yet.")
                                },
                                style = Type.label, color = if (a.hardcore) Palette.Accent else Palette.Dim,
                            )
                        }
                    }
                }
                if (g.players > 0) item("rate") {
                    Column(Modifier.padding(top = 6.dp)) {
                        UnlockRateBar(a.numAwarded.toFloat() / g.players, a.numAwardedHc.toFloat() / g.players)
                        Text(
                            tr("{0} of {1} players ({2}) · {3} in hardcore", num(a.numAwarded), num(g.players), pct(a.numAwarded, g.players), num(a.numAwardedHc)),
                            style = Type.label, color = Palette.Dim, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                when (info) {
                    null, Load.Loading -> item("loading") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { ExpressiveLoading(40.dp) } }
                    is Load.Err -> item("err") { Text(info.message, style = Type.body, color = Palette.Error) }
                    is Load.Ok -> {
                        val d = info.data
                        if (d.recent.isNotEmpty()) {
                            item("h:recent") { Heading(tr("Recent unlocks")) }
                            itemsIndexed(d.recent.take(30), key = { i, _ -> "u$i" }) { i, u ->
                                ListRow(if (i == 0) first else null) {
                                    Thumb("$RA_USERPIC${u.user}.png", 32.dp, shape = CircleShape)
                                    Text(u.user, style = Type.body, color = Palette.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (u.hardcore) Tag("HC", Palette.Accent)
                                    Text(ago(u.date), style = Type.label, color = Palette.Dim)
                                }
                            }
                        }
                        if (d.comments.isNotEmpty()) {
                            item("h:comments") { Heading(tr("Comments")) }
                            val hasRecent = d.recent.isNotEmpty()
                            itemsIndexed(d.comments, key = { i, _ -> "c$i" }) { i, c ->
                                ListRow(if (!hasRecent && i == 0) first else null) {
                                    Thumb("$RA_USERPIC${c.user}.png", 32.dp, shape = CircleShape)
                                    Column(Modifier.weight(1f)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(c.user, style = Type.label, color = Palette.Text)
                                            Text(ago(c.date), style = Type.label, color = Palette.Faint)
                                        }
                                        Text(c.text, style = Type.body, color = Palette.Dim)
                                    }
                                }
                            }
                        }
                        if (d.recent.isEmpty() && d.comments.isEmpty()) {
                            item("none") { Text(tr("Nobody has unlocked this yet."), style = Type.body, color = Palette.Dim, modifier = Modifier.padding(8.dp)) }
                        }
                    }
                }
            }
        }
        HintBar("DPad" to tr("Scroll"), "B" to tr("Back"))
    }
}

private const val RA_USERPIC = "${app.deckard.data.RA_MEDIA}/UserPic/"

// ---- the hidden page reader ----

/**
 * A WebView, drawn under the screens so it can't be seen, that opens a
 * retroachievements.org game page and runs the view model's script on it. It exists only while a page is wanted;
 * images are not loaded.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RaPageWorker(vm: AppViewModel) {
    val job = vm.pageJob ?: return
    key(job.nonce) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadsImagesAutomatically = false
                    settings.blockNetworkImage = true
                    isFocusable = false
                    descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    addJavascriptInterface(
                        WebBridge { nonce, json -> post { if (json == RaWeb.WAIT) vm.onPageCheck(nonce) else vm.onPageData(nonce, json) } },
                        "DeckardBridge",
                    )
                    webViewClient = object : WebViewClient() {
                        // Runs on every page that finishes: Cloudflare's check page reports "wait"
                        // and reloads into the game page, where the script reports the data.
                        override fun onPageFinished(view: WebView, url: String) {
                            view.evaluateJavascript(job.script, null)
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) post { vm.onPageData(job.nonce, null) }
                        }
                    }
                    loadUrl(job.url)
                }
            },
            onRelease = { it.destroy() },
        )
    }
}

// ---- passing the site's browser check ----

/**
 * retroachievements.org's game page on screen, so the browser check can be
 * passed by hand (tap the box if it shows one). As soon as the real page
 * shows, Deckard goes back and loads what it needed; the check's cookie is
 * shared with the hidden reader.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RaCheckScreen(vm: AppViewModel, s: Screen.RaCheck) {
    var done by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 8.dp)) {
            Text(tr("Browser check"), style = Type.headline, color = Palette.Text)
            Text(
                tr("Pass retroachievements.org's check below (tap the box if there is one). Deckard goes back by itself once the page opens."),
                style = Type.body, color = Palette.Dim,
            )
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp)),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                    // Past the check: any finished retroachievements.org page that isn't the check
                    // itself or part of signing in (so a sign-in, if wanted, is never cut short).
                    val probe = """
                        (function () {
                          if (document.readyState !== 'complete') return false;
                          if (!/(^|\.)retroachievements\.org${'$'}/.test(location.hostname)) return false;
                          if (/^\/(login|register|forgot-password|reset-password|password|two-factor|email)/.test(location.pathname)) return false;
                          if (document.title.indexOf('Just a moment') >= 0) return false;
                          if (document.querySelector('#challenge-form, #challenge-running, #challenge-stage, .cf-turnstile')) return false;
                          return !!document.body && document.body.innerText.trim().length > 0;
                        })()
                    """.trimIndent()
                    fun check() {
                        if (done) return
                        evaluateJavascript(probe) { r ->
                            if (r == "true" && !done) {
                                done = true
                                android.webkit.CookieManager.getInstance().flush()
                                vm.onCheckPassed(s.path)
                            }
                        }
                    }
                    // The check can finish without a new page load, so look every second too.
                    val tick = object : Runnable {
                        override fun run() {
                            check()
                            if (!done) postDelayed(this, 1000)
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) = check()
                    }
                    loadUrl(s.url)
                    postDelayed(tick, 1000)
                }
            },
            onRelease = { it.destroy() },
        )
        HintBar("B" to tr("Back"))
    }
}

// ---- small pieces ----

/** A web image (badge, icon, avatar) in a rounded box. */
@Composable
fun Thumb(url: String?, size: Dp, alpha: Float = 1f, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(10.dp)) {
    AsyncImage(
        model = url, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).alpha(alpha).clip(shape).background(Palette.Track),
    )
}

/** Developer, publisher, genre, release, players, your playtime, time to beat and authors. */
private fun gameFacts(g: RaGame, extras: GameExtras?): List<Pair<String, String>> = buildList {
    g.developer?.let { add(tr("Developer") to it) }
    g.publisher?.let { add(tr("Publisher") to it) }
    g.genre?.let { add(tr("Genre") to it) }
    releaseText(g.released, g.releasedPrecision)?.let { add(tr("Released") to it) }
    if (g.players > 0) add(tr("Players") to num(g.players) + if (g.playersHardcore in 1 until g.players) " · ${num(g.playersHardcore)} hardcore" else "")
    if (g.playtimeSeconds > 0) add(tr("Your playtime") to playtime(g.playtimeSeconds))
    if (extras != null && (extras.timeToBeat != null || extras.timeToBeatHardcore != null)) {
        add(
            tr("Time to beat") to listOfNotNull(
                extras.timeToBeat?.let { playtime(it.toLong()) },
                extras.timeToBeatHardcore?.let { playtime(it.toLong()) + tr(" hardcore") },
            ).joinToString(" · "),
        )
    }
    val a = g.authors
    if (a.isNotEmpty()) add(tr("Made by") to if (a.size <= 3) a.joinToString(", ") else tr("{0} and {1} others", a.take(2).joinToString(", "), a.size - 2))
}

private fun releaseText(date: String?, precision: String?): String? {
    val d = runCatching { LocalDate.parse(date?.take(10)) }.getOrNull() ?: return null
    return when (precision) {
        "year" -> "${d.year}"
        "month" -> d.format(DateTimeFormatter.ofPattern("MMM yyyy", Lang.locale))
        else -> d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Lang.locale))
    }
}

fun playtime(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return when {
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m"
        else -> tr("under a minute")
    }
}

/** "[Subseries - Paper Mario]" → "Paper Mario". */
private fun hubName(title: String): String =
    if (title.startsWith("[") && " - " in title) title.substringAfter(" - ").removeSuffix("]").trim() else title

/** "[Subseries - Paper Mario]" → "Subseries". */
private fun hubKind(title: String): String? =
    if (title.startsWith("[") && " - " in title) title.removePrefix("[").substringBefore(" - ").trim() else null

fun num(n: Int): String = String.format(Lang.locale, "%,d", n)

private fun pct(part: Int, whole: Int) = if (whole <= 0) "0%" else String.format(Lang.locale, "%.1f%%", 100f * part / whole)

private fun size(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Lang.locale, "%.2f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(Lang.locale, "%.1f MB", bytes / (1L shl 20).toDouble())
    else -> "${(bytes + 1023) / 1024} KB"
}

/** RA dates ("2024-03-01 18:22:05", UTC, or ISO) → "3d ago". */
fun ago(date: String?): String {
    val t = date?.trim()?.takeIf { it.isNotEmpty() } ?: return ""
    val instant = runCatching { java.time.OffsetDateTime.parse(t).toInstant() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(t.replace(' ', 'T').take(19)).toInstant(ZoneOffset.UTC) }.getOrNull()
        ?: return t
    val d = Duration.between(instant, java.time.Instant.now())
    return when {
        d.toMinutes() < 1 -> tr("just now")
        d.toHours() < 1 -> tr("{0}m ago", d.toMinutes())
        d.toDays() < 1 -> tr("{0}h ago", d.toHours())
        d.toDays() < 30 -> tr("{0}d ago", d.toDays())
        d.toDays() < 365 -> tr("{0}mo ago", d.toDays() / 30)
        else -> tr("{0}y ago", d.toDays() / 365)
    }
}
