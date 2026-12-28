package app.deckard.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.deckard.data.Cheat
import app.deckard.data.Cheats
import app.deckard.data.FoundCheats
import app.deckard.tr
import app.deckard.ui.HintBar
import app.deckard.ui.NameField
import app.deckard.ui.OptionCard
import app.deckard.ui.Palette
import app.deckard.ui.Tag
import app.deckard.ui.Type
import app.deckard.ui.requestFocusWhenReady
import kotlinx.coroutines.delay

/** The running game's cheats: the ones it has, and what the quick settings' Cheats page shows. */
internal class GameCheats(private val a: PlayerActivity) {
    enum class Page { Mine, Found }

    var page by mutableStateOf<Page?>(null)
    var list by mutableStateOf(emptyList<Cheat>())
        private set
    var found by mutableStateOf(emptyList<FoundCheats>())
        private set
    var note by mutableStateOf<String?>(null)
    var searching by mutableStateOf(false)
        private set

    val on get() = list.count { it.on }

    fun read() { list = Cheats.load(a.system, a.gameBase) }

    /** Gives the core the codes that are on: none while they don't count (hardcore, playing together). */
    fun apply() {
        val codes = if (a.cheatsOff) emptyList() else Cheats.forCore(a.system, list.filter { it.on }.map { it.code })
        // PPSSPP looks at cheats only with this on. It also reads files of the player's own, which don't count then either.
        if (a.coreId == BuiltInCores.ppsspp.id && (codes.isNotEmpty() || a.cheatsOff)) {
            if (codes.isNotEmpty()) Cheats.keepOwnPspFiles()
            Native.setOption("ppsspp_cheats", if (a.cheatsOff) "disabled" else "enabled")
        }
        Native.setCheats(codes.toTypedArray())
    }

    private fun change(new: List<Cheat>) {
        val same = new.filter { it.on } == list.filter { it.on }
        list = new
        a.inBackground { Cheats.save(a.system, a.gameBase, new) }
        if (!same) apply()
    }

    fun toggle(c: Cheat) { note = null; change(list.map { if (it === c) it.copy(on = !it.on) else it }) }
    fun remove(c: Cheat) { note = null; change(list.filter { it !== c }) }
    fun allOff() { note = null; change(list.map { it.copy(on = false) }) }

    fun has(c: Cheat) = list.any { it.code == c.code }

    /** One from the collection: in the list and on, or out of it again. */
    fun pick(c: Cheat) = change(if (has(c)) list.filter { it.code != c.code } else list + c.copy(on = true))

    /** One typed in. False when it isn't a code this system's emulator takes. */
    fun add(name: String, code: String): Boolean {
        val clean = Cheats.clean(a.system, code)
        if (clean == null) { note = tr("That isn't a code for this system. One looks like {0}", Cheats.example(a.system)); return false }
        note = null
        val c = Cheat(name.trim().ifEmpty { clean.take(24) }, clean, true)
        change(list.filter { it.code != clean } + c)
        return true
    }

    fun find() {
        if (searching) return
        if (found.isNotEmpty()) { note = null; page = Page.Found; return }
        searching = true
        note = tr("Looking for cheats…")
        Thread {
            val r = runCatching { Cheats.find(a, a.system, a.gameBase, a.gameTitle) }.getOrNull()
            a.runOnUiThread {
                searching = false
                found = r.orEmpty()
                note = when {
                    r == null -> tr("Couldn't reach the collection. Is there a connection?")
                    r.isEmpty() -> tr("The collection has none for a game with this name.")
                    else -> null
                }
                if (found.isNotEmpty() && page == Page.Mine) page = Page.Found
            }
        }.start()
    }
}

/** The game's cheats: A turns one on or off, X twice removes it. */
@Composable
internal fun ColumnScope.CheatsPage(a: PlayerActivity) {
    val cheats = a.cheats
    if (cheats.page == GameCheats.Page.Found) { FoundCheatsPage(cheats); return }
    val first = remember { FocusRequester() }
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<Cheat?>(null) }
    LaunchedEffect(removing) { if (removing != null) { delay(4_000); removing = null } }
    // Again when a row goes: the focus went with it.
    LaunchedEffect(cheats.list.size) { requestFocusWhenReady(first) }
    PanelHeader(tr("Cheats"), a.gameTitle)
    // Always takes its line, so the rows don't move when a note shows.
    Text(cheats.note ?: "", style = Type.label, color = Palette.Accent, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 22.dp))
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cheats.list.forEachIndexed { i, c ->
            OptionCard(
                c.name, { removing = null; cheats.toggle(c) },
                subtitle = if (removing === c) tr("Press X again to remove it") else c.code,
                icon = Icons.Rounded.AutoFixHigh, showCheck = false, compact = true,
                requester = if (i == 0) first else null, modifier = Modifier.leftToMenu(),
                onDefault = { if (removing === c) { removing = null; cheats.remove(c) } else removing = c },
                trailing = { Tag(if (c.on) tr("On") else tr("Off"), if (c.on) Palette.Accent else Palette.Dim) },
            )
        }
        if (cheats.on > 1) OptionCard(
            tr("Turn all off"), { runCatching { first.requestFocus() }; cheats.allOff() },   // its own row goes
            icon = Icons.Rounded.Close, showCheck = false, compact = true, modifier = Modifier.leftToMenu(),
        )
        PanelLabel(tr("New ones"))
        if (Cheats.canFind(a.system)) OptionCard(
            tr("Find cheats"), { cheats.find() },
            subtitle = tr("This game's, from libretro's collection on the internet"),
            icon = Icons.Rounded.Search, showCheck = false, compact = true,
            requester = if (cheats.list.isEmpty()) first else null, modifier = Modifier.leftToMenu(),
        )
        OptionCard(
            tr("Type a code"), { adding = !adding },
            subtitle = Cheats.example(a.system),
            icon = Icons.Rounded.Add, showCheck = false, compact = true,
            requester = if (cheats.list.isEmpty() && !Cheats.canFind(a.system)) first else null, modifier = Modifier.leftToMenu(),
        )
        if (adding) {
            val nameField = remember { FocusRequester() }
            val codeField = remember { FocusRequester() }
            LaunchedEffect(Unit) { requestFocusWhenReady(nameField) }
            val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            val done = {
                keyboard?.hide()   // it can cover the whole screen, and what's wrong with the code
                if (cheats.add(name, code)) { adding = false; name = ""; code = "" }
            }
            NameField(name, { name = it }, { runCatching { codeField.requestFocus() } }, nameField, label = tr("What it does"))
            NameField(code, { code = it }, done, codeField, label = tr("Code (several lines: a + between them)"), max = 4000, code = true)
            OptionCard(tr("Add it"), done, icon = Icons.Rounded.Check, showCheck = false, compact = true, modifier = Modifier.leftToMenu())
        }
        Text(
            tr("Some cheats only show after a reset, or stay until one once they're off. A cheat can spoil a saved game: keep a save state first."),
            style = Type.label, color = Palette.Dim, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to tr("On / off"), "X" to tr("Remove"), "B" to tr("Back"))
}

/** The collection's cheats for this game, by version. There can be hundreds. */
@Composable
private fun ColumnScope.FoundCheatsPage(cheats: GameCheats) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val top = cheats.found.firstOrNull()?.cheats?.firstOrNull()
    PanelHeader(tr("Find cheats"), tr("Pick the ones for your version of the game"))
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp),
    ) {
        cheats.found.forEach { f ->
            item { PanelLabel(f.label) }
            items(f.cheats) { c ->
                val added = cheats.has(c)
                OptionCard(
                    c.name, { cheats.pick(c) }, subtitle = c.code,
                    icon = Icons.Rounded.AutoFixHigh, showCheck = false, compact = true,
                    requester = if (c === top) first else null, modifier = Modifier.leftToMenu(),
                    trailing = if (added) { { Tag(tr("On"), Palette.Accent) } } else null,
                )
            }
        }
    }
    HintBar("A" to tr("Add / remove"), "B" to tr("Back"))
}
