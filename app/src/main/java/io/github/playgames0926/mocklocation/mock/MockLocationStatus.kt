package io.github.playgames0926.mocklocation.mock

import io.github.playgames0926.mocklocation.coordinate.Coordinate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface MockLocationStatus {
    data object Idle : MockLocationStatus
    data class Running(val coordinate: Coordinate) : MockLocationStatus
    data class Failed(val message: String) : MockLocationStatus
}

/** Shared between MockLocationService and the screen; both live in the same process. */
object MockLocationStatusHolder {
    private val mutableStatus = MutableStateFlow<MockLocationStatus>(MockLocationStatus.Idle)
    val status: StateFlow<MockLocationStatus> = mutableStatus.asStateFlow()

    private val mutableLastPushedCoordinate = MutableStateFlow<Coordinate?>(null)

    /** The coordinate every sink accepted in the latest push round; null when not mocking or not pushed yet. */
    val lastPushedCoordinate: StateFlow<Coordinate?> = mutableLastPushedCoordinate.asStateFlow()

    internal fun update(status: MockLocationStatus) {
        mutableStatus.value = status
    }

    internal fun updateLastPushed(coordinate: Coordinate?) {
        mutableLastPushedCoordinate.value = coordinate
    }
}
