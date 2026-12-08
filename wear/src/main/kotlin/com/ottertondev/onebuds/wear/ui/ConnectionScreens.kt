package com.ottertondev.onebuds.wear.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText

/**
 * Screen 1. First run: this watch has never held a buds connection.
 *
 * The only useful action is to send the user to Bluetooth settings, because
 * pairing happens there — this app deliberately never scans or pairs.
 */
@Composable
fun NewDisconnectedScreen(onOpenBluetoothSettings: () -> Unit) {
    ScreenScaffold(timeText = { TimeText() }) { padding ->
        ScalingLazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding),
            state = rememberScalingLazyListState(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { ListHeader { Text("OneBuds") } }

            item {
                Card(onClick = {}, enabled = false, colors = CardDefaults.cardColors()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "No buds yet",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Pair your Galaxy Buds with this watch in Bluetooth settings first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            item {
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onOpenBluetoothSettings,
                ) { Text("Open Bluetooth settings") }
            }

            item {
                Text(
                    text = "OneBuds never scans for devices.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Screen 2. A buds connection has been used before and is not open right now.
 */
@Composable
fun SavedDisconnectedScreen(
    device: DeviceRecord,
    onConnect: () -> Unit,
    onChangeDevice: () -> Unit,
) {
    ScreenScaffold(timeText = { TimeText() }) { padding ->
        ScalingLazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding),
            state = rememberScalingLazyListState(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { ListHeader { Text("OneBuds") } }

            item {
                Card(onClick = onConnect) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = device.name,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Disconnected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                Button(modifier = Modifier.fillMaxWidth(), onClick = onConnect) {
                    Text("Connect")
                }
            }

            item {
                Button(modifier = Modifier.fillMaxWidth(), onClick = onChangeDevice) {
                    Text("Change device")
                }
            }
        }
    }
}

/**
 * Screen 3. A connection attempt is in flight.
 *
 * Deliberately cancellable: an RFCOMM connect can take a few seconds and a watch
 * user should never be trapped on a spinner.
 */
@Composable
fun SavedConnectingScreen(
    device: DeviceRecord,
    onCancel: () -> Unit,
) {
    ScreenScaffold(timeText = { TimeText() }) { padding ->
        ScalingLazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding),
            state = rememberScalingLazyListState(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { ListHeader { Text("OneBuds") } }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "Connecting to ${device.name}",
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            item {
                Button(modifier = Modifier.fillMaxWidth(), onClick = onCancel) {
                    Text("Cancel")
                }
            }
        }
    }
}

/**
 * Screen 4. The attempt failed.
 *
 * The copy names the one thing that fixes it. [FailureReason] exists precisely so
 * this screen never has to say "something went wrong".
 */
@Composable
fun SavedFailedScreen(
    device: DeviceRecord,
    reason: FailureReason,
    onRetry: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onChangeDevice: () -> Unit,
) {
    ScreenScaffold(timeText = { TimeText() }) { padding ->
        ScalingLazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding),
            state = rememberScalingLazyListState(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { ListHeader { Text("OneBuds") } }

            item {
                Card(
                    onClick = {},
                    enabled = false,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Could not connect",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = reason.explanation(device),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            if (reason.needsBluetoothSettings) {
                item {
                    Button(modifier = Modifier.fillMaxWidth(), onClick = onOpenBluetoothSettings) {
                        Text("Bluetooth settings")
                    }
                }
            }

            item {
                Button(modifier = Modifier.fillMaxWidth(), onClick = onRetry) {
                    Text("Try again")
                }
            }

            item {
                Button(modifier = Modifier.fillMaxWidth(), onClick = onChangeDevice) {
                    Text("Change device")
                }
            }
        }
    }
}

/**
 * Screens 5 and 6. The picker, with the device currently being connected to
 * marked so the list never looks stuck.
 */
@Composable
fun ChangeDeviceScreen(
    devices: List<DeviceRecord>,
    lastUsed: DeviceRecord?,
    connectingTo: DeviceRecord?,
    onSelect: (DeviceRecord) -> Unit,
) {
    ScreenScaffold(timeText = { TimeText() }) { padding ->
        if (devices.isEmpty()) {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxWidth().padding(padding),
                state = rememberScalingLazyListState(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item { ListHeader { Text("Change device") } }
                item {
                    Text(
                        text = "No buds have been paired with this watch yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            return@ScreenScaffold
        }

        ScalingLazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding),
            state = rememberScalingLazyListState(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item { ListHeader { Text("Change device") } }

            items(devices, key = { it.address }) { device ->
                val isConnecting = connectingTo?.address == device.address
                Card(onClick = { if (!isConnecting) onSelect(device) }) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = device.name,
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = when {
                                isConnecting -> "Connecting…"
                                lastUsed?.address == device.address -> "Last used"
                                else -> device.modelName ?: "Saved"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isConnecting) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

private val FailureReason.needsBluetoothSettings: Boolean
    get() = when (this) {
        FailureReason.BluetoothOff,
        FailureReason.PermissionMissing,
        FailureReason.NothingPaired,
        FailureReason.DeviceNoLongerPaired,
        -> true

        FailureReason.CouldNotReachBuds -> false
    }

private fun FailureReason.explanation(device: DeviceRecord): String = when (this) {
    FailureReason.BluetoothOff -> "Bluetooth is off on this watch. Turn it on and try again."
    FailureReason.PermissionMissing -> "OneBuds needs the nearby-devices permission."
    FailureReason.NothingPaired -> "Nothing is paired with this watch yet. Pair the buds in Bluetooth settings."
    FailureReason.DeviceNoLongerPaired -> "${device.name} is no longer paired. Pair it again in Bluetooth settings."
    FailureReason.CouldNotReachBuds -> "${device.name} did not respond. Move the buds closer and try again."
}
