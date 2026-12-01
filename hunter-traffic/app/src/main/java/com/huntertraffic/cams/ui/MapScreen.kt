package com.huntertraffic.cams.ui

import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.huntertraffic.cams.R
import com.huntertraffic.cams.data.Camera
import com.huntertraffic.cams.data.HunterArea
import com.huntertraffic.cams.data.TrafficEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

@Composable
fun MapScreen(
    cameras: List<Camera>,
    events: List<TrafficEvent>,
    onOpenCamera: (Camera) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val map = remember {
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
            controller.setZoom(10.0)
            controller.setCenter(GeoPoint(HunterArea.CENTRE_LAT, HunterArea.CENTRE_LON))
            minZoomLevel = 7.0
        }
    }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        map.onResume()
        onDispose {
            lifecycle.removeObserver(obs)
            map.onPause()
        }
    }

    fun tinted(res: Int, colour: Int): Drawable {
        val d = DrawableCompat.wrap(ContextCompat.getDrawable(ctx, res)!!.mutate())
        DrawableCompat.setTint(d, colour)
        return d
    }

    AndroidView(
        factory = { map },
        modifier = modifier,
        update = { mv ->
            mv.overlays.clear()
            events.filter { !it.lat.isNaN() && !it.lon.isNaN() }.forEach { e ->
                mv.overlays += Marker(mv).apply {
                    position = GeoPoint(e.lat, e.lon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = tinted(R.drawable.ic_marker_alert, e.kind.colour().toArgb())
                    title = e.category
                    snippet = listOf(e.suburb, e.road, e.headline).filter { it.isNotBlank() }.joinToString("<br/>")
                }
            }
            cameras.forEach { cam ->
                mv.overlays += Marker(mv).apply {
                    position = GeoPoint(cam.lat, cam.lon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = tinted(R.drawable.ic_marker_camera, 0xFF00658E.toInt())
                    title = cam.title
                    setOnMarkerClickListener { _, _ -> onOpenCamera(cam); true }
                }
            }
            mv.invalidate()
        },
    )
}
