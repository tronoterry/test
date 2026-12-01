package com.huntertraffic.cams.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.huntertraffic.cams.data.LiveTrafficApi
import kotlinx.coroutines.delay

private data class Frame(val bitmap: Bitmap, val at: Long)

private object ImageCache {
    val cache = object : LruCache<String, Frame>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Frame) = value.bitmap.byteCount
    }
}

/**
 * Shows the latest frame for a camera and re-downloads it every [refreshMs].
 * [reloadKey] can be bumped to force an immediate reload.
 */
@Composable
fun CameraImage(
    url: String,
    modifier: Modifier = Modifier,
    refreshMs: Long = 60_000,
    reloadKey: Int = 0,
    contentScale: ContentScale = ContentScale.Crop,
    onUpdated: (Long) -> Unit = {},
) {
    var frame by remember(url) { mutableStateOf(ImageCache.cache.get(url)) }
    var error by remember(url) { mutableStateOf<String?>(null) }

    LaunchedEffect(url, reloadKey) {
        frame?.let { onUpdated(it.at) }
        var force = reloadKey > 0
        while (true) {
            val cached = ImageCache.cache.get(url)
            val stale = force || cached == null || System.currentTimeMillis() - cached.at > refreshMs / 2
            force = false
            if (stale) {
                try {
                    val bmp = LiveTrafficApi.fetchCameraImage(url)
                    val f = Frame(bmp, System.currentTimeMillis())
                    ImageCache.cache.put(url, f)
                    frame = f
                    error = null
                    onUpdated(f.at)
                } catch (e: LiveTrafficApi.NotAnImageException) {
                    error = "Camera temporarily unavailable"
                } catch (e: Exception) {
                    error = "Can't reach camera"
                }
            } else {
                frame = cached
            }
            delay(if (error != null && frame == null) 20_000 else refreshMs)
        }
    }

    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val f = frame
        when {
            f != null -> Image(
                bitmap = f.bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
            error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
                Icon(Icons.Outlined.VideocamOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    error!!, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> CircularProgressIndicator(Modifier.padding(16.dp))
        }
    }
}
