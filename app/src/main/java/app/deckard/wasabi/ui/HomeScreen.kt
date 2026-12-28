package app.deckard.wasabi.ui

import androidx.compose.material.icons.rounded.Star
import androidx.compose.animation.AnimatedContent
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.tr
import app.deckard.wasabi.OfflineGames
import app.deckard.wasabi.data.GameProgress
import app.deckard.wasabi.data.Profile
import app.deckard.wasabi.data.WantGame

/** Below this width the layout is the single-column handheld/phone layout. */
val WideWidth = 600.dp

@Composable
fun HomeScreen(vm: AppViewModel) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WideWidth
        Column(Modifier.fillMaxSize()) {
            // Profile on top, tabs on their own full-width row below it,
            // so as many tabs as possible fit on every screen shape.
            ProfileBar(vm.profile)
            Tabs(vm, Modifier.fillMaxWidth().padding(horizontal = 10.dp))
            AnimatedContent(
                targetState = vm.tab,
                transitionSpec = { tabTransition(vm.tabDirection) },
                label = tr("home tabs"),
                modifier = Modifier.weight(1f).padding(top = 4.dp).swipeToSwitchTabs { vm.cycleTab(it) },
            ) { t ->
                when (t) {
                    HomeTab.Playing -> PlayingTab(vm)
                    HomeTab.ForYou -> ForYouTab(vm)
                    HomeTab.WantToPlay -> WantToPlayTab(vm)
                    HomeTab.Following -> FollowingTab(vm)
                    HomeTab.Browse -> BrowseTab(vm)
                    HomeTab.Library -> LibraryTab(vm)
                    HomeTab.Unlocks -> UnlocksTab(vm)
                    HomeTab.Offline -> OfflineTab(vm)
                    HomeTab.Profile -> ProfileTab(vm, wide)
                    HomeTab.Settings -> SettingsTab(vm)
                }
            }
            when (vm.tab) {
                HomeTab.Library -> HintBar("A" to tr("Open"), "X" to tr("Want to Play"), "Y" to tr("Sort"), "L1/R1" to tr("Tabs"), REFRESH to tr("Refresh"))
                HomeTab.Offline -> HintBar("A" to tr("Open"), "L1/R1" to tr("Tabs"), REFRESH to tr("Refresh"))
                HomeTab.Profile -> HintBar(REFRESH to tr("Refresh"), "L1/R1" to tr("Tabs"), "Start" to tr("Settings"))
                HomeTab.Settings -> HintBar("A" to tr("Change"), "Y" to tr("Move tab up"), "L1/R1" to tr("Tabs"), REFRESH to tr("Check for updates"))
                HomeTab.Browse -> if (vm.searchQuery.isNotBlank()) {
                    HintBar("A" to tr("Open"), "X" to tr("Want to Play"), "L1/R1" to tr("Tabs"), REFRESH to tr("Reload games"))
                } else {
                    HintBar("A" to tr("Open"), "Y" to tr("Favorite"), "L1/R1" to tr("Tabs"), REFRESH to tr("Refresh"))
                }
                HomeTab.Playing -> HintBar("A" to tr("Open"), "X" to tr("Want to Play"), "Y" to tr("Remove"), "L1/R1" to tr("Tabs"), REFRESH to tr("Refresh"))
                HomeTab.Following -> HintBar("A" to tr("Open"), "Y" to if (vm.followMode == FollowMode.Following) tr("Followers") else tr("Following"), "L1/R1" to tr("Tabs"), REFRESH to tr("Refresh"))
                else -> HintBar("A" to tr("Open"), "X" to tr("Want to Play"), "L1/R1" to tr("Tabs"), REFRESH to tr("Refresh"))
            }
        }
    }
}

/**
 * Tab strip: compact pills that scroll sideways, with fades and arrows when
 * more tabs are off-screen and LB/RB badges at the ends. When the tab
 * changes, it scrolls so the next tab in the direction you're moving is
 * fully visible too (both neighbors when they fit).
 */
@Composable
private fun Tabs(vm: AppViewModel, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    val tabs = vm.visibleTabs
    // Left and right edge of each pill inside the strip's content, in px.
    val bounds = remember { mutableStateMapOf<HomeTab, Pair<Int, Int>>() }
    var viewport by remember { mutableIntStateOf(0) }
    val margin = with(LocalDensity.current) { 36.dp.roundToPx() }   // edge fade plus a little air

    LaunchedEffect(vm.tab, tabs, viewport, bounds.size) {
        if (viewport <= 0) return@LaunchedEffect
        val i = tabs.indexOf(vm.tab)
        val sel = bounds[vm.tab] ?: return@LaunchedEffect
        val ahead = tabs.getOrNull(i + vm.tabDirection)?.let { bounds[it] }
        val behind = tabs.getOrNull(i - vm.tabDirection)?.let { bounds[it] }
        fun span(vararg r: Pair<Int, Int>?): Pair<Int, Int> {
            val parts = r.filterNotNull()
            return (parts.minOf { it.first } - margin) to (parts.maxOf { it.second } + margin)
        }
        // Both neighbors if they fit, else the selected tab and the one ahead, else just the selected one.
        val want = listOf(span(behind, sel, ahead), span(sel, ahead))
            .firstOrNull { it.second - it.first <= viewport } ?: span(sel)
        var target = scroll.value
        if (want.first < target) target = want.first
        if (want.second > target + viewport) target = want.second - viewport
        target = target.coerceIn(0, scroll.maxValue)
        if (target != scroll.value) scroll.animateScrollTo(target)
    }

    Row(modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        KeyCap("L1")
        Box(Modifier.weight(1f).padding(horizontal = 6.dp).onSizeChanged { viewport = it.width }) {
            Row(
                Modifier.horizontalScroll(scroll),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { t ->
                    Pill(
                        t.label,
                        onClick = { vm.selectTab(t) },
                        selected = vm.tab == t,
                        compact = true,
                        icon = if (t == HomeTab.Settings) Icons.Rounded.Settings else null,
                        modifier = Modifier.onPlaced { c ->
                            val x = c.positionInParent().x.toInt()
                            bounds[t] = x to x + c.size.width
                        },
                    )
                }
            }
            Row(Modifier.matchParentSize()) {
                if (scroll.canScrollBackward) EdgeFade(left = true)
                Spacer(Modifier.weight(1f))
                if (scroll.canScrollForward) EdgeFade(left = false)
            }
        }
        KeyCap("R1")
    }
}

/** Fades the strip's edge into the background and points at hidden tabs. */
@Composable
private fun EdgeFade(left: Boolean) {
    val colors = listOf(Palette.Bg, Palette.Bg.copy(alpha = 0.85f), Color.Transparent)
    Box(
        Modifier.width(30.dp).fillMaxHeight()
            .background(Brush.horizontalGradient(if (left) colors else colors.reversed())),
        contentAlignment = if (left) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Icon(
            if (left) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = if (left) tr("More tabs to the left") else tr("More tabs to the right"),
            tint = Palette.Accent,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun KeyCap(label: String) = ButtonBadge(label)

@Composable
private fun ProfileBar(state: Load<Profile>, modifier: Modifier = Modifier) {
    val p = (state as? Load.Ok)?.data
    Row(
        modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Thumb(p?.avatarUrl, 36.dp, shape = CircleShape)
        Column(Modifier.weight(1f)) {
            Text(
                p?.user ?: "…",
                color = Palette.Text, fontSize = Type.title(15), fontWeight = Type.titleWeight,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            p?.richPresence?.let {
                Text(it, color = Palette.Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (p != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text(tr("{0} pts", num(p.points)), color = Palette.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                if (p.softPoints > 0) {
                    Text("${num(p.softPoints)} soft", color = Palette.Soft, fontSize = 11.sp)
                }
            }
        }
    }
}

/**
 * A list that becomes a grid on wide screens: one column on the Pocket
 * Classic or a phone, two or more on 16:9 and 4:3 landscape.
 */
@Composable
fun CardGrid(state: LazyGridState, modifier: Modifier = Modifier, content: LazyGridScope.() -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp),
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        // Expressive rows breathe a little more (they also lift when focused).
        verticalArrangement = Arrangement.spacedBy(if (Design.expressive) 8.dp else 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (Design.expressive) 8.dp else 6.dp),
        content = content,
    )
}

fun LazyGridScope.fullWidthItem(key: Any, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun PlayingTab(vm: AppViewModel) {
    when (val s = vm.recent) {
        null, Load.Loading -> LoadingView()
        is Load.Err -> ErrorView(s.message, vm) { vm.refresh() }
        is Load.Ok -> {
            val games = vm.visibleRecent()
            val undo = vm.lastHidden
            if (games.isEmpty() && undo == null) {
                EmptyView(if (s.data.isEmpty()) tr("No games played yet.") else tr("All recent games are hidden. Show them again in Settings."))
            } else CardGrid(vm.listState(HomeTab.Playing)) {
                if (undo != null) {
                    fullWidthItem("undo") {
                        Row(
                            Modifier.fillMaxWidth().clip(Design.cardShape).background(Palette.Surface)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                tr("Removed {0} from Playing", undo.title),
                                color = Palette.Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Pill(tr("Undo"), onClick = { vm.undoHide() }, compact = true, focusKey = "undo", vm = vm)
                        }
                    }
                }
                items(games, key = { it.id }) { g ->
                    GameRow(
                        vm, "g:${g.id}", g.title, g.iconUrl, g, award = null,
                        sub = if (g.lastPlayed != null) "${g.console} · ${ago(g.lastPlayed)}" else g.console,
                        trailing = {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = tr("Remove from Playing"),
                                tint = Palette.Faint,
                                modifier = Modifier.size(22.dp).clip(CircleShape).clickable { vm.hideFromPlaying(g.id) },
                            )
                        },
                    ) { vm.openGame(g.id, g.title) }
                }
            }
        }
    }
}

@Composable
private fun WantToPlayTab(vm: AppViewModel) {
    when (val s = vm.wantToPlay) {
        null, Load.Loading -> LoadingView()
        is Load.Err -> ErrorView(s.message, vm) { vm.refresh() }
        is Load.Ok -> if (s.data.isEmpty()) {
            EmptyView(tr("Your Want to Play list is empty. Add games to it on retroachievements.org and they show up here."))
        } else CardGrid(vm.listState(HomeTab.WantToPlay)) {
            fullWidthItem("count") {
                Text(
                    tr("{0} games on your list", num(s.data.size)),
                    color = Palette.Dim, fontSize = 12.sp,
                    modifier = Modifier.padding(start = 2.dp, top = 2.dp, bottom = 2.dp),
                )
            }
            items(s.data, key = { it.id }) { g -> WantRow(vm, "w:${g.id}", g) }
        }
    }
}

@Composable
fun WantRow(vm: AppViewModel, key: String, g: WantGame) {
    FocusRow(key, vm, onClick = { vm.openGame(g.id, g.title) }) {
        Thumb(g.iconUrl, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(
                g.title,
                color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(listOfNotNull(g.console, beatLabel(vm, g.id)).joinToString(" · "), color = Palette.Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (g.achievements > 0) tr("{0} achievements · {1} pts", num(g.achievements), num(g.points)) else tr("No achievements yet"),
                color = if (g.achievements > 0) Palette.Accent else Palette.Faint,
                fontSize = 11.sp,
            )
        }
        WantToggle(vm, g.id)
    }
}

@Composable
private fun LibraryTab(vm: AppViewModel) {
    when (val s = vm.library) {
        null, Load.Loading -> LoadingView()
        is Load.Err -> ErrorView(s.message, vm) { vm.refresh() }
        is Load.Ok -> {
            val games = vm.sortedLibrary()
            if (games.isEmpty()) EmptyView(tr("Unlock an achievement and your games show up here.")) else CardGrid(vm.listState(HomeTab.Library)) {
                fullWidthItem("sort") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill(tr("Sort: {0}", vm.librarySort.label), onClick = { vm.option() }, icon = Icons.AutoMirrored.Rounded.List)
                        Spacer(Modifier.weight(1f))
                        val mastered = games.count { it.award == "mastered" }
                        Text(
                            tr("{0} games", num(games.size)) + if (mastered > 0) tr(" · {0} mastered", mastered) else "",
                            color = Palette.Dim, fontSize = 12.sp,
                        )
                    }
                }
                items(games, key = { it.id }) { g ->
                    GameRow(vm, "g:${g.id}", g.title, g.iconUrl, g, g.award, sub = g.console) {
                        vm.openGame(g.id, g.title)
                    }
                }
            }
        }
    }
}

@Composable
fun GameRow(
    vm: AppViewModel,
    key: String,
    title: String,
    icon: String?,
    progress: GameProgress,
    award: String?,
    sub: String,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    FocusRow(key, vm, onClick = onClick) {
        Thumb(icon, 44.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    title,
                    color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                AwardTag(award)
            }
            val beat = key.substringAfterLast(':').toIntOrNull()?.let { beatLabel(vm, it) }
            Text(listOfNotNull(sub, beat).joinToString(" · "), color = Palette.Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            if (progress.total > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressLine(progress.fraction, progress.isHardcore, Modifier.weight(1f))
                    if (progress.isHardcore) HardcoreBadge(Modifier.padding(start = 8.dp))
                    Text(
                        "${progress.shown}/${progress.total}",
                        color = Palette.Dim, fontSize = 11.sp,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            } else {
                Text(tr("No achievements yet"), color = Palette.Faint, fontSize = 11.sp)
            }
        }
        trailing?.invoke()
        key.substringAfterLast(':').toIntOrNull()?.let { WantToggle(vm, it) }
    }
}

@Composable
private fun UnlocksTab(vm: AppViewModel) {
    when (val s = vm.unlocks) {
        null, Load.Loading -> LoadingView()
        is Load.Err -> ErrorView(s.message, vm) { vm.refresh() }
        is Load.Ok -> if (s.data.isEmpty()) EmptyView(tr("Nothing unlocked in the last 30 days.")) else CardGrid(vm.listState(HomeTab.Unlocks)) {
            items(s.data, key = { "${it.achievementId}:${it.date}" }) { u ->
                FocusRow("u:${u.achievementId}:${u.date}", vm, onClick = { vm.openGame(u.gameId, u.gameTitle) }) {
                    Thumb(u.badgeUrl, 44.dp)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                u.title,
                                color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (u.hardcore) HardcoreBadge(Modifier.padding(start = 6.dp))
                            Text(
                                "${u.points}",
                                color = if (u.hardcore) Palette.Accent else Palette.Soft,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        Text(u.description, color = Palette.Dim, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${u.gameTitle} · ${ago(u.date)}" + if (u.hardcore) "" else " · softcore",
                            color = Palette.Faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineTab(vm: AppViewModel) {
    val l = OfflineGames.lists ?: return LoadingView()
    CardGrid(vm.listState(HomeTab.Offline)) {
        fullWidthItem("about") {
            Text(
                l.problem ?: tr("These games earn achievements without a connection, in casual, in the built-in emulators; they're sent once there's one. A game is ready after playing it online once. Favorites and Want to Play get ready by themselves."),
                color = if (l.problem != null) Palette.Text else Palette.Dim, fontSize = 12.sp,
                modifier = Modifier.padding(start = 2.dp, top = 2.dp, bottom = 2.dp),
            )
        }
        if (l.canPrepare) fullWidthItem("prepare") {
            FocusRow("o:prepare", vm, onClick = { OfflineGames.note = null; OfflineGames.prepare?.invoke() }) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Get Favorites and Want to Play ready now"), color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (OfflineGames.preparing) tr("Getting them ready…") else OfflineGames.note ?: tr("Before a trip, say. Otherwise it's done twice a day"),
                        color = if (OfflineGames.preparing || OfflineGames.note != null) Palette.Accent else Palette.Dim, fontSize = 11.sp,
                    )
                }
            }
        }
        fullWidthItem("ready") { OfflineHeader(tr("Ready offline"), l.ready.size) }
        if (l.ready.isEmpty()) fullWidthItem("none") {
            Text(tr("None yet"), color = Palette.Dim, fontSize = 12.sp, modifier = Modifier.padding(start = 2.dp))
        }
        items(l.ready, key = { it.hash }) { g ->
            FocusRow("o:${g.hash}", vm, onClick = { vm.openGame(g.id, g.title) }) {
                Thumb(g.iconUrl, 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(g.title, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(g.system, color = Palette.Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        tr("{0} of {1} achievements earned", g.earned, g.total) +
                            if (g.waiting > 0) " · " + tr("{0} waiting to be sent", g.waiting) else "",
                        color = Palette.Accent, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (l.notReady.isNotEmpty()) {
            fullWidthItem("missing") { OfflineHeader(tr("Not ready, from Favorites and Want to Play"), l.notReady.size) }
            items(l.notReady, key = { "n:" + it.path }) { g ->
                FocusRow("on:${g.path}", vm, onClick = { OfflineGames.openDetails?.invoke(g.path) }) {
                    Column(Modifier.weight(1f)) {
                        Text(g.title, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(g.system, color = Palette.Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(g.why, color = Palette.Soft, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineHeader(text: String, count: Int) {
    Text("$text · $count", color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 2.dp))
}

@Composable
private fun ProfileTab(vm: AppViewModel, wide: Boolean) {
    when (val s = vm.profile) {
        Load.Loading -> LoadingView()
        is Load.Err -> ErrorView(s.message, vm) { vm.refresh() }
        is Load.Ok -> {
            val p = s.data
            if (wide) {
                // Landscape: identity on the left, numbers on the right.
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Column(
                        Modifier.weight(0.8f).fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) { Identity(vm, p) }
                    Column(
                        Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) { Stats(p) }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Identity(vm, p, showSignOut = false)
                    Spacer(Modifier.height(4.dp))
                    Stats(p)
                }
            }
        }
    }
}

@Composable
private fun Identity(vm: AppViewModel, p: Profile, showSignOut: Boolean = true) {
    Thumb(p.avatarUrl, 72.dp, shape = CircleShape)
    Text(p.user, color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    p.motto?.let { Text("“$it”", color = Palette.Dim, fontSize = 13.sp, textAlign = TextAlign.Center) }
    Spacer(Modifier.height(2.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(tr("Awards"), onClick = { vm.openAwards() }, focusKey = "p:awards", vm = vm, icon = Icons.Rounded.Star)
        Pill(tr("Stats"), onClick = { vm.openStats() }, focusKey = "p:stats", vm = vm, icon = Icons.AutoMirrored.Rounded.List)
    }
}

@Composable
private fun Stats(p: Profile) {
    Column(Modifier.widthIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        p.rank?.let { r ->
            Stat(tr("Site rank"), "#${num(r)}" + if (p.totalRanked > 0) tr(" of {0}", num(p.totalRanked)) else "", Palette.Accent)
        }
        Stat(tr("Hardcore points"), num(p.points), Palette.Accent)
        Stat(tr("Softcore points"), num(p.softPoints), Palette.Soft)
        Stat("RetroPoints", num(p.truePoints), Palette.Text)
        p.memberSince?.let { Stat(tr("Member since"), fullDate(it), Palette.Text) }
        p.richPresence?.let {
            Column(
                Modifier.fillMaxWidth().clip(Design.cardShape).background(Palette.Surface).padding(10.dp),
            ) {
                Text(tr("Last seen"), color = Palette.Dim, fontSize = 11.sp)
                Text(it, color = Palette.Text, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color) {
    Row(
        Modifier.fillMaxWidth().clip(Design.cardShape).background(Palette.Surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Palette.Dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
