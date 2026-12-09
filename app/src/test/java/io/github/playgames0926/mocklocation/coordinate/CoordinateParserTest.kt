package io.github.playgames0926.mocklocation.coordinate

import org.junit.Assert.assertEquals
import org.junit.Test

class CoordinateParserTest {

    private fun assertSuccess(text: String, latitude: Double, longitude: Double) {
        assertEquals(
            CoordinateParseResult.Success(Coordinate(latitude, longitude)),
            CoordinateParser.parse(text),
        )
    }

    private fun assertFailure(text: String, error: CoordinateParseError) {
        assertEquals(CoordinateParseResult.Failure(error), CoordinateParser.parse(text))
    }

    @Test
    fun parse_googleMapsFormat_returnsLatitudeThenLongitude() {
        assertSuccess("60.200904,25.183317", 60.200904, 25.183317)
    }

    @Test
    fun parse_spacesAroundComma_areIgnored() {
        assertSuccess("  60.200904 ,  25.183317 ", 60.200904, 25.183317)
    }

    @Test
    fun parse_fullWidthComma_isAccepted() {
        assertSuccess("25.033964，121.564468", 25.033964, 121.564468)
    }

    @Test
    fun parse_negativeAndSignedValues_areAccepted() {
        assertSuccess("-33.856784,+151.215297", -33.856784, 151.215297)
    }

    @Test
    fun parse_integerValues_areAccepted() {
        assertSuccess("0,0", 0.0, 0.0)
    }

    @Test
    fun parse_rangeBoundaries_areInclusive() {
        assertSuccess("90,180", 90.0, 180.0)
        assertSuccess("-90,-180", -90.0, -180.0)
    }

    @Test
    fun parse_latitudeOutOfRange_returnsLatitudeError() {
        assertFailure("90.000001,25", CoordinateParseError.LatitudeOutOfRange)
        assertFailure("-91,25", CoordinateParseError.LatitudeOutOfRange)
    }

    @Test
    fun parse_longitudeOutOfRange_returnsLongitudeError() {
        assertFailure("60,180.5", CoordinateParseError.LongitudeOutOfRange)
        assertFailure("60,-181", CoordinateParseError.LongitudeOutOfRange)
    }

    @Test
    fun parse_nonNumericText_returnsInvalidFormat() {
        assertFailure("abc,def", CoordinateParseError.InvalidFormat)
        assertFailure("60.2N,25.1E", CoordinateParseError.InvalidFormat)
    }

    @Test
    fun parse_specialDoubleLiterals_returnInvalidFormat() {
        assertFailure("NaN,25", CoordinateParseError.InvalidFormat)
        assertFailure("Infinity,25", CoordinateParseError.InvalidFormat)
        assertFailure("1e1,25", CoordinateParseError.InvalidFormat)
        assertFailure("60.2d,25", CoordinateParseError.InvalidFormat)
    }

    @Test
    fun parse_wrongNumberOfParts_returnsInvalidFormat() {
        assertFailure("", CoordinateParseError.InvalidFormat)
        assertFailure("60.200904", CoordinateParseError.InvalidFormat)
        assertFailure("60.2,25.1,10", CoordinateParseError.InvalidFormat)
        assertFailure("60.2,", CoordinateParseError.InvalidFormat)
    }

    private fun parsedText(text: String): String {
        val result = CoordinateParser.parse(text)
        check(result is CoordinateParseResult.Success) { "expected success for $text but got $result" }
        return result.coordinate.toText()
    }

    @Test
    fun parse_degreesMinutesSeconds_googleMapsForm() {
        assertEquals("25.033972,121.564472", parsedText("25°02'02.3\"N 121°33'52.1\"E"))
    }

    @Test
    fun parse_degreesMinutesSeconds_southAndWestAreNegative() {
        assertEquals("-33.856785,-151.215298", parsedText("33°51'24.425\"S 151°12'55.073\"W"))
    }

    @Test
    fun parse_degreesMinutesSeconds_separatorsAndCase() {
        val expected = "25.033972,121.564472"
        assertEquals(expected, parsedText("25°02'02.3\"N,121°33'52.1\"E"))
        assertEquals(expected, parsedText("  25°02'02.3\"n ， 121°33'52.1\"e  "))
        assertEquals(expected, parsedText("25° 02' 02.3\" N   121° 33' 52.1\" E"))
    }

    @Test
    fun parse_degreesMinutesSeconds_lookAlikeSymbols() {
        val expected = "25.033972,121.564472"
        assertEquals(expected, parsedText("25°02′02.3″N 121°33′52.1″E"))
        assertEquals(expected, parsedText("25°02’02.3”N 121°33’52.1”E"))
        assertEquals(expected, parsedText("25º02＇02.3＂N 121º33＇52.1＂E"))
    }

    @Test
    fun parse_degreesMinutesSeconds_quotePairsFromKeyboard() {
        // Samsung Chinese keyboard inserts a full pair per key press.
        assertEquals("25.033972,121.564472", parsedText("25°02‘’02.3“”N 121°33‘’52.1“”E"))
        assertEquals("25.033972,121.564472", parsedText("25°02‘’02.3“”N，121°33‘’52.1“”E"))
    }

    @Test
    fun parse_degreesMinutesSeconds_integerSecondsAndBoundaries() {
        assertEquals("25.033889,121.564444", parsedText("25°2'2\"N 121°33'52\"E"))
        assertEquals("90.000000,180.000000", parsedText("90°00'00\"N 180°00'00\"E"))
    }

    @Test
    fun parse_degreesMinutesSeconds_minutesOrSecondsOfSixty_returnInvalidFormat() {
        assertFailure("25°60'00\"N 121°33'52.1\"E", CoordinateParseError.InvalidFormat)
        assertFailure("25°02'60\"N 121°33'52.1\"E", CoordinateParseError.InvalidFormat)
        assertFailure("25°02'02.3\"N 121°33'60.0\"E", CoordinateParseError.InvalidFormat)
    }

    @Test
    fun parse_degreesMinutesSeconds_hemisphereOnWrongAxis_returnsInvalidFormat() {
        assertFailure("25°02'02.3\"E 121°33'52.1\"N", CoordinateParseError.InvalidFormat)
        assertFailure("25°02'02.3\"N 121°33'52.1\"N", CoordinateParseError.InvalidFormat)
        assertFailure("121°33'52.1\"E 25°02'02.3\"N", CoordinateParseError.InvalidFormat)
    }

    @Test
    fun parse_degreesMinutesSeconds_outOfRange_returnsRangeErrors() {
        assertFailure("90°00'01\"N 121°33'52.1\"E", CoordinateParseError.LatitudeOutOfRange)
        assertFailure("25°02'02.3\"N 180°00'00.1\"E", CoordinateParseError.LongitudeOutOfRange)
    }

    @Test
    fun parse_degreesMinutesSeconds_malformed_returnsInvalidFormat() {
        assertFailure("25°02'02.3\"N", CoordinateParseError.InvalidFormat)
        assertFailure("25°02'02.3\" 121°33'52.1\"E", CoordinateParseError.InvalidFormat)
        assertFailure("25°02.5'N 121°33.8'E", CoordinateParseError.InvalidFormat)
        assertFailure("25.0339°N, 121.5645°E", CoordinateParseError.InvalidFormat)
    }

    @Test
    fun toText_roundTripsThroughParser() {
        val coordinate = Coordinate(60.200904, 25.183317)
        assertEquals("60.200904,25.183317", coordinate.toText())
        assertEquals(CoordinateParseResult.Success(coordinate), CoordinateParser.parse(coordinate.toText()))
    }
}
