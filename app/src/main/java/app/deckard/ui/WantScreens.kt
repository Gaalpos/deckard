package app.deckard.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.deckard.data.RaWeb
import app.deckard.tr

/**
 * retroachievements.org's own sign-in page, once, so Deckard can add games
 * to Want to Play and take them off (the Web API can only read the list).
 * The password goes to the website, never to Deckard: Deckard keeps only
 * the site's cookies, which the hidden page reader then uses.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RaWebSignInScreen(vm: AppViewModel) {
    DisposableEffect(Unit) { onDispose { vm.leftWebSignIn() } }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 8.dp)) {
            Text(tr("Sign in to retroachievements.org"), style = Type.headline, color = Palette.Text)
            Text(
                tr("Once, so Deckard can edit your Want to Play list. Your password goes to retroachievements.org, never to Deckard."),
                style = Type.body, color = Palette.Dim,
            )
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp)),
            factory = { ctx ->
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        private var done = false

                        // Stays on retroachievements.org.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                            !RaWeb.isRaUrl(request.url.toString())

                        override fun onPageFinished(view: WebView, url: String) {
                            if (done) return
                            when {
                                RaWeb.isAuthPage(url) -> view.evaluateJavascript(RaWeb.REMEMBER_ME_JS, null)
                                // The browser check comes first sometimes; it isn't a signed-in page.
                                view.title?.contains("Just a moment") == true -> Unit
                                RaWeb.isRaUrl(url) -> {
                                    // Left the sign-in pages: signed in.
                                    done = true
                                    CookieManager.getInstance().flush()
                                    vm.onWebSignedIn()
                                }
                            }
                        }
                    }
                    loadUrl("${RaWeb.ORIGIN}/login")
                }
            },
            onRelease = { it.destroy() },
        )
        HintBar("B" to tr("Back"))
    }
}
