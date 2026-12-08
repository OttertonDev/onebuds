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
import androidx.wear.compose.material3.TimeText
import com.ottertondev.onebuds.wear.R
import com.ottertondev.onebuds.wear.ui.theme.OneBudsColors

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
 * Screen 7. The link is open.
 *
 * A placeholder beyond the six designed screens: the Figma frames stop at
 * not-yet-connected, so this reuses the existing layout until the real control
 * screens (battery, noise control, equalizer) are designed and built.
 */
@Composable
fun ConnectedScreen(
    device: DeviceRecord,
    onDisconnect: () -> Unit,
) {
    ConnectionCenteredScaffold {
        ScreenTitle(device.name)
        Spacer(Modifier.height(6.dp))
        ScreenSubtitle("Connected")
        Spacer(Modifier.height(16.dp))
        PillButton(
            label = "Disconnect",
            containerColor = OneBudsColors.SurfaceCard,
            width = 140.dp,
            onClick = onDisconnect,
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
    ScreenScaffold(timeText = { TimeText() }) {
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
    ScreenScaffold(timeText = { TimeText() }) {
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

        FailureReason.CouldNotReachBuds -> false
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
}
