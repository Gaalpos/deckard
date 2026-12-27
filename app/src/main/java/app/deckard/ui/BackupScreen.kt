package app.deckard.ui

import android.net.Uri
import android.os.Environment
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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.ui.unit.dp
import app.deckard.data.Storage
import app.deckard.tr
import kotlinx.coroutines.delay
import java.io.File

/** Settings → Backups: the folder, automatic backups, play time from other devices, and restoring. */
@Composable
fun BackupScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first); vm.listBackups(); vm.refreshOthers() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let { Storage.treeUriToPath(it) }?.let { vm.chooseBackupDir(it) }
    }
    var confirm by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(confirm) { if (confirm != null) { delay(4_000); confirm = null } }
    val dir = vm.backupDir
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Backups"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("Settings, collections, controls and play time, in one file. Pick a folder Syncthing syncs and your other devices' play time counts here too. Sign-in keys are never written: sign in again after a restore."),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BackupLabel(tr("Folder"))
                val root = Environment.getExternalStorageDirectory()
                val choices = listOfNotNull(
                    File(root, "Deckard").takeIf { it.isDirectory }?.let { File(it, "data").path to tr("In Deckard's folder (the one Syncthing shares)") },
                    File(root, "Download/Deckard").path to tr("Easy to find and copy off"),
                ).let { c -> if (dir != null && c.none { it.first == dir }) listOf(dir to tr("Chosen folder")) + c else c }
                choices.forEachIndexed { i, (path, about) ->
                    OptionCard(
                        title = Storage.pretty(path), subtitle = about, icon = Icons.Rounded.Folder,
                        selected = path == dir, onClick = { vm.chooseBackupDir(path) },
                        requester = if (i == 0) first else null,
                    )
                }
                OptionCard(
                    title = tr("Choose another folder"), subtitle = tr("Internal storage or an SD card"),
                    icon = Icons.Rounded.CreateNewFolder, showCheck = false,
                    onClick = { runCatching { picker.launch(null) } },
                )
                if (dir != null) {
                    BackupLabel(tr("Backing up"))
                    OptionCard(
                        title = tr("Back up now"),
                        subtitle = vm.backupMessage ?: if (vm.backupLast > 0) tr("Last one {0}", since(vm.backupLast)) else tr("None yet"),
                        icon = Icons.Rounded.Backup, showCheck = false,
                        onClick = { vm.backupNow() },
                    )
                    OptionCard(
                        title = tr("Automatic backups"),
                        subtitle = if (vm.backupAuto) tr("After each game and when settings change · the newest 10 are kept") else tr("Only when you back up yourself"),
                        icon = Icons.Rounded.Schedule, showCheck = false,
                        onClick = { vm.toggleBackupAuto() },
                        trailing = { Tag(if (vm.backupAuto) tr("On") else tr("Off"), if (vm.backupAuto) Palette.Accent else Palette.Dim) },
                    )
                    OptionCard(
                        title = tr("Play time from other devices"),
                        subtitle = when {
                            !vm.backupSyncPlay -> tr("Only this device's")
                            vm.otherDevices.isEmpty() -> tr("None found yet: their backups show up in this folder")
                            else -> tr("Counting ") + vm.otherDevices.values.joinToString(", ")
                        },
                        icon = Icons.Rounded.Sync, showCheck = false,
                        onClick = { vm.toggleBackupSyncPlay() },
                        trailing = { Tag(if (vm.backupSyncPlay) tr("On") else tr("Off"), if (vm.backupSyncPlay) Palette.Accent else Palette.Dim) },
                    )
                    BackupLabel(tr("Restore"))
                    if (vm.backups.isEmpty()) Text(tr("No backups in this folder yet."), style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 6.dp))
                    vm.backups.take(12).forEach { b ->
                        val mine = b.deviceId == vm.deviceId
                        val asking = confirm == b.file
                        OptionCard(
                            title = if (mine) tr("This device") else b.device,
                            subtitle = if (asking) tr("Press A again: its settings and collections replace these, then Deckard restarts")
                            else since(b.made).replaceFirstChar { it.uppercase() } + " · " + gameCount(b.games) + tr(" played"),
                            icon = if (mine) Icons.Rounded.Restore else Icons.Rounded.Devices, showCheck = false,
                            onClick = { if (asking) { confirm = null; vm.restoreBackup(b) } else confirm = b.file },
                            trailing = { if (!mine) Tag(tr("Other device"), Palette.Dim) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to tr("Select"), "B" to tr("Back"))
    }
}

@Composable
private fun BackupLabel(title: String) {
    Text(title.uppercase(), style = Type.label, color = Palette.Accent, modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp))
}

/** "just now", "12 min ago", "3 h ago", "2 days ago". */
private fun since(millis: Long): String {
    val m = (System.currentTimeMillis() - millis) / 60_000
    return when {
        m < 1 -> tr("just now")
        m < 60 -> tr("{0} min ago", m)
        m < 24 * 60 -> tr("{0} h ago", m / 60)
        m < 48 * 60 -> tr("yesterday")
        else -> tr("{0} days ago", m / (24 * 60))
    }
}
