package io.github.playgames0926.mocklocation.coordinate

import java.util.Locale

data class Coordinate(val latitude: Double, val longitude: Double) {

    /** Same "latitude,longitude" form the parser accepts, so the text box and the map stay in sync. */
    fun toText(): String = String.format(Locale.ROOT, "%.6f,%.6f", latitude, longitude)

    companion object {
        const val MINIMUM_LATITUDE = -90.0
        const val MAXIMUM_LATITUDE = 90.0
        const val MINIMUM_LONGITUDE = -180.0
        const val MAXIMUM_LONGITUDE = 180.0
    }
}
