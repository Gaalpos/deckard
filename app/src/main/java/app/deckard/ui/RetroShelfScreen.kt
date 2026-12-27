package app.deckard.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.RetroShelf
import app.deckard.tr
import kotlinx.coroutines.delay

/**
 * Settings → Your data → RetroShelf. Not linked: A asks retroshelf for a code, shown
 * big with a QR code for a phone, and the page waits until it's approved. Linked:
 * the handheld's name, sending now, and unlinking.
 */
@Composable
fun RetroShelfScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    LaunchedEffect(vm.rsLink == null, vm.rsCode == null) { requestFocusWhenReady(first) }
    DisposableEffect(Unit) { onDispose { vm.stopRetroShelfLink() } }
    var confirmUnlink by remember { mutableStateOf(false) }
    LaunchedEffect(confirmUnlink) { if (confirmUnlink) { delay(4_000); confirmUnlink = false } }

    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text("RetroShelf", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("Your play time on retroshelf.org: each game you start from Deckard shows on your profile, with how long you played."),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val link = vm.rsLink
                val code = vm.rsCode
                when {
                    link != null -> {
                        OptionCard(
                            title = tr("Linked as ") + (link.deviceName ?: tr("this handheld")),
                            subtitle = when {
                                vm.rsSyncing -> tr("Sending…")
                                vm.rsLastSync.second != null -> tr("Couldn't send: {0} · A to try again", vm.rsLastSync.second)
                                vm.rsQueued > 0 -> tr("{0} waiting to be sent · A sends them now", vm.rsQueued)
                                vm.rsLastSync.first > 0 -> tr("Everything sent · {0}", sentAgo(vm.rsLastSync.first))
                                else -> tr("Games you play from now on are sent when you're back in Deckard")
                            },
                            icon = Icons.Rounded.Sync, showCheck = false, requester = first,
                            onClick = { vm.syncRetroShelf() },
                            trailing = { if (vm.rsQueued > 0) Tag(tr("{0} waiting", vm.rsQueued)) else Tag(tr("Linked")) },
                        )
                        OptionCard(
                            title = if (confirmUnlink) tr("Press A again to unlink") else tr("Unlink"),
                            subtitle = if (confirmUnlink) tr("Deckard stops sending, and retroshelf shows this handheld as removed")
                            else tr("Stop sending play time from this handheld"),
                            icon = Icons.Rounded.LinkOff, showCheck = false,
                            onClick = { if (confirmUnlink) { confirmUnlink = false; vm.unlinkRetroShelf() } else confirmUnlink = true },
                        )
                    }
                    code != null -> LinkCode(code, vm.rsMessage)
                    else -> {
                        OptionCard(
                            title = tr("Link retroshelf"),
                            subtitle = vm.rsMessage ?: tr("A shows a code to approve on your phone or computer · no password on the handheld"),
                            icon = Icons.Rounded.Link, showCheck = false, requester = first,
                            onClick = { vm.startRetroShelfLink() },
                        )
                    }
                }
                Text(
                    tr("Sent for each play: the game's file name and path, its name, system and a fingerprint of the file (files up to 256 MB), when you started and for how long. Time played before linking isn't sent."),
                    style = Type.body, color = Palette.Faint, modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                )
            }
        }
        if (vm.rsCode != null) HintBar("B" to tr("Back"))
        else HintBar("DPad" to tr("Move"), "A" to tr("Choose"), "B" to tr("Back"))
    }
}

/** The code, retroshelf.org/link, and a QR code of the link with the code in it. */
@Composable
private fun LinkCode(code: RetroShelf.DeviceCode, message: String?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Palette.Surface).padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("On your phone or computer, go to"), style = Type.body, color = Palette.Dim)
            Text(code.uri.removePrefix("https://").removePrefix("www."), style = Type.headline, color = Palette.Text)
            Text(tr("and enter"), style = Type.body, color = Palette.Dim)
            Text(
                code.userCode.chunked(3).joinToString(" "),
                style = Type.display.copy(fontSize = 52.sp, lineHeight = 58.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 4.sp),
                color = Palette.Accent,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExpressiveLoading(22.dp)
                Text(message ?: tr("Waiting for you to approve it… or scan the code"), style = Type.body, color = if (message != null) Palette.Error else Palette.Dim)
            }
        }
        QrCode(code.uriComplete, Modifier.size(180.dp))
    }
}

/** A QR code, dark on white with its quiet zone, so phone cameras read it on a dark screen. */
@Composable
private fun QrCode(text: String, modifier: Modifier) {
    val matrix = remember(text) {
        runCatching {
            com.google.zxing.qrcode.QRCodeWriter().encode(
                text, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0,
                mapOf(com.google.zxing.EncodeHintType.MARGIN to 0),
            )
        }.getOrNull()
    } ?: return
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).padding(12.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val cell = size.minDimension / matrix.width
            for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
                if (matrix[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}

private fun sentAgo(ms: Long): String {
    val min = (System.currentTimeMillis() - ms) / 60_000
    return tr("sent ") + when {
        min < 1 -> tr("just now")
        min < 60 -> tr("{0} min ago", min)
        min < 48 * 60 -> tr("{0} h ago", min / 60)
        else -> tr("{0} days ago", min / (24 * 60))
    }
}
