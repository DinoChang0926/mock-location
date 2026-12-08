package io.github.playgames0926.mocklocation.coordinate

/** One way of writing a coordinate as text. */
internal interface CoordinateTextFormat {

    /**
     * Returns null when [text] is not written in this format, so the parser can try the next one.
     * Returns a failure when the text is in this format but malformed or out of range.
     */
    fun parse(text: String): CoordinateParseResult?
}
