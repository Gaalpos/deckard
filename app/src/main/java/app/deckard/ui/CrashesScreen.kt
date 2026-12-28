package app.deckard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.Crashes
import app.deckard.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Settings → Deckard → Crash reports: the ones on this device, newest first. */
@Composable
fun CrashesScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    val reports = vm.crashes
    LaunchedEffect(reports.size) { requestFocusWhenReady(first) }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Crash reports"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("When Deckard or a game closes by an error, what happened is kept here. Nothing is sent anywhere: open one to read it, and share it if you want it looked at."),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (reports.isEmpty()) {
                    Text(
                        tr("None: nothing has crashed."), style = Type.body, color = Palette.Text,
                        modifier = Modifier.padding(4.dp).focusRequester(first).focusable(),
                    )
                }
                val at = reports.indexOfFirst { it.file.name == vm.crashReturn }.coerceAtLeast(0)
                reports.forEachIndexed { i, r ->
                    OptionCard(
                        title = r.title, subtitle = r.about,
                        icon = Icons.Rounded.BugReport, showCheck = false,
                        requester = if (i == at) first else null,
                        onClick = { vm.crashReturn = r.file.name; vm.open(Screen.CrashReport(r.file.name)) },
                        trailing = if (r.unread) { { Tag(tr("New")) } } else null,
                    )
                }
            }
        }
        if (reports.isEmpty()) HintBar("B" to tr("Back")) else HintBar("DPad" to tr("Move"), "A" to tr("Open"), "B" to tr("Back"))
    }
}

/** One report: its text, and what to do with it. */
@Composable
fun CrashReportScreen(vm: AppViewModel, name: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val report = remember { vm.crashes.firstOrNull { it.file.name == name } }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (report == null) vm.back() else requestFocusWhenReady(first) }
    if (report == null) return
    val text = remember { Crashes.read(report) }
    LaunchedEffect(Unit) { vm.refreshCrashes() }
    var copied by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) { if (sure) { delay(4_000); sure = false } }
    Column(Modifier.fillMaxSize().background(Palette.Bg).padding(horizontal = 24.dp)) {
        Text(report.title, style = Type.headline, color = Palette.Text, maxLines = 1, modifier = Modifier.padding(top = 16.dp))
        Text(report.about, style = Type.body, color = Palette.Dim, modifier = Modifier.padding(top = 2.dp))
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(tr("Share"), { share(context, text) }, icon = Icons.Rounded.Share, primary = true, requester = first)
            PillButton(if (copied) tr("Copied") else tr("Copy"), {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Deckard", text))
                copied = true
            }, icon = Icons.Rounded.ContentCopy)
            PillButton(if (sure) tr("A again deletes it") else tr("Delete"), {
                if (!sure) sure = true else { Crashes.delete(report); vm.refreshCrashes(); vm.back() }
            }, icon = Icons.Rounded.Delete)
        }
        val down = rememberScrollState()
        var focused by remember { mutableStateOf(false) }
        val shape = RoundedCornerShape(18.dp)
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(shape).background(Palette.Surface)
                .border(2.dp, if (focused) Palette.Accent else Palette.Surface, shape)
                .onFocusChanged { focused = it.isFocused }
                // Up and down read on; up at the top goes back to the buttons.
                .onPreviewKeyEvent { e ->
                    val by = when (e.key) {
                        Key.DirectionDown -> 1
                        Key.DirectionUp -> if (down.value > 0) -1 else return@onPreviewKeyEvent false
                        else -> return@onPreviewKeyEvent false
                    }
                    if (e.type == KeyEventType.KeyDown) scope.launch { down.scrollTo((down.value + by * down.viewportSize / 3).coerceIn(0, down.maxValue)) }
                    true
                }
                .focusable(),
        ) {
            Text(
                text, color = Palette.Text, fontSize = 12.sp, lineHeight = 17.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxSize().verticalScroll(down).horizontalScroll(rememberScrollState()).padding(16.dp),
            )
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Select"), "B" to tr("Back"))
    }
}

private fun share(c: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Deckard: crash report").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { c.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
