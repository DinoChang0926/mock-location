package io.github.playgames0926.mocklocation.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.playgames0926.mocklocation.R
import io.github.playgames0926.mocklocation.memory.MemoryPin
import io.github.playgames0926.mocklocation.memory.MemoryPinBook
import io.github.playgames0926.mocklocation.memory.MemoryPinFormatException
import io.github.playgames0926.mocklocation.memory.MemoryPinStore
import java.io.IOException

/**
 * Full-screen list of remembered pins, folded by group. A Dialog is its own window, so [推論] taps on the list
 * never reach the map below, and the map stays loaded instead of being destroyed and rebuilt.
 * Group, import and export actions go straight to [MemoryPinStore]; pin select, rename and delete stay callbacks.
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
    val context = LocalContext.current
    val hiddenGroups by MemoryPinStore.hiddenGroups.collectAsStateWithLifecycle()
    val groupNames = remember(pins) { MemoryPinBook.groupNames(pins) }
    val pinsByGroup = remember(pins) { pins.groupBy { pin -> pin.group } }
    val shareChooserTitle = stringResource(R.string.memory_share_chooser)

    // Groups start folded on every opening (decided with the user on 2026-12-11).
    var expandedGroups by remember { mutableStateOf(emptySet<String>()) }
    var renaming by remember { mutableStateOf<MemoryPin?>(null) }
    var deleting by remember { mutableStateOf<MemoryPin?>(null) }
    var moving by remember { mutableStateOf<MemoryPin?>(null) }
    var renamingGroup by remember { mutableStateOf<String?>(null) }
    var movingGroup by remember { mutableStateOf<String?>(null) }
    var deletingGroup by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<PendingImport?>(null) }
    // Pins read from a file above LARGE_IMPORT_PIN_COUNT, waiting for the user to confirm the import.
    var largeImport by remember { mutableStateOf<List<MemoryPin>?>(null) }
    // The group the save-as screen is writing; null exports every pin. Saveable, because the Activity can be
    // recreated while the save-as screen is open, and losing it would silently export every pin instead.
    var exportingGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var outcome by remember { mutableStateOf<TransferOutcome?>(null) }

    fun reason(exception: Exception): String = exception.message ?: exception.javaClass.simpleName

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val suggestion = MemoryPinTransfer.suggestedGroupName(context, uri) ?: MemoryPinBook.UNGROUPED
        pendingImport = PendingImport(uri, suggestion)
    }

    fun addImportedPins(pins: List<MemoryPin>) {
        val result = MemoryPinStore.importPins(pins)
        outcome = TransferOutcome(R.string.memory_import_result, listOf(result.addedCount, result.skippedCount), isError = false)
    }

    fun runImport(uri: Uri, group: String) {
        val pins = try {
            MemoryPinTransfer.readPins(context, uri, MemoryPinBook.normalizeGroupName(group))
        } catch (exception: MemoryPinFormatException) {
            outcome = TransferOutcome(R.string.memory_import_failed, listOf(reason(exception)), isError = true)
            return
        } catch (exception: IOException) {
            outcome = TransferOutcome(R.string.memory_import_failed, listOf(reason(exception)), isError = true)
            return
        } catch (exception: SecurityException) {
            outcome = TransferOutcome(R.string.memory_import_failed, listOf(reason(exception)), isError = true)
            return
        }
        // A large file is only warned about, never refused (user's decision on 2026-12-11, #20).
        if (pins.size > LARGE_IMPORT_PIN_COUNT) {
            outcome = null
            largeImport = pins
        } else {
            addImportedPins(pins)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(MemoryPinTransfer.FILE_MIME_TYPE),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val group = exportingGroup
        outcome = try {
            MemoryPinTransfer.writeText(context, uri, MemoryPinStore.exportText(group))
            val count = MemoryPinStore.pins.value.count { pin -> group == null || pin.group == group }
            TransferOutcome(R.string.memory_export_done, listOf(count), isError = false)
        } catch (exception: IOException) {
            TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
        } catch (exception: SecurityException) {
            TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
        }
    }

    fun exportToFile(group: String?) {
        exportingGroup = group
        exportLauncher.launch(MemoryPinTransfer.exportFileName(group))
    }

    fun share(group: String?) {
        try {
            context.startActivity(MemoryPinTransfer.shareIntent(context, MemoryPinStore.exportText(group), shareChooserTitle, group))
            outcome = null
        } catch (exception: IOException) {
            outcome = TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
        } catch (exception: IllegalArgumentException) {
            outcome = TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
        } catch (exception: ActivityNotFoundException) {
            outcome = TransferOutcome(R.string.memory_export_failed, listOf(reason(exception)), isError = true)
        }
    }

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
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = { importLauncher.launch(MemoryPinTransfer.IMPORT_MIME_TYPES) }) {
                        Text(stringResource(R.string.memory_import))
                    }
                    TextButton(enabled = pins.isNotEmpty(), onClick = { exportToFile(null) }) {
                        Text(stringResource(R.string.memory_export))
                    }
                    TextButton(enabled = pins.isNotEmpty(), onClick = { share(null) }) {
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
                    for (group in groupNames) {
                        val groupPins = pinsByGroup[group].orEmpty()
                        val expanded = group in expandedGroups
                        item(key = "group:$group") {
                            GroupHeader(
                                group = group,
                                count = groupPins.size,
                                expanded = expanded,
                                hidden = group in hiddenGroups,
                                onToggleExpanded = {
                                    expandedGroups = if (expanded) expandedGroups - group else expandedGroups + group
                                },
                                onToggleHidden = { MemoryPinStore.setGroupVisible(group, visible = group in hiddenGroups) },
                                onRename = { renamingGroup = group },
                                onMoveAll = { movingGroup = group },
                                onExport = { exportToFile(group) },
                                onShare = { share(group) },
                                onDelete = { deletingGroup = group },
                            )
                            HorizontalDivider()
                        }
                        if (expanded) {
                            items(groupPins, key = { pin -> pin.coordinate.toText() }) { pin ->
                                MemoryPinRow(
                                    pin = pin,
                                    onSelect = { onSelect(pin) },
                                    onMove = { moving = pin },
                                    onRename = { renaming = pin },
                                    onDelete = { deleting = pin },
                                )
                                HorizontalDivider()
                            }
                        }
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

    moving?.let { pin ->
        GroupNameDialog(
            titleId = R.string.memory_move_title,
            initialName = pin.group,
            existingGroups = groupNames,
            confirmId = R.string.action_move,
            onConfirm = { group ->
                MemoryPinStore.moveToGroup(pin.coordinate, group)
                moving = null
            },
            onDismiss = { moving = null },
        )
    }

    renamingGroup?.let { group ->
        GroupNameDialog(
            titleId = R.string.memory_group_rename_title,
            initialName = group,
            existingGroups = groupNames - group,
            confirmId = R.string.action_save,
            onConfirm = { newName ->
                MemoryPinStore.renameGroup(group, newName)
                // Keep the group open under its new name if it was open.
                if (group in expandedGroups) expandedGroups = expandedGroups - group + MemoryPinBook.normalizeGroupName(newName)
                renamingGroup = null
            },
            onDismiss = { renamingGroup = null },
        )
    }

    movingGroup?.let { group ->
        GroupNameDialog(
            titleId = R.string.memory_group_move_title,
            initialName = "",
            existingGroups = groupNames - group,
            confirmId = R.string.action_move,
            blockedName = group,
            onConfirm = { target ->
                MemoryPinStore.moveGroup(group, target)
                // Open the target so the user sees where the pins went.
                expandedGroups = expandedGroups - group + MemoryPinBook.normalizeGroupName(target)
                movingGroup = null
            },
            onDismiss = { movingGroup = null },
        )
    }

    deletingGroup?.let { group ->
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            title = { Text(stringResource(R.string.memory_group_delete_title)) },
            text = { Text(stringResource(R.string.memory_group_delete_message, group, pinsByGroup[group].orEmpty().size)) },
            confirmButton = {
                TextButton(onClick = {
                    MemoryPinStore.deleteGroup(group)
                    deletingGroup = null
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { deletingGroup = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    pendingImport?.let { request ->
        GroupNameDialog(
            titleId = R.string.memory_import_group_title,
            initialName = request.suggestedGroup,
            existingGroups = groupNames,
            confirmId = R.string.memory_import,
            onConfirm = { group ->
                pendingImport = null
                runImport(request.uri, group)
            },
            onDismiss = { pendingImport = null },
        )
    }

    largeImport?.let { pins ->
        AlertDialog(
            onDismissRequest = { largeImport = null },
            title = { Text(stringResource(R.string.memory_import_large_title)) },
            text = { Text(stringResource(R.string.memory_import_large_message, pins.size)) },
            confirmButton = {
                TextButton(onClick = {
                    largeImport = null
                    addImportedPins(pins)
                }) { Text(stringResource(R.string.memory_import)) }
            },
            dismissButton = { TextButton(onClick = { largeImport = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/**
 * Above this many pins an import asks first. Importing compares each new pin with every stored pin on the main
 * thread, so a crafted large file can freeze the app [推論: security review of PR #19, not measured]. The user's
 * largest real file holds 158 pins.
 */
private const val LARGE_IMPORT_PIN_COUNT = 1_000

/** A file picked for import, waiting for the user to confirm which group its ungrouped pins go into. */
private data class PendingImport(val uri: Uri, val suggestedGroup: String)

/** Kept as a string id plus arguments, so the text follows a language or configuration change. */
private data class TransferOutcome(@StringRes val messageId: Int, val arguments: List<Any>, val isError: Boolean)

@Composable
private fun GroupHeader(
    group: String,
    count: Int,
    expanded: Boolean,
    hidden: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleHidden: () -> Unit,
    onRename: () -> Unit,
    onMoveAll: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val isUngrouped = group == MemoryPinBook.UNGROUPED
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleExpanded).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(if (expanded) R.string.memory_group_expanded else R.string.memory_group_folded, group, count),
                style = MaterialTheme.typography.titleMedium,
            )
            if (hidden) {
                Text(
                    text = stringResource(R.string.memory_group_hidden),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(onClick = onToggleHidden) {
            Text(stringResource(if (hidden) R.string.action_show_on_map else R.string.action_hide_on_map))
        }
        Box {
            TextButton(onClick = { menuOpen = true }) { Text(stringResource(R.string.action_manage)) }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                if (!isUngrouped) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.action_rename)) }, onClick = {
                        menuOpen = false
                        onRename()
                    })
                }
                DropdownMenuItem(text = { Text(stringResource(R.string.memory_group_move_all)) }, onClick = {
                    menuOpen = false
                    onMoveAll()
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.memory_export)) }, onClick = {
                    menuOpen = false
                    onExport()
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.memory_share)) }, onClick = {
                    menuOpen = false
                    onShare()
                })
                if (!isUngrouped) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.memory_group_delete)) }, onClick = {
                        menuOpen = false
                        onDelete()
                    })
                }
            }
        }
    }
}

@Composable
private fun MemoryPinRow(pin: MemoryPin, onSelect: () -> Unit, onMove: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(start = 32.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = pin.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = pin.coordinate.toText(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onMove) { Text(stringResource(R.string.action_move)) }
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

/** Asks for a group name: typed as a new group, or picked from the existing ones listed underneath. */
@Composable
private fun GroupNameDialog(
    @StringRes titleId: Int,
    initialName: String,
    existingGroups: List<String>,
    @StringRes confirmId: Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    // A name that would make confirming do nothing, such as the group being moved; confirm is disabled for it.
    blockedName: String? = null,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val canConfirm = MemoryPinBook.normalizeGroupName(name) != blockedName
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleId)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    supportingText = { Text(stringResource(R.string.memory_group_hint)) },
                )
                LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                    items(existingGroups) { group ->
                        TextButton(onClick = { name = group }) { Text(group) }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = canConfirm, onClick = { onConfirm(name) }) { Text(stringResource(confirmId)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
