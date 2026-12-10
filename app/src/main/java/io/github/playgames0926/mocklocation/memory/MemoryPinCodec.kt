package io.github.playgames0926.mocklocation.memory

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import io.github.playgames0926.mocklocation.coordinate.Coordinate
import java.util.Locale

/** The stored text could not be read back as pins; the message says where. */
class MemoryPinFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Pins as a JSON array of {latitude, longitude, name}. Gson's tree API is used instead of reflection,
 * so a missing or mistyped field fails with a message instead of producing a pin with a null field.
 */
object MemoryPinCodec {
    private const val LATITUDE = "latitude"
    private const val LONGITUDE = "longitude"
    private const val NAME = "name"
    private const val LAST_PRINTABLE_ASCII = '~'

    fun encode(pins: List<MemoryPin>): String {
        val array = JsonArray()
        for (pin in pins) {
            array.add(
                JsonObject().apply {
                    addProperty(LATITUDE, pin.coordinate.latitude)
                    addProperty(LONGITUDE, pin.coordinate.longitude)
                    addProperty(NAME, pin.name)
                },
            )
        }
        return escapeNonAscii(array.toString())
    }

    fun decode(text: String): List<MemoryPin> {
        val root = try {
            JsonParser.parseString(text)
        } catch (exception: JsonParseException) {
            throw MemoryPinFormatException("not valid JSON", exception)
        }
        if (!root.isJsonArray) throw MemoryPinFormatException("expected a JSON array")
        return root.asJsonArray.mapIndexed { index, element -> decodePin(index, element) }
    }

    private fun decodePin(index: Int, element: JsonElement): MemoryPin {
        if (!element.isJsonObject) throw MemoryPinFormatException("pin $index is not an object")
        val pin = element.asJsonObject
        val latitude = readDouble(pin, index, LATITUDE)
        val longitude = readDouble(pin, index, LONGITUDE)
        if (latitude !in Coordinate.MINIMUM_LATITUDE..Coordinate.MAXIMUM_LATITUDE ||
            longitude !in Coordinate.MINIMUM_LONGITUDE..Coordinate.MAXIMUM_LONGITUDE
        ) {
            throw MemoryPinFormatException("pin $index is out of range: $latitude,$longitude")
        }
        val name = pin.get(NAME)
        if (name == null || !name.isJsonPrimitive || !name.asJsonPrimitive.isString) {
            throw MemoryPinFormatException("pin $index has no text field '$NAME'")
        }
        return MemoryPin(Coordinate(latitude, longitude), name.asString)
    }

    private fun readDouble(pin: JsonObject, index: Int, field: String): Double {
        val value = pin.get(field)
        if (value == null || !value.isJsonPrimitive || !value.asJsonPrimitive.isNumber) {
            throw MemoryPinFormatException("pin $index has no number field '$field'")
        }
        return value.asDouble
    }

    /**
     * Writes every non-ASCII character as a JSON \u escape, so the stored text is plain ASCII.
     * [推論] SharedPreferences writes its XML file as UTF-8, which cannot hold a lone surrogate
     * (half an emoji left by an input method); escaped, it survives and decodes back unchanged.
     * [推論] Outside string values Gson only emits ASCII, so escaping the whole text is safe.
     */
    private fun escapeNonAscii(json: String): String = buildString(json.length) {
        for (character in json) {
            if (character <= LAST_PRINTABLE_ASCII) {
                append(character)
            } else {
                append("\\u").append(String.format(Locale.ROOT, "%04x", character.code))
            }
        }
    }
}
