package app.deckard.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.Game
import app.deckard.data.ProfilePage
import app.deckard.data.ProfileShelf
import app.deckard.data.ShelfKind
import app.deckard.data.StatsPeriod
import app.deckard.tr
import coil3.compose.AsyncImage
import java.time.LocalDate

/** At most this many cards on a shelf that fills itself. */
private const val SHELF_MOST = 12

private fun shelfIcon(k: ShelfKind): ImageVector = when (k) {
    ShelfKind.Games -> Icons.Rounded.SportsEsports
    ShelfKind.Recent -> Icons.Rounded.History
    ShelfKind.MostPlayed -> Icons.Rounded.Timer
    ShelfKind.Stats -> Icons.Rounded.QueryStats
    ShelfKind.Unlocks -> Icons.Rounded.EmojiEvents
    ShelfKind.Awards -> Icons.Rounded.MilitaryTech
    ShelfKind.Following -> Icons.Rounded.Groups
    ShelfKind.Screenshots -> Icons.Rounded.PhotoLibrary
}

/** The profile's picture: RetroAchievements', a cover, or the name's first letter. */
@Composable
fun ProfilePicture(vm: AppViewModel, size: Dp) {
    val p = vm.profile.page
    val game = p.picture.takeIf { it.startsWith(ProfilePage.PICTURE_GAME) }?.let { vm.gameByPath(it.removePrefix(ProfilePage.PICTURE_GAME)) }
    val model: Any? = game?.let { vm.coverFor(it) }
        ?: vm.profile.ra?.avatarUrl?.takeIf { p.picture == ProfilePage.PICTURE_AUTO }
    Box(Modifier.size(size).clip(CircleShape).background(Palette.Accent), contentAlignment = Alignment.Center) {
        Text(vm.profile.shownName.take(1).uppercase(), color = Palette.OnAccent, fontSize = (size.value * 0.45f).sp, fontWeight = FontWeight.Black)
        if (model != null) AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

/** Your page: name, picture and numbers, then the shelves you chose. Start changes it. */
@Composable
fun ProfileScreen(vm: AppViewModel) {
    val m = vm.profile
    LaunchedEffect(vm.raUser) { m.loadRa() }
    LaunchedEffect(Unit) { vm.loadScreenshots(); vm.plays.loadGenres() }
    val head = remember { FocusRequester() }
    val back = remember { FocusRequester() }
    // Back from something opened here: on the same card, when it's still there.
    LaunchedEffect(Unit) {
        if (m.focus == null) requestFocusWhenReady(head)
        else {
            var there = false
            repeat(30) { if (!there) { there = runCatching { back.requestFocus() }.getOrDefault(false); androidx.compose.runtime.withFrameNanos { } } }
            if (!there) requestFocusWhenReady(head)
            m.focus = null
        }
    }
    val returning = remember { m.focus }
    fun open(key: String, act: () -> Unit) { m.focus = key; act() }
    fun at(key: String) = if (key == returning) Modifier.focusRequester(back) else Modifier
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FocusCard(
                onClick = { vm.open(Screen.ProfileEdit) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp), requester = head, lift = 1.008f,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    ProfilePicture(vm, 84.dp)
                    Column(Modifier.weight(1f)) {
                        Text(m.shownName, style = Type.display, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val line = m.page.line.ifBlank { tr("A or Start: your name, picture and shelves") }
                        Text(line, style = Type.body, color = Palette.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    HeadNumber(if (vm.totalPlaySeconds > 0) "${vm.totalPlaySeconds / 3600}h" else "0h", tr("played"))
                    HeadNumber("${vm.played.count { it.value.seconds > 0 }}", tr("games"))
                    m.ra?.let { HeadNumber("${maxOf(it.points, it.softPoints)}", tr("points")) }
                }
            }
            m.page.shelves.filter { it.shown }.forEach { s -> Shelf(vm, s, ::at, ::open) }
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Open"), "Start" to tr("Change it"), "B" to tr("Back"))
    }
}

@Composable
private fun HeadNumber(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(label, style = Type.label, color = Palette.Dim, maxLines = 1)
    }
}

@Composable
private fun Shelf(vm: AppViewModel, s: ProfileShelf, at: (String) -> Modifier, open: (String, () -> Unit) -> Unit) {
    val m = vm.profile
    // What only RetroAchievements knows, or needs it first.
    val fromRa = s.kind == ShelfKind.Unlocks || s.kind == ShelfKind.Awards || s.kind == ShelfKind.Following
    Column {
        Text(shelfTitle(s).uppercase(), style = Type.label, color = Palette.Accent, modifier = Modifier.padding(start = 30.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            @Composable
            fun games(list: List<Pair<Game, String>>) = list.forEach { (g, note) ->
                val key = "${s.id}:${g.path}"
                GameCard(vm, g, note, at(key)) { open(key) { vm.openDetails(g) } }
            }

            @Composable
            fun say(text: String, icon: ImageVector = shelfIcon(s.kind), act: () -> Unit = {}) = FocusCard(onClick = { open("${s.id}:say", act) }, modifier = at("${s.id}:say").widthIn(max = 460.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(icon, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(24.dp))
                    Text(text, style = Type.body, color = Palette.Dim)
                }
            }
            if (fromRa && vm.raUser == null) { say(tr("Sign in to RetroAchievements to show this")) { vm.openAchievements() }; return@Row }
            when (s.kind) {
                ShelfKind.Games -> {
                    games(s.games.mapNotNull { vm.gameByPath(it) }.map { g -> g to (vm.played[g.path]?.seconds?.takeIf { it >= 60 }?.let(::playtime) ?: vm.systemOf(g)?.short.orEmpty()) })
                    if (s.games.none { vm.gameByPath(it) != null }) say(tr("Pick the games to show here"), Icons.Rounded.Add) { vm.open(Screen.ProfileGames(s.id)) }
                }
                ShelfKind.Recent -> {
                    val list = vm.played.entries.filter { !it.value.hidden }.sortedByDescending { it.value.last }.mapNotNull { (p, r) -> vm.gameByPath(p)?.let { it to playedAgo(r.last) } }.take(SHELF_MOST)
                    games(list)
                    if (list.isEmpty()) say(tr("Play something and it shows up here."))
                }
                ShelfKind.MostPlayed -> {
                    val list = vm.played.entries.filter { it.value.seconds >= 60 }.sortedByDescending { it.value.seconds }.mapNotNull { (p, r) -> vm.gameByPath(p)?.let { it to playtime(r.seconds) } }.take(SHELF_MOST)
                    games(list)
                    if (list.isEmpty()) say(tr("Play something and it shows up here."))
                }
                ShelfKind.Stats -> StatCards(vm, s.id, at) { key, tab -> open(key) { vm.plays.pick(tab); vm.open(Screen.PlayTime) } }
                ShelfKind.Unlocks -> {
                    val list = m.unlocks
                    list?.take(SHELF_MOST)?.forEach { u ->
                        val key = "${s.id}:${u.achievementId}:${u.date}"
                        WideCard(u.badgeUrl, u.title, u.gameTitle, at(key)) { open(key) { vm.openAchievements() } }
                    }
                    if (list.isNullOrEmpty()) say(if (list == null) m.raError ?: tr("Loading…") else tr("None in the last 30 days"))
                }
                ShelfKind.Awards -> {
                    val list = m.awards?.items?.filter { it.gameId != null }
                    list?.take(SHELF_MOST)?.forEach { a ->
                        val key = "${s.id}:${a.kind}:${a.gameId}"
                        WideCard(a.iconUrl, a.title, awardName(a.kind), at(key)) { open(key) { vm.openAchievements() } }
                    }
                    if (list.isNullOrEmpty()) say(if (list == null) m.raError ?: tr("Loading…") else tr("Beat or master a game and it shows up here"))
                }
                ShelfKind.Following -> {
                    val list = m.following
                    list?.sortedByDescending { it.points }?.take(30)?.forEach { u ->
                        val key = "${s.id}:${u.user}"
                        WideCard(u.avatarUrl, u.user, tr("{0} points", maxOf(u.points, u.softPoints)), at(key), round = true) {
                            open(key) { vm.achievementsUser = u.user; vm.openAchievements() }
                        }
                    }
                    if (list.isNullOrEmpty()) say(if (list == null) m.raError ?: tr("Loading…") else tr("The people you follow on RetroAchievements show up here"))
                }
                ShelfKind.Screenshots -> {
                    val list = vm.screenshots
                    list?.take(SHELF_MOST)?.forEachIndexed { i, shot ->
                        val key = "${s.id}:${shot.file.path}"
                        FocusCard(onClick = { open(key) { vm.screenshotIndex = i; vm.open(Screen.ScreenshotView) } }, modifier = at(key).width(184.dp), padding = PaddingValues(8.dp)) {
                            AsyncImage(
                                model = shot.file, contentDescription = shot.title, contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.Black),
                            )
                            Text(shot.title, color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp))
                        }
                    }
                    if (list != null && list.isEmpty()) say(tr("None yet. The ones you take show up here."))
                }
            }
        }
    }
}

private fun awardName(kind: String): String = when (kind) {
    "mastered" -> tr("Mastered")
    "completed" -> tr("Completed")
    "beaten-hardcore" -> tr("Beaten")
    else -> tr("Beaten (softcore)")
}

@Composable
private fun GameCard(vm: AppViewModel, g: Game, note: String, modifier: Modifier, onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = modifier.width(124.dp), padding = PaddingValues(8.dp)) {
        Cover(vm.coverFor(g), vm.systemOf(g), Modifier.fillMaxWidth().height(130.dp), radius = 10.dp)
        Text(g.title, color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp))
        Text(note, style = Type.label, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun WideCard(picture: String?, title: String, note: String, modifier: Modifier, round: Boolean = false, onClick: () -> Unit) {
    FocusCard(onClick = onClick, modifier = modifier.width(230.dp), padding = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AsyncImage(
                model = picture, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(if (round) CircleShape else RoundedCornerShape(10.dp)).background(Palette.Track),
            )
            Column(Modifier.weight(1f)) {
                Text(title, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(note, style = Type.label, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A few of the stats; each opens where it comes from. */
@Composable
private fun StatCards(vm: AppViewModel, id: String, at: (String) -> Modifier, open: (String, PlayTab) -> Unit) {
    val week = rememberStats(vm, StatsPeriod.Week)
    val all = rememberStats(vm, StatsPeriod.All)
    val genre = remember(vm.played, vm.plays.genres) {
        vm.played.entries.groupBy({ vm.plays.genres[it.key] }, { it.value.seconds }).filterKeys { it != null }.maxByOrNull { it.value.sum() }?.key
    }
    val cards = buildList {
        add(Triple(tr("Last 7 days"), if ((week?.seconds ?: 0) > 0) playtime(week!!.seconds) else "0m", PlayTab.Stats))
        if (all != null && all.sessions > 0) {
            add(Triple(tr("Hour I play most"), hourName(all.hours.indices.maxBy { all.hours[it] }), PlayTab.Stats))
            all.longest?.let { add(Triple(tr("Longest session"), playtime(it.seconds), PlayTab.Sessions)) }
            all.streak(LocalDate.now()).takeIf { it > 1 }?.let { add(Triple(tr("Days in a row"), "$it", PlayTab.Stats)) }
        }
        if (genre != null) add(Triple(tr("Favorite genre"), genre, PlayTab.Stats))
    }
    cards.forEach { (label, value, tab) ->
        FocusCard(onClick = { open("$id:$label", tab) }, modifier = at("$id:$label").widthIn(min = 132.dp)) {
            Text(value, color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(label, style = Type.label, color = Palette.Dim, maxLines = 1)
        }
    }
}

// ---- changing it ----

/** Name, line, picture and shelves: A shows or hides one (or opens a shelf of games), Y picks it up to move it. */
@Composable
fun ProfileEditScreen(vm: AppViewModel) {
    val m = vm.profile
    val p = m.page
    val first = remember { FocusRequester() }
    val rows = remember(p.shelves.map { it.id }.toSet()) { p.shelves.associate { it.id to FocusRequester() } }
    LaunchedEffect(Unit) { m.loadRa(); requestFocusWhenReady(m.shelfFocus?.let { rows[it] } ?: first) }
    DisposableEffect(Unit) { onDispose { m.shelfMoving = null } }
    BackHandler(enabled = m.shelfMoving != null) { m.shelfMoving = null }
    LaunchedEffect(p.shelves.map { it.id }) { m.shelfMoving?.let { rows[it] }?.let { requestFocusWhenReady(it) } }
    val away = Modifier.onFocusChanged { if (it.isFocused) m.shelfFocus = null }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Your profile"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("Only on this device and in its backups: nobody else sees it."),
            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OptionCard(
                    title = tr("Name and line"), subtitle = listOf(m.shownName, p.line).filter { it.isNotBlank() }.joinToString(" · "),
                    icon = Icons.Rounded.Badge, showCheck = false, requester = first, modifier = away,
                    onClick = { vm.open(Screen.ProfileText()) },
                )
                OptionCard(
                    title = tr("Profile picture"),
                    subtitle = when {
                        p.picture == ProfilePage.PICTURE_AUTO && vm.raUser != null -> tr("Your RetroAchievements one · A for the next")
                        p.picture.startsWith(ProfilePage.PICTURE_GAME) -> tr("A game's cover · A for the next")
                        else -> tr("Your name's first letter · A for the next")
                    },
                    icon = Icons.Rounded.Face, showCheck = false, modifier = away,
                    onClick = { m.nextPicture() },
                    trailing = { ProfilePicture(vm, 40.dp) },
                )
                Text(tr("Shelves").uppercase(), style = Type.label, color = Palette.Accent, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
                p.shelves.forEach { s ->
                    val moving = m.shelfMoving == s.id
                    androidx.compose.runtime.key(s.id) {
                        OptionCard(
                            title = shelfTitle(s),
                            subtitle = when {
                                moving -> tr("Up and down to move · A to put it down")
                                s.kind == ShelfKind.Games -> gameCount(s.games.size) + tr(" · A to choose them")
                                s.kind == ShelfKind.Following || s.kind == ShelfKind.Unlocks || s.kind == ShelfKind.Awards -> tr("From RetroAchievements")
                                else -> null
                            },
                            icon = shelfIcon(s.kind), showCheck = false, selected = moving, requester = rows[s.id],
                            modifier = Modifier.onFocusChanged { if (it.isFocused) m.shelfFocus = s.id }.onPreviewKeyEvent { e ->
                                if (!moving || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (e.key) {
                                    Key.DirectionUp -> { m.moveShelf(s.id, -1); true }
                                    Key.DirectionDown -> { m.moveShelf(s.id, 1); true }
                                    Key.DirectionLeft, Key.DirectionRight -> true
                                    else -> false
                                }
                            },
                            onClick = {
                                if (moving) m.shelfMoving = null
                                else if (s.kind == ShelfKind.Games) vm.open(Screen.ProfileGames(s.id))
                                else m.toggleShelf(s.id)
                            },
                            trailing = {
                                when {
                                    moving -> Tag(tr("Moving"))
                                    s.kind != ShelfKind.Games -> SwitchMark(s.shown)
                                    s.shown -> Tag(tr("Shown"))
                                    else -> Tag(tr("Hidden"), Palette.Dim)
                                }
                            },
                        )
                    }
                }
                if (m.canAddShelf) OptionCard(
                    title = tr("Add a shelf of games"), subtitle = tr("With a name and games of your choice"),
                    icon = Icons.Rounded.Add, showCheck = false, modifier = away,
                    onClick = { val id = m.addShelf(); m.shelfFocus = id; vm.open(Screen.ProfileGames(id)) },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        if (m.shelfMoving != null) HintBar("DPad" to tr("Move it"), "A" to tr("Put down"))
        else HintBar("DPad" to tr("Move"), "A" to tr("Change"), "Y" to tr("Pick up"), "B" to tr("Back"))
    }
}

/** The name and the line under it, or a shelf's title. */
@Composable
fun ProfileTextScreen(vm: AppViewModel, shelf: String?) {
    val m = vm.profile
    var text by rememberSaveable { mutableStateOf(if (shelf == null) m.page.name else m.page.shelf(shelf)?.title.orEmpty()) }
    var line by rememberSaveable { mutableStateOf(m.page.line) }
    val save = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    val second = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(save) }
    val keep = {
        m.change { p ->
            if (shelf == null) p.copy(name = text.trim(), line = line.trim())
            else p.shelf(shelf)?.let { p.with(it.copy(title = text.trim())) } ?: p
        }
        vm.back()
    }
    FormFrame(
        title = if (shelf == null) tr("Name and line") else tr("Shelf's name"),
        body = if (shelf == null) tr("Without a name, your RetroAchievements one shows.") else tr("Without one, Deckard names it."),
    ) {
        NameField(text, { text = it }, keep, field, max = 24)
        if (shelf == null) NameField(line, { line = it }, keep, second, label = tr("A line about you"), max = 80)
        PillButton(tr("Save"), keep, icon = Icons.Rounded.Check, primary = true, requester = save)
    }
}

/** A shelf of games: its name, whether it shows, and which games are on it. */
@Composable
fun ProfileGamesScreen(vm: AppViewModel, id: String) {
    val m = vm.profile
    val s = m.page.shelf(id)
    if (s == null) {
        LaunchedEffect(Unit) { if (vm.screen == Screen.ProfileGames(id)) vm.back() }
        return
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    var sure by remember { mutableStateOf(false) }
    // In the order it opened with, so a game stays put when it's chosen.
    val games = remember(vm.totalGames) {
        (s.games + vm.collections.favorites + vm.played.entries.sortedByDescending { it.value.seconds }.map { it.key }).distinct().mapNotNull { vm.gameByPath(it) }
    }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
            Text(shelfTitle(s), style = Type.headline, color = Palette.Text)
            Text(tr("Your favorites and the games you've played. Any other: Start on it, Your profile."), style = Type.body, color = Palette.Dim)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 720.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item("name") {
                    OptionCard(title = tr("Shelf's name"), subtitle = shelfTitle(s), icon = Icons.Rounded.Title, showCheck = false, requester = first, onClick = { vm.open(Screen.ProfileText(id)) })
                }
                item("shown") {
                    OptionCard(title = tr("On your profile"), icon = Icons.Rounded.Visibility, showCheck = false, onClick = { m.toggleShelf(id) }, trailing = { SwitchMark(s.shown) })
                }
                if (id != ProfilePage.FAVORITES_SHELF) item("delete") {
                    OptionCard(
                        title = if (sure) tr("Press again to delete") else tr("Delete this shelf"), subtitle = tr("The games stay; only the shelf goes."),
                        icon = Icons.Rounded.Delete, showCheck = false, modifier = Modifier.onFocusChanged { if (!it.isFocused) sure = false },
                        onClick = { if (sure) { m.shelfFocus = null; m.deleteShelf(id) } else sure = true },
                    )
                }
                itemsIndexed(games, key = { _, g -> g.path }) { _, g ->
                    OptionCard(
                        title = g.title, subtitle = listOfNotNull(vm.systemOf(g)?.name, vm.played[g.path]?.seconds?.takeIf { it >= 60 }?.let(::playtime)).joinToString(" · "),
                        system = vm.systemOf(g), selected = g.path in s.games, onClick = { m.toggleGame(id, g.path) },
                    )
                }
            }
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Select"), "B" to tr("Back"))
    }
}
