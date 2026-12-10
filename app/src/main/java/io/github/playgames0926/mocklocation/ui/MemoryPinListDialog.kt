package io.github.playgames0926.mocklocation.ui

import android.content.ActivityNotFoundException
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.playgames0926.mocklocation.R
import io.github.playgames0926.mocklocation.memory.MemoryPin
import io.github.playgames0926.mocklocation.memory.MemoryPinFormatException
import io.github.playgames0926.mocklocation.memory.MemoryPinStore
import java.io.IOException

/**
 * Full-screen list of remembered pins. A Dialog is its own window, so [推論] taps on the list never reach
 * the map below, and the map stays loaded instead of being destroyed and rebuilt.
 */
@Composable
fun MemoryPinListDialog(
    pins: List<MemoryPin>,
    loadFailed: Boolean,
    onSelect: (MemoryPin) -> Unit,
    onRename: (MemoryPin, String) -> Unit,
    onDelete: (MemoryPin) -> Unit,
    onDismiss: () -> Unit,
) {
    var renaming by remember { mutableStateOf<MemoryPin?>(null) }
    var deleting by remember { mutableStateOf<MemoryPin?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.memory_list_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
                }
                TransferBar(hasPins = pins.isNotEmpty())
                if (loadFailed) {
                    Text(
                        text = stringResource(R.string.memory_load_failed),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                if (pins.isEmpty()) {
                    Text(
                        text = stringResource(R.string.memory_list_empty),
                        modifier = Modifier.padding(16.dp),
                    )
                }
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(pins, key = { pin -> pin.coordinate.toText() }) { pin ->
                        MemoryPinRow(
                            pin = pin,
                            onSelect = { onSelect(pin) },
                            onRename = { renaming = pin },
                            onDelete = { deleting = pin },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    renaming?.let { pin ->
        RenameDialog(
            pin = pin,
            onConfirm = { newName ->
                onRename(pin, newName)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }

    deleting?.let { pin ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.memory_delete_title)) },
            text = { Text(stringResource(R.string.memory_delete_message, pin.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(pin)
                    deleting = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** Import, export-to-file and share buttons, with the outcome of the last action shown underneath. */
@Composable
private fun TransferBar(hasPins: Boolean) {
    val context = LocalContext.current
    var outcome by remember { mutableStateOf<TransferOutcome?>(null) }
    val shareChooserTitle = stringResource(R.string.memory_share_chooser)

    fun reason(exception: Exception): String = exception.message ?: exception.javaClass.simpleName

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        outcome = try {
            val result = MemoryPinStore.importPins(MemoryPinTransfer.readPins(context, uri))
            TransferOutcome(R.string.memory_import_result, listOf(result.addedCount, result.skippedCount), isError = false)
        } catch (exception: MemoryPinFormatException) {
            TransferOutcome(R.string.memory_import_failed, listOf(reason(exception)), isError = true)
        } catch (exception: IOException) {
            TransferOutcome(R.string.memory_import_failed, listOf(reason(exception)), isError = true)
        } catch (exception: SecurityException) {
            TransferOutcome(R.string.memory_import_failed, listOf(reason(exception)), isError = true)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(MemoryPinTransfer.FILE_MIME_TYPE),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        outcome = try {
            MemoryPinTransfer.writeText(context, uri, MemoryPinStore.exportText())
            TransferOutcome(R.string.memory_export_done, listOf(MemoryPinStore.pins.value.size), isError = false)
        } catch (exception: IOException) {
            TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
        } catch (exception: SecurityException) {
            TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextButton(onClick = { importLauncher.launch(MemoryPinTransfer.IMPORT_MIME_TYPES) }) {
            Text(stringResource(R.string.memory_import))
        }
        TextButton(enabled = hasPins, onClick = { exportLauncher.launch(MemoryPinTransfer.exportFileName()) }) {
            Text(stringResource(R.string.memory_export))
        }
        TextButton(enabled = hasPins, onClick = {
            try {
                context.startActivity(MemoryPinTransfer.shareIntent(context, MemoryPinStore.exportText(), shareChooserTitle))
                outcome = null
            } catch (exception: IOException) {
                outcome = TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
            } catch (exception: IllegalArgumentException) {
                outcome = TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
            } catch (exception: ActivityNotFoundException) {
                outcome = TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
            }
        }) {
            Text(stringResource(R.string.memory_share))
        }
    }
    outcome?.let { shown ->
        Text(
            text = stringResource(shown.messageId, *shown.arguments.toTypedArray()),
            color = if (shown.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

/** Kept as a string id plus arguments, so the text follows a language or configuration change. */
private data class TransferOutcome(@StringRes val messageId: Int, val arguments: List<Any>, val isError: Boolean)

@Composable
private fun MemoryPinRow(pin: MemoryPin, onSelect: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = pin.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = pin.coordinate.toText(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onRename) { Text(stringResource(R.string.action_rename)) }
        TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete)) }
    }
}

@Composable
private fun RenameDialog(pin: MemoryPin, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember(pin) { mutableStateOf(pin.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.memory_rename_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                supportingText = { Text(stringResource(R.string.memory_rename_hint)) },
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
