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

    @Test
    fun toText_roundTripsThroughParser() {
        val coordinate = Coordinate(60.200904, 25.183317)
        assertEquals("60.200904,25.183317", coordinate.toText())
        assertEquals(CoordinateParseResult.Success(coordinate), CoordinateParser.parse(coordinate.toText()))
    }
}
