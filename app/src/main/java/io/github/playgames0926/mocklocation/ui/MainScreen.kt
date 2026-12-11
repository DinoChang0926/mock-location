package io.github.playgames0926.mocklocation.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.playgames0926.mocklocation.R
import io.github.playgames0926.mocklocation.coordinate.Coordinate
import io.github.playgames0926.mocklocation.coordinate.CoordinateParseError
import io.github.playgames0926.mocklocation.coordinate.CoordinateParseResult
import io.github.playgames0926.mocklocation.coordinate.CoordinateParser
import io.github.playgames0926.mocklocation.memory.MemoryPinStore
import io.github.playgames0926.mocklocation.mock.MockLocationPermission
import io.github.playgames0926.mocklocation.mock.MockLocationService
import io.github.playgames0926.mocklocation.mock.MockLocationStatus
import io.github.playgames0926.mocklocation.mock.MockLocationStatusHolder

private val coordinateSaver = listSaver<Coordinate?, Double>(
    save = { coordinate -> if (coordinate == null) emptyList() else listOf(coordinate.latitude, coordinate.longitude) },
    restore = { values -> if (values.isEmpty()) null else Coordinate(values[0], values[1]) },
)

private val runtimePermissions: Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val status by MockLocationStatusHolder.status.collectAsStateWithLifecycle()
    val lastPushedCoordinate by MockLocationStatusHolder.lastPushedCoordinate.collectAsStateWithLifecycle()
    val memoryPins by MemoryPinStore.pins.collectAsStateWithLifecycle()
    val memoryLoadFailed by MemoryPinStore.loadFailed.collectAsStateWithLifecycle()
    val hiddenGroups by MemoryPinStore.hiddenGroups.collectAsStateWithLifecycle()
    // Hidden groups stay in the list but leave the map, so they can neither be seen nor tapped there.
    val mapPins = remember(memoryPins, hiddenGroups) { memoryPins.filter { pin -> pin.group !in hiddenGroups } }
    var showMemoryList by rememberSaveable { mutableStateOf(false) }
    var actionsExpanded by rememberSaveable { mutableStateOf(false) }
    // The coordinate the user pressed Start for; it becomes a pin only once the service has pushed it.
    var pendingStart by remember { mutableStateOf<Coordinate?>(null) }
    var target by rememberSaveable(stateSaver = coordinateSaver) { mutableStateOf(null) }
    var coordinateText by rememberSaveable { mutableStateOf("") }
    var coordinateError by rememberSaveable { mutableStateOf<CoordinateParseError?>(null) }
    var focusRequest by remember { mutableStateOf<CameraFocusRequest?>(null) }
    var isMockAppSelected by remember { mutableStateOf(MockLocationPermission.isSelectedAsMockApp(context)) }
    var permissionDenied by remember { mutableStateOf(false) }

    // The user comes back from Developer options through onResume, so re-check there.
    LifecycleResumeEffect(Unit) {
        isMockAppSelected = MockLocationPermission.isSelectedAsMockApp(context)
        onPauseOrDispose { }
    }

    // Reopening the app while the service runs: show the point being mocked.
    LaunchedEffect(status) {
        val running = status as? MockLocationStatus.Running ?: return@LaunchedEffect
        if (target == null) {
            target = running.coordinate
            coordinateText = running.coordinate.toText()
        }
    }

    // Only a Start press sets pendingStart (selectTarget never does, and Start is shown only when not running),
    // so moving the target while running is never recorded.
    // Recorded on the first push every sink accepted, not on Running: runPushLoop publishes Running before it pushes.
    LaunchedEffect(lastPushedCoordinate) {
        val pending = pendingStart ?: return@LaunchedEffect
        if (lastPushedCoordinate == pending) {
            MemoryPinStore.recordStart(pending)
            pendingStart = null
        }
    }
    LaunchedEffect(status) {
        if (status is MockLocationStatus.Failed) pendingStart = null
    }

    val isRunning = status is MockLocationStatus.Running

    fun selectTarget(coordinate: Coordinate) {
        target = coordinate
        // Moving the target while running updates the service on the spot.
        if (isRunning) MockLocationService.start(context, coordinate)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val hasFineLocation = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        permissionDenied = !hasFineLocation
        val currentTarget = target
        if (hasFineLocation && currentTarget != null) {
            pendingStart = currentTarget
            MockLocationService.start(context, currentTarget)
        }
    }

    fun selectAndFocus(coordinate: Coordinate) {
        coordinateText = coordinate.toText()
        coordinateError = null
        selectTarget(coordinate)
        focusRequest = CameraFocusRequest(coordinate)
    }

    fun applyCoordinateText() {
        when (val result = CoordinateParser.parse(coordinateText)) {
            is CoordinateParseResult.Success -> {
                coordinateError = null
                selectTarget(result.coordinate)
                focusRequest = CameraFocusRequest(result.coordinate)
            }
            is CoordinateParseResult.Failure -> coordinateError = result.error
        }
    }

    Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        if (!isMockAppSelected) {
            MockAppGuide(onOpenDeveloperOptions = {
                context.startActivity(MockLocationPermission.developerOptionsIntent())
            })
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = coordinateText,
                onValueChange = {
                    coordinateText = it
                    coordinateError = null
                },
                modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.coordinate_label)) },
                placeholder = { Text(stringResource(R.string.coordinate_placeholder)) },
                singleLine = true,
                isError = coordinateError != null,
                supportingText = coordinateError?.let { error -> { Text(coordinateErrorText(error)) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { applyCoordinateText() }),
            )
            Button(onClick = { applyCoordinateText() }) {
                Text(stringResource(R.string.action_apply))
            }
            val toggleDescription = stringResource(if (actionsExpanded) R.string.action_collapse else R.string.action_expand)
            OutlinedButton(
                onClick = { actionsExpanded = !actionsExpanded },
                modifier = Modifier.semantics { contentDescription = toggleDescription },
            ) {
                Text(stringResource(if (actionsExpanded) R.string.symbol_collapse else R.string.symbol_expand))
            }
        }

        // Only the toggle above changes actionsExpanded, so the row stays open after Memory or Clear.
        if (actionsExpanded) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                OutlinedButton(onClick = { showMemoryList = true }) {
                    Text(stringResource(R.string.action_memory))
                }
                // Clears only the typed text; the map target and a running mock are left as they are.
                OutlinedButton(
                    onClick = {
                        coordinateText = ""
                        coordinateError = null
                    },
                    enabled = coordinateText.isNotEmpty() || coordinateError != null,
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            }
        }

        TargetMap(
            target = target,
            pins = mapPins,
            focusRequest = focusRequest,
            onPick = { coordinate ->
                coordinateText = coordinate.toText()
                coordinateError = null
                selectTarget(coordinate)
            },
            onPinPick = { pin -> selectAndFocus(pin.coordinate) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )

        ControlBar(
            status = status,
            target = target,
            permissionDenied = permissionDenied,
            canStart = target != null && isMockAppSelected,
            onStart = { permissionLauncher.launch(runtimePermissions) },
            onStop = { MockLocationService.stop(context) },
        )
    }

    if (showMemoryList) {
        MemoryPinListDialog(
            pins = memoryPins,
            loadFailed = memoryLoadFailed,
            onSelect = { pin ->
                selectAndFocus(pin.coordinate)
                showMemoryList = false
            },
            onRename = { pin, newName -> MemoryPinStore.rename(pin.coordinate, newName) },
            onDelete = { pin -> MemoryPinStore.delete(pin.coordinate) },
            onDismiss = { showMemoryList = false },
        )
    }
}

@Composable
private fun MockAppGuide(onOpenDeveloperOptions: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.mock_app_not_selected))
            Button(onClick = onOpenDeveloperOptions) {
                Text(stringResource(R.string.action_open_developer_options))
            }
        }
    }
}

@Composable
private fun ControlBar(
    status: MockLocationStatus,
    target: Coordinate?,
    permissionDenied: Boolean,
    canStart: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = statusText(status, target, permissionDenied),
            modifier = Modifier.weight(1f),
            color = if (status is MockLocationStatus.Failed || permissionDenied) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        if (status is MockLocationStatus.Running) {
            Button(onClick = onStop) { Text(stringResource(R.string.action_stop)) }
        } else {
            Button(onClick = onStart, enabled = canStart) { Text(stringResource(R.string.action_start)) }
        }
    }
}

@Composable
private fun statusText(status: MockLocationStatus, target: Coordinate?, permissionDenied: Boolean): String =
    when {
        status is MockLocationStatus.Running -> stringResource(R.string.status_running, status.coordinate.toText())
        status is MockLocationStatus.Failed -> stringResource(R.string.status_failed, status.message)
        permissionDenied -> stringResource(R.string.error_permission_denied)
        target != null -> stringResource(R.string.status_idle, target.toText())
        else -> stringResource(R.string.status_idle_no_target)
    }

@Composable
private fun coordinateErrorText(error: CoordinateParseError): String = stringResource(
    when (error) {
        CoordinateParseError.InvalidFormat -> R.string.coordinate_error_format
        CoordinateParseError.LatitudeOutOfRange -> R.string.coordinate_error_latitude
        CoordinateParseError.LongitudeOutOfRange -> R.string.coordinate_error_longitude
    },
)
