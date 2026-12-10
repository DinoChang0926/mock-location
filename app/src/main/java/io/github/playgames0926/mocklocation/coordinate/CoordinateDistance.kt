package io.github.playgames0926.mocklocation.coordinate

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Mean Earth radius (IUGG); the error against the real ellipsoid is well under 1% at the distances used here. */
private const val EARTH_RADIUS_METERS = 6_371_008.8

/** Great-circle distance by the haversine formula, valid across the date line and near the poles. */
fun distanceInMeters(first: Coordinate, second: Coordinate): Double {
    val firstLatitude = Math.toRadians(first.latitude)
    val secondLatitude = Math.toRadians(second.latitude)
    val latitudeDelta = secondLatitude - firstLatitude
    val longitudeDelta = Math.toRadians(second.longitude - first.longitude)
    val halfChordSquared = sin(latitudeDelta / 2).let { it * it } +
        cos(firstLatitude) * cos(secondLatitude) * sin(longitudeDelta / 2).let { it * it }
    // min() guards against rounding pushing the value just above 1 for antipodal points.
    return 2 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(halfChordSquared)))
}
