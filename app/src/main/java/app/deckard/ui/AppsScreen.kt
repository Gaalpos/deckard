package app.deckard.ui

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app on the device that can be opened: its name, icon and the activity that opens it. */
class DeviceApp(val label: String, val component: ComponentName, val icon: ImageBitmap?)

/** Every app with a launcher icon, A to Z, Deckard left out. Slow: not on the main thread. */
fun deviceApps(context: Context): List<DeviceApp> {
    val pm = context.packageManager
    val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val px = (64 * context.resources.displayMetrics.density).toInt()
    return pm.queryIntentActivities(main, PackageManager.ResolveInfoFlags.of(0))
        .filter { it.activityInfo.packageName != context.packageName }
        .map { r ->
            val icon = runCatching { r.loadIcon(pm).toBitmap(px, px).asImageBitmap() }.getOrNull()
            DeviceApp(r.loadLabel(pm).toString(), ComponentName(r.activityInfo.packageName, r.activityInfo.name), icon)
        }
        .distinctBy { it.component }
        .sortedBy { it.label.lowercase() }
}

/** Opens [app] the way a launcher does. */
fun openDeviceApp(context: Context, app: DeviceApp) = runCatching {
    context.startActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
    )
}

/** Android's App info page for [app]. */
fun openAppInfo(context: Context, app: DeviceApp) = runCatching {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.component.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** Whether Deckard is the device's home app (what the Home button opens). */
fun isHomeApp(context: Context): Boolean {
    context.getSystemService(RoleManager::class.java)?.let { rm ->
        if (rm.isRoleAvailable(RoleManager.ROLE_HOME)) return rm.isRoleHeld(RoleManager.ROLE_HOME)
    }
    val home = context.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
    return home?.activityInfo?.packageName == context.packageName
}

/**
 * Asks to make Deckard the home app: Android's own question when it offers
 * one, else its Default apps page (also where it can be changed back).
 */
@Composable
fun rememberHomeAppRequest(onDone: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onDone() }
    return remember(launcher) {
        {
            val rm = context.getSystemService(RoleManager::class.java)
            val asked = rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME) &&
                runCatching { launcher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME)) }.isSuccess
            if (!asked) runCatching {
                context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }
}

/** The device's apps (Android's own and the ones installed), and making Deckard the home app. */
@Composable
fun AppsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val apps by produceState<List<DeviceApp>?>(null, vm.resumeTick) {
        value = withContext(Dispatchers.IO) { deviceApps(context) }
    }
    var home by remember { mutableStateOf(isHomeApp(context)) }
    LaunchedEffect(vm.resumeTick) { home = isHomeApp(context) }
    val askHome = rememberHomeAppRequest { home = isHomeApp(context) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { vm.appsFocus = null } }

    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
            Text(tr("Apps"), style = Type.headline, color = Palette.Text)
            Text(
                apps?.let { tr("{0} apps on this device", it.size) } ?: tr("Looking at this device's apps…"),
                style = Type.body, color = Palette.Dim,
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(124.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "home") {
                FocusCard(
                    onClick = askHome,
                    modifier = Modifier.fillMaxWidth().focusRequester(first),
                    lift = 1.012f,
                    onFocus = { vm.appsFocus = null },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Palette.SurfaceHi),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Home, null, tint = Palette.Accent) }
                        Column(Modifier.weight(1f)) {
                            Text(tr("Home app"), color = Palette.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                if (home) tr("Deckard is the home app: the Home button opens it · A to change")
                                else tr("A makes Deckard the home app, so the Home button opens it"),
                                style = Type.label, color = Palette.Dim,
                            )
                        }
                        if (home) Tag("Deckard") else Tag(tr("Other"), Palette.Dim)
                    }
                }
            }
            itemsIndexed(apps.orEmpty(), key = { _, a -> a.component.flattenToString() }) { _, app ->
                FocusCard(
                    onClick = { openDeviceApp(context, app) },
                    padding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                    onFocus = { vm.appsFocus = app },
                ) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        app.icon?.let { Image(it, null, Modifier.size(52.dp)) } ?: Box(Modifier.size(52.dp))
                        Text(
                            app.label, color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            // Always two lines tall, so every card is the same size whatever the name's length.
                            lineHeight = 17.sp, minLines = 2,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
        HintBar("A" to tr("Open"), "Y" to tr("App info"), "B" to tr("Back"))
    }
}
