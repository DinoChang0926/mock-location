package io.github.playgames0926.mocklocation.memory

import io.github.playgames0926.mocklocation.coordinate.Coordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryPinCodecTest {

    private fun roundTrip(pins: List<MemoryPin>) = MemoryPinCodec.decode(MemoryPinCodec.encode(pins))

    @Test
    fun emptyList_roundTrips() {
        assertEquals(emptyList<MemoryPin>(), roundTrip(emptyList()))
    }

    @Test
    fun coordinates_roundTripExactly() {
        val pins = listOf(
            MemoryPin(Coordinate(25.033964000123457, 121.56446812345678), "a"),
            MemoryPin(Coordinate(-90.0, 180.0), "b"),
            MemoryPin(Coordinate(90.0, -180.0), "c"),
            MemoryPin(Coordinate(1e-9, -0.000001), "d"),
        )
        assertEquals(pins, roundTrip(pins))
    }

    @Test
    fun specialNames_roundTrip() {
        val names = listOf(
            "line1\nline2",
            "quote \" and back\\slash",
            "comma, percent % plus +",
            "台北 101",
            "emoji \uD83D\uDCCD pin",
            "",
            "tab\tend",
        )
        val pins = names.mapIndexed { index, name -> MemoryPin(Coordinate(index.toDouble(), 0.0), name) }
        assertEquals(pins, roundTrip(pins))
    }

    @Test
    fun loneSurrogate_roundTripsUnchanged() {
        val pins = listOf(MemoryPin(Coordinate(0.0, 0.0), "half \uD83D emoji"))
        assertEquals(pins, roundTrip(pins))
    }

    @Test
    fun encodedText_isPlainAscii() {
        val text = MemoryPinCodec.encode(listOf(MemoryPin(Coordinate(0.0, 0.0), "台北 \uD83D\uDCCD \uD83D")))
        assertTrue(text, text.all { character -> character.code in 0x20..0x7E })
    }

    @Test
    fun corruptInputs_throwWithMessage() {
        val inputs = listOf(
            "not json {",
            "{\"latitude\":1}",
            "[1]",
            "[{\"longitude\":1,\"name\":\"a\"}]",
            "[{\"latitude\":\"x\",\"longitude\":1,\"name\":\"a\"}]",
            "[{\"latitude\":1,\"longitude\":1}]",
            "[{\"latitude\":1,\"longitude\":1,\"name\":5}]",
            "[{\"latitude\":91,\"longitude\":1,\"name\":\"a\"}]",
            "[{\"latitude\":1,\"longitude\":181,\"name\":\"a\"}]",
        )
        for (input in inputs) {
            try {
                MemoryPinCodec.decode(input)
                throw AssertionError("expected MemoryPinFormatException for $input")
            } catch (exception: MemoryPinFormatException) {
                assertTrue(input, !exception.message.isNullOrBlank())
            }
        }
    }

    @Test
    fun groups_roundTrip() {
        val pins = listOf(MemoryPin(Coordinate(25.0, 121.5), "a", "台灣"), MemoryPin(Coordinate(26.0, 121.5), "b"))
        assertEquals(pins, roundTrip(pins))
    }

    @Test
    fun missingGroup_storedDataFromBeforeGroups_readsAsUngrouped() {
        val pins = MemoryPinCodec.decode("[{\"latitude\":25,\"longitude\":121.5,\"name\":\"家\"}]")
        assertEquals(MemoryPinBook.UNGROUPED, pins.single().group)
    }

    @Test
    fun missingOrBlankGroup_goesIntoGivenDefault_presentGroupKept() {
        val text = "[{\"latitude\":25,\"longitude\":121.5,\"name\":\"a\"}," +
            "{\"latitude\":26,\"longitude\":121.5,\"name\":\"b\",\"group\":\"  \"}," +
            "{\"latitude\":27,\"longitude\":121.5,\"name\":\"c\",\"group\":\"日本\"}]"
        val groups = MemoryPinCodec.decode(text, defaultGroup = "tw").map { pin -> pin.group }
        assertEquals(listOf("tw", "tw", "日本"), groups)
    }

    @Test
    fun limitTextLength_longNameAndGroup_areShortenedTo100Characters() {
        val longText = "長".repeat(1_000)
        val text = "[{\"latitude\":25,\"longitude\":121.5,\"name\":\"$longText\",\"group\":\"$longText\"}]"
        val pin = MemoryPinCodec.limitTextLength(MemoryPinCodec.decode(text)).single()
        assertEquals("長".repeat(MemoryPinCodec.MAXIMUM_TEXT_LENGTH), pin.name)
        assertEquals("長".repeat(MemoryPinCodec.MAXIMUM_TEXT_LENGTH), pin.group)
    }

    /** The group taken from the file name (the default group) is shortened too, not only the file's own field. */
    @Test
    fun limitTextLength_longDefaultGroup_isShortened() {
        val longGroup = "g".repeat(300)
        val decoded = MemoryPinCodec.decode("[{\"latitude\":25,\"longitude\":121.5,\"name\":\"a\"}]", defaultGroup = longGroup)
        assertEquals("g".repeat(MemoryPinCodec.MAXIMUM_TEXT_LENGTH), MemoryPinCodec.limitTextLength(decoded).single().group)
    }

    /** Data already on the phone is read through decode alone and must come back unchanged, however long. */
    @Test
    fun decode_alone_keepsLongNames() {
        val longText = "a".repeat(500)
        val pin = MemoryPinCodec.decode("[{\"latitude\":25,\"longitude\":121.5,\"name\":\"$longText\",\"group\":\"$longText\"}]").single()
        assertEquals(longText, pin.name)
        assertEquals(longText, pin.group)
    }

    @Test
    fun limitTextLength_nameOfExactly100Characters_isKept() {
        val exact = "a".repeat(MemoryPinCodec.MAXIMUM_TEXT_LENGTH)
        val decoded = MemoryPinCodec.decode("[{\"latitude\":25,\"longitude\":121.5,\"name\":\"$exact\"}]")
        assertEquals(exact, MemoryPinCodec.limitTextLength(decoded).single().name)
    }

    /** An emoji is two UTF-16 units; shortening must count it as one character and never cut it in half. */
    @Test
    fun limitTextLength_countsEmojiAsOneCharacter_neverSplitsIt() {
        val emoji = "\uD83D\uDE00"
        val decoded = MemoryPinCodec.decode("[{\"latitude\":25,\"longitude\":121.5,\"name\":\"${emoji.repeat(150)}\"}]")
        assertEquals(emoji.repeat(MemoryPinCodec.MAXIMUM_TEXT_LENGTH), MemoryPinCodec.limitTextLength(decoded).single().name)
    }

    @Test
    fun nonTextGroup_isRejected() {
        try {
            MemoryPinCodec.decode("[{\"latitude\":25,\"longitude\":121.5,\"name\":\"a\",\"group\":5}]")
            throw AssertionError("expected MemoryPinFormatException")
        } catch (exception: MemoryPinFormatException) {
            assertTrue(exception.message, exception.message!!.startsWith("第 1 個圖釘"))
        }
    }

    /** Editors such as Windows Notepad can save UTF-8 with a byte order mark in front; such a file must still import. */
    @Test
    fun decode_leadingByteOrderMark_isAccepted() {
        val pins = MemoryPinCodec.decode("﻿[{\"latitude\":25,\"longitude\":121.5,\"name\":\"家\"}]")
        assertEquals(listOf(MemoryPin(Coordinate(25.0, 121.5), "家")), pins)
    }

    @Test
    fun decode_outOfRange_messageCountsPinsFromOne() {
        try {
            MemoryPinCodec.decode("[{\"latitude\":1,\"longitude\":1,\"name\":\"a\"},{\"latitude\":91,\"longitude\":1,\"name\":\"b\"}]")
            throw AssertionError("expected MemoryPinFormatException")
        } catch (exception: MemoryPinFormatException) {
            assertTrue(exception.message, exception.message!!.startsWith("第 2 個圖釘"))
        }
    }
}
