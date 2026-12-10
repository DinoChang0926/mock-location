package io.github.playgames0926.mocklocation.memory

import io.github.playgames0926.mocklocation.coordinate.Coordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class MemoryPinBookTest {

    /** One metre of latitude, in degrees (mean Earth radius). */
    private val metreInLatitude = 1.0 / 111_195.08

    private val origin = Coordinate(25.0, 121.5)

    private fun north(meters: Double) = Coordinate(origin.latitude + meters * metreInLatitude, origin.longitude)

    @Test
    fun recordStart_newPlace_addsPinNamedByCoordinate() {
        val pins = MemoryPinBook.recordStart(emptyList(), origin)
        assertEquals(listOf(MemoryPin(origin, "25.000000,121.500000")), pins)
    }

    @Test
    fun recordStart_within20Meters_keepsExistingPinAndName() {
        val existing = listOf(MemoryPin(origin, "家"))
        val pins = MemoryPinBook.recordStart(existing, north(19.0))
        assertSame(existing, pins)
    }

    @Test
    fun recordStart_beyond20Meters_addsSecondPin() {
        val existing = listOf(MemoryPin(origin, "家"))
        val pins = MemoryPinBook.recordStart(existing, north(21.0))
        assertEquals(2, pins.size)
        assertEquals(north(21.0), pins[1].coordinate)
    }

    @Test
    fun nearestWithinRadius_pointBetweenTwoPins_picksTheCloserOne() {
        val far = MemoryPin(origin, "far")
        val near = MemoryPin(north(30.0), "near")
        // 12 m from "near" and 18 m from "far": both are within 20 m, so list order must not decide.
        val point = north(18.0)
        assertEquals(near, MemoryPinBook.nearestWithinRadius(listOf(far, near), point))
        assertEquals(near, MemoryPinBook.nearestWithinRadius(listOf(near, far), point))
    }

    @Test
    fun nearestWithinRadius_nothingClose_isNull() {
        assertNull(MemoryPinBook.nearestWithinRadius(listOf(MemoryPin(origin, "a")), north(100.0)))
    }

    @Test
    fun rename_changesOnlyThatPin() {
        val other = MemoryPin(north(100.0), "other")
        val pins = MemoryPinBook.rename(listOf(MemoryPin(origin, "old"), other), origin, "  新名字 ")
        assertEquals(listOf(MemoryPin(origin, "新名字"), other), pins)
    }

    @Test
    fun rename_blank_fallsBackToCoordinateText() {
        val pins = MemoryPinBook.rename(listOf(MemoryPin(origin, "old")), origin, "   ")
        assertEquals("25.000000,121.500000", pins.single().name)
    }

    @Test
    fun delete_removesThatPinOnly() {
        val other = MemoryPin(north(100.0), "other")
        assertEquals(listOf(other), MemoryPinBook.delete(listOf(MemoryPin(origin, "a"), other), origin))
    }

    @Test
    fun delete_unknownCoordinate_leavesListUnchanged() {
        val pins = listOf(MemoryPin(origin, "a"))
        assertEquals(pins, MemoryPinBook.delete(pins, north(100.0)))
    }

    @Test
    fun importPins_newPlaces_appendedInFileOrderWithNames() {
        val existing = listOf(MemoryPin(origin, "家"))
        val incoming = listOf(MemoryPin(north(100.0), "公司"), MemoryPin(north(200.0), "車站"))
        val result = MemoryPinBook.importPins(existing, incoming)
        assertEquals(existing + incoming, result.pins)
        assertEquals(2, result.addedCount)
        assertEquals(0, result.skippedCount)
    }

    @Test
    fun importPins_within20MetersOfExisting_skippedAndPhoneNameKept() {
        val existing = listOf(MemoryPin(origin, "家"))
        val result = MemoryPinBook.importPins(existing, listOf(MemoryPin(north(19.0), "別的名字")))
        assertEquals(existing, result.pins)
        assertEquals(0, result.addedCount)
        assertEquals(1, result.skippedCount)
    }

    @Test
    fun importPins_duplicatesInsideFile_onlyFirstAdded() {
        val incoming = listOf(MemoryPin(origin, "第一個"), MemoryPin(north(10.0), "第二個"))
        val result = MemoryPinBook.importPins(emptyList(), incoming)
        assertEquals(listOf(MemoryPin(origin, "第一個")), result.pins)
        assertEquals(1, result.addedCount)
        assertEquals(1, result.skippedCount)
    }

    @Test
    fun importPins_blankName_fallsBackToCoordinateText() {
        val result = MemoryPinBook.importPins(emptyList(), listOf(MemoryPin(origin, "   ")))
        assertEquals(listOf(MemoryPin(origin, "25.000000,121.500000")), result.pins)
    }

    @Test
    fun importPins_emptyFile_leavesListUnchanged() {
        val existing = listOf(MemoryPin(origin, "家"))
        val result = MemoryPinBook.importPins(existing, emptyList())
        assertEquals(existing, result.pins)
        assertEquals(0, result.addedCount)
        assertEquals(0, result.skippedCount)
    }
}
