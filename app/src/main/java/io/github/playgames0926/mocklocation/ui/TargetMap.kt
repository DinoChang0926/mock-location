package io.github.playgames0926.mocklocation.ui

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.playgames0926.mocklocation.coordinate.Coordinate
import io.github.playgames0926.mocklocation.memory.MemoryPin
import io.github.playgames0926.mocklocation.memory.PinOnScreen
import io.github.playgames0926.mocklocation.memory.nearestPinOnScreen
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** Free, key-less vector style; the map data comes from OpenStreetMap. */
private const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val TARGET_SOURCE_ID = "target-source"
private const val TARGET_LAYER_ID = "target-layer"
private const val PIN_SOURCE_ID = "memory-pin-source"
private const val PIN_LAYER_ID = "memory-pin-layer"
private const val FOCUS_ZOOM = 15.0
private const val TARGET_RADIUS = 8f
private const val TARGET_STROKE_WIDTH = 2f
private const val PIN_RADIUS = 6f
private const val PIN_STROKE_WIDTH = 1.5f
private const val PIN_COLOR = 0xFF1E63D6.toInt()

/** How far from a pin a tap still counts as tapping it; a fingertip is wider than the 6 dp dot. */
private const val PIN_TAP_RADIUS_DP = 24f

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
    var shownPins: List<MemoryPin>? = null
    var appliedFocusRequest: CameraFocusRequest? = null

    fun showPins(pins: List<MemoryPin>) {
        val source = style?.getSourceAs<GeoJsonSource>(PIN_SOURCE_ID) ?: return
        if (pins == shownPins) return
        shownPins = pins
        source.setGeoJson(
            FeatureCollection.fromFeatures(
                pins.map { pin -> Feature.fromGeometry(Point.fromLngLat(pin.coordinate.longitude, pin.coordinate.latitude)) },
            ),
        )
    }

    /** The pin under a tap, judged on screen so the touch tolerance stays the same at every zoom level. */
    fun pinAt(tap: LatLng, pins: List<MemoryPin>, radiusPixels: Float): MemoryPin? {
        val projection = map?.projection ?: return null
        val tapPoint = projection.toScreenLocation(tap)
        val pinsOnScreen = pins.map { pin ->
            val point = projection.toScreenLocation(LatLng(pin.coordinate.latitude, pin.coordinate.longitude))
            PinOnScreen(pin, point.x, point.y)
        }
        return nearestPinOnScreen(tapPoint.x, tapPoint.y, pinsOnScreen, radiusPixels)
    }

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
    pins: List<MemoryPin>,
    focusRequest: CameraFocusRequest?,
    onPick: (Coordinate) -> Unit,
    onPinPick: (MemoryPin) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val controller = remember { TargetMapController() }
    val pinTapRadiusPixels = with(LocalDensity.current) { PIN_TAP_RADIUS_DP.dp.toPx() }
    // The map callbacks below are registered once, so they must read the latest values, not the first ones.
    val currentOnPick by rememberUpdatedState(onPick)
    val currentOnPinPick by rememberUpdatedState(onPinPick)
    val currentTarget by rememberUpdatedState(target)
    val currentPins by rememberUpdatedState(pins)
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
                    val tappedPin = controller.pinAt(latLng, currentPins, pinTapRadiusPixels)
                    if (tappedPin != null) {
                        currentOnPinPick(tappedPin)
                    } else {
                        currentOnPick(Coordinate(latLng.latitude, latLng.longitude))
                    }
                    true
                }
                map.setStyle(Style.Builder().fromUri(MAP_STYLE_URL)) { style ->
                    // Pins first: [推論] layers added later draw on top, so the target dot covers an overlapping pin.
                    style.addSource(GeoJsonSource(PIN_SOURCE_ID))
                    style.addLayer(
                        CircleLayer(PIN_LAYER_ID, PIN_SOURCE_ID).withProperties(
                            PropertyFactory.circleRadius(PIN_RADIUS),
                            PropertyFactory.circleColor(PIN_COLOR),
                            PropertyFactory.circleStrokeColor(Color.WHITE),
                            PropertyFactory.circleStrokeWidth(PIN_STROKE_WIDTH),
                        ),
                    )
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
                    controller.showPins(currentPins)
                    controller.showTarget(currentTarget)
                    controller.applyFocus(currentFocusRequest)
                }
            }
            mapView
        },
        update = {
            controller.showPins(pins)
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
