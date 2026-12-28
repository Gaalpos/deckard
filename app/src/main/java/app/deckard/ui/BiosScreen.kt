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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.deckard.data.Bios
import app.deckard.data.BiosFile
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Settings → Emulation → BIOS files: which ones are there, and adding one. */
@Composable
fun BiosScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    // Looked at again after adding one, and on coming back to Deckard.
    var added by remember { mutableIntStateOf(0) }
    val dir = remember { Bios.dir }
    val groups = remember(added, vm.resumeTick) {
        Bios.Group.entries.map { g -> g to Bios.files(g).map { it to it.state(dir) } }
    }
    var note by remember { mutableStateOf<String?>(null) }
    // By name: Android may stop Deckard while its file picker is open.
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val f = groups.flatMap { it.second }.firstOrNull { it.first.name == picking }?.first
        picking = null
        if (uri != null && f != null) scope.launch {
            note = withContext(Dispatchers.IO) { Bios.add(context, f, uri) } ?: tr("{0} is in place.", f.name)
            added++
        }
    }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("BIOS files"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            note ?: tr("Files from the consoles themselves, which Deckard can't include. They go in {0}; A adds one from anywhere and gives it the right name.", dir.path),
            style = Type.body, color = if (note != null) Palette.Accent else Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                groups.forEachIndexed { g, (group, files) ->
                    Section(
                        when (group) {
                            Bios.Group.Needed -> tr("Needed to play")
                            Bios.Group.SnesChips -> tr("SNES games with an extra chip")
                            Bios.Group.Optional -> tr("Optional")
                        },
                    )
                    files.forEachIndexed { i, (f, state) ->
                        OptionCard(
                            title = f.file(dir)?.name ?: f.name,
                            subtitle = if (state == BiosFile.State.Wrong) tr("Not the right file: it should be {0} bytes", f.size) else f.about,
                            icon = Icons.Rounded.Memory, showCheck = false,
                            requester = if (g == 0 && i == 0) first else null,
                            onClick = {
                                picking = f.name
                                note = null
                                runCatching { picker.launch(arrayOf("*/*")) }
                            },
                            trailing = {
                                when (state) {
                                    BiosFile.State.Found -> Tag(tr("Found"), Palette.Accent)
                                    BiosFile.State.Missing -> Tag(if (group == Bios.Group.Optional) tr("Not added") else tr("Missing"), Palette.Dim)
                                    BiosFile.State.Wrong -> Tag(tr("Wrong file"), Palette.Text)
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to tr("Choose a file"), "B" to tr("Back"))
    }
}
