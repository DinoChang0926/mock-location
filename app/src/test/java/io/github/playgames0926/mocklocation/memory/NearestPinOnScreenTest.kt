package io.github.playgames0926.mocklocation.memory

import io.github.playgames0926.mocklocation.coordinate.Coordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NearestPinOnScreenTest {

    private val first = MemoryPin(Coordinate(1.0, 1.0), "first")
    private val second = MemoryPin(Coordinate(2.0, 2.0), "second")

    @Test
    fun tapOnRadiusEdge_hits() {
        val pins = listOf(PinOnScreen(first, 100f, 100f))
        assertEquals(first, nearestPinOnScreen(130f, 140f, pins, radiusPixels = 50f))
    }

    @Test
    fun tapJustOutsideRadius_misses() {
        val pins = listOf(PinOnScreen(first, 100f, 100f))
        assertNull(nearestPinOnScreen(130f, 141f, pins, radiusPixels = 50f))
    }

    @Test
    fun twoPinsInRange_picksClosestRegardlessOfOrder() {
        val pins = listOf(PinOnScreen(first, 100f, 100f), PinOnScreen(second, 120f, 100f))
        assertEquals(second, nearestPinOnScreen(115f, 100f, pins, radiusPixels = 50f))
        assertEquals(second, nearestPinOnScreen(115f, 100f, pins.reversed(), radiusPixels = 50f))
    }

    @Test
    fun noPins_misses() {
        assertNull(nearestPinOnScreen(0f, 0f, emptyList(), radiusPixels = 50f))
    }
}
