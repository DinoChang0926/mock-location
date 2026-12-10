package io.github.playgames0926.mocklocation.memory

import kotlin.math.hypot

/** A pin with its position on screen, in pixels. Plain numbers, so the hit test runs in JVM unit tests. */
data class PinOnScreen(val pin: MemoryPin, val x: Float, val y: Float)

/** The pin closest to the tap, if it is within [radiusPixels]; null means the tap was on empty map. */
fun nearestPinOnScreen(tapX: Float, tapY: Float, pins: List<PinOnScreen>, radiusPixels: Float): MemoryPin? =
    pins.map { pinOnScreen -> pinOnScreen to hypot(pinOnScreen.x - tapX, pinOnScreen.y - tapY) }
        .filter { (_, distance) -> distance <= radiusPixels }
        .minByOrNull { (_, distance) -> distance }
        ?.first
        ?.pin
