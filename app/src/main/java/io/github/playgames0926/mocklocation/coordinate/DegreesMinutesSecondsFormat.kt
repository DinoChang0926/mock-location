package io.github.playgames0926.mocklocation.coordinate

/**
 * Degrees-minutes-seconds such as 25°02'02.3"N 121°33'52.1"E, the form Google Maps shows for a dropped pin.
 * Latitude comes first with N or S, longitude second with E or W; the two halves are separated by spaces or a comma.
 * Only text containing a degree sign is claimed, so plain decimal text falls through to the next format.
 */
internal object DegreesMinutesSecondsFormat : CoordinateTextFormat {

    private const val DEGREE_SIGN = '°'
    private const val MINUTES_PER_DEGREE = 60.0
    private const val SECONDS_PER_DEGREE = 3600.0
    private const val MAXIMUM_MINUTES = 60
    private const val MAXIMUM_SECONDS = 60.0

    // Also accept look-alike symbols (the issue lists prime, double prime and full-width quotes) by mapping them
    // to the ASCII forms the pattern expects.
    private val symbolReplacements = mapOf(
        'º' to DEGREE_SIGN, // masculine ordinal, looks like a degree sign
        '′' to '\'', // prime
        '‘' to '\'', // left single quotation mark
        '’' to '\'', // right single quotation mark
        '＇' to '\'', // full-width apostrophe
        '″' to '"', // double prime
        '“' to '"', // left double quotation mark
        '”' to '"', // right double quotation mark
        '＂' to '"', // full-width quotation mark
        '，' to ',', // full-width comma
    )

    // Some keyboards (Samsung Chinese layout, observed on one device) insert a whole quote pair per key press,
    // so hand-typed text reads 25°02‘’02.3“”N. Collapse each pair to one symbol before the per-character mapping.
    private val pairedQuoteReplacements = mapOf(
        "‘’" to "'",
        "“”" to "\"",
    )

    private const val HALF = """(\d{1,3})\s*°\s*(\d{1,2})\s*'\s*(\d{1,2}(?:\.\d+)?)\s*"\s*([NSEW])"""
    private val pattern = Regex("""\s*$HALF\s*,?\s*$HALF\s*""", RegexOption.IGNORE_CASE)

    override fun parse(text: String): CoordinateParseResult? {
        val unpaired = pairedQuoteReplacements.entries.fold(text) { current, (pair, single) -> current.replace(pair, single) }
        val normalized = unpaired.map { character -> symbolReplacements[character] ?: character }.joinToString("")
        if (DEGREE_SIGN !in normalized) return null

        val groups = pattern.matchEntire(normalized)?.groupValues ?: return invalidFormat()
        val latitude = toDecimalDegrees(groups[1], groups[2], groups[3], groups[4], positive = 'N', negative = 'S')
            ?: return invalidFormat()
        val longitude = toDecimalDegrees(groups[5], groups[6], groups[7], groups[8], positive = 'E', negative = 'W')
            ?: return invalidFormat()
        return CoordinateParser.checkRange(latitude, longitude)
    }

    /** Null when the hemisphere letter belongs to the other axis or minutes / seconds are 60 or more. */
    private fun toDecimalDegrees(
        degrees: String,
        minutes: String,
        seconds: String,
        hemisphere: String,
        positive: Char,
        negative: Char,
    ): Double? {
        val sign = when (hemisphere.uppercase().single()) {
            positive -> 1
            negative -> -1
            else -> return null
        }
        val minuteValue = minutes.toInt()
        val secondValue = seconds.toDouble()
        if (minuteValue >= MAXIMUM_MINUTES || secondValue >= MAXIMUM_SECONDS) return null
        return sign * (degrees.toInt() + minuteValue / MINUTES_PER_DEGREE + secondValue / SECONDS_PER_DEGREE)
    }

    private fun invalidFormat() = CoordinateParser.failure(CoordinateParseError.InvalidFormat)
}
