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
 * Pins as a JSON array of {latitude, longitude, name, group}. Gson's tree API is used instead of reflection,
 * so a missing or mistyped field fails with a message instead of producing a pin with a null field.
 * The group field is optional, so stored data and files from before groups existed still read.
 */
object MemoryPinCodec {
    private const val LATITUDE = "latitude"
    private const val LONGITUDE = "longitude"
    private const val NAME = "name"
    private const val GROUP = "group"
    private const val LAST_PRINTABLE_ASCII = '~'
    const val MAXIMUM_TEXT_LENGTH = 100

    fun encode(pins: List<MemoryPin>): String {
        val array = JsonArray()
        for (pin in pins) {
            array.add(
                JsonObject().apply {
                    addProperty(LATITUDE, pin.coordinate.latitude)
                    addProperty(LONGITUDE, pin.coordinate.longitude)
                    addProperty(NAME, pin.name)
                    addProperty(GROUP, pin.group)
                },
            )
        }
        return escapeNonAscii(array.toString())
    }

    /** A pin without a group field, or with a blank one, goes into [defaultGroup]. */
    fun decode(text: String, defaultGroup: String = MemoryPinBook.UNGROUPED): List<MemoryPin> {
        val root = try {
            JsonParser.parseString(text)
        } catch (exception: JsonParseException) {
            throw MemoryPinFormatException("不是有效的 JSON 檔", exception)
        }
        if (!root.isJsonArray) throw MemoryPinFormatException("檔案內容不是圖釘清單")
        return root.asJsonArray.mapIndexed { index, element -> decodePin(index, element, defaultGroup) }
    }

    /** Messages are shown to the user, so pins are counted from 1. */
    private fun decodePin(index: Int, element: JsonElement, defaultGroup: String): MemoryPin {
        val pinNumber = index + 1
        if (!element.isJsonObject) throw MemoryPinFormatException("第 $pinNumber 個圖釘格式不對")
        val pin = element.asJsonObject
        val latitude = readDouble(pin, pinNumber, LATITUDE)
        val longitude = readDouble(pin, pinNumber, LONGITUDE)
        if (latitude !in Coordinate.MINIMUM_LATITUDE..Coordinate.MAXIMUM_LATITUDE ||
            longitude !in Coordinate.MINIMUM_LONGITUDE..Coordinate.MAXIMUM_LONGITUDE
        ) {
            throw MemoryPinFormatException("第 $pinNumber 個圖釘座標超出範圍：$latitude,$longitude")
        }
        val name = pin.get(NAME)
        if (name == null || !name.isJsonPrimitive || !name.asJsonPrimitive.isString) {
            throw MemoryPinFormatException("第 $pinNumber 個圖釘缺少文字欄位「$NAME」")
        }
        val group = pin.get(GROUP)
        if (group != null && (!group.isJsonPrimitive || !group.asJsonPrimitive.isString)) {
            throw MemoryPinFormatException("第 $pinNumber 個圖釘的「$GROUP」欄位不是文字")
        }
        val groupName = group?.asString?.trim().orEmpty().ifEmpty { defaultGroup }
        return MemoryPin(Coordinate(latitude, longitude), name.asString, MemoryPinBook.normalizeGroupName(groupName))
    }

    /**
     * Cuts imported names and group names down to [MAXIMUM_TEXT_LENGTH] characters, so one crafted file cannot
     * put a million-character label on the list (user's decision on 2026-12-11, #23: shorten instead of refusing).
     * Only imports call this; data already on the phone, including names the user typed, is read unchanged.
     */
    fun limitTextLength(pins: List<MemoryPin>): List<MemoryPin> = pins.map { pin ->
        pin.copy(name = limitLength(pin.name), group = MemoryPinBook.normalizeGroupName(limitLength(pin.group)))
    }

    /** Counts code points, so an emoji is never split into a lone surrogate. */
    private fun limitLength(text: String): String {
        if (text.codePointCount(0, text.length) <= MAXIMUM_TEXT_LENGTH) return text
        return text.substring(0, text.offsetByCodePoints(0, MAXIMUM_TEXT_LENGTH))
    }

    private fun readDouble(pin: JsonObject, pinNumber: Int, field: String): Double {
        val value = pin.get(field)
        if (value == null || !value.isJsonPrimitive || !value.asJsonPrimitive.isNumber) {
            throw MemoryPinFormatException("第 $pinNumber 個圖釘缺少數字欄位「$field」")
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
