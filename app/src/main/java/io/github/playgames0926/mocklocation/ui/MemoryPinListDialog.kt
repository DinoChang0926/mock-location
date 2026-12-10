package io.github.playgames0926.mocklocation.ui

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.playgames0926.mocklocation.R
import io.github.playgames0926.mocklocation.memory.MemoryPin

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
