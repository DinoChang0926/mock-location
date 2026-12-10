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

    private var preferences: SharedPreferences? = null
    private val mutablePins = MutableStateFlow<List<MemoryPin>>(emptyList())
    private val mutableLoadFailed = MutableStateFlow(false)

    val pins: StateFlow<List<MemoryPin>> = mutablePins.asStateFlow()

    /** True when the stored pins could not be read; the original text was kept under a backup key. */
    val loadFailed: StateFlow<Boolean> = mutableLoadFailed.asStateFlow()

    fun initialize(context: Context) {
        if (preferences != null) return
        val loadedPreferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        preferences = loadedPreferences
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

    /** The current pins in the same JSON format the store keeps, for writing to an export file. */
    fun exportText(): String = MemoryPinCodec.encode(mutablePins.value)

    private fun update(change: (List<MemoryPin>) -> List<MemoryPin>) {
        val currentPreferences = checkNotNull(preferences) { "MemoryPinStore.initialize was not called" }
        val updatedPins = change(mutablePins.value)
        if (updatedPins == mutablePins.value) return
        mutablePins.value = updatedPins
        currentPreferences.edit { putString(PINS_KEY, MemoryPinCodec.encode(updatedPins)) }
    }
}
