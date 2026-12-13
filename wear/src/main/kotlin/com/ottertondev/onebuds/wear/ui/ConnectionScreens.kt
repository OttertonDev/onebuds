package com.ottertondev.onebuds.wear.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.ottertondev.onebuds.protocol.BudsStatus
import com.ottertondev.onebuds.protocol.EqPreset
import com.ottertondev.onebuds.protocol.NoiseMode
import com.ottertondev.onebuds.wear.R
import com.ottertondev.onebuds.wear.ui.theme.OneBudsColors
import com.ottertondev.onebuds.wear.ui.theme.OneUiSansFontFamily

/**
 * Screen 1. First run: this watch has never held a buds connection.
 *
 * Matches Figma `35:130` with the product title set to OneBuds.
 */
@Composable
fun NewDisconnectedScreen(onOpenBluetoothSettings: () -> Unit) {
    ConnectionCenteredScaffold {
        ScreenTitle("OneBuds")
        Spacer(Modifier.height(6.dp))
        ScreenSubtitle("Control your earbuds\nwith your watch.")
        Spacer(Modifier.height(16.dp))
        PillButton(
            label = "Bluetooth Settings",
            containerColor = OneBudsColors.PrimaryBlue,
            width = 160.dp,
            onClick = onOpenBluetoothSettings,
        )
    }
}

/**
 * Screen 2. A buds connection has been used before and is not open right now.
 *
 * Matches Figma `34:17`.
 */
@Composable
fun SavedDisconnectedScreen(
    device: DeviceRecord,
    onConnect: () -> Unit,
    onChangeDevice: () -> Unit,
) {
    ConnectionCenteredScaffold {
        ScreenTitle(device.name)
        Spacer(Modifier.height(6.dp))
        ScreenSubtitle("Your earbuds aren't connected\nto your watch.")
        Spacer(Modifier.height(16.dp))
        PillButton(
            label = "Connect",
            containerColor = OneBudsColors.PrimaryBlue,
            width = 140.dp,
            onClick = onConnect,
        )
        Spacer(Modifier.height(6.dp))
        PillButton(
            label = "Change Device",
            containerColor = OneBudsColors.SurfaceCard,
            width = 140.dp,
            onClick = onChangeDevice,
        )
    }
}

/**
 * Screen 3. A connection attempt is in flight.
 *
 * Matches Figma `35:141`: animated four-dot spinner next to "Connecting..." and
 * a "Change Device" pill below so the user can switch devices without being trapped.
 */
@Composable
fun SavedConnectingScreen(
    device: DeviceRecord,
    onChangeDevice: () -> Unit,
) {
    ConnectionCenteredScaffold {
        ScreenTitle(device.name)
        Spacer(Modifier.height(6.dp))
        ScreenSubtitle("Your earbuds aren't connected\nto your watch.")
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.heightIn(min = 38.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BudsLoadingSpinner(size = 26.dp)
            Text(
                fontFamily = OneUiSansFontFamily,
                text = "Connecting...",
                fontSize = 14.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
            )
        }
        Spacer(Modifier.height(6.dp))
        PillButton(
            label = "Change Device",
            containerColor = OneBudsColors.SurfaceCard,
            width = 140.dp,
            onClick = onChangeDevice,
        )
    }
}

/**
 * Screen 4. The attempt failed.
 *
 * Shows a single Bluetooth Settings pill when OS/permission/pairing setup is needed
 * (matching Figma `36:158`), or Try Again + Change Device when the buds were unreachable.
 */
@Composable
fun SavedFailedScreen(
    device: DeviceRecord,
    reason: FailureReason,
    onRetry: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onChangeDevice: () -> Unit,
) {
    ConnectionCenteredScaffold {
        ScreenTitle(device.name)
        Spacer(Modifier.height(6.dp))
        ScreenSubtitle(reason.explanation(device))
        Spacer(Modifier.height(16.dp))
        if (reason.needsBluetoothSettings) {
            PillButton(
                label = "Bluetooth Settings",
                containerColor = OneBudsColors.PrimaryBlue,
                width = 160.dp,
                onClick = onOpenBluetoothSettings,
            )
        } else {
            PillButton(
                label = "Try Again",
                containerColor = OneBudsColors.PrimaryBlue,
                width = 140.dp,
                onClick = onRetry,
            )
            Spacer(Modifier.height(6.dp))
            PillButton(
                label = "Change Device",
                containerColor = OneBudsColors.SurfaceCard,
                width = 140.dp,
                onClick = onChangeDevice,
            )
        }
    }
}

/**
 * Screen 7. The controller: the link is open and the buds are reporting.
 *
 * Battery, noise control and conversation detection all read the live
 * [BudsStatus]; a null field means the buds have not told us yet and is shown
 * as unknown rather than as zero.
 */
@Composable
fun ConnectedScreen(
    device: DeviceRecord,
    status: BudsStatus?,
    eqPreset: EqPreset?,
    onSetNoiseMode: (NoiseMode) -> Unit,
    onSetConversationDetection: (Boolean) -> Unit,
    onSetEqPreset: (EqPreset) -> Unit,
    onSetAncLevel: (Int) -> Unit,
    onSetAmbientVolume: (Int) -> Unit,
    onDisconnect: () -> Unit,
) {
    val capabilities = BudsModel.from(device).capabilities
    ScreenScaffold(timeText = {}) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OneBudsColors.Background),
        ) {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = rememberScalingLazyListState(initialCenterItemIndex = 0),
                contentPadding = PaddingValues(
                    top = 32.dp,
                    bottom = 18.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    ScreenTitle(device.name)
                }
                item {
                    BatteryRow(status)
                }
                item {
                    SectionLabel("Noise control")
                }
                item {
                    NoiseModeSelector(
                        modes = capabilities.noiseModes,
                        current = status?.noiseMode,
                        onSelect = onSetNoiseMode,
                    )
                }

                when (status?.noiseMode) {
                    NoiseMode.CANCELLING -> item {
                        LevelStepperIfSupported(
                            label = "Active noise cancelling level",
                            level = status?.ancLevel,
                            range = capabilities.ancLevels,
                            onChange = onSetAncLevel,
                        )
                    }

                    NoiseMode.TRANSPARENT -> item {
                        LevelStepperIfSupported(
                            label = "Ambient sound volume",
                            level = status?.ambientVolume,
                            range = capabilities.ambientLevels,
                            onChange = onSetAmbientVolume,
                        )
                    }

                    else -> Unit
                }
                if (capabilities.supportsConversationDetection) {
                    item {
                        ConversationDetectionRow(
                            enabled = status?.conversationDetection,
                            onToggle = onSetConversationDetection,
                        )
                    }
                }
                if (capabilities.supportsEqPresets) {
                    item {
                        SectionLabel("Equalizer")
                    }
                    item {
                        EqPresetSelector(
                            current = eqPreset,
                            onSelect = onSetEqPreset,
                        )
                    }
                }
                item {
                    PillButton(
                        label = "Disconnect",
                        containerColor = OneBudsColors.SurfaceCard,
                        width = 140.dp,
                        onClick = onDisconnect,
                    )
                }
            }
        }
    }
}

@Composable
private fun BatteryRow(status: BudsStatus?) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BatteryCell(label = "L", percent = status?.leftBattery)
        BatteryCell(label = "R", percent = status?.rightBattery)
        BatteryCell(label = "Case", percent = status?.caseBattery, isCase = true)
    }
}

@Composable
private fun BatteryCell(label: String, percent: Int?, isCase: Boolean = false) {
    Column(
        modifier = Modifier
            .width(58.dp)
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(OneBudsColors.SurfaceCard),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            fontFamily = OneUiSansFontFamily,
            text = label,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Normal,
            color = OneBudsColors.TextSecondary,
        )
        Text(
            fontFamily = OneUiSansFontFamily,
            text = batteryText(percent, isCase),
            fontSize = 15.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = OneBudsColors.TextPrimary,
        )
    }
}

/**
 * A stepped control for the two `0..4` levels. The stock app draws a slider;
 * on the round face a five-segment bar stays readable and each segment is a
 * direct target.
 */
@Composable
private fun LevelStepperIfSupported(
    label: String,
    level: Int?,
    range: IntRange?,
    onChange: (Int) -> Unit,
) {
    if (range != null) {
        LevelStepper(label = label, level = level, range = range, onChange = onChange)
    }
}
@Composable
private fun LevelStepper(
    label: String,
    level: Int?,
    range: IntRange,
    onChange: (Int) -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            fontFamily = OneUiSansFontFamily,
            text = label,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            color = OneBudsColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StepButton(
                label = "\u2212",
                enabled = level != null && level > range.first,
            ) {
                onChange((level ?: range.first) - 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (step in range) {
                    val filled = level != null && step <= level
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (filled) OneBudsColors.PrimaryBlue else OneBudsColors.SurfaceCard,
                            )
                            .clickable(role = Role.Button) { onChange(step) },
                    )
                }
            }
            StepButton(
                label = "+",
                enabled = level != null && level < range.last,
            ) {
                onChange((level ?: range.first) + 1)
            }
        }
    }
}

@Composable
private fun StepButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(OneBudsColors.SurfaceCard)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            fontFamily = OneUiSansFontFamily,
            text = label,
            fontSize = 16.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) OneBudsColors.TextPrimary else OneBudsColors.TextSecondary,
        )
    }
}



private fun NoiseMode.uiLabel(): String = when (this) {
    NoiseMode.OFF -> "Off"
    NoiseMode.CANCELLING -> "ANC"
    NoiseMode.TRANSPARENT -> "Ambient"
    NoiseMode.ADAPTIVE -> "Adaptive"
}
@Composable
private fun SectionLabel(text: String) {
    Text(
        fontFamily = OneUiSansFontFamily,
        text = text,
        fontSize = 12.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        color = OneBudsColors.TextSecondary,
        textAlign = TextAlign.Center,
    )
}

/**
 * The four noise modes in the same order as the protocol, two per row so they
 * fit the round face. Nothing is highlighted until the buds report a mode.
 */
@Composable
private fun NoiseModeSelector(
    modes: List<NoiseMode>,
    current: NoiseMode?,
    onSelect: (NoiseMode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        modes.chunked(2).forEach { rowModes ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowModes.forEach { mode ->
                    NoiseModePill(mode.uiLabel(), mode, current, onSelect)
                }
            }
        }
    }
}

@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(95.dp)
            .heightIn(min = 34.dp)
            .clip(CircleShape)
            .background(if (selected) OneBudsColors.PrimaryBlue else OneBudsColors.SurfaceCard)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            fontFamily = OneUiSansFontFamily,
            text = label,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) OneBudsColors.TextPrimary else OneBudsColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
@Composable
private fun EqPresetSelector(
    current: EqPreset?,
    onSelect: (EqPreset) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EqPreset.entries.chunked(2).forEach { rowPresets ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowPresets.forEach { preset ->
                    ChoicePill(
                        label = preset.label,
                        selected = current == preset,
                        onClick = { onSelect(preset) },
                    )
                }
            }
        }
    }
}
@Composable
private fun NoiseModePill(
    label: String,
    mode: NoiseMode,
    current: NoiseMode?,
    onSelect: (NoiseMode) -> Unit,
) {
    ChoicePill(
        label = label,
        selected = current == mode,
        onClick = { onSelect(mode) },
    )
}

@Composable
private fun ConversationDetectionRow(
    enabled: Boolean?,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .width(196.dp)
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .background(OneBudsColors.SurfaceCard)
            .clickable(role = Role.Button) { onToggle(enabled != true) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            fontFamily = OneUiSansFontFamily,
            text = "Conversation detection",
            modifier = Modifier.weight(1f),
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Normal,
            color = OneBudsColors.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            fontFamily = OneUiSansFontFamily,
            text = when (enabled) {
                true -> "On"
                false -> "Off"
                null -> "--"
            },
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled == true) OneBudsColors.PrimaryBlue else OneBudsColors.TextSecondary,
        )
    }
}

/**
 * Screens 5 and 6. The saved-device picker (`35:104` and `39:241`).
 */
@Composable
fun ChangeDeviceScreen(
    devices: List<DeviceRecord>,
    lastUsed: DeviceRecord?,
    connectingTo: DeviceRecord?,
    onSelect: (DeviceRecord) -> Unit,
) {
    ScreenScaffold(timeText = {}) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OneBudsColors.Background),
        ) {
            if (devices.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        fontFamily = OneUiSansFontFamily,
                        text = "Saved device",
                        fontSize = 14.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = OneBudsColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    ScreenSubtitle("No buds have been paired\nwith this watch yet.")
                }
                return@Box
            }

            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = rememberScalingLazyListState(initialCenterItemIndex = 0),
                contentPadding = PaddingValues(
                    top = 36.dp,
                    bottom = 24.dp,
                    start = 18.dp,
                    end = 18.dp,
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        fontFamily = OneUiSansFontFamily,
                        text = "Saved device",
                        modifier = Modifier.padding(bottom = 4.dp),
                        fontSize = 14.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = OneBudsColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }

                items(devices, key = { it.address }) { device ->
                    val isConnecting = connectingTo?.address == device.address
                    val subLabel = when {
                        isConnecting -> "Connecting..."
                        lastUsed?.address == device.address -> "Last used"
                        else -> null
                    }
                    DevicePickerRow(
                        device = device,
                        subLabel = subLabel,
                        isConnecting = isConnecting,
                        onClick = { if (!isConnecting) onSelect(device) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DevicePickerRow(
    device: DeviceRecord,
    subLabel: String?,
    isConnecting: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(CircleShape)
            .background(OneBudsColors.SurfaceCard)
            .clickable(enabled = !isConnecting, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(35.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isConnecting) {
                BudsLoadingSpinner(
                    size = 35.dp,
                    orbitFraction = 20.592f / 70.013f,
                    dotFraction = 14.414f / 70.013f,
                )
            } else {
                Icon(
                    painter = painterResource(budsIconRes(device)),
                    contentDescription = null,
                    tint = OneBudsColors.TextPrimary,
                    modifier = Modifier.size(35.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                fontFamily = OneUiSansFontFamily,
                text = device.name,
                fontSize = 16.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
                color = OneBudsColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subLabel != null) {
                Text(
                    fontFamily = OneUiSansFontFamily,
                    text = subLabel,
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Normal,
                    color = OneBudsColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ConnectionCenteredScaffold(
    content: @Composable () -> Unit,
) {
    ScreenScaffold(timeText = {}) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OneBudsColors.Background),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 34.dp, bottom = 20.dp, start = 18.dp, end = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                content()
            }
        }
    }
}

@Composable
private fun ScreenTitle(text: String) {
    Text(
        fontFamily = OneUiSansFontFamily,
        text = text,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Medium,
        color = OneBudsColors.TextPrimary,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ScreenSubtitle(text: String) {
    Text(
        fontFamily = OneUiSansFontFamily,
        text = text,
        fontSize = 14.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
        color = OneBudsColors.TextSecondary,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PillButton(
    label: String,
    containerColor: Color,
    width: Dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(width)
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .background(containerColor)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            fontFamily = OneUiSansFontFamily,
            text = label,
            fontSize = 14.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium,
            color = OneBudsColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@DrawableRes
private fun budsIconRes(device: DeviceRecord): Int {
    val label = "${device.modelName.orEmpty()} ${device.name}"
    return if (label.contains("buds3", ignoreCase = true) ||
        label.contains("buds 3", ignoreCase = true)
    ) {
        R.drawable.ic_buds3
    } else {
        R.drawable.ic_buds
    }
}

private val FailureReason.needsBluetoothSettings: Boolean
    get() = when (this) {
        FailureReason.BluetoothOff,
        FailureReason.PermissionMissing,
        FailureReason.NothingPaired,
        FailureReason.DeviceNoLongerPaired,
        -> true

        FailureReason.CouldNotReachBuds,
        FailureReason.BudsInUse,
        -> false
    }

private fun FailureReason.explanation(device: DeviceRecord): String = when (this) {
    FailureReason.BluetoothOff ->
        "Couldn't connect, Check the Bluetooth connection and try again."
    FailureReason.PermissionMissing ->
        "Allow nearby devices permission in Settings and try again."
    FailureReason.NothingPaired ->
        "Pair your earbuds in Bluetooth settings first."
    FailureReason.DeviceNoLongerPaired ->
        "${device.name} is no longer paired. Check Bluetooth settings."
    FailureReason.CouldNotReachBuds ->
        "${device.name} didn't respond. Move your buds closer and try again."
    FailureReason.BudsInUse ->
        "Another app is using your earbuds. Close it, then try again."
}
