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
 * Parses "latitude,longitude" text, the order Google Maps uses when copying a point.
 * Accepts spaces around the comma and the full-width comma, so text typed on a CJK keyboard works.
 */
object CoordinateParser {

    private const val FULL_WIDTH_COMMA = '，'

    // Plain decimal only: rejects forms Double parsing would otherwise accept, such as "NaN", "1e5" or "60.2d".
    private val decimalNumber = Regex("""[+-]?(\d+(\.\d*)?|\.\d+)""")

    fun parse(text: String): CoordinateParseResult {
        val parts = text.replace(FULL_WIDTH_COMMA, ',').split(',')
        if (parts.size != 2) return failure(CoordinateParseError.InvalidFormat)

        val latitude = parseNumber(parts[0]) ?: return failure(CoordinateParseError.InvalidFormat)
        val longitude = parseNumber(parts[1]) ?: return failure(CoordinateParseError.InvalidFormat)

        if (latitude !in Coordinate.MINIMUM_LATITUDE..Coordinate.MAXIMUM_LATITUDE) {
            return failure(CoordinateParseError.LatitudeOutOfRange)
        }
        if (longitude !in Coordinate.MINIMUM_LONGITUDE..Coordinate.MAXIMUM_LONGITUDE) {
            return failure(CoordinateParseError.LongitudeOutOfRange)
        }
        return CoordinateParseResult.Success(Coordinate(latitude, longitude))
    }

    private fun parseNumber(part: String): Double? {
        val trimmed = part.trim()
        if (!decimalNumber.matches(trimmed)) return null
        return trimmed.toDouble()
    }

    private fun failure(error: CoordinateParseError) = CoordinateParseResult.Failure(error)
}
