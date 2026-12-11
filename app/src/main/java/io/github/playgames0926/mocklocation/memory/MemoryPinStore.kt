package io.github.playgames0926.mocklocation.memory

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.playgames0926.mocklocation.coordinate.Coordinate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Remembered pins, kept in SharedPreferences so they survive app restarts and reboots.
 * Convention: call only from the UI thread (every current caller does), so a read-modify-write of the whole list cannot interleave.
 */
object MemoryPinStore {
    private const val PREFERENCES_NAME = "memory_pins"
    private const val PINS_KEY = "pins"
    private const val CORRUPT_BACKUP_KEY = "pins_corrupt_backup"
    private const val HIDDEN_GROUPS_KEY = "hidden_groups"

    private var preferences: SharedPreferences? = null
    private val mutablePins = MutableStateFlow<List<MemoryPin>>(emptyList())
    private val mutableLoadFailed = MutableStateFlow(false)
    private val mutableHiddenGroups = MutableStateFlow<Set<String>>(emptySet())

    val pins: StateFlow<List<MemoryPin>> = mutablePins.asStateFlow()

    /** Groups whose pins are left off the map; they still show in the list. */
    val hiddenGroups: StateFlow<Set<String>> = mutableHiddenGroups.asStateFlow()

    /** True when the stored pins could not be read; the original text was kept under a backup key. */
    val loadFailed: StateFlow<Boolean> = mutableLoadFailed.asStateFlow()

    fun initialize(context: Context) {
        if (preferences != null) return
        val loadedPreferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        preferences = loadedPreferences
        // A copy: the set SharedPreferences returns must not be modified or kept.
        mutableHiddenGroups.value = loadedPreferences.getStringSet(HIDDEN_GROUPS_KEY, emptySet()).orEmpty().toSet()
        val storedText = loadedPreferences.getString(PINS_KEY, null) ?: return
        try {
            mutablePins.value = MemoryPinCodec.decode(storedText)
        } catch (exception: MemoryPinFormatException) {
            // Keep the unreadable text instead of letting the next save overwrite it; an older backup is never replaced.
            if (!loadedPreferences.contains(CORRUPT_BACKUP_KEY)) {
                loadedPreferences.edit { putString(CORRUPT_BACKUP_KEY, storedText) }
            }
            mutableLoadFailed.value = true
        }
    }

    fun recordStart(coordinate: Coordinate) = update { pins -> MemoryPinBook.recordStart(pins, coordinate) }

    fun rename(coordinate: Coordinate, newName: String) = update { pins -> MemoryPinBook.rename(pins, coordinate, newName) }

    fun delete(coordinate: Coordinate) = update { pins -> MemoryPinBook.delete(pins, coordinate) }

    fun importPins(incoming: List<MemoryPin>): MemoryPinImportResult {
        val result = MemoryPinBook.importPins(mutablePins.value, incoming)
        update { result.pins }
        return result
    }

    fun moveToGroup(coordinate: Coordinate, group: String) = update { pins -> MemoryPinBook.moveToGroup(pins, coordinate, group) }

    fun renameGroup(oldName: String, newName: String) {
        if (oldName == MemoryPinBook.UNGROUPED) return
        moveGroupKeepingVisibility(oldName, newName)
    }

    /** Moves a whole group, the ungrouped one included, into another group. */
    fun moveGroup(fromGroup: String, toGroup: String) = moveGroupKeepingVisibility(fromGroup, toGroup)

    fun deleteGroup(group: String) = update { pins -> MemoryPinBook.deleteGroup(pins, group) }

    /** A hidden group stays hidden under a new name; merging into an existing group takes on that group's visibility. */
    private fun moveGroupKeepingVisibility(fromGroup: String, toGroup: String) {
        val targetGroup = MemoryPinBook.normalizeGroupName(toGroup)
        if (fromGroup == targetGroup) return
        val targetExisted = targetGroup in MemoryPinBook.groupNames(mutablePins.value)
        val wasHidden = fromGroup in mutableHiddenGroups.value
        update { pins -> MemoryPinBook.moveGroup(pins, fromGroup, targetGroup) }
        if (wasHidden && !targetExisted) saveHiddenGroups(mutableHiddenGroups.value + targetGroup)
    }

    fun setGroupVisible(group: String, visible: Boolean) =
        saveHiddenGroups(if (visible) mutableHiddenGroups.value - group else mutableHiddenGroups.value + group)

    /** The pins of one group, or all pins when [group] is null, in the same JSON format the store keeps. */
    fun exportText(group: String? = null): String =
        MemoryPinCodec.encode(mutablePins.value.filter { pin -> group == null || pin.group == group })

    private fun saveHiddenGroups(hidden: Set<String>) {
        val currentPreferences = checkNotNull(preferences) { "MemoryPinStore.initialize was not called" }
        if (hidden == mutableHiddenGroups.value) return
        mutableHiddenGroups.value = hidden
        currentPreferences.edit { putStringSet(HIDDEN_GROUPS_KEY, hidden) }
    }

    private fun update(change: (List<MemoryPin>) -> List<MemoryPin>) {
        val currentPreferences = checkNotNull(preferences) { "MemoryPinStore.initialize was not called" }
        val updatedPins = change(mutablePins.value)
        if (updatedPins == mutablePins.value) return
        mutablePins.value = updatedPins
        currentPreferences.edit { putString(PINS_KEY, MemoryPinCodec.encode(updatedPins)) }
        // A group exists only while it has pins; forgetting an emptied group keeps a later group of the same name visible.
        saveHiddenGroups(mutableHiddenGroups.value.intersect(MemoryPinBook.groupNames(updatedPins).toSet()))
    }
}
