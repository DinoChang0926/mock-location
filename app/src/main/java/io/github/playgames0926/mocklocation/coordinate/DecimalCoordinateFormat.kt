package io.github.playgames0926.mocklocation.coordinate

/**
 * "latitude,longitude" in decimal degrees, the order Google Maps uses when copying a point.
 * Accepts spaces around the comma and the full-width comma, so text typed on a CJK keyboard works.
 * It is the last format tried, so it claims any text and reports InvalidFormat when it cannot read it.
 */
internal object DecimalCoordinateFormat : CoordinateTextFormat {

    private const val FULL_WIDTH_COMMA = '，'

    // Plain decimal only: rejects forms Double parsing would otherwise accept, such as "NaN", "1e5" or "60.2d".
    private val decimalNumber = Regex("""[+-]?(\d+(\.\d*)?|\.\d+)""")

    override fun parse(text: String): CoordinateParseResult {
        val parts = text.replace(FULL_WIDTH_COMMA, ',').split(',')
        if (parts.size != 2) return CoordinateParser.failure(CoordinateParseError.InvalidFormat)

        val latitude = parseNumber(parts[0]) ?: return CoordinateParser.failure(CoordinateParseError.InvalidFormat)
        val longitude = parseNumber(parts[1]) ?: return CoordinateParser.failure(CoordinateParseError.InvalidFormat)
        return CoordinateParser.checkRange(latitude, longitude)
    }

    private fun parseNumber(part: String): Double? {
        val trimmed = part.trim()
        if (!decimalNumber.matches(trimmed)) return null
        return trimmed.toDouble()
    }
}
