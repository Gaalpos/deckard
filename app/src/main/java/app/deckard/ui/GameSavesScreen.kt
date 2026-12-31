package app.deckard.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import app.deckard.data.GameSave
import app.deckard.data.GameSaves
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A game's options → Load a save: every save found for it; A starts the game with that one. */
@Composable
fun GameSavesScreen(vm: AppViewModel, s: Screen.GameSaves) {
    val game = vm.gameByPath(s.path)
    if (game == null) {
        LaunchedEffect(Unit) { if (vm.screen == s) vm.back() }
        return
    }
    val first = remember { FocusRequester() }
    var saves by remember { mutableStateOf<List<GameSave>?>(null) }
    LaunchedEffect(s.path, vm.resumeTick) {
        saves = withContext(Dispatchers.IO) { GameSaves.list(game.file, game.systemId, vm.launchOption(game.systemId)?.builtIn) }
    }
    LaunchedEffect(saves != null) { if (saves != null) requestFocusWhenReady(first) }
    var confirm by remember { mutableStateOf<GameSave?>(null) }
    LaunchedEffect(confirm) { if (confirm != null) { delay(4_000); confirm = null } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importSave(game, uri)
    }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Load a save"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            vm.saveError ?: (game.title + tr(" · starts with the save you pick. What it replaces is kept in Deckard/backups.")),
            style = Type.body, color = if (vm.saveError != null) Palette.Text else Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val list = saves
            if (list != null) Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (list.isEmpty()) Text(tr("No saves for this game yet."), style = Type.body, color = Palette.Dim, modifier = Modifier.padding(6.dp))
                list.forEachIndexed { i, save ->
                    if (i == 0 || list[i - 1].state != save.state) Section(if (save.state) tr("Save states") else tr("In-game saves"))
                    // A save in place of the one in use asks first.
                    val asks = !save.state && !save.inUse
                    OptionCard(
                        title = save.label,
                        subtitle = when {
                            confirm == save -> tr("Press A again: it replaces the in-game save in use")
                            save.inUse -> save.about + tr(" · starts from the title screen")
                            else -> save.about
                        },
                        icon = if (save.state) Icons.Rounded.Save else Icons.Rounded.SportsEsports, showCheck = false,
                        requester = if (i == 0) first else null,
                        trailing = if (save.state) { { StatePicture(save.file) } } else null,
                        onClick = { if (asks && confirm != save) confirm = save else { confirm = null; vm.playWithSave(game, save) } },
                    )
                }
                Section(tr("Another file"))
                OptionCard(
                    title = tr("Choose a file…"), subtitle = tr("A .srm or .sav from another emulator, or a .state of this one"),
                    icon = Icons.Rounded.FolderOpen, showCheck = false, requester = if (list.isEmpty()) first else null,
                    onClick = { runCatching { picker.launch(arrayOf("*/*")) } },
                )
                if (game.systemId == "psp") Text(
                    tr("A PSP game's own saves are folders in Deckard/saves/psp/SAVEDATA: put one there and load it from the game's menu."),
                    style = Type.body, color = Palette.Dim, modifier = Modifier.padding(6.dp),
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to tr("Load"), "B" to tr("Back"))
    }
}

/** The picture kept with a save state; nothing for one without (from before 0.54, or another emulator's). [at] says when the file changed. */
@Composable
fun StatePicture(state: java.io.File, at: Long = 0) {
    val picture by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, state, at) {
        // The picture is written just after its state.
        repeat(3) {
            value = withContext(Dispatchers.IO) {
                runCatching { android.graphics.BitmapFactory.decodeFile(GameSaves.picture(state).path) }.getOrNull()
            }?.asImageBitmap()
            if (value != null || at == 0L) return@produceState
            delay(400)
        }
    }
    picture?.let {
        androidx.compose.foundation.Image(
            it, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(96.dp, 54.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
        )
    }
}
