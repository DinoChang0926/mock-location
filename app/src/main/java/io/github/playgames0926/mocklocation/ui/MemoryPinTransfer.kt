package io.github.playgames0926.mocklocation.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import io.github.playgames0926.mocklocation.memory.MemoryPin
import io.github.playgames0926.mocklocation.memory.MemoryPinCodec
import io.github.playgames0926.mocklocation.memory.MemoryPinFormatException
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Reads and writes pin export files, and builds the share intent. Every failure is thrown to the caller to show. */
object MemoryPinTransfer {
    const val FILE_MIME_TYPE = "application/json"

    /** The picker accepts any type. [推論] Files saved from chat apps or cloud drives may lose the JSON type; not checked per app. */
    val IMPORT_MIME_TYPES = arrayOf("*/*")

    /**
     * Upper bound on an import file. On a device (2026-12-11) an export of two pins measured 145 bytes and a
     * 750-pin list 62,872 bytes, so a real pin file stays far below this.
     * [推論] A picked video or other large file read whole could run out of memory, so larger files are refused unread.
     */
    private const val MAXIMUM_IMPORT_BYTES = 1_000_000
    private const val BYTES_PER_MEGABYTE = 1_000_000

    /** Must match the authority declared for the FileProvider in the manifest. */
    private const val FILE_PROVIDER_SUFFIX = ".fileprovider"

    /** Cache subfolder shared through the FileProvider; must match res/xml/file_paths.xml. */
    private const val SHARE_FOLDER = "exports"

    /** Characters file systems reject in a name; a group name may contain any of them. */
    private val UNSAFE_FILE_NAME_CHARACTERS = Regex("""[\\/:*?"<>|]""")

    private const val JSON_EXTENSION = ".json"

    /** Exporting one group puts its name in the file name, e.g. mock-location-pins-tw-20261211.json. */
    fun exportFileName(group: String? = null): String {
        val groupPart = group?.let { name -> UNSAFE_FILE_NAME_CHARACTERS.replace(name, "_") + "-" }.orEmpty()
        return "mock-location-pins-" + groupPart + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + JSON_EXTENSION
    }

    /** The picked file's name without a .json extension, offered as the import group; null when the provider has none. */
    fun suggestedGroupName(context: Context, uri: Uri): String? {
        // The name is only a suggestion the user can edit, so a provider refusing the query must not block the import.
        // [推論] If the provider also refuses to open the file, readPins throws and the import shows that error.
        val cursor = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        } catch (exception: SecurityException) {
            null
        } catch (exception: IllegalArgumentException) {
            null
        } ?: return null
        val displayName = cursor.use { rows -> if (rows.moveToFirst()) rows.getString(0) else null } ?: return null
        return displayName.removeSuffix(JSON_EXTENSION).trim().ifEmpty { null }
    }

    fun writeText(context: Context, uri: Uri, text: String) {
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("無法寫入這個位置")
        stream.use { output -> output.write(text.toByteArray(Charsets.UTF_8)) }
    }

    /** Pins without a group in the file go into [defaultGroup]; pins exported with a group keep it. */
    fun readPins(context: Context, uri: Uri, defaultGroup: String): List<MemoryPin> {
        val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("無法開啟這個檔案")
        val bytes = stream.use { input -> readAtMost(input, MAXIMUM_IMPORT_BYTES + 1) }
        if (bytes.size > MAXIMUM_IMPORT_BYTES) throw MemoryPinFormatException("檔案太大（上限 ${MAXIMUM_IMPORT_BYTES / BYTES_PER_MEGABYTE} MB），不像是圖釘檔")
        return MemoryPinCodec.limitTextLength(MemoryPinCodec.decode(bytes.toString(Charsets.UTF_8), defaultGroup))
    }

    /** Used instead of InputStream.readNBytes: [推論] it was added in API 33 per the Android reference, and minSdk is 26. */
    private fun readAtMost(input: InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (output.size() < limit) {
            val count = input.read(buffer, 0, minOf(buffer.size, limit - output.size()))
            if (count < 0) break
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    /** Writes the text to a cache file and returns a chooser that lets the receiving app read it. */
    fun shareIntent(context: Context, text: String, chooserTitle: String, group: String? = null): Intent {
        val folder = File(context.cacheDir, SHARE_FOLDER).apply { mkdirs() }
        val file = File(folder, exportFileName(group))
        file.writeText(text, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = FILE_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, chooserTitle)
    }
}
