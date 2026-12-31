package app.deckard.ui

import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.MediaSource
import app.deckard.tr

/**
 * Select on a game: favorite it, put it in collections, or change its
 * system's emulator. The cover stays on the left, like in the list.
 */
@Composable
fun GameMenuScreen(vm: AppViewModel, s: Screen.GameMenu) {
    val game = vm.gameByPath(s.path)
    if (game == null) {
        // Gone (deleted, or rescanned away): leave, unless this screen is already on its way out.
        LaunchedEffect(Unit) { if (vm.screen == s) vm.back() }
        return
    }
    val system = vm.systemOf(game)
    val first = remember { FocusRequester() }
    val last = remember { FocusRequester() }
    LaunchedEffect(s.path) { requestFocusWhenReady(first) }
    val option = remember(game.systemId, vm.emulatorTick, vm.resumeTick) { vm.launchOption(game.systemId) }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
            Text(tr("Options"), style = Type.headline, color = Palette.Text)
            Text(
                listOfNotNull(game.title, system?.name).joinToString(" · "),
                style = Type.body, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val panel = maxWidth * 0.32f
            Row(Modifier.fillMaxSize()) {
                if (vm.mediaSource != MediaSource.None) {
                    Box(Modifier.width(panel).fillMaxHeight().padding(start = 20.dp, top = 8.dp, bottom = 8.dp), contentAlignment = Alignment.TopCenter) {
                        val file = vm.coverFor(game)
                        Cover(
                            file, system,
                            // Free to be narrower: a tall cover shrinks to the height there is.
                            if (file != null) Modifier else Modifier.fillMaxWidth().aspectRatio(0.8f),
                            radius = 14.dp, ownShape = true,
                        )
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val favorite = vm.isFavorite(game.path)
                    OptionCard(
                        title = if (favorite) tr("In Favorites") else tr("Add to Favorites"),
                        subtitle = tr("X does this from the game list too"),
                        icon = Icons.Rounded.Star,
                        selected = favorite,
                        onClick = { vm.toggleFavorite(game.path) },
                        requester = first,
                        modifier = Modifier.wrapFocus(up = last),
                    )
                    if (option?.builtIn != null) OptionCard(
                        title = tr("Load a save"),
                        subtitle = tr("Start from a save state, an in-game save, a backup or a file"),
                        icon = Icons.Rounded.Save, showCheck = false,
                        onClick = { vm.openSaves(game) },
                    )
                    vm.profile.page.shelves.filter { it.kind == app.deckard.data.ShelfKind.Games }.let { shelves ->
                        MenuSection(tr("Your profile"))
                        shelves.forEach { shelf ->
                            val on = game.path in shelf.games
                            OptionCard(
                                title = shelfTitle(shelf),
                                subtitle = if (on) tr("On this shelf · A takes it off") else tr("A puts it on this shelf"),
                                icon = Icons.Rounded.AccountCircle, selected = on,
                                onClick = { vm.profile.toggleGame(shelf.id, game.path) },
                            )
                        }
                    }
                    vm.plays.of(game.path).takeIf { it.isNotEmpty() }?.let { list ->
                        OptionCard(
                            title = tr("Play sessions"),
                            subtitle = sessionCount(list.size) + " · " + playtime(list.sumOf { it.seconds }),
                            icon = Icons.Rounded.Timer, showCheck = false,
                            onClick = { vm.open(Screen.GameSessions(game.path)) },
                        )
                    }
                    MenuSection(tr("Collections"))
                    vm.collections.custom.forEach { c ->
                        val inIt = c.games.contains(game.path)
                        OptionCard(
                            title = c.name,
                            subtitle = if (inIt) tr("In this collection · A to remove") else gameCount(c.games.size),
                            icon = Icons.Rounded.CollectionsBookmark,
                            selected = inIt,
                            onClick = { vm.toggleInCollection(c.id, game.path) },
                        )
                    }
                    OptionCard(
                        title = tr("New collection…"),
                        subtitle = tr("With this game in it"),
                        icon = Icons.Rounded.Add, showCheck = false,
                        onClick = { vm.open(Screen.NewCollection(game.path)) },
                    )
                    if (vm.mediaSource != MediaSource.None) {
                        MenuSection(tr("Cover"))
                        OptionCard(
                            title = tr("Find a cover"),
                            subtitle = if (vm.hasPickedCover(game)) tr("Picked by you · look for another")
                            else tr("Box art, title screens and more from libretro, RetroAchievements and Wikipedia"),
                            icon = Icons.Rounded.ImageSearch, showCheck = false,
                            onClick = { vm.openCoverSearch(game) },
                        )
                    }
                    if (vm.inRecent(game.path)) {
                        MenuSection(tr("Recently played"))
                        OptionCard(
                            title = tr("Remove from Recently played"),
                            subtitle = tr("Until you play it again") + (vm.played[game.path]?.takeIf { it.seconds > 0 }?.let { tr(" · play time is kept") } ?: ""),
                            icon = Icons.Rounded.HistoryToggleOff, showCheck = false,
                            onClick = { vm.hideFromRecent(game.path); vm.back() },
                        )
                    }
                    if (vm.raUser != null) {
                        // The game's RetroAchievements id: known at once when it's on Want to Play, else looked up.
                        var raId by remember(game.path) { mutableStateOf<Int?>(null) }
                        var looked by remember(game.path) { mutableStateOf(false) }
                        LaunchedEffect(game.path) { vm.wantError = null; raId = vm.raIdFor(game); looked = true }
                        val id = raId
                        if (!looked || id != null) {
                            MenuSection("RetroAchievements")
                            val wanted = id != null && vm.isWanted(id)
                            OptionCard(
                                title = if (wanted) tr("On Want to Play") else tr("Add to Want to Play"),
                                subtitle = when {
                                    id == null -> tr("Looking the game up on RetroAchievements…")
                                    vm.wantBusy == id -> tr("Saving on retroachievements.org…")
                                    vm.wantError != null -> vm.wantError!!
                                    wanted -> tr("On retroachievements.org · A takes it off")
                                    !vm.webSignedIn -> tr("On retroachievements.org · signs you in there once")
                                    else -> tr("Your list on retroachievements.org")
                                },
                                icon = if (wanted) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                selected = wanted,
                                onClick = { if (id != null) vm.toggleWant(id, game) },
                            )
                        }
                    }
                    if (app.deckard.data.Together.supports(game.systemId)) {
                        MenuSection(tr("Play together"))
                        OptionCard(
                            title = tr("Host this game"),
                            subtitle = tr("Others on the same Wi-Fi join from Play together in the left panel"),
                            icon = Icons.Rounded.Groups, showCheck = false,
                            onClick = { vm.open(Screen.Together(game.path)) },
                        )
                    }
                    MenuSection(tr("Emulator"))
                    OptionCard(
                        title = system?.name ?: tr("Emulator"),
                        subtitle = option?.label ?: tr("No emulator installed"),
                        icon = Icons.Rounded.Memory, system = system, showCheck = false,
                        onClick = { vm.open(Screen.Emulator(game.systemId)) },
                        requester = last,
                        modifier = Modifier.wrapFocus(down = first),
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Select"), "B" to tr("Back"))
    }
}

@Composable
private fun MenuSection(title: String) {
    Text(
        title.uppercase(), style = Type.label, color = Palette.Accent,
        modifier = Modifier.padding(start = 6.dp, top = 10.dp),
    )
}

/** A name field in Deckard's colors; for a [code], in capitals and with nothing corrected. */
@Composable
internal fun NameField(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit, requester: FocusRequester, label: String = tr("Name"), max: Int = 40, code: Boolean = false) {
    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Palette.Accent,
        unfocusedBorderColor = Palette.Faint,
        focusedLabelColor = Palette.Accent,
        unfocusedLabelColor = Palette.Dim,
        cursorColor = Palette.Accent,
        focusedTextColor = Palette.Text,
        unfocusedTextColor = Palette.Text,
    )
    OutlinedTextField(
        value = value, onValueChange = { onValueChange(it.take(max)) },
        label = { Text(label) }, singleLine = true,
        shape = RoundedCornerShape(18.dp), colors = colors,
        keyboardOptions = if (code) KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done)
        else KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().focusRequester(requester),
    )
}

/** Names a new collection. From a game's menu, that game goes in it. */
@Composable
fun NewCollectionScreen(vm: AppViewModel, s: Screen.NewCollection) {
    var name by rememberSaveable { mutableStateOf("") }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(field) }
    val ok = name.isNotBlank()
    val create = {
        if (ok) {
            vm.createCollection(name, s.addPath)
            vm.back()
        }
    }
    FormFrame(
        title = tr("New collection"),
        body = if (s.addPath != null) tr("Name it; the game goes in right away.") else tr("Name it, then press Start on games to add them."),
    ) {
        NameField(name, { name = it }, create, field)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(tr("Create"), create, icon = Icons.Rounded.Check, primary = true, enabled = ok)
            PillButton(tr("Cancel"), { vm.back() })
        }
    }
}

/** Renames or deletes a collection. */
@Composable
fun EditCollectionScreen(vm: AppViewModel, s: Screen.EditCollection) {
    val c = vm.collections.custom.firstOrNull { it.id == s.id }
    if (c == null) {
        // Gone (deleted, or rescanned away): leave, unless this screen is already on its way out.
        LaunchedEffect(Unit) { if (vm.screen == s) vm.back() }
        return
    }
    var name by rememberSaveable { mutableStateOf(c.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    val save = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(save) }
    val field = remember { FocusRequester() }
    val ok = name.isNotBlank()
    val rename = {
        if (ok) {
            vm.renameCollection(c.id, name)
            vm.back()
        }
    }
    FormFrame(title = c.name, body = gameCount(c.games.size)) {
        NameField(name, { name = it }, rename, field)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(tr("Save"), rename, icon = Icons.Rounded.Check, primary = true, enabled = ok, requester = save)
            PillButton(
                if (confirmDelete) tr("Press again to delete") else tr("Delete"),
                {
                    if (confirmDelete) {
                        vm.deleteCollection(c.id)
                        vm.back()
                    } else confirmDelete = true
                },
                icon = Icons.Rounded.Delete,
            )
        }
        if (confirmDelete) Text(tr("The games stay; only the collection goes."), style = Type.label, color = Palette.Dim)
    }
}

@Composable
internal fun FormFrame(title: String, body: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(title, style = Type.headline, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(body, style = Type.body, color = Palette.Dim, textAlign = TextAlign.Start)
                content()
            }
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Select"), "B" to tr("Back"))
    }
}
