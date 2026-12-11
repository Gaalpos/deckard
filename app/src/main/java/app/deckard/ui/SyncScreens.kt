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
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Settings → Sync: Syncthing-Fork, Sync around play, folder status, save conflicts. */
@Composable
fun SyncSection(vm: AppViewModel, firstRequester: androidx.compose.ui.focus.FocusRequester? = null) {
    LaunchedEffect(Unit) { vm.refreshSync() }
    val version = vm.syncInstalled
    OptionCard(
        title = if (version != null) "Syncthing-Fork" else "Get Syncthing-Fork",
        subtitle = if (version != null) "Version $version · press A to open it"
        else "Syncs your saves between devices. Opens its F-Droid page",
        icon = Icons.Rounded.Sync, showCheck = false,
        onClick = { vm.openSyncthing() },
        requester = firstRequester,
    )
    if (version == null) return

    OptionCard(
        title = "Sync around play",
        subtitle = if (vm.syncAroundPlay)
            "Runs Syncthing while you play, then hands it back. In Syncthing-Fork: Settings → Behaviour → Service Control by Broadcast"
        else "Off: Syncthing follows its own settings",
        icon = Icons.Rounded.PlayArrow, showCheck = false,
        onClick = { vm.toggleSyncAroundPlay() },
        onDefault = { if (!vm.syncAroundPlay) vm.toggleSyncAroundPlay() },
        trailing = { Tag(if (vm.syncAroundPlay) "On" else "Off", default = vm.syncAroundPlay) },
    )

    if (vm.conflictCount > 0) {
        OptionCard(
            title = if (vm.conflictCount == 1) "1 save conflict" else "${vm.conflictCount} save conflicts",
            subtitle = "Two devices changed the same save · press A to choose",
            icon = Icons.Rounded.SyncProblem, showCheck = false,
            onClick = { vm.openConflicts() },
            trailing = { Tag("Choose", Palette.Error) },
        )
    }

    var confirmForget by remember { mutableStateOf(false) }
    LaunchedEffect(confirmForget) { if (confirmForget) { delay(4_000); confirmForget = false } }
    if (!vm.syncHasKey) {
        OptionCard(
            title = "Show sync status",
            subtitle = "Needs Syncthing's API key, copied once from its web GUI",
            icon = Icons.Rounded.Key, showCheck = false,
            onClick = { vm.open(Screen.SyncKey) },
        )
        return
    }
    val folders = vm.syncFolders
    OptionCard(
        title = when {
            folders == null -> "Syncthing isn't running"
            folders.isEmpty() -> "No folders shared yet"
            folders.all { it.second?.upToDate == true || it.first.paused } -> "Everything is up to date"
            else -> "${folders.count { it.second?.upToDate != true && !it.first.paused }} of ${folders.size} folders syncing"
        },
        subtitle = if (folders == null) "Open Syncthing-Fork, then press A to check again" else "Press A to refresh",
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
                title = "Not shared yet: $label",
                subtitle = path.replace("/storage/emulated/0/", "") + " · add it as a folder in Syncthing-Fork",
                icon = Icons.Rounded.FolderOff, showCheck = false,
                onClick = { vm.openSyncthing() },
            )
        }
    }
    OptionCard(
        title = "Syncthing API key",
        subtitle = if (confirmForget) "Press A again to forget it" else "Saved · press A to forget it",
        icon = Icons.Rounded.Key, showCheck = false,
        onClick = { if (confirmForget) { confirmForget = false; vm.forgetSyncKey() } else confirmForget = true },
    )
}

private fun statusText(f: SyncFolder, st: SyncStatus?): String = when {
    f.paused -> "Paused"
    st == null -> "Status unknown"
    st.error != null -> "Error: ${st.error}"
    st.state == "scanning" -> "Scanning"
    st.state.startsWith("sync") -> "Syncing ${st.percent}%"
    st.upToDate -> "Up to date"
    st.needBytes > 0 -> "${st.percent}% · waiting for other devices"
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
                Text("Sync status", style = Type.headline, color = Palette.Text)
                Text(
                    "Deckard reads the status from Syncthing on this device. In Syncthing-Fork, open the web GUI, " +
                        "then Actions → Settings → General, copy the API key and paste it here. " +
                        "It stays on this device.",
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
                        if (vm.syncBusy) "Checking…" else "Connect",
                        { vm.saveSyncKey(key) { vm.back() } },
                        icon = Icons.Rounded.Key, primary = true,
                        enabled = !vm.syncBusy && key.isNotBlank(),
                    )
                    PillButton("Open Syncthing-Fork", { vm.openSyncthing() })
                    if (vm.syncBusy) ExpressiveLoading(32.dp)
                }
            }
        }
        HintBar("DPad" to "Move", "A" to "Select", "B" to "Back")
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
            Text(if (beforePlay) "Which save should this game use?" else "Save conflicts", style = Type.headline, color = Palette.Text)
            Text(
                "Two devices changed the same save before they synced, so Syncthing kept both. " +
                    "Pick the one to keep; the other goes to Deckard/backups, not the trash.",
                style = Type.body, color = Palette.Dim,
            )
            vm.syncError?.let { Text(it, style = Type.body, color = Palette.Error) }
            vm.conflicts.forEachIndexed { ci, c ->
                ConflictGroup(c, vm.syncDevices, if (ci == 0) first else null) { vm.resolveConflict(c, it) }
            }
            if (vm.conflicts.isEmpty()) Text("No conflicts left.", style = Type.body, color = Palette.Dim)
            PillButton(if (beforePlay) "Play without choosing" else "Done", { vm.finishConflicts(play = beforePlay) })
        }
        HintBar("A" to "Keep this one", "B" to "Back")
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
            title = if (v.device == null) "In use on this device" else "From ${devices[v.device] ?: "device ${v.device}"}",
            subtitle = "Saved ${when_(v)} · ${size(v.size)}" + if (v.modified == newest) " · newest" else "",
            icon = if (v.device == null) Icons.Rounded.PhoneAndroid else Icons.Rounded.Devices,
            showCheck = false,
            requester = if (i == 0) requester else null,
            onClick = { onKeep(v.file) },
        )
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)
private fun when_(v: SaveVersion) = Instant.ofEpochMilli(v.modified).atZone(ZoneId.systemDefault()).format(dateFormat)
private fun size(b: Long) = when {
    b >= 1_048_576 -> "%.1f MB".format(Locale.US, b / 1_048_576.0)
    b >= 1024 -> "${b / 1024} KB"
    else -> "$b bytes"
}
