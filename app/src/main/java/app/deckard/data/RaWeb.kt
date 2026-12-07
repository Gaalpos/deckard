package app.deckard.data

import android.webkit.JavascriptInterface

/**
 * What only retroachievements.org's game page has (series, hubs, similar
 * games, time to beat): the Web API doesn't return it. A hidden WebView
 * opens the public game page and runs [gamePageScript], which reads the
 * page's embedded data and reports it through DeckardBridge. No sign-in.
 * When the site shows its browser check instead, the script reports
 * [WAIT] and the reader waits for the real page until it times out.
 */
object RaWeb {
    const val ORIGIN = "https://retroachievements.org"

    /** What the script reports on a page without game data (the browser check): keep waiting. */
    const val WAIT = "__wait"

    /**
     * Reads a game page's embedded data (the website's Inertia page props:
     * GameShowPagePropsData): series hub, other hubs, similar games and time
     * to beat. Then, from the same page, fetches the series' games from the
     * website's public hub list. Reports JSON through
     * DeckardBridge.data(nonce, json), or "" on failure.
     */
    fun gamePageScript(nonce: String): String {
        return """
        (async function () {
          try {
            var raw = null;
            var app = document.getElementById('app');
            if (app) raw = app.getAttribute('data-page');
            if (!raw) { var s = document.querySelector('script[data-page]'); raw = s && s.textContent; }
            // Cloudflare's browser check comes first; it reloads into the real page.
            if (!raw) { DeckardBridge.data('$nonce', '$WAIT'); return; }
            var p = JSON.parse(raw).props || {};
            var hub = function (h) { return { id: h.id, title: h.title || '', games: h.gameCount || 0 }; };
            var game = function (g) {
              return { id: g.id, title: g.title || '', badgeUrl: g.badgeUrl || null,
                       system: (g.system && g.system.name) || null,
                       achievements: g.achievementsPublished || 0, points: g.pointsTotal || 0 };
            };
            var g0 = p.game || {};
            var out = {
              timeToBeat: g0.medianTimeToBeat || null,
              timeToBeatHardcore: g0.medianTimeToBeatHardcore || null,
              series: p.seriesHub && p.seriesHub.hub
                ? { id: p.seriesHub.hub.id, title: p.seriesHub.hub.title || '', games: p.seriesHub.totalGameCount || 0 }
                : null,
              hubs: (p.hubs || []).map(hub),
              similar: (p.similarGames || []).map(game)
            };
            if (out.series) {
              // The website's own hub list (what /hub/{id} pages use): public, no sign-in.
              var list = [];
              for (var page = 1; page <= 3; page++) {
                var r = await fetch('/internal-api/hub/' + out.series.id + '/games?sort=releasedAt&page%5Bsize%5D=200&page%5Bnumber%5D=' + page, {
                  credentials: 'same-origin',
                  headers: { 'Accept': 'application/json', 'X-Requested-With': 'XMLHttpRequest' }
                });
                if (!r.ok) { out.seriesStatus = r.status; break; }
                var j = await r.json();
                (j.items || []).forEach(function (e) {
                  var g = e.game || {};
                  list.push({ id: g.id, title: g.title || '', badgeUrl: g.badgeUrl || null,
                              system: (g.system && g.system.name) || null,
                              achievements: g.achievementsPublished || 0, points: g.pointsTotal || 0,
                              released: g.releasedAt || null, beat: (g.medianTimeToBeatHardcore === undefined) ? null : ((g.timesBeatenHardcore || 0) >= 5 ? (g.medianTimeToBeatHardcore || 0) : 0) });
                });
                if (!j.lastPage || page >= j.lastPage) break;
              }
              if (!out.seriesStatus) out.seriesGames = list;
            }
            DeckardBridge.data('$nonce', JSON.stringify(out));
          } catch (e) {
            DeckardBridge.data('$nonce', '');
          }
        })();
        """
    }
}

/** Receives results from the hidden WebView's script. */
class WebBridge(private val onData: (nonce: String, json: String) -> Unit) {
    @JavascriptInterface
    fun data(nonce: String, json: String) = onData(nonce, json)
}
