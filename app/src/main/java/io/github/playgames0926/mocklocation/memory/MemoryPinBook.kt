package io.github.playgames0926.mocklocation.memory

import io.github.playgames0926.mocklocation.coordinate.Coordinate
import io.github.playgames0926.mocklocation.coordinate.distanceInMeters

/**
 * A remembered coordinate. The coordinate is the pin's identity: pins are only added through
 * [MemoryPinBook.recordStart] and [MemoryPinBook.importPins], which keep every two pins more than
 * [MemoryPinBook.SAME_PLACE_RADIUS_METERS] apart, and pins are never moved.
 * Pins read back from storage are trusted as stored and not re-checked.
 * Each pin belongs to exactly one group (decided by the user on 2026-12-11).
 */
data class MemoryPin(val coordinate: Coordinate, val name: String, val group: String = MemoryPinBook.UNGROUPED)

/** The pin list after an import, and how many pins from the file were added or skipped as already present. */
data class MemoryPinImportResult(val pins: List<MemoryPin>, val addedCount: Int, val skippedCount: Int)

/** Pure list operations on the remembered pins; every function returns a new list. */
object MemoryPinBook {

    /** Starting within this distance of an existing pin counts as the same place (decided by the user on 2026-12-09). */
    const val SAME_PLACE_RADIUS_METERS = 20.0

    /** Fixed group for pins recorded by Start and for pins stored before groups existed; it cannot be renamed or deleted. */
    const val UNGROUPED = "未分類"

    fun defaultName(coordinate: Coordinate): String = coordinate.toText()

    /** A blank group name means the fixed ungrouped group, so no pin is left without a group. */
    fun normalizeGroupName(name: String): String = name.trim().ifEmpty { UNGROUPED }

    /** Group names in order of first appearance, with the ungrouped group first when it has pins. */
    fun groupNames(pins: List<MemoryPin>): List<String> {
        val names = pins.map { pin -> pin.group }.distinct()
        return if (UNGROUPED in names) listOf(UNGROUPED) + (names - UNGROUPED) else names
    }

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

    /**
     * Appends imported pins in file order. A pin within the same-place radius of one already kept (existing,
     * or added earlier from the same file) is skipped, so the phone's pin and its name win (decided by the user
     * on 2026-12-11); the phone's group is kept too, as a choice of this change. A blank imported name falls back
     * to the coordinate text, as [rename] does.
     */
    fun importPins(existing: List<MemoryPin>, incoming: List<MemoryPin>): MemoryPinImportResult {
        val pins = existing.toMutableList()
        var skippedCount = 0
        for (pin in incoming) {
            if (nearestWithinRadius(pins, pin.coordinate) != null) {
                skippedCount++
                continue
            }
            pins += pin.copy(
                name = pin.name.trim().ifEmpty { defaultName(pin.coordinate) },
                group = normalizeGroupName(pin.group),
            )
        }
        return MemoryPinImportResult(pins, incoming.size - skippedCount, skippedCount)
    }

    fun delete(pins: List<MemoryPin>, coordinate: Coordinate): List<MemoryPin> =
        pins.filterNot { pin -> pin.coordinate == coordinate }

    fun moveToGroup(pins: List<MemoryPin>, coordinate: Coordinate, group: String): List<MemoryPin> {
        val targetGroup = normalizeGroupName(group)
        return pins.map { pin -> if (pin.coordinate == coordinate) pin.copy(group = targetGroup) else pin }
    }

    /** Moves every pin of one group into another, merging when the target exists. Works for the ungrouped group too. */
    fun moveGroup(pins: List<MemoryPin>, fromGroup: String, toGroup: String): List<MemoryPin> {
        val targetGroup = normalizeGroupName(toGroup)
        return pins.map { pin -> if (pin.group == fromGroup) pin.copy(group = targetGroup) else pin }
    }

    /** Renaming onto an existing group merges the two. The ungrouped group keeps its name. */
    fun renameGroup(pins: List<MemoryPin>, oldName: String, newName: String): List<MemoryPin> {
        if (oldName == UNGROUPED) return pins
        return moveGroup(pins, oldName, newName)
    }

    /** Deletes every pin in the group. The ungrouped group cannot be deleted as a whole. */
    fun deleteGroup(pins: List<MemoryPin>, group: String): List<MemoryPin> {
        if (group == UNGROUPED) return pins
        return pins.filterNot { pin -> pin.group == group }
    }
}
