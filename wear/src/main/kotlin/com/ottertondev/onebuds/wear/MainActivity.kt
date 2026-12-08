package com.ottertondev.onebuds.wear

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ottertondev.onebuds.wear.ui.ChangeDeviceScreen
import com.ottertondev.onebuds.wear.ui.ConnectionState
import com.ottertondev.onebuds.wear.ui.NewDisconnectedScreen
import com.ottertondev.onebuds.wear.ui.SavedConnectingScreen
import com.ottertondev.onebuds.wear.ui.SavedDisconnectedScreen
import com.ottertondev.onebuds.wear.ui.SavedFailedScreen
import com.ottertondev.onebuds.wear.ui.theme.OneBudsTheme

class MainActivity : ComponentActivity() {

    private var onPermissionResult: (() -> Unit)? = null

    private val requestPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) onPermissionResult?.invoke()
        onPermissionResult = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            OneBudsTheme {
                val viewModel: WearViewModel = viewModel()
                val model by viewModel.model.collectAsStateWithLifecycle()

                val openSettings = {
                    startActivity(WearViewModel.bluetoothSettingsIntent(this))
                }

                ConnectionRoot(
                    state = model.toScreenState(),
                    onConnect = {
                        val blocked = WearViewModel.preconditionFailure(this)
                        if (blocked != null) {
                            viewModel.reportFailure(blocked)
                        } else if (!WearViewModel.hasNearbyPermission(this)) {
                            onPermissionResult = { viewModel.connect() }
                            requestPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            viewModel.connect()
                        }
                    },
                    onCancel = viewModel::cancel,
                    onOpenBluetoothSettings = openSettings,
                    onChangeDevice = viewModel::openDevicePicker,
                    onSelectDevice = viewModel::selectDevice,
                )
            }
        }
    }
}

@Composable
private fun ConnectionRoot(
    state: ConnectionState,
    onConnect: () -> Unit,
    onCancel: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onChangeDevice: () -> Unit,
    onSelectDevice: (com.ottertondev.onebuds.wear.ui.DeviceRecord) -> Unit,
) {
    when (state) {
        is ConnectionState.NewDisconnected ->
            NewDisconnectedScreen(onOpenBluetoothSettings = onOpenBluetoothSettings)

        is ConnectionState.SavedDisconnected ->
            SavedDisconnectedScreen(
                device = state.device,
                onConnect = onConnect,
                onChangeDevice = onChangeDevice,
            )

        is ConnectionState.SavedConnecting ->
            SavedConnectingScreen(device = state.device, onCancel = onCancel)

        is ConnectionState.SavedFailed ->
            SavedFailedScreen(
                device = state.device,
                reason = state.reason,
                onRetry = onConnect,
                onOpenBluetoothSettings = onOpenBluetoothSettings,
                onChangeDevice = onChangeDevice,
            )

        is ConnectionState.ChangeDevice ->
            ChangeDeviceScreen(
                devices = state.devices,
                lastUsed = state.lastUsed,
                connectingTo = null,
                onSelect = onSelectDevice,
            )

        is ConnectionState.ChangeDeviceConnecting ->
            ChangeDeviceScreen(
                devices = state.devices,
                lastUsed = null,
                connectingTo = state.connectingTo,
                onSelect = onSelectDevice,
            )
    }
}
