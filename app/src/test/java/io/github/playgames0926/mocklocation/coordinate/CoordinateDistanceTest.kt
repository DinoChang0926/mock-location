package io.github.playgames0926.mocklocation.coordinate

import org.junit.Assert.assertEquals
import org.junit.Test

class CoordinateDistanceTest {

    @Test
    fun samePoint_isZero() {
        val taipei101 = Coordinate(25.033964, 121.564468)
        assertEquals(0.0, distanceInMeters(taipei101, taipei101), 0.0)
    }

    @Test
    fun oneDegreeOfLatitude_isAbout111Kilometers() {
        val distance = distanceInMeters(Coordinate(0.0, 0.0), Coordinate(1.0, 0.0))
        assertEquals(111_195.0, distance, 1.0)
    }

    @Test
    fun acrossTheDateLine_isShortWayRound() {
        val distance = distanceInMeters(Coordinate(0.0, 179.9999), Coordinate(0.0, -179.9999))
        assertEquals(22.24, distance, 0.01)
    }

    @Test
    fun isSymmetric() {
        val first = Coordinate(25.0, 121.5)
        val second = Coordinate(60.2, 25.18)
        assertEquals(distanceInMeters(first, second), distanceInMeters(second, first), 1e-6)
    }

    @Test
    fun antipodalPoints_areHalfTheCircumference() {
        val distance = distanceInMeters(Coordinate(0.0, 0.0), Coordinate(0.0, 180.0))
        assertEquals(Math.PI * 6_371_008.8, distance, 1.0)
    }
}
