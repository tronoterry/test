package com.huntertraffic.cams.ui

import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.view.View
import android.view.ViewGroup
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
    onFrameSize: (Int, Int) -> Unit = { _, _ -> },
) {
    val latestOnUpdated by rememberUpdatedState(onUpdated)
    val latestOnFrameSize by rememberUpdatedState(onFrameSize)
    val html = remember(url, refreshMs, fit) { cameraHtml(url, refreshMs, fit) }
    val webViewRef = remember { arrayOfNulls<WebView>(1) }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(AColor.rgb(34, 34, 34))
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    webViewClient = WebViewClient()
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = false
                        // Cache-busting query string makes every frame a fresh request; normal cache mode
                        // lets the <img> reuse the bytes the preloader just fetched.
                        cacheMode = WebSettings.LOAD_DEFAULT
                        loadsImagesAutomatically = true
                        blockNetworkImage = false
                        // Lay the page out at the view's real size (no 980px "desktop" viewport).
                        useWideViewPort = false
                        loadWithOverviewMode = false
                        setSupportZoom(zoomable)
                        builtInZoomControls = zoomable
                        displayZoomControls = false
                    }
                    if (!zoomable) {
                        // Thumbnails: taps/scrolls are handled by the Compose overlay above.
                        setOnTouchListener { _, _ -> true }
                        isFocusable = false
                        isFocusableInTouchMode = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                        // Render into its own GPU layer so it moves in lock-step with the scrolling list
                        // instead of lagging/flickering behind it.
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    }
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun loaded(at: Double, w: Int, h: Int) {
                            post {
                                latestOnUpdated(at.toLong())
                                latestOnFrameSize(w, h)
                            }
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
  html, body { margin:0; padding:0; background:#222; overflow:hidden; }
  /* Pin everything to the viewport so sizing never depends on body height. */
  #frame { position:fixed; left:0; top:0; width:100vw; height:100vh; }
  #frame img { position:absolute; left:0; top:0; width:100%; height:100%; object-fit:$objectFit; display:block; }
  #msg { position:fixed; left:0; top:0; width:100vw; height:100vh; display:flex; align-items:center;
         justify-content:center; color:#bbb; font:14px sans-serif; text-align:center; padding:12px;
         box-sizing:border-box; }
</style></head>
<body>
<div id="frame"></div>
<div id="msg">Loading camera...</div>
<script>
  var URL_ = $jsUrl, frame = document.getElementById('frame'), msg = document.getElementById('msg'),
      shown = false, fails = 0, busy = false;
  function load() {
    if (busy) return;
    busy = true;
    var n = new Image();
    n.alt = '';
    n.onload = function () {
      busy = false; fails = 0; shown = true;
      // Show the element that already holds the downloaded frame (no second request).
      while (frame.firstChild) frame.removeChild(frame.firstChild);
      frame.appendChild(n);
      msg.style.display = 'none';
      if (window.App) App.loaded(Date.now(), n.naturalWidth, n.naturalHeight);
    };
    n.onerror = function () {
      busy = false; fails++;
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
