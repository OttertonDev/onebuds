package com.ottertondev.onebuds.wear

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.BasicSwipeToDismissBox
import androidx.wear.compose.material3.AppScaffold
import com.ottertondev.onebuds.wear.ui.ChangeDeviceScreen
import com.ottertondev.onebuds.wear.ui.ConnectionState
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import com.ottertondev.onebuds.wear.ui.FailureReason
import com.ottertondev.onebuds.wear.ui.NewDisconnectedScreen
import com.ottertondev.onebuds.wear.ui.SavedConnectingScreen
import com.ottertondev.onebuds.wear.ui.SavedDisconnectedScreen
import com.ottertondev.onebuds.wear.ui.SavedFailedScreen
import com.ottertondev.onebuds.wear.ui.theme.OneBudsTheme

class MainActivity : ComponentActivity() {

    private var onPermissionResult: ((Boolean) -> Unit)? = null

    private val requestPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onPermissionResult?.invoke(granted)
        onPermissionResult = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            OneBudsTheme {
                val viewModel: WearViewModel = viewModel(
                    factory = WearViewModel.factory(applicationContext),
                )
                val model by viewModel.model.collectAsStateWithLifecycle()
                var requestedStartupPermission by rememberSaveable { mutableStateOf(false) }

                val syncFromSystem = {
                    if (WearViewModel.hasNearbyPermission(this)) {
                        viewModel.syncPairedDevices(WearViewModel.pairedDevices(this))
                    }
                }

                LaunchedEffect(Unit) {
                    if (WearViewModel.hasNearbyPermission(this@MainActivity)) {
                        syncFromSystem()
                    } else if (!requestedStartupPermission) {
                        requestedStartupPermission = true
                        onPermissionResult = { granted ->
                            if (granted) syncFromSystem()
                        }
                        requestPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                }

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    syncFromSystem()
                }

                val openSettings = {
                    startActivity(WearViewModel.bluetoothSettingsIntent(this))
                }

                val attemptConnect = {
                    val blocked = WearViewModel.preconditionFailure(this)
                    when {
                        blocked == FailureReason.PermissionMissing -> {
                            onPermissionResult = { granted ->
                                if (granted) {
                                    val paired = WearViewModel.pairedDevices(this)
                                    viewModel.syncPairedDevices(paired)
                                    viewModel.connect(paired.mapTo(mutableSetOf()) { it.address })
                                } else {
                                    viewModel.reportFailure(FailureReason.PermissionMissing)
                                }
                            }
                            requestPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                        blocked != null -> viewModel.reportFailure(blocked)
                        else -> {
                            val paired = WearViewModel.pairedDevices(this)
                            viewModel.syncPairedDevices(paired)
                            viewModel.connect(paired.mapTo(mutableSetOf()) { it.address })
                        }
                    }
                }

                val attemptSelectDevice: (DeviceRecord) -> Unit = { record ->
                    val blocked = WearViewModel.preconditionFailure(this)
                    if (blocked != null && blocked != FailureReason.PermissionMissing) {
                        viewModel.closeDevicePicker()
                        viewModel.reportFailure(blocked)
                    } else {
                        viewModel.selectDevice(record)
                    }
                }

                val screenState = model.toScreenState()
                val isPickerOpen = screenState is ConnectionState.ChangeDevice ||
                    screenState is ConnectionState.ChangeDeviceConnecting

                BackHandler(enabled = isPickerOpen) {
                    viewModel.closeDevicePicker()
                }
                BackHandler(enabled = !isPickerOpen && screenState is ConnectionState.SavedConnecting) {
                    viewModel.cancel()
                }

                AppScaffold {
                    BasicSwipeToDismissBox(
                        onDismissed = viewModel::closeDevicePicker,
                        backgroundKey = model.activeDevice?.address ?: "saved",
                        contentKey = if (isPickerOpen) "picker" else "main",
                        userSwipeEnabled = isPickerOpen,
                    ) { isBackground ->
                        val renderedState = if (isBackground && isPickerOpen) {
                            model.copy(pickerOpen = false).toScreenState()
                        } else {
                            screenState
                        }
                        ConnectionRoot(
                            state = renderedState,
                            onConnect = attemptConnect,
                            onOpenBluetoothSettings = openSettings,
                            onChangeDevice = viewModel::openDevicePicker,
                            onSelectDevice = attemptSelectDevice,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionRoot(
    state: ConnectionState,
    onConnect: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onChangeDevice: () -> Unit,
    onSelectDevice: (DeviceRecord) -> Unit,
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
            SavedConnectingScreen(
                device = state.device,
                onChangeDevice = onChangeDevice,
            )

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
