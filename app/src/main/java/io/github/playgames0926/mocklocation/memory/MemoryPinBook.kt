package io.github.playgames0926.mocklocation.memory

import io.github.playgames0926.mocklocation.coordinate.Coordinate
import io.github.playgames0926.mocklocation.coordinate.distanceInMeters

/**
 * A remembered coordinate. The coordinate is the pin's identity: pins are only added through
 * [MemoryPinBook.recordStart], which keeps every two pins more than [MemoryPinBook.SAME_PLACE_RADIUS_METERS] apart,
 * and pins are never moved. Pins read back from storage are trusted as stored and not re-checked.
 */
data class MemoryPin(val coordinate: Coordinate, val name: String)

/** Pure list operations on the remembered pins; every function returns a new list. */
object MemoryPinBook {

    /** Starting within this distance of an existing pin counts as the same place (decided by the user on 2026-12-09). */
    const val SAME_PLACE_RADIUS_METERS = 20.0

    fun defaultName(coordinate: Coordinate): String = coordinate.toText()

    fun nearestWithinRadius(pins: List<MemoryPin>, coordinate: Coordinate): MemoryPin? =
        pins.map { pin -> pin to distanceInMeters(pin.coordinate, coordinate) }
            .filter { (_, distance) -> distance <= SAME_PLACE_RADIUS_METERS }
            .minByOrNull { (_, distance) -> distance }
            ?.first

    /** Adds a pin for a started simulation, unless one already covers the place; an existing pin keeps its name and position. */
    fun recordStart(pins: List<MemoryPin>, coordinate: Coordinate): List<MemoryPin> {
        if (nearestWithinRadius(pins, coordinate) != null) return pins
        return pins + MemoryPin(coordinate, defaultName(coordinate))
    }

    /** A blank name falls back to the coordinate text, so no pin is left without a label. */
    fun rename(pins: List<MemoryPin>, coordinate: Coordinate, newName: String): List<MemoryPin> {
        val trimmedName = newName.trim()
        val name = trimmedName.ifEmpty { defaultName(coordinate) }
        return pins.map { pin -> if (pin.coordinate == coordinate) pin.copy(name = name) else pin }
    }

    fun delete(pins: List<MemoryPin>, coordinate: Coordinate): List<MemoryPin> =
        pins.filterNot { pin -> pin.coordinate == coordinate }
}
