package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.deckard.data.SaveConflict
import app.deckard.data.SaveVersion
import app.deckard.data.SyncFolder
import app.deckard.data.SyncStatus
import app.deckard.Lang
import app.deckard.tr
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Settings → Sync: Syncthing-Fork, Sync around play, folder status, save conflicts. */
@Composable
fun SyncSection(vm: AppViewModel, firstRequester: androidx.compose.ui.focus.FocusRequester? = null) {
    LaunchedEffect(Unit) { vm.refreshSync() }
    val version = vm.syncInstalled
    OptionCard(
        title = if (version != null) "Syncthing-Fork" else tr("Get Syncthing-Fork"),
        subtitle = if (version != null) tr("Version {0} · press A to open it", version)
        else tr("Syncs your saves between devices. Opens its F-Droid page"),
        icon = Icons.Rounded.Sync, showCheck = false,
        onClick = { vm.openSyncthing() },
        requester = firstRequester,
    )
    if (version == null) return

    OptionCard(
        title = tr("Sync around play"),
        subtitle = if (vm.syncAroundPlay)
            tr("Runs Syncthing while you play, then hands it back. In Syncthing-Fork: Settings → Behaviour → Service Control by Broadcast")
        else tr("Off: Syncthing follows its own settings"),
        icon = Icons.Rounded.PlayArrow, showCheck = false,
        onClick = { vm.toggleSyncAroundPlay() },
        onDefault = { if (!vm.syncAroundPlay) vm.toggleSyncAroundPlay() },
        trailing = { Tag(if (vm.syncAroundPlay) tr("On") else tr("Off"), default = vm.syncAroundPlay) },
    )

    if (vm.conflictCount > 0) {
        OptionCard(
            title = if (vm.conflictCount == 1) tr("1 save conflict") else tr("{0} save conflicts", vm.conflictCount),
            subtitle = tr("Two devices changed the same save · press A to choose"),
            icon = Icons.Rounded.SyncProblem, showCheck = false,
            onClick = { vm.openConflicts() },
            trailing = { Tag(tr("Choose"), Palette.Error) },
        )
    }

    var confirmForget by remember { mutableStateOf(false) }
    LaunchedEffect(confirmForget) { if (confirmForget) { delay(4_000); confirmForget = false } }
    if (!vm.syncHasKey) {
        OptionCard(
            title = tr("Show sync status"),
            subtitle = tr("Needs Syncthing's API key, copied once from its web GUI"),
            icon = Icons.Rounded.Key, showCheck = false,
            onClick = { vm.open(Screen.SyncKey) },
        )
        return
    }
    val folders = vm.syncFolders
    OptionCard(
        title = when {
            folders == null -> tr("Syncthing isn't running")
            folders.isEmpty() -> tr("No folders shared yet")
            folders.all { it.second?.upToDate == true || it.first.paused } -> tr("Everything is up to date")
            else -> tr("{0} of {1} folders syncing", folders.count { it.second?.upToDate != true && !it.first.paused }, folders.size)
        },
        subtitle = if (folders == null) tr("Open Syncthing-Fork, then press A to check again") else tr("Press A to refresh"),
        icon = if (folders != null && folders.all { it.second?.upToDate == true || it.first.paused }) Icons.Rounded.CheckCircle else Icons.Rounded.Sync,
        showCheck = false,
        onClick = { vm.refreshSync() },
    )
    folders?.forEach { (f, st) ->
        OptionCard(
            title = f.label,
            subtitle = statusText(f, st) + " · " + f.path.replace("/storage/emulated/0/", ""),
            icon = Icons.Rounded.Folder, showCheck = false,
            onClick = { vm.refreshSync() },
        )
    }
    if (folders != null) {
        vm.suggestedSyncFolders().filter { !it.third }.forEach { (label, path, _) ->
            OptionCard(
                title = tr("Not shared yet: {0}", label),
                subtitle = path.replace("/storage/emulated/0/", "") + tr(" · add it as a folder in Syncthing-Fork"),
                icon = Icons.Rounded.FolderOff, showCheck = false,
                onClick = { vm.openSyncthing() },
            )
        }
    }
    OptionCard(
        title = tr("Syncthing API key"),
        subtitle = if (confirmForget) tr("Press A again to forget it") else tr("Saved · press A to forget it"),
        icon = Icons.Rounded.Key, showCheck = false,
        onClick = { if (confirmForget) { confirmForget = false; vm.forgetSyncKey() } else confirmForget = true },
    )
}

private fun statusText(f: SyncFolder, st: SyncStatus?): String = when {
    f.paused -> tr("Paused")
    st == null -> tr("Status unknown")
    st.error != null -> "Error: ${st.error}"
    st.state == "scanning" -> tr("Scanning")
    st.state.startsWith("sync") -> tr("Syncing {0}%", st.percent)
    st.upToDate -> tr("Up to date")
    st.needBytes > 0 -> tr("{0}% · waiting for other devices", st.percent)
    else -> st.state.replaceFirstChar { it.uppercase() }
}

/** Settings → Show sync status: paste Syncthing's API key. */
@Composable
fun SyncKeyScreen(vm: AppViewModel) {
    var key by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.clearSyncError() }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Palette.Accent,
        unfocusedBorderColor = Palette.Faint,
        focusedLabelColor = Palette.Accent,
        unfocusedLabelColor = Palette.Dim,
        cursorColor = Palette.Accent,
        focusedTextColor = Palette.Text,
        unfocusedTextColor = Palette.Text,
    )
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr("Sync status"), style = Type.headline, color = Palette.Text)
                Text(
                    tr("Deckard reads the status from Syncthing on this device. In Syncthing-Fork, open the web GUI, then Actions → Settings → General, copy the API key and paste it here. It stays on this device."),
                    style = Type.body, color = Palette.Dim,
                )
                OutlinedTextField(
                    value = key, onValueChange = { key = it },
                    label = { Text("API key") }, singleLine = true,
                    shape = RoundedCornerShape(18.dp), colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                vm.syncError?.let { Text(it, style = Type.body, color = Palette.Error) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton(
                        if (vm.syncBusy) tr("Checking…") else tr("Connect"),
                        { vm.saveSyncKey(key) { vm.back() } },
                        icon = Icons.Rounded.Key, primary = true,
                        enabled = !vm.syncBusy && key.isNotBlank(),
                    )
                    PillButton(tr("Open Syncthing-Fork"), { vm.openSyncthing() })
                    if (vm.syncBusy) ExpressiveLoading(32.dp)
                }
            }
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Select"), "B" to tr("Back"))
    }
}

/** Two versions of a save: pick the one to keep. Before a game, or from Settings. */
@Composable
fun ConflictsScreen(vm: AppViewModel, screen: Screen.Conflicts) {
    val first = remember { FocusRequester() }
    LaunchedEffect(vm.conflicts.size) { if (vm.conflicts.isNotEmpty()) requestFocusWhenReady(first) }
    val beforePlay = screen.path != null
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(if (beforePlay) tr("Which save should this game use?") else tr("Save conflicts"), style = Type.headline, color = Palette.Text)
            Text(
                tr("Two devices changed the same save before they synced, so Syncthing kept both. Pick the one to keep; the other goes to Deckard/backups, not the trash."),
                style = Type.body, color = Palette.Dim,
            )
            vm.syncError?.let { Text(it, style = Type.body, color = Palette.Error) }
            vm.conflicts.forEachIndexed { ci, c ->
                ConflictGroup(c, vm.syncDevices, if (ci == 0) first else null) { vm.resolveConflict(c, it) }
            }
            if (vm.conflicts.isEmpty()) Text(tr("No conflicts left."), style = Type.body, color = Palette.Dim)
            PillButton(if (beforePlay) tr("Play without choosing") else tr("Done"), { vm.finishConflicts(play = beforePlay) })
        }
        HintBar("A" to tr("Keep this one"), "B" to tr("Back"))
    }
}

@Composable
private fun ConflictGroup(c: SaveConflict, devices: Map<String, String>, requester: FocusRequester?, onKeep: (java.io.File) -> Unit) {
    Text(
        "${c.current.nameWithoutExtension} · ${c.kind}",
        style = Type.title, color = Palette.Text, modifier = Modifier.padding(top = 8.dp),
    )
    val newest = c.versions.maxOfOrNull { it.modified }
    c.versions.forEachIndexed { i, v ->
        OptionCard(
            title = if (v.device == null) tr("In use on this device") else tr("From {0}", devices[v.device] ?: tr("device {0}", v.device)),
            subtitle = tr("Saved {0} · {1}", when_(v), size(v.size)) + if (v.modified == newest) tr(" · newest") else "",
            icon = if (v.device == null) Icons.Rounded.PhoneAndroid else Icons.Rounded.Devices,
            showCheck = false,
            requester = if (i == 0) requester else null,
            onClick = { onKeep(v.file) },
        )
    }
}

private val dateFormat = DateTimeFormatter.ofPattern(tr("MMM d, h:mm a"), Lang.locale)
private fun when_(v: SaveVersion) = Instant.ofEpochMilli(v.modified).atZone(ZoneId.systemDefault()).format(dateFormat)
private fun size(b: Long) = when {
    b >= 1_048_576 -> "%.1f MB".format(Lang.locale, b / 1_048_576.0)
    b >= 1024 -> "${b / 1024} KB"
    else -> "$b bytes"
}
