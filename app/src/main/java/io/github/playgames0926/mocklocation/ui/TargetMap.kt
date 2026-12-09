package io.github.playgames0926.mocklocation.ui

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.playgames0926.mocklocation.coordinate.Coordinate
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** Free, key-less vector style; the map data comes from OpenStreetMap. */
private const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val TARGET_SOURCE_ID = "target-source"
private const val TARGET_LAYER_ID = "target-layer"
private const val FOCUS_ZOOM = 15.0
private const val TARGET_RADIUS = 8f
private const val TARGET_STROKE_WIDTH = 2f

/**
 * A camera move asked for by the screen (after typing a coordinate). A plain class, not a data class,
 * so asking twice for the same point still counts as two requests.
 */
class CameraFocusRequest(val coordinate: Coordinate)

/** Holds the map between recompositions; the style loads asynchronously, so updates wait for it. */
private class TargetMapController {
    var map: MapLibreMap? = null
    var style: Style? = null
    var shownTarget: Coordinate? = null
    var appliedFocusRequest: CameraFocusRequest? = null

    fun showTarget(target: Coordinate?) {
        val source = style?.getSourceAs<GeoJsonSource>(TARGET_SOURCE_ID) ?: return
        if (target == shownTarget) return
        shownTarget = target
        if (target == null) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        } else {
            source.setGeoJson(Point.fromLngLat(target.longitude, target.latitude))
        }
    }

    fun applyFocus(request: CameraFocusRequest?) {
        val currentMap = map ?: return
        if (request == null || request === appliedFocusRequest) return
        appliedFocusRequest = request
        val latLng = LatLng(request.coordinate.latitude, request.coordinate.longitude)
        currentMap.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, FOCUS_ZOOM))
    }
}

@Composable
fun TargetMap(
    target: Coordinate?,
    focusRequest: CameraFocusRequest?,
    onPick: (Coordinate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val controller = remember { TargetMapController() }
    // The map callbacks below are registered once, so they must read the latest values, not the first ones.
    val currentOnPick by rememberUpdatedState(onPick)
    val currentTarget by rememberUpdatedState(target)
    val currentFocusRequest by rememberUpdatedState(focusRequest)
    val mapView = remember {
        MapLibre.getInstance(context)
        MapView(context).apply { onCreate(null) }
    }

    MapViewLifecycle(mapView)

    AndroidView(
        modifier = modifier,
        factory = {
            mapView.getMapAsync { map ->
                controller.map = map
                map.addOnMapClickListener { latLng ->
                    currentOnPick(Coordinate(latLng.latitude, latLng.longitude))
                    true
                }
                map.setStyle(Style.Builder().fromUri(MAP_STYLE_URL)) { style ->
                    style.addSource(GeoJsonSource(TARGET_SOURCE_ID))
                    style.addLayer(
                        CircleLayer(TARGET_LAYER_ID, TARGET_SOURCE_ID).withProperties(
                            PropertyFactory.circleRadius(TARGET_RADIUS),
                            PropertyFactory.circleColor(Color.RED),
                            PropertyFactory.circleStrokeColor(Color.WHITE),
                            PropertyFactory.circleStrokeWidth(TARGET_STROKE_WIDTH),
                        ),
                    )
                    controller.style = style
                    controller.showTarget(currentTarget)
                    controller.applyFocus(currentFocusRequest)
                }
            }
            mapView
        },
        update = {
            controller.showTarget(target)
            controller.applyFocus(focusRequest)
        },
    )
}

/** MapView requires its host to forward lifecycle calls (MapLibre's MapView contract). [推論] Skipping them leaks native resources. */
@Composable
private fun MapViewLifecycle(mapView: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }
}
