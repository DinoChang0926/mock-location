package io.github.playgames0926.mocklocation.coordinate

enum class CoordinateParseError {
    InvalidFormat,
    LatitudeOutOfRange,
    LongitudeOutOfRange,
}

sealed interface CoordinateParseResult {
    data class Success(val coordinate: Coordinate) : CoordinateParseResult
    data class Failure(val error: CoordinateParseError) : CoordinateParseResult
}

/**
 * Parses coordinate text typed or pasted by the user.
 * Accepts decimal "latitude,longitude" and degrees-minutes-seconds such as 25°02'02.3"N 121°33'52.1"E.
 */
object CoordinateParser {

    // Order matters: the decimal format claims any text, so it goes last.
    private val formats: List<CoordinateTextFormat> = listOf(DegreesMinutesSecondsFormat, DecimalCoordinateFormat)

    fun parse(text: String): CoordinateParseResult =
        formats.firstNotNullOfOrNull { format -> format.parse(text) } ?: failure(CoordinateParseError.InvalidFormat)

    internal fun checkRange(latitude: Double, longitude: Double): CoordinateParseResult {
        if (latitude !in Coordinate.MINIMUM_LATITUDE..Coordinate.MAXIMUM_LATITUDE) {
            return failure(CoordinateParseError.LatitudeOutOfRange)
        }
        if (longitude !in Coordinate.MINIMUM_LONGITUDE..Coordinate.MAXIMUM_LONGITUDE) {
            return failure(CoordinateParseError.LongitudeOutOfRange)
        }
        return CoordinateParseResult.Success(Coordinate(latitude, longitude))
    }

    internal fun failure(error: CoordinateParseError) = CoordinateParseResult.Failure(error)
}
