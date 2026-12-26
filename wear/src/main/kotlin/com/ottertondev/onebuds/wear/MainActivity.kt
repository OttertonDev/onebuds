package com.ottertondev.onebuds.wear

import android.Manifest
import android.os.Bundle
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.BasicSwipeToDismissBox
import androidx.wear.compose.material3.AppScaffold
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.NoiseMode
import com.ottertondev.onebuds.transport.BudsLinkHolder
import com.ottertondev.onebuds.transport.BudsLinkService
import com.ottertondev.onebuds.wear.ui.BudsAsleepScreen
import com.ottertondev.onebuds.wear.ui.BudsChangeDeviceScreen
import com.ottertondev.onebuds.wear.ui.BudsConnectedScreen
import com.ottertondev.onebuds.wear.ui.BudsConnectingScreen
import com.ottertondev.onebuds.wear.ui.BudsFailedScreen
import com.ottertondev.onebuds.wear.ui.BudsNewDisconnectedScreen
import com.ottertondev.onebuds.wear.ui.BudsOneBudNotice
import com.ottertondev.onebuds.wear.ui.BudsSavedDisconnectedScreen
import com.ottertondev.onebuds.wear.ui.ConnectionState
import com.ottertondev.onebuds.wear.ui.DeviceRecord
import com.ottertondev.onebuds.wear.ui.FailureReason
import com.ottertondev.onebuds.wear.ui.RotaryLevelInput
import com.ottertondev.onebuds.wear.ui.placementPresentation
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
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            OneBudsTheme {
                val viewModel: WearViewModel = viewModel(
                    factory = WearViewModel.factory(
                        context = applicationContext,
                        linkSource = BudsLinkHolder.link,
                    ),
                )
                val model by viewModel.model.collectAsStateWithLifecycle()
                var requestedStartupPermission by rememberSaveable { mutableStateOf(false) }

                val syncFromSystem = {
                    if (WearViewModel.hasNearbyPermission(this)) {
                        viewModel.syncPairedDevices(WearViewModel.pairedDevices(this))
                    }
                }

                LaunchedEffect(Unit) {
                    // Bring the foreground service up first so BudsLinkHolder has a
                    // link by the time the user taps Connect.
                    BudsLinkService.start(this@MainActivity)

                    if (WearViewModel.hasNearbyPermission(this@MainActivity)) {
                        syncFromSystem()
                    } else if (!requestedStartupPermission) {
                        requestedStartupPermission = true
                        onPermissionResult = { granted ->
                            if (granted) {
                                BudsLinkService.start(this@MainActivity)
                                syncFromSystem()
                            }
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
                val previewStatus = model.debugStatus.takeIf { model.debugPreview != null }
                val isPickerOpen = screenState is ConnectionState.ChangeDevice ||
                    screenState is ConnectionState.ChangeDeviceConnecting
                val subscreenOpen = screenState is ConnectionState.Connected && !isPickerOpen

                BackHandler(enabled = isPickerOpen) {
                    viewModel.closeDevicePicker()
                }
                BackHandler(enabled = !isPickerOpen && screenState is ConnectionState.SavedConnecting) {
                    viewModel.cancel()
                }

                AppScaffold(timeText = {}) {
                    BasicSwipeToDismissBox(
                        onDismissed = viewModel::closeDevicePicker,
                        backgroundKey = model.activeDevice?.address ?: "saved",
                        contentKey = if (isPickerOpen) "picker" else "main",
                        userSwipeEnabled = isPickerOpen && !subscreenOpen,
                    ) { isBackground ->
                        val renderedState = if (isBackground && isPickerOpen) {
                            model.copy(pickerOpen = false).toScreenState()
                        } else {
                            screenState
                        }
                        Box(modifier = Modifier.fillMaxSize()) {
                            ConnectionRoot(
                                state = renderedState,
                                status = previewStatus ?: model.status,
                                eqPreset = model.eqPreset,
                                customEqBands = model.customEqBands,
                                onConnect = attemptConnect,
                                onOpenBluetoothSettings = openSettings,
                                onChangeDevice = viewModel::openDevicePicker,
                                onSelectDevice = attemptSelectDevice,
                                onSetNoiseMode = viewModel::setNoiseMode,
                                onSetConversationDetection = viewModel::setConversationDetection,
                                onSetEqPreset = viewModel::setEqPreset,
                                onSetCustomEqBands = viewModel::setCustomEqBands,
                                onSetAncLevel = viewModel::setAncLevel,
                                onSetAmbientVolume = viewModel::setAmbientVolume,
                                onSetOneEarbudNoiseControl = viewModel::setOneEarbudNoiseControl,
                                onSetAmbientDuringCalls = viewModel::setAmbientDuringCalls,
                                onSetInEarDetectionForCalls = viewModel::setInEarDetectionForCalls,
                                onDisconnect = viewModel::disconnect,
                                onForgetDevice = viewModel::forgetDevice,
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .width(120.dp)
                                    .height(48.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = viewModel::cycleDebugPreview,
                                    ),
                            )
                            val oneBudNotice = model.oneBudNotice
                            if (oneBudNotice != null) {
                                BudsOneBudNotice(
                                    noticeId = oneBudNotice.shownAt,
                                    onDismiss = viewModel::dismissOneBudNotice,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        hideSystemUi()
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL &&
            !event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)
        ) {
            val delta = -event.getAxisValue(MotionEvent.AXIS_SCROLL)
            if (delta != 0f && RotaryLevelInput.dispatch(delta)) return true
        }
        return super.dispatchGenericMotionEvent(event)
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    private fun hideSystemUi() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

@Composable
private fun ConnectionRoot(
    state: ConnectionState,
    status: BudsStatus?,
    eqPreset: EqPreset?,
    customEqBands: List<Int>,
    onConnect: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onChangeDevice: () -> Unit,
    onSelectDevice: (DeviceRecord) -> Unit,
    onSetNoiseMode: (NoiseMode) -> Unit,
    onSetConversationDetection: (Boolean) -> Unit,
    onSetEqPreset: (EqPreset) -> Unit,
    onSetCustomEqBands: (List<Int>) -> Unit,
    onSetAncLevel: (Int) -> Unit,
    onSetAmbientVolume: (Int) -> Unit,
    onSetOneEarbudNoiseControl: (Boolean) -> Unit,
    onSetAmbientDuringCalls: (Boolean) -> Unit,
    onSetInEarDetectionForCalls: (Boolean) -> Unit,
    onDisconnect: () -> Unit,
    onForgetDevice: () -> Unit,
) {
    if (state is ConnectionState.Connected && placementPresentation(status).asleep) {
        BudsAsleepScreen(
            device = state.device,
            onChangeDevice = onChangeDevice,
        )
        return
    }
    when (state) {
        is ConnectionState.NewDisconnected ->
            BudsNewDisconnectedScreen(onOpenBluetoothSettings = onOpenBluetoothSettings)

        is ConnectionState.SavedDisconnected ->
            BudsSavedDisconnectedScreen(
                device = state.device,
                onConnect = onConnect,
                onChangeDevice = onChangeDevice,
            )

        is ConnectionState.SavedConnecting ->
            BudsConnectingScreen(
                device = state.device,
                onChangeDevice = onChangeDevice,
            )

        is ConnectionState.SavedFailed ->
            BudsFailedScreen(
                device = state.device,
                reason = state.reason,
                onRetry = onConnect,
                onOpenBluetoothSettings = onOpenBluetoothSettings,
                onChangeDevice = onChangeDevice,
            )

        is ConnectionState.ChangeDevice ->
            BudsChangeDeviceScreen(
                devices = state.devices,
                lastUsed = state.lastUsed,
                connectingTo = null,
                onSelect = onSelectDevice,
            )

        is ConnectionState.ChangeDeviceConnecting ->
            BudsChangeDeviceScreen(
                devices = state.devices,
                lastUsed = null,
                connectingTo = state.connectingTo,
                onSelect = onSelectDevice,
            )

        is ConnectionState.Connected ->
            BudsConnectedScreen(
                device = state.device,
                status = status,
                eqPreset = eqPreset,
                customEqBands = customEqBands,
                onSetNoiseMode = onSetNoiseMode,
                onSetConversationDetection = onSetConversationDetection,
                onSetEqPreset = onSetEqPreset,
                onSetCustomEqBands = onSetCustomEqBands,
                onSetAncLevel = onSetAncLevel,
                onSetAmbientVolume = onSetAmbientVolume,
                onSetOneEarbudNoiseControl = onSetOneEarbudNoiseControl,
                onSetAmbientDuringCalls = onSetAmbientDuringCalls,
                onSetInEarDetectionForCalls = onSetInEarDetectionForCalls,
                onChangeDevice = onChangeDevice,
                onDisconnect = onDisconnect,
                onForgetDevice = onForgetDevice,
            )
    }
}
