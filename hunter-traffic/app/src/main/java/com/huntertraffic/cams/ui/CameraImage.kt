package com.huntertraffic.cams.ui

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

/**
 * Shows the latest frame of a Live Traffic NSW camera.
 *
 * The camera server only returns the JPEG to genuine web browsers (anything else gets an HTML
 * "temporarily unavailable" page), so the frame is loaded by Android's system WebView — the same
 * Chromium engine as the phone's browser — rather than by a plain HTTP client.
 *
 * The image is re-requested every [refreshMs]; bump [reloadKey] to force an immediate reload.
 * [zoomable] enables pinch / double-tap zoom (used on the full-screen view).
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun CameraImage(
    url: String,
    modifier: Modifier = Modifier,
    refreshMs: Long = 60_000,
    reloadKey: Int = 0,
    fit: Boolean = false,
    zoomable: Boolean = false,
    onUpdated: (Long) -> Unit = {},
) {
    val latestOnUpdated by rememberUpdatedState(onUpdated)
    val html = remember(url, refreshMs, fit) { cameraHtml(url, refreshMs, fit) }
    val webViewRef = remember { arrayOfNulls<WebView>(1) }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AColor.rgb(34, 34, 34))
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    webViewClient = WebViewClient()
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = false
                        cacheMode = WebSettings.LOAD_NO_CACHE
                        loadsImagesAutomatically = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        setSupportZoom(zoomable)
                        builtInZoomControls = zoomable
                        displayZoomControls = false
                    }
                    if (!zoomable) {
                        // Grid thumbnails: let the Compose card underneath handle taps/scrolling.
                        setOnTouchListener { _, _ -> true }
                        isFocusable = false
                    }
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun loaded(at: Double) {
                            post { latestOnUpdated(at.toLong()) }
                        }
                    }, "App")
                    tag = html
                    loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                    webViewRef[0] = this
                }
            },
            update = { wv ->
                if (wv.tag != html) {
                    wv.tag = html
                    wv.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                }
            },
            onRelease = { wv ->
                if (webViewRef[0] === wv) webViewRef[0] = null
                wv.stopLoading()
                wv.removeJavascriptInterface("App")
                wv.destroy()
            },
        )
    }

    // Manual refresh: ask the page to fetch a fresh frame now.
    LaunchedEffect(reloadKey) {
        if (reloadKey > 0) webViewRef[0]?.evaluateJavascript("load()", null)
    }
}

private fun cameraHtml(url: String, refreshMs: Long, fit: Boolean): String {
    val jsUrl = JSONObject.quote(url)
    val objectFit = if (fit) "contain" else "cover"
    return """
<!doctype html>
<html><head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=5, user-scalable=yes">
<style>
  html, body { margin:0; padding:0; width:100%; height:100%; background:#222; overflow:hidden; }
  img { width:100%; height:100%; object-fit:$objectFit; display:none; }
  #msg { position:absolute; inset:0; display:flex; align-items:center; justify-content:center;
         color:#bbb; font:14px sans-serif; text-align:center; padding:12px; box-sizing:border-box; }
</style></head>
<body>
<img id="img" alt="">
<div id="msg">Loading camera...</div>
<script>
  var URL_ = $jsUrl, img = document.getElementById('img'), msg = document.getElementById('msg'), shown = false, fails = 0;
  function load() {
    var n = new Image();
    n.onload = function () {
      img.src = n.src; img.style.display = 'block'; msg.style.display = 'none'; shown = true; fails = 0;
      if (window.App) App.loaded(Date.now());
    };
    n.onerror = function () {
      fails++;
      if (!shown) { msg.textContent = 'Camera temporarily unavailable - retrying...'; msg.style.display = 'flex'; }
      if (fails < 3) setTimeout(load, 8000);
    };
    n.src = URL_ + (URL_.indexOf('?') < 0 ? '?' : '&') + 't=' + Date.now();
  }
  load();
  setInterval(load, $refreshMs);
</script>
</body></html>
""".trimIndent()
}
